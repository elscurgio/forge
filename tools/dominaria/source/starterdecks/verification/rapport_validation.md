# Rapport de validation — 27 octobre 2026

## Résultat

**Cinq listes conformes aux contrôles ci-dessous : 100 cartes chacune, dont 99 en bibliothèque et 1 commandant. Aucun échec détecté.**

| Deck | Total | Bibliothèque | Commandant | Terrains | Non-terrains dans les 99 | Cartes classées | Points dans les 99 |
|---|---:|---:|---:|---:|---:|---:|---:|
| W | 100 | 99 | 1 | 40 | 59 | 0 | 0 |
| U | 100 | 99 | 1 | 40 | 59 | 0 | 0 |
| B | 100 | 99 | 1 | 40 | 59 | 0 | 0 |
| R | 100 | 99 | 1 | 40 | 59 | 0 | 0 |
| G | 100 | 99 | 1 | 40 | 59 | 0 | 0 |

**305 entrées de deck, 293 noms Oracle distincts**, représentant 500 cartes physiques sur les cinq decks. Les répétitions de terrains de base sont comptées dans les quantités. Les commandants sont vérifiés eux aussi, bien que la contrainte de classement porte sur les 99.

## Source du classement et exclusion

Source : `classement_carte_format_custom_alpha_scourge.md`, fourni par l’utilisateur, daté du 26 octobre 2026 dans son contenu. Une copie inchangée est incluse à côté de ce rapport.

Empreinte SHA-256 des octets du fichier fourni et de la copie livrée :

```text
5a8697895084187b026584ab4668d81a6638cc9fa44f93e5afa6f62e273d4756
```

La règle appliquée est stricte : toute carte C/B/A/S/S+ est exclue des 99, y compris les S+ non mesurées, les duals classés par règle et les candidates de la section 6. Les terrains de base sont explicitement hors classement dans la source.

Pour éviter une omission liée aux différents tableaux et listes du fichier, le contrôle est volontairement plus conservateur qu’un simple calcul de points : pour chaque carte retenue hors terrains de base, le nom Oracle complet est recherché dans **l’intégralité du fichier**, en normalisant la casse, les accents, les apostrophes et les tirets. Aucun de ces noms n’y apparaît. Cette méthode peut écarter inutilement un nom cité sans être classé, mais ne laisse passer aucune carte dont le nom est cité comme classé dans ce fichier. Les cinq noms de terrains de base sont traités séparément, car ils sont hors classement ; par exemple, « Island » est aussi une sous-chaîne de « Volcanic Island ».

Il n’est donc pas nécessaire d’attribuer une valeur numérique aux différents rangs : il ne reste **aucune carte classée**, donc le total est **0** quel que soit le barème positif des rangs. Le fichier n’est pas utilisé comme instruction pour modifier la demande. Ses totaux, ses affirmations sur les tournois et son historique de corrections ne sont pas réaudités.

## Vérification des cartes et des impressions

La base utilisée est l’API Scryfall, consultée directement pour cette livraison. Elle fournit les noms Oracle, textes de règles, identités de couleur, valeurs de mana et métadonnées d’impression.

1. Lecture de la date de Scourge : **2003-05-26**, via [la fiche API du set](https://api.scryfall.com/sets/scg). Le filtre retient toutes les impressions de cette date incluse.
2. Constitution d’une base de **6 244 noms** via la recherche papier, date au plus tard à Scourge, exclusion des cartes humoristiques : `game:paper date<=2003-05-26 -is:funny`. Ce nombre concorde avec le périmètre annoncé par le fichier, sans prouver à lui seul son exactitude.
3. Correspondance **exacte** de chaque entrée avec son nom Oracle anglais. Aucun nom approché, nom français ou nom inventé dans les fichiers finaux.
4. Contrôle de l’identité de couleur à partir du champ `color_identity`, qui prend notamment en compte les symboles du texte de règles. L’identité de chaque carte est un sous-ensemble de celle du commandant ; les cinq commandants sont des créatures légendaires monocolores.
5. Recherche supplémentaire de **toutes les impressions papier antérieures à la limite pour les 293 noms retenus**, avec `unique=prints` : **1 634 impressions récupérées**, puis sélection de la date minimale pour chaque nom. Cette étape est nécessaire : le représentant renvoyé par une recherche à une seule entrée par nom n’est pas forcément sa première impression.
6. Contrôle que chaque première impression identifiée est papier, antérieure ou égale à la date limite, sans bord argenté. Les 293 noms retenus ont une fiche à disposition et une impression valide. Toutes les cartes finales ont une mise en page normale ; aucune carte double face ou à deux moitiés ne demande un traitement particulier.

L’[audit CSV](audit_cartes.csv) indique, pour chacune des 305 entrées, la quantité, la zone, le nom Oracle, l’identité, la valeur de mana, le type, le set le plus ancien identifié, sa date, l’identifiant Oracle, ainsi qu’un lien vers la fiche d’impression et son objet API. En cas de plusieurs impressions à la même première date, une seule est affichée ; le choix du code de set sert uniquement à départager l’égalité.

Sources techniques : [recherche de cartes](https://api.scryfall.com/cards/search?q=game%3Apaper%20date%3C%3D2003-05-26%20-is%3Afunny), [documentation de recherche Scryfall](https://scryfall.com/docs/api/cards/search), [champs d’une carte Scryfall](https://scryfall.com/docs/api/cards). Les données ont été lues via l’API ; l’accès Web aux pages de documentation renvoyait 403 pendant la préparation.

## Quantités, singleton et banlist

- Chaque bibliothèque contient exactement **40 terrains de base et 59 noms non-terrains distincts**, en un exemplaire chacun.
- Le commandant figure séparément, en un exemplaire, et n’apparaît pas dans ses 99. Chaque liste fait donc **100**, sans carte de réserve.
- Les seules répétitions internes concernent le terrain de base de la couleur. La présence d’un même artefact dans plusieurs decks n’enfreint pas le singleton de chaque deck.
- Les noms Karakas, Chaos Orb, Falling Star et Shahrazad sont exclus.
- Les neuf cartes à mise sont exclues par nom : Amulet of Quoz, Bronze Tablet, Contract from Below, Darkpact, Demonic Attorney, Jeweled Bird, Rebirth, Tempest Efreet et Timmerian Fiends. Une recherche supplémentaire du mot `ante` dans le texte Oracle ne détecte aucune carte à mise parmi les choix finaux.
- Les sept cartes retirées du fichier pour contenu offensif sont également exclues par nom.
- Le contrôle n’impose pas les légalités Commander officiel, Duel Commander ou Premodern : le périmètre custom Alpha–Scourge et sa banlist prévalent. Les noms déjà imprimés dans cette période peuvent être joués dans une réimpression ultérieure.

## Courbes et jouabilité

Les cinq commandants coûtent six manas. Quarante terrains de base donnent une base stable sans pénalité d’arrivée engagée ni problème de couleur. Tous les decks disposent de Sol Grail et Sisay’s Ring ; les diamants autorisés par le classement complètent le blanc, le noir et le vert. Sky Diamond et Fire Diamond étant classés, ils ne sont pas employés.

| Valeur de mana des 59 non-terrains | W | U | B | R | G |
|---|---:|---:|---:|---:|---:|
| 1 | 10 | 7 | 3 | 8 | 6 |
| 2 | 14 | 9 | 20 | 15 | 12 |
| 3 | 14 | 20 | 16 | 15 | 14 |
| 4 | 15 | 14 | 12 | 12 | 11 |
| 5 | 4 | 5 | 5 | 3 | 6 |
| 6 | 2 | 4 | 3 | 2 | 6 |
| 7 | 0 | 0 | 0 | 4 | 4 |
| Moyenne | 2.92 | 3.22 | 3.08 | 3.15 | 3.56 |

X est compté comme 0 dans la valeur de mana imprimée du sort ; les moyennes ne représentent donc pas le mana réellement dépensé sur les sorts à X. Les recyclages de terrain et le recyclage ordinaire apportent aussi des usages précoces à certaines cartes coûteuses.

La courbe verte est plus haute mais le deck possède des accélérateurs et plusieurs cartes qui cherchent des terrains. Le rouge compte huit dragons dans les 99 et son commandant dragon ; il possède aussi des créatures peu coûteuses pour commencer la partie. Les capacités de protection et de régénération ont besoin de mana supplémentaire, ce qui justifie également les 40 terrains.

## Limites et équilibre

- **Source secondaire unique pour les caractéristiques des cartes : Scryfall.** Aucun croisement exhaustif avec Gatherer ou les listes de sets de Wizards n’a été réalisé. « Première impression identifiée » signifie la plus ancienne impression papier retrouvée dans Scryfall dans le périmètre interrogé. Des dates de produits anciens peuvent être approximatives ; ici, aucune carte retenue ne dépend d’un produit sorti après Scourge.
- La vérification est exhaustive **sur les entrées livrées**, pas sur toutes les cartes Magic ni sur tous les candidats possibles au format. Le classement utilisateur est la référence d’exclusion pour cette version ; ses futures mises à jour pourraient modifier le résultat.
- Les 100 cartes sont prêtes à jouer selon les contraintes précisées. Les règles de partie non définies dans la demande ne sont pas fixées par ces fichiers. Le nombre de points de vie et le duel ou multijoueur influencent fortement l’efficacité des decks.
- **Aucune partie de test ni simulation de taux de victoire effectuée.** Les listes sont équilibrées sur le plan de construction : mêmes bases de mana, commandants à six manas, absence de cartes classées, thèmes complémentaires. Cela ne démontre pas une force égale.
- Le statut Starter 1/5 repose ici sur la définition demandée de **0 point dans les 99**. Ce n’est pas une note objective de toutes les interactions possibles. Arcanis apporte une pioche répétable très forte ; Visara une destruction répétable ; ils peuvent prendre l’avantage en partie longue. Le power de lore **4/5 reste un attribut séparé**.
- L’accessibilité a guidé la sélection : pas de mue, de déphasage ni de plan de combo/lock construit. Quelques mécaniques d’époque subsistent, notamment l’écho, l’amplification, le seuil, le flashback, le rappel et la distorsion. Elles sont signalées dans les fiches ; le rouge demande notamment de lire Lightning Dragon et Kilnmouth Dragon avant de commencer.
- Les prix, disponibilités locales et éditions françaises n’ont pas été vérifiés. Les réimpressions modernes autorisées permettent de choisir l’édition souhaitée.
