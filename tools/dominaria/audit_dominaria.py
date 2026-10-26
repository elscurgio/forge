"""Audit des sources de cartes du plan Dominaria.

Parcourt les données du plan (shops, enemies, quests, items, cartes .tmx, decks de départ) et
liste chaque carte nommée (cardName, sourceDeck) hors du pool Alpha–Scourge, ainsi que chaque
édition demandée (editions) hors des éditions autorisées. Au moment de l'exécution, Forge retire
déjà ces cartes des récompenses (RewardData.restrictToAllowedEditions) : ce rapport sert à nettoyer
les données (étape 4 du plan) et à vérifier que les decks de départ sont propres.

Usage : python audit_dominaria.py [--res forge-gui/res] [--details]
Code de sortie 1 si un deck de départ contient une carte hors pool.
"""
import argparse
import html
import json
import os
import re
import sys
from collections import Counter, defaultdict

from make_provisional_starters import edition_printings

BASICS = {"Plains", "Island", "Swamp", "Mountain", "Forest"}
REWARD_PROP = re.compile(r'<property name="reward">(.*?)</property>', re.S)
DCK_LINE = re.compile(r"^(\d+)\s+(.+?)(?:\|.*)?$")


def walk(node, found):
    """Collecte (clé, valeur) pour cardName, sourceDeck, editions et deck dans un arbre JSON."""
    if isinstance(node, dict):
        for k, v in node.items():
            if k in ("cardName", "sourceDeck") and isinstance(v, str) and v:
                found.append((k, v))
            elif k in ("editions", "deck") and isinstance(v, list):
                found.extend((k, x) for x in v if isinstance(x, str))
            else:
                walk(v, found)
    elif isinstance(node, list):
        for x in node:
            walk(x, found)


def dck_cards(path):
    cards, section = [], None
    with open(path, encoding="utf-8", errors="replace") as f:
        for raw in f:
            line = raw.strip()
            if line.startswith("[") and line.endswith("]"):
                section = line[1:-1].lower()
            elif section in ("commander", "main", "sideboard"):
                m = DCK_LINE.match(line)
                if m:
                    cards.append(m.group(2).strip())
    return cards


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    ap.add_argument("--details", action="store_true", help="liste chaque carte hors pool")
    a = ap.parse_args()
    plane = os.path.join(a.res, "adventure", "Dominaria")
    with open(os.path.join(plane, "config.json"), encoding="utf-8") as f:
        config = json.load(f)
    allowed = {c.upper() for c in config["allowedEditions"]}
    pool = (set(edition_printings(a.res, sorted(allowed))) - set(config["restrictedCards"])) | BASICS

    out_of_pool = defaultdict(Counter)   # source -> carte -> occurrences
    bad_editions = defaultdict(Counter)
    checked = Counter()

    def check_card(source, name):
        name = name.split("|")[0].strip()
        checked[source] += 1
        if name not in pool:
            out_of_pool[source][name] += 1

    def check_found(source, found):
        for key, value in found:
            if key == "cardName":
                check_card(source, value)
            elif key == "editions":
                if value.upper() not in allowed:
                    bad_editions[source][value] += 1
            elif value.endswith(".dck"):  # sourceDeck ou deck d'ennemi
                path = os.path.join(plane, value)
                if not os.path.exists(path):
                    path = os.path.join(a.res, "adventure", "common", value)
                if os.path.exists(path):
                    for name in dck_cards(path):
                        check_card(source + " (decks)", name)

    for name in ("shops.json", "quests.json", "items.json"):
        with open(os.path.join(plane, "world", name), encoding="utf-8") as f:
            found = []
            walk(json.load(f), found)
            check_found(name, found)
    with open(os.path.join(plane, "world", "enemies.json"), encoding="utf-8") as f:
        enemies = json.load(f)
    rewards, decks = [], []
    for e in enemies:
        walk(e.get("rewards", []), rewards)
        decks.extend(("deck", d) for d in e.get("deck", []))
    check_found("enemies.json (récompenses)", rewards)
    check_found("enemies.json (decks ennemis)", decks)
    for root, _, files in os.walk(os.path.join(plane, "maps")):
        for fn in files:
            if fn.endswith(".tmx"):
                with open(os.path.join(root, fn), encoding="utf-8") as f:
                    for prop in REWARD_PROP.findall(f.read()):
                        found = []
                        try:
                            walk(json.loads(html.unescape(prop)), found)
                        except json.JSONDecodeError:
                            continue
                        check_found("maps (*.tmx)", found)
    starters = os.path.join(plane, "decks", "starter")
    for root, _, files in os.walk(starters):
        for fn in files:
            if fn.endswith(".dck"):
                for name in dck_cards(os.path.join(root, fn)):
                    check_card("decks de départ", name)

    print(f"Pool : {len(pool)} noms (terrains de base compris), {len(allowed)} éditions autorisées\n")
    for source in sorted(checked):
        bad = out_of_pool.get(source, Counter())
        print(f"{source:32} {checked[source]:6} cartes vérifiées, {sum(bad.values()):6} hors pool ({len(bad)} noms)")
        if a.details:
            for name, n in bad.most_common():
                print(f"      {n:4} × {name}")
    for source, eds in sorted(bad_editions.items()):
        print(f"{source:32} éditions hors liste : {', '.join(sorted(eds))}")
    raise SystemExit(1 if out_of_pool.get("decks de départ") else 0)


if __name__ == "__main__":
    main()
