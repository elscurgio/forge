# Suivi de la V3

Les contrats T01 sont figés. Le lot 1 reste ouvert jusqu’à la vérification intégrée des dix scénarios. Aucun pilote n’est validé.

Après un lot validé, ajouter sur une ligne `OK N révision | fichiers | suites et résultats | preuve`. Si le lot échoue, inscrire `BLOCAGE N cause | premier cas reproductible`. Toute nouvelle ligne de blocage rouvre ce lot et les lots suivants. Conserver les anciens résultats.

Pour ajouter des decks au-delà de la première paire, consigner à part l’identifiant, la version et la preuve de validation de chaque pilote. Le statut d’un lot ne vaut jamais validation d’un pilote supplémentaire.

## Amorçage Cloud

OK T00 a0de0a991a2 | Archive V3, conventions et CI ciblée | Java 17, 742 tests TestNG réussis au SHA de référence, lot.py check et next réussis après import | [Relevé de baseline](BASELINE-T00.md)

## Lot 1 · Architecture

OK T01 e5c2ee16db39a1eee9340a3f740ed995b31b36d0 | [Contrats et dépendances](ARCHITECTURE-T01.md), PremodernContractsTest, contrôle CI | Java 17, 760 réussites en Cloud (2 min 06 s) et en CI (2 min), 0 échec, erreur ou cas ignoré, lot.py check et next réussis | [PR nº 1](https://github.com/elscurgio/forge/pull/1) et [CI du commit intégré](https://github.com/elscurgio/forge/actions/runs/51819376811)

Les 18 cas de contrat s’ajoutent aux 711 cas Smoke, 3 Sparring, 24 Dragonstorm et 4 CommanderDamageRule. Le rapport Cloud `forge-gui-desktop/target/surefire-reports/TEST-TestSuite.xml` a pour SHA-256 `9a32ccfd41c0fd164bd776fbdf267aed23e35fb65efb2d28bb4824bcf8a0cfe5`. Les tests de contrat ne prouvent pas encore l’isolation en partie réelle.

La [PR nº 2](https://github.com/elscurgio/forge/pull/2) a corrigé le scénario défensif de Fog Patch après reproduction sur la base aux graines 12, 47, 50 et 57. Les 100 graines rejouées passent, puis la [baseline intégrée](https://github.com/elscurgio/forge/actions/runs/51818646686) a repassé les 742 cas. La [suite générale de la PR T01](https://github.com/elscurgio/forge/actions/runs/51818671953) reste en échec sur des cas préexistants, dont KickerAiTest reproduit à la graine 13 sur les deux révisions. Aucun changement aux autres modes.
