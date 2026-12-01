# Banc de charge (serveur)

Mesure reproductible du coût du mod sur le thread serveur, pour un serveur public moddé de 20 joueurs ou plus. Ce
document donne les chiffres de départ (01/12/2026, commit de base `15264f2`) ; les corrections viendront des audits.
Rien n'a été corrigé ici.

## Relancer

```bash
./gradlew :neoforge:runGameTestServer -Pgametests=bench
```

- Espace de GameTests `arcadia_dungeon_bench`, hors de la suite normale (absent de la liste des lots de
  `neoforge/build.gradle`) ; seul `-Pgametests=bench` allume la sonde (`-Darcadia_dungeon.probe=true`).
- Durée : environ 40 s (le serveur de GameTest enchaîne les ticks sans attendre les 50 ms).
- Sorties : `run/gametest/perf/bench-summary.md` (tableaux par scénario et par point d'entrée) et
  `run/gametest/perf/bench-raw.csv` (une ligne par tick : temps du tick entier, temps du mod par sous-système,
  allocations, plus long blocage du tick et sa cause, ramasse-miettes). Copie de la mesure de référence :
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

## Résultats (passage de référence)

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
