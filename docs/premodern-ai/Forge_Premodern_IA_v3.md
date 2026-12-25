# Forge • IA Premodern par deck

**Plan final V3 · 24 décembre 2026**  
[elscurgio/forge, révision cb6d51e3bea7](https://github.com/elscurgio/forge/tree/cb6d51e3bea7909b24449916603e688f97bbd4d1) · Java 17 · Maven ≥ 3.8.1 · TestNG

**Priorité.** Pouvoir tester ses créations contre 50 decks capables de jouer correctement au niveau Friday Night Magic. Viser la meilleure décision possible dans ce cadre. Un nouveau comportement commun à plusieurs stratégies passe avant une optimisation marginale d’un seul pilote.

**Premier résultat jouable.** Mono White Control (MWC) et Goblins pilotables dans les deux sens, en Construit local et en simulation IA contre IA. Match complet, réserve automatique et décisions explicables. Ensuite, élargir à dix puis à cinquante pilotes par vagues. Les dix listes livrées servent de références. Les deux premières fiches décrivent les pilotes à développer. Les huit autres décrivent les adversaires à compléter.

### Démarrage dans Codex

> Intègre Forge_Premodern_IA_v3.zip à la racine du fork en préservant mes changements. Utilise les données V3 et les chemins de l’archive. Lance `python docs/premodern-ai/lot.py check` puis `python docs/premodern-ai/lot.py next`. Implémente le lot affiché, teste-le et consigne les preuves. Continue avec `python docs/premodern-ai/lot.py suite` dans la même session. Ne charge que les méthodes, profils et scénarios du lot. Corrige le premier écart reproductible avant de poursuivre.

En reprise, `next` réaffiche le contrat commun. L’outil nécessite Python 3.9+ uniquement pour préparer le développement. Sous Windows, `py -3` convient. La préparation d’un deck personnel commence par `python docs/premodern-ai/lot.py primer 1`.

## 0 Contrat commun

- **Périmètre.** Construit Premodern local 1 contre 1 et IA contre IA. Deux victoires, sans ante ni variante. Option désactivée par défaut. Hors profil, conserver Forge à l’identique. Aucun effet sur Career, Quest, Duel Commander ou les préférences globales.
- **Information.** Déclarer avant G1 les deux listes 60+15 et leurs stratégies structurées complètes. L’humain consulte les mêmes informations initiales. Le primer adverse sert immédiatement à anticiper les lignes possibles. Les échanges réellement effectués restent privés. À chaque siège, ne fournir que ses informations autorisées, les observations publiques et les révélations légalement suivies. Aucune lecture du dessus inconnu, même du sien.
- **Architecture.** Un moteur partagé, deux profils de données par match, fonctions Java réutilisables par mécanisme. Forge décide de la légalité et résout le hasard. Aucun appel à un modèle ni accès réseau en partie. Isoler les traces, les mémoires, les simulations et les replis selon le même contrat.
- **Données.** Dans `forge-gui/res/career/premodern/strategy/v1/`, le suffixe v1 désigne le schéma. Utiliser `index.json`, `policy.json`, `lists/<id>.dck`, `primers/<id>.json` et les plans publiés. Les fiches actuelles sont des synthèses. Avant activation, compléter tout élément stratégique manquant pour les deux decks. Étiqueter les règles du guide, les décisions du projet et les interactions imposées par Forge. Un statut de candidat ne valide aucun pilote.
- **Coût.** Vérifier `git status --short` et `git rev-parse HEAD`. S’appuyer sur `AITest` et `PremodernSparringTest`. Éviter toute réécriture globale. Lire une fiche avec `lot.py profil goblins` et les cas utiles avec `lot.py cas G02 G14`. Pour chaque incident, ajouter une reproduction ciblée et limiter les sorties aux écarts.

## 1 Préparer le match et protéger l’information

1. Dans `forge-gui`, proposer `-Dforge.premodern.match=mono-white-control,goblins` pour le lancement local. Associer explicitement les identifiants aux inscriptions avant le tri des sièges de `HostedMatch.startMatch`, puis conserver les associations par `RegisteredPlayer`. Accepter l’ordre inverse et les miroirs. Afficher listes et stratégies avant G1. En test, injecter la même déclaration.
2. Charger une fois avec Gson dans `forge-gui`. Garder les contrats et politiques dans `forge-ai`. Avant `new Match`, régler uniquement ce match via `setGamesPerMatch(3)`, `setAISideboardingEnabled(true)`, `setSideboardForAI(false)` et `setAllowCheatShuffle(false)`. Vérifier London et l’absence de filtrage des mains. Le troisième appel évite de déléguer la réserve de l’IA à l’humain.
3. Charger par `DeckSerializer.fromFile`. Avant `Deck.getValid()`, vérifier noms disponibles, 60/15, copies, `DeckFormat.Constructed.getDeckConformanceProblem` et `FModel.getFormats().get("Premodern").isDeckLegal(deck)`. Un profil explicitement demandé et incompatible produit un diagnostic avant la partie.
4. L’empreinte SHA-256 utilise UTF-8 sans BOM, LF final, `[Main]\n`, puis `quantité nom\n` par nom Forge anglais agrégé et trié en ordre naturel Java. Idem pour `[Sideboard]\n`. Ignorer impressions et illustrations pour comparer, conserver les vrais exemplaires pour jouer. Une liste modifiée garde son profil si son noyau, ses rôles, ses cartes gérées et ses échanges restent valides. Figer alors sa propre empreinte. Une incompatibilité nomme la règle en défaut.
5. Rattacher le contexte à chaque nouveau `PlayerControllerAi` après `match.createGame()` et avant `match.startGame(...)`. L’appel de démarrage tardif suit déjà la préparation des zones. Séparer inscription immuable, état privé du siège et observations de partie. Tester le départ en mode désactivé, le tri des sièges et les variantes.
6. Dans `PlayerControllerAi.sideboard`, intercepter le mode spécialisé avant le plan générique. `Match.prepareAllZones` demande le principal à chaque nouvelle partie après G1. Recalculer depuis le 75 initial, vérifier entrées, sorties, tailles, conservation par exemplaire et légalité. Retourner les 60 sur copie, ou `null` si la cible est déjà atteinte. Forge reconstruit la réserve. Tester les neuf empreintes MWC de `fixtures/audit.json`, les nulles, un 2–0 et `RegisteredPlayer.restoreDeck()` au redémarrage.

**Sortie.** Le parcours de test couvre les dix cas du lot, dont la non-interférence avant mulligan. Garder le mode en développement jusqu’au BO3 des deux pilotes.

## 2 Comparer les lignes sans tricher

**Réglage retenu.** Simuler chaque décision qui offre au moins deux choix légaux distincts, y compris la passe, une cible, une attaque, une défense, un choix de mana ou de mulligan. Exécuter directement une obligation sans alternative. Profondeur variable. Viser au plus 3 s au 95e percentile des choix courants. Accepter 10 s ou davantage sur les décisions difficiles. Ne jamais ajouter de délai artificiel.

### Intégration minimale

- Brancher `AiController.chooseSpellAbilityToPlayImpl` après ses remises à zéro et avant la simulation et le terrain. Raccorder aussi les choix de combat et les décisions différées de `PlayerControllerAi`. Représenter une option par des valeurs immuables, avec mode, X, cibles et financement. L’adaptateur conserve les références Forge. Réévaluer chaque fois que la priorité ou la pile change.
- Construire la vue avant d’énumérer les candidats. `ComputerUtilAbility.getAvailableCards` consulte les sommets des bibliothèques. `getAvailableLandsToPlay` lit celui du joueur. `chooseCardName` peut parcourir la main adverse. Écarter ces parcours en mode strict. Distinguer visibilité d’un objet et permission d’en voir le recto. Suivre les deux surcharges de `reveal`, la provenance des cartes, les doublons, les changements de zone et les mélanges. Une recherche autorisée expire avec son effet.
- `GameCopier` inclut main et bibliothèque avec `PRUNE_HIDDEN_INFO=false`. `SpellAbilityPicker.evaluateSa` prélève du hasard et remplace `MyRandom`. Ne jamais cloner la partie réelle dans cette branche. Reconstruire un état de simulation à partir de la vue autorisée et de cartes hypothétiques cohérentes avec les listes. Utiliser Forge sur cet état avec un générateur local isolé. Vérifier aussi les copies indirectes, callbacks et compteurs globaux. Si l’isolation exige un processus séparé, le réutiliser. Aucune lecture cachée tolérée, même si le résultat ne change pas.
- Fournir les mêmes hypothèses aux lignes concurrentes. Déduire les exemplaires publics et connus sans double comptage. En G1, la réserve enregistrée reste hors de la pioche. Ensuite, combiner des configurations légales plausibles sans lire les échanges. Estimer les réponses par tirage sans remise. Pondérer prudemment par les actions publiques et le primer. Une hypothèse ne devient jamais un fait. Interdire au décideur d’adapter son premier choix à une carte qu’il ne découvre que dans un futur simulé.

### Recherche et temps de réponse

1. Fusionner les actions équivalentes. Comparer d’abord une conséquence par ligne pertinente, puis approfondir les meilleures à hypothèses identiques. Conserver toute victoire ou défense forcée. Face à trop de combinaisons, réduire par dominance justifiée et signaler la couverture. Les budgets initiaux proposés sont 32 et 256 états successeurs par décision. Les calibrer sur la machine cible.
2. **Courant** — examiner la séquence de la phase et les ressources à réserver. **Critique** — inclure les réponses possibles, le combat et le prochain tour utile. Sont critiques le létal, le mulligan, le sideboard, les effets irréversibles, une bascule de rôle et les lignes proches à fort enjeu. Pendant le mulligan, comparer les sorties réalisables jusqu’au troisième tour.
3. Le budget de travail fixe rend le choix reproductible à vue, historique, version et configuration identiques. Une horloge ne départage jamais deux lignes. Respecter `AITimeoutTracker`. `HostedMatch` écrase `game.AI_TIMEOUT` depuis les préférences. Appliquer après cette affectation, pour le match spécialisé uniquement, un garde-fou configurable proposé à 30 s. À expiration, annuler le travail, choisir un repli légal déterministe indépendant de l’ordre d’exploration, marquer l’incident et faire échouer le test de performance.
4. Garder `ALL_CHOICES` par défaut. Si deux séries représentatives après optimisation dépassent 3 s au p95 courant, essayer `CRITICAL_ONLY` sur les mêmes cas. Adopter ce repli entre matchs seulement si les cas obligatoires passent et le gain est mesuré. Même en mode économique, évaluer chaque choix par les règles du primer.

### Arbitrage

La victoire immédiate établie et la prévention d’une défaite visible passent en premier. Puis appliquer le matchup propre, le plan général et les risques adverses. Déroger au guide si une ligne légale démontre un avantage tactique clair. Tracer la ligne écartée, le bénéfice et le risque. Garder le rôle du guide tant qu’il offre une voie de victoire. Une recherche interrompue ne prouve pas une impasse. Préserver l’avance ou prendre un risque utile en retard. Un bluff doit être crédible, légal et profitable selon le modèle adverse.

À égalité, suivre la priorité du primer, préserver les possibilités du prochain tour, puis les ressources. Départager enfin par clé stable de l’action et rang observable. Repli dans l’ordre des principes du deck, de la tactique commune et d’une routine Forge auditée. Distinguer abstention et passe volontaire. `PhaseHandler` traite `null` comme une passe. Revalider avant d’agir, réessayer une fois sans l’action périmée et contrôler le résultat effectif. Ne jamais répéter une action sans progrès.

**Sortie.** P01–P12, y compris la comparaison entre états cachés différents, le rejeu et la preuve qu’une simulation supplémentaire ne modifie pas le hasard de la partie.

## 3 Livrer deux pilotes autonomes

Développer MWC et Goblins ensemble. Les priorités de profil vivent dans les données. Les fonctions communes calculent les ressources, les probabilités, les blocages, les seuils de danger et les choix différés. Respecter les cartes marquées `AI:RemoveDeck` et développer les comportements manquants sans changer les listes.

### Séquençage et parties

- **Ouvertures.** `chooseStartingPlayer` choisit déjà de commencer lorsque Forge accorde le choix. Partager le calcul entre `tuckCardsViaMulligan` et `mulliganKeepHand`. Dans ce fork, `LondonMulligan.mulliganDraw` remet les cartes avant le prochain choix de garder. Comparer les sous-ensembles de sept cartes, sans seconde remise. Tenir compte du play, du matchup, des couleurs et des probabilités de compléter la courbe. F01–F06 et A01–A02 fixent les exemples.
- **MWC.** Deux ou trois sources et un plan à sept, deux sources et une action à six. À cinq, accepter aussi Tomb ou City avec Sphere. Évaluer toute la main. Sur le play, favoriser Sphere T1 si la suite est sûre. Sur la pioche, préserver Swords contre Lackey. Choisir ses réponses selon les menaces prioritaires du matchup. Contre Goblins, partir en survie et revenir au verrou dès stabilisation.
- **Mana et tempo.** Suivre les sources effectivement débitées par `ComputerUtilMana`. Réserver les réponses pendant le tour adverse et le blanc du prochain tour. Éviter les blessures gratuites de Tomb. Diamond arrive engagé. Utiliser le mana de City avant la perte utile. Port à l’entretien adverse si le mana reste disponible. Une Sphere taxe Angel face cachée, sans taxer le retournement, le recyclage ou les activations.
- **Combat et verrou.** Examiner les attaques et blocages distincts, capacités, réponses et course au tour suivant. Wrath avant Angel sauf sauvetage. Protéger Armageddon par un leurre ou une fenêtre propice. Attaquer si profitable puis réévaluer en MAIN2. Deux manas non-terrain constituent un repère. Avec Angel et une Mind Stone, autoriser le verrou si l’avantage est démontré (W01–02). Factory ne survit pas. Scroll exige un financement réaliste. Annoncer le nom à la résolution. Lors du recyclage de Decree, régler le déclenchement de X avant la pioche.
- **Goblins.** Privilégier une source rouge. Calculer les effets de la célérité et l’ordre des attaques de Lackey. Comparer les permanents à mettre en jeu. Exploiter Matron et Ringleader pour la pression ou la relance après Wrath. Réévaluer Goon, Gempalm et le bonus de Piledriver. Ne pas réutiliser simultanément le même mana ou le même Gobelin pour plusieurs activations. Distinguer prévention, déclenchements et interdictions d’activation. Préserver Naturalize pour le verrou pertinent.
- **Arbitrage des guides.** Résoudre les cas évidents par les règles du jeu. Pour une contradiction stratégique importante, comparer les deux lignes sur des positions appariées et consigner la justification. Aucune vérité sur la main adverse ne découle d’une liste ouverte.

### Réserve dans les deux sens

**G2.** Appliquer le plan publié de MWC. Faire entrer une Wrath of God, une Sphere of Law, un Circle of Protection: Red et un Cursed Totem. Sortir deux Armageddon, un Decree of Justice et un Seal of Cleansing. Vérifier les quantités et les empreintes.

**Sans plan publié.** Déduire les entrées à partir des rôles et des cibles possibles du profil adverse. Pour le pilote Goblins, utiliser `derivedBoard` et `boardTags`. Dans le modèle initial, classer une cible observée à 4, plusieurs exemplaires au principal à 3, un seul à 2, une possibilité de réserve à 1, aucune cible à 0. Retenir le meilleur rôle par réponse à partir de 2. À égalité suivre l’ordre du profil. Couper les cartes les moins utiles selon la liste de sorties et les protections. Préserver le noyau et au moins 29 Gobelins sur les 33 de référence. Limite proposée de quatre paires pour cette liste. Si rien ne convient, garder la configuration et tracer pourquoi. Ne jamais interpréter une erreur de données comme une absence de plan.

**G3 et suivantes.** Partir de la cible G2. Sur preuve publique nouvelle et bénéfice supérieur, modifier au plus une paire par rapport à G2, puis reconstruire depuis l’inscription initiale. Exemple H02, après avoir vu Sphere of Law, préférer Tranquil Domain à un Mogg Salvage. Les deux vecteurs Goblins sont des hypothèses de projet à tester. Si l’adaptation coûte trop cher, rejouer la cible G2 sans cumul.

**Sortie.** Cas F, G, A, W et H01–02. Vérifier paiement, PV, pile, zone, cible et carte révélée. Jouer un BO3 autonome complet puis tester chaque pilote contre un humain. Vérifier que le primer adverse influe réellement sur les décisions en comparant une position avec et sans le signal de célérité, toutes les observations réelles restant égales. Valider la paire avant d’investir dans les huit autres pilotes.

## 4 Passer de deux à dix, puis préparer les cinquante

**Une première vague de huit adversaires.** Charger `lot.py profil <id>` et `lot.py cas <id>`. Vérifier chaque plan de réserve de MWC et les trois décisions discriminantes correspondantes. Les plans sont orientés. Aucun échange inverse n’est déduit par symétrie.

| Profil | Points de contrôle | Cas |
|---|---|---|
| stiflenought | Dreadnought, Grid, capacité que Stifle peut contrer | S01–03 |
| enchantress | Linceul d’Argothian, ordre Aura et Presence, Confinement | E01–03 |
| sligh | Tomb, Price of Progress, Vortex | B01–03 |
| landstill | Recyclage sous Standstill, Helix, Factory animée | L01–03 |
| replenish | Crypt en réponse, arrivée des enchantements, Meddling Mage | R01–03 |
| terrageddon | Swords et taille de Terravore selon les deux cimetières | T01–03 |
| moneyball-black | Défausse ciblée, Totem, retournement d’Angel contre Smother | M01–03 |
| the-rock | Exposition à Deed, sacrifice comme coût, taxe sur le sort | K01–03 |

**Convertir en pilotes.** Une fiche adverse ne vaut pas un pilote. Pour chaque deck, compléter son propre mulligan, ses séquences, ses synergies, ses conditions de victoire et de repli, ses choix de réserve et ses contraintes de variante. Vérifier les cartes avec la liste réelle. Les versions d’entraînement existantes de Sligh et Moneyball Black restent intactes. Pour The Rock, conserver la liste de 2501 à 60+15 citée dans le guide. La liste Gattone à 61+15 possède une autre réserve.

**Créations personnelles.** Codex consulte `PRIMER.md` via `lot.py primer 1` à `primer 5` et pose des questions à choix multiples par petits groupes. Préremplir ce que la liste établit, demander les arbitrages personnels, synthétiser une fois le primer complet et l’enregistrer avec ses tests. Pour une variante, ne réouvrir que les règles touchées. Aucun questionnaire au lancement du match.

**Échelle.** Factoriser par rôles et mécanismes. Une liste exige sa propre stratégie, ses signaux adverses et des cas ciblés. Ajouter un plan de paire uniquement si le guide le précise ou si une régression le justifie. Pour 50 decks, générer les 2 450 confrontations orientées hors miroirs comme contrôles de configuration peu coûteux. Réserver les matchs complets aux pilotes nouveaux, aux régressions et aux adversaires représentatifs. Les 40 listes au-delà des dix références restent à sélectionner sur sources vérifiables, en privilégiant la diversité des plans de jeu.

**Sortie.** 24 scénarios de matchup et Z01–02. Valider le processus avec une onzième inscription temporaire. Consigner séparément les profils déclarés, jouables et validés. Ne pas bloquer le rapport initial si des listes ou guides restent à acquérir. Les vagues suivantes reprennent les lots 4 et 5.

## 5 Mesurer la qualité et le coût

- **Adaptation.** Entre parties, garder les observations publiques et les habitudes utiles, perdre toute position privée périmée. Les observations ajustent progressivement les risques du guide. Entre matchs, autoriser uniquement les tendances agrégées du même adversaire contre la même version de deck, sous clé locale et désactivables. Geler la version de cet historique pour le rejeu. Si le développement est trop coûteux, désactiver séparément la persistance, la pondération ou la mémoire interparties. Dans tous les cas, conserver les deux listes et les stratégies initiales.
- **Traces.** Liste blanche par siège, tour, fenêtre, règle, preuve publique, résultat et motif de repli. Conserver les détails privés pour l’analyse du siège concerné après le match. Le tampon global de `AiDecisionTrace` imprime les capacités en clair. Isoler les traces spécialisées. Instrumenter les accès interdits, même si leur résultat ne modifie pas le choix.
- **Comparaison.** Tester les 100 scénarios, les réserves et les replis avec des états jumeaux. Comparer au comportement standard et entre budgets. Pour MWC–Goblins, départ proposé de dix graines × deux premiers joueurs × deux modes de recherche, soit 40 matchs. Fixer listes, pilotes, historique désactivé, versions et matériel. Vérifier le premier joueur réel. Conserver la première divergence et la suite des choix, la graine seule ne suffit pas. Isoler les processus si le hasard de Forge reste global.
- **Mesures.** Compter les choix forcés, simulés ou traités en repli, les dérogations justifiées, les erreurs par pilote, la couverture des règles, les temps p50/p95/max par catégorie et les matchs terminés. Comparer la qualité sur des cas identiques avant de réduire le budget. Le taux de victoire reste descriptif.
- **Validation d’un pilote.** Au minimum, une main à garder et une à rejeter, une séquence proactive, une interaction adverse, un combat ou une condition de victoire, une réserve et un match dans chaque position de départ. Exiger le succès des cas applicables, zéro fuite, action illégale, boucle, expiration ordinaire ou régression du mode standard. Faire relire des décisions réelles pour apprécier le niveau FNM. Les tests automatisés seuls ne certifient pas ce niveau.

**Sortie.** H03–05 et Z03–04. Documenter installation, désactivation, lancement des deux modes, performances, profils validés et écarts restants.

## 6 Vérifier et reprendre

Ajouter les tests TestNG sous `forge-gui-desktop/src/test/java/forge/ai/premodern/`. Nommer les suites `Premodern*Test`. Depuis la racine du fork, lancer la commande ciblée.

```sh
mvn -pl forge-gui-desktop -am "-Dtest=Premodern*Test" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

Contrôler les cas attendus réellement exécutés dans `forge-gui-desktop/target/surefire-reports/`. Une sélection vide ne valide rien. Tester les régressions hors profil avant livraison. Dans `docs/premodern-ai/SUIVI.md`, ajouter `OK N révision | fichiers | tests et résultats | preuve` ou `BLOCAGE N premier écart reproductible`. Après validation, appeler `python docs/premodern-ai/lot.py suite`. En nouvelle session, utiliser `next`. Un blocage rouvre les lots dépendants. Ne pas répéter un audit complet.
<!-- fin-commande -->

## 7 Les 35 décisions de conception

Les lettres renvoient aux réponses du 24 décembre. Une flèche signale le repli accepté. Les valeurs de calibration proposées dans `policy.json` restent modifiables avant match.

| Questions | Choix | Application |
|---|---|---|
| 1–5 | 1D · 2D · 3A · 4C · 5A+D | Maximiser la qualité sous contrainte de couverture. Tester ses créations en priorité. Deux pilotes complets, puis viser 50 decks FNM. Construit et IA contre IA uniquement. |
| 6–10 | 6C · 7D · 8D · 9A → B · 10D | Guide prioritaire. Dérogation tactique prouvée. Comparer les contradictions importantes. Changer de rôle si le plan ne mène plus à la victoire. Séquences sur plusieurs tours. |
| 11–15 | 11E · 12C → B · 13E · 14C · 15D | Profondeur variable. Simuler tout choix réel. 1–3 s acceptables en temps normal et 10 s ou plus si nécessaire. Adapter le risque à la position. Départage stable. |
| 16–21 | 16D · 17C · 18D · 19D → A · 20B → A · 21B → A | Probabilités, séquences publiques et bluff utile. Mémoire par match, tendances du même deck si abordables, révision progressive des hypothèses. |
| 22–25 | 22C · 23B · 24D · 25B | Main complète pour Sphere. Armageddon possible avec un seul artefact de mana. Leurre ou fenêtre favorable. Réponses préservées pour les menaces prioritaires. |
| 26–30 | 26D · 27D · 28D · 29B · 30D | Combat anticipé, mana sur deux tours, mulligan probabiliste, variantes compatibles et primer personnel créé une seule fois avec questions. |
| 31–35 | 31B · 32D → A · 33C · 34C · 35D | Réserve déduite des rôles, adaptation G3 si abordable, support des cartes d’origine, JSON et fonctions Java communes, tests réutilisables. |

### Sources et portée

Les dix couples guide–liste sont consignés dans `index.json`. Les neuf échanges MWC sont transcrits dans `mono-white-control.sideboard.json`. Les échanges Goblins proposés proviennent du projet. Les synthèses des guides ne constituent pas encore des pilotes exécutables.

- [Guide MWC](https://mtgcommand.app/primer/premodern/mono-white-control/) · [liste Torboli](https://www.mtgtop8.com/event?d=900211&e=92178&f=PREM) · [guide Goblins](https://mtgcommand.app/primer/premodern/goblins/) · [liste Fumagalli](https://www.mtgtop8.com/event?d=912799&e=93868&f=PREM).
- Code lu à la révision indiquée en tête du plan. [Match](https://github.com/elscurgio/forge/blob/cb6d51e3bea7909b24449916603e688f97bbd4d1/forge-game/src/main/java/forge/game/Match.java) · [HostedMatch](https://github.com/elscurgio/forge/blob/cb6d51e3bea7909b24449916603e688f97bbd4d1/forge-gui/src/main/java/forge/gamemodes/match/HostedMatch.java) · [AiController](https://github.com/elscurgio/forge/blob/cb6d51e3bea7909b24449916603e688f97bbd4d1/forge-ai/src/main/java/forge/ai/AiController.java) · [GameCopier](https://github.com/elscurgio/forge/blob/cb6d51e3bea7909b24449916603e688f97bbd4d1/forge-ai/src/main/java/forge/ai/simulation/GameCopier.java) · [SpellAbilityPicker](https://github.com/elscurgio/forge/blob/cb6d51e3bea7909b24449916603e688f97bbd4d1/forge-ai/src/main/java/forge/ai/simulation/SpellAbilityPicker.java).
- L’outil Python contrôle les données, leurs empreintes et les exemples de réserve. Le portage dans Forge, les tests Java, le chronométrage et les matchs sont à réaliser.
