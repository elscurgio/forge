# Entraînement Premodern

Dans Forge, lance une partie en Construit contre l’IA avec le profil **Default**. Sélectionne un deck de la collection locale pour l’ordinateur. Joue des parties indépendantes sans réserve. Les 15 cartes de réserve restent disponibles dans chaque fichier.

| Deck de l’IA | Liste de tournoi | Décisions à surveiller |
|---|---|---|
| Premodern - Sligh | [Alistair Gregorich, Alpenclash](https://mtgtop8.com/event?d=920848&e=94980&f=PREM) | Mulligan, dégâts létaux en plusieurs sorts, montagnes sacrifiées à Fireblast, cible des dégâts, attaque de Ball Lightning, activations de Grim Lavamancer et Mogg Fanatic, course sous Sulfuric Vortex |
| Premodern - Moneyball Black | [Brandon Pahl, The Moggtown Classic](https://mtgtop8.com/event?d=921017&e=94993&f=PREM) | Sort après Dark Ritual, choix de Duress puis Cabal Therapy, coût du flashback, mana réservé à Nantuko Shade, Mishra’s Factory, anticréatures, Withered Wretch et pertes de vie |

Pour les deux listes, surveille aussi Wasteland et Cursed Scroll. Le profil Default limite les choix de nom aux informations connues. Une carte révélée encore en main est prioritaire pour Cabal Therapy.

## Valider les adversaires

1. Copie [la feuille de suivi](parties-premodern.csv) pour chaque campagne. Commence par cinq parties contre Sligh. Alterne qui commence et consigne le premier joueur réel. Garde ta liste fixe dans une série.
2. En cas de décision douteuse, note le tour, la phase, les points de vie, le mana disponible, les cartes visibles et le meilleur jeu que tu voyais. Joins si possible une capture du journal. Distingue les informations connues de l’IA des cartes que toi seul pouvais voir.
3. Reproduire chaque erreur confirmée dans un test ciblé avant correction. Après un changement de pilotage, reprendre le décompte pour l’adversaire concerné. Viser deux séries consécutives de cinq parties sans erreur majeure, si possible avec deux decks différents. Répéter avec Moneyball Black.

## Comparer tes créations

Une fois les adversaires validés, conserver le même profil, les mêmes listes et la même version de Forge. Utiliser une feuille neuve par version de ton deck. Jouer dix parties contre chaque adversaire, cinq en commençant et cinq en piochant. Comparer séparément les résultats par adversaire et par premier joueur. Les petits écarts sur dix parties restent incertains.

Les listes de référence sont dans `forge-gui/res/career/premodern/decks`. Pour une nouvelle installation, importer les deux fichiers dans les decks construits.
