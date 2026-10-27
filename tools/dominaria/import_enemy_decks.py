"""Importe les 156 decks ennemis (alpha_scourge_156_decks_v2) dans le plan Dominaria.

Chaque carte invalide (hors pool, hors identité de couleur) est remplacée en suivant l'ordre
de priorité de l'utilisateur :
  1. légalité, identité de couleur, singleton, base de mana qui fonctionne ;
  2. thème du commandant (types de créature du commandant, du deck et du thème écrit) ;
  3. budget de puissance : le remplaçant a le tier de la carte retirée, et le score final
     (C=1, B=2, A=3, S=4, S+=5, commandant exclu) est ramené exactement à la cible du deck.

Cas particulier : le générateur a coupé aux virgules certains noms du classement
(« Akroma, Angel of Wrath » -> « Angel of Wrath »). Le vrai nom est rétabli quand c'est possible.

Les terrains non classés retirés deviennent des terrains de base de la couleur la moins
représentée. Les remplaçants sont choisis parmi les cartes que l'IA de Forge sait jouer.

Usage : python import_enemy_decks.py --src E:/forge_git/alpha_scourge_156_decks_v2 [--res forge-gui/res]
Produit : forge-gui/res/adventure/Dominaria/decks/enemies/NNN-nom.dck et rapport_import_decks.md
"""
import argparse
import hashlib
import json
import os
import re
import sys
import unicodedata
from collections import Counter

import validate_deck as v
from dominaria_common import edition_printings

PTS = {"S+": 5, "S": 4, "A": 3, "B": 2, "C": 1}
BASIC = {"W": "Plains", "U": "Island", "B": "Swamp", "R": "Mountain", "G": "Forest"}
BASIC_SET = "4ED"
# cartes marquées AI:RemoveDeck:All que l'on garde dans les decks : leur IA est à corriger (utilisateur, 27 oct. 2026)
AI_FIX = {"Vampiric Tutor", "Reverent Mantra", "Insidious Dreams", "Polymorph",
          "Barrin, Master Wizard", "Lady Evangela", "Ragnar"}
STOPWORDS = set("""this that with your from into onto each other than they them their have when whenever
until turn turns card cards target creature creatures player players control controls controller under
gets gains where would instead only also more less then life damage deals dealt upkeep beginning step
phase play plays cast spell spells ability abilities permanent permanents battlefield owner owners long
does doesn number equal half random choose chosen reveal revealed shuffle library hand graveyard puts
return returns enters leaves tapped untapped untap mana cost costs paid additional counter counters next
copy copies named""".split())


def load_tiers(path):
    """Tiers du classement de l'utilisateur (sections 3 et 6), et noms coupés par le générateur."""
    txt = open(path, encoding="utf-8").read()
    tier = {}
    sec3 = txt[txt.index("## 3. Toutes les cartes"):txt.index("## 4.")]
    for line in sec3.splitlines():
        m = re.match(r"^\| ([^|]+?) \|.*\| (S\+|S|A|B|C) \|$", line)
        if m:
            tier[m.group(1).strip()] = m.group(2)
        elif line.startswith("**Tier C**"):
            for n in re.findall(r"\s*(.+?) \(\d+\)(?:,|$)", line.split(":", 1)[1]):
                tier.setdefault(n.strip(), "C")
        elif line.startswith("**Tier S par règle"):
            for n in line.split(":", 1)[1].split(".")[0].split(","):
                tier[n.strip()] = "S"
    unmeasured = txt[txt.index("### Non mesurées"):txt.index("Mana Crypt n")]
    for n in unmeasured.split("\n", 2)[2].strip().rstrip(".").split(","):
        tier[n.strip()] = "S+"
    split = {}
    sec6 = txt[txt.index("## 6."):txt.index("## 7.")]
    for line in sec6.splitlines():
        if line.startswith("**"):
            body = line.split(":", 1)[1]
            for n, t in re.findall(r"\s*(.+?) \((S\+|S|A|B|C)\)(?:,|$)", body):
                tier.setdefault(n.strip(), t)
            for part in body.split(","):
                m = re.match(r"\s*(.+?) \((S\+|S|A|B|C)\)\s*$", part)
                if m and m.group(1).strip() not in tier:
                    split[m.group(1).strip()] = m.group(2)
    return tier, split


def hash_key(*parts):
    """Ordre stable, sans biais alphabétique, pour départager les égalités."""
    return hashlib.md5("|".join(parts).encode("utf-8")).hexdigest()


def slug(name):
    s = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode()
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")


class Card:
    def __init__(self, name, txt):
        self.name = name
        self.txt = txt or ""
        self.ident = v.identity(self.txt)
        t = re.search(r"^Types:(.+)$", self.txt, re.M)
        self.types = t.group(1).split() if t else []
        self.is_land = "Land" in self.types
        self.subtypes = set(self.types) - {"Legendary", "Basic", "Snow", "World", "Creature", "Artifact",
                                           "Enchantment", "Instant", "Sorcery", "Land", "Tribal"}
        cost = re.search(r"^ManaCost:(.+)$", self.txt, re.M)
        self.cmc = 0
        if cost and cost.group(1).strip() != "no cost":
            for tok in cost.group(1).split():
                self.cmc += int(tok) if tok.isdigit() else (0 if tok == "X" else 1)
        main = [x for x in ("Creature", "Artifact", "Enchantment", "Instant", "Sorcery", "Land") if x in self.types]
        self.kind = main[0] if main else None
        self.ai_ok = not re.search(r"^AI:RemoveDeck:(All|Random)", self.txt, re.M)
        self.ai_all = bool(re.search(r"^AI:RemoveDeck:All", self.txt, re.M))
        produced = set()
        for sym in re.findall(r"Add \{([^}]+)\}", " ".join(re.findall(r"^Oracle:(.*)$", self.txt, re.M))):
            produced |= {p for p in sym.split("/") if p in "WUBRG"}
        if re.search(r"one mana of any color|mana of any color", self.txt):
            produced |= set("WUBRG")
        self.produces = produced
        self.makes_mana = bool(produced) or bool(re.search(r"Add \{C\}|Add \{1\}|mana of any", self.txt))
        oracle = " ".join(re.findall(r"^Oracle:(.*)$", self.txt, re.M)).replace(name, "")
        self.words = {w for w in re.findall(r"[a-z]{4,}", oracle.lower()) if w not in STOPWORDS} | self.subtypes
        self.land_types = self.subtypes & set(BASIC.values())
        fetch = re.search(r"[Ss]earch your library for an? ([A-Za-z ]+?) card", oracle) if self.is_land else None
        self.fetches = {t for t in BASIC.values() if fetch and t in fetch.group(1)}
        self.pips = Counter()
        if cost:
            for tok in cost.group(1).split():
                for p in set(tok.split("/")):
                    if p in BASIC:
                        self.pips[p] += 1


FLOOR = {2: 13, 3: 10, 4: 8, 5: 8}  # sources minimales par couleur selon le nombre de couleurs
UTILITY_CAP = 4                     # terrains qui ne donnent aucune couleur de l'identité
UTILITY_CAP_COLORLESS = 6


def land_colors(card, fixed_names, basics, cards, ident):
    """Couleurs de l'identité qu'un terrain fournit, fetchlands comprises si une cible existe."""
    out = set(card.produces & ident)
    if card.fetches:
        present = {b for b, k in basics.items() if k > 0} | {t for n in fixed_names if n in cards for t in cards[n].land_types}
        out |= {c for c, b in BASIC.items() if b in card.fetches and b in present and c in ident}
    return out


def color_sources(fixed, basics, cards, ident):
    names = [n for n, s in fixed if s == "land"]
    src = Counter({c: 0 for c in "WUBRG"})
    src["C"] = 0
    for n in names:
        for c in land_colors(cards[n], names, basics, cards, ident):
            src[c] += 1
        src["C"] += cards[n].makes_mana
    for b, k in basics.items():
        col = next((c for c, name in BASIC.items() if b.endswith(name)), None)
        if col:
            src[col] += k
    return src


def min_sources(colors, fixed, basics, cards, cmd_card):
    """Cible de sources par couleur : part des symboles de mana, avec un plancher."""
    lands = sum(1 for _, s in fixed if s == "land") + sum(basics.values())
    if len(colors) <= 1:
        cap = UTILITY_CAP_COLORLESS if not colors else UTILITY_CAP
        return {c: lands - cap for c in colors}
    pips = Counter()
    for n, s in fixed:
        if s != "land":
            pips.update(cards[n].pips)
    for c, k in cmd_card.pips.items():
        pips[c] += 3 * k
    total = sum(pips[c] for c in colors) or 1
    floor = FLOOR[len(colors)]
    ceiling = lands - floor * (len(colors) - 1)  # laisser le plancher aux autres couleurs
    return {c: max(floor, min(ceiling, round(0.9 * lands * pips[c] / total))) for c in colors}


def fix_mana_base(fixed, basics, in_deck, cards, tier, ident, colors, cmd_card, legal, tiebreak, allow_ranked=True):
    """Retire les terrains utilitaires en trop et comble les couleurs sous leur cible.

    Remplaçants, dans l'ordre : terrain classé qui donne la couleur manquante, terrain non classé
    qui la donne (de préférence avec une autre couleur en manque), terrain de base."""
    changes = []
    removed = set()
    rank = lambda n: PTS.get(tier.get(n), 0)

    def is_utility(n):
        c = cards[n]
        if not colors:
            return not c.makes_mana
        return not land_colors(c, [x for x, s in fixed if s == "land"], basics, cards, ident)

    def add_source(color, deficits):
        cands = [c for n, c in cards.items() if c.is_land and n not in in_deck and n not in removed and legal(n)
                 and c.ai_ok and n not in v.BASICS and (color in c.produces if color else c.makes_mana)
                 and (c.produces <= ident or c.produces == set("WUBRG")) and (allow_ranked or not rank(n))]
        # terrains « n'importe quelle couleur » (souvent avec une contrepartie) : seulement à 3 couleurs ou plus
        if len(colors) < 3:
            cands = [c for c in cands if c.produces != set("WUBRG") or not color]
        if cands:
            exact = lambda c: c.produces <= ident and c.produces != set("WUBRG")
            best = max(cands, key=lambda c: (rank(c.name), exact(c), len(c.produces & deficits), tiebreak(c.name)))
            if rank(best.name) > 0 or (exact(best) and len(best.produces) > 1) or len(best.produces & deficits) > 1 \
                    or not color:
                fixed.append((best.name, "land"))
                in_deck.add(best.name)
                return best.name
        if color:
            basics[BASIC[color]] += 1
            return BASIC[color]
        return None

    def remove(n):
        if n in BASIC.values():
            basics[n] -= 1
        else:
            fixed.remove((n, "land"))
            in_deck.discard(n)
            removed.add(n)

    for _ in range(80):
        lands = [n for n, s in fixed if s == "land"]
        cap = UTILITY_CAP if colors else UTILITY_CAP_COLORLESS
        utilities = [n for n in lands if is_utility(n)]
        src = color_sources(fixed, basics, cards, ident)
        need = min_sources(colors, fixed, basics, cards, cmd_card)
        deficits = {c for c in colors if src[c] < need[c]}
        if len(utilities) > cap:
            out = min(utilities, key=lambda n: (rank(n), tiebreak(n)))
            why = "base de mana (terrain sans couleur en trop)"
            color = max(colors, key=lambda c: (need[c] - src[c], c)) if colors else None
        elif deficits:
            color = max(deficits, key=lambda c: (need[c] - src[c], c))
            surplus = {c for c in colors if src[c] > need[c]}
            # un terrain qui ne donne que des couleurs en surplus, le moins bien classé d'abord
            cands = [n for n in lands if not is_utility(n)
                     and land_colors(cards[n], lands, basics, cards, ident) <= surplus]
            cands += [b for c, b in BASIC.items() if c in surplus and basics.get(b, 0) > 0]
            cands += [n for n in utilities]
            if not cands:
                # rééquilibrer : prendre une source de la couleur la plus au-dessus de sa cible
                margin = {c: src[c] - need[c] for c in colors}
                rich = max((c for c in colors if c != color), key=lambda c: (margin[c], c), default=None)
                if rich is not None and margin[rich] - margin[color] < 2:
                    # pas de surplus à déplacer : un terrain de base de la couleur la plus riche devient
                    # un terrain qui donne les deux couleurs
                    duals = [c for n, c in cards.items() if c.is_land and n not in in_deck and n not in removed
                             and legal(n) and c.ai_ok and {color, rich} <= c.produces and c.produces <= ident
                             and (allow_ranked or not rank(n))]
                    if not duals or basics.get(BASIC[rich], 0) == 0:
                        break
                    dual = max(duals, key=lambda c: (rank(c.name), tiebreak(c.name))).name
                    remove(BASIC[rich])
                    fixed.append((dual, "land"))
                    in_deck.add(dual)
                    changes.append((BASIC[rich], f"base de mana (manque de {color})", dual))
                    continue
                if rich is None:
                    break
                cands = [n for n in lands if not is_utility(n) and color not in land_colors(cards[n], lands, basics, cards, ident)
                         and rich in land_colors(cards[n], lands, basics, cards, ident)]
                cands += [BASIC[rich]] if basics.get(BASIC[rich], 0) > 0 else []
                if not cands:
                    break
            out = min(cands, key=lambda n: (rank(n) if n in cards else 0, n in utilities, tiebreak(n)))
            why = f"base de mana (manque de {color})"
        else:
            break
        remove(out)
        new = add_source(color, deficits)
        if new is None:
            break
        changes.append((out, why, new))
    return changes


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", required=True)
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()

    rs = v.Ruleset(a.res, os.path.join(here, "alpha-scourge-commander.json"))
    tier, split = load_tiers(os.path.join(here, "source", "classement_carte_format_custom_alpha_scourge.md"))
    gen_tier = dict(tier, **split)  # le classement tel que le générateur l'a lu
    printings = edition_printings(a.res, [c.upper() for c in rs.p["legality"]["allowedEditions"]])
    cards = {n: Card(n, v.script_for(rs.scripts, n)) for n in rs.pool}
    creature_types = {s for c in cards.values() if "Creature" in c.types for s in c.subtypes}
    with open(os.path.join(a.src, "manifest.json"), encoding="utf-8") as f:
        manifest = json.load(f)

    out_dir = os.path.join(a.res, "adventure", "Dominaria", "decks", "enemies")
    os.makedirs(out_dir, exist_ok=True)
    report = ["# Import des 156 decks ennemis", "",
              "Source : alpha_scourge_156_decks_v2. Chaque ligne indique la carte retirée, la raison et son remplaçant.", ""]
    totals = Counter()
    mana_lines = []

    for e in manifest:
        cmd = e["commander"]
        ident = v.identity(rs.scripts[cmd])
        colors = [c for c in "WUBRG" if c in ident]
        cmd_card = Card(cmd, rs.scripts[cmd])
        deck = [(d["name"], d["section"]) for d in e["deck"] if d["section"] != "commander"]
        basics = Counter()
        for d in e["deck"]:
            if d["name"] in v.BASICS:
                basics[d["name"]] += d["quantity"]
        nonbasic = [(n, s) for n, s in deck if n not in v.BASICS]
        in_deck = {n for n, _ in nonbasic} | {cmd}

        # profil du thème : types du commandant, types fréquents du deck, types cités dans le thème
        deck_types = Counter(s for n, _ in nonbasic if n in cards and "Creature" in cards[n].types
                             for s in cards[n].subtypes)
        theme_words = {w.rstrip("s") for w in re.findall(r"[A-Z][a-z]+", e.get("theme", ""))}
        theme = (cmd_card.subtypes & creature_types) | {t for t, c in deck_types.items() if c >= 3} \
            | {t for t in creature_types if t in theme_words}
        # profil de texte : mots du commandant (poids 3) et des cartes valides du deck
        profile = Counter({w: 3 for w in cmd_card.words})
        for n, _ in nonbasic:
            if n in cards and not cards[n].is_land and cards[n].ident <= ident:
                profile.update(cards[n].words)

        def legal(n):
            c = cards.get(n)
            return c is not None and n not in rs.banned and c.ident <= ident

        def pick(removed, want_tier, is_land):
            pool = [c for n, c in cards.items() if n not in in_deck and legal(n) and c.ai_ok
                    and c.is_land == is_land and tier.get(n) == want_tier and not c.name in v.BASICS]
            if is_land:
                pool = [c for c in pool if ((c.produces & ident) if colors else c.makes_mana)]
            if not pool:
                return None

            def score(c):
                s = 3 * bool(c.subtypes & theme)
                s += sum(profile[w] for w in c.words) / (4 + len(c.words)) ** 0.5 / 3
                if removed is not None:
                    s += c.kind == removed.kind
                    s -= 0.5 * abs(c.cmc - removed.cmc)
                return (-round(s, 3), hash_key(cmd, c.name))
            return min(pool, key=score).name

        def weakest_basic_color():
            src = Counter({c: 0 for c in colors})
            for n, _ in fixed:
                if n in cards and cards[n].is_land:
                    for c in cards[n].produces & ident:
                        src[c] += 1
            for b, k in basics.items():
                col = next((c for c, name in BASIC.items() if b.endswith(name)), None)
                if col in src:
                    src[col] += k
            return min(colors, key=lambda c: (src[c], c))

        changes = []
        fixed = []
        for n, sec in nonbasic:
            ai_blocked = n in cards and cards[n].ai_all and n not in AI_FIX
            if n in rs.pool and legal(n) and not ai_blocked:
                fixed.append((n, sec))
                continue
            reason = "IA ne sait pas la jouer" if ai_blocked and legal(n) else \
                "hors identité" if n in rs.pool else ("nom inventé" if v.script_for(rs.scripts, n) is None
                                                      else "hors pool (après Scourge)")
            removed = cards.get(n) or (Card(n, v.script_for(rs.scripts, n)) if v.script_for(rs.scripts, n) else None)
            is_land = sec == "land"
            want = gen_tier.get(n)
            repl = None
            full = [c for c in rs.pool if c.endswith(", " + n)]
            if len(full) == 1 and full[0] not in in_deck and legal(full[0]):
                repl, reason = full[0], "nom coupé par le générateur"
            if repl is None and not (is_land and want is None and colors):
                repl = pick(removed, want, is_land)
            if repl is None and is_land and want is None and colors:
                b = BASIC[weakest_basic_color()]
                basics[b] += 1
                changes.append((n, reason, b))
                totals[reason] += 1
                continue
            if repl is None:
                repl = pick(removed, None, is_land)
            if repl is None:
                raise SystemExit(f"{cmd} : aucun remplaçant pour {n}")
            in_deck.add(repl)
            fixed.append((repl, sec))
            changes.append((n, reason, repl))
            totals[reason] += 1

        # base de mana : la jouabilité passe avant les points (consigne du 27 oct. 2026)
        before = color_sources(fixed, basics, cards, ident)
        for old, why, new in fix_mana_base(fixed, basics, in_deck, cards, tier, ident, colors, cmd_card, legal,
                                           lambda c: hash_key(cmd, c), allow_ranked=e["level"] > 1):
            changes.append((old, why, new))
            totals["base de mana"] += 1
        after = color_sources(fixed, basics, cards, ident)
        mana_lines.append((e["number"], cmd, "".join(colors) or "C", before, after))

        # budget : se rapprocher de la cible avec les cartes non-terrain seulement
        def real_score():
            return sum(PTS.get(tier.get(n), 0) for n, _ in fixed)
        target = e["target"]
        guard = 0
        while real_score() != target and guard < 20:
            guard += 1
            delta = real_score() - target
            # retirer une carte classée non-terrain hors thème, de valeur <= delta (ou ajouter si delta < 0)
            if delta > 0:
                cands = [(n, s) for n, s in fixed if s != "land" and tier.get(n) and PTS[tier[n]] <= delta]
                if not cands:
                    break
                n, s = min(cands, key=lambda x: (bool(cards[x[0]].subtypes & theme), -PTS[tier[x[0]]], x[0]))
                repl = pick(cards[n], None, False)
                fixed[fixed.index((n, s))] = (repl, s)
                in_deck.add(repl)
                changes.append((n, f"budget ({tier[n]} retirée, score {target + delta} -> {target + delta - PTS[tier[n]]})", repl))
            else:
                # meilleur échange qui fait gagner g points (0 < g <= manque) : une carte, ou un
                # terrain de base, contre une carte de tier supérieur ; on sacrifie d'abord le hors-thème
                best = None
                tiers_by_pts = sorted(PTS.items(), key=lambda x: -x[1])
                slots = [(n, s) for n, s in fixed if s != "land"]
                for n, s in slots:
                    old = PTS.get(tier.get(n), 0)
                    for want, p in tiers_by_pts:
                        g = p - old
                        if g <= 0 or g > -delta or (best and best[0] > g):
                            continue
                        repl = pick(cards.get(n), want, False)
                        if repl is not None:
                            key = (g, not (n in cards and cards[n].subtypes & theme))
                            if best is None or key > best[0:2]:
                                best = (g, key[1], n, s, repl, want)
                            break
                if best is None:
                    break
                g, _, n, s, repl, want = best
                fixed[fixed.index((n, s))] = (repl, s)
                in_deck.add(repl)
                changes.append((n, f"budget (+{g} : {tier.get(n, 'non classée')} -> {want})", repl))

        lines = ["[metadata]", f"Name={cmd}", f"Comment=Niveau {e['level']} - {e.get('theme', '')}",
                 "[Commander]", f"1 {cmd}|{printings[cmd]}", "[Main]"]
        lines += [f"1 {n}|{printings[n]}" for n, _ in sorted(fixed)]
        lines += [f"{k} {b}|{BASIC_SET}" for b, k in sorted(basics.items()) if k > 0]
        path = os.path.join(out_dir, f"{e['number']:03d}-{slug(cmd)}.dck")
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")

        errs = rs.check(v.parse_dck(path))
        score = real_score()
        # la part des symboles est un objectif ; le plancher (ou tous les terrains en monocolore) est la règle
        floor = FLOOR.get(len(colors)) or min_sources(colors, fixed, basics, cards, cmd_card).get(colors[0] if colors else "", 0)
        short = [c for c in colors if after[c] < floor]
        status = "OK" if not errs and not short else f"À REVOIR ({errs}; sources insuffisantes : {short})"
        totals["decks"] += 1
        totals["decks modifiés"] += bool(changes)
        totals["decks à revoir"] += status != "OK"
        if changes or status != "OK":
            report.append(f"## {e['number']:03d} {cmd} — niveau {e['level']}, score {score}/{target} — {status}")
            report += [f"- {old} ({why}) → **{new}**" for old, why, new in changes]
            report.append("")

    table = ["## Sources de mana par couleur (terrains), avant → après", "",
             "| # | Commandant | Identité | Avant | Après |", "|---:|---|---|---|---|"]
    for num, cmd, ident_s, b, a2 in mana_lines:
        fmt = lambda d: " ".join(f"{c}{d[c]}" for c in ident_s if c in BASIC) or f"incolore {d['C']}"
        table.append(f"| {num:03d} | {cmd} | {ident_s} | {fmt(b)} | {fmt(a2)} |")
    report[3:3] = ["## Bilan", ""] + [f"- {k} : {n}" for k, n in sorted(totals.items())] + [""] + table + [""]
    with open(os.path.join(here, "rapport_import_decks.md"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(report) + "\n")
    for k, n in sorted(totals.items()):
        print(f"{k} : {n}")


if __name__ == "__main__":
    main()
