"""Inventory of a bloc's cards for the Career AI work.

Reads the bloc's edition files and card scripts, and counts how many copies of each card the Career AI decks play
(the bloc's precons in res/quest/precons and the historical lists in res/career/<bloc>/opponents). Writes one CSV row
per card and prints the dead copies: copies of cards marked AI:RemoveDeck:All, which the AI never casts.

Usage: python -I docs/career-ai/tools/inventory.py [--res forge-gui/res] [--bloc invasion]
       [--sets Invasion,Planeshift,Apocalypse] [--out docs/career-ai/inventaire-invasion.csv]
"""
import argparse
import collections
import csv
import os
import re

BASICS = {"Plains", "Island", "Swamp", "Mountain", "Forest", "Wastes"}
EDITION_LINE = re.compile(r"^\S+\s+([A-Z])\s+(.+?)(\s+@.*)?$")


def read(path):
    with open(path, encoding="utf8", errors="ignore") as f:
        return f.read()


def bloc_cards(res, sets):
    """Card name -> (set codes in bloc order, rarity of the first printing)."""
    cards = {}
    for edition in sets:
        text = read(os.path.join(res, "editions", edition + ".txt"))
        code = re.search(r"^Code=(\S+)", text, re.M).group(1)
        section = text.split("[cards]")[1].split("\n[")[0]
        for line in section.splitlines():
            m = EDITION_LINE.match(line.strip())
            if not m or m.group(2) in BASICS:
                continue
            name = m.group(2).strip()
            codes, rarity = cards.get(name, ([], m.group(1)))
            if code not in codes:
                codes.append(code)
            cards[name] = (codes, rarity)
    return cards


def card_scripts(res):
    """Full card name ("Fire // Ice" for split cards) -> (script path, script text)."""
    scripts = {}
    root = os.path.join(res, "cardsfolder")
    for folder, _, files in os.walk(root):
        for f in files:
            path = os.path.join(folder, f)
            text = read(path)
            names = re.findall(r"^Name:(.*)$", text, re.M)
            if not names:
                continue
            scripts[names[0].strip()] = (path, text)
            if len(names) > 1:
                scripts[" // ".join(n.strip() for n in names)] = (path, text)
    return scripts


def script_fields(text):
    first = lambda key: (re.search(r"^%s:(.*)$" % key, text, re.M) or [None, ""])[1].strip()
    values = lambda pattern: sorted(set(re.findall(pattern, text, re.M)))
    keywords = sorted({k.split(":")[0].strip() for k in re.findall(r"^K:(.*)$", text, re.M)})
    oracle = " || ".join(o.strip() for o in re.findall(r"^Oracle:(.*)$", text, re.M))
    return {
        "remAll": "AI:RemoveDeck:All" in text,
        "remRandom": "AI:RemoveDeck:Random" in text,
        "type": first("Types"),
        "cost": first("ManaCost"),
        "apis": " ".join(values(r"\b(?:SP|AB|DB)\$\s*(\w+)")),
        "triggers": " ".join(values(r"^T:Mode\$\s*(\w+)")),
        "statics": " ".join(values(r"^S:Mode\$\s*(\w+)")),
        "keywords": " ".join(keywords),
        "ailogic": " ".join(values(r"AILogic\$\s*([^|\n]+?)\s*(?:\||$)")),
        "oracle": oracle,
    }


def ai_decks(res, bloc, set_codes):
    """Deck files the Career AI pilots: the bloc's precons, then the historical lists."""
    precons = os.path.join(res, "quest", "precons")
    for f in sorted(os.listdir(precons)):
        if f.endswith(".dck"):
            path = os.path.join(precons, f)
            m = re.search(r"^Set=(\S+)", read(path), re.M)
            if m and m.group(1) in set_codes:
                yield "precon", path
    opponents = os.path.join(res, "career", bloc, "opponents")
    for folder, _, files in os.walk(opponents):
        for f in sorted(files):
            if f.endswith(".dck"):
                yield os.path.basename(folder), os.path.join(folder, f)


def main_deck(path):
    """Card name -> copies in the deck's main section."""
    copies = collections.Counter()
    section = ""
    for line in read(path).splitlines():
        line = line.strip()
        if line.startswith("["):
            section = line.lower()
        elif section == "[main]":
            m = re.match(r"^(\d+)\s+([^|]+)", line)
            if m:
                copies[m.group(2).strip()] += int(m.group(1))
    return copies


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--res", default="forge-gui/res")
    parser.add_argument("--bloc", default="invasion")
    parser.add_argument("--sets", default="Invasion,Planeshift,Apocalypse")
    parser.add_argument("--out", default="docs/career-ai/inventaire-invasion.csv")
    args = parser.parse_args()

    cards = bloc_cards(args.res, args.sets.split(","))
    scripts = card_scripts(args.res)
    set_codes = {c for codes, _ in cards.values() for c in codes}

    copies = collections.Counter()
    decks = collections.defaultdict(set)
    for pool, path in ai_decks(args.res, args.bloc, set_codes):
        deck = pool + "/" + os.path.splitext(os.path.basename(path))[0]
        for name, n in main_deck(path).items():
            copies[name] += n
            decks[name].add(deck)

    columns = ["name", "sets", "rarity", "remAll", "remRandom", "type", "cost", "apis", "triggers", "statics",
               "keywords", "ailogic", "aiCopies", "aiDecks", "path", "oracle"]
    rows, missing = [], []
    for name, (codes, rarity) in cards.items():
        if name not in scripts:
            missing.append(name)
            continue
        path, text = scripts[name]
        row = {"name": name, "sets": " ".join(codes), "rarity": rarity, **script_fields(text),
               "aiCopies": copies[name], "aiDecks": len(decks[name]),
               "path": os.path.relpath(path).replace(os.sep, "/")}
        rows.append(row)

    with open(args.out, "w", encoding="utf8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=columns)
        writer.writeheader()
        writer.writerows(rows)

    marked = [r for r in rows if r["remAll"]]
    dead = sorted((r for r in marked if r["aiCopies"]), key=lambda r: -r["aiCopies"])
    print("%d cards, %d AI:RemoveDeck:All, %d AI:RemoveDeck:Random only" % (
        len(rows), len(marked), sum(1 for r in rows if r["remRandom"] and not r["remAll"])))
    print("%d dead copies of %d cards in Career AI decks" % (sum(r["aiCopies"] for r in dead), len(dead)))
    for r in dead:
        print("  %3d  %-28s %d decks" % (r["aiCopies"], r["name"], r["aiDecks"]))
    if missing:
        print("No script for: " + ", ".join(missing))


if __name__ == "__main__":
    main()
