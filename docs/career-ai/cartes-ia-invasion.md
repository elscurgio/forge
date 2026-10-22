# Cartes du bloc Invasion que l'IA ne joue pas — fiche par carte

Document de travail pour Claude Code (phase 1 du plan `plan-ia-carriere.md`) et pour annotation par l'utilisateur.
Source : dépôt Forge officiel, master du 21 oct. 2026 (commit d96a07c). 616 cartes uniques du bloc (INV, PLS, APC), hors terrains de base.
Chemins de code relatifs à `forge-ai/src/main/java/forge/ai/`. Vérifie-les dans le fork avant de modifier.

---

## 1. Ce que veulent dire les marqueurs

### `AI:RemoveDeck:All` — 103 cartes
- La carte est retirée des decks générés pour l'IA.
- **En partie, l'IA ne la lance jamais et n'active jamais ses capacités, même si elle est dans son deck.** `AiController.getSpellAbilityToPlay()` (l. 1647-1651) retire de la liste toute action dont la carte source est marquée. Le code porte le commentaire « TODO allow when experimental profile? ».
- Exceptions :
  - les **terrains** sont posés normalement (le choix des terrains passe ailleurs) et leurs capacités de mana servent à payer ;
  - les **contre-sorts** passent par une autre voie (`AiController.getPlayableCounters`, l. 414) et peuvent être lancés (ex. Prohibit) ;
  - l'IA ne fait jamais entrer une carte marquée au sideboard (`PlayerControllerAi`, l. 156).
- Conséquence : retirer le marqueur suffit à rendre la carte jouable. Ce qui se passe ensuite dépend de la logique d'IA de chaque capacité : soit elle refuse proprement (la carte est jouée « à moitié », sans sa capacité), soit elle joue mal.

### `AI:RemoveDeck:Random` seul — 118 cartes
- L'IA les joue normalement. Elles sont seulement écartées des decks **générés au hasard**, parce qu'elles dépendent d'un deck construit autour (domaine, cartes anti-couleur, effets symétriques).
- Elles ne bloquent pas la Carrière, qui utilise des decks fixes. Liste en annexe A.
- Certaines sont des cartes clés du construit (ex. Pernicious Deed, Meddling Mage, les « volvers ») : leur qualité de jeu sera vérifiée par l'inventaire de classe B (plan 3.1).

### Pourquoi une carte est marquée
Les scripts ne le disent pas (un seul commentaire, sur Sawtooth Loon). Les causes ci-dessous sont déduites du script de la carte et du code de l'IA, avec un niveau de confiance :
- **Confirmé** : le code de l'IA refuse explicitement ce type d'effet (fichier et ligne cités) ;
- **Probable** : l'IA a une logique pour ce type d'effet, mais elle ne gère pas la particularité de la carte. À vérifier par un test de scénario avant de corriger ;
- **À vérifier** : pas de cause évidente ; le marquage est peut-être ancien.

---

## 2. Impact sur la Carrière : cartes mortes dans les precons

37 des 103 cartes sont dans 11 des 12 precons du bloc. L'IA ne les lance jamais : ce sont des cartes mortes dans sa main.

| Precon | Set | Cartes marquées (exemplaires) | Mortes en partie (sur 60) |
|---|---|---|---|
| Burial | APC | Putrid Warrior ×4, Quagmire Druid ×2, Zombie Boa ×2, Dead Ringers ×2, Chromatic Sphere ×2 | **12** |
| Barrage | PLS | Alpha Kavu ×2, Nomadic Elf ×2, Fertile Ground ×2, Kavu Recluse, Root Greevil, Magma Burst | **9** |
| Comeback | PLS | Tidal Visionary ×3, Sisay's Ingenuity ×2, Guard Dogs, Sawtooth Loon, Waterspout Elemental, Mana Cylix, Ancient Spring (terrain, joué) | **9** |
| Scout | PLS | Fertile Ground ×2, Aurora Griffin, Mirrorwood Treefolk, Nomadic Elf, Radiant Kavu, Magma Burst, Pollen Remedy, Geothermal Crevice et Irrigation Ditch (terrains, joués) | **8** |
| Whirlpool | APC | Chromatic Sphere ×2, Metathran Transport, Rainbow Crow, Whirlpool Warrior, Bloodfire Infusion | **6** |
| Pandemonium | APC | Fertile Ground ×2, Helionaut, Nomadic Elf, Captain's Maneuver | **5** |
| Swoop | APC | Chromatic Sphere ×2, Rainbow Crow, Tidal Visionary, Fertile Ground | **5** |
| Dismissal | INV | Dream Thrush ×2, Nightscape Apprentice, Tidal Visionary, Sulfur Vent (terrain, joué), Prohibit (contre-sort, jouable) | **4** |
| Spectrum | INV | Fertile Ground ×3, Nomadic Elf | **4** |
| Blowout | INV | Phyrexian Delver, Mourning | **2** |
| Domain | PLS | Treva's Charm, Kavu Recluse | **2** |
| Heavy Duty | INV | — | 0 |

- Total : **66 exemplaires morts** dans les 12 precons.
- Burial joue à 48 cartes utiles sur 60. Barrage (ton deck de départ, aussi adversaire possible) à 51.
- Cartes les plus fréquentes : Fertile Ground (10 exemplaires, 5 decks), Chromatic Sphere (6), Nomadic Elf (5), Tidal Visionary (5), Putrid Warrior (4).

---

## 3. Comment annoter

- Chaque carte a une **proposition de jeu** (la mienne). Réponds « OK », corrige ou complète.
- Ce qui aide le plus Claude Code :
  - quand la jouer (tour, phase, état du plateau) ;
  - sur quoi la cibler ;
  - quand **ne pas** la jouer ;
  - les choix (couleur, type, mode, kicker, valeur de X) ;
  - un exemple concret de situation.
- Tu peux répondre en vrac dans le chat (« Fertile Ground : … ») ; je reporte dans la ligne **Ta règle**.
- Chaque règle annotée devient un test de scénario (plan 1.3) : situation où la carte doit être jouée, situation où elle ne doit pas l'être.
- Ligne **Retirer le marqueur tout de suite** :
  - **Oui** : la carte devient utile sans risque, car la capacité problématique reste refusée par l'IA (la carte est jouée sans sa capacité) ;
  - **Non** : l'IA ferait une erreur, ou la carte resterait inutile ;
  - **À tester** : dépend d'un comportement à confirmer.
  - Tout retrait passe par le test de fumée de la carte (plan 3.3).

---

## 4. Synthèse pour Claude Code

### 4.1 Familles de causes et correctifs génériques

| # | Famille | Cartes | Cause dans le code | Correctif générique |
|---|---|---|---|---|
| 1 | Mana | 22 | `ComputerUtilMana.getAIPlayableMana()` (l. 1838) ignore les capacités de mana qui coûtent du mana, sauf les « filtres » rentables d'une couleur fixe (`isFilterManaAbility`, l. 1883). Les capacités de sacrifice sans coût en mana restent candidates pour payer (risque de sacrifice inutile, à vérifier). | Correcteurs de couleur ; sacrifice pour payer seulement si nécessaire ; mana supplémentaire des auras et remplacements |
| 2 | Choix sans logique | 21 | `ChooseColorAi` (l. 24), `ChooseTypeAi` (l. 27), `ChooseNumberAi` (l. 15) renvoient `MissingLogic` sans paramètre `AILogic`. `AnimateAi` refuse un Animate ciblé sans logique (l. 472-476 : « Those can just use AI:RemoveDeck:All »). `ChangeText` n'a pas de classe d'IA (`SpellApiToAi`, l. 231-233). | Nouvelles valeurs `AILogic` : astuce de couleur, correction de mana par type de terrain, choix de type ou de nombre qui maximise la valeur détruite chez l'adversaire |
| 3 | Logique existante incomplète | 16 | La classe d'IA existe, mais ignore une condition de la carte (couleurs identiques, coût de mana de la cible, dégâts à soi-même, couleur du mana payé) ou lit de l'information cachée | Vérifier la condition avant de cibler ou de lancer ; corriger les logiques qui trichent |
| 4 | Prévention et redirection de dégâts | 7 | `EffectAi` sans `AILogic`, `DamagePreventAi` limité, redirection complexe | Logique « sauver une créature en combat ou face à un burn » ; « brouillard » pour ses créatures avant une attaque |
| 5 | Sacrifice ou vie comme coût | 11 | Coût additionnel de sacrifice ou de vie non évalué | Choisir la ressource sacrifiée la moins utile (jeton, créature condamnée) ; plancher de points de vie |
| 6 | Effets symétriques ou à double tranchant | 13 | Effets qui touchent aussi l'IA, ou choix cachés | Lancer seulement si le bilan net est positif pour l'IA ; certaines cartes à exclure volontairement |
| 7 | Cartes de situation | 13 | Ciblage, timing ou décision propre à la carte | Logique au cas par cas |

### 4.2 Phase 1a : retraits immédiats
31 cartes peuvent probablement être démarquées tout de suite (ligne « Retirer le marqueur : Oui »), sous réserve de leur test de fumée. Ce sont surtout des créatures dont seule la capacité pose problème : l'IA les lancera et ignorera la capacité, ce qui vaut mieux qu'une carte morte.
- Elles ressuscitent **36 des 66 exemplaires morts** des precons.
- Liste : Fertile Ground, Nomadic Elf, Helionaut, Ceta Disciple, Bog Initiate, les 5 Attendants, les 5 terrains sacrifiables (effet seulement sur la construction de decks), Tidal Visionary, Rainbow Crow, Metathran Transport, Aurora Griffin, Blind Seer, Vodalian Mystic, Root Greevil, Dream Thrush, Sea Snidd, Reef Shaman, Slimy Kavu, Kavu Recluse, Tundra Kavu, Putrid Warrior, Radiant Kavu, Mirrorwood Treefolk.
- La phase 1b code ensuite la capacité de chacune, selon les règles annotées.

### 4.3 Ordre de traitement recommandé
1. Phase 1a (retraits immédiats).
2. Cartes des precons, par nombre d'exemplaires : Fertile Ground, Chromatic Sphere, Nomadic Elf, Tidal Visionary, Putrid Warrior, puis le reste des precons.
3. Correctifs génériques par famille, dans l'ordre 1, 2, 3 (les plus grosses familles et les causes confirmées).
4. Cartes restantes.

---

## 5. Famille 1 — Mana (22 cartes)

Cause commune (Confirmé) : `getAIPlayableMana()` (l. 1838) écarte toute capacité de mana qui coûte du mana, sauf un « filtre » pur : coût générique et {T} seulement, plus de mana produit que payé, couleur fixe (`isFilterManaAbility`, l. 1883 ; « n'importe quelle couleur » est exclu). Une capacité de mana avec un sacrifice mais sans coût en mana reste candidate pour payer ; rien n'évalue la perte de la carte (à vérifier par un test).

#### Fertile Ground — INV C, {1}{G}, aura de terrain · Precons : Barrage ×2, Pandemonium ×2, Scout ×2, Spectrum ×3, Swoop ×1
- **Effet** : quand le terrain enchanté est engagé pour du mana, son contrôleur ajoute un mana supplémentaire de la couleur de son choix.
- **Blocage** (Probable) : le mana en plus vient d'un déclencheur. Le calcul du mana disponible de l'IA ne le compte probablement pas : elle ne sait pas qu'elle a un mana et une couleur de plus. La pose de l'aura est gérée (`AttachAILogic:Pump`).
- **Correctif** : compter le bonus des auras « quand ce terrain produit du mana » dans le mana prévu et dans les couleurs disponibles.
- **Retirer le marqueur tout de suite** : Oui, à confirmer par le test (au pire, le mana en plus est perdu).
- **Proposition de jeu** : la poser tôt (tour 2) sur un terrain de base, en priorité si une carte en main attend une couleur manquante. Tard dans la partie, ne la jouer que si le mana en plus sert immédiatement.
- **Ta règle** : _à compléter_

#### Chromatic Sphere — INV U, {1}, artefact · Precons : Burial ×2, Swoop ×2, Whirlpool ×2
- **Effet** : {1}, {T}, sacrifier : ajoute un mana de n'importe quelle couleur, pioche une carte.
- **Blocage** (Confirmé) : capacité de mana avec coût en mana et sous-capacité (la pioche), donc ignorée pour payer ; aucune logique pour l'activer seule.
- **Correctif** : (a) s'en servir pour payer quand une couleur manque ; (b) sinon l'activer à la fin du tour adverse avec du mana inutilisé, pour piocher.
- **Retirer le marqueur tout de suite** : Non (l'IA la lancerait sans jamais l'activer).
- **Proposition de jeu** : la lancer dès qu'il reste 1 mana inutilisé ; la casser pour la couleur manquante ; sinon en fin de tour adverse pour piocher.
- **Ta règle** : _à compléter_

#### Nomadic Elf — INV C, {1}{G}, créature 2/2 · Precons : Barrage ×2, Pandemonium, Scout, Spectrum
- **Effet** : {1}{G} : ajoute un mana de n'importe quelle couleur.
- **Blocage** (Confirmé) : capacité de mana à coût coloré, ignorée.
- **Correctif** : capacité « correctrice de couleur » : l'utiliser pour payer si une couleur manque et qu'il reste assez de mana (perte nette d'un mana).
- **Retirer le marqueur tout de suite** : Oui (2/2 pour 2 ; capacité ignorée).
- **Proposition de jeu** : créature au tour 2. Convertir {1}{G} en une couleur manquante seulement si ça permet de lancer un sort ce tour-ci.
- **Ta règle** : _à compléter_

#### Helionaut — APC C, {2}{W}, créature 1/2 vol · Precons : Pandemonium
- **Effet** : {1}, {T} : ajoute un mana de n'importe quelle couleur.
- **Blocage** (Confirmé) : « n'importe quelle couleur » exclu des filtres.
- **Correctif** : correcteur de couleur (comme Nomadic Elf).
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : créature volante ; l'engager pour du mana seulement si elle ne doit ni attaquer ni bloquer et qu'une couleur manque.
- **Ta règle** : _à compléter_

#### Ceta Disciple — APC C, {U}, créature 1/1
- **Effet** : {R}, {T} : une créature ciblée gagne +2/+0 ; {G}, {T} : ajoute un mana de n'importe quelle couleur.
- **Blocage** (Confirmé pour le mana) : capacité de mana à coût coloré ignorée. Le bonus de force est géré par l'IA de pump.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : correcteur de couleur en début de partie ; plus tard, +2/+0 sur un attaquant non bloqué ou pour gagner un combat.
- **Ta règle** : _à compléter_

#### Bog Initiate — INV C, {1}{B}, créature 1/1
- **Effet** : {1} : ajoute {B}.
- **Blocage** (Confirmé) : un mana pour un mana, pas un filtre rentable.
- **Correctif** : convertir un mana générique en noir quand {B} manque.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : créature ; capacité seulement pour débloquer un sort noir.
- **Ta règle** : _à compléter_

#### Mana Cylix — PLS U, {1}, artefact · Precons : Comeback
- **Effet** : {1}, {T} : ajoute un mana de n'importe quelle couleur.
- **Blocage** (Confirmé) : même cause.
- **Retirer le marqueur tout de suite** : Non (artefact inutile pour l'IA tant que le correctif manque).
- **Proposition de jeu** : correcteur de couleur, joué tôt si le deck a une couleur difficile.
- **Ta règle** : _à compléter_

#### Crosis's Attendant, Darigaaz's Attendant, Dromar's Attendant, Rith's Attendant, Treva's Attendant — INV U, {5}, créatures-artefacts 3/3
- **Effet** : {1}, sacrifier : ajoute trois mana (les trois couleurs du dragon correspondant).
- **Blocage** (Confirmé) : coût en mana et sacrifice, ignoré.
- **Correctif** : sacrifier pour payer seulement si ça permet de lancer un sort important ce tour-ci, ou quand la créature va mourir de toute façon et que le mana sert aussitôt.
- **Retirer le marqueur tout de suite** : Oui (3/3 pour 5).
- **Proposition de jeu** : créature 3/3 ; sacrifier pour lancer le dragon ou une bombe un tour plus tôt.
- **Ta règle** : _à compléter_

#### Morgue Toad — PLS C, {2}{B}, créature 2/2
- **Effet** : sacrifier : ajoute {U}{R}.
- **Blocage** (Probable) : pas de coût en mana, donc la capacité est parmi les sources de mana de l'IA, qui peut sacrifier la créature juste pour payer, sans évaluer la perte.
- **Correctif** : ne sacrifier que si le sort ne peut pas être payé autrement et vaut la créature, ou si la créature meurt de toute façon.
- **Retirer le marqueur tout de suite** : À tester.
- **Proposition de jeu** : bloquer pour faire diversion, puis la sacrifier si un sort instantané utilise le mana ; la sacrifier en réponse à un removal ; sinon la garder.
- **Ta règle** : _à compléter_

#### Ancient Spring, Geothermal Crevice, Irrigation Ditch, Sulfur Vent, Tinder Farm — INV C, terrains · Precons : Comeback (Ancient Spring), Scout (Geothermal Crevice, Irrigation Ditch), Dismissal (Sulfur Vent)
- **Effet** : arrive engagé ; {T} : un mana d'une couleur ; {T}, sacrifier : deux mana de deux autres couleurs.
- **En partie** : l'IA les pose et s'en sert déjà (les terrains ne passent pas par le filtre). Le marqueur ne joue que sur la construction de decks.
- **Blocage** (Probable) : la capacité de sacrifice n'a pas de coût en mana, donc l'IA peut la choisir pour payer n'importe quel sort et perdre un terrain sans nécessité.
- **Correctif** : capacité de sacrifice seulement si le sort ne peut pas être payé autrement ce tour-ci, ou s'il est décisif.
- **Retirer le marqueur tout de suite** : Oui (decks) ; un test vérifie que l'IA ne casse pas le terrain sans raison.
- **Proposition de jeu** : terrain d'une couleur la plupart du temps ; le casser pour un pic de mana décisif (bombe un tour plus tôt), ou tard quand les terrains sont en surplus.
- **Ta règle** : _à compléter_

#### Forsaken City — PLS R, terrain
- **Effet** : ne se dégage pas pendant ta phase de dégagement ; à ton entretien, tu peux exiler une carte de ta main pour le dégager ; {T} : un mana de n'importe quelle couleur.
- **Blocage** (À vérifier) : la décision de payer le déclencheur avec une carte de la main. L'IA peut exiler une bonne carte, ou ne jamais payer.
- **Correctif** : payer seulement avec une carte morte (terrain en trop, carte inutile dans ce matchup).
- **Retirer le marqueur tout de suite** : À tester.
- **Proposition de jeu** : payer avec un terrain en trop ou une carte injouable ; sinon laisser le terrain engagé.
- **Ta règle** : _à compléter_

#### Meteor Crater — PLS R, terrain
- **Effet** : {T} : choisis une couleur d'un permanent que tu contrôles ; ajoute un mana de cette couleur.
- **Blocage** (À vérifier) : l'API ManaReflected est associée à `CannotPlayAi` (`SpellApiToAi`, l. 127), mais `getAIPlayableMana` l'accepte pour payer. À vérifier : l'IA calcule-t-elle bien les couleurs produites ?
- **Retirer le marqueur tout de suite** : À tester.
- **Proposition de jeu** : correcteur de couleur dans un deck multicolore ; inutile sans permanent coloré en jeu.
- **Ta règle** : _à compléter_

#### Pulse of Llanowar — INV U, {3}{G}, enchantement
- **Effet** : tes terrains de base produisent du mana de la couleur de ton choix au lieu de leur mana habituel.
- **Blocage** (Probable) : effet de remplacement sur la production de mana, absent du calcul des couleurs disponibles. L'IA ne sait pas que ses Forêts peuvent produire du bleu.
- **Correctif** : intégrer ce remplacement dans le calcul des couleurs.
- **Retirer le marqueur tout de suite** : À tester.
- **Proposition de jeu** : deck à 3 couleurs ou plus ; la jouer tôt si des cartes en main sont bloquées par la couleur.
- **Ta règle** : _à compléter_

#### False Dawn — APC R, {1}{W}, rituel
- **Effet** : jusqu'à la fin du tour, ton mana coloré devient blanc et ton mana blanc peut payer n'importe quelle couleur ; pioche une carte.
- **Blocage** (Probable) : pas d'`AILogic` (`EffectAi`) ; la conversion de mana n'est pas modélisée.
- **Correctif** : la lancer seulement si elle débloque un sort en main ce tour-ci ; sinon comme « cycle » pour 2 mana.
- **Retirer le marqueur tout de suite** : Non.
- **Proposition de jeu** : en début de tour, si une carte en main est bloquée par une couleur et que le mana total suffit ; sinon la lancer pour piocher quand rien d'autre n'utilise le mana.
- **Ta règle** : _à compléter_

---

## 6. Famille 2 — Choix sans logique (21 cartes)

Cause commune (Confirmé) : voir le tableau 4.1. Pour les créatures, retirer le marqueur est sans risque : la capacité reste refusée, la créature est jouée.

### Changer la couleur d'une créature, d'un sort ou d'un permanent

Usages possibles dans le bloc, pour toutes les cartes de ce groupe :
- **défense** : en réponse à un sort qui dépend d'une couleur, rendre la cible invalide (ex. Wallop vise une créature volante bleue ou noire, Slay une créature verte) ;
- **attaque** : rendre une créature adverse de la couleur qu'un de tes sorts punit (Lightning Dart fait 4 dégâts à une créature blanche ou bleue) ;
- **évasion** : rendre les bloqueurs adverses d'une couleur qui ne peut pas bloquer ton attaquant (protection, « ne peut pas être bloquée par… »).

#### Tidal Visionary — INV C, {U}, créature 1/1 · Precons : Comeback ×3, Dismissal, Swoop
- **Effet** : {T} : une créature ciblée devient de la couleur de ton choix jusqu'à la fin du tour.
- **Blocage** (Confirmé) : `ChooseColorAi` sans `AILogic`.
- **Correctif** : `AILogic` « astuce de couleur » (usages ci-dessus).
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : priorité à la défense (réponse à un sort lié à une couleur), puis à l'évasion avant les blocages.
- **Ta règle** : _à compléter_

#### Rainbow Crow — INV U, {3}{U}, créature 2/2 vol · Precons : Swoop, Whirlpool
- **Effet** : {1} : devient de la couleur de ton choix jusqu'à la fin du tour.
- **Blocage** (Confirmé) : même cause.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : attaquant volant ; changer de couleur en réponse à un removal lié à une couleur, ou pour passer un bloqueur qui a une protection.
- **Ta règle** : _à compléter_

#### Metathran Transport — INV U, {1}{U}{U}, créature 1/3 vol, ne peut pas être bloquée par les créatures bleues · Precons : Whirlpool
- **Effet** : {U} : une créature ciblée devient bleue jusqu'à la fin du tour.
- **Blocage** (Confirmé) : Animate ciblé sans logique (`AnimateAi`, l. 472-476).
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : avant d'attaquer, rendre bleu le meilleur bloqueur volant adverse : le Transport devient imblocable. Aussi : rendre une créature adverse bleue pour Lightning Dart.
- **Ta règle** : _à compléter_

#### Aurora Griffin — PLS C, {3}{W}, créature 2/2 vol · Precons : Scout
- **Effet** : {W} : un permanent ciblé devient blanc jusqu'à la fin du tour.
- **Blocage** (Confirmé) : Animate ciblé sans logique.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : usages défensifs et offensifs du groupe.
- **Ta règle** : _à compléter_

#### Blind Seer — INV R, {2}{U}{U}, créature légendaire 3/3
- **Effet** : {1}{U} : un sort ou un permanent ciblé devient de la couleur de ton choix jusqu'à la fin du tour.
- **Blocage** (Confirmé) : `ChooseColorAi` sans `AILogic`.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : usages du groupe ; sur un sort adverse, le rendre bleu pour un contre qui vise les sorts bleus (Gainsay).
- **Ta règle** : _à compléter_

#### Sway of Illusion — INV U, {1}{U}, éphémère
- **Effet** : un nombre quelconque de créatures ciblées deviennent de la couleur de ton choix ; pioche une carte.
- **Blocage** (Confirmé) : même cause.
- **Retirer le marqueur tout de suite** : Non (sans logique, le sort reste mort ; sans effet).
- **Proposition de jeu** : par défaut, « cycle » à 2 mana en fin de tour adverse (zéro cible est permis) ; mieux : rendre tous les bloqueurs adverses d'une couleur qui ne peut pas bloquer.
- **Ta règle** : _à compléter_

#### Sisay's Ingenuity — PLS C, {U}, aura de créature · Precons : Comeback ×2
- **Effet** : pioche une carte en arrivant ; la créature enchantée a « {2}{U} : une créature ciblée devient de la couleur de ton choix ».
- **Blocage** (Confirmé pour la capacité) ; la pose de l'aura (`AttachAILogic:Pump`) sans bonus de force est à vérifier.
- **Retirer le marqueur tout de suite** : À tester.
- **Proposition de jeu** : « cycle » à 1 mana sur ta créature la moins exposée.
- **Ta règle** : _à compléter_

#### Vodalian Mystic — APC U, {1}{U}, créature 1/1
- **Effet** : {T} : un éphémère ou rituel ciblé devient de la couleur de ton choix.
- **Blocage** (Confirmé).
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : rendre un sort adverse d'une couleur contre laquelle ta créature ciblée a une protection, ou de la couleur que vise ton contre.
- **Ta règle** : _à compléter_

#### Crystal Spray — INV R, {2}{U}, éphémère
- **Effet** : jusqu'à la fin du tour, remplace dans le texte d'un sort ou d'un permanent un mot de couleur par un autre, ou un type de terrain de base par un autre ; pioche une carte.
- **Blocage** (Confirmé) : l'API ChangeText n'a pas de classe d'IA (`SpellApiToAi`, l. 231-233 → `CannotPlayAi`).
- **Retirer le marqueur tout de suite** : Non (sans effet).
- **Proposition de jeu** : par défaut, cycle à 3 mana ; usage avancé : retourner une protection ou une traversée de terrain contre son propriétaire.
- **Ta règle** : _à compléter_

#### Root Greevil — PLS C, {3}{G}, créature 2/3 · Precons : Barrage
- **Effet** : {2}{G}, {T}, sacrifier : détruit tous les enchantements de la couleur de ton choix.
- **Blocage** (Confirmé) : `ChooseColorAi` sans `AILogic`.
- **Correctif** : choisir la couleur qui maximise (valeur des enchantements adverses détruits) − (valeur des tiens).
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : sacrifier quand l'adversaire a au moins un enchantement important et que tu n'en perds pas d'aussi précieux ; aussi en réponse à un removal sur le Greevil.
- **Ta règle** : _à compléter_

### Changer le type d'un terrain

Usages possibles dans le bloc :
- **corriger son mana** : avant de lancer un sort, transformer un de tes terrains en type qui produit la couleur manquante ;
- **domaine** : transformer un terrain dont tu as un doublon en type manquant (+1 au domaine) ;
- **gêner l'adversaire** : pendant son entretien, transformer un de ses terrains de sa couleur principale (il perd cette couleur pour le tour) ;
- **traversée de terrain** : donner à un terrain adverse le type traversé par ta créature.

#### Dream Thrush — INV C, {1}{U}, créature 1/1 vol · Precons : Dismissal ×2
- **Effet** : {T} : un terrain ciblé devient du type de terrain de base de ton choix jusqu'à la fin du tour.
- **Blocage** (Confirmé) : `ChooseTypeAi` sans `AILogic`.
- **Correctif** : `AILogic` « corriger mon mana » d'abord, « gêner l'adversaire » ensuite.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : corriger son mana quand un sort en main l'exige ; sinon, à l'entretien adverse, retirer sa couleur la plus rare.
- **Ta règle** : _à compléter_

#### Sea Snidd — PLS C, {4}{U}, créature 3/3
- **Effet**, **blocage**, **proposition** : comme Dream Thrush.
- **Retirer le marqueur tout de suite** : Oui.
- **Ta règle** : _à compléter_

#### Reef Shaman — APC C, {U}, créature 0/2
- **Effet**, **blocage**, **proposition** : comme Dream Thrush.
- **Retirer le marqueur tout de suite** : Oui.
- **Ta règle** : _à compléter_

#### Shimmering Mirage — APC C, {1}{U}, éphémère
- **Effet** : même effet, puis pioche une carte.
- **Blocage** (Confirmé).
- **Retirer le marqueur tout de suite** : Non (sans effet).
- **Proposition de jeu** : à l'entretien adverse pour le priver d'une couleur, ou pour corriger son mana ; sinon cycle en fin de tour adverse.
- **Ta règle** : _à compléter_

#### Slimy Kavu — INV C, {2}{R}, créature 2/2
- **Effet** : {T} : un terrain ciblé devient un Marais jusqu'à la fin du tour.
- **Blocage** (Confirmé) : Animate ciblé sans logique.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : corriger son mana noir ; priver l'adversaire d'une couleur à son entretien ; activer une traversée des marais.
- **Ta règle** : _à compléter_

#### Kavu Recluse — PLS C, {2}{R}, créature 2/2 · Precons : Barrage, Domain
- **Effet** : {T} : un terrain ciblé devient une Forêt jusqu'à la fin du tour.
- **Blocage** (Confirmé) : Animate ciblé sans logique.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : dans Domain, si tu n'as pas de Forêt, transformer un terrain en doublon avant de lancer un sort de domaine ; sinon corriger son mana vert.
- **Ta règle** : _à compléter_

#### Tundra Kavu — APC C, {2}{R}, créature 2/2
- **Effet** : {T} : un terrain ciblé devient une Plaine ou une Île jusqu'à la fin du tour.
- **Blocage** (Confirmé) : scripté comme un pump ciblé sur un terrain sans bonus, suivi d'un choix générique ; l'IA de pump refuse.
- **Retirer le marqueur tout de suite** : Oui.
- **Proposition de jeu** : comme Kavu Recluse.
- **Ta règle** : _à compléter_

### Choisir un type de créature ou un nombre

#### Tsabo's Decree — INV R, {5}{B}, éphémère
- **Effet** : choisis un type de créature. Un joueur ciblé révèle sa main et défausse toutes les créatures de ce type ; puis détruis toutes ses créatures de ce type (pas de régénération).
- **Blocage** (Confirmé) : `ChooseTypeAi` sans `AILogic`. La logique `MostProminentOppControls` existe déjà (`ChooseTypeAi`, l. 47).
- **Correctif** : ajouter `AILogic$ MostProminentOppControls` et un seuil de valeur.
- **Retirer le marqueur tout de suite** : Non (avant le correctif).
- **Proposition de jeu** : quand le type choisi tue au moins 2 créatures adverses ou sa meilleure créature ; à vitesse instantanée, de préférence pendant son combat ou à la fin de son tour.
- **Ta règle** : _à compléter_

#### Unnatural Selection — APC R, {1}{U}, enchantement
- **Effet** : {1} : choisis un type de créature autre que Mur ; une créature ciblée devient de ce type jusqu'à la fin du tour.
- **Blocage** (Confirmé).
- **Retirer le marqueur tout de suite** : Non.
- **Proposition de jeu** : carte de synergie (avec Tsabo's Decree ou les effets de type). Je propose de la laisser exclue sauf deck construit autour.
- **Ta règle** : _à compléter_

#### Void — INV R, {3}{B}{R}, rituel
- **Effet** : choisis un nombre. Détruis tous les artefacts et créatures de cette valeur de mana ; puis un joueur ciblé révèle sa main et défausse ses cartes non-terrain de cette valeur.
- **Blocage** (Confirmé) : `ChooseNumberAi` sans `AILogic`.
- **Correctif** : choisir le nombre qui maximise la valeur détruite chez l'adversaire moins la tienne, à partir des permanents visibles seulement (pas de lecture de la main adverse).
- **Retirer le marqueur tout de suite** : Non.
- **Proposition de jeu** : quand le nombre choisi détruit au moins 2 cartes adverses de plus que les tiennes, ou sa bombe.
- **Ta règle** : _à compléter_

#### Squee's Revenge — APC U, {1}{U}{R}, rituel
- **Effet** : choisis un nombre ; lance une pièce autant de fois ou jusqu'à perdre ; si tu gagnes tout, pioche 2 cartes par lancer.
- **Blocage** (Confirmé) : `ChooseNumberAi` sans `AILogic`.
- **Proposition de jeu** : l'espérance est de 1 carte pour 1 ou 2 lancers, et baisse au-delà. Choisir 1 (ou 2 si on a besoin de beaucoup de cartes). Carte faible : je propose de la laisser exclue.
- **Ta règle** : _à compléter_

---

## 7. Famille 3 — Logique existante incomplète (16 cartes)

#### Putrid Warrior — APC C, {W}{B}, créature 2/2 · Precons : Burial ×4
- **Effet** : chaque fois qu'il inflige des dégâts, choisis : chaque joueur perd 1 point de vie, ou chaque joueur gagne 1 point de vie.
- **Blocage** (Probable) : choix symétrique déclenché ; l'IA choisit sans comparer les situations.
- **Correctif** : « perdre » si l'IA mène la course aux points de vie ou si l'adversaire est proche de 0 ; « gagner » si l'IA est sous pression.
- **Retirer le marqueur tout de suite** : Oui (2/2 pour 2 ; au pire, mauvais choix d'un point de vie).
- **Proposition de jeu** : la règle ci-dessus.
- **Ta règle** : _à compléter_

#### Zombie Boa — APC C, {4}{B}, créature 3/3 · Precons : Burial ×2
- **Effet** : {1}{B} (vitesse rituel) : choisis une couleur ; ce tour, chaque fois que le Boa est bloqué par une créature de cette couleur, détruis-la.
- **Blocage** (Confirmé, et **triche**) : `AILogic$ MostProminentInHumanDeck` compte toutes les cartes de l'adversaire dans la partie, y compris sa main et sa bibliothèque (`ComputerUtilCard`, l. 1142).
- **Correctif** : choisir la couleur la plus fréquente parmi les bloqueurs potentiels adverses non engagés.
- **Retirer le marqueur tout de suite** : Non (avant le correctif anti-triche).
- **Proposition de jeu** : avant d'attaquer, si l'adversaire a des bloqueurs, activer en nommant la couleur de son meilleur bloqueur, puis attaquer.
- **Ta règle** : _à compléter_

#### Dead Ringers — APC C, {4}{B}, rituel · Precons : Burial ×2
- **Effet** : détruis deux créatures non-noires ciblées, sauf si l'une a une couleur que l'autre n'a pas ; pas de régénération.
- **Blocage** (Probable) : le ciblage ne vérifie pas la condition « exactement les mêmes couleurs ». L'IA peut viser deux créatures de couleurs différentes : le sort ne fait rien.
- **Correctif** : choisir une paire de créatures adverses aux couleurs identiques ; ne lancer que si elle existe.
- **Retirer le marqueur tout de suite** : Non.
- **Proposition de jeu** : deux créatures adverses de même couleur (fréquent contre un deck monocolore) ; jamais une des tiennes.
- **Ta règle** : _à compléter_

#### Magma Burst — PLS C, {3}{R}, éphémère · Precons : Barrage, Scout
- **Effet** : 3 dégâts à n'importe quelle cible ; kicker (sacrifier deux terrains) : 3 dégâts à une deuxième cible.
- **Blocage** (À vérifier) : une logique de kicker existe (`NeedsToPlayKickedVar` : au moins 2 créatures ou planeswalkers adverses). Risque : sacrifier deux terrains trop tôt.
- **Correctif** : kicker seulement avec assez de terrains restants (ex. 5 ou plus après sacrifice) ou pour un coup décisif.
- **Retirer le marqueur tout de suite** : À tester (vérifier que l'IA ne sacrifie pas deux terrains trop tôt).
- **Proposition de jeu** : sans kicker, comme removal (créature à 3 d'endurance ou moins) ou pour finir l'adversaire ; avec kicker, deux bonnes cibles et des terrains en surplus, ou victoire immédiate.
- **Ta règle** : _à compléter_

#### Prohibit — INV C, {1}{U}, éphémère · Precons : Dismissal
- **Effet** : contre un sort de valeur de mana 2 ou moins ; avec kicker {2}, 4 ou moins.
- **En partie** : jouable malgré le marqueur (voie des contre-sorts).
- **Blocage** (Probable) : `CounterAi` ne vérifie pas la condition de valeur de mana (`ConditionCheckSVar`). L'IA peut viser un sort à 5 : rien n'est contré.
- **Correctif** : ne viser que des sorts sous la limite (en tenant compte du kicker payé).
- **Retirer le marqueur tout de suite** : Non (avant le correctif).
- **Proposition de jeu** : contre bon marché sur les sorts à 2 ou moins ; payer le kicker pour les menaces à 3-4.
- **Ta règle** : _à compléter_

#### Searing Rays — INV U, {2}{R}, rituel
- **Effet** : choisis une couleur ; inflige à chaque joueur autant de dégâts que le nombre de créatures de cette couleur qu'il contrôle.
- **Blocage** (Probable) : la logique choisit la couleur la plus fréquente chez l'adversaire, sans vérifier les dégâts que l'IA s'inflige.
- **Correctif** : lancer seulement si (dégâts à l'adversaire − dégâts à l'IA) ≥ 2, ou pour un coup fatal qui ne tue pas l'IA.
- **Retirer le marqueur tout de suite** : Non.
- **Proposition de jeu** : la règle ci-dessus.
- **Ta règle** : _à compléter_

#### Dromar, the Banisher — INV R, {3}{W}{U}{B}, dragon légendaire 6/6 vol
- **Effet** : quand Dromar inflige des dégâts de combat à un joueur, tu peux payer {2}{U} : choisis une couleur, renvoie en main toutes les créatures de cette couleur (les tiennes aussi).
- **Blocage** (Probable) : la logique choisit la couleur dominante chez l'adversaire sans exclure les couleurs de Dromar (blanc, bleu, noir) ni tes créatures. Risque de renvoyer Dromar lui-même.
- **Correctif** : choisir la couleur qui maximise (valeur adverse renvoyée) − (valeur de l'IA renvoyée) ; payer seulement si le bilan est positif.
- **Retirer le marqueur tout de suite** : Non (bombe à 6 mana, mais le risque d'auto-renvoi est réel).
- **Proposition de jeu** : attaquer ; payer contre un adversaire rouge ou vert (couleurs que Dromar n'a pas) ; ne pas payer si le bilan est négatif.
- **Ta règle** : _à compléter_

#### Lightning Dart — INV U, {1}{R}, éphémère (aussi marqué Random)
- **Effet** : 1 dégât à une créature ciblée ; 4 si elle est blanche ou bleue.
- **Blocage** (À vérifier) : la préférence de cible existe (`AITgts$ Creature.White,Creature.Blue`). Le marqueur est peut-être ancien.
- **Retirer le marqueur tout de suite** : À tester (test de fumée : tuer une créature blanche ou bleue d'endurance 4 ou moins, ou une créature 1 d'endurance).
- **Proposition de jeu** : la règle du test.
- **Ta règle** : _à compléter_

#### Winnow — INV R, {1}{W}, éphémère (aussi marqué Random)
- **Effet** : détruis un permanent non-terrain ciblé si un autre permanent du même nom est en jeu ; pioche une carte.
- **Blocage** (Probable) : l'IA peut viser un permanent sans doublon (seule la pioche a lieu).
- **Correctif** : viser seulement un permanent adverse qui a un homonyme en jeu (jetons, doubles exemplaires).
- **Proposition de jeu** : tuer un doublon adverse ; sinon cycle en fin de tour adverse.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Desperate Research — INV R, {1}{B}, rituel (aussi marqué Random)
- **Effet** : nomme une carte (pas un terrain de base) ; révèle les 7 cartes du dessus de ta bibliothèque, prends toutes celles de ce nom, exile le reste.
- **Blocage** (Confirmé, et **triche**) : sans `AILogic`, `PlayerControllerAi.chooseCardName` (l. 1580) nomme la première carte non-terrain de l'adversaire parmi toutes ses cartes de la partie, y compris cachées. Le nom vient donc du mauvais joueur.
- **Correctif** : `AILogic$ MostProminentInComputerDeck` (le nom le plus fréquent dans ta propre bibliothèque, ce que tout joueur peut déduire de sa liste de deck).
- **Proposition de jeu** : nommer la carte la plus présente dans la bibliothèque. Carte faible (exile 7 cartes) : je propose de la laisser exclue.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Protective Sphere — INV C, {2}{W}, enchantement (aussi marqué Random)
- **Effet** : {1}, payer 1 point de vie : prévient tous les dégâts qui te seraient infligés ce tour par une source de ton choix qui partage une couleur avec le mana dépensé.
- **Blocage** (Probable) : `AILogic$ NeedsPrevention` existe, mais l'IA ne choisit pas la couleur du mana payé selon la source.
- **Correctif** : payer avec du mana de la couleur de la source visée.
- **Proposition de jeu** : activer contre une source qui va t'infliger 3 dégâts ou plus (gros attaquant non bloqué, burn).
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Atalya, Samite Master — INV R, {3}{W}{W}, créature légendaire 2/3
- **Effet** : {X}, {T} : au choix, prévient les X prochains dégâts à une créature ciblée, ou tu gagnes X points de vie. Seulement du mana blanc pour X.
- **Blocage** (Probable) : X payé uniquement en blanc, combiné à un choix de mode ; l'IA ne sait pas calculer X dans ces conditions.
- **Correctif** : X = mana blanc disponible ; mode « prévenir » pour sauver une créature (combat, burn) ; sinon « gagner des vies » en fin de tour adverse avec le blanc inutilisé.
- **Retirer le marqueur tout de suite** : À tester (2/3 jouée, capacité peut-être refusée).
- **Ta règle** : _à compléter_

#### Heroic Defiance — PLS C, {1}{W}, aura de créature
- **Effet** : la créature enchantée gagne +3/+3, sauf si elle partage une couleur avec la couleur la plus fréquente parmi tous les permanents.
- **Blocage** (Probable) : la logique de pose (`Pump`) ne vérifie pas la condition ; l'IA peut obtenir un bonus nul.
- **Correctif** : poser seulement sur une créature qui ne partage pas la couleur dominante, et qui devrait le rester.
- **Proposition de jeu** : la règle ci-dessus ; idéal sur une créature d'une couleur minoritaire.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Guard Dogs — PLS U, {3}{W}, créature 2/2 (aussi marqué Random) · Precons : Comeback
- **Effet** : {2}{W}, {T} : choisis un permanent que tu contrôles ; prévient les dégâts de combat d'une créature ciblée ce tour si elle partage une couleur avec ce permanent.
- **Blocage** (Probable) : double choix (ton permanent, puis la créature) avec condition de couleur.
- **Correctif** : en combat, viser l'attaquant ou le bloqueur le plus dangereux qui partage une couleur avec un de tes permanents.
- **Proposition de jeu** : pendant l'attaque adverse, neutraliser le plus gros attaquant.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Samite Elder — PLS R, {2}{W}, créature 1/2
- **Effet** : {T} : tes créatures gagnent la protection contre les couleurs d'un permanent ciblé que tu contrôles, jusqu'à la fin du tour.
- **Blocage** (Probable) : `ProtectAllAi` ne sait pas choisir le permanent qui donne les bonnes couleurs.
- **Correctif** : viser ton permanent qui partage le plus de couleurs avec les bloqueurs, attaquants ou sorts adverses du moment.
- **Proposition de jeu** : après les blocages, protection contre la couleur des bloqueurs (ils n'infligent plus de dégâts) ; ou en réponse à un removal coloré.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Surprise Deployment — PLS U, {3}{W}, éphémère
- **Effet** : seulement pendant le combat ; mets en jeu une créature non blanche de ta main ; elle retourne en main à la fin du tour.
- **Blocage** (À vérifier) : `AILogic$ SurpriseBlock` existe ; le marqueur est peut-être ancien.
- **Proposition de jeu** : pendant l'attaque adverse, après la déclaration des attaquants, mettre en jeu un gros bloqueur non blanc ; ou une créature à effet d'entrée (réutilisable puisqu'elle revient en main).
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

---

## 8. Famille 4 — Prévention et redirection de dégâts (7 cartes)

#### Radiant Kavu — PLS R, {R}{G}{W}, créature 3/3 · Precons : Scout
- **Effet** : {R}{G}{W} : prévient tous les dégâts de combat des créatures bleues et noires ce tour.
- **Blocage** (Probable) : `EffectAi` sans `AILogic`.
- **Retirer le marqueur tout de suite** : Oui (3/3 pour 3).
- **Proposition de jeu** : après les blocages, si des créatures adverses bleues ou noires sont au combat.
- **Ta règle** : _à compléter_

#### Mirrorwood Treefolk — PLS U, {3}{G}, créature 2/4 · Precons : Scout
- **Effet** : {2}{R}{W} : la prochaine fois que des dégâts lui seraient infligés ce tour, ils sont infligés à une autre cible de ton choix.
- **Blocage** (Probable) : redirection par effet de remplacement, sans logique.
- **Retirer le marqueur tout de suite** : Oui (2/4).
- **Proposition de jeu** : quand il bloque un gros attaquant ou qu'il est visé par un burn, renvoyer les dégâts sur la meilleure créature adverse ou sur l'adversaire.
- **Ta règle** : _à compléter_

#### Pollen Remedy — PLS C, {W}, éphémère · Precons : Scout
- **Effet** : prévient 3 dégâts répartis entre des cibles au choix ; kicker (sacrifier un terrain) : 6.
- **Blocage** (Probable) : prévention répartie + kicker à coût de terrain.
- **Proposition de jeu** : en combat ou en réponse à un burn, pour sauver une ou deux créatures ; kicker seulement pour sauver 2 créatures ou plus avec des terrains en surplus.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Captain's Maneuver — APC U, {X}{R}{W}, éphémère · Precons : Pandemonium
- **Effet** : les X prochains dégâts qui seraient infligés ce tour à une cible (créature, planeswalker ou joueur) sont infligés à une autre cible à la place.
- **Blocage** (Confirmé) : chaîne d'effets complexe (choix de joueur, variable mémorisée, remplacement réparti) sans logique.
- **Proposition de jeu** : renvoyer les dégâts de combat subis par ta créature vers une créature adverse ; ou renvoyer un burn qui te vise vers l'adversaire.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Goblin Legionnaire — APC C, {R}{W}, créature 2/2
- **Effet** : {R}, sacrifier : 2 dégâts à n'importe quelle cible ; {W}, sacrifier : prévient les 2 prochains dégâts à n'importe quelle cible.
- **Blocage** (À vérifier) : la partie dégâts est gérée par l'IA de dégâts ; la prévention avec sacrifice est probablement mal utilisée.
- **Proposition de jeu** : tuer une créature d'endurance 2 ou finir l'adversaire ; sacrifier quand il va mourir de toute façon.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Divine Light — APC C, {W}, rituel
- **Effet** : prévient tous les dégâts infligés à tes créatures ce tour.
- **Blocage** (Probable) : `EffectAi` sans `AILogic`.
- **Proposition de jeu** : en première phase principale, avant une attaque générale où les bloqueurs adverses tueraient tes attaquants.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Martyrs' Tomb — APC U, {2}{W}{B}, enchantement
- **Effet** : payer 2 points de vie : prévient le prochain dégât à une créature ciblée.
- **Blocage** (Probable) : coût en vie sans plancher.
- **Proposition de jeu** : sauver une créature importante en combat ; ne jamais payer si ta vie passe sous un seuil de sécurité.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

---

## 9. Famille 5 — Sacrifice ou vie comme coût (11 cartes)

Principe commun : sacrifier la ressource la moins utile (jeton, créature condamnée, terrain en surplus), et garder un plancher de points de vie.

#### Quagmire Druid — APC C, {2}{B}, créature 2/2 · Precons : Burial ×2
- **Effet** : {G}, {T}, sacrifier une créature : détruis un enchantement ciblé.
- **Blocage** (Probable) : choix de la créature sacrifiée non évalué.
- **Proposition de jeu** : détruire un enchantement important ; sacrifier la créature la moins utile (le Druide lui-même convient).
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Bloodfire Infusion — APC C, {2}{R}, aura sur ta créature · Precons : Whirlpool
- **Effet** : {R}, sacrifier la créature enchantée : inflige des dégâts égaux à sa force à chaque créature.
- **Proposition de jeu** : sur une créature à grosse force ; activer quand elle va mourir de toute façon, ou quand le balayage détruit plus de valeur adverse que de valeur de l'IA.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Death Bomb — PLS C, {3}{B}, éphémère
- **Effet** : coût additionnel : sacrifier une créature. Détruis une créature non noire ciblée (pas de régénération) ; son contrôleur perd 2 points de vie.
- **Proposition de jeu** : sacrifier une créature condamnée (bloqueur sacrifié, cible d'un removal) ou un jeton ; viser la meilleure créature non noire adverse.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Diabolic Intent — PLS R, {1}{B}, rituel
- **Effet** : coût additionnel : sacrifier une créature. Cherche une carte dans ta bibliothèque.
- **Correctif** : dépend du plan de deck (phase 3) : chercher la pièce de combo, le finisher, ou la réponse à la menace actuelle.
- **Proposition de jeu** : sacrifier un jeton ou une petite créature ; chercher la carte qui change le plus la partie.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Mind Extraction — APC C, {2}{B}, rituel
- **Effet** : coût additionnel : sacrifier une créature. Un joueur ciblé révèle sa main et défausse toutes les cartes des couleurs de la créature sacrifiée.
- **Contrainte** : l'IA ne voit pas la main adverse. Elle juge sur l'information visible : couleurs adverses en jeu, nombre de cartes en main.
- **Proposition de jeu** : sacrifier une créature de la couleur principale adverse (une créature multicolore est idéale) quand l'adversaire a 3 cartes ou plus en main.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Ertai, the Corrupted — PLS R, {2}{W}{U}{B}, créature légendaire 3/4
- **Effet** : {U}, {T}, sacrifier une créature ou un enchantement : contre un sort ciblé.
- **En partie** : la capacité de contre passerait par la voie des contre-sorts, mais Ertai ne peut pas être lancé à cause du marqueur.
- **Blocage** (Probable) : choix de la ressource sacrifiée non évalué.
- **Proposition de jeu** : contrer les menaces importantes ; sacrifier le jeton ou la créature la moins utile.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Keldon Necropolis — INV R, terrain légendaire
- **Effet** : {T} : {C} ; {4}{R}, {T}, sacrifier une créature : 2 dégâts à n'importe quelle cible.
- **En partie** : posé et utilisé pour le mana ; la capacité de dégâts est bloquée par le filtre.
- **Proposition de jeu** : tard dans la partie, sacrifier une créature condamnée pour 2 dégâts.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Teferi's Care — INV U, {2}{W}, enchantement
- **Effet** : {W}, sacrifier un enchantement : détruis un enchantement ciblé ; {3}{U}{U} : contre un sort d'enchantement ciblé.
- **Proposition de jeu** : se sacrifier lui-même pour détruire un enchantement adverse important ; contrer un enchantement adverse dangereux.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Nemata, Grove Guardian — PLS R, {4}{G}{G}, créature légendaire 4/5
- **Effet** : {2}{G} : crée un jeton Saproling 1/1 ; sacrifier un Saproling : les Saprolings gagnent +1/+1 jusqu'à la fin du tour.
- **Blocage** (Probable) : la capacité de sacrifice peut être activée sans but.
- **Proposition de jeu** : créer des jetons avec le mana inutilisé en fin de tour adverse ; sacrifier seulement en combat pour gagner un échange ou pour un coup fatal.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Overgrown Estate — APC R, {W}{B}{G}, enchantement
- **Effet** : sacrifier un terrain : tu gagnes 3 points de vie.
- **Proposition de jeu** : seulement pour éviter de mourir, ou avec des terrains en surplus tard dans la partie.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Reckless Assault — INV R, {2}{B}{R}, enchantement
- **Effet** : {1}, payer 2 points de vie : 1 dégât à n'importe quelle cible.
- **Proposition de jeu** : tuer les créatures d'endurance 1, finir l'adversaire ; jamais sous un plancher de vie (dégâts potentiels adverses + marge).
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

---

## 10. Famille 6 — Effets symétriques ou à double tranchant (13 cartes)

Principe commun : lancer seulement si le bilan net est positif pour l'IA. Pour plusieurs de ces cartes, je propose de les laisser exclues si tu ne vois pas d'usage clair.

#### Waterspout Elemental — PLS R, {3}{U}{U}, créature 3/4 vol · Precons : Comeback
- **Effet** : kicker {U} : en arrivant, si kické, renvoie en main toutes les autres créatures, et tu passes ton prochain tour.
- **Blocage** (Probable) : décision de kicker sans évaluer le tour sauté.
- **Proposition de jeu** : sans kicker la plupart du temps (3/4 volant) ; kicker seulement si l'adversaire a beaucoup plus de créatures et que l'IA survit sûrement au tour sauté.
- **Retirer le marqueur tout de suite** : À tester (vérifier que l'IA ne kicke pas par défaut).
- **Ta règle** : _à compléter_

#### Whirlpool Warrior — APC R, {2}{U}, créature 2/2 · Precons : Whirlpool
- **Effet** : en arrivant, mélange ta main dans ta bibliothèque et pioche autant ; {R}, sacrifier : chaque joueur fait de même.
- **Proposition de jeu** : le lancer quand ta main est mauvaise (terrains en trop, cartes injouables) ; la capacité de sacrifice quand l'adversaire a beaucoup plus de cartes que toi et que ta main est faible.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Phyrexian Delver — INV R, {3}{B}{B}, créature 3/2 · Precons : Blowout
- **Effet** : en arrivant, renvoie une créature de ton cimetière en jeu ; tu perds autant de points de vie que sa valeur de mana.
- **Blocage** (Probable) : perte de vie non évaluée.
- **Proposition de jeu** : la meilleure créature du cimetière dont le coût en vie laisse l'IA au-dessus d'un seuil de sécurité ; ne pas lancer si le cimetière est vide ou trop cher.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Questing Phelddagrif — PLS R, {1}{G}{W}{U}, créature 4/4
- **Effet** : {G} : +1/+1, l'adversaire crée un Hippo 1/1 ; {W} : protection contre le noir et le rouge, l'adversaire gagne 2 points de vie ; {U} : vol, l'adversaire peut piocher.
- **Blocage** (Probable) : les contreparties données à l'adversaire ne sont pas évaluées.
- **Proposition de jeu** : attaquer en 4/4 ; vol seulement pour un coup fatal ou décisif ; protection seulement en réponse à un removal noir ou rouge ; +1/+1 seulement pour gagner un combat ou tuer.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Desolation Giant — APC R, {2}{R}{R}, créature 3/3 (aussi marqué Random)
- **Effet** : en arrivant, détruis tes autres créatures ; kicker {W}{W} : détruis toutes les autres créatures.
- **Proposition de jeu** : balayage avec kicker quand la valeur adverse détruite dépasse nettement la tienne ; sans kicker seulement si tu n'as pas d'autre créature.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Suppress — APC U, {2}{B}, rituel
- **Effet** : un joueur ciblé exile sa main face cachée ; il la récupère à la fin de son prochain tour.
- **Proposition de jeu** : avant une grosse attaque ou un tour de combo, quand l'adversaire a 2 cartes ou plus en main : il ne peut rien lancer de sa main pendant un tour complet.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Malicious Advice — PLS C, {X}{U}{B}, éphémère
- **Effet** : engage X artefacts, créatures ou terrains ciblés ; tu perds X points de vie.
- **Proposition de jeu** : engager les bloqueurs adverses avant une attaque fatale ; ou ses terrains à son entretien (privation de mana). X minimal pour l'effet voulu, avec un plancher de vie.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Breaking Wave — INV R, {2}{U}{U}, rituel (Flash pour {2} de plus)
- **Effet** : simultanément, dégage toutes les créatures engagées et engage toutes les créatures dégagées.
- **Proposition de jeu** : je n'ai pas d'usage simple et sûr. **Question pour toi** : comment la jouais-tu ?
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Mana Maze — INV R, {1}{U}, enchantement (aussi marqué Random)
- **Effet** : les joueurs ne peuvent pas lancer de sorts qui partagent une couleur avec le dernier sort lancé ce tour.
- **Proposition de jeu** : verrou léger (hors périmètre v1). Je propose de la laisser exclue.
- **Ta règle** : _à compléter_

#### Bend or Break — INV R, {3}{R}, rituel
- **Effet** : chaque joueur sépare ses terrains en deux piles ; un adversaire choisit une pile, détruite ; l'autre est engagée.
- **Proposition de jeu** : destruction de terrains quand l'IA a plus de terrains ou une courbe plus basse. **Question pour toi** : comment séparer les piles ?
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Planar Overlay — PLS R, {2}{U}, rituel (aussi marqué Random)
- **Effet** : chaque joueur renvoie en main un terrain qu'il contrôle de chaque type de base.
- **Proposition de jeu** : quand l'adversaire a plus de types de base que l'IA (deck domaine). Je propose de la laisser exclue.
- **Ta règle** : _à compléter_

#### Noxious Vapors — PLS U, {1}{B}{B}, rituel (aussi marqué Random)
- **Effet** : chaque joueur révèle sa main, garde une carte de chaque couleur, défausse les autres cartes non-terrain.
- **Proposition de jeu** : quand la main de l'IA est presque vide et celle de l'adversaire pleine (nombre de cartes visible).
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Goblin Game — PLS R, {5}{R}{R}, rituel
- **Effet** : chaque joueur cache des objets ; chacun perd autant de points de vie que d'objets révélés ; celui qui en révèle le moins perd en plus la moitié de sa vie.
- **Blocage** (À vérifier) : `AILogic$ LowestLoseLife` existe.
- **Proposition de jeu** : finisher quand l'adversaire est bas en vie. **Question pour toi** : combien d'objets cacher ?
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

---

## 11. Famille 7 — Cartes de situation (13 cartes)

#### Sawtooth Loon — PLS U, {2}{W}{U}, créature 2/2 vol · Precons : Comeback
- **Effet** : en arrivant, renvoie en main une créature blanche ou bleue que tu contrôles ; pioche 2 cartes, puis mets 2 cartes de ta main au-dessous de ta bibliothèque.
- **Blocage** (Confirmé, commentaire du script) : l'IA met ses meilleures cartes au-dessous, comme si c'était le dessus.
- **Correctif** : mettre dessous les 2 cartes les moins utiles (terrains en trop, cartes mortes) ; renvoyer de préférence une créature à effet d'entrée.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Alpha Kavu — PLS U, {2}{G}, créature 2/2 · Precons : Barrage ×2
- **Effet** : {1}{G} : un Kavu ciblé gagne -1/+1 jusqu'à la fin du tour.
- **Blocage** (Probable) : bonus mixte (force en moins, endurance en plus) mal évalué par l'IA de pump.
- **Proposition de jeu** : en bloquant, donner +1 d'endurance à ton Kavu pour qu'il survive ; contre un Kavu adverse attaquant, réduire sa force.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Nightscape Apprentice — INV C, {B}, créature 1/1 · Precons : Dismissal
- **Effet** : {U}, {T} : mets une créature que tu contrôles au-dessus de sa bibliothèque ; {R}, {T} : une créature ciblée gagne l'initiative.
- **Blocage** (Probable) : la capacité « au-dessus de la bibliothèque » peut être mal utilisée.
- **Proposition de jeu** : initiative en combat ; remettre une créature précieuse sur la bibliothèque pour la sauver d'un removal (perte de tempo acceptée).
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Sunscape Apprentice — INV C, {W}, créature 1/1
- **Effet** : {G}, {T} : +1/+1 à une créature ciblée ; {U}, {T} : mets une créature que tu contrôles au-dessus de sa bibliothèque.
- **Proposition de jeu** : comme Nightscape Apprentice (le bonus +1/+1 remplace l'initiative).
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Treva's Charm — PLS U, {G}{W}{U}, éphémère · Precons : Domain
- **Effet** : au choix : détruis un enchantement ; exile une créature attaquante ; pioche puis défausse.
- **Blocage** (Probable) : choix de mode et fenêtre de combat.
- **Proposition de jeu** : exiler le meilleur attaquant pendant l'attaque adverse ; sinon détruire un enchantement important ; sinon piocher-défausser en fin de tour adverse.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Mourning — INV C, {1}{B}, aura de créature · Precons : Blowout
- **Effet** : la créature enchantée a -2/-0 ; {B} : renvoie Mourning dans la main de son propriétaire.
- **Proposition de jeu** : sur le meilleur attaquant adverse ; la reprendre en main avant que la créature meure, ou pour la déplacer sur une meilleure cible.
- **Retirer le marqueur tout de suite** : À tester (la pose existe, `AttachAILogic:Curse` ; le renvoi est à vérifier).
- **Ta règle** : _à compléter_

#### Hull Breach — PLS C, {R}{G}, rituel
- **Effet** : au choix : détruis un artefact ; détruis un enchantement ; détruis un artefact et un enchantement.
- **Blocage** (Probable) : le troisième mode est scripté avec un détour (pump « Destroy ») ; le choix de mode multi-cibles est fragile.
- **Proposition de jeu** : le mode double si les deux cibles existent, sinon le mode simple.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Diversionary Tactics — APC U, {3}{W}, enchantement
- **Effet** : engager deux de tes créatures dégagées : engage une créature ciblée.
- **Proposition de jeu** : avant ton attaque, engager le meilleur bloqueur adverse avec des créatures qui n'attaquent pas ; au début du combat adverse, engager son meilleur attaquant.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Planeswalker's Fury — PLS R, {2}{R}, enchantement
- **Effet** : {3}{R} (vitesse rituel) : l'adversaire révèle une carte au hasard de sa main ; il subit des dégâts égaux à sa valeur de mana.
- **Proposition de jeu** : activer chaque tour avec le mana inutilisé si l'adversaire a des cartes en main.
- **Retirer le marqueur tout de suite** : À tester.
- **Ta règle** : _à compléter_

#### Elfhame Sanctuary — INV U, {1}{G}, enchantement
- **Effet** : à ton entretien, tu peux chercher un terrain de base et le prendre en main ; si tu le fais, tu passes ta pioche.
- **Proposition de jeu** : l'utiliser tant qu'il te manque des terrains (ou un type de base pour le domaine) ; arrêter dès que tu en as assez.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Skyshroud Blessing — PLS U, {1}{G}, éphémère
- **Effet** : tous les terrains gagnent la défense talismanique jusqu'à la fin du tour ; pioche une carte.
- **Proposition de jeu** : en réponse à un effet qui cible un terrain ; sinon cycle en fin de tour adverse.
- **Retirer le marqueur tout de suite** : Non.
- **Ta règle** : _à compléter_

#### Manipulate Fate — INV U, {1}{U}, rituel
- **Effet** : cherche trois cartes, exile-les, mélange ; pioche une carte.
- **Proposition de jeu** : carte faible sans synergie. Je propose de la laisser exclue.
- **Ta règle** : _à compléter_

#### Scouting Trek — INV U, {1}{G}, rituel
- **Effet** : cherche n'importe quel nombre de terrains de base, mélange, puis mets-les au-dessus.
- **Proposition de jeu** : seulement si l'IA manque de terrains pour plusieurs tours (elle pioche des terrains garantis). Je propose de la laisser exclue.
- **Ta règle** : _à compléter_

---

## Annexe A — 118 cartes marquées « Random » seulement

L'IA les joue déjà. Regroupement par raison probable du marquage :
- **Domaine** : Strength of Unity, Wayfaring Giant, Collapsing Borders, Kavu Scout, Wandering Stream, Ordered Migration, Power Armor, Allied Strategies, Exotic Disease, Gaea's Might, Stratadon, Planar Despair, Dominaria's Judgment, Tek, Coalition Victory, Mask of Intolerance, Gaea's Balance.
- **Cartes contre une couleur** : Crusading Knight, Marauding Knight, Harsh Judgment, Spirit Weaver, Hate Weaver, Rage Weaver, Might Weaver, Phyrexian Slayer, Wallop, Slay, Gainsay, Slingshot Goblin, Pygmy Kavu, Skittish Kavu, Phyrexian Bloodstock, Hunting Drake, Escape Routes, Essence Leak, Urborg Shambler, Mire Kavu, Minotaur Tactician, Bog Gnarr, Disciple of Kangee, Kavu Glider, Rewards of Diversity, Spirit of Resistance, Well-Laid Plans, Shifting Sky, Dralnu's Crusade.
- **Effets symétriques ou globaux** : Global Ruin, Divine Presence, Psychic Battle, Temporal Distortion, Spreading Plague, Tectonic Instability, Overabundance, Vile Consumption, Juntu Stakes, Dueling Grounds, Sunken Hope, Warped Devotion, Destructive Flow, Phyrexian Tyranny, Powerstone Minefield, Razing Snidd, Aether Rift, Kavu Lair, Saproling Infestation, Tsabo's Web, Natural Emergence.
- **Kicker et choix multiples** : Anavolver, Cetavolver, Degavolver, Necravolver, Rakavolver, Dralnu's Pet, Arctic Merfolk, Savage Offensive, Vigorous Charge, Desolation Angel, Ertai's Trickery.
- **Coûts et sacrifices** : Dredge, Devouring Strossus, Deadapult, Phyrexian Altar, Bloodfire Kavu, Meteor Storm, Sterling Grove, Symbiotic Deployment, Dwarven Patrol.
- **Ciblage ou timing particulier** : Blinding Light, Sunscape Master, Stormscape Master, Nightscape Master, Thunderscape Master, Thornscape Master, Treefolk Healer, Vodalian Hypnotist, Metathran Aerostat, Metathran Zombie, Firescreamer, Maniacal Rage, Phantasmal Terrain, Foul Presence, Mournful Zombie, Haunted Angel, Tidal Courier, Last Stand, Artifact Mutation, Dragon Arch, Legacy Weapon, Pernicious Deed, Meddling Mage, Yawgmoth's Agenda.
- **Sources de mana et réductions de coût** : Bloodstone Cameo, Drake-Skull Cameo, Seashell Cameo, Tigereye Cameo, Troll-Horn Cameo, Sunscape Familiar, Thunderscape Familiar.

À surveiller en classe B (plan 3.1), car jouées en construit et sensibles aux choix : Pernicious Deed (choix de X), Meddling Mage (nom choisi : voir annexe B), les volvers (quels kickers payer), Desolation Angel et les cartes de domaine.

## Annexe B — Lectures d'information cachée trouvées (pour l'audit 1.2 du plan)

| Fichier | Ligne | Ce qui est lu | Cartes du bloc concernées |
|---|---|---|---|
| `ComputerUtilCard.chooseColor` | 1142 | `MostProminentInHumanDeck` : toutes les cartes de l'adversaire dans la partie, main et bibliothèque comprises | Zombie Boa |
| `ComputerUtilCard.chooseColor` | 1155 | `MostProminentHumanCreatures` : si l'adversaire n'a pas de créature en jeu, ses créatures dans toutes les zones | Searing Rays, Dromar |
| `PlayerControllerAi.chooseProtectionType` | 1248 | Sans `AILogic` : si l'adversaire n'a pas de créature en jeu, repli sur toutes ses cartes de la partie | Choix de protection sans logique (ex. Stormscape Master, Thornscape Master) |
| `PlayerControllerAi.chooseCardName` | 1528 | Bibliothèque adverse (`oppLibrary`) pour les logiques « HumanDeck » | Effets « nommez une carte » |
| `PlayerControllerAi.chooseCardName` | 1580 | Sans `AILogic` : première carte non-terrain parmi toutes les cartes adverses | Meddling Mage, Desperate Research |
