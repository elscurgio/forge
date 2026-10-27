"""Fonctions communes aux scripts du plan Dominaria (pool Alpha–Scourge, scripts de cartes)."""
import os
import re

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
