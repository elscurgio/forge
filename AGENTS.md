# Premodern IA V3

Ces conventions s’appliquent aux tâches du projet Premodern IA V3.

- Le [plan V3](docs/premodern-ai/Forge_Premodern_IA_v3.md) définit le contrat fonctionnel. Le [plan Cloud](docs/premodern-ai/Forge_Premodern_IA_V3_Execution_Codex_Cloud.md) fixe l’ordre des tâches et les portes de validation.
- Travailler dans Codex Cloud sur `elscurgio/forge`. Vérifier le remote, le SHA et le statut Git à chaque reprise. Préserver les modifications existantes et ouvrir les PR des lots vers `feature/premodern-ai-v3` depuis sa révision intégrée validée. Toute fusion vers `master` exige l’accord de Michel.
- Utiliser Java 17, Maven ≥ 3.8.1 et Python ≥ 3.9. Suivre les commandes de la [baseline T00](docs/premodern-ai/BASELINE-T00.md) et vérifier les rapports Surefire du module desktop. Consigner le SHA, les commandes, les cas réellement exécutés, les échecs, les cas ignorés et les preuves. Reproduire le premier écart avant de poursuivre.
- Après l’import de l’archive V3, lancer `python3 docs/premodern-ai/lot.py check` puis `python3 docs/premodern-ai/lot.py next` depuis la racine. L’intégrateur met à jour `SUIVI.md` avec les preuves. Appeler `lot.py suite` seulement après validation du lot.
- Garder le mode spécialisé désactivé par défaut et limiter le développement au Construit Premodern local 1v1 et à l’IA contre IA. Préserver les listes de référence, les règles Forge et les autres modes. Les décisions et la simulation se limitent aux informations autorisées à chaque siège.
