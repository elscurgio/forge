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
from make_provisional_starters import edition_printings

PTS = {"S+": 5, "S": 4, "A": 3, "B": 2, "C": 1}
BASIC = {"W": "Plains", "U": "Island", "B": "Swamp", "R": "Mountain", "G": "Forest"}
BASIC_SET = "4ED"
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
        produced = set()
        for sym in re.findall(r"Add \{([^}]+)\}", " ".join(re.findall(r"^Oracle:(.*)$", self.txt, re.M))):
            produced |= {p for p in sym.split("/") if p in "WUBRG"}
        if re.search(r"one mana of any color|mana of any color", self.txt):
            produced |= set("WUBRG")
        self.produces = produced
        self.makes_mana = bool(produced) or bool(re.search(r"Add \{C\}|Add \{1\}|mana of any", self.txt))
        oracle = " ".join(re.findall(r"^Oracle:(.*)$", self.txt, re.M)).replace(name, "")
        self.words = {w for w in re.findall(r"[a-z]{4,}", oracle.lower()) if w not in STOPWORDS} | self.subtypes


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
            if n in cards and not cards[n].is_land and v.identity(cards[n].txt) <= ident:
                profile.update(cards[n].words)

        def legal(n):
            c = cards.get(n)
            return c is not None and n not in rs.banned and v.identity(c.txt) <= ident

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
            if n in rs.pool and legal(n):
                fixed.append((n, sec))
                continue
            reason = "hors identité" if n in rs.pool else ("nom inventé" if v.script_for(rs.scripts, n) is None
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

        # budget : ramener le score réel exactement à la cible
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
                slots = [(n, s) for n, s in fixed] + [(b, "basic") for b, k in basics.items() if k > 0]
                for n, s in slots:
                    old = PTS.get(tier.get(n), 0)
                    for want, p in tiers_by_pts:
                        g = p - old
                        if g <= 0 or g > -delta or (best and best[0] > g):
                            continue
                        repl = pick(cards.get(n), want, s in ("land", "basic"))
                        if repl is not None:
                            key = (g, not (n in cards and cards[n].subtypes & theme))
                            if best is None or key > best[0:2]:
                                best = (g, key[1], n, s, repl, want)
                            break
                if best is None:
                    break
                g, _, n, s, repl, want = best
                if s == "basic":
                    basics[n] -= 1
                    fixed.append((repl, "land"))
                else:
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
        status = "OK" if not errs and score == target else f"À REVOIR (score {score}/{target}; {errs})"
        totals["decks"] += 1
        totals["decks modifiés"] += bool(changes)
        totals["decks à revoir"] += status != "OK"
        if changes or status != "OK":
            report.append(f"## {e['number']:03d} {cmd} — niveau {e['level']}, score {score}/{target} — {status}")
            report += [f"- {old} ({why}) → **{new}**" for old, why, new in changes]
            report.append("")

    report[3:3] = ["## Bilan", ""] + [f"- {k} : {n}" for k, n in sorted(totals.items())] + [""]
    with open(os.path.join(here, "rapport_import_decks.md"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(report) + "\n")
    for k, n in sorted(totals.items()):
        print(f"{k} : {n}")


if __name__ == "__main__":
    main()
