"""Ennemis du plan Dominaria : un ennemi par commandant pris en charge (156).

Lit les decks importés (decks/enemies/*.dck, voir import_enemy_decks.py) et leur niveau
(manifest.json de alpha_scourge_156_decks_v2), puis :
- ajoute ou remplace dans world/enemies.json un ennemi par commandant, au nom complet du
  commandant ; les autres ennemis de Realm of Legends restent (cartes et donjons y renvoient) ;
- remplit la liste d'ennemis de chaque biome : un commandant de une ou deux couleurs va dans le
  biome de chacune de ses couleurs, un commandant incolore ou de trois couleurs ou plus dans le
  biome « colorless » (les terres désolées).

Niveau du deck -> difficulty (rang du joueur, PlayerStatistic.rank) :
  1 et 2 dès le départ (0 et 0,5), 3 après 20 victoires (1), 4 après 60 (2), 5 après 150 (3).

Usage : python build_dominaria_enemies.py --src E:/forge_git/alpha_scourge_156_decks_v2 [--res forge-gui/res]
"""
import argparse
import hashlib
import json
import os
import re
import sys
from collections import Counter

import validate_deck as v

DIFFICULTY = {1: 0, 2: 0.5, 3: 1, 4: 2, 5: 3}
BIOME = {"W": "white", "U": "blue", "B": "black", "R": "red", "G": "green"}
QUEST_TAGS = {"Elf": "Elf", "Goblin": "Goblin", "Merfolk": "Merfolk", "Soldier": "Soldier", "Human": "Human",
              "Zombie": "Undead", "Skeleton": "Undead", "Vampire": "Undead", "Shade": "Undead"}
# type de créature -> sprite (sprites/enemy/...), du plus précis au plus général
SPRITES = {
    "Sliver": "aberration/sliver_queen", "Dragon": "dragon/dragon", "Angel": "celestial/angel_1",
    "Vampire": "undead/vampire", "Zombie": "undead/zombie", "Skeleton": "undead/skeleton",
    "Shade": "undead/shade", "Demon": "fiend/demon", "Horror": "monstrosity/flesh_horror",
    "Nightmare": "fiend/nightmare", "Gorgon": "monstrosity/gorgone", "Griffin": "monstrosity/griffin",
    "Golem": "construct/golem", "Elemental": "elemental/earthelemental", "Treefolk": "elemental/walkingleef",
    "Serpent": "beast/reptile/big_snake", "Octopus": "beast/ocean/octopus", "Cat": "beast/cat/lion",
    "Insect": "beast/insect/scarab", "Faerie": "fey/pixie", "Centaur": "fey/centaur", "Goblin": "humanoid/goblin/goblinking",
    "Kobold": "humanoid/kobold/koboldwarrior", "Minotaur": "humanoid/minotaur/minotaur", "Merfolk": "humanoid/merfolk/merfolk_lord",
    "Lizard": "humanoid/viashino/battler", "Dwarf": "humanoid/dwarf/dwarf", "Elf": "humanoid/elf/druid",
    "Bird": "humanoid/aven/falconheadedaven", "Giant": "giant/titan", "Illusion": "elemental/mindelemental",
    "Avatar": "celestial/seraphim", "Phyrexian": "aberration/phyrexian/drossgladiator", "Atog": "aberration/walkingbrain",
    "Wizard": "humanoid/human/wizard/wizard", "Cleric": "humanoid/human/cleric/cleric", "Knight": "humanoid/human/knight/paladin",
    "Soldier": "humanoid/human/soldier/swordsman", "Archer": "humanoid/human/archer/archer", "Rogue": "humanoid/human/rogue/rogue",
    "Assassin": "humanoid/human/rogue/rogue", "Barbarian": "humanoid/human/barbarian/barbarian",
    "Warrior": "humanoid/human/warrior/warrior", "Druid": "humanoid/elf/druid_2", "Shaman": "humanoid/elf/shaman",
    "Artificer": "humanoid/human/artificer/esper_artificer", "Spellshaper": "humanoid/human/wizard/mage",
    "Noble": "humanoid/human/knight/king_large", "Advisor": "humanoid/human/wizard/archivist",
    "Rebel": "humanoid/human/bandit/banditleader", "Minion": "humanoid/human/wizard/black_wizard",
    "Nomad": "humanoid/human/warrior/warrior", "Shapeshifter": "aberration/mimic", "Human": "humanoid/conjurer",
}


def rewards(level, commander):
    return [
        {"type": "card", "count": 1, "cardName": commander},
        {"type": "deckCard", "count": 1, "addMaxCount": level, "rarity": ["Rare", "Mythic Rare"]},
        {"type": "deckCard", "count": 2, "addMaxCount": 2 + level, "rarity": ["common", "uncommon"]},
        {"type": "gold", "count": 50 * level, "addMaxCount": 250 * level},
        {"type": "shards", "count": level, "addMaxCount": 5 * level},
    ]


def life_level(life):
    """Vie d'un ennemi de Realm of Legends -> niveau de deck recherché."""
    return 1 if life <= 1 else 2 if life <= 20 else 3 if life <= 30 else 4 if life <= 40 else 5


def pick_deck(enemy, decks, ident_of, level):
    """Deck d'un commandant pour un ennemi non commandant : couleurs proches, niveau selon sa vie,
    tirage stable selon le nom."""
    want = set((enemy.get("colors") or "").upper()) & set("WUBRG")
    target = life_level(enemy.get("life", 20))

    def closeness(cmd):
        ident = set(ident_of[cmd])
        if not want:
            return 0
        return 3 if ident == want else 2 if ident and ident <= want else 1 if ident & want else -1

    def key(cmd):
        h = hashlib.md5((enemy["name"] + "|" + cmd).encode("utf-8")).hexdigest()
        return (closeness(cmd), -abs(level[cmd] - target), h)
    return max(decks, key=key)


def keep_reward(r, pool_cards, allowed):
    """Récompenses de Realm of Legends conservées : objets, or, éclats, cartes du pool
    (nommées ou tirées au hasard) dans les éditions autorisées. Les sourceDeck sont retirés."""
    t = r.get("type")
    if t in ("item", "gold", "shards", "life", "mana", "landSketchbookShop"):
        return True
    if t not in ("card", "randomCard") or r.get("sourceDeck"):
        return False
    if any(ed.upper() not in allowed for ed in r.get("editions") or []):
        return False
    return not r.get("cardName") or r["cardName"] in pool_cards


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", required=True)
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()
    plane = os.path.join(a.res, "adventure", "Dominaria")
    scripts = v.load_scripts(a.res)
    with open(os.path.join(a.src, "manifest.json"), encoding="utf-8") as f:
        level = {e["commander"]: e["level"] for e in json.load(f)}
    decks = {}
    for fn in sorted(os.listdir(os.path.join(plane, "decks", "enemies"))):
        cmd = v.parse_dck(os.path.join(plane, "decks", "enemies", fn))["commander"][0][1]
        decks[cmd] = "decks/enemies/" + fn

    enemies_path = os.path.join(plane, "world", "enemies.json")
    with open(enemies_path, encoding="utf-8") as f:
        enemies = json.load(f)
    by_name = {e["name"]: e for e in enemies}
    biomes = {b: [] for b in list(BIOME.values()) + ["colorless"]}
    for cmd, deck in decks.items():
        txt = scripts[cmd]
        ident = "".join(c for c in "WUBRG" if c in v.identity(txt))
        types = re.search(r"^Types:(.+)$", txt, re.M).group(1).split()
        old = by_name.get(cmd) or by_name.get(cmd.split(",")[0])
        sprite = old["sprite"] if old else None
        if sprite is None:
            key = next((t for t in reversed(types) if t in SPRITES and t != "Human"), "Human")
            for t in [x for x in types if x in SPRITES and x != "Human"]:  # la race passe avant la classe
                if t in ("Dragon", "Sliver", "Angel", "Vampire", "Zombie", "Demon", "Goblin", "Elf", "Merfolk",
                         "Minotaur", "Kobold", "Dwarf", "Cat", "Bird", "Lizard", "Octopus", "Treefolk", "Giant"):
                    key = t
                    break
            sprite = f"sprites/enemy/{SPRITES[key]}.atlas"
        where = [BIOME[c] for c in ident] if 1 <= len(ident) <= 2 else ["colorless"]
        for b in where:
            biomes[b].append(cmd)
        tags = sorted({"Biome" + b.capitalize() for b in where} | {QUEST_TAGS[t] for t in types if t in QUEST_TAGS}
                      | {"Leader"} | ({"Captain"} if cmd.startswith("Captain") else set()))
        entry = {"name": cmd, "sprite": sprite, "deck": [deck], "ai": "", "speed": 45, "life": 20,
                 "rewards": rewards(level[cmd], cmd), "colors": ident or "C", "questTags": tags,
                 "difficulty": DIFFICULTY[level[cmd]], "spawnRate": 1}
        if cmd in by_name:
            enemies[enemies.index(by_name[cmd])] = entry
        else:
            enemies.append(entry)

    # les autres ennemis (donjons, villes de Realm of Legends) jouent un des 156 decks
    referenced = set()
    for root, _, files in os.walk(os.path.join(plane, "maps")):
        for fn in files:
            if fn.endswith(".tmx"):
                with open(os.path.join(root, fn), encoding="utf-8") as f:
                    referenced |= set(re.findall(r'name="enemy" value="([^"]+)"', f.read()))
    # ennemis de l'arène des capitales (modèle commun common/maps/obj/arena.tx)
    with open(os.path.join(a.res, "adventure", "common", "maps", "obj", "arena.tx"), encoding="utf-8") as f:
        pool = re.search(r"enemyPool&quot;:\[(.*?)\]", f.read(), re.S)
    referenced |= set(re.findall(r"&quot;([^&]+)&quot;", pool.group(1))) if pool else set()
    names = {e["name"] for e in enemies}
    with open(os.path.join(a.res, "adventure", "common", "world", "enemies.json"), encoding="utf-8") as f:
        common = {e["name"]: e for e in json.load(f)}
    added = [dict(common[n]) for n in sorted(referenced - names) if n in common]
    enemies += added
    ident_of = {cmd: "".join(c for c in "WUBRG" if c in v.identity(scripts[cmd])) for cmd in decks}
    short = {cmd.split(",")[0]: cmd for cmd in decks}
    with open(os.path.join(plane, "config.json"), encoding="utf-8") as f:
        allowed = {c.upper() for c in json.load(f)["allowedEditions"]}
    pool_cards = set(open(os.path.join(here, "alpha_scourge_legal_cards.txt"), encoding="utf-8").read().split("\n"))
    reassigned = Counter()
    for e in enemies:
        if e["deck"][0].startswith("decks/enemies/"):
            continue
        if e.get("copyPlayerDeck"):  # joue le deck du joueur ; ce deck ne sert que de secours
            e["deck"] = [decks[pick_deck(e, decks, ident_of, level)]]
            e["rewards"] = [r for r in e.get("rewards", []) if keep_reward(r, pool_cards, allowed)]
            continue
        cmd = short.get(e["name"]) or pick_deck(e, decks, ident_of, level)
        reassigned["nom de commandant" if e["name"] in short else "couleurs et vie"] += 1
        e["deck"] = [decks[cmd]]
        e["colors"] = ident_of[cmd] or "C"  # indices de couleur affichés sur la carte
        e["life"] = 20
        kept = [r for r in e.get("rewards", []) if keep_reward(r, pool_cards, allowed) and r.get("cardName") != cmd]
        e["rewards"] = rewards(level[cmd], cmd)[:3] + kept
    with open(enemies_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(enemies, f, indent=2, ensure_ascii=False)

    for b, names in biomes.items():
        path = os.path.join(plane, "world", "biomes", b + ".json")
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
        data["enemies"] = sorted(names)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
        print(f"{b:10} {len(names):3} ennemis")
    print(f"{len(decks)} ennemis commandants ; {len(added)} ennemis repris de common ; "
          f"autres ennemis réassignés : {dict(reassigned)} ; enemies.json : {len(enemies)} entrées")


if __name__ == "__main__":
    main()
