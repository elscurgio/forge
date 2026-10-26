"""Valide des decks Forge (.dck) contre un préréglage de campagne.

Usage :
  python validate_deck.py --res <forge-gui/res> --preset premodern-duel-commander.json deck1.dck deck2.dck ...
  python validate_deck.py --res <forge-gui/res> --preset premodern-duel-commander.json --selftest

Règles vérifiées (préréglage Duel Commander) : 1 commandant légendaire légal, 99 cartes dans le
deck principal (100 au total), singleton hors terrains de base, aucune carte hors pool ou bannie,
aucune carte d'ante, identité de couleur contenue dans celle du commandant, pas de réserve.
Pour le préréglage Premodern : taille minimale, 4 exemplaires max, réserve de 15 max.
L'identité de couleur est calculée à partir des symboles de coût et de texte des scripts Forge ;
c'est une approximation, la vérification finale reste celle de DeckFormat dans Forge.
"""
import argparse
import csv
import json
import os
import random
import re
import sys
from collections import Counter

BASIC_COLOR = {"Plains": "W", "Island": "U", "Swamp": "B", "Mountain": "R", "Forest": "G"}
BASICS = set(BASIC_COLOR) | {"Wastes"} | {f"Snow-Covered {n}" for n in BASIC_COLOR}
CARD_SECTIONS = {"cards", "promo", "borderless", "extended art", "showcase", "buy a box", "etched",
                 "special guests", "alternate art", "retro frame", "full art", "eternal", "jumpstart"}
LINE_RE = re.compile(r"^(?:\S+\s+)?(?:[CURMSLT]\s+)?(.+?)(?:\s+@.*)?$")


def edition_cards(res, codes):
    """Noms de cartes des éditions demandées (fichiers forge-gui/res/editions)."""
    wanted = {c.upper() for c in codes}
    names = set()
    for fn in os.listdir(os.path.join(res, "editions")):
        if not fn.endswith(".txt"):
            continue
        meta, cards, section = {}, set(), None
        with open(os.path.join(res, "editions", fn), encoding="utf-8") as f:
            for raw in f:
                line = raw.strip()
                if not line or line.startswith("#"):
                    continue
                if line.startswith("[") and line.endswith("]"):
                    section = line[1:-1].strip().lower()
                    continue
                if section == "metadata" and "=" in line:
                    k, v = line.split("=", 1)
                    meta[k.strip()] = v.strip()
                elif section in CARD_SECTIONS:
                    m = LINE_RE.match(line)
                    if m:
                        cards.add(m.group(1).split(" $")[0].strip())
        if meta.get("Code", "").upper() in wanted:
            names |= cards
    return names


def load_scripts(res):
    out = {}
    for root, _, files in os.walk(os.path.join(res, "cardsfolder")):
        for fn in files:
            with open(os.path.join(root, fn), encoding="utf-8", errors="replace") as f:
                txt = f.read()
            m = re.search(r"^Name:(.+)$", txt, re.M)
            if m:
                out[m.group(1).strip()] = txt
    return out


def script_for(scripts, name):
    return scripts.get(name) or scripts.get(name.split(" // ")[0].strip())


def identity(txt):
    cols = set()
    for cost in re.findall(r"^ManaCost:(.+)$", txt, re.M):
        for tok in cost.split():
            for part in tok.replace("p", "/").split("/"):
                if part in "WUBRG" and part:
                    cols.add(part)
    for oracle in re.findall(r"^Oracle:(.*)$", txt, re.M):
        for sym in re.findall(r"\{([^}]+)\}", oracle):
            for part in sym.split("/"):
                if part in ("W", "U", "B", "R", "G"):
                    cols.add(part)
    return cols


def is_ante(txt):
    return bool(re.search(r"for ante|Destination\$ Ante|Origin\$ Ante", txt))


def is_legendary_creature(txt):
    t = re.search(r"^Types:(.+)$", txt, re.M)
    return bool(t and "Legendary" in t.group(1) and "Creature" in t.group(1))


def parse_dck(path):
    sections, cur = {}, None
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line = raw.strip()
            if not line:
                continue
            if line.startswith("[") and line.endswith("]"):
                cur = line[1:-1].lower()
                sections.setdefault(cur, [])
                continue
            if cur in ("commander", "main", "sideboard"):
                m = re.match(r"^(\d+)\s+(.+?)(?:\|([^|]*))?(?:\|.*)?$", line)
                if m:
                    sections[cur].append((int(m.group(1)), m.group(2).strip()))
                    if m.group(3):  # code de l'édition de l'impression choisie
                        sections.setdefault("_sets", []).append((m.group(2).strip(), m.group(3).strip().upper()))
    return sections


class Ruleset:
    def __init__(self, res, preset_path):
        with open(preset_path, encoding="utf-8") as f:
            self.p = json.load(f)
        if "legality" in self.p:  # légalité au niveau de la carte : liste de noms générée par build_alpha_scourge_pool.py
            list_path = os.path.join(os.path.dirname(os.path.abspath(preset_path)), self.p["legality"]["cardList"])
            with open(list_path, encoding="utf-8") as f:
                self.pool = {line.strip() for line in f if line.strip()}
        else:
            self.pool = edition_cards(res, self.p["sets"]) - BASICS
        self.scripts = load_scripts(res)
        self.banned = set(self.p["bannedInDeck"])
        self.banned_cmd = set(self.p.get("bannedAsCommander", []))
        self.rules = self.p["deck"]
        self.supported = None  # liste des commandants pris en charge par l'aventure (facultative)
        if "supportedCommanders" in self.p:
            sp = self.p["supportedCommanders"]
            with open(os.path.join(os.path.dirname(os.path.abspath(preset_path)), sp["file"]), encoding="utf-8", newline="") as f:
                self.supported = {r[sp["column"]] for r in csv.DictReader(f)}

    def commander_ok(self, name):
        txt = script_for(self.scripts, name)
        if self.supported is not None and name not in self.supported:
            return False
        return (name in self.pool and txt is not None and is_legendary_creature(txt)
                and name not in self.banned and name not in self.banned_cmd)

    def all_commanders(self):
        return sorted(n for n in self.pool if self.commander_ok(n))

    def check(self, sections):
        errs = []
        r = self.rules
        cmd = sections.get("commander", [])
        main = sections.get("main", [])
        side = sections.get("sideboard", [])
        n_cmd, n_main, n_side = (sum(c for c, _ in s) for s in (cmd, main, side))
        cmd_ident = None

        if r.get("commanders", 0):
            if n_cmd != r["commanders"]:
                errs.append(f"{n_cmd} commandant(s) au lieu de {r['commanders']}")
            for _, name in cmd:
                if not self.commander_ok(name):
                    errs.append(f"commandant illégal : {name}")
                else:
                    cmd_ident = (cmd_ident or set()) | identity(script_for(self.scripts, name))
            if r.get("totalSize") and n_cmd + n_main != r["totalSize"]:
                errs.append(f"{n_cmd + n_main} cartes au total au lieu de {r['totalSize']}")
            if n_side != r.get("sideboard", 0):
                errs.append(f"réserve de {n_side} cartes (aucune permise)")
        else:
            size = r["totalSize"]["min"]
            if n_main < size:
                errs.append(f"{n_main} cartes dans le deck, minimum {size}")
            if n_side > r["sideboard"]["max"]:
                errs.append(f"réserve de {n_side} cartes, maximum {r['sideboard']['max']}")

        allowed_eds = {c.upper() for c in self.p.get("legality", {}).get("allowedEditions", [])}
        if allowed_eds:
            for name, ed in sections.get("_sets", []):
                if ed not in allowed_eds:
                    errs.append(f"impression hors des éditions autorisées ({ed}) : {name}")

        counts = Counter()
        for sec in (cmd, main, side):
            for c, name in sec:
                counts[name] += c
        max_copies = 1 if r.get("singleton") else r.get("maxCopies", 4)
        for name, c in sorted(counts.items()):
            is_basic = name in BASICS
            if is_basic:
                if name == "Wastes" or (name not in self.pool and not self._basic_in_sets(name)):
                    errs.append(f"terrain de base absent des sets du préréglage : {name}")
                if cmd_ident is not None and name in BASIC_COLOR and BASIC_COLOR[name] not in cmd_ident:
                    errs.append(f"terrain hors identité de couleur : {name}")
                if cmd_ident is not None and name.startswith("Snow-Covered ") and BASIC_COLOR.get(name[13:]) not in cmd_ident:
                    errs.append(f"terrain hors identité de couleur : {name}")
                continue
            txt = script_for(self.scripts, name)
            if name in self.banned:
                errs.append(f"carte bannie : {name}")
                continue
            if txt is not None and is_ante(txt):
                errs.append(f"carte d'ante : {name}")
                continue
            if name not in self.pool:
                errs.append(f"hors pool (carte non légale dans ce format) : {name}")
                continue
            if txt is None:
                errs.append(f"script de carte introuvable : {name}")
                continue
            if c > max_copies:
                errs.append(f"{c} exemplaires de {name} (maximum {max_copies})")
            if cmd_ident is not None and not identity(txt) <= cmd_ident:
                extra = "".join(sorted(identity(txt) - cmd_ident))
                errs.append(f"hors identité de couleur ({extra}) : {name}")
        return errs

    def _basic_in_sets(self, name):
        # les terrains de base sont retirés du pool ; on accepte les 5 de base (4ED etc.) et les neige (ICE/ALL)
        return name in BASICS and name != "Wastes"


def write_dck(path, name, commander, main):
    lines = ["[metadata]", f"Name={name}", "[Commander]", f"1 {commander}", "[Main]"]
    lines += [f"{c} {n}" for n, c in main.items()]
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def selftest(rs, tmpdir):
    """Construit un deck légal puis des variantes illégales : le validateur doit tout signaler."""
    rng = random.Random(7)
    cmds = rs.all_commanders()
    cmd = "Squee, Goblin Nabob" if "Squee, Goblin Nabob" in cmds else cmds[0]
    ident = identity(script_for(rs.scripts, cmd))
    cands = []
    for n in sorted(rs.pool):
        if n == cmd or n in rs.banned:
            continue
        t = script_for(rs.scripts, n)
        if t and not is_ante(t) and identity(t) <= ident and "Land" not in re.search(r"^Types:(.+)$", t, re.M).group(1):
            cands.append(n)
    rng.shuffle(cands)
    colors = [c for c in "WUBRG" if c in ident]
    banned_example = "Karakas" if "Karakas" in rs.banned else sorted(rs.banned)[0]
    land = {"W": "Plains", "U": "Island", "B": "Swamp", "R": "Mountain", "G": "Forest"}[colors[0]]
    spells = cands[:60]
    base = {n: 1 for n in spells}
    base[land] = 99 - len(spells)

    def run(label, mutate, expect, commander=None):
        main = dict(base)
        commander = commander or cmd
        mutate(main)
        path = os.path.join(tmpdir, "test.dck")
        write_dck(path, label, commander, main)
        errs = rs.check(parse_dck(path))
        ok = (not errs) if expect is None else any(expect in e for e in errs)
        print(f"{'OK ' if ok else 'ÉCHEC'}  {label}: {errs[:3] if errs else 'aucune erreur'}")
        return ok

    results = [
        run("deck légal", lambda m: None, None),
        run("98 cartes", lambda m: m.__setitem__(land, m[land] - 1), "cartes au total"),
        run("doublon non-base", lambda m: m.__setitem__(spells[0], 2) or m.__setitem__(land, m[land] - 1), "exemplaires"),
        run(f"carte bannie ({banned_example})", lambda m: (m.pop(spells[0]), m.__setitem__(banned_example, 1)), "bannie"),
        run("exception autorisée (Black Lotus)", lambda m: (m.pop(spells[0]), m.__setitem__("Black Lotus", 1)), None) if "Black Lotus" in rs.pool else True,
        run("carte hors pool (Goblin Guide)", lambda m: (m.pop(spells[0]), m.__setitem__("Goblin Guide", 1)), "hors pool"),
        run("carte d'ante (Jeweled Bird)", lambda m: (m.pop(spells[0]), m.__setitem__("Jeweled Bird", 1)), "ante"),
    ]
    # impression moderne : le deck est légal par ses noms, mais Sol Ring|C21 n'est pas une impression autorisée
    if "legality" in rs.p and "Sol Ring" in rs.pool:
        main = dict(base); main.pop(spells[0]); main["Sol Ring"] = 1
        path = os.path.join(tmpdir, "test_edition.dck")
        write_dck(path, "impression moderne", cmd, main)
        txt = open(path, encoding="utf-8").read().replace("1 Sol Ring", "1 Sol Ring|C21|1")
        open(path, "w", encoding="utf-8").write(txt)
        errs = rs.check(parse_dck(path))
        ok = any("impression hors des éditions" in e for e in errs)
        print(f"{'OK ' if ok else 'ÉCHEC'}  impression moderne (Sol Ring|C21): {errs[:2]}")
        results_extra = [ok]
        path2 = os.path.join(tmpdir, "test_edition2.dck")
        open(path2, "w", encoding="utf-8").write(txt.replace("Sol Ring|C21|1", "Sol Ring|LEA|1"))
        errs2 = rs.check(parse_dck(path2))
        ok2 = not any("impression" in e for e in errs2)
        print(f"{'OK ' if ok2 else 'ÉCHEC'}  impression d'origine (Sol Ring|LEA): {errs2[:2] or 'aucune erreur'}")
        results_extra.append(ok2)
    else:
        results_extra = []
    off = [c for c in "WUBRG" if c not in ident]
    if off:
        wrong = {"W": "Plains", "U": "Island", "B": "Swamp", "R": "Mountain", "G": "Forest"}[off[0]]
        results.append(run(f"terrain hors identité ({wrong})", lambda m: (m.__setitem__(land, m[land] - 1), m.__setitem__(wrong, 1)), "identité"))
        offc = next((n for n in sorted(rs.pool) if n not in rs.banned and script_for(rs.scripts, n)
                     and off[0] in identity(script_for(rs.scripts, n)) and not identity(script_for(rs.scripts, n)) & set(ident)), None)
        if offc:
            results.append(run(f"carte hors identité ({offc})", lambda m: (m.pop(spells[0]), m.__setitem__(offc, 1)), "identité"))
    results.append(run("commandant non légendaire (Llanowar Elves)", lambda m: None, "commandant illégal", commander="Llanowar Elves"))
    if rs.supported is not None:
        results.append(run("commandant légal mais non pris en charge (Liu Bei, Lord of Shu)", lambda m: None, "commandant illégal", commander="Liu Bei, Lord of Shu"))
    results += results_extra
    print(f"\n{sum(1 for r in results if r)}/{len(results)} tests réussis")
    return all(results)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", required=True)
    ap.add_argument("--preset", required=True)
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--list-commanders", action="store_true")
    ap.add_argument("decks", nargs="*")
    a = ap.parse_args()
    rs = Ruleset(a.res, a.preset)
    print(f"Préréglage : {rs.p['name']} — {len(rs.pool)} cartes dans le pool, {len(rs.banned)} noms bannis")
    if a.list_commanders:
        print("\n".join(rs.all_commanders()))
        return
    if a.selftest:
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            sys.exit(0 if selftest(rs, d) else 1)
    bad = 0
    for path in a.decks:
        errs = rs.check(parse_dck(path))
        print(("OK   " if not errs else "ERREUR ") + path)
        for e in errs:
            print("   -", e)
        bad += bool(errs)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
