# Retours V1 — Carrière roguelike (partie 1) — à implémenter

Contexte : première partie test de la V1 du mode Carrière (fork MtgForge). Le joueur a commencé avec le deck de départ « Barrage » (vert-rouge) et a joué un FNM (3-0, +4 rating, 8 boosters). Les retours ci-dessous viennent de cette session. Chaque point indique le problème observé et le résultat attendu.

Consigne générale : avant de coder un composant d'affichage, vérifier si Forge en fournit déjà un à réutiliser (affichage d'image de carte, aperçu, éditeur de deck visuel). Réutiliser plutôt que recréer.

---

## Priorité 1 — Affichage visuel des cartes (UI)

Le même besoin revient dans quatre écrans : les cartes ne sont montrées qu'en texte (nom + rareté). Idéalement un seul composant partagé d'affichage de carte (image, aperçu agrandi au survol ou au clic).

### 1.1 Éditeur de deck
- Observé : « Edit deck » affiche la decklist en texte et permet d'ajouter / retirer des terrains de base.
- Attendu : éditeur de deck visuel (images des cartes). Forge a déjà un éditeur de deck avec images (vue liste et vue image, panneau d'aperçu, filtres). Vérifier quel écran est branché actuellement et passer à l'éditeur visuel de Forge si possible. Garder la gestion des terrains de base illimités (hors boosters).

### 1.2 Trades
- Observé : le trade fonctionne, avec nom et rareté, mais on ne peut pas identifier la carte.
- Attendu : afficher l'image de chaque carte proposée et demandée dans l'écran de trade, pour savoir exactement ce qu'on échange.

### 1.3 Ouverture de boosters
- Observé : après ouverture, les cartes s'affichent en texte (« Nom (rareté) »).
- Attendu : afficher les images des cartes obtenues.

### 1.4 Choix du deck de départ
- Observé : seuls les noms des decks sont affichés.
- Attendu, pour chaque deck :
  - nom (déjà présent) ;
  - couleurs du deck (symboles de mana) ;
  - set d'origine du precon ;
  - image d'une à trois cartes emblématiques du deck.

---

## Priorité 1 — Ergonomie

### 2.1 Ouverture de boosters en volume
- Observé : 8 boosters à ouvrir un par un, avec le choix du set à chaque booster. Trop long. Le joueur ne veut pas que tous les boosters soient du même set.
- Attendu : permettre d'ouvrir plusieurs boosters d'un coup, avec choix de la répartition des sets une seule fois (ex. nombre par set, ou option « aléatoire parmi les sets du bloc »), puis un écran récapitulatif avec toutes les cartes obtenues en images. Les règles existantes restent : 15 cartes par booster, sans terrain de base, aucune carte dont on possède déjà 4 copies.

### 2.2 Écran « Enter an Event »
- Observé : seul le FNM (entrée 0 rating) est proposé. On ne sait pas si c'est un bug d'affichage ou si les autres événements sont masqués faute de rating.
- Attendu : afficher tous les événements. Ceux qu'on ne peut pas payer sont grisés, avec le coût en rating à côté. Vérifier au passage que ce n'est pas un bug (par exemple si les événements sont filtrés autrement que par le rating).

---

## Priorité 2 — IA

Sujet plus large, à traiter après l'UI mais assez bientôt.

### 3.1 Cartes non jouées par l'IA
- Observé : dans les decks plus « constructed », plusieurs cartes ne sont pas jouées correctement par l'IA (cartes précises non identifiées pour l'instant).
- Priorité : que l'IA sache utiliser toutes les cartes du bloc Invasion.
- À faire : dresser la liste des cartes du bloc Invasion que l'IA ne joue pas ou joue mal (test par simulation IA vs IA, ou parties manuelles), puis corriger carte par carte.

### 3.2 Erreurs de jeu observées
1. **Blocage prématuré (mineur).** L'IA avait une créature 2/3, le joueur une 2/2 plus une autre créature capable de s'engager pour mettre un +1/+1 sur une de ses créatures. La 2/2 pouvait donc devenir 2/3. L'IA a bloqué quand même au lieu de ne pas bloquer. Piste : l'évaluation du blocage ne tient pas compte des capacités activées de l'adversaire.
2. **Mystic Snake mal timé.** L'IA avait Mystic Snake (2/2, Flash, contre un sort à son entrée en jeu). Elle l'a lancé pendant la deuxième phase principale du joueur, donc après les combats, et n'a pas pu bloquer la 1/1 du joueur, qui a infligé des dégâts évitables. Il aurait fallu le lancer après la déclaration des attaquants, comme bloqueur. Piste : choix du moment de jouer les créatures à Flash.

---

## Équilibrage — point de données

- FNM, 3 victoires / 0 défaite : +4 rating, 8 boosters. Conforme à la table de conception (3 victoires = 8 packs / 4 rating). Rien à changer pour l'instant.

## Questions ouvertes

- Bugs : aucun bug de plantage ou de règle signalé pour l'instant.
