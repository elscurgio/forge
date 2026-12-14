# MTG Forge — Guidelines de création des cinq decks de base

**Format :** Duel Commander (1v1) · **Archétype de référence :** Midrange · **Version :** 1.0 — 12 décembre 2026

## 1. Objectif

Créer cinq decks de base cohérents, légaux, équilibrés entre eux et exploitables par l’IA de Forge. Chaque deck doit conserver son identité thématique et celle de son commandant, offrir des décisions intéressantes et fonctionner même lorsque le commandant est neutralisé. La priorité est la jouabilité et la diversité des parties, plutôt que la maximisation de la puissance compétitive absolue.

Les termes **DOIT** (contrainte bloquante), **DEVRAIT** (objectif recommandé) et **PEUT** (option) distinguent les exigences des préférences. Les recommandations fonctionnelles et les cibles de courbe ne sont pas des règles officielles de légalité.

## 2. Contraintes obligatoires

- Exactement 100 cartes : un commandant et 99 cartes de bibliothèque. Le profil de ces cinq decks exclut les configurations à plusieurs commandants et les companions, par simplicité de construction.
- Exactement **37 terrains**, sans exception dans ce profil.
- Singleton selon les règles applicables du format ; vérifier les exceptions explicitement autorisées par les règles et les cartes, sans les introduire dans ces decks par défaut (hors terrains de base).
- Respecter l’identité couleur du commandant, y compris les symboles hybrides et phyrexians.
- Vérifier la légalité de chaque carte dans la banlist Duel Commander applicable à la version du projet ; distinguer les interdictions en tant que commandant des interdictions générales.
- Aucun sideboard.
- Toutes les cartes doivent exister dans la base de cartes de Forge et respecter les éventuelles restrictions de sets ou de pool propres au projet.
- Les cartes non jouables par l’IA ne doivent pas être utilisées. Vérifier les scripts et la logique effective de Forge plutôt que supposer qu’une carte implémentée est correctement exploitée par l’IA.
- Toutes les cartes identifiées dans la liste relative aux Géants sont obligatoires dans le deck auquel cette liste s’applique. Ne pas supprimer une carte imposée pour améliorer les ratios, la courbe ou la puissance.

### 2.1. Traitement des cartes imposées (Géants)

1. Charger la liste de référence du projet avant de sélectionner les cartes libres.
2. Résoudre chaque nom vers une carte Forge valide ; conserver l’édition imposée si elle est spécifiée.
3. Réserver les emplacements de toutes les cartes imposées, puis calculer leurs types, coûts et fonctions.
4. Compléter le deck autour de ces cartes, notamment avec des sorts précoces, du ramp et des réponses efficaces.
5. Vérifier que 100 % des entrées imposées sont présentes dans le deck final, commandant compris si une entrée correspond à celui-ci.

Si une carte imposée est illégale, incompatible avec le commandant ou l’IA, introuvable, ou rend les contraintes de composition impossibles, signaler un **BLOCKER**. Ne jamais la retirer ou la remplacer silencieusement. Ne pas déclarer le deck valide tant que le conflit n’est pas résolu.

La liste exacte des Géants n’est pas fournie dans ce document : utiliser le fichier source du projet. L’exigence ne signifie pas ajouter tous les Géants existants ni imposer les mêmes Géants aux quatre autres decks.

## 3. Composition des decks

Les comptes suivants excluent le commandant.

| Catégorie | Cible | Minimum | Maximum |
|---|---:|---:|---:|
| Lands | 37 | 37 | 37 |
| Creatures | 27 | 24 | 30 |
| Non-creature, non-land cards | 35 | 32 | 38 |
| Total bibliothèque | 99 | 99 | 99 |
| Commandant | 1 | 1 | 1 |
| Total deck | 100 | 100 | 100 |

Les marges de ±3 sont liées : `creatures + non_creature_non_land = 62`. Les seules combinaisons valides sont (24,38), (25,37), (26,36), (27,35), (28,34), (29,33), (30,32).

### Convention de comptage

Pour éviter le double comptage, attribuer chaque carte de bibliothèque à une seule catégorie : terrain en priorité, puis créature, puis autre. Pour les cartes à plusieurs faces, utiliser les caractéristiques de la face principale selon les règles applicables en bibliothèque ; une MDFC à face principale non-terrain reste un non-terrain pour le quota de 37, même si elle peut servir de source de mana. Une créature-artefact ou créature-enchantement compte comme créature. Les jetons et le commandant ne comptent pas dans ces quotas. Documenter les cas particuliers.

## 4. Répartition fonctionnelle

Les cibles ci-dessous reprennent le guide de Duel Commander fourni par l’utilisateur. Elles s’appliquent à la bibliothèque ; la contribution du commandant est notée séparément.

| Fonction | Cible | Critères |
|---|---:|---|
| Ramp / Mana Acceleration | 8–12 | Accélération fiable, idéalement aux tours 1–2 ; ne pas confondre fixing seul et accélération. |
| Card Draw / Card Selection | 8–12 | Pioche, sélection ou accès fiable aux cartes utiles ; distinguer avantage net et simple filtrage. |
| Interaction / Removal | 8–12 | Réponses efficaces aux menaces adverses ; privilégier les coûts faibles et les réponses polyvalentes. |
| Threats / Win Conditions | 6–10 | Menaces majeures, finishers ou conditions de victoire réellement exploitables par l’IA. |
| Utility / Synergy | 15–20 | Cartes soutenant le commandant, le thème, la résilience ou le plan de jeu. |

Ces catégories ne sont pas exclusives : une créature qui accélère et pioche peut compter dans deux fonctions, mais n’occupe qu’un emplacement physique. Ne pas additionner les quotas fonctionnels pour obtenir 62. Ne compter une carte dans une fonction que si son effet est suffisamment fiable dans le deck ; ne pas gonfler artificiellement les statistiques. Les terrains utilitaires peuvent contribuer au plan, mais leurs fonctions sont rapportées séparément des cibles de sorts ci-dessus.

### 4.1. Priorités fonctionnelles

- Ramp : favoriser les coûts de 1–2, les sources utilisables immédiatement ou les effets fiables ; un terrain engagé ou un simple filtre ne constitue pas automatiquement du ramp.
- Pioche : combiner sélection précoce et sources de valeur durable ; éviter les moteurs trop lents ou dépendants de conditions rares.
- Interaction : couvrir les créatures, artefacts et enchantements selon les capacités des couleurs ; considérer également les planeswalkers, le cimetière et les menaces non ciblables. Ne pas forcer des réponses hors identité couleur.
- Menaces : distinguer les petites créatures de soutien des véritables menaces de clôture ; prévoir des moyens de gagner indépendamment du commandant.
- Synergie : préférer les cartes utiles seules et meilleures ensemble ; éviter les cartes mortes sans une unique pièce précise.

## 5. Mana curve

### 5.1. Référence fournie (Duel Commander)

| Mana value | Plage du guide fourni | Cible projet |
|---|---:|---:|
| 0–1 | 8–12 | 12 |
| 2 | 12–16 | 16 |
| 3 | 10–14 | 14 |
| 4 | 6–10 | 10 |
| 5+ | 4–8 | 8 |
| Total | 40–60 | 60 |

Le guide fourni ne couvre pas mathématiquement les 62 non-terrains de notre bibliothèque : même toutes les bornes hautes ne donnent que 60. **Convention projet :** utiliser le profil exact suivant comme cible initiale, en ajoutant les deux emplacements manquants aux coûts faibles plutôt qu’aux finishers.

| Mana value | Cible initiale (62 sorts) |
|---|---:|
| 0–1 | 13 |
| 2 | 17 |
| 3 | 14 |
| 4 | 10 |
| 5+ | 8 |
| **Total** | **62** |

Cette adaptation est une recommandation de projet, non une prescription officielle. Elle n’est pas bloquante : les cartes imposées, notamment les Géants, peuvent justifier une courbe plus haute. Dans ce cas, réduire les autres sorts chers et privilégier l’accélération précoce. Rapporter toute déviation et sa justification.

- Chercher à jouer des cartes utiles dès les tours 1–2 et à utiliser efficacement le mana aux tours 3–4.
- Éviter les sorts à 6+ mana sans impact majeur ou moyen fiable de les lancer.
- Mesurer la mana value selon les règles de Magic ; pour X, coûts alternatifs, réductions et cartes à plusieurs faces, documenter aussi le coût réellement attendu en partie.
- Analyser le coût du commandant séparément, y compris la commander tax ; ne pas l’ajouter aux 62 sorts de la bibliothèque.

## 6. Mana base — exactement 37 lands

- Construire la base de mana à partir des besoins réels en couleurs, et pas uniquement du nombre de cartes de chaque couleur.
- Prioriser les couleurs requises aux tours 1–2, les doubles symboles précoces et les couleurs nécessaires au commandant.
- Utiliser les terrains multicolores, fetchlands et terrains utilitaires seulement s’ils sont légaux, disponibles et pertinents dans Forge.
- Éviter l’excès de terrains entrant engagés et de terrains incolores qui empêchent de jouer les sorts à temps.
- Vérifier les cibles des fetchlands, les types de terrains requis par les effets de ramp et les conditions d’arrivée dégagée.
- Compter les sources de chaque couleur et identifier les sources réellement utilisables au tour requis ; une source conditionnelle ne vaut pas toujours une source inconditionnelle.
- Le ramp et les MDFC ne permettent jamais de réduire le quota physique de 37 terrains.

## 7. Identité et équilibre des cinq decks

Pour chaque deck, définir avant construction : commandant, couleurs, thème, cartes obligatoires, plan des premiers tours, moteur de valeur et conditions de victoire. Utiliser le même cadre Midrange pour les cinq decks, sans les transformer en cinq listes génériques identiques.

- Respecter le thème ; choisir les cartes de soutien les plus efficaces pour ce thème plutôt que les staples sans discernement.
- Garder des réponses et une pression comparables entre les decks, adaptées à leurs couleurs.
- Éviter qu’un deck repose sur une combinaison déterministe ou un verrou particulièrement difficile à gérer par les quatre autres, sauf objectif de design explicite.
- Aucun budget monétaire n’est imposé ici : pour Forge, privilégier la disponibilité, la jouabilité et l’équilibre. Si un objectif papier est ajouté, traiter le budget comme une contrainte distincte.

## 8. Compatibilité Forge AI

1. Vérifier les noms anglais et les éditions dans la base locale du projet.
2. Inspecter les scripts de cartes et les exclusions AI, dont `AI:RemoveDeck`, dans la version de Forge utilisée. Ne pas assimiler automatiquement toutes les valeurs de ce tag à la même interdiction : vérifier leur sémantique effective et le mode de jeu ciblé.
3. Éviter les cartes dont l’efficacité dépend de séquences complexes, de choix adversariaux subtils, de tutorat très spécifique ou de boucles que l’IA ne sait pas exécuter, à moins de les avoir testées avec succès.
4. Vérifier que l’IA sait utiliser le commandant, le ramp, le removal et les synergies centrales dans le contexte réel du deck.
5. Pour toute carte obligatoire incompatible, produire un blocker et proposer une correction de l’IA ou une exception soumise à décision, jamais une substitution automatique.

## 9. Workflow de génération

1. Charger la configuration des cinq decks, les pools de cartes, les listes imposées, la banlist applicable et la base Forge.
2. Valider les commandants et réserver toutes les cartes imposées.
3. Calculer les places restantes par type, mana value et fonction.
4. Sélectionner les cartes de soutien en privilégiant les besoins non couverts et les synergies fiables.
5. Construire et vérifier les 37 terrains ; réviser la sélection si les exigences colorées sont incohérentes.
6. Compléter exactement les 99 cartes de bibliothèque et valider les contraintes.
7. Exporter au format `.dck` compatible avec la version du projet, avec sections commandant et bibliothèque (habituellement `[Commander]` et `[Main]`) et entrées `quantité Nom anglais|SET` si le projet exige les éditions. Ne pas inventer de code de set ; ne pas créer de sideboard.
8. Tester, analyser puis ajuster les cartes non obligatoires, sans changer les contraintes bloquantes.

## 10. Tests et balancing

### 10.1. Goldfish

Faire au minimum 20 simulations par deck comme premier contrôle proposé. Utiliser les règles Duel Commander : 20 points de vie, London Mulligan, aucune condition de victoire par commander damage. Alterner play/draw et observer les mains initiales, les mulligans, les land drops, les couleurs disponibles, les sorts jouables aux tours 1–4 et la vitesse de développement. Le goldfish ne mesure pas la qualité de l’interaction.

### 10.2. Matchups IA vs IA

Pour cinq decks, il existe 10 paires distinctes. Première passe proposée : 40 parties par paire (20 par position de départ), soit 400 parties, avec graines reproductibles si le moteur le permet. Rapporter victoires, défaites, nulles et erreurs séparément. Observer également les parties non interactives, les cartes mortes en main, les problèmes de mana et les erreurs de pilotage de l’IA.

Viser un win rate global proche de 50 % pour chaque deck, et utiliser 40–60 % comme zone indicative d’investigation par matchup, non comme critère statistique absolu. Un résultat hors plage déclenche une analyse ; augmenter l’échantillon avant de conclure. Ne pas sacrifier l’identité d’un deck pour obtenir artificiellement 50 % partout.

### 10.3. Ordre des corrections

Corriger d’abord les problèmes de légalité et d’IA, puis les problèmes de mana, de courbe, d’interaction et enfin de puissance. Modifier un petit groupe de cartes libres à la fois ; consigner les changements et refaire les tests concernés.

## 11. Rapport de validation obligatoire

Produire un rapport par deck contenant :

- Nom, commandant, identité couleur, version Forge, version/date de banlist et pool utilisé.
- Total, lands, creatures, non-creature non-land ; résultat PASS/FAIL pour chaque contrainte.
- Couverture des cartes imposées (présentes / requises), noms manquants ou incompatibles.
- Distribution de mana value, coût du commandant, sources par couleur, nombre de terrains engagés ou conditionnels.
- Comptes fonctionnels et liste des cartes associées à chaque fonction.
- Cartes à risque pour l’IA et résultats des vérifications.
- Résultats des tests, écarts aux cibles, justification et changements proposés.

### Statuts

- **FAIL / BLOCKER** : violation d’une contrainte obligatoire ; deck non approuvé.
- **WARNING** : écart à une recommandation (courbe, fonctions, équilibre) ou risque à examiner ; justification requise.
- **PASS STRUCTURAL** : toutes les contraintes obligatoires vérifiables sont satisfaites.
- **PASS TESTED** : validation structurelle et tests effectués, résultats documentés et problèmes bloquants résolus.
- **NOT TESTED** : aucune affirmation de compatibilité ou d’équilibre empirique ne doit être faite sans tests.

### Invariants pour un validateur automatisé

```text
commander_count == 1
library_count == 99
total_count == 100
land_count == 37
24 <= creature_count <= 30
32 <= noncreature_nonland_count <= 38
creature_count + noncreature_nonland_count == 62
sideboard_count == 0
all_required_cards_present == true
all_cards_legal == true
all_cards_available_in_project == true
all_cards_ai_compatible == true
```

Les compteurs représentent des quantités de cartes, pas seulement des lignes du fichier. Les données inconnues ne valent jamais `true` par défaut.

## 12. Sources et portée

- Guide de construction Duel Commander : extrait fourni par l’utilisateur (plages fonctionnelles, mana curve et conseils de construction). Page de référence indiquée dans la conversation : https://www.duelcommander.org/rules/quickrules/ ; contenu non revérifié en ligne pour cette rédaction.
- `Duel_Commander_Comprehensive_Rules.pdf`, document fourni au projet : règles 104, 206, 300–305 et 401–404. Le document affiche une couverture « December 2026 » mais un pied final indiquant septembre 2025 ; confirmer la version officielle applicable avant une validation de tournoi.
- Banlist officielle indiquée dans ce document : https://duelcommander.com/banlist — à vérifier lors de la génération effective.
- Contraintes propres au projet : 37 lands, 27 ±3 creatures, 35 ±3 non-creature non-land, inclusion intégrale de la liste des Géants et cinq decks de base.
- Les conventions de comptage, la courbe ajustée, les tests, les seuils et les procédures Forge sont des propositions opérationnelles de ce guideline. Ils ne constituent pas des résultats empiriques ni des règles officielles Duel Commander.
