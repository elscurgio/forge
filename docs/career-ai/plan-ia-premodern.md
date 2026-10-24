# Plan — l'IA joue toutes les cartes Premodern

Suite du travail Invasion (`cartes-ia-invasion.md`), pour le format Premodern entier. Prompt d'origine : `prompt-premodern.md`.

## Périmètre

- Sets : `forge-gui/res/formats/Casual/Premodern.txt` (29 sets, 4ED à SCG), soit **5 371 cartes** hors terrains de base.
- Exclusions : liste Duel Commander dans `banlist-duel-commander.txt` (page mise à jour le 27 juil. 2026, relevée le 24 oct. 2026). Sont exclues les sections « Banned in Deck », « Offensive Content » et les cartes d'ante. Les bannies « as Commander » restent dans le périmètre (elles sont légales dans les 99). **32 cartes** du périmètre sont exclues, dont 5 marquées : Channel, Lion's Eye Diamond, Vampiric Tutor, Rain of Filth, Food Chain. Elles gardent leur marqueur.
- Au départ : **956 cartes `AI:RemoveDeck:All`** hors exclusions, 767 `AI:RemoveDeck:Random` seules.
- Inventaire : `inventaire-premodern.csv`, produit par
  `python -I docs/career-ai/tools/inventory.py --format Casual/Premodern --exclude docs/career-ai/banlist-duel-commander.txt --out docs/career-ai/inventaire-premodern.csv`
  (colonne `excluded` : `banned` ou `ante`).

## Décisions prises sans toi

Le prompt demandait de te poser ces questions avant de coder. Tu n'étais pas là ; j'ai pris ma recommandation à chaque fois. Tu peux revenir sur chacune.

1. **Découpage et ordre.** Une passe de tri sur les 956 cartes d'abord (sonde automatique, ci-dessous), puis par **famille de cause**, la plus grosse d'abord, avec les staples en tête de chaque famille. On commite famille par famille. Pas de découpage en sessions imposé : je continue tant qu'il reste des cartes.
2. **Banc de test.** Pas de decks Premodern dans le dépôt, et récupérer des listes réelles est long et fragile. J'ai choisi :
   - une **sonde** (`forge-gui-desktop/src/test/java/forge/ai/premodern/PremodernProbe.java`, lancée seulement avec `-Dpremodern.probe=<liste>`) : chaque carte est jouée dans un plateau générique (l'IA a 10 terrains des 5 couleurs, deux créatures, des cartes au cimetière ; l'adversaire a des créatures, un artefact, un enchantement, des cartes en main), une fois depuis la main, une fois déjà en jeu, sur un tour de l'IA puis un tour adverse. Elle note ce que l'IA lance ou active, avec les cibles, et les erreurs ;
   - un **test de fumée paramétré** (`PremodernSmokeTest`) qui garde, pour chaque carte démarquée, le scénario où elle est jouée ;
   - des **tests de règle** (« doit jouer » / « ne doit pas jouer ») pour chaque correctif générique, comme pour Invasion.
3. **Priorités.** Les staples Premodern et Duel Commander d'abord dans chaque famille : Sylvan Library, Stifle, Rishadan Port, Opposition, Parallax Wave, Goblin Welder, Masticore, Phyrexian Negator, Cataclysm, Abundance, Enduring Renewal, Altar of Dementia, Phyrexian Tower, City of Traitors, Scroll Rack, Volrath's Stronghold, Memory Jar, Doomsday, Flash, Earthcraft.

## Critère « jouée correctement »

- La carte est lancée (ou sa capacité activée) dans au moins un scénario de test où c'est un bon coup, avec une cible sensée.
- Quand la carte a un risque évident (effet symétrique, coût lourd, cible chez soi), un second test vérifie que l'IA ne la joue pas quand c'est mauvais.
- Une carte que l'IA lance mais dont elle n'utilise jamais une capacité secondaire compte comme activée si la capacité est refusée proprement ; elle est notée dans l'état final (« capacité ignorée »).

## Suivi

Voir `cartes-ia-premodern.md` : familles, règle de jeu proposée par carte, état.
