# T03A · Spike d’isolation

## Interface proposée

Le décideur appelle `Simulator.evaluate(Request)` avec une décision autorisée, un mode, une graine et un budget de successeurs. Le worker reçoit une projection immuable de la vue et les options déjà décrites par `Decision`. Il renvoie les scores par clé d’action, le nombre de successeurs et l’état de complétude. Le résultat reste lié à l’objet `Request` qui l’a émis avec `request.result(...)`. Toute réponse tardive ou étrangère est rejetée.

Le worker ne reçoit ni `Game`, ni `Player`, ni objets Forge, ni hypothèses privées. La simulation reconstruit un état hypothétique depuis la projection autorisée. Les lignes concurrentes partagent les mêmes échantillons et la même graine locale. Aucun RNG, callback, compteur ou mémoire mutable du jeu réel ne traverse la frontière.

## Critères d’acceptation

- Deux états réels qui exposent la même vue au siège donnent les mêmes options et scores.
- Une simulation ne change ni la séquence RNG du jeu réel, ni son état, ses compteurs ou ses callbacks.
- Les identités cachées, y compris celles de la bibliothèque, sont absentes des entrées sérialisées.
- Les scores couvrent uniquement les clés d’actions de la requête émettrice. Les réponses étrangères, périmées ou tardives sont ignorées.
- Les mêmes hypothèses et la même graine donnent un résultat reproductible dans le budget fixé.

## Reproductions du spike

`PremodernIsolationSpikeTest` exerce les risques déjà identifiés. `GameCopier` conserve dans sa copie l’identité d’une carte de bibliothèque adverse non visible. `SpellAbilityPicker.evaluateSa` consomme le RNG global pour tirer une graine avant de le remplacer temporairement. Pendant cette reproduction, les callbacks et les valeurs de vie, main, bibliothèque et phase du jeu réel restent inchangés. Ces chemins ne satisfont donc pas la frontière requise pour T04A/B.

`PremodernTwinIsolationTest` reconstruit les états hypothétiques dans une JVM séparée pour deux poses de terrain. Le protocole du test vérifie l'identifiant de requête avant d'attribuer les scores retournés par clé d'action. Les réponses échangées ou périmées sont rejetées. Le test vérifie aussi que les deux parties réelles conservent un historique d'annulation utilisable et peuvent restaurer un état enregistré avant l'appel.

Pour la suite, reconstruire l'état hypothétique depuis les seules informations autorisées, dans un processus séparé.

Commande ciblée depuis la racine :

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:LOCALAPPDATA\Programs\Apache\Maven\apache-maven-3.10.3\bin;$env:Path"
mvn -B -ntp -pl forge-gui-desktop -am '-Dtest=PremodernTwinIsolationTest,PremodernIsolationSpikeTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```
