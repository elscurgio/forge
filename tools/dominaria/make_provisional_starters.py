"""Decks de départ PROVISOIRES du plan Dominaria (Alpha–Scourge Commander).

Ils servent seulement à tester le flux de création de partie, en attendant les consignes de
l'utilisateur : un commandant pris en charge par couleur, 60 sorts tirés au hasard (graine fixe)
dans le pool et l'identité de couleur, puis des terrains de base. Aucun thème.

Usage : python make_provisional_starters.py [--res forge-gui/res]
Le pool est lu dans la config du plan : allowedEditions, moins restrictedCards.
"""
import argparse
import json
import os
import random
import re
import sys

COMMANDERS = {  # couleur -> (nom du fichier, commandant)
    "W": ("Provisoire Blanc", "Pianna, Nomad Captain"),
    "U": ("Provisoire Bleu", "Arcanis the Omnipotent"),
    "B": ("Provisoire Noir", "Visara the Dreadful"),
    "R": ("Provisoire Rouge", "Squee, Goblin Nabob"),
    "G": ("Provisoire Vert", "Kaysa"),
}
BASIC = {"W": "Plains", "U": "Island", "B": "Swamp", "R": "Mountain", "G": "Forest"}
BASIC_SET = "4ED"
SPELLS = 60
CARD_LINE = re.compile(r"^(?:\S+\s+)?(?:[CURMSLT]\s+)?(.+?)(?:\s+@.*)?$")


def edition_printings(res, codes):
    """Nom de carte -> première édition autorisée (dans l'ordre de la liste) qui l'imprime."""
    by_code = {}
    for fn in os.listdir(os.path.join(res, "editions")):
        if not fn.endswith(".txt"):
            continue
        code, names, section = None, [], None
        with open(os.path.join(res, "editions", fn), encoding="utf-8") as f:
            for raw in f:
                line = raw.strip()
                if line.startswith("[") and line.endswith("]"):
                    section = line[1:-1].lower()
                elif section == "metadata" and line.startswith("Code="):
                    code = line[5:].strip().upper()
                elif section == "cards":
                    m = CARD_LINE.match(line)
                    if m:
                        names.append(m.group(1).split(" $")[0].strip())
        if code in codes:
            by_code[code] = names
    first = {}
    for code in codes:
        for name in by_code.get(code, []):
            first.setdefault(name, code)
    return first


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


def identity(txt):
    cols = set()
    for cost in re.findall(r"^ManaCost:(.+)$", txt, re.M):
        cols |= set(re.findall(r"[WUBRG]", cost))
    for oracle in re.findall(r"^Oracle:(.*)$", txt, re.M):
        for sym in re.findall(r"\{([^}]+)\}", oracle):
            cols |= {p for p in sym.split("/") if p in ("W", "U", "B", "R", "G")}
    return cols


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()
    plane = os.path.join(a.res, "adventure", "Dominaria")
    with open(os.path.join(plane, "config.json"), encoding="utf-8") as f:
        config = json.load(f)
    printings = edition_printings(a.res, [c.upper() for c in config["allowedEditions"]])
    banned = set(config["restrictedCards"])
    scripts = load_scripts(a.res)
    out_dir = os.path.join(plane, "decks", "starter", "commanderprecon")
    os.makedirs(out_dir, exist_ok=True)

    for color, (filename, commander) in COMMANDERS.items():
        rng = random.Random("dominaria-" + color)
        spells = []
        for name in sorted(printings):
            txt = scripts.get(name)
            if txt is None or name in banned or name == commander:
                continue
            types = re.search(r"^Types:(.+)$", txt, re.M).group(1)
            if "Land" in types or "Conspiracy" in types or "Scheme" in types:
                continue
            if identity(txt) <= {color}:
                spells.append(name)
        rng.shuffle(spells)
        spells = sorted(spells[:SPELLS])
        lines = ["[metadata]", f"Name={filename}", "[Commander]", f"1 {commander}|{printings[commander]}", "[Main]"]
        lines += [f"1 {n}|{printings[n]}" for n in spells]
        lines.append(f"{99 - len(spells)} {BASIC[color]}|{BASIC_SET}")
        path = os.path.join(out_dir, filename + ".dck")
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")
        print(f"{path}: {commander}, {len(spells)} sorts")


if __name__ == "__main__":
    main()
