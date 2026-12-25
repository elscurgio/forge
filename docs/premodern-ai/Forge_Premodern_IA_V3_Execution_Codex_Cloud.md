# MTG Forge — Plan d'exécution Codex Cloud du V3

25 décembre 2026 — Fork : `elscurgio/forge`

## 1. Contrat et objectif

Le V3 reste la source de vérité fonctionnelle. Ce document précise **l'exécution**, il ne change pas les 35 décisions du V3. Aucune réécriture de Forge, aucun appel à un modèle pendant une partie, aucune consultation des zones cachées non autorisées. Mode spécialisé inactif par défaut, Construit local 1v1 et IA contre IA seulement. Préserver toutes les modifications de Michel, tous les autres modes et les listes de référence.

Livraisons : (1) MWC–Goblins BO3 et non-interférence démontrées; (2) dix pilotes autonomes validés; (3) vagues jusqu'à cinquante pilotes, en privilégiant les comportements communs. Une fiche adverse n'est jamais comptabilisée comme un pilote validé. Le niveau FNM demande une revue de décisions réelles, pas un simple taux de victoire.

## 2. Configuration cloud et GitHub

- Dans ChatGPT/Codex, choisir Cloud et créer/réutiliser un environnement nommé `Forge-Premodern`, connecté au fork `elscurgio/forge`. Vérifier les permissions de commit, push et PR.
- Installer Java 17, Maven >= 3.8.1 et Python >= 3.9. Préparer les dépendances Maven, les tests TestNG, le mode headless de Forge, et si nécessaire un affichage virtuel. Autoriser les domaines de dépendances nécessaires seulement. Ne pas ajouter de secret au dépôt.
- Vérifier le HEAD de la branche de travail actuelle du fork et la relation avec la révision de référence du V3 `cb6d51e3bea7909b24449916603e688f97bbd4d1`. **Ne pas revenir aveuglément à l'ancienne révision.** Si les changements sont divergents ou si master n'est pas le point de départ voulu, demander confirmation.
- Créer `feature/premodern-ai-v3` depuis le HEAD convenu. Ne pas modifier directement master ni `fix/commander-test-isolation`.
- Décompresser dans la racine du checkout, après inspection de l'archive, `Forge_Premodern_IA_v3.zip` (disponible dans la Library; le MD seul ne suffit pas). Préserver tout fichier préexistant. Placer ce document et le plan V3 dans `docs/premodern-ai/` si ce n'est pas déjà fait.
- Documenter les commandes et limites dans un AGENTS.md ciblé, sans écraser les instructions existantes.
- Exécuter `python docs/premodern-ai/lot.py check` et `python docs/premodern-ai/lot.py next`. Ancrer les dépendances des tâches ci-dessous sur le contrat réel de lot.py; ne pas avancer artificiellement son état.
- Établir une baseline (compilation, AITest, PremodernSparringTest s'il existe, tests de régression pertinents). Distinguer les échecs préexistants des échecs introduits. Configurer une CI GitHub Actions ciblée selon les workflows existants; vérifier qu'elle exécute vraiment des tests non vides. N'utiliser aucun build local sur l'ordinateur de Michel.

## 3. Règles de coordination

Réglages recommandés d'après les modèles disponibles en décembre 2026; utiliser le réglage réellement disponible le plus proche. Astra 6.3 pour les décisions les plus risquées, Sol 6.2 pour le développement courant et Luna 6 pour les transformations répétitives. Ultra utile pour explorer des problèmes indépendants; ne pas l'imposer à toutes les tâches. Les tâches Cloud séparées sont la solution sûre si les paramètres modèle/effort individuels des sous-agents ne sont pas exposés.

Une tâche principale coordonne jusqu'à trois spécialistes actifs. Pour des explorations en lecture seule ou audits d'un même diff, les sous-agents suffisent. Pour des changements indépendants, ouvrir des tâches Cloud séparées à partir de **la même révision d'intégration validée**, chacune sur sa branche. Le responsable de chaque tâche ne modifie pas les fichiers possédés par une autre tâche active. Sur une étape séquentielle, garder un seul agent responsable des écritures.

`feature/premodern-ai-v3` est la branche d'intégration. Les branches de travail ci-dessous proviennent de cette branche à une révision explicitement consignée. Chaque tâche produit une PR vers l'intégration (jamais vers la branche principale). Un intégrateur fusionne les PR après review et CI, revalide les tests sur le commit intégré et publie seul le suivi et l'état de lot.py. Ne pas empiler des branches de dépendances non fusionnées sans convention explicite. N'utiliser ni force-push ni reset destructif.

Dans chaque PR :

- Lot V3, objectif, modèle/effort réellement utilisé si connu, SHA de départ, fichiers modifiés, hypothèses et limites.
- Tests exécutés : commandes, nombre de cas, succès/échecs, durée et chemin des rapports. Aucun test ignoré en silence, aucune suite vide.
- Première divergence reproductible, traces sans information interdite, reproduction minimale.
- Vérification du code désactivé par défaut et absence de nouveaux changements hors périmètre.
- Pas de changement de liste, assouplissement des règles ou test supprimé pour obtenir un résultat vert.

Mise à jour de `docs/premodern-ai/SUIVI.md` seulement par l'intégrateur après preuve. `OK N révision | fichiers | tests et résultats | preuve` ou `BLOCAGE N premier écart reproductible`. En reprise, vérifier remote, HEAD, statut, PR intégrées, puis `lot.py next`. Appeler `lot.py suite` seulement après validation et si le contrat du lot le prévoit. Les décisions du V3 persistent dans GitHub et non exclusivement dans le contexte d'une conversation.

## 4. Plan des tâches

| ID | Branche (sous feature/premodern-ai-v3) | Responsable et modèle/effort | Prérequis | Résultat |
|---|---|---|---|---|
| T00 | feature/premodern-ai-v3 | Bootstrap, 6.2 Sol / High | Aucun | Archive en Git, HEAD/base vérifiés, CI, baseline, lot.py check/next, règles AGENTS.md |
| T01 | premodern/01-architecture | Architecte, 6.3 Astra / Extra High | T00 | Contrats Java des profils, vue autorisée, options/actions, contexte par siège, simulation et repli. Cartographie des dépendances, conception testable. Pas de retrofit global. |
| T02A | premodern/02-match | Intégration, 6.2 Sol / High | T01 | Déclaration explicite, HostedMatch, RegisteredPlayer, mode local et tests, Bo3 aux paramètres locaux, Mulligan London, pas de cheat shuffle, affichage listes/primers avant G1. |
| T02B | premodern/02-data | Données, 6.2 Sol / High | T01 | Chargement Gson, listes 60+15, légalité, compatibilité profils, empreintes et validations. Séparer données et hooks Forge. |
| T02C | premodern/02-sideboard | Réserve, 6.2 Sol / High | T01 + interfaces T02A/T02B | Recalcul depuis le 75, préservation exemplaires, neuf empreintes MWC, plans orientés, restoreDeck, nulles et 2–0. L'intégrateur raccorde le seul hook sideboard si conflit. |
| T03A | premodern/03-isolation-spike | Simulation, 6.3 Astra / Extra High | T01 | Prototype minimal : états jumeaux réels à vue identique, simulation à partir de cette vue seulement, RNG isolé, reproductions. Vérifier les contraintes de GameCopier, MyRandom, callbacks et compteurs globaux; décision en faveur d'un processus séparé si nécessaire. |
| T03B | premodern/03-isolation-audit | Audit indépendant, 6.2 Astra / Extra High | T01 | Inventaire en lecture seule des accès aux zones cachées, y compris generate candidates, reveal, top-of-library, fallback, traces; tests adversariaux indépendants. |
| T04A | premodern/04-authorized-view | Simulation, 6.3 Astra / Extra High | T02 intégrées + spike T03A | Vue immuable autorisée, suivi des révélations/doublons/mélanges, échantillons sans remise cohérents avec les 75. Tests d'invariance. |
| T04B | premodern/04-search | Simulation, 6.3 Astra / Extra High | T04A + interface simulateur validée | Évaluation partagée des lignes, budgets déterministes, pass/choices, réponses, état hypothétique, efficacité, timeouts et replis; oracle Forge pour la légalité. |
| T04C | premodern/04-hooks | Intégrateur moteur, 6.3 Astra / Extra High | T04A/B | Hooks uniques AiController et PlayerControllerAi, mana, combat et décisions différées, revalidation, absence de boucle. Tests P01–P12. Ne pas enchaîner si fuite. |
| T05A | premodern/05-shared-mechanics | Mécaniques communes, 6.2 Sol / High | T04 validé | Rôles, mana, pondération des menaces, conditions de victoire/repli, mulligan, combat, séquençage, modules réutilisables. |
| T05B | premodern/05-mwc | Pilote MWC, 6.2 Sol / High (escalade Astra si nécessaire) | T04 + API T05A figée | Primer complet et tactiques : Sphere, Swords, Tomb, Port, Angel, Wrath, Armageddon, Decree, etc.; F/A/W. Correspondance guide, règles et variantes. |
| T05C | premodern/05-goblins | Pilote Goblins, 6.2 Sol / High (escalade Astra si nécessaire) | T04 + API T05A figée | Primer complet : Lackey, Matron, Ringleader, célérité, combat, Gempalm, Piledriver, Naturalize, Goon; réserve G2/G3 avec noyau >=29 Gobelins; cas G/H/F. |
| T06 | premodern/06-pilot-validation | Intégrateur 6.3 Astra / Extra High; QA 6.2 Astra / Extra High | T05 | BO3 autonome dans les deux ordres, miroirs, profils humains consultables; 40 matchs contrôlés selon V3 et comparaison des budgets, performance et non-interférence. Cas obligatoires et régressions hors profil. Revue de décisions par Michel. |
| T07 | premodern/07-profile-factory | Données/architecte, 6.2 Sol / High | T06 | Processus PRIMER.md, schéma JSON validé, fixtures, déclaration/adversaire/jouable/validé, capacité de variantes. |
| T08A | premodern/08-tempo-aggro | 6.2 Sol / High | T07 | Stiflenought + Sligh (S/B). |
| T08B | premodern/08-control-midrange | 6.2 Sol / High | T07 | Landstill + Moneyball Black + The Rock (L/M/K). |
| T08C | premodern/08-synergy | 6.2 Sol / High | T07 | Enchantress + Replenish + Terrageddon (E/R/T). |
| T09 | premodern/09-ten-pilots | Intégrateur, 6.3 Astra / High ou Extra High; QA 6.2 Astra / High | T08A/B/C | 24 cas matchup, Z01–02, réserves orientées MWC, dix pilotes avec cas propres + match dans chaque position de départ, validation d'une 11e inscription temporaire. |
| T10+ | premodern/wave-XX-* | 6.2 Sol / High; 6 Luna / High pour extraction/transformation seulement | T09 | Vagues de 5 à 10 profils jusqu'à 50. Sélection documentée sur sources vérifiables, premiers cas et pilotes complets. Extraire les mécanismes communs dans une PR distincte. |
| TF | premodern/final-validation | Intégrateur 6.3 Astra / Extra High + QA indépendant 6.2 Astra / Extra High | Vagues validées | 2 450 confrontations orientées hors miroirs (validation configuration, pas 2 450 BO3), sélection de matchs complets, rapport des cas/mesures/écarts, H03–05/Z03–04, documentation, PR finale vers master pour validation humaine. |

Les sous-tâches T02A/B peuvent avancer ensemble si les interfaces sont figées; T02C développe ses tests/algorithmes en parallèle mais branche le cycle de match une fois les hooks disponibles. T03A et T03B peuvent commencer pendant le lot 1 en prototype isolé/lecture seule; leur code ne doit pas être fusionné avant les interfaces validées. T04A/B/C restent principalement séquentielles. T05B/C commencent données et fixtures en parallèle, ne modifient pas les mêmes fichiers communs. Les agents T08 utilisent chacun leurs profils; les corrections au moteur partagé sont assignées à un seul agent, avant intégration des profils dépendants.

## 5. Portes de validation

G0 : le cloud compile la révision de base et les tests ciblés s'exécutent réellement. Si les dépendances, les ressources ou la baseline ne sont pas disponibles, résoudre le premier blocage avant de commencer Java.

G1 : lot 1 terminé. Deux ordres de sièges et miroir, BO3 local sans effets globaux, empreintes et sideboards valides, dix cas du lot, mode standard inchangé. Mode spécialisé non activé hors développement.

G2 : lot 2 terminé. P01–P12, aucune consultation illégale même si le résultat ne change pas; états cachés artificiellement différents avec mêmes observations donnent le même choix; le RNG réel ne bouge pas lors d'une simulation supplémentaire. Si nécessaire, processus de simulation isolé. Ne pas diminuer la protection pour sauver du temps.

G3 : lot 3 et contrôles qualité essentiels. MWC et Goblins autonomes; paiements, PV, pile, zones, cibles, interactions et réserves conformes. BO3 terminé, cas dans les deux positions de départ, G2/G3 corrects. Comparaison 10 graines × deux premiers joueurs × deux modes de recherche = 40 matchs de référence, vérifier la position de départ réelle. Rapporter p50/p95/max (ordinaire p95 <=3 s comme cible; garde-fou 30 s proposé), taux de repli, décisions clés, zéro action illégale/boucle/fuite et aucune expiration ordinaire. Comparer qualité avant adoption éventuelle de CRITICAL_ONLY, selon V3. Calibrage final sur matériel cible et relecture humaine distincts de la CI cloud.

G4 : dix pilotes, tests par pilote, régression du noyau commun, 24 cas de matchup et contrôle de la 11e inscription. Le simple respect du schéma ne valide pas un pilote.

G5 : cinquante pilotes validés (selon sources réellement acquises et tests), vecteurs de configuration 2450, matchs ciblés représentatifs, couverture/adaptation et traces. PR finale prête à examiner; activation désactivée par défaut. Ne pas prétendre avoir certifié FNM par les tests seuls.

Commande V3 :

```sh
mvn -pl forge-gui-desktop -am "-Dtest=Premodern*Test" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

Vérifier `forge-gui-desktop/target/surefire-reports/` et les assertions effectivement exécutées, puis une sélection de régressions hors profil. Le CI peut distinguer les tests rapides à chaque PR et les suites de simulation lourdes au passage d'un jalon.

## 6. Premier prompt exact (nouvelle tâche Cloud)

Modèle suggéré : GPT-6.2 Sol / High. Joindre V3 MD, ZIP et ce document.

> Tu es responsable de l'amorçage cloud du projet MTG Forge Premodern IA V3 sur elscurgio/forge. Tout doit se faire dans Codex Cloud et GitHub, sans utilisation de mon ordinateur ou VS Code. Le plan V3 est le contrat fonctionnel; le plan d'exécution Cloud en est le découpage. Exécute uniquement T00 : inspecte les refs/HEAD, préserve mes modifications, crée feature/premodern-ai-v3 depuis la branche actuelle validée, inspecte et importe Forge_Premodern_IA_v3.zip à la racine sans conflit, consigne le plan et les conventions, vérifie Java 17/Maven/Python, mets en place la CI ciblée, lance lot.py check et next, compile et établis la baseline. Vérifie les rapports de tests et les permissions GitHub. Ne modifie ni master ni une branche sans rapport avec le projet. N'entame pas encore le moteur IA. Publie tes changements sur GitHub et une preuve de la baseline; si l'écriture à distance nécessite une action manuelle, indique précisément laquelle. Si un fichier manque, si HEAD est incompatible ou si le build échoue, identifie le premier blocage reproductible plutôt que de masquer le problème. Termine avec le SHA distant, la branche, les résultats, la première tâche prête et les décisions réellement nécessaires.

## 7. Prompt de démarrage de l'intégrateur après T00

Modèle suggéré : GPT-6.3 Astra / Extra High. Si cette configuration n'est pas offerte dans Cloud, choisir l'effort le plus élevé disponible approprié.

> Tu es l'architecte et intégrateur du V3 dans elscurgio/forge. Charge la branche distante feature/premodern-ai-v3, le plan V3, le plan d'exécution Cloud, AGENTS.md et SUIVI.md. Vérifie le SHA distant, la baseline, lot.py check et next. Exécute T01 et organise les prochaines tâches prêtes. Délègue explicitement les investigations parallélisables à des sous-agents (au plus 3 spécialistes simultanés) et sépare les tâches d'écriture sur des branches et PR dédiées lorsque possible. Respecte les modèles et efforts recommandés; si le cloud ne permet pas leur attribution, retourne le lot, le prompt et les branches à lancer en tâches indépendantes. Tu es seul responsable des fusions et de l'état SUIVI.md. Fige les interfaces avant le parallélisme Java. Interdis toute lecture des zones cachées et toute modification des autres modes. Pour chaque PR, réclame des preuves avec tests exécutés et un SHA. Ne valide que sur preuves intégrées. Au premier blocage réel, reproduis-le, fais corriger le responsable et relance les cas dépendants. Ne fusionne jamais vers master sans mon accord. Fais avancer les lots jusqu'au prochain jalon vérifiable, puis publie un bilan concis, les PR et le prochain groupe de tâches prêtes.

## 8. Prompt réutilisable pour n'importe quel spécialiste

> Travaille exclusivement dans Codex Cloud sur le fork elscurgio/forge. Tâche : [ID et description]. Révision de départ : [SHA intégré validé]. Branche : [branche assignée]; base de PR : feature/premodern-ai-v3. Lis seulement les sections applicables du plan V3, les interfaces figées, AGENTS.md, SUIVI.md et les cas du lot. Ne modifie ni les fichiers possédés par un autre agent actif ni le suivi global. N'introduis aucune lecture cachée, aucun assouplissement de test ni changement de liste non approuvé. Implémente et teste; vérifie les rapports TestNG non vides et exécute les régressions pertinentes. Si une dépendance manque, rapporte le premier blocage. Ouvre une PR ciblée vers la branche d'intégration; indique SHA, fichiers, cas exécutés, résultats, mesures et limites. Ne fusionne pas toi-même.

Prompt de QA indépendant :

> Revois cette PR au SHA indiqué en lecture seule d'abord. Cherche activement les violations du contrat V3, les chemins indirects de fuite, les mutations globales, les abus des mocks, les tests vides et les régressions. Reproduis les défauts avec des cas ciblés et communique la première divergence avec fichiers/lignes et commande. Ne propose pas de relâcher les règles pour faire passer un test. Donne une recommandation de fusion fondée sur les preuves.

## 9. Rôle de Michel

Une seule configuration initiale du cloud et des permissions. Puis approbation des décisions réellement importantes : base Git si ambiguë, primer personnel/ambiguïtés stratégiques, éventuellement budget de simulation, revue FNM sur les matchs réellement joués et fusion finale vers master. Les agents s'occupent des fichiers, builds, tests, branches et PR. Une compilation dans Cloud ne garantit pas les temps de réponse de la machine personnelle; renforcer avec mesures représentatives ultérieures. Une phase bloquée par affectation de modèles, permissions ou dépendances doit le signaler explicitement.

