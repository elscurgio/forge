"""Nettoie toutes les sources de cartes du plan Dominaria hors decks : objets, boutiques, ennemis,
quêtes, cartes .tmx (coffres, dialogues, effets de donjon), objets de départ.

Règles (décisions de l'utilisateur, 27 oct. 2026) :
- un objet qui pose en jeu une carte hors pool est retiré (sauf objet de quête ou objet cité par un
  dialogue : on retire alors seulement la carte de son effet) ; ses mentions disparaissent, et une
  récompense « item » vidée devient de l'or au prix de l'objet (200 sans prix) ;
- une carte du pool imprimée hors des éditions autorisées passe à sa première impression autorisée ;
- une récompense de carte nommée hors pool devient une carte aléatoire du pool de même rareté et
  de mêmes couleurs ; un sourceDeck devient une carte rare aléatoire du pool ;
- les listes « editions » sont ramenées aux éditions autorisées (aux 47 sets pour les boosters),
  et retirées si elles deviennent vides ; « mythic rare » devient « rare » (aucune mythique avant 2003).

Usage : python clean_dominaria_rewards.py [--res forge-gui/res]
Rapport : rapport_nettoyage_recompenses.md
"""
import argparse
import copy
import html
import json
import os
import re
import sys
from collections import Counter

from dominaria_common import edition_printings, identity, load_scripts

PROMOS = {"DRC94", "PHPR", "PRED"}
COLOR_NAME = {"W": "white", "U": "blue", "B": "black", "R": "red", "G": "green"}
RARITY = {"C": "common", "U": "uncommon", "R": "rare", "M": "rare", "S": "rare", "L": "common", "T": "common"}
REWARD_LISTS = {"rewards", "grantRewards", "grantRewardsChoice", "reward", "cardUnion"}
GOLD_DEFAULT = 200


class Cleaner:
    def __init__(self, res, plane):
        with open(os.path.join(plane, "config.json"), encoding="utf-8") as f:
            self.config = json.load(f)
        self.allowed = [c.upper() for c in self.config["allowedEditions"]]
        self.boosters = [c for c in self.allowed if c not in PROMOS]
        here = os.path.dirname(os.path.abspath(__file__))
        with open(os.path.join(here, "alpha_scourge_legal_cards.txt"), encoding="utf-8") as f:
            self.pool = {l.strip() for l in f if l.strip()} | {"Plains", "Island", "Swamp", "Mountain", "Forest"}
        self.printing = edition_printings(res, self.allowed)
        self.rarity = self._rarities(res)
        self.scripts = load_scripts(res)
        self.stats = Counter()
        self.removed_items = {}
        self.existing_items = set()

    def _rarities(self, res):
        out = {}
        for fn in sorted(os.listdir(os.path.join(res, "editions"))):
            if fn.endswith(".txt"):
                with open(os.path.join(res, "editions", fn), encoding="utf-8") as f:
                    for m in re.finditer(r"^\S+\s+([CURMSLT])\s+(.+?)(?:\s+@.*)?$", f.read(), re.M):
                        out.setdefault(m.group(2).split(" $")[0].strip(), RARITY[m.group(1)])
        return out

    # --- cartes -------------------------------------------------------------------------------
    def card_ok(self, spec):
        return spec.split("|")[0].strip() in self.pool

    def fix_printing(self, spec):
        """'Nom|SET[|...]' -> impression autorisée ; None si la carte est hors pool."""
        parts = spec.split("|")
        name = parts[0].strip()
        if name not in self.pool:
            return None
        if len(parts) > 1 and parts[1].strip().upper() not in self.allowed and name in self.printing:
            self.stats["impression corrigée"] += 1
            return "|".join([name, self.printing[name]])
        return spec

    def colors_of(self, name):
        txt = self.scripts.get(name) or self.scripts.get(name.split(" // ")[0]) or ""
        return [COLOR_NAME[c] for c in "WUBRG" if c in identity(txt)]

    # --- récompenses --------------------------------------------------------------------------
    def clean_rewards(self, rewards, where):
        out = []
        for r in rewards:
            out += self.clean_reward(r, where)
        return out

    def clean_reward(self, r, where):
        if not isinstance(r, dict):
            return [r]
        r = copy.deepcopy(r)
        t = r.get("type")
        if t == "item" or r.get("itemName") or r.get("itemNames"):
            return self._clean_item_reward(r, where)
        if r.get("cardUnion"):
            r["cardUnion"] = self.clean_rewards(r["cardUnion"], where)
            if not r["cardUnion"]:
                del r["cardUnion"]
                r["type"] = "randomCard"
                self.stats["union vidée -> carte aléatoire"] += 1
        if r.get("editions"):
            keep = self.boosters if t == "cardPackShop" else self.allowed
            eds = [e for e in r["editions"] if e.upper() in keep]
            if eds != r["editions"]:
                self.stats["liste d'éditions réduite" if eds else "liste d'éditions retirée"] += 1
            if eds:
                r["editions"] = eds
            else:
                del r["editions"]
        if r.get("rarity"):
            rar = [("rare" if x.lower() == "mythic rare" else x) for x in r["rarity"]]
            if rar != r["rarity"]:
                self.stats["mythique -> rare"] += 1
            r["rarity"] = sorted(set(rar), key=rar.index)
        if r.get("cardName"):
            fixed = self.fix_printing(r["cardName"])
            if fixed is None:
                name = r.pop("cardName").split("|")[0]
                r["type"] = "randomCard"
                r["rarity"] = [self.rarity.get(name, "rare")]
                cols = self.colors_of(name)
                if cols:
                    r["colors"] = cols
                self.stats["carte nommée hors pool -> aléatoire"] += 1
            else:
                r["cardName"] = fixed
        if r.get("sourceDeck"):
            del r["sourceDeck"]
            r["type"] = r.get("type") or "randomCard"
            r.setdefault("rarity", ["rare"])
            self.stats["sourceDeck -> carte rare aléatoire"] += 1
        return [r]

    def _clean_item_reward(self, r, where):
        names = r.get("itemNames") or ([r["itemName"]] if r.get("itemName") else [])
        for n in names:  # objet absent du plan (retiré à un passage précédent, ou inexistant)
            if n not in self.existing_items:
                self.removed_items.setdefault(n, GOLD_DEFAULT)
        kept = [n for n in names if n not in self.removed_items]
        if len(kept) == len(names):
            return [r]
        self.stats["récompense d'objet retiré"] += len(names) - len(kept)
        if kept:
            if "itemNames" in r:
                r["itemNames"] = kept
            else:
                r["itemName"] = kept[0]
            return [r]
        gold = max(self.removed_items[n] for n in names)
        return [{"type": "gold", "count": gold * max(1, r.get("count", 1))}]

    def clean_effect(self, effect):
        """Effet d'objet ou de donjon : retire les cartes hors pool posées en début de duel."""
        changed = False
        if not isinstance(effect, dict):
            return effect, changed
        for key in ("startBattleWithCard", "startBattleWithCardInCommandZone"):
            if effect.get(key):
                new = [x for x in (self.fix_printing(c) for c in effect[key]) if x]
                if new != effect[key]:
                    changed = True
                    self.stats["carte posée par un effet retirée"] += len(effect[key]) - len(new)
                    effect[key] = new
                if not effect[key]:
                    del effect[key]
        if isinstance(effect.get("opponent"), dict):
            _, ch = self.clean_effect(effect["opponent"])
            changed |= ch
        return effect, changed

    def walk(self, node, where):
        """Nettoie les listes de récompenses et les effets dans un arbre JSON quelconque."""
        if isinstance(node, dict):
            for k, val in list(node.items()):
                if k in REWARD_LISTS and isinstance(val, list):
                    node[k] = self.clean_rewards(val, where)
                elif k in ("effect", "dungeonEffect") and isinstance(val, dict):
                    self.clean_effect(val)
                elif k in ("addItem",) and isinstance(val, str) and val in self.removed_items:
                    node.pop(k)
                    node["addGold"] = self.removed_items[val]
                    self.stats["objet donné par un dialogue -> or"] += 1
                else:
                    self.walk(val, where)
        elif isinstance(node, list):
            for x in node:
                self.walk(x, where)
        return node


def dialog_items(plane):
    """Objets cités par les dialogues des cartes et des quêtes (addItem, removeItem, item)."""
    found = set()
    pat = re.compile(r'(?:&quot;|")(?:addItem|removeItem|item)(?:&quot;|")\s*:\s*(?:&quot;|")([^&"]+)(?:&quot;|")')
    for root, _, files in os.walk(plane):
        for fn in files:
            if fn.endswith((".tmx", ".json")):
                with open(os.path.join(root, fn), encoding="utf-8") as f:
                    found |= set(pat.findall(f.read()))
    # récompenses de l'arène des capitales (modèle commun, partagé avec les autres plans)
    arena = os.path.join(plane, "..", "common", "maps", "obj", "arena.tx")
    with open(arena, encoding="utf-8") as f:
        found |= set(re.findall(r"&quot;itemName&quot;:\s*&quot;([^&]+)&quot;", f.read()))
    return found


TMX_PROP = re.compile(r'(<property name="(reward|dialog|defeatDialog|effect|dungeonEffect|arena)"(?: type="string")?)'
                      r'(?: value="([^"]*)"\s*/>|>(.*?)</property>)', re.S)


def clean_tmx(path, cl):
    with open(path, encoding="utf-8", newline="") as f:
        text = f.read()

    def repl(m):
        head, name, attr, body = m.group(1), m.group(2), m.group(3), m.group(4)
        raw = html.unescape(attr if attr is not None else body)
        try:
            data = json.loads(raw, strict=False)
        except json.JSONDecodeError:
            # JSON tolérant de libGDX : virgules manquantes en fin de ligne, virgules en trop
            repaired = re.sub(r'([\]}"\d]|true|false)(\s*\n\s*")', r"\1,\2", raw)
            repaired = re.sub(r",(\s*[\]}])", r"\1", repaired)
            try:
                data = json.loads(repaired, strict=False)
            except json.JSONDecodeError:
                cl.stats["propriétés .tmx illisibles laissées telles quelles"] += 1
                return m.group(0)
            cl.stats["propriétés .tmx au JSON réparé"] += 1
            if not raw.strip() or repaired == raw:
                return m.group(0)
            raw = None  # forcer la réécriture même si le nettoyage ne change rien
        before = json.dumps(data, sort_keys=True) if raw is not None else None
        if name == "reward" and isinstance(data, list):
            data = cl.clean_rewards(data, path)
        elif name in ("effect", "dungeonEffect"):
            cl.clean_effect(data)
        else:
            cl.walk(data, path)
        if json.dumps(data, sort_keys=True) == before:
            return m.group(0)
        cl.stats["propriétés .tmx réécrites"] += 1
        new = json.dumps(data, indent=2, ensure_ascii=False)
        if attr is not None:
            return f'{head} value="{html.escape(new, quote=True)}"/>'
        return f"{head}>{html.escape(new, quote=True)}</property>"

    new_text = TMX_PROP.sub(repl, text)
    if new_text != text:
        with open(path, "w", encoding="utf-8", newline="") as f:
            f.write(new_text)
        return True
    return False


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()
    plane = os.path.join(a.res, "adventure", "Dominaria")
    world = os.path.join(plane, "world")
    cl = Cleaner(a.res, plane)

    def load(name):
        with open(os.path.join(world, name), encoding="utf-8") as f:
            return json.load(f)

    def save(name, data):
        with open(os.path.join(world, name), "w", encoding="utf-8", newline="\n") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)

    # 1. objets
    items = load("items.json")
    protected = dialog_items(plane)
    kept_items = []
    for it in items:
        eff = it.get("effect") or {}
        cards = (eff.get("startBattleWithCard") or []) + (eff.get("startBattleWithCardInCommandZone") or [])
        bad = [c for c in cards if not cl.card_ok(c)]
        if bad and not it.get("questItem") and it["name"] not in protected:
            cl.removed_items[it["name"]] = it.get("cost") or GOLD_DEFAULT
            continue
        cl.clean_effect(eff)
        kept_items.append(it)
    cl.stats["objets retirés"] = len(cl.removed_items)
    cl.stats["objets conservés"] = len(kept_items)
    cl.existing_items = {it["name"] for it in kept_items}
    save("items.json", kept_items)

    # 2. objets de départ
    for d in cl.config["difficulties"]:
        d["startItems"] = [i for i in d.get("startItems", []) if i not in cl.removed_items]
    with open(os.path.join(plane, "config.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(cl.config, f, indent=2, ensure_ascii=False)

    # 3. ennemis (récompenses, équipement), boutiques, quêtes
    enemies = load("enemies.json")
    for e in enemies:
        e["rewards"] = cl.clean_rewards(e.get("rewards", []), "enemies")
        if e.get("equipment"):
            e["equipment"] = [x for x in e["equipment"] if x not in cl.removed_items]
    save("enemies.json", enemies)
    shops = load("shops.json")
    for s in shops:
        s["rewards"] = cl.clean_rewards(s.get("rewards", []), "shops")
    empty = [s["name"] for s in shops if not s["rewards"]]
    save("shops.json", shops)
    save("quests.json", cl.walk(load("quests.json"), "quests"))

    # 4. cartes .tmx
    tmx = 0
    for root, _, files in os.walk(os.path.join(plane, "maps")):
        for fn in files:
            if fn.endswith(".tmx") and clean_tmx(os.path.join(root, fn), cl):
                tmx += 1
    cl.stats["fichiers .tmx modifiés"] = tmx

    lines = ["# Nettoyage des récompenses, objets et effets du plan Dominaria", ""]
    lines += [f"- {k} : {n}" for k, n in sorted(cl.stats.items())]
    lines += ["", f"Boutiques sans récompense après nettoyage : {empty or 'aucune'}", "",
              "## Objets retirés (pose une carte hors pool en début de duel)", ""]
    lines += [f"- {n}" for n in sorted(cl.removed_items)]
    with open(os.path.join(here, "rapport_nettoyage_recompenses.md"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    for k, n in sorted(cl.stats.items()):
        print(f"{k} : {n}")
    print("boutiques vides :", empty)


if __name__ == "__main__":
    main()
