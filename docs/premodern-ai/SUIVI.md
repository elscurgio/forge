# Suivi de la V3

Les contrats T01 sont figés. Le jalon G1 est validé pour la préparation des matchs. Aucun pilote n’est validé.

Après un lot validé, ajouter sur une ligne `OK N révision | fichiers | suites et résultats | preuve`. Si le lot échoue, inscrire `BLOCAGE N cause | premier cas reproductible`. Toute nouvelle ligne de blocage rouvre ce lot et les lots suivants. Conserver les anciens résultats.

Pour ajouter des decks au-delà de la première paire, consigner à part l’identifiant, la version et la preuve de validation de chaque pilote. Le statut d’un lot ne vaut jamais validation d’un pilote supplémentaire.

## Amorçage Cloud

OK T00 a0de0a991a2 | Archive V3, conventions et CI ciblée | Java 17, 742 tests TestNG réussis au SHA de référence, lot.py check et next réussis après import | [Relevé de baseline](BASELINE-T00.md)

## Lot 1 · Architecture

OK T01 e5c2ee16db39a1eee9340a3f740ed995b31b36d0 | [Contrats et dépendances](ARCHITECTURE-T01.md), PremodernContractsTest, contrôle CI | Java 17, 760 réussites en Cloud (2 min 06 s) et en CI (2 min), 0 échec, erreur ou cas ignoré, lot.py check et next réussis | [PR nº 1](https://github.com/elscurgio/forge/pull/1) et [CI du commit intégré](https://github.com/elscurgio/forge/actions/runs/51819376811)

Les 18 cas de contrat s’ajoutent aux 711 cas Smoke, 3 Sparring, 24 Dragonstorm et 4 CommanderDamageRule. Le rapport Cloud `forge-gui-desktop/target/surefire-reports/TEST-TestSuite.xml` a pour SHA-256 `9a32ccfd41c0fd164bd776fbdf267aed23e35fb65efb2d28bb4824bcf8a0cfe5`. Les tests de contrat ne prouvent pas encore l’isolation en partie réelle.

La [PR nº 2](https://github.com/elscurgio/forge/pull/2) a corrigé le scénario défensif de Fog Patch après reproduction sur la base aux graines 12, 47, 50 et 57. Les 100 graines rejouées passent, puis la [baseline intégrée](https://github.com/elscurgio/forge/actions/runs/51818646686) a repassé les 742 cas. La [suite générale de la PR T01](https://github.com/elscurgio/forge/actions/runs/51818671953) reste en échec sur des cas préexistants, dont KickerAiTest reproduit à la graine 13 sur les deux révisions. Aucun changement aux autres modes.

## Lot 1 · Préparation et confidentialité

OK 1 83bbc90803bb8f17313f35fe1bb4abf492f2ef7e | [Préparation T02](PREPARATION-T02.md), catalogue, réserve, match et observations | 827 réussites sur le candidat, puis 67 réussites T02 sur le commit intégré, zéro échec, erreur ou cas ignoré | [PR nº 8](https://github.com/elscurgio/forge/pull/8)

Le SHA de fusion et le candidat compilé ont le même arbre Git, `db92790fca4ded5012389aac9f23a3822727e278`. Les commandes de la CI V3 ont été exécutées dans Codex Cloud. Maven a terminé en 3 min 14 s. SHA-256 des rapports du candidat et du rejeu intégré, respectivement `c7a9f4ab1a661011b41366163a418c5241917b0fedfbf879cef02c6a0c567c01` et `8682b670bc101d094126fc474f79a2b900d44a8c96fccb806fc7269e825b1c49`. Aucun résultat GitHub Actions ou iOS sur la révision finale.

Le BO3 est vérifié par des résultats imposés dans les fixtures. L’exécution des pilotes et l’isolation du simulateur restent aux jalons suivants. T03A et T03B sont prêts.

## Lot 2 · Prototype d’isolation T03A

OK T03A 2377a6219ee27de4836ef5e83dcf1c8d02dd5c46 | [Contrat du prototype](T03A-ISOLATION-SPIKE.md), `PremodernTwinIsolationTest`, `PremodernIsolationSpikeTest` | Java 17, trois cas réussis sur le candidat puis sur le commit intégré, zéro échec, erreur ou cas ignoré | [PR nº 11 et rapport](https://github.com/elscurgio/forge/pull/11)

La [CI V3 du candidat](https://github.com/elscurgio/forge/actions/runs/52056397997) a exécuté 830 cas sans échec, erreur ni cas ignoré. Le candidat `02bf1988379364e60d872c826a6c35c635f3639f` et le commit intégré ont le même arbre, `829f1a5097b97c236bf9f422d59f28be31cc0a0c`. Le rapport Surefire du rejeu intégré a pour SHA-256 `1955558702bcd50e0c47af10e69cfa8f1ceed0f1aac4a50a6dd71293c1c7bbfd`. [CI du commit intégré](https://github.com/elscurgio/forge/actions/runs/52057555634).

Les deux échecs de la [suite générale Java 17](https://github.com/elscurgio/forge/actions/runs/52056397989) sont reproductibles sur la base `b4f39398cc31ee9da8f3dc3cf25326f68e49278d` et sur le candidat. Urza échoue aux mêmes neuf graines sur cent. Commander échoue après remplacement de la base de cartes dans la même JVM. La sélection des deux méthodes seules passe sur les deux SHA. Les conditions et commandes sont consignées dans la PR.

T03A couvre la reconstruction de deux poses de terrain en JVM séparée, la corrélation des réponses et la préservation de l’état réel observé, y compris le RNG et l’annulation. T04A peut démarrer. Le lot 2 et G2 restent à valider.
