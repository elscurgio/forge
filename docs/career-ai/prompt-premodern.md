# Prompt — activer pour l'IA toutes les cartes Premodern

Tu travailles dans mon fork de Forge (`E:\forge_git\forge`, branche `master`, on commite directement sur master, jamais de push sans me demander). Une session précédente a rendu jouables par l'IA les 103 cartes du bloc Invasion désactivées. Je te demande maintenant la même chose pour **toutes les cartes du format Premodern**, sauf les cartes bannies en **Duel Commander**.

## Objectif

- Périmètre : les sets de `forge-gui/res/formats/Casual/Premodern.txt` (29 sets, de 4ED à SCG), soit environ 5 400 cartes.
- Une carte est « désactivée » quand son script dans `forge-gui/res/cardsfolder` contient `AI:RemoveDeck:All`. Il y en a environ 961 dans le périmètre. Ce fork applique ce marqueur strictement : `AiController.getSpellAbilityToPlay()` retire toutes les actions d'une carte marquée, donc elle est morte en partie.
- Exclusions : uniquement les cartes bannies en Duel Commander (https://www.duelcommander.org/banlist/). Récupère la liste toi-même et garde-la dans le dépôt avec sa date. **N'exclus pas** les cartes bannies en Premodern (`Banned:` du fichier de format) : seule la liste Duel Commander compte.
- Fin de la session : 0 marqueur `AI:RemoveDeck:All` dans le périmètre hors exclusions, chaque carte activée jouée correctement dans au moins un scénario de test, tous les tests au vert.
- `AI:RemoveDeck:Random` ne bloque pas le jeu : ce n'est pas l'objectif. Note seulement celles qui se révèlent mal jouées.

## Commence par me poser tes questions

Avant de coder, interroge-moi (une question à la fois, avec ta recommandation). Pour Invasion, nous avions décidé ces points ; demande-moi s'ils tiennent toujours :
- découpage en sessions et ordre de traitement (par famille de cause, par nombre de cartes) ;
- banc de test : il n'y a pas de decks IA Premodern comme pour la Carrière. Propose une source (precons Forge de ces sets, decks générés autour de la carte, decks Premodern réels) ;
- quelles cartes je trouve prioritaires (staples Premodern / Duel Commander).

## Ce qu'il faut savoir du dépôt (appris sur Invasion)

**Documents et outils déjà en place**
- `docs/career-ai/` : plan, fiche par carte (`cartes-ia-invasion.md`, 7 familles de causes), outil d'inventaire `tools/inventory.py`. Il lit `res/editions` et `cardsfolder` et sort un CSV avec les API, déclencheurs, statiques, AILogic et marqueurs de chaque carte. Adapte-le pour qu'il prenne la liste de sets d'un format.
- Le banc existant : mode `bench` dans `forge-gui-desktop/src/main/java/forge/view/CareerBench.java`. Il joue des parties IA contre IA et écrit un CSV par carte (jouable en main / jouée / activable / activée), mais seulement sur les decks de la Carrière.
- Glossaire Carrière : `forge-gui/src/main/java/forge/gamemodes/career/GLOSSARY.md` (terme « Carte morte »).

**Méthode qui a marché, carte par carte ou par famille**
1. Lire le script et la classe `*Ai` de son API (`SpellApiToAi` fait le lien).
2. Écrire un test de scénario rouge : TestNG, `forge-gui-desktop/src/test/java/forge/ai/invasion/*AiTest.java`, classe de base `AITest` avec `initAndCreateGame`, `addCard`, `addCardToZone`, `addToken`, `fillLibrary`, `devModeSet(phase, joueur)`, `playUntilPhase`, `SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa)`. Écris au moins deux tests par règle : un « doit jouer » et un « ne doit pas jouer ».
3. Faire une **correction générique** dans la classe `*Ai` ou par un `AILogic$` réutilisable, jamais un cas codé pour une seule carte.
4. Retirer le marqueur et vérifier que le test passe. Vérifie aussi que le test échoue sans la correction : `git stash` du fichier, relance, `stash pop`.
5. Commiter sur master une fois les tests au vert, avec la ligne `Co-Authored-By` habituelle.

**Logiques génériques déjà écrites (réutilise-les avant d'en créer)**
- Couleur et type : `ColorTricks` (créatures qui changent de couleur pour esquiver ou passer), `LandTypeFix` (changer le type d'un terrain pour lancer un sort en main), logiques `ChooseColorAi` (BlockersColor, BounceColor, SweepColor…), `ChooseTypeAi`, `ChooseNumberAi` (SweepManaValue, LowestLoseLife…), `ChooseCardNameAi`.
- Mana : correcteurs de couleur, créature sacrifiée pour du mana seulement si nécessaire, mana de remplacement (Pulse of Llanowar). Voir `ComputerUtilMana`.
- Anti-triche : `ComputerUtilCard.getCardsKnownTo()`. L'IA ne lit jamais les zones cachées.
- Combat : pumps ciblés visibles des permanents (`ComputerUtilCombat.predictTargetedPumps`), tricks gardés jusqu'aux blocages, mana libre pour les pumps répétables, retrait qui évite une cible protégeable (`ComputerUtil.canBeProtectedFrom`), Fact or Fiction à la fin du tour adverse (`SpellAbilityAi.waitsForOpponentEndStep`).
- Propriétés de profil IA (`AiProps`) : seulement pour le **code partagé générique**. Ajoute chaque nouvelle propriété dans les 4 fichiers `forge-gui/res/ai/{Default,Cautious,Reckless,Experimental}.ai`, qui sont en fins de ligne CRLF. Le chargement ignore une propriété inconnue.

**Pièges rencontrés**
- Maven : `/c/ProgramData/chocolatey/lib/maven/apache-maven-*/bin/mvn.cmd`. Tests IA : `-B -o -pl forge-gui-desktop -am test -Dtest='*AiTest,...' -Dsurefire.failIfNoSpecifiedTests=false`. `-Dtest` attend des noms de classes, un motif de package ne trouve rien. Checkstyle fait échouer le build sur un import inutilisé. Seul échec connu de la suite complète : `GameSimulationTest.testLibraryMovementLosesManaAbility` (Manakin).
- Beaucoup de décisions IA sont aléatoires (chance de garder une carte, de jouer un contre, trades). Teste-les sur plusieurs essais (« au moins une fois sur 20 », « au plus 5 fois sur 20 »), sinon le test sera instable.
- Une carte devient un nouvel objet à chaque changement de zone : compte les cartes par nom (`countCardsWithName`), pas par référence. `getSpellAbilities().get(0)` est le sort, pas la capacité activée.
- Cartes doubles (split, comme Wax // Wane) : la moitié évaluée est une copie sans zone. Utilise `game.getCardState(card)`.
- Avant d'évaluer les sous-capacités, mets sur la carte la couleur, le type, le nombre ou le nom choisi : les sous-capacités sont évaluées avant le choix réel.
- Les scripts Python passés par un heredoc bash perdent les antislashs (`split("\\|")`) : écris tes scripts dans un fichier du scratchpad. Dans les `.properties`, l'apostrophe s'écrit `''` (MessageFormat).
- **Ne recompile jamais le jar** (`package -DskipTests -P windows-linux`) pendant que je joue : vérifie d'abord qu'aucun processus Java `forge-gui-desktop` ne tourne. Les tests Maven, eux, sont sans risque.

## Livrables

- Inventaire Premodern régénéré (CSV), avec la liste Duel Commander en exclusion.
- Une fiche par famille de cause, avec pour chaque carte la règle de jeu que tu proposes. Je peux remplacer une règle par la mienne.
- Les tests de scénario et les commits par famille.
- Un état final : cartes activées, cartes exclues (DC), cartes encore mal jouées.
