# HANDOFF F1 (perf thread principal) — à supprimer une fois repris

Branche `perf-f1-tick` (depuis 15264f2), `client` fusionnée dedans (commit de fusion 1ac2c13). `f1-bench-tmp` pointe
sur le même commit (le banc fait partie de `client`).

## Fait
- File commune `world/WorldWork` en deux budgets par tick, lus dans les réglages serveur `[performance]` :
  construction `buildBudgetMs` (DungeonBuilder, salle de brume, lieu central, atelier) et nettoyage `cleanBudgetMs`
  (InstanceCleaner, rendu des tickets). `BuildBudget.tickMillis` reste pour les tests (`useSettings()` pour revenir).
- `world/InstanceChunks` : tickets de région asynchrones, jamais de chargement bloquant. **Cause des 12 échecs** :
  `Hold.ready()` ne regardait que `getChunkNow` (bloc prêt) ; le jeu ne confirme l'état « animé » d'un chunk (et ne
  charge ses entités) que par des tâches du thread serveur qu'il n'exécute que s'il lui reste du temps avant le tick
  suivant. Serveur chargé (suite de tests, gros serveur) : entités des chunks cachées, mobs/zombie/tourelle/familier
  posés mais inexistants pour le jeu (`getEntity` nul, aucun coup, aucune IA). Correction : `ready(budget)` exige
  `areEntitiesLoaded` + `isNaturalSpawningAllowed` (statut animé confirmé) sur chaque chunk pris et exécute les
  tâches de chunks en attente (`getChunkSource().pollTask()`) dans le budget tant qu'il attend.
- Combat : plafond d'ennemis vivants par partie `maxLiveEnemiesPerRun` (dans `CombatTracker.spawn`), balayage des
  parties disparues (`CombatTracker.retainRuns`, branché dans `PlayerDataSetup.sweepRuns`, diagnostic `combat.runs`).
- IA : décision d'attaque tous les `aiIntervalTicks` (décalée par entité) dans `EnemyCombatGoal`.
- RunQueue : une partie en file reste en lobby (ni plan, ni ticket, ni budget) ; seules COUNTDOWN/BUILDING/ACTIVE
  comptent.
- Sonde : `BUILDER_TICK` couvre WorldWork, `BUILD_PREPARE` le gabarit (plan hors thread par Planner), `BUILD_FORCE`
  la prise des tickets.
- Tests : bancs d'ennemis (EnemyGameTests.Bench) qui exécutent les tâches de chunks en attendant et retirent les restes
  d'un lancement précédent (monde de test gardé) : `marksmanFanVolley` stable. `-Pgametests=main` (ou `base`).
- Délais des tests gardés à 12000/14400 ticks : le serveur de GameTests ne attend pas entre deux ticks (~1 ms/tick) ;
  une construction étalée y dure 1200 ticks en médiane, 2200 au pire (≈ 1,2 à 2,4 s réelles, surtout le chargement
  asynchrone des chunks) et `eachClassKitGivesItsItem` en enchaîne 4.

- Créateur (défaut venu de F2, présent aussi sur `client`) : le serveur refuse sans réponse un aperçu à moins de
  10 ticks du précédent, le client en envoyait toutes les 3 et le clic sur une porte tout de suite : plan jamais reçu.
  Client aligné (`CreatorClient.PREVIEW_TICKS` = intervalle serveur + 1, clic par la file des aperçus).
- Preuve : suite complète 265/265 deux fois de suite, `-Pselftest=mist` 107/0, `-Pselftest=creator` 39/0, banc.

## Reste
- `MarkerService.started` : 47 ms seulement à la première partie après démarrage (chargement des classes, premier
  tirage de butin de `ChestMarker` 20 ms) ; ensuite 0,2 à 1,2 ms. Non étalé (rien à gagner à chaud).
- Atelier de l'éditeur : `EditorService.open` garde `InstanceChunks.force` + pose immédiate (chargement bloquant
  possible) ; passer à une ouverture différée demande une réponse « en préparation » côté client.
- `Familiars.tick` parcourt tous les familiers pour chaque partie (O(parties x familiers)) ; pas mesuré comme coûteux.
- Monde de test gardé entre lancements : 3 emplacements de l'overworld restés occupés par des tests arrêtés en plein
  nettoyage (le nettoyage au démarrage ne vise que la dimension des donjons).

## Reprendre
`./gradlew build :neoforge:runGameTestServer --offline` (grep « failed at » dans run/gametest/logs/latest.log),
`-Pgametests=bench` (run/gametest/perf/bench-summary.md, copie dans docs/perf/bench-2026-12-01-f1-summary.md).
