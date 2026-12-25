"""Python 3.9+, sans dépendance. Exécuter avec check, next, suite, cas, profil, primer ou 1–5."""
from collections import Counter
from pathlib import Path
import csv
import hashlib
import json
import re
import sys

DOC = Path(__file__).resolve().parent
RES = DOC.parents[1] / "forge-gui/res"
ROOT = RES / "career/premodern/strategy/v1"
MWC = "mono-white-control"
BASICS = {"Plains", "Island", "Swamp", "Mountain", "Forest"}


def need(condition, message):
    if not condition:
        raise ValueError(message)


def read(path):
    return path.read_text(encoding="utf-8-sig")


def distinct(items):
    data = dict(items)
    need(len(data) == len(items), "Clé JSON répétée")
    return data


def load(path):
    return json.loads(read(path), object_pairs_hook=distinct)


def sha(text):
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def digest(main, side):
    text = ""
    for label, pool in (("Main", main), ("Sideboard", side)):
        text += "[" + label + "]\n"
        for name, count in sorted(pool.items()):
            text += f"{count} {name}\n"
    return sha(text)


def parse_list(k, audit, editions, printer):
    raw = read(ROOT / "lists" / (k + ".dck"))
    if k in audit["source_files"]:
        need(sha(raw) == audit["source_files"][k], "Fichier .dck modifié " + k)
    sections = {}
    section = ""
    for line in raw.splitlines():
        if line.startswith("["):
            need(line not in sections, "Section répétée " + k)
            section = line
            sections[line] = Counter()
        elif section != "[metadata]":
            q, spec = line.split(" ", 1)
            name, code = spec.split("|")
            need(q.isdigit() and int(q) > 0 and name and code and (code in audit["edition_files"] or k not in audit["source_files"]), line)
            if editions and code in editions:
                need(name in editions[code], "Impression absente " + line)
            sections[section][name] += int(q)
            printer.add((name, code))
    need(list(sections) == ["[metadata]", "[Main]", "[Sideboard]"], k)
    main, side = sections["[Main]"], sections["[Sideboard]"]
    need((sum(main.values()), sum(side.values())) == (60, 15), k)
    need(all(q <= 4 or c in BASICS for c, q in (main + side).items()), "Copies " + k)
    return main, side


def build_target(base, change):
    main, side = base
    need(set(change) == {"in", "out"}, "Sections IN et OUT")
    ins, outs = Counter(change["in"]), Counter(change["out"])
    need(ins and all(type(n) is int and n > 0 for n in [*ins.values(), *outs.values()]), "Quantités")
    need(sum(ins.values()) == sum(outs.values()), "Échange inégal")
    need(not set(ins) & set(outs), "Échange circulaire")
    need(not (ins - side) and not (outs - main), "Copies indisponibles")
    m, s = main - outs + ins, side - ins + outs
    need((sum(m.values()), sum(s.values())) == (60, 15) and m + s == main + side, "Pool différent")
    return m, s


def rows():
    with (DOC / "fixtures/decisions.tsv").open(encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream, delimiter="\t"))


def vector(profile, opponent, opponent_main, base, seen, previous=None):
    """Oracle réduit pour les deux vecteurs Goblins. Ne reçoit aucune zone adverse active."""
    conf, tags = profile["derivedBoard"], opponent["boardTags"]
    main, side = base
    seen = set(seen)
    def score(role):
        targets = tags["main"].get(role, [])
        if seen.intersection(targets + tags["side"].get(role, [])):
            return 4
        n = sum(opponent_main[c] for c in targets)
        return 3 if n >= 2 else 2 if n == 1 else 1 if tags["side"].get(role) else 0
    choices = []
    for j, entry in enumerate(conf["answers"]):
        priority = max(score(tag) for tag in entry["covers"])
        if priority >= 2:
            n = min(side[entry["card"]], entry["limit"])
            choices.extend([(priority, -j, entry["card"])] * n)
    cuts = []
    for entry in conf["cuts"]:
        if entry["card"] in conf["preserve"]:
            continue
        if any(t in tags["context"] or score(t) >= 2 for t in entry["keepAgainst"]):
            continue
        cuts += [entry["card"]] * min(entry["limit"], main[entry["card"]])
    # Pour les deux vecteurs de test, toutes les sorties sont des Gobelins et aucune entrée ne l’est.
    maximum = sum(main[c] for c in conf["goblinNames"]) - conf["minGoblinsMain"]
    order = sorted(choices, reverse=True)
    n = max(0, min(len(order), len(cuts), conf["maxSwaps"], maximum))
    if not n:
        return {"in": {}, "out": {}}
    picked = order[:n]
    if previous is not None:
        reverse = Counter(previous["in"])
        kept, add = [], []
        for option in order:
            card = option[2]
            if reverse[card]:
                kept.append(option)
                reverse[card] -= 1
            else:
                add.append(option)
        need(not +reverse and len(kept) == n, "Cible G2 du vecteur")
        if add and add[0][0] > kept[-1][0]:
            kept[-1] = add[0]
        picked = kept
    return {"in":dict(Counter(x[2] for x in picked)), "out":dict(Counter(cuts[:n]))}


def check():
    index = load(ROOT / "index.json")
    audit = load(DOC / "fixtures/audit.json")
    plans = load(ROOT / (MWC + ".sideboard.json"))
    policy = load(ROOT / "policy.json")
    sim = policy["simulation"]
    need(sim["default"] == "ALL_CHOICES" and sim["fallback"] == "CRITICAL_ONLY", "12C puis B")
    need(sim["depth"] == "VARIABLE" and sim["ordinaryTargetP95ms"] == 3000, "Profondeur ou latence")
    need(sim["watchdogSeconds"] > 10 and sim["budgets"]["critical"] > sim["budgets"]["ordinary"] > 0, "Budgets")
    need(policy["sideboard"]["maxExtraPairs"] == 1, "G3")
    decks = index["decks"]
    references = set(audit["source_files"])
    need(index["schema"] == 1 and index["format"] == "Premodern", "Version inconnue")
    need(references.issubset(decks) and references == {MWC, *audit["postboard"]}, "Références")
    need(set(audit["postboard"]).issubset(plans) and set(plans).issubset(decks), "Matchups")
    editions, printer = {}, set()
    if (RES / "editions").is_dir():
        for code, file in audit["edition_files"].items():
            text = read(RES / "editions" / file)
            need("Code=" + code in text.splitlines(), "Code " + file)
            section = text.split("[cards]\n", 1)[1].split("\n[", 1)[0]
            editions[code] = set(re.findall(r"^\S+ \S+ (.+?)(?: @.*)?$", section, re.M))
    data, profiles = {}, {}
    for k, item in decks.items():
        need(re.fullmatch("[a-z0-9-]+", k), "Identifiant " + k)
        data[k] = parse_list(k, audit, editions, printer if k in references else set())
        main, side = data[k]
        need(digest(main, side) == item["sha256"], "Empreinte " + k)
        p = profiles[k] = load(ROOT / "primers" / (k + ".json"))
        need(p["id"] == k and p["revision"] == item["revision"] >= 1, "Profil " + k)
        need(all(p.get(a) for a in ("keep", "opening", "finish", "weakness")), k)
        need(p["role"] in ("pilot","opponent"), "Rôle " + k)
        for field, zone, tag in (("mainSignals",main,"main"), ("sideRisks",side,"side")):
            groups = list(p[field].values()) + list(p.get("boardTags",{}).get(tag,{}).values())
            for group in groups:
                need(group and set(group).issubset(zone), "Menace hors liste " + k + str(group))
        if p["role"] == "pilot":
            bind = p["binding"]
            need(p["rules"] and all(main[n] >= q > 0 for n,q in bind["mainMin"].items()), "Noyau " + k)
            need(set(bind["needSignals"]).issubset(p["mainSignals"]), "Signaux " + k)
        if "derivedBoard" in p:
            cfg = p["derivedBoard"]
            for section, pool in (("answers",side),("cuts",main)):
                names = [row["card"] for row in cfg[section]]
                need(len(names)==len(set(names)) and all(0<row["limit"]<=pool[row["card"]] for row in cfg[section]), "Réserve " + k)
            need(set(cfg["preserve"]).issubset(main), "Noyau protégé " + k)
    need(len(printer) == 183, "Impressions des dix références")
    need(all(profiles[i]["role"] == "pilot" for i in (MWC,"goblins")), "Deux pilotes nécessaires")
    need(set(plans).issubset(profiles[MWC]["versus"]), "Couverture MWC")
    base = data[MWC]
    for k, delta in plans.items():
        target = build_target(base, delta)
        if k in audit["postboard"]:
            need(digest(*target) == audit["postboard"][k], "Cible " + k)
        need(target == build_target(base, delta), "Cible instable")
        if k == "goblins":
            need(target[0]["Armageddon"] == 1 and target[0]["Wrath of God"] == 3, k)
    gob = profiles["goblins"]
    names = gob["derivedBoard"]["goblinNames"]
    need(len(names) == len(set(names)) and sum(data["goblins"][0][x] for x in names)==33, "Gobelins")
    fixtures = load(DOC / "fixtures/goblins-sideboard.json")
    need([f["id"] for f in fixtures] == ["H01-2", "H02-3"], "Vecteurs de réserve")
    last = None
    for f in fixtures:
        need(set(f["seen"]).issubset(base[0] + base[1]), "Observation impossible")
        result = vector(gob, profiles[MWC], base[0], data["goblins"], f["seen"], last)
        need(all(result[t] == f[t] for t in ("in","out")), "Déduction " + f["id"])
        build_target(data["goblins"], result)
        if last:
            need(sum((Counter(result["in"])-Counter(last["in"])).values()) == 1, "Écart G3")
        last = result
    blank = {"boardTags":{"main":{},"side":{},"context":[]}}
    need(not vector(gob, blank, Counter(), data["goblins"], [])["in"], "Pas de cible")
    for bad in ({"in":{"Wrath of God":2},"out":{"Armageddon":2}},
                {"in":{"Wrath of God":1},"out":{"Armageddon":2}},
                {"in":{"Wraith of God":1},"out":{"Armageddon":1}},
                {"in":{"Wrath of God":0},"out":{"Armageddon":0}}):
        try:
            build_target(base, bad)
        except ValueError:
            continue
        raise ValueError("Échange invalide accepté")
    cases = rows()
    refs = set(plans) | set(profiles[MWC]["rules"]) | set(profiles[MWC]["goblins"]) | set(gob["rules"])
    refs.update("KEEP TUCK SIDE ISOLATION SETUP BIND SEARCH RNG DETERMINISM WATCHDOG BELIEF ROLE BLUFF RISK MEMORY CUSTOM BENCH".split())
    need(len(cases)==len({c["id"] for c in cases})>=100, "Scénarios")
    need(all(c["rule"] in refs and c["lot"] in list("12345") and c["given"] and c["expect"] and None not in c for c in cases), "Références des cas")
    need(all(sum(t["rule"] == k for t in cases) >= 3 for k in audit["postboard"] if k != "goblins"), "Couverture")
    need(set(gob["rules"]).issubset({t["rule"] for t in cases}),"Couverture Goblins")
    need(len(re.findall(r"(?m)^\d+\. \*\*", read(DOC / "PRIMER.md"))) == 12, "Questionnaire")
    print(f"OK | {len(decks)} listes 60+15 | {len(plans)} plans MWC | 2 vecteurs Goblins | {len(cases)} scénarios décrits")
    print("183 impressions des références vérifiées sur les éditions du fork." if editions else "Hors dépôt, contrôle des empreintes des références.")
    print("Les résultats des tests Java se vérifient séparément dans Forge.")


def section(text,key):
    return next(s for s in re.split(r"(?m)^## ", text)[1:] if s.startswith(key+" ")).strip()


def show(arg):
    plan = read(DOC / "Forge_Premodern_IA_v3.md")
    brief = arg == "suite"
    if arg in ("next","suite"):
        done = set()
        for status, n in re.findall(r"(?m)^(OK|BLOCAGE) ([1-5]) .+",read(DOC / "SUIVI.md")):
            if status == "BLOCAGE":
                done = {old for old in done if old < n}
            elif all(str(i) in done for i in range(1,int(n))):
                done.add(n)
        arg = next((n for n in "12345" if n not in done), "")
        if not arg:
            print("Cinq lots consignés. Vérifier le rapport et le nombre réel de pilotes validés.")
            return
    for key in ((arg,) if brief else ("0",arg)):
        print("## " + section(plan,key) + "\n")
    if not brief:
        print("## " + section(plan,"6").split("<!-- fin-commande -->")[0].strip())
    ids=[c["id"] for c in rows() if c["lot"] == arg]
    print("\nCas du lot — " + ", ".join(ids))
    print("Afficher les cas utiles avec python docs/premodern-ai/lot.py cas ID [ID ...]")


def main(args):
    if hasattr(sys.stdout,"reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if args == ["check"]:
        check()
    elif len(args)==1 and args[0] in ("next","suite","1","2","3","4","5"):
        show(args[0])
    elif args and args[0]=="cas" and len(args)>1:
        cases=rows()
        wanted=set(args[1:])
        allowed={c[f] for c in cases for f in ("lot","rule","id")}
        need(wanted.issubset(allowed),"Sélection inconnue "+str(sorted(wanted-allowed)))
        for c in cases:
            if wanted.intersection((c["lot"],c["rule"],c["id"])):
                print(c["id"],c["rule"],c["given"],"→",c["expect"])
    elif args and args[0]=="primer" and len(args)<=2:
        arg=args[1] if len(args)==2 else "1"
        need(arg in list("12345"),"Choisir un bloc de 1 à 5")
        guide=read(DOC/"PRIMER.md")
        print(guide.split("## ")[0].strip()+"\n\n## "+section(guide,arg))
    elif len(args)==2 and args[0]=="profil":
        k=args[1]
        index=load(ROOT/"index.json")
        need(k in index["decks"] and re.fullmatch("[a-z0-9-]+",k),"Deck inconnu")
        print(json.dumps(index["decks"][k],ensure_ascii=False))
        print(read(ROOT/'primers'/(k+'.json')).strip())
        matchups=load(ROOT/(MWC+".sideboard.json"))
        if k in matchups:
            print("MWC contre",k,json.dumps(matchups[k],ensure_ascii=False))
    else:
        raise SystemExit("lot.py check | next | suite | 1..5 | cas G02 G04 | cas sligh | primer 1..5 | profil goblins")


if __name__=="__main__":
    try:
        main(sys.argv[1:])
    except (KeyError, StopIteration, ValueError, OSError, IndexError, TypeError) as error:
        raise SystemExit("ERREUR "+str(error)) from error
