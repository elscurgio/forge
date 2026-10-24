# Cartes Premodern que l'IA ne jouait pas — fiche par famille

Document de travail, suite de `plan-ia-premodern.md`. Pour chaque famille : la cause, le correctif (générique quand c'est possible), la règle de jeu que l'IA applique désormais, et les cartes concernées. Tu peux remplacer une règle par la tienne.

Chiffres au départ : 956 cartes `AI:RemoveDeck:All` dans le périmètre, dont 3 cartes d'ante exclues ensuite (Amulet of Quoz, Bronze Tablet, Jeweled Bird) ; restent **953 cartes**.

## Comment une carte est validée

- **Sonde** (`PremodernProbe`) : chaque carte est jouée sur un plateau dimensionné pour elle (`PremodernAiTest.boardFor`) : l'IA a de quoi payer la carte et ses capacités (au moins 7 terrains), trois créatures, un terrain et une carte trop chère en main, des cartes au cimetière ; l'adversaire a sept terrains, trois créatures prêtes à attaquer, un artefact, un enchantement et trois cartes en main (dont un Shock qu'il lance souvent). Quatre variantes : tour de l'IA (GENERIC), tour adverse avec l'IA à 12 points de vie (DEFENSE), adversaire à 7 points de vie avec un seul bloqueur (ATTACK), cimetières pleins (GRAVEYARD). Le journal note la phase, les points de vie, la cible et le sort auquel la carte répond.
- **Revue** : chaque jeu de carte non-créature a été lu ; les jeux nuisibles (sacrifier tout son plateau, payer sa vie jusqu'à 4, s'exiler sa propre créature…) ou inutiles (un brouillard sans attaque) ont été écartés et corrigés.
- **Test de fumée** (`PremodernSmokeTest`, listes `smoke-cast.txt` et `smoke-activate.txt`) : la carte doit être lancée (ou le terrain posé) depuis la main, ou utilisée depuis le champ de bataille, sur l'une des variantes.
- **Tests de règle** : pour chaque correctif, au moins un test « doit jouer » et un « ne doit pas jouer » ; chaque test a été vérifié en échec sans le correctif.

## 1. Jouées correctement sans correctif (≈ 650 cartes)

Le marqueur était inutile : l'IA les lance au bon moment et sur une cible sensée. Les créatures dont l'IA ne sait pas utiliser la capacité sont au moins lancées (capacité ignorée, sans risque). Liste complète dans `smoke-cast.txt` et `smoke-activate.txt`.

## 2. Coûts

### 2.1 Vie payée à répétition
- **Cause** : une capacité qui coûte de la vie, sans {T} ni limite, était évaluée seule à chaque activation, avec un plancher de 4 points de vie. Phyrexian Reclamation et Unspeakable Symbol vidaient l'IA jusqu'à 4, Murderous Betrayal la mettait à 3. UntapAi ignorait le coût en vie (Phyrexian Colossus payait 8 deux fois).
- **Correctif** : propriété `MIN_LIFE_FOR_REPEATABLE_LIFE_COSTS` (10) ; UntapAi vérifie les coûts en vie.
- **Règle** : l'IA garde au moins 10 points de vie après avoir payé une capacité répétable.
- **Cartes** : Phyrexian Reclamation, Unfulfilled Desires, Murderous Betrayal, Phyrexian Colossus, Unspeakable Symbol.

### 2.2 Sacrifice pour un petit effet
- **Cause** : pour payer un coût de sacrifice, l'IA acceptait n'importe quel terrain dès qu'elle en avait six, et ses créatures bon marché. Claws of Gix sacrifiait des créatures pour 1 point de vie, Coral Reef et Mire Shade mangeaient les terrains.
- **Correctif** : propriété `SAC_ONLY_SPARE_FOR_MINOR_EFFECTS`. Pour un effet mineur (gagner de la vie, un marqueur, une carte, meule, regard), l'IA ne sacrifie que ce qu'elle peut perdre : jetons, cartes `SacMe`, cartes menacées, créatures inutiles, et les terrains au-delà de sept (et au-delà de deux de plus que sa carte la plus chère en main), les pires d'abord.
- **Cartes** : Claws of Gix, Mire Shade, Coral Reef, Infernal Tribute, Copper-Leaf Angel (X choisi sur les terrains en trop).

### 2.3 « Sacrifiez n'importe quel nombre de permanents »
- **Cause** : Renounce et Reprocess sacrifiaient tout le plateau, Landslide toutes les Montagnes quelle que soit la vie adverse.
- **Correctif** : même règle que 2.2 ; exception pour des dégâts au joueur qui deviennent mortels (Landslide sacrifie juste assez de Montagnes). Sans rien à sacrifier, le sort n'est pas lancé.
- **Cartes** : Renounce, Reprocess, Landslide.

## 3. Règles propres à une carte (condition IA dans le script)

Mécanismes existants de Forge, sans effet sur les règles du jeu : `AICheckSVar` (condition sur un compteur), `NeedsToPlayVar`, `AITgts` (filtre de cibles), `AILogic$ Never` (l'IA n'active pas cette capacité).

| Carte | Règle de l'IA |
|---|---|
| Paradigm Shift, Morality Shift | seulement si le cimetière est plus gros que la bibliothèque |
| Doomsday | seulement avec 4 cartes ou moins en bibliothèque (rarement lancée) |
| Final Fortune | seulement si la force de ses créatures atteint la vie adverse |
| Biorhythm | seulement contre un adversaire sans créature (il meurt) |
| Cataclysm | seulement si l'adversaire a au moins trois permanents de plus |
| Recantation | sacrifiée seulement avec deux marqueurs ou plus |
| Political Trickery | seulement pour prendre un terrain non base adverse |
| Retraced Image | seulement avec en main une carte du même nom qu'un permanent |
| Fighting Chance | seulement avec des bloqueurs adverses |
| Mercadia's Downfall | seulement après les attaques |
| Oath of Lim-Dûl | seulement si l'adversaire n'a pas de créature |
| Aether Storm | l'IA ne paie jamais pour détruire son propre Aether Storm |
| Telim'Tor's Edict | exile seulement un permanent volé (sinon non lancée) |
| Mogg Cannon | cible seulement un jeton |
| Planar Guide | jouée comme créature 1/1, capacité jamais activée |
| Vexing Arcanix | cible l'adversaire (`AITgts$ Opponent`, pris en compte par ChooseCardNameAi) |
| Wizard Mentor | ne se cible pas elle-même |
| Soulgorger Orgg | jamais lancée : le refus générique des effets d'arrivée nuisibles s'applique (perdre toute sa vie sauf 1) |

## 4. Terrains

Joués et gardés quand ils sont le seul terrain en main (`LandsAiTest`, smoke) : terrains de Homelands et de Mirage, terrains sacrifiables de 5ED, terrains à épuisement de Mercadian Masques, Rhystic Cave, Cabal Coffers, City of Traitors, Phyrexian Tower, Crystal Quarry, Nomad Stadium, Rath's Edge, Winding Canyons.

## 5. Créatures à mue (Onslaught)

La sonde ne voyait pas les sorts face cachée (leur nom est masqué). L'IA les lance face cachée et les retourne : Willbender, Master of the Veil, Aven Liberator, Chromeshell Crab, Weaver of Lies, Voidmage Apprentice, Bane of the Living, Warbreak Trumpeter, Karona's Zealot, Skirk Volcanist, Mistform Seaswift, Mistform Shrieker, Quicksilver Dragon, Mischievous Quanar, Aphetto Alchemist, Birchlore Rangers.

## 6. Tours de combat

Righteousness et Piety : lancés sur un bloqueur menacé (`CombatTricksAiTest`). Shield Wall, Ramosian Rally, Solidarity ne sont pas lancés avant les attaques.

## 7. En cours

Les familles suivantes sont traitées dans l'ordre : coûts de défausse X (cycle des « Dreams »), réponses à un sort, changement de couleur ou de texte, sorts symétriques, cartes restantes.
