"""Audit du monde du plan Dominaria : chaque référence doit mener à quelque chose qui existe.

Vérifie :
- ennemis cités par les cartes .tmx (propriété enemy) et par les arènes (enemyPool, y compris le
  modèle commun common/maps/obj/arena.tx) : présents dans world/enemies.json ;
- objets cités (objets de départ, équipement et récompenses des ennemis, boutiques, quêtes,
  dialogues et récompenses des .tmx, arènes) : présents dans world/items.json ;
- listes de boutiques des .tmx (common/uncommon/rare/mythicShopList) : présentes dans shops.json ;
- téléportations des .tmx et cartes/sprites des lieux : fichiers présents ;
- étiquettes des quêtes : enemyTags portées par au moins un ennemi, POITags par au moins un lieu.

Corrige automatiquement un nom d'ennemi qui ne diffère que par des espaces.
Usage : python audit_dominaria_world.py [--res forge-gui/res]   (rapport : rapport_audit_monde.md)
Code de sortie 1 s'il reste une référence cassée.
"""
import argparse
import html
import json
import os
import re
import sys
from collections import defaultdict


def json_lenient(raw):
    try:
        return json.loads(raw, strict=False)
    except json.JSONDecodeError:
        fixed = re.sub(r'([\]}"\d]|true|false)(\s*\n\s*")', r"\1,\2", raw)
        fixed = re.sub(r",(\s*[\]}])", r"\1", fixed)
        try:
            return json.loads(fixed, strict=False)
        except json.JSONDecodeError:
            return None


def collect(node, out):
    """Objets (itemName, itemNames, addItem, removeItem, item) et pools d'ennemis d'un arbre JSON."""
    if isinstance(node, dict):
        for k, v in node.items():
            if k in ("itemName", "addItem", "removeItem", "item") and isinstance(v, str) and v:
                out["items"].add(v)
            elif k == "itemNames" and isinstance(v, list):
                out["items"] |= {x for x in v if isinstance(x, str)}
            elif k == "enemyPool" and isinstance(v, list):
                out["enemies"] |= set(v)
            else:
                collect(v, out)
    elif isinstance(node, list):
        for x in node:
            collect(x, out)


PROP = re.compile(r'<property name="([A-Za-z]+)"(?: type="[a-z]+")?(?: value="([^"]*)"\s*/>|>(.*?)</property>)', re.S)


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument("--res", default=os.path.join(here, "..", "..", "forge-gui", "res"))
    a = ap.parse_args()
    adv = os.path.join(a.res, "adventure")
    plane = os.path.join(adv, "Dominaria")

    def load(name):
        with open(os.path.join(plane, "world", name), encoding="utf-8") as f:
            return json.load(f)

    def exists(path):
        return os.path.exists(os.path.join(plane, path)) or os.path.exists(os.path.join(adv, "common", path))

    enemies = load("enemies.json")
    enemy_names = {e["name"] for e in enemies}
    items = {i["name"] for i in load("items.json")}
    shops = {s["name"] for s in load("shops.json")}
    pois = load("points_of_interest.json")
    quests = load("quests.json")
    with open(os.path.join(plane, "config.json"), encoding="utf-8") as f:
        config = json.load(f)

    broken = defaultdict(set)   # catégorie -> {(référence, où)}
    fixed = []

    # sources JSON du plan
    refs = {"items": set(), "enemies": set()}
    for d in config["difficulties"]:
        for i in d.get("startItems", []):
            if i not in items:
                broken["objet de départ"].add((i, d["name"]))
    for e in enemies:
        for i in e.get("equipment") or []:
            if i not in items:
                broken["équipement d'ennemi"].add((i, e["name"]))
        r = {"items": set(), "enemies": set()}
        collect(e.get("rewards", []), r)
        for i in r["items"] - items:
            broken["récompense d'ennemi : objet"].add((i, e["name"]))
    for s in load("shops.json"):
        r = {"items": set(), "enemies": set()}
        collect(s.get("rewards", []), r)
        for i in r["items"] - items:
            broken["boutique : objet"].add((i, s["name"]))
    r = {"items": set(), "enemies": set()}
    collect(quests, r)
    for i in r["items"] - items:
        broken["quête : objet"].add((i, "quests.json"))

    # étiquettes des quêtes
    enemy_tags = {t for e in enemies if e.get("spawnRate", 0) > 0 or e.get("questTags") for t in (e.get("questTags") or [])}
    poi_tags = {t for p in pois for t in (p.get("questTags") or [])}

    def tags(node, key, out):
        if isinstance(node, dict):
            for k, v in node.items():
                if k == key and isinstance(v, list):
                    out |= set(v)
                else:
                    tags(v, key, out)
        elif isinstance(node, list):
            for x in node:
                tags(x, key, out)
    qe, qp = set(), set()
    tags(quests, "enemyTags", qe)
    tags(quests, "POITags", qp)
    for t in qe - enemy_tags:
        broken["quête : étiquette d'ennemi absente"].add((t, "quests.json"))
    for t in qp - poi_tags:
        broken["quête : étiquette de lieu absente"].add((t, "quests.json"))

    # lieux
    for p in pois:
        if not exists(p["map"]):
            broken["lieu : carte absente"].add((p["map"], p["name"]))
        if not exists(p["spriteAtlas"]):
            broken["lieu : sprite absent"].add((p["spriteAtlas"], p["name"]))

    # modèle d'arène commun (utilisé par les capitales)
    with open(os.path.join(adv, "common", "maps", "obj", "arena.tx"), encoding="utf-8") as f:
        for m in PROP.finditer(f.read()):
            data = json_lenient(html.unescape(m.group(2) if m.group(2) is not None else m.group(3)))
            r = {"items": set(), "enemies": set()}
            collect(data, r)
            for n in r["enemies"] - enemy_names:
                broken["arène commune : ennemi"].add((n, "arena.tx"))
            for i in r["items"] - items:
                broken["arène commune : objet"].add((i, "arena.tx"))

    # cartes .tmx
    stripped = {n.strip(): n for n in enemy_names}
    for root, _, files in os.walk(os.path.join(plane, "maps")):
        for fn in files:
            if not fn.endswith(".tmx"):
                continue
            path = os.path.join(root, fn)
            rel = os.path.relpath(path, plane).replace(os.sep, "/")
            with open(path, encoding="utf-8", newline="") as f:
                text = f.read()
            new_text = text
            for m in PROP.finditer(text):
                name, val = m.group(1), m.group(2) if m.group(2) is not None else m.group(3)
                raw = html.unescape(val or "")
                if name == "enemy" and raw:
                    if raw not in enemy_names:
                        if raw.strip() in stripped:
                            new_text = new_text.replace(f'name="enemy" value="{val}"',
                                                        f'name="enemy" value="{html.escape(stripped[raw.strip()])}"')
                            fixed.append(f"{rel} : ennemi « {raw} » -> « {stripped[raw.strip()]} »")
                        else:
                            broken["carte : ennemi absent"].add((raw, rel))
                elif name.endswith("ShopList") and raw:
                    for s in [x.strip() for x in raw.split(",") if x.strip()]:
                        if s not in shops:
                            broken["carte : boutique absente"].add((s, rel))
                elif name == "teleport" and raw:
                    if raw.endswith(".tmx") and not exists(raw):
                        broken["carte : téléportation vers un fichier absent"].add((raw, rel))
                elif raw.strip()[:1] in "[{":
                    data = json_lenient(raw)
                    r = {"items": set(), "enemies": set()}
                    collect(data, r)
                    for i in r["items"] - items:
                        broken["carte : objet absent"].add((i, rel))
                    for n in r["enemies"] - enemy_names:
                        broken["carte : ennemi d'arène absent"].add((n, rel))
            if new_text != text:
                with open(path, "w", encoding="utf-8", newline="") as f:
                    f.write(new_text)

    lines = ["# Audit du monde Dominaria", "", f"Corrections automatiques : {len(fixed)}", ""]
    lines += [f"- {x}" for x in fixed]
    lines += ["", f"Références cassées : {sum(len(v) for v in broken.values())}", ""]
    for cat in sorted(broken):
        lines.append(f"## {cat} ({len(broken[cat])})")
        lines += [f"- {ref} — {where}" for ref, where in sorted(broken[cat])]
        lines.append("")
    with open(os.path.join(here, "rapport_audit_monde.md"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print(f"corrections : {len(fixed)}")
    for cat in sorted(broken):
        sample = ", ".join(sorted({r for r, _ in broken[cat]})[:8])
        print(f"{cat} : {len(broken[cat])}  ({sample})")
    raise SystemExit(1 if broken else 0)


if __name__ == "__main__":
    main()
