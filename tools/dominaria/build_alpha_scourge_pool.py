"""Régénère les données du format Alpha–Scourge Commander depuis forge-gui/res.

Produit, à côté de ce script :
  alpha_scourge_editions.csv     les 50 éditions autorisées (47 sets + 3 promos)
  alpha_scourge_legal_cards.txt  les cartes légales (hors terrains de base), triées
  commanders_alpha_scourge.csv   les créatures légendaires du pool (name, identity, set)

Les éditions et les cartes bannies viennent de alpha-scourge-commander.json ; l'ante est
retirée par la règle (texte de mise dans le script de la carte). Ne touche pas à
commanders_supported.csv (les 156 commandants pris en charge, liste de l'utilisateur).

Usage : python build_alpha_scourge_pool.py [--res forge-gui/res]
"""
import argparse
import csv
import json
import os
import re
import sys

from make_provisional_starters import CARD_LINE, identity, load_scripts

BASICS = {"Plains", "Island", "Swamp", "Mountain", "Forest", "Wastes"} | {
    f"Snow-Covered {n}" for n in ("Plains", "Island", "Swamp", "Mountain", "Forest")}
PROMOS = {"DRC94", "PHPR", "PRED"}  # promos d'avant 2003, sans boosters
ANTE = re.compile(r"for ante|Destination\$ Ante|Origin\$ Ante")


def read_editions(res, codes):
    """Code -> (métadonnées, noms des cartes de la section [cards])."""
    out = {}
    for fn in os.listdir(os.path.join(res, "editions")):
        if not fn.endswith(".txt"):
            continue
        meta, names, section = {}, [], None
        with open(os.path.join(res, "editions", fn), encoding="utf-8") as f:
            for raw in f:
                line = raw.strip()
                if line.startswith("[") and line.endswith("]"):
                    section = line[1:-1].lower()
                elif section == "metadata" and "=" in line:
                    k, v = line.split("=", 1)
                    meta[k.strip()] = v.strip()
                elif section == "cards":
                    m = CARD_LINE.match(line)
                    if m:
                        names.append(m.group(1).split(" $")[0].strip())
        code = meta.get("Code", "").upper()
        if code in codes:
            out[code] = (meta, names)
    return out


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()
    with open(os.path.join(here, "alpha-scourge-commander.json"), encoding="utf-8") as f:
        preset = json.load(f)
    codes = [c.upper() for c in preset["legality"]["allowedEditions"]]
    banned = set(preset["bannedInDeck"])

    editions = read_editions(a.res, set(codes))
    missing = [c for c in codes if c not in editions]
    if missing:
        raise SystemExit(f"éditions absentes de {a.res}/editions : {missing}")
    by_date = sorted(codes, key=lambda c: (editions[c][0].get("Date", ""), codes.index(c)))

    with open(os.path.join(here, "alpha_scourge_editions.csv"), "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["code", "edition", "date", "type", "boosters"])
        for c in by_date:
            meta = editions[c][0]
            w.writerow([c, meta.get("Name", ""), meta.get("Date", ""), meta.get("Type", ""),
                        "non" if c in PROMOS else "oui"])

    first_set = {}  # carte -> première édition (par date) qui l'imprime
    for c in by_date:
        for name in editions[c][1]:
            first_set.setdefault(name, c)
    scripts = load_scripts(a.res)
    all_cards = set(first_set) - BASICS
    ante = {n for n in all_cards if n in scripts and ANTE.search(scripts[n])}
    legal = sorted(all_cards - banned - ante)
    with open(os.path.join(here, "alpha_scourge_legal_cards.txt"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(legal) + "\n")

    commanders = []
    for name in legal:
        txt = scripts.get(name)
        types = re.search(r"^Types:(.+)$", txt, re.M).group(1) if txt else ""
        if "Legendary" in types and "Creature" in types:
            ident = "".join(c for c in "WUBRG" if c in identity(txt)) or "C"
            commanders.append((name, ident, first_set[name].lower()))
    with open(os.path.join(here, "commanders_alpha_scourge.csv"), "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["name", "identity", "set"])
        w.writerows(commanders)

    print(f"{len(by_date)} éditions, {len(all_cards)} cartes uniques hors terrains de base")
    print(f"retirées : {len(banned & all_cards)} bannies, {len(ante)} d'ante ({', '.join(sorted(ante))})")
    print(f"pool légal : {len(legal)} cartes ; commandants éligibles : {len(commanders)}")


if __name__ == "__main__":
    main()
