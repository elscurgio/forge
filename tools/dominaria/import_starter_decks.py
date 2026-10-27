"""Importe les cinq decks de départ de l'utilisateur (source/starterdecks) dans le plan Dominaria.

Chaque fiche 0N_mono_X_nom.md contient deux blocs ```text : le commandant, puis les 99 cartes.
Le deck est écrit dans decks/starter/commanderprecon/<Titre>.dck (impression de la première
édition autorisée) et la config du plan fait pointer commanderDecks vers lui, pour chaque
difficulté : en mode Commander, le joueur choisit sa couleur, donc l'un des cinq decks.

Usage : python import_starter_decks.py [--res forge-gui/res]
"""
import argparse
import glob
import json
import os
import re
import sys

from dominaria_common import edition_printings

BASIC_SET = "4ED"
BASICS = {"Plains", "Island", "Swamp", "Mountain", "Forest"}


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()
    plane = os.path.join(a.res, "adventure", "Dominaria")
    config_path = os.path.join(plane, "config.json")
    with open(config_path, encoding="utf-8") as f:
        config = json.load(f)
    printings = edition_printings(a.res, [c.upper() for c in config["allowedEditions"]])
    out_dir = os.path.join(plane, "decks", "starter", "commanderprecon")
    os.makedirs(out_dir, exist_ok=True)

    decks = {}
    for path in sorted(glob.glob(os.path.join(here, "source", "starterdecks", "0[1-5]_mono_*.md"))):
        color = os.path.basename(path).split("_")[2]
        text = open(path, encoding="utf-8").read()
        title = re.search(r"^# .+? — (.+)$", text, re.M).group(1).replace("’", "'").strip()
        blocks = re.findall(r"```text\n(.*?)```", text, re.S)
        cards = [re.findall(r"^(\d+) (.+?)\s*$", b, re.M) for b in blocks[:2]]
        (_, commander), = cards[0]
        lines = ["[metadata]", f"Name={title}", "[Commander]", f"1 {commander}|{printings[commander]}", "[Main]"]
        for qty, name in cards[1]:
            lines.append(f"{qty} {name}|{BASIC_SET if name in BASICS else printings[name]}")
        rel = f"decks/starter/commanderprecon/{title}.dck"
        with open(os.path.join(plane, rel), "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")
        decks[color] = rel
        print(f"{color} {commander} : {rel} ({sum(int(q) for q, _ in cards[1])} cartes + commandant)")

    for diff in config["difficulties"]:
        diff["commanderDecks"] = dict(decks)
    with open(config_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(config, f, indent=2, ensure_ascii=False)


if __name__ == "__main__":
    main()
