"""Télécharge, pour chaque commandant de commanders.csv, deux images depuis Scryfall :
  images/full/<nom>.png   la carte complète (745 x 1040)
  images/art/<nom>.jpg    l'illustration seule (art_crop)

Usage :  python download_commander_images.py [commanders.csv] [dossier_sortie]
Rien à installer (bibliothèque standard de Python 3.8+). Les fichiers déjà
téléchargés sont ignorés, donc on peut relancer sans risque.
"""
import csv
import json
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

CSV_PATH = Path(sys.argv[1] if len(sys.argv) > 1 else "commanders.csv")
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "images")
HEADERS = {"User-Agent": "MtgForgeFork/0.1 (usage personnel)", "Accept": "application/json;q=0.9,*/*;q=0.8"}
API_DELAY = 0.12  # Scryfall demande 50 à 100 ms minimum entre deux appels


def slug(name: str) -> str:
    s = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode()
    return re.sub(r"[^a-z0-9]+", "_", s.lower()).strip("_")


def get(url: str) -> bytes:
    req = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(req, timeout=30) as r:
        return r.read()


def find_card(name: str, set_code: str):
    """Impression du set demandé (illustration d'époque), sinon impression par défaut."""
    for params in ({"exact": name, "set": set_code}, {"exact": name}):
        url = "https://api.scryfall.com/cards/named?" + urllib.parse.urlencode(params)
        try:
            data = json.loads(get(url))
            time.sleep(API_DELAY)
            return data, ("set" in params)
        except urllib.error.HTTPError as e:
            time.sleep(API_DELAY)
            if e.code != 404:
                raise
    return None, False


def image_uris(card: dict) -> dict:
    return card.get("image_uris") or card["card_faces"][0]["image_uris"]


def main():
    (OUT / "full").mkdir(parents=True, exist_ok=True)
    (OUT / "art").mkdir(parents=True, exist_ok=True)
    with open(CSV_PATH, encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    problems = []
    for i, row in enumerate(rows, 1):
        name, set_code = row["name"], row["set"]
        full = OUT / "full" / f"{slug(name)}.png"
        art = OUT / "art" / f"{slug(name)}.jpg"
        if full.exists() and art.exists():
            continue
        try:
            card, exact_set = find_card(name, set_code)
            if card is None:
                problems.append((name, "introuvable"))
                print(f"[{i}/{len(rows)}] {name}: INTROUVABLE")
                continue
            uris = image_uris(card)
            if not full.exists():
                full.write_bytes(get(uris["png"]))
            if not art.exists():
                art.write_bytes(get(uris["art_crop"]))
            note = "" if exact_set else "  (impression par défaut, set demandé absent)"
            print(f"[{i}/{len(rows)}] {name} [{card['set'].upper()}]{note}")
        except Exception as e:  # on continue, on résume à la fin
            problems.append((name, repr(e)))
            print(f"[{i}/{len(rows)}] {name}: ERREUR {e!r}")
    print(f"\nTerminé : {len(rows) - len(problems)}/{len(rows)} commandants. Problèmes : {len(problems)}")
    for n, p in problems:
        print("  -", n, p)


if __name__ == "__main__":
    main()
