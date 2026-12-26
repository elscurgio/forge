# Préparer un match Premodern V3

## Périmètre de développement

Dans le menu Construit du bureau, fournir deux listes 60+15 et passer la propriété JVM `-Dforge.premodern.match=mono-white-control,goblins`. L’ordre est celui des sièges déclarés avant tri. Inverser les deux identifiants pour inverser les sièges. Répéter le même identifiant pour un miroir. Seuls deux adversaires locaux dont au moins une IA, sans ante ni variante, sont éligibles. Sans la propriété, aucune ressource du catalogue n’est chargée par ce parcours.

Chaque liste est contrôlée avec son profil. Les quantités peuvent varier dans les sections déjà couvertes si toutes les contraintes restent satisfaites. Les impressions physiques sont conservées. Un problème de guide, de quantité, d’empreinte ou de légalité interrompt la préparation avant la partie. Les 75 de chaque inscription, les guides et les plans publiés sont consultables avant G1. La consultation ne montre jamais les choix réels de réserve.

**Le bouton de lancement prépare uniquement G1.** Le parcours s’arrête avant le mélange, la pioche et les décisions. Aucun pilote autonome n’est disponible à ce jalon. Le démarrage standard, la revue IA et le spectateur sont exclus de cette préparation. La déclaration ne vaut que pour un seul match. Pour le relancer, `HostedMatch.restartMatch()` restaure d’abord les deux listes.

## Vérifier les dix scénarios

| Cas | Exercice et preuve attendue |
| --- | --- |
| G01, C01 | `PremodernMatchTest` et `PremodernIntegrationTest` exercent le lobby sans écran, les données réelles, le tri humain/IA, les deux ordres et les miroirs. MWC reçoit SURVIVE face à Goblins. Les neuf plans publics et les quantités MWC–Goblins figurent dans la publication. Les réglages restent locaux. |
| C02, C03, C05 | `PremodernCatalogTest` vérifie les références, les impressions, la variante Plains vers City of Traitors, les Armageddon absents ou insuffisants, les guides et empreintes invalides. `PremodernMatchTest` vérifie le diagnostic et le parcours désactivé. |
| G07, G08 | `PremodernSideboardTest` et `PremodernIntegrationTest` vérifient les neuf empreintes publiées, la légalité, les impressions, le retour sans changement, deux victoires à zéro, l’égalité suivie d’une nulle et la restauration au redémarrage. Les résultats sont imposés dans les tests par concession ou nulle. |
| C04 | Les deux choix humains Anarchy ou Pyroblast donnent la même vue avant la distribution. La copie de `GameView.getDeck` reste celle de G1. Réutiliser la préparation dans un second hôte est refusé. |
| G09, C06 | Les tests d’observation comparent les vues, candidats, choix et traces d’une politique témoin, avec contrôle positif sur une main propre différente. Les sentinelles signalent les lectures interdites. Les mues adverses sont indiscernables jusqu’à révélation. La distribution contrôlée est aussi exercée sur les listes réelles. |

Le test d’intégration fait appeler le vrai contrôleur par `Match.prepareAiSideboards` et réutilise la reconstruction du principal et de la réserve de `Match.prepareAllZones`. Le seul adaptateur de chaque siège reçoit son propre paquet. La politique n’obtient que son contexte. Le pilote Goblins et sa réserve dérivée sont prévus en T05C. Les huit fiches adverses restent des brouillons. La simulation isolée, le suivi des révélations et les décisions en cours de jeu restent à vérifier au lot 2.

## Reproduire

Dans un checkout propre, utiliser Java 17 et les commandes de [T00](BASELINE-T00.md). Vérifier le SHA avant et après les tests et utiliser un répertoire Surefire neuf pour chaque exécution.

```sh
git status --short
git rev-parse HEAD
python3 docs/premodern-ai/lot.py check
python3 docs/premodern-ai/lot.py cas 1
export JAVA_TOOL_OPTIONS=-Djava.awt.headless=true
mvn -B -ntp -pl forge-gui-desktop -am \
  '-Dtest=Premodern*Test,DragonstormAiTest,CommanderDamageRuleTest' \
  '-Dsurefire.failIfNoSpecifiedTests=false' test
python3 docs/premodern-ai/verify-baseline.py --require-lot1 forge-gui-desktop/target/surefire-reports
sha256sum forge-gui-desktop/target/surefire-reports/TEST-*.xml
git rev-parse HEAD
```

Dans le Cloud, fournir un `-Duser.home` accessible en écriture si nécessaire. Le vérificateur exige les quatre suites de T00, les contrats et les cinq suites T02, et refuse les erreurs, échecs ou cas ignorés.
