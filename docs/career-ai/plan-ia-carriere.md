# Plan de match — IA de Forge pour le mode Carrière

Document de travail pour Claude Code. À exécuter phase par phase, dans le fork local.
Rédigé le 20 oct. 2026 à partir des décisions de l'utilisateur et de l'analyse du code de Forge (master du 19 oct. 2026). Mis à jour le 21 oct. 2026 : inventaire des cartes d'Invasion (`cartes-ia-invasion.md`), lectures d'information cachée trouvées, rôle réévalué en continu.

Les chemins marqués « à vérifier » viennent de l'analyse du dépôt officiel : confirme-les dans le fork avant de modifier quoi que ce soit.

---

## 0. Contexte et décisions

### Cible
- Mode **Carrière** d'abord (le mode roguelike du fork), joué sur **desktop** seulement.
- Bloc de départ : **Invasion** (INV, PLS, APC), 616 cartes uniques hors terrains de base, aucune bannie.
- Le moteur d'IA (`forge-ai`) est partagé : Adventure en profitera ensuite sans travail supplémentaire.

### Priorités
1. **Couverture des cartes** : l'IA doit savoir jouer 100 % des cartes du bloc Invasion. Niveau de base d'abord (jouée sans erreur évidente), raffinement ensuite.
2. **Erreurs grossières de combat** :
   - anticiper les capacités activées **visibles** de l'adversaire (cas observé : blocage d'une 2/3 contre une 2/2 qui pouvait devenir 2/3) ;
   - bloqueurs surprise à Flash (cas observé : Mystic Snake lancé en 2e phase principale adverse au lieu d'après la déclaration des attaquants) ;
   - attaquer selon le rôle (agresseur ou contrôle) ;
   - course aux points de vie sur plusieurs tours.
3. **Archétypes** : contrôle, tempo / Flash, combo (2-3 pièces et moteur). Hors périmètre : verrous, combo-contrôle.

### Contraintes
- **Force maximale** à tous les paliers d'événement. Seuls les decks adverses changent d'un palier à l'autre.
- **Aucune triche** : l'IA ne lit jamais la main adverse ni l'ordre des bibliothèques.
- **Pas d'anticipation de la main adverse** en v1 : l'IA ne devine pas les cartes cachées. Elle utilise en revanche toute l'information visible (permanents, capacités activées, mana disponible, cimetières, cartes déjà révélées).
- **3 s maximum** par décision clé (contrer, lancer un combo, bloquer, balayer).
- **Plans de deck entièrement automatiques**, avec recherche web au besoin (hors jeu, jamais pendant une partie).
- **Bo3** : l'IA fait son mulligan et son sideboard selon le plan de son deck.
- **Validation** : tests de scénario automatiques + simulation IA contre IA.
- Le code reste dans le fork. Pas de contrainte de compatibilité avec le dépôt officiel, mais on garde le code d'IA dans `forge-ai` pour qu'Adventure en profite.

### Règles de travail pour Claude Code
- Avant chaque correction de comportement : écrire le test de scénario qui reproduit l'erreur, vérifier qu'il échoue, corriger, vérifier qu'il passe.
- Après chaque phase : lancer le banc d'essai complet et joindre le rapport (section 2).
- Toute nouvelle logique passe par un **paramètre de profil d'IA** (section 1.4), pour pouvoir comparer ancienne et nouvelle IA dans le même build.
- Préférer une amélioration **générique** (classe d'IA par effet, paramètre `AILogic$` dans le script) à une logique codée pour une seule carte. Code spécifique à une carte seulement en dernier recours.

---

## 1. Phase 0 — Fondations

### 1.1 Repérer où l'IA est branchée dans la Carrière
- Trouver où le mode Carrière crée les duels et quel profil d'IA il donne à l'adversaire.
- Rendre le profil configurable (un profil « Carrière » par défaut).
- Critère : un duel de Carrière peut être lancé avec un profil choisi, sans recompiler.

### 1.2 Audit « aucune triche »
Repérer tous les endroits où l'IA accède à de l'information cachée, et les neutraliser. Pistes à vérifier :
- lectures de la main adverse (`getCardsIn(ZoneType.Hand)` sur un adversaire) dans `forge-ai` ;
- lectures de l'ordre de la bibliothèque (adverse ou la sienne) en dehors des effets qui la révèlent ;
- propriétés de profil `.ai` qui avantagent l'IA au mélange ou à la pioche, s'il y en a ;
- **simulation** (`forge/ai/simulation/`, copie de partie) : vérifier si la copie contient la vraie main et la vraie bibliothèque adverses. Si oui, avant tout usage de la simulation, remplacer :
  - la main adverse par des cartes inertes (même nombre de cartes, aucun effet) ;
  - les bibliothèques par un ordre mélangé.
  (En v2, si l'anticipation est activée, on remplacera les cartes inertes par des échantillons tirés du pool du bloc : c'est la déterminisation de Cowling et al.)
- **Déjà trouvés** (master du 21 oct. 2026, détail dans `cartes-ia-invasion.md`, annexe B) :
  - `ComputerUtilCard.chooseColor` l. 1142 (`MostProminentInHumanDeck`) : compte la main et la bibliothèque adverses (Zombie Boa) ;
  - `ComputerUtilCard.chooseColor` l. 1155 (`MostProminentHumanCreatures`) : repli sur les créatures adverses de toutes les zones ;
  - `PlayerControllerAi.chooseProtectionType` l. 1248 : même repli quand il n'y a pas d'`AILogic` ;
  - `PlayerControllerAi.chooseCardName` l. 1528 (bibliothèque adverse) et l. 1580 (sans `AILogic` : toutes les cartes adverses, ex. Meddling Mage).
  - Correction : ne compter que les zones publiques (champ de bataille, cimetières, exil face visible, cartes révélées).
- Livrable : liste des accès trouvés (fichier, ligne, correction).
- Critère : test automatique qui joue une partie avec une main adverse « piégée » (cartes que l'IA ne pourrait connaître qu'en trichant) et vérifie qu'aucune décision n'en dépend ; aucun accès restant dans la liste.

### 1.3 Tests de scénario automatiques
- Format : réutiliser le format d'état de partie de Forge (celui de « Setup Game State » en mode développeur et du mode Puzzle, à confirmer) : points de vie, main, champ de bataille, cimetière, tour, phase, joueur actif.
- Chaque test contient : un état de départ, éventuellement des actions du joueur humain simulées (ex. déclarer un attaquant), et une **assertion** sur la décision de l'IA (lance X à telle étape, ne bloque pas, cible Y, ne contre pas Z).
- Exécution : JUnit, sans interface, dans la suite de tests Maven. Vérifier s'il existe déjà des tests d'IA dans `forge-gui-desktop/src/test` et s'en inspirer.
- Hasard : si possible, graine fixe pour rendre les tests reproductibles ; sinon, exécuter chaque test N fois et exiger 100 % de réussite.
- Premiers tests (cas réels de la partie 1) :
  1. **Blocage** : IA avec une 2/3 ; joueur avec une 2/2 attaquante et un permanent non engagé capable de donner +1/+1. Attendu : l'IA ne bloque pas.
  2. **Mystic Snake en bloqueur** : joueur attaque avec une 1/1, l'IA a Mystic Snake en main et le mana. Attendu : lancé après la déclaration des attaquants, puis bloque.
  3. **Mystic Snake en contre** : le joueur lance un sort qui vaut d'être contré, l'IA a Mystic Snake. Attendu : lancé en réponse.
- Critère : la suite tourne avec `mvn test` en moins de quelques minutes ; les tests 1 à 3 échouent avant la phase 2 (ils documentent les bugs).

### 1.4 Profils d'IA comparables
- Créer un profil de référence (copie du profil actuel de la Carrière) et un profil « Carrière » qui reçoit les nouvelles logiques.
- Chaque nouvelle logique est activée par un paramètre dans le `.ai` (ex. `CombatPredictActivatedPumps=true`).
- Critère : on peut lancer une simulation « nouvelle IA contre IA de référence » sans changer de build.

---

## 2. Banc d'essai (simulation)

### 2.1 Outil
- Base : le mode `sim` en ligne de commande (`sim -d deck1 deck2 -n N -f format`).
- À ajouter si absent :
  - choix du profil d'IA de chaque joueur ;
  - alternance de qui commence ;
  - export CSV par partie : gagnant, nombre de tours, durée, exceptions, métriques de comportement (2.3) ;
  - exécution en parallèle (plusieurs processus) ;
  - délai maximal par partie (une partie bloquée compte comme une erreur).
- Script `bench` qui lance toute la grille et produit un rapport Markdown.

### 2.2 Protocole
- **Decks** : tous les precons des sets INV, PLS, APC (`forge-gui/res/quest/precons/`, filtrer par set), puis les decks d'acte 2 et 3 dès qu'ils existent.
- **Comparaison principale : nouvelle IA contre IA de référence**, chacune pilotant chaque deck à tour de rôle, en alternant qui commence. 50 % = aucun changement. C'est plus sensible que de comparer deux taux de victoire séparés.
- **Ordres de grandeur statistiques** (IC à 95 %, puissance 80 %) :
  - 200 parties par matchup : ±7 points. Suffit pour repérer une régression grossière.
  - Détecter 55 % contre 50 % en tête-à-tête : ≈ 800 parties au total (matchups agrégés).
  - Une correction ciblée (une carte, un timing de Flash) ne bougera presque jamais le taux de victoire de façon mesurable. Elle se valide par ses tests de scénario et par les métriques de comportement, pas par le taux de victoire.
- **Seuils d'acceptation d'une phase** :
  - aucune régression significative en tête-à-tête (borne basse de l'IC ≥ 48 %) ;
  - zéro exception d'IA nouvelle ;
  - temps de décision dans le budget (2.3) ;
  - amélioration de la métrique de comportement visée par la phase.

### 2.3 Métriques de comportement
Journal de décisions de l'IA (activable par paramètre), agrégé par le banc d'essai :

| Métrique | Ce qu'elle détecte | Phase |
|---|---|---|
| Exceptions d'IA pour 100 parties | Robustesse | Toutes |
| Temps de décision : moyenne, 99e centile, maximum | Budget de 3 s | Toutes |
| Parties bloquées ou trop longues | Boucles, indécision | Toutes |
| Par carte : nombre de fois en main et jouable / nombre de fois jouée | Cartes ignorées | 1 |
| Blocages perdus à cause d'une activation adverse visible | Erreur de blocage | 2 |
| Dégâts reçus alors qu'une créature à Flash en main pouvait bloquer | Timing des Flash | 2 |
| Rôle par tour (agresseur / contrôle), nombre de changements par partie, parties perdues en ayant gardé le mauvais rôle (horloge défavorable ignorée) | Erreur de rôle | 2 |
| Mana inutilisé en fin de tour adverse avec un instant ou un Flash jouable en main | Jeu à vitesse instant | 4 |
| Contres ou removal utilisés sur une menace de faible score | Gaspillage de réponses | 4 |
| Balayages qui détruisent plus de valeur à l'IA qu'à l'adversaire | Mauvais balayage | 4 |
| Combo complet en main et non lancé alors qu'une fenêtre existait | Combo trop passif | 5 |
| Combo lancé et contré ou interrompu | Combo trop pressé | 5 |

---

## 3. Phase 1 — Couverture des cartes d'Invasion (priorité 1)

### 3.0 Point de départ : `cartes-ia-invasion.md`
Inventaire déjà fait sur le master du 21 oct. 2026 (à recouper dans le fork) :
- **103 cartes `AI:RemoveDeck:All`**. En partie, `AiController.getSpellAbilityToPlay()` (l. 1647-1651) retire toute action d'une carte marquée : l'IA ne les lance jamais, même dans un precon. Exceptions : terrains (posés et utilisés pour le mana) et contre-sorts (voie `getPlayableCounters`).
- **66 exemplaires morts** dans 11 des 12 precons du bloc (Burial : 12 sur 60).
- **118 cartes `AI:RemoveDeck:Random` seulement** : jouées par l'IA, exclues seulement des decks aléatoires. À traiter en classe B si besoin.
- Fiche par carte : effet, cause probable du marquage (Confirmé / Probable / À vérifier), correctif, proposition de jeu, et une ligne **Ta règle** que l'utilisateur annote.
- 7 familles de causes, avec un correctif générique chacune (tableau 4.1 de la fiche).
- Un premier CSV des 616 cartes est fourni (`inventaire-invasion.csv` : marqueurs, API, déclencheurs, `AILogic`, chemin du script). L'outil 3.1 doit le reproduire dans le fork, pour pouvoir le relancer sur d'autres blocs et y ajouter la classe B.

Déroulement :
- **Phase 1a — retraits immédiats** : 31 cartes dont la capacité problématique reste refusée par l'IA (surtout des créatures). Retirer le marqueur, passer le test de fumée. Elles ressuscitent 36 des 66 exemplaires morts des precons.
- **Phase 1b — capacités** : coder par famille de causes, dans l'ordre de la fiche (4.3).
- **Règles de l'utilisateur** : chaque ligne « Ta règle » remplie est une spécification. Elle devient au moins deux tests de scénario : un état où la carte doit être jouée de cette façon, un état où elle ne doit pas l'être. Si la règle contredit la proposition de la fiche, la règle de l'utilisateur prime.
- Le filtre en jeu de `AiController` reste en place : il protège contre les cartes pas encore traitées. Une carte quitte le filtre quand on retire son marqueur.
- Cartes que la fiche propose de laisser exclues (Unnatural Selection, Squee's Revenge, Desperate Research, Mana Maze, Planar Overlay, Manipulate Fate, Scouting Trek) : on les garde exclues sauf si l'utilisateur donne une règle. Elles ne sont dans aucun precon. Le critère 3.4 « 100 % en classe C » s'applique aux autres.

### 3.1 Inventaire
Outil qui parcourt les 616 cartes du bloc (`forge-gui/res/editions/` pour la liste, `forge-gui/res/cardsfolder/` pour les scripts) et produit un CSV + un rapport :
- marqueurs d'exclusion des decks d'IA dans le script (`AI:RemoveDeck:All`, `AI:RemoveDeck:Random`) ;
- API utilisées par chaque capacité (`SP$`, `AB$`, `DB$`, déclencheurs) et paramètres `AILogic$` ;
- pour chaque API : la classe d'IA correspondante (`forge-ai/src/main/java/forge/ai/ability/*Ai.java`, correspondance dans `SpellApiToAi`, à vérifier) et si elle refuse toujours de jouer ou n'a qu'une logique minimale ;
- mécaniques qui demandent un choix de l'IA : kicker (payer ou non), cartes doubles (quelle moitié), domaine, coûts optionnels, choix de mode, sacrifices et retours en main imposés.
- Classement de chaque carte :
  - **A** : exclue des decks d'IA ;
  - **B** : non exclue mais logique absente ou minimale pour au moins une de ses capacités ;
  - **C** : supportée.
- Le rapport regroupe les cartes A et B **par cause** (API ou mécanique), car une correction générique en débloque souvent plusieurs.

### 3.2 Correction
- Traiter les causes par nombre de cartes débloquées, en commençant par celles des cartes présentes dans les precons d'Invasion (premiers adversaires de la Carrière).
- Niveau « de base » d'une carte supportée :
  - l'IA la lance ou l'active à un moment raisonnable ;
  - cible légale et sensée (jamais ses propres permanents par erreur, sauf intention) ;
  - pas d'exception ni de boucle ;
  - les choix associés (kicker, moitié de carte double, mode) sont cohérents avec le mana et l'état de la partie.
- Une fois une carte au niveau de base, retirer son marqueur `AI:RemoveDeck` dans le fork.
- Raffinement (2e passe, après les phases 2 à 5) : timing et cibles optimaux pour les cartes qui comptent dans les decks d'acte 2 et 3.

### 3.3 Tests
- **Test de fumée généré pour chaque carte** : un état de partie où la carte est jouable et utile (mana disponible, cible valable). Assertion : l'IA la joue dans le tour, sans exception. Pour les cartes à effet nuisible possible (destruction, sacrifice, dégâts globaux), un deuxième état où la jouer serait mauvais. Assertion : l'IA ne la joue pas.
- Les états sont générés à partir de gabarits par catégorie (removal ciblé, créature, aura, contre, pioche, etc.), puis ajustés à la main seulement pour les cartes qui ne rentrent dans aucun gabarit.
- **Mesure en simulation** : métrique « jouable en main / jouée » par carte (2.3).

### 3.4 Critères d'acceptation
- 100 % des cartes du bloc en classe C, hors cartes laissées exclues volontairement (3.0).
- Chaque règle annotée par l'utilisateur dans `cartes-ia-invasion.md` a ses tests de scénario, au vert.
- Aucun exemplaire mort dans les precons du bloc.
- Aucun marqueur `AI:RemoveDeck:All` restant sur une carte du bloc dans le fork.
- Test de fumée réussi pour chacune des 616 cartes.
- En simulation : aucune carte du bloc qui, jouable en main, n'est jamais jouée sur l'ensemble du banc.
- Aucune régression en tête-à-tête (2.2).

---

## 4. Phase 2 — Erreurs grossières de combat (priorité 2)

Fichiers de départ (à vérifier) : `AiBlockController`, `AiAttackController`, `ComputerUtilCombat` (prédictions de bonus de force et d'endurance), `PermanentCreatureAi` (logique Flash) et les paramètres Flash des profils `.ai`.

### 4.1 Activations adverses visibles
- Lors de l'évaluation d'un blocage ou d'une attaque, ajouter les bonus que l'adversaire **peut** produire avec ses permanents visibles et son mana non engagé : pumps activés, capacités qui engagent pour donner des marqueurs ou un bonus, premiers coups conférés, régénération.
- Hypothèse prudente : l'adversaire utilise la meilleure activation disponible. Pas de supposition sur sa main (contrainte v1).
- Test : scénario 1 de la phase 0 + variantes (bonus d'endurance, régénération, premier coup).

### 4.2 Créatures à Flash
Ordre de décision pour une créature à Flash pendant le tour adverse :
1. si elle a un effet d'entrée qui répond à un sort (ex. contre) et qu'un sort adverse vaut la réponse : la lancer en réponse ;
2. sinon, après la déclaration des attaquants, si elle peut bloquer de façon rentable ou empêcher des dégâts importants : la lancer et bloquer ;
3. sinon, à l'étape de fin du tour adverse ;
4. ne jamais la lancer en 2e phase principale adverse sans raison (aucun bénéfice par rapport à l'étape de fin).
- Tests : scénarios 2 et 3 de la phase 0 + une créature à Flash sans effet d'entrée.

### 4.3 Rôle : agresseur ou contrôle
Principe (« Who's the Beatdown », Flores) : le rôle se décide pour **ce matchup et cet état de partie**, pas une fois pour toutes. Il change souvent d'un tour à l'autre, et se tromper de rôle perd la partie. L'utilisateur insiste sur ce point.
- **Horloge** : pour chaque joueur, nombre de tours pour tuer l'adversaire avec le plateau actuel, en tenant compte des évasions, des bloqueurs disponibles et des dégâts directs visibles.
- **Autres facteurs** : avantage de cartes visible (cartes en main en nombre, permanents), qualité du plateau à long terme (bombes, moteurs d'avantage), et, après la phase 3, l'archétype des deux decks (un deck contrôle face à un aggro reste généralement le contrôle, mais il devient l'agresseur quand l'aggro est à court de menaces).
- **Réévaluation continue** :
  - au début de chaque tour, pour les deux joueurs ;
  - après chaque changement important du plateau dans le même tour : résultat d'un combat, balayage, arrivée ou mort d'une grosse créature, gros gain ou perte de points de vie ;
  - avant chaque décision qui en dépend (attaquer, bloquer, garder du mana, contrer).
- **Stabilité** : une petite marge (hystérésis) évite d'osciller quand les deux horloges sont presque égales. Elle ne doit pas retarder un vrai renversement : si l'écart des horloges dépasse la marge, le rôle change tout de suite.
- **Effets du rôle** :
  - agresseur : accepte des échanges défavorables pour garder l'horloge, dépense son mana dans son tour, utilise ses removal pour dégager le passage ;
  - contrôle : attaque seulement quand c'est sans risque, garde des bloqueurs, garde du mana pour ses réponses (6.1), utilise ses removal sur les menaces.
  - Le rôle module l'agressivité de `AiAttackController` (niveaux d'agressivité existants, à vérifier).
- **Journal** : le rôle de chaque joueur et les deux horloges sont écrits dans le journal de décisions à chaque réévaluation (métrique 2.3).
- **Tests** :
  - l'IA doit attaquer malgré un échange défavorable (elle gagne la course) ;
  - l'IA doit rester en défense ;
  - **renversement en cours de partie** : l'IA agresseur subit un balayage ou voit arriver une grosse créature adverse, et passe en défense au tour suivant ;
  - **renversement dans le tour** : après un combat qui change les horloges, l'IA adapte sa deuxième phase principale (ex. elle garde du mana pour une réponse au lieu de lancer une créature, parce qu'elle est passée en défense) ;
  - contrôle qui devient agresseur quand l'adversaire n'a plus de menaces.

### 4.4 Course aux points de vie
- Avant de déclarer attaques et blocages, comparer les horloges sur plusieurs tours (au moins 2 tours de chaque côté) au lieu d'évaluer le combat isolément.
- Tenir compte des dégâts directs visibles (capacités activées de dégâts sur le champ de bataille).
- Tests : course gagnable si l'IA attaque avec tout ; course perdue si elle ne garde pas un bloqueur.

### 4.5 Critères d'acceptation
- Tests de la phase 0 (1 à 3) et des sections 4.1 à 4.4 au vert.
- Baisse des métriques « blocages perdus à cause d'une activation » et « dégâts reçus avec un Flash en main ».
- Aucune régression en tête-à-tête ; si possible, gain mesurable sur les matchups agressifs.

---

## 5. Phase 3 — Plans de deck automatiques

### 5.1 Rôles des cartes
Étiquetage automatique à partir des scripts :
- menace, finisher (gros impact ou évasion, conditions de victoire) ;
- removal ciblé, removal de masse (balayage) ;
- contre ;
- pioche / avantage de cartes ;
- tuteur (recherche dans la bibliothèque) ;
- accélération de mana ;
- protection (contre, bouclier, hexproof donné, régénération) ;
- pièce de combo (5.3).

### 5.2 Archétype
- Classification à partir des proportions (courbe de mana, nombre de créatures, de réponses, de contres, de pioche, présence de combo) : aggro, midrange, contrôle, tempo, combo.
- Pour les decks connus (acte 2 et 3), comparer avec la description d'archétype trouvée sur le web (articles, listes de tournoi) et ajuster les seuils.

### 5.3 Combos
- Fichier de données des combos du bloc, généré **hors jeu** une fois : compilé depuis des sources publiques (bases de combos, articles de l'époque), filtré sur le pool du bloc. Pour chaque combo : pièces, conditions, résultat.
- Détection automatique simple en complément (ex. boucles de mana ou de pioche évidentes entre deux cartes du deck).
- Aucun accès internet pendant une partie.

### 5.4 Sortie
- Un fichier de plan par deck (ex. `<deck>.plan.json`), généré par une commande en ligne (ex. `plan -d <deck>`), mis en cache, régénérable.
- Contenu : archétype, rôle de chaque carte, pièces de combo, tuteurs, protections, finishers, cartes clés à garder au mulligan.
- Rapport lisible pour relecture (l'utilisateur n'annote rien, mais peut vérifier).

### 5.5 Critères d'acceptation
- Plan généré pour tous les precons d'Invasion et tous les decks d'acte 2 et 3 disponibles.
- Archétype cohérent avec la référence web pour au moins 90 % des decks dont l'archétype est documenté.
- Toutes les combos connues du fichier de données présentes dans un deck y sont détectées.

---

## 6. Phase 4 — Contrôle et tempo

Fichiers de départ (à vérifier) : `CounterAi`, `DestroyAllAi`, `DamageAllAi`, `DrawAi`, réservation de mana (`AiCardMemory`, `ComputerUtilMana`), `GameStateEvaluator` (TODO sur le mana gardé ouvert).

### 6.1 Budget de mana ouvert
- Pendant son tour, l'IA réserve le coût de ses réponses en main (contres, removal instantané, Flash) si l'adversaire a des menaces probables à jouer, au lieu de tout dépenser.
- Décision « se découvrir ou non » : investir dans son tour seulement si le gain dépasse la valeur attendue de la réponse gardée, en fonction du rôle (4.3) et de l'archétype.
- Si le mana réservé n'a pas servi : l'utiliser en fin de tour adverse (6.3).

### 6.2 Score de menace
Remplace les tables « chance de contrer par coût de mana » des profils. Le score combine :
- impact immédiat (force, évasion, dégâts) ;
- avantage durable (moteur de pioche, capacités répétables, bombe) ;
- irréversibilité : l'IA a-t-elle dans sa main ou son plan une réponse qui peut traiter la carte **plus tard** ? Règle : contrer ce qu'on ne peut pas tuer, tuer ce qu'on peut ;
- coût d'opportunité : réponses restantes dans la main et le deck.
- L'IA ne dépense pas une réponse sur une menace sous un seuil, sauf si sa vie est en danger.

### 6.3 Fin de tour adverse
- À l'étape de fin du tour adverse : pioche instantanée, Flash, capacités activées, si le mana est encore libre.

### 6.4 Balayages
- Lancer quand la valeur détruite chez l'adversaire dépasse celle de l'IA d'une marge suffisante.
- Si l'IA n'est pas sous pression, attendre que l'adversaire s'étende davantage.
- Ne pas jouer de créatures avant un balayage prévu.

### 6.5 Avantage de cartes
- Si la simulation est utilisée pour ces décisions : intégrer l'avantage de cartes et le mana gardé ouvert dans `GameStateEvaluator`.
- Respecter le budget de 3 s : limiter la recherche aux décisions clés.

### 6.6 Critères d'acceptation
- Tests de scénario : contrer une bombe mais pas une créature mineure ; tuer plutôt que contrer quand une réponse de rattrapage est en main ; garder le mana pour un contre ; piocher en fin de tour ; balayer au bon moment, ne pas balayer à perte.
- Baisse des métriques « mana inutilisé en fin de tour adverse », « réponses gaspillées », « mauvais balayages ».
- Gain en tête-à-tête sur les matchups où l'IA pilote un deck contrôle ou tempo ; aucune régression ailleurs.

---

## 7. Phase 5 — Combo (2-3 pièces et moteur)

### 7.1 Assemblage
- Suivre les pièces manquantes à partir du plan (5.4).
- Priorité aux tuteurs et à la pioche qui mènent aux pièces.
- Ne jamais défausser, sacrifier ou échanger une pièce sans raison.
- Ne pas exposer une pièce inutilement (ex. ne pas la poser seule sur le champ de bataille quand elle peut attendre).

### 7.2 Lancement
- Conditions : toutes les pièces, le mana nécessaire, et une fenêtre favorable.
- Fenêtre favorable en v1, à partir de l'**information visible seulement** : adversaire engagé, main adverse vide, ou protection disponible pour l'IA. Si aucune fenêtre ne se présente et que l'IA perd la course (4.4), lancer quand même.
- Limite connue : sans anticipation de la main adverse, l'IA ne peut pas juger si le mana ouvert de l'adversaire représente un contre. À revoir si l'anticipation est activée plus tard.
- Appâter : si l'IA a un sort secondaire important et du mana en trop, le lancer avant le combo.

### 7.3 Combos moteur
- Séquencer les sorts du tour (mana, pioche, ordre) avec la simulation existante (`forge/ai/simulation/`), après l'audit 1.2.
- Vérifier que la ligne gagne ou progresse assez avant de s'engager. Profondeur limitée par le budget de 3 s.

### 7.4 Critères d'acceptation
- Tests de scénario : lancer quand la ligne gagne et l'adversaire est engagé ; garder les pièces ; utiliser un tuteur sur la pièce manquante ; séquencement correct d'un tour moteur.
- Baisse des métriques « combo non lancé » et « combo interrompu ».
- Temps de décision dans le budget.

---

## 8. Phase 6 — Bo3 : mulligan et sideboard

### 8.1 Mulligan selon le plan
- Garder selon l'archétype : combo = pièces ou tuteurs + mana ; contrôle = terrains + réponses ; aggro = courbe basse.
- Vérifier la logique de mulligan actuelle de l'IA (à localiser) et la règle de mulligan utilisée par la Carrière.
- Tests : mains à garder et à rejeter par archétype.

### 8.2 Sideboard entre les parties
- Vérifier si Forge a déjà une logique de sideboard pour l'IA ; sinon la créer.
- Source d'information autorisée : uniquement les cartes adverses **vues** pendant les parties précédentes du match (information publique). Jamais la liste de deck du joueur.
- Règles :
  - faire entrer les réponses pertinentes contre les menaces vues (ex. removal d'artefact si des artefacts ont été vus) ;
  - retirer les cartes mortes dans ce matchup ;
  - garder le même nombre de terrains et une courbe cohérente ;
  - garder les pièces de combo et les finishers.
- Tests : sideboard attendu après une partie 1 scénarisée.

### 8.3 Critères d'acceptation
- Tests de mulligan et de sideboard au vert.
- En Bo3 simulé : le taux de victoire de la nouvelle IA en parties 2 et 3 n'est pas inférieur à celui de la partie 1.

---

## 9. Ordre et dépendances

1. Phase 0 (fondations) et banc d'essai.
2. Phase 1 (couverture Invasion). Peut avancer en continu pendant les phases suivantes.
3. Phase 2 (combat). Le rôle (4.3) commence sur l'état visible, puis utilise l'archétype après la phase 3.
4. Phase 3 (plans de deck). Nécessaire pour les phases 4, 5 et 6.
5. Phase 4 (contrôle et tempo).
6. Phase 5 (combo).
7. Phase 6 (Bo3).
8. Passe de raffinement des cartes d'Invasion (3.2).

## 10. Hors périmètre de la v1
- Anticipation de la main adverse (déterminisation avec échantillons du pool).
- Combos de verrou et combo-contrôle.
- Autres blocs que Invasion (le pipeline des phases 1 et 3 doit pouvoir être relancé tel quel sur un autre bloc).
- Sélection des profils dans Adventure (`DuelScene.selectAI()`).
- Plateforme Android.
