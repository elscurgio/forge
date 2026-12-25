# Baseline T00

La révision de référence est [`cb6d51e3bea7909b24449916603e688f97bbd4d1`](https://github.com/elscurgio/forge/commit/cb6d51e3bea7909b24449916603e688f97bbd4d1). Elle correspond au HEAD du checkout Cloud `work` et au HEAD distant de `master` lors de l’amorçage. La branche d’intégration `feature/premodern-ai-v3` part de ce commit.

## Résultat Cloud

Le checkout isolé au SHA de référence a compilé les six modules du réacteur Maven. La commande de test s’est terminée par `BUILD SUCCESS` le 25 décembre 2026 à 11:59:41 UTC, après 3 min 21 s. TestNG a pris 111,8 s.

| Suite desktop | Cas réussis |
| --- | ---: |
| `PremodernSparringTest` | 3 |
| `PremodernSmokeTest` | 711 |
| `DragonstormAiTest` | 24 |
| `CommanderDamageRuleTest` | 4 |
| **Total** | **742** |

Le décompte provient des éléments `testcase` de `forge-gui-desktop/target/surefire-reports/TEST-TestSuite.xml`. Zéro échec, erreur ou cas ignoré. Le SHA-256 du rapport XML Cloud est `4fc227dbaba4723e83ff5e422fa4dbdda6d16e7ad92d24fc071591930e44d639`.

## Reproduire la baseline

Exécuter dans un checkout propre. Versions vérifiées dans Codex Cloud.

- Eclipse Temurin 17.0.21.1+2
- Apache Maven 3.9.11
- Python 3.12.14

```sh
export JAVA_TOOL_OPTIONS=-Djava.awt.headless=true
mvn -B -ntp -pl forge-gui-desktop -am \
  '-Dtest=Premodern*Test,DragonstormAiTest,CommanderDamageRuleTest' \
  '-Dsurefire.failIfNoSpecifiedTests=false' test
python3 docs/premodern-ai/verify-baseline.py forge-gui-desktop/target/surefire-reports
```

Dans cette instance Cloud, Maven a utilisé `-s /workspace/forge-tools/settings.xml -U` pour résoudre les dépendances manquantes via le proxy fourni. La première tentative hors ligne s’arrêtait sur `org.apache.commons:commons-math3:3.6.1` dans `forge-ai`. Le test a réussi après récupération des dépendances.

`AITest` initialise Forge pour les sous-classes TestNG, notamment les suites Premodern et les régressions sélectionnées. Il ne contient aucune méthode annotée `@Test`. Le rapport XML desktop doit contenir des cas de `PremodernSparringTest`, `PremodernSmokeTest`, `DragonstormAiTest` et `CommanderDamageRuleTest`.

Le workflow [Premodern AI V3 baseline](../../.github/workflows/premodern-ai-v3.yml) cible les pushes et les PR visant la branche d’intégration. Il publie les rapports Surefire desktop comme artefact de l’exécution.

## BLOCAGE T00

L’archive attendue est `Forge_Premodern_IA_v3.zip`. La pièce jointe disponible, `Forge_Premodern_IA_v2.zip`, contient le plan V2 et son propre `lot.py`. L’import V3 et la validation des données attendent l’archive V3.

Depuis la racine, `python3 docs/premodern-ai/lot.py check` et `python3 docs/premodern-ai/lot.py next` renvoient chacun le code 2 et `[Errno 2] No such file or directory`. Une fois l’archive V3 disponible, inspecter ses entrées et comparer tout chemin déjà présent avant extraction. Exécuter les deux commandes puis consigner les preuves dans `SUIVI.md`. T01 dépend de la validation de T00.
