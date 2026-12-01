# Banc de charge (serveur)

Mesure reproductible du coût du mod sur le thread serveur, pour un serveur public moddé de 20 joueurs ou plus. Cible :
aucun blocage du thread serveur par le mod au-dessus de 50 ms, et si possible sous 15 ms. Les chiffres de départ
(commit `15264f2`) sont plus bas (« Résultats (passage de référence) ») ; la passe F1 (file commune `WorldWork`,
tickets asynchrones) est dans [perf/bench-2026-12-01-f1-summary.md](perf/bench-2026-12-01-f1-summary.md) ; l'état
actuel (passe F2) suit.

## État actuel (passe F2, 01/12/2026)

Trois passages avant (commit `dc9ee15`) et trois après, même machine (chargée par d'autres travaux : les maxima
bougent de quelques ms d'un passage à l'autre). Plus long blocage continu du thread serveur par le mod, en ms, médiane
des trois passages / pire des trois ; tick entier : temps maximal d'un tick, médiane / pire. Copie d'un passage après :
[perf/bench-2026-12-01-f2-summary.md](perf/bench-2026-12-01-f2-summary.md).

| Scénario | Blocage avant | Blocage après | Tick entier avant | Tick entier après |
|---|---|---|---|---|
| a. repos | 0,13 / 0,19 | 0,22 / 0,23 | 12,9 / 15,5 | 15,2 / 17,6 |
| d0. pose du lieu central | 33,8 / 37,0 | 14,8 / 15,5 | 41,0 / 44,1 | 17,7 / 18,2 |
| b. lieu central | 1,06 / 1,53 | 1,00 / 1,29 | 1,6 / 2,7 | 2,3 / 2,4 |
| d1. création de 5 parties | 122 / 141 | 55 / 57 | 132 / 154 | 67 / 69 |
| c. charge 5 x 4 | 9,5 / 15,0 | 8,4 / 8,8 | 13,9 / 18,5 | 14,2 / 15,1 |
| d2. fin et nettoyage | 18,0 / 19,4 | 10,8 / 12,4 | 37,0 / 67,3 | 36,6 / 40,7 |
| d3. salle de brume | 34,6 / 36,5 | 3,2 / 5,9 | 37,5 / 39,6 | 6,4 / 9,8 |
| d4. reconstruction du lieu | 3,0 / 3,3 | 3,0 / 3,0 | 4,0 / 5,0 | 4,0 / 4,8 |
| e. 30 cycles création → fin | 7,4 / 7,6 | 7,6 / 8,2 | 77,9 / 95,1 | 81,5 / 94,8 |

### Causes trouvées et corrections

1. **Création de 5 parties (122 à 141 ms)** : les cinq donjons finissaient leur pose dans le même tick et leurs suites
   (entrée des joueurs, départ des écouteurs, dont `MarkerService.started` 44 à 63 ms) tournaient toutes dans ce tick
   (`DungeonBuilder.tick`). Les suites passent maintenant par une file, **une par tick**
   (`world/DungeonBuilder.java`, champ `completed` et `tick()`) : avant, un tick à 119-124 ms ; après, le premier départ
   seul (42 à 55 ms, voir « Ce qui reste ») puis un départ par tick à 3-15 ms. La sonde mesure désormais chaque étape du
   départ et de la fin (`Probe.Site.RUN_ENTER`, `RUN_FINISH` dans `run/RunApplier.java`).
2. **Première partie après le démarrage** : chargement de classes et de gabarits sur le chemin du joueur
   (`PreparedDungeon.prepare` 41 ms la première fois, `MarkerService.started` 47 ms dont 20 ms pour le premier tirage de
   butin). Préchauffage `server/Warmup.java` après « Done » : hors du thread serveur (fil `Planner`), les 637 classes du
   mod sont chargées sans être initialisées (400 à 570 ms sur ce fil) et les 35 gabarits des kits et du lieu central
   chargés (100 à 140 ms, comme le jeu depuis ses fils de génération) ; puis sur le thread serveur, un pas par tick :
   initialisation des classes (2 ms par tick), un tirage de butin jeté (`chests/simple_dungeon`, sans carte), une entité
   du mod de chaque type créée et jamais ajoutée (52 à 87 ms en tout, pire pas 18 à 35 ms, une fois au démarrage).
   Gabarits rechargés hors du thread après `/reload`. Après : `PreparedDungeon.prepare` 0,2 à 1,4 ms,
   `MarkerService.started` 8 à 14 ms au premier départ.
3. **Fin et nettoyage** : le blocage du mod (18 ms) venait du premier `forceVictory` : restauration et récompenses à
   froid ; 10 à 12 ms après le préchauffage. Le tick entier à 37-67 ms (et 187 ms sur un ancien passage) **n'est pas du
   mod** : relevé par tick du nombre de chunks déchargés (`ChunkEvent.Unload`), des tickets tenus et du temps du
   ramasse-miettes (colonnes `unloads`, `held`, `gc_ms` du relevé brut) : ces ticks déchargent 180 à 345 chunks d'un
   coup, allouent 70 à 200 Mo (enregistrement des chunks) pour 0,1 ms de mod, et le ramasse-miettes n'y prend que 0 à
   8 ms. Le jeu vide sa file de déchargement tant qu'il lui reste du temps dans le tick (`ChunkMap.processUnloads`,
   borné par la fin du tick), par paquets. La part du mod : chaque ticket tient une bordure de deux chunks (147 tickets
   pour 939 chunks) ; les tickets sont maintenant rendus à **4 par tick toutes prises confondues** (avant 16 par
   prise et par tick : 80 par tick pour 5 instances), `world/InstanceChunks.java` (`RELEASE_PER_TICK`,
   `releaseBudget`). Le jeu regroupe quand même ses déchargements (paquets de 180 à 205 chunks), voir « Ce qui reste ».
4. **Charge (8,5 à 12,7 ms au pire)** : `Familiars.tick` parcourt bien tous les familiers pour chaque partie (10
   familiers x 5 parties : 50 comparaisons par tick, moins de 2 µs) ; ses pics viennent de la morsure qui tue (mort
   vanilla, butin) et de la recherche de chemin à froid. Les vrais pics réguliers : apparitions quand les joueurs
   entrent dans des salles et renforts du boss en phase 2, cinq parties dans le même tick (0,4 à 0,5 ms par mob, jusqu'à
   15 mobs d'un coup). Budget d'apparitions **partagé entre toutes les parties** : 6 mobs et 2 ms par tick au plus, le
   reste attend dans la file de sa partie (`combat/SpawnQueue.java`, `take`; `combat/CombatTracker.java`
   `roomDiscovered` ; renforts dans `combat/CombatBoss.java` `phaseTwo` ; réglage interne
   `BuildBudget.mobsPerServerTick`). Pire tick de la charge 8,4 / 8,8 ms au lieu de 9,5 / 15,0.
5. **Atelier de l'éditeur** : l'ouverture d'une pièce forçait le chargement des chunks (bloquant) puis posait la pièce
   dans l'appel. `openWorkshop` (joueurs, commande, mode Éditeur) répond maintenant « Atelier en préparation… »
   (`EditorAnswer.PREPARING`, affiché dans la barre du mode) et `editor/EditorPreparation.java` prend les chunks par
   tickets asynchrones (`InstanceChunks.holdBox`), vide l'emplacement puis pose la pièce dans le budget commun, avant
   d'ouvrir la session, d'y mener le joueur et d'envoyer `OPENED` ; fermeture ou déconnexion pendant la préparation :
   ce qui est posé est retiré, les chunks rendus. Même pose bloc pour bloc (`TemplatePlacement`, même graine).
   L'ouverture directe `EditorService.open` (GameTests, mondes déjà chargés) reste immédiate.
6. **Salle de brume (35 ms)** : le banc calculait le plan de la salle sur le thread serveur, ce que le jeu ne fait pas
   (`MistTravel.ensureBuilt` passe par `Planner`). Le banc suit maintenant le chemin du jeu (`PerfLeaks.buildMistHall`) :
   3,2 / 5,9 ms. **Lieu central (34 ms)** : lecture du fichier de structure à la première pose ; gabarit préchargé hors du
   thread au démarrage : 14,8 / 15,5 ms (reste : premier retrait des personnages et prise des chunks, à froid).

### Ce qui reste au-dessus de 15 ms

- **d1, premier départ et premières actions après le démarrage (42 à 57 ms)** : exécutions à froid du JVM. Les piles
  relevées pendant ces ticks (`run/gametest/perf/bench-stacks.md`) montrent surtout `ClassLoader.defineClass` et
  `MethodHandleNatives.linkCallSite` : classes du jeu jamais servies dans ce serveur de test neuf (dégâts et mort d'un
  mob à la première morsure d'un familier, paquets, changement de mode de jeu, recherche de chemin) et liaison des
  lambdas et `switch` du mod à leur premier passage, que le préchauffage ne peut pas faire sans exécuter le code avec
  de vrais joueurs. Sur un serveur en service, ces classes du jeu sont déjà chaudes (mobs, joueurs). Le même travail à
  chaud coûte 3 à 8 ms : scénario e (30 cycles création → fin), pire blocage 7,6 / 8,2 ms.
- **Tick entier pendant le nettoyage et les fins (37 à 95 ms)** : déchargement et enregistrement des chunks par le jeu
  (voir 3), hors du mod ; il ne se fait que dans le temps restant du tick, sauf file de plus de 2 000 chunks.
- **Préchauffage** : un pas de 18 à 35 ms au démarrage (premier tirage de butin, première création d'un familier),
  une fois, avant l'arrivée des joueurs.
- **Charge** : cinq boss en phase 2 dans le même tick coûtent encore environ 1 ms chacun hors renforts (le banc les y
  met tous ensemble) ; la première apparition d'un type de mob vanilla (zombie, noyé) est à froid.

### Outils ajoutés au banc

- Colonnes `unloads` (chunks déchargés par le jeu dans le tick), `held` (tickets du mod tenus), `gc_ms` (temps du
  ramasse-miettes dans le tick) dans `bench-raw.csv` ; journal du ramasse-miettes `run/gametest/gc-bench.log`.
- `run/gametest/perf/bench-stacks.md` : piles du thread serveur relevées toutes les ~1 ms pendant les ticks où le mod
  bloque plus de 8 ms (`PerfStacks`), regroupées par dernier cadre du mod → cadre appelé … cadre en cours.

## Relancer

```bash
./gradlew :neoforge:runGameTestServer -Pgametests=bench
```

- Espace de GameTests `arcadia_dungeon_bench`, hors de la suite normale (absent de la liste des lots de
  `neoforge/build.gradle`) ; seul `-Pgametests=bench` allume la sonde (`-Darcadia_dungeon.probe=true`).
- Durée : environ 40 s (le serveur de GameTest enchaîne les ticks sans attendre les 50 ms).
- Sorties : `run/gametest/perf/bench-summary.md` (tableaux par scénario et par point d'entrée) et
  `run/gametest/perf/bench-raw.csv` (une ligne par tick : temps du tick entier, temps du mod par sous-système,
  allocations, plus long blocage du tick et sa cause, ramasse-miettes, chunks déchargés, tickets tenus, temps du
  ramasse-miettes), et `run/gametest/perf/bench-stacks.md` (piles des ticks lourds). Copie de la mesure de référence :
  [perf/bench-2026-12-01-summary.md](perf/bench-2026-12-01-summary.md) et
  [perf/bench-2026-12-01-raw.csv](perf/bench-2026-12-01-raw.csv).

Machine : AMD Ryzen 9 7900X (12 cœurs, 24 threads), 31 Go, Windows 11, Java 21.0.10 HotSpot, tas max 8 Go, serveur de
GameTest NeoForge 21.1.250 sans autre mod. Le poste faisait tourner d'autres travaux en même temps : les maxima varient
d'un passage à l'autre (trois passages faits, écarts donnés plus bas).

## Méthode

**Sonde** (`neoforge/src/main/java/com/arcadia/dungeon/perf/Probe.java`) : `Probe.enter(site)` / `Probe.exit(jeton)`
autour des points d'entrée du mod. Éteinte, `Probe.ON` est une constante fausse : `enter` rend 0, `exit` ne fait
rien, `Probe.timed` rend l'écouteur tel quel ; rien n'est alloué ni compté. Allumée, elle ne compte que le thread
serveur, en temps **exclusif** (un appel imbriqué, par exemple un événement de dégâts levé pendant le tick d'un
ennemi, est retiré de son parent) et en allocations (`ThreadMXBean.getCurrentThreadAllocatedBytes`). Elle relève
aussi le **plus long blocage continu** du thread serveur par le mod (un point d'entrée de premier niveau, appels
imbriqués compris) et sa **cause** (le site au plus long temps exclusif dans ce blocage). Elle ne change pas ce que
fait le code mesuré : `-Pgametests=enemies` passe (23/23) sonde éteinte.

Points d'entrée mesurés : écouteur `ServerTickEvent.Post` principal (`DungeonBuilder`, `RunManager`,
`InstanceCleaner`, `QuestService`, `ContentService`, `TrapPreviews`), chaque écouteur de partie (`RunListener.tick`
et événements de partie : combat et vagues, marqueurs et pièges, compétences, HUD, réseau, quêtes, butin), les
écouteurs d'événements fréquents (`CombatEvents`, `SkillEvents`, `SpawnPreviews`, `MistTravel`, `SpellLab`,
`RunEvents`, `GearEvents`, `QuestService.onKill`), `Familiars.tick`, `EnemyCombatGoal.tick`, et dans
`RunApplier.build` `PreparedDungeon.prepare` et `InstanceChunks.force`. Le tick des entités du mod (ennemis,
projectiles, familiers, noyaux de pièges, tourelles, personnages) est mesuré par le banc entre `EntityTickEvent.Pre`
et `Post` : **vanilla compris** (déplacement, navigation, collisions), c'est le coût que le mod fait porter au
serveur. Les opérations que le banc appelle à la place d'un joueur ou d'un opérateur (créer, rejoindre, lancer,
arrêter une partie ; `sanctuary place`, `sanctuary rebuild` ; `MistHallBuilder.build`) sont comptées au mod
(sous-système COMMAND).

**Joueurs** : 20 `FakePlayer` ajoutés au niveau (les ennemis les voient et les visent), vulnérables (les événements
de dégâts passent) mais jamais morts (vie remise au maximum à chaque tick), recalés dans la carte des chunks toutes
les secondes. Ils ne tiquent pas : ni déplacement, ni attaque de leur part, ni paquets (leur connexion jette tout).

**Scénarios** (un seul GameTest `PerfBench.loadBench`, à la suite) :

| | Scénario | Ce qui tourne |
|---|---|---|
| a | repos | 20 joueurs dans le monde normal, aucune partie ; 600 ticks après 100 de chauffe |
| d0 | pic : pose du lieu central | `sanctuary place` puis 40 ticks |
| b | lieu central | 20 joueurs dans le lieu central (3 personnages) ; 600 ticks |
| d1 | pic : création | 5 parties de 4 joueurs créées dans le même tick (décompte d'1 s, donc 5 constructions dans le même tick du mod), jusqu'à l'entrée de tous, placement dans les salles, 100 ticks de premières vagues |
| c | charge | 5 parties sanctum x 4 joueurs (2 Chasseurs, 1 Mage, 1 Gardien : 10 familiers) ; dans chaque partie un joueur dans l'arène du boss, trois dans des salles de combat changées toutes les 15 s ; un ennemi tué par partie toutes les 2 s ; boss en phase 2 à 20 s ; 1 200 ticks |
| d2 | pic : fin | 3 victoires et 2 arrêts dans le même tick, jusqu'au nettoyage complet des instances + 40 ticks |
| d3 | pic : salle de brume | `MistHallBuilder.build` (appelé par réflexion dans le niveau du test) puis 40 ticks |
| d4 | pic : reconstruction | `sanctuary rebuild` puis 60 ticks |
| e | fuite | 30 cycles création → entrée → 60 ticks de combat → fin (victoire un cycle sur deux, arrêt sinon) → nettoyage ; comparaison avant/après des entités, chunks, tickets forcés, niveaux, emplacements d'instance et de toutes les tables (`Map`, `Collection`) des services du mod, trouvées par réflexion |

## Résultats (passage de référence, commit `15264f2`)

Temps du mod par tick en microsecondes ; plus long blocage continu du thread serveur par le mod en millisecondes.

| Scénario | Mod moy. µs | p95 | p99 | max | Plus long blocage (ms) et cause | Tick entier max (ms) | Chunks chargés avant / max / après | Tickets forcés avant / max / après |
|---|---|---|---|---|---|---|---|---|
| a. repos | 5.1 | 14 | 34 | 116 | 0.07 `QuestService.tick` | 18 | 1 802 / 1 802 / 1 802 | 1 / 1 / 1 |
| b. lieu central | 119 | 235 | 380 | 488 | 0.65 tick d'un `SanctuaryNpc` | 1.1 | 2 562 stable | 17 stable |
| c. charge 5 x 4 | **1 415** | 2 516 | 4 204 | **24 751** | **23.7** `QuestService.onKill` (+ `GearEvents` 7.6, même mort) | 25.5 | 8 510 / 8 809 / 8 807 | 320 stable |
| d0. pose du lieu central | | | | | **50.4** `SanctuaryService.place` | 54 | 2 702 stable | 17 stable |
| d1. création de 5 parties | 13 175 | 38 923 | 102 680 | 517 183 | **517** `InstanceChunks.force` (dans `RunApplier.build`) ; hors ce tick : 96 `DungeonBuilder.tick` | 517 | 2 562 / 8 494 / 8 494 | 17 / 320 / 320 |
| d2. fin et nettoyage | 4 939 | 29 889 | 34 926 | 45 763 | **45.7** `InstanceCleaner.tick` | 64 | 8 807 / 8 797 / 2 531 | 320 / 320 / 17 |
| d3. salle de brume | | | | | **63.2** `MistHallBuilder.build` | 64 | 2 531 stable | 17 stable |
| d4. reconstruction | | | | | 3.8 `SanctuaryService.rebuild` | 4.5 | 2 531 stable | 17 stable |
| e. fuite (30 cycles) | 1 718 | 8 544 | 26 736 | 146 254 | **146** `DungeonBuilder.tick` ; 136 `InstanceChunks.force` | 149 | 2 531 / 4 124 / 2 531 | 17 / 149 / 17 |

Allocations du mod : 0,02 Ko par tick au repos, 16 Ko dans le lieu central, environ 500 Ko par tick en charge
(thread serveur entier : 836 Ko).

En charge (fin de c) : 88 ennemis du mod, 10 familiers, 56 noyaux de pièges, 5 boss tous en phase 2, 11 salles
libérées. Répartition moyenne du mod en charge : ticks des ennemis 946 µs (dont décision `EnemyCombatGoal` 124 µs en
plus), familiers 166, lieu central 40 (ses 3 personnages tiquent toujours), marqueurs et pièges 49, combat et vagues 37,
quêtes 12, réseau et HUD 12, butin 10, compétences 8, parties 8.

**Fuite** : aucune. Après 30 cycles, entités (23, dont les 3 personnages), tickets forcés (17), niveaux (3),
emplacements d'instance (0) et chunks chargés (2 531) sont revenus au départ ; aucune table interne du mod n'a grandi.

**Écarts entre les trois passages** : repos 2,4 à 5,1 µs ; charge 1 176 à 1 415 µs en moyenne, maximum 15,3 à
24,8 ms ; création 412 à 796 ms ; pose du lieu central 43 à 134 ms ; salle de brume 42 à 63 ms ; nettoyage 27 à
46 ms ; cycle de fuite 146 à 418 ms.

**Travail déjà fait hors du thread serveur** : seuls l'export et l'import en datapack (`archive/ArchiveService.java:177`
et `:218`, `CompletableFuture.supplyAsync`) ; le banc ne les joue pas. Tout le reste (génération, pose, chunks
forcés, nettoyage, quêtes, sauvegardes des `SavedData` par Minecraft) tourne sur le thread serveur.

## Budget

Verdicts du passage de référence (`15264f2`) ; pour l'état actuel, voir « État actuel (passe F2) » plus haut.

| Cible | Mesure | Verdict |
|---|---|---|
| Repos < 50 µs par tick | 2,4 à 5,1 µs en moyenne (p99 34 µs) | tenu |
| Charge (c) < 3 ms par tick en moyenne | 1,2 à 1,4 ms | tenu (p99 4,2 ms) |
| Charge (c) : aucun tick du mod > 15 ms | 1 tick sur 1 200 au-dessus (15,3 à 24,8 ms selon le passage) | **dépassé** |
| Aucun pic > 50 ms | voir ci-dessous | **dépassé** |
| Aucune fuite | rien après 30 cycles | tenu |

Dépassements, du plus grave au moins grave :

1. **Création d'une partie : 135 à 517 ms d'un bloc** (parties, sous-système BUILD). `InstanceChunks.force`
   (`world/InstanceChunks.java:15`, appelé par `run/RunApplier.java:129`) force et charge tout de suite les chunks
   de l'instance (jusqu'à 320 tickets pour 5 parties) ; la première fois qu'un emplacement sert, ces chunks sont
   générés dans le même tick. Cinq créations dans le même tick (décompte commun) s'additionnent : 517 ms. Une fois
   les emplacements générés, le même appel tombe à 4 à 6 ms. Déjà noté dans les restes connus (« chargement forcé
   synchrone des chunks »).
2. **Pose du donjon : jusqu'à 96 à 146 ms par tick** (BUILD) dans `DungeonBuilder.tick`
   (`world/DungeonBuilder.java:51`) : le budget par tick est un volume (`VOLUME_PER_TICK = 16_384`, ligne 16), pas un
   temps ; sur des chunks fraîchement chargés il coûte bien plus que prévu.
3. **Salle de brume : 42 à 63 ms d'un bloc** (MIST) : `MistHallBuilder.build` (`mist/MistHallBuilder.java:53`) pose
   toute la salle dans un seul appel.
4. **Pose du lieu central : 43 à 134 ms d'un bloc** (lieu central) : `SanctuaryService.place`
   (`sanctuary/SanctuaryService.java:104`), toute la salle et ses personnages dans l'appel de la commande.
5. **Nettoyage : 27 à 46 ms par tick** (CLEANUP) dans `InstanceCleaner.tick` (`world/InstanceCleaner.java:67`,
   `BLOCKS_PER_TICK = 32_768` ligne 25), plusieurs dizaines de ticks de suite après la fin de 5 parties. Le tick
   entier monte à 64 à 142 ms : Minecraft décharge et enregistre ensuite les chunks rendus d'un coup (300 tickets
   relâchés).
6. **Mort d'un ennemi : un tick à 23,7 ms en charge** : `QuestService.onKill` (`quest/QuestService.java:270`,
   12,7 ms exclusifs) et l'écouteur de mort de `GearEvents` (`gear/GearEvents.java:18`, 7,6 ms) sur la même mort
   (mordue par un familier). Les 168 autres morts coûtent 82 µs en moyenne : premier appel (chargement, JIT) ou
   écriture ponctuelle, à confirmer par l'audit.
7. À surveiller sans dépassement : apparition d'une vague 5,5 ms (`CombatTracker.roomDiscovered`,
   `combat/CombatTracker.java:204`) et des marqueurs d'une salle 4,4 ms (`MarkerService`) quand les joueurs changent
   de salle ; le lieu central coûte 120 µs par tick dès qu'il est posé (ses 3 personnages tiquent même sans
   joueur proche), soit plus que tout le mod au repos.

## Limites de la mesure

- Joueurs factices immobiles qui ne frappent pas : pas de compétences lancées, pas de tir chargé, pas de déplacement
  ni de paquets entrants ; les morts d'ennemis sont forcées par le banc et par les familiers. Le coût réseau mesuré
  est celui de la préparation des envois (`NetServer`, `HudSender`) : la connexion factice jette les paquets sans
  les encoder.
- Le niveau des instances est l'Overworld plat du serveur de GameTest, pas la dimension `arcadia_dungeon:dungeon`
  (absente de ce serveur) ; la génération des chunks à la première utilisation d'un emplacement dépend du
  générateur, donc les points 1 et 2 seront différents sur la vraie dimension.
- Serveur seul, sans les ~300 mods du serveur cible : leurs écouteurs d'événements (entités, dégâts, chunks)
  s'ajouteront aux coûts déclenchés par le mod (plus d'entités, plus de chunks).
- Le serveur de GameTest enchaîne les ticks sans pause : le ramasse-miettes et le JIT tombent sur d'autres ticks
  qu'en jeu réel ; les maxima isolés varient d'un passage à l'autre (colonnes « hors ticks à GC » dans le relevé
  brut pour les distinguer).
- Temps du mod = points d'entrée instrumentés : un écouteur ou un mixin non listé ci-dessus ne serait pas compté ;
  le tick des entités du mod inclut leur part vanilla.
- La sonde coûte elle-même environ 0,1 à 0,2 µs par point d'entrée (deux lectures d'horloge et deux lectures du
  compteur d'allocations) ; sur les 100 000 ticks d'ennemis de la charge, c'est de l'ordre de 10 à 20 µs par tick.

## Banc dans les Cimes (2026-12-01)

Le banc joue aussi 5 parties de 4 joueurs dans `arcadia_dungeon:peaks` (scénarios « cimes d1, c, d2 », `PerfLoad` avec le donjon en paramètre). Relevé : [perf/bench-2026-12-01-cimes-summary.md](perf/bench-2026-12-01-cimes-summary.md). Charge : 1,92 ms de mod par tick en moyenne (p99 3,7 ms), plus long blocage 4,3 ms ; création des 5 parties : 0,66 ms en moyenne, plus long blocage 16,2 ms ; fin et nettoyage : 2,2 ms en moyenne, plus long blocage 10,9 ms. Cibles (moins de 3 ms en moyenne, aucun blocage au-dessus de 50 ms) tenues dans les Cimes.
