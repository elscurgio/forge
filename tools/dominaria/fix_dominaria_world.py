"""Répare les références cassées du monde de Dominaria, héritées de Realm of Legends.

Rien de neuf n'est conçu (décision de l'utilisateur du 27 oct. 2026 : rendre fonctionnel) :
1. objets cités mais absents du plan : repris de common/world/items.json quand ils y existent ;
2. étiquettes de lieux attendues par les quêtes, ajoutées aux lieux qui correspondent sans
   ambiguïté (grottes et repaires : Cave, Dungeon, Hostile ; repaires phyrexians : Phyrexian ;
   Teferi's Hideout : Teferi ; Frostbitten Cavern : Quest_FrostbittenCavern) ;
3. quêtes dont un lieu cible n'existe toujours pas dans ce monde : retirées, ainsi que les quêtes
   qui en dépendent (prerequisiteIDs) ;
4. cartes .tmx : boutiques absentes retirées des listes, ennemi « Edgar » -> « High Vampire ».

À lancer avant clean_dominaria_rewards.py (qui transforme en or les objets restés absents).
Usage : python fix_dominaria_world.py [--res forge-gui/res]
"""
import argparse
import json
import os
import re
import sys

POI_TAGS_BY_TYPE = {"cave": ["Cave", "Dungeon", "Hostile"], "sidebosseasy": ["Dungeon", "Hostile"],
                    "sidebossmoderate": ["Dungeon", "Hostile"], "sidebosshard": ["Dungeon", "Hostile"]}
POI_TAGS_BY_NAME = {
    "Teferi's Hideout": ["Teferi"], "Frostbitten Cavern": ["Quest_FrostbittenCavern"],
    "Old Phyrexia Holdout": ["Phyrexian"], "Elesh Norn's Basilica": ["Phyrexian"], "Urabrask's Furnace": ["Phyrexian"],
    "Sheoldred's Stronghold": ["Phyrexian"], "Lab of Jin-Gitaxias": ["Phyrexian"], "Vorinclex's Maze": ["Phyrexian"],
}
ENEMY_RENAME = {"Edgar": "High Vampire"}


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()
    adv = os.path.join(a.res, "adventure")
    world = os.path.join(adv, "Dominaria", "world")
    report = []

    def load(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)

    def save(path, data):
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)

    # 1. objets repris de common
    items = load(os.path.join(world, "items.json"))
    have = {i["name"] for i in items}
    common = {i["name"]: i for i in load(os.path.join(adv, "common", "world", "items.json"))}
    cited = set()
    for root, _, files in os.walk(os.path.join(adv, "Dominaria")):
        for fn in files:
            if fn.endswith((".json", ".tmx")):
                with open(os.path.join(root, fn), encoding="utf-8") as f:
                    text = f.read().replace("&quot;", '"')
                cited |= set(re.findall(r'"(?:itemName|addItem|removeItem|item)"\s*:\s*"([^"]+)"', text))
                for lst in re.findall(r'"(?:itemNames|startItems|equipment)"\s*:\s*\[([^\]]*)\]', text):
                    cited |= set(re.findall(r'"([^"]+)"', lst))
    with open(os.path.join(adv, "common", "maps", "obj", "arena.tx"), encoding="utf-8") as f:
        cited |= set(re.findall(r'"itemName"\s*:\s*"([^"]+)"', f.read().replace("&quot;", '"')))
    copied = sorted(n for n in cited - have if n in common)
    items += [common[n] for n in copied]
    save(os.path.join(world, "items.json"), items)
    report.append(f"Objets repris de common : {copied}")

    # 1b. ennemis de l'arène commune absents partout : créés avec le deck d'un commandant blanc de niveau 2
    enemies_path = os.path.join(world, "enemies.json")
    enemies = load(enemies_path)
    names = {e["name"] for e in enemies}
    with open(os.path.join(adv, "common", "maps", "obj", "arena.tx"), encoding="utf-8") as f:
        pool = re.search(r"enemyPool&quot;:\[(.*?)\]", f.read(), re.S)
    arena_pool = set(re.findall(r"&quot;([^&]+)&quot;", pool.group(1))) if pool else set()
    model = min((e for e in enemies if e["deck"][0].startswith("decks/enemies/") and e.get("colors") == "W"
                 and e.get("difficulty") == 0.5), key=lambda e: e["name"])
    created = []
    for n in sorted(arena_pool - names):
        sprite = {"Cat": "sprites/enemy/beast/cat/cat.atlas"}.get(n, "sprites/enemy/humanoid/conjurer.atlas")
        enemies.append({"name": n, "sprite": sprite, "deck": list(model["deck"]), "ai": "", "speed": 45, "life": 20,
                        "rewards": [r for r in model["rewards"] if r.get("type") in ("card", "deckCard")],
                        "colors": "W", "spawnRate": 0})
        created.append(n)
    save(enemies_path, enemies)
    report.append(f"Ennemis d'arène créés (deck de {model['name']}) : {created}")

    # 2. étiquettes de lieux
    pois = load(os.path.join(world, "points_of_interest.json"))
    for p in pois:
        tags = set(p.get("questTags") or [])
        add = set(POI_TAGS_BY_TYPE.get(p["type"], [])) | set(POI_TAGS_BY_NAME.get(p["name"], []))
        if add - tags:
            p["questTags"] = sorted(tags | add)
    save(os.path.join(world, "points_of_interest.json"), pois)
    poi_tags = {t for p in pois for t in p.get("questTags") or []}

    # 3. quêtes sans lieu possible
    quests = load(os.path.join(world, "quests.json"))
    dead = {q["id"] for q in quests if any(set(st.get("POITags") or []) - poi_tags for st in q.get("stages", []))}
    changed = True
    while changed:  # retirer aussi les quêtes qui dépendent d'une quête retirée
        changed = False
        for q in quests:
            if q["id"] not in dead and set(q.get("prerequisiteIDs") or []) & dead:
                dead.add(q["id"])
                changed = True
    removed = [f'{q["id"]} {q["name"]}' for q in quests if q["id"] in dead]
    quests = [q for q in quests if q["id"] not in dead]
    # retirer aussi les dialogues qui lancent une quête retirée (issueQuest)
    def strip_issue(node):
        if isinstance(node, dict):
            if str(node.get("issueQuest", "")) in {str(d) for d in dead}:
                node.pop("issueQuest")
            for v in node.values():
                strip_issue(v)
        elif isinstance(node, list):
            for x in node:
                strip_issue(x)
    strip_issue(quests)
    save(os.path.join(world, "quests.json"), quests)
    report.append(f"Quêtes retirées (lieu absent de ce monde) : {removed}")

    # 4. cartes .tmx
    shops = {s["name"] for s in load(os.path.join(world, "shops.json"))}
    fixes = 0
    issue_refs = 0
    for root, _, files in os.walk(os.path.join(adv, "Dominaria", "maps")):
        for fn in files:
            if not fn.endswith(".tmx"):
                continue
            path = os.path.join(root, fn)
            with open(path, encoding="utf-8", newline="") as f:
                text = f.read()
            new = text

            def shop_list(m):
                names = [x.strip() for x in m.group(2).split(",") if x.strip()]
                kept = [x for x in names if x in shops]
                return f'{m.group(1)}value="{",".join(kept or names)}"'
            new = re.sub(r'(<property name="\w+ShopList" )value="([^"]*)"', shop_list, new)
            for old, repl in ENEMY_RENAME.items():
                new = new.replace(f'name="enemy" value="{old}"', f'name="enemy" value="{repl}"')
            for d in dead:
                issue_refs += len(re.findall(rf'&quot;issueQuest&quot;\s*:\s*&quot;?{d}&quot;?', new))
            if new != text:
                fixes += 1
                with open(path, "w", encoding="utf-8", newline="") as f:
                    f.write(new)
    report.append(f"Fichiers .tmx corrigés (boutiques, ennemi renommé) : {fixes}")
    report.append(f"Dialogues de cartes qui lancent une quête retirée : {issue_refs} (le jeu ignore une quête inconnue)")
    for line in report:
        print(line)


if __name__ == "__main__":
    main()
