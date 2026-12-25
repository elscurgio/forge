# Suivi de la V3

Les données et les scénarios sont prêts. Les tests Java restent à écrire et à exécuter.

Après un lot validé, ajouter sur une ligne `OK N révision | fichiers | suites et résultats | preuve`. Si le lot échoue, inscrire `BLOCAGE N cause | premier cas reproductible`. Toute nouvelle ligne de blocage rouvre ce lot et les lots suivants. Conserver les anciens résultats.

Pour ajouter des decks au-delà de la première paire, consigner à part l’identifiant, la version et la preuve de validation de chaque pilote. Le statut d’un lot ne vaut jamais validation d’un pilote supplémentaire.

## Amorçage Cloud

OK T00 a0de0a991a2 | Archive V3, conventions et CI ciblée | Java 17, 742 tests TestNG réussis au SHA de référence, lot.py check et next réussis après import | [Relevé de baseline](BASELINE-T00.md)
