# T04A · Premier jalon de la vue autorisée

La mémoire `LibraryRevelations` appartient à l’adaptateur d’un siège du duel Premodern local. Elle ne parcourt aucune zone. L’adaptateur devra traduire les deux surcharges de révélation en notifications dont le destinataire, la fenêtre et le propriétaire sont établis par les règles. La lecture du recto reste différée jusqu’au contrôle de la fenêtre et du siège. Le lecteur n’est pas conservé.

Un identifiant d’exemplaire reste interne à la mémoire. La projection produit des `AuthorizedView.SeenObject` ordonnés par faits observables. Deux cartes du même nom ne deviennent pas un seul exemplaire. Une position est admise uniquement si elle a été observée légalement. À la fin d’un effet ou à la fenêtre suivante, sa permission expire. Un mélange ou un mouvement non traçable invalide les observations de la bibliothèque concernée.

Les tests du jalon utilisent des lecteurs sentinelles et des notifications synthétiques. Ils couvrent une partie de P04 et P09. Les branchements Forge pour les révélations et les mélanges, la projection des autres zones et l’échantillonnage sans remise (P08) restent à implémenter. Les chemins génériques recensés dans T03B ne sont pas raccordés à cette mémoire.

```sh
mvn -B -ntp -pl forge-gui-desktop -am '-Dtest=PremodernLibraryRevelationsTest,PremodernObservationTest,PremodernContractsTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```
