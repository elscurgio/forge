# T04A · Révélations et échantillonnage de la vue autorisée

La mémoire `LibraryRevelations` appartient à l’adaptateur d’un siège du duel Premodern local. Elle ne parcourt aucune zone. Les deux surcharges de révélation reçoivent les paquets explicitement fournis au siège par Forge. Leur autorisation est temporaire. Le chemin `PeekAndRevealEffect` fournit séparément le dessus ordonné et permet de suivre ses positions. La lecture du recto reste différée jusqu’au contrôle de la fenêtre et du siège.

Un identifiant d’exemplaire reste interne à la mémoire. La projection produit des `AuthorizedView.SeenObject` ordonnés par faits observables. Deux cartes du même nom ne deviennent pas un seul exemplaire. Une position est admise uniquement si elle a été observée légalement. À la fin d’un effet ou à la fenêtre suivante, sa permission expire. Un mélange ou un mouvement non traçable invalide les observations de la bibliothèque concernée.

Le contrôleur ajoute les observations à une vue du même siège et de la même fenêtre. Les événements de résolution, de phase et de priorité ferment les permissions temporaires. Les notifications de mélange et les modifications de bibliothèque sans provenance exploitable invalident cette bibliothèque uniquement.

`LibrarySample` tire sans remise avec une graine locale. Il utilise le principal déclaré en G1 et des allocations hypothétiques du 75 après réserve. Les copies connues en main ou en bibliothèque sont déduites une seule fois. Les positions légalement connues sont conservées. Les copies enregistrées connues hors de ces zones doivent être fournies par le futur adaptateur avec leur propriétaire vérifié. Le résultat reste une hypothèse destinée au simulateur.

Les tests couvrent les notifications de révélation et de mélange, une partie de P04 et P09, et la population synthétique de P08. La construction de la vue complète et son utilisation par la recherche et les décisions restent aux étapes suivantes.

```sh
mvn -B -ntp -pl forge-gui-desktop -am '-Dtest=PremodernLibrarySampleTest,PremodernLibraryRevelationsTest,PremodernIntegrationTest,PremodernObservationTest,PremodernContractsTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```
