# Banc de charge : résultats bruts

Machine : Windows 11 amd64, 24 cœurs logiques, Java 21.0.10 (Java HotSpot(TM) 64-Bit Server VM), tas max 7980 Mo.

## Vue d'ensemble

| Scénario | Ticks | Mod moy. µs | Mod p95 | Mod p99 | Mod max | Plus long blocage du mod (ms) | Cause | Idem hors ticks à GC (ms) | Cause | Ticks à GC | Tick entier moy. ms | Tick entier max ms | Alloc. mod Ko/tick | Alloc. thread Ko/tick |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| a. repos : 20 joueurs, aucune partie | 602 | 4.74 | 6.20 | 21.20 | 219 | 0.13 | `MistTravel.tick` | 0.13 | `MistTravel.tick` | 3 | 0.31 | 12.84 | 0.05 | 50.23 |
| d0. pic : pose du lieu central (sanctuary place) | 42 | 1366 | 5142 | 13238 | 13238 | 11.51 | `commande : sanctuary place` | 11.51 | `commande : sanctuary place` | 0 | 2.28 | 14.29 | 46.64 | 298 |
| b. lieu central : 20 joueurs | 602 | 126 | 215 | 316 | 941 | 0.82 | `tick de SanctuaryNpc (vanilla compris)` | 0.82 | `tick de SanctuaryNpc (vanilla compris)` | 0 | 0.38 | 1.22 | 15.44 | 67.26 |
| d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues) | 800 | 1502 | 4701 | 8863 | 91196 | 86.85 | `autres écouteurs de partie` (dans `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)`) | 86.85 | `autres écouteurs de partie` | 6 | 2.85 | 92.61 | 184 | 710 |
| c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers) | 1202 | 1365 | 2483 | 3601 | 11138 | 9.94 | `Familiars.tick` (dans `RunManager.tick (hors écouteurs)`) | 9.94 | `Familiars.tick` | 5 | 2.40 | 22.79 | 479 | 942 |
| d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts) | 226 | 1989 | 2774 | 3148 | 21899 | 10.14 | `NetServer (écouteur de partie)` (dans `commande : partie (créer, rejoindre, lancer, arrêter)`) | 10.14 | `NetServer (écouteur de partie)` | 10 | 6.14 | 121 | 186 | 11499 |
| cimes d1. pic : création de 5 parties à la suite dans les Cimes (génération, pose, entrée, premières vagues) | 1684 | 658 | 3124 | 3748 | 16383 | 16.23 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 9.86 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 2 | 1.55 | 17.97 | 199 | 738 |
| cimes c. charge : 5 parties x 4 joueurs dans les Cimes (ennemis, vagues, pièges, boss, familiers) | 1202 | 1923 | 2882 | 3734 | 5186 | 4.34 | `EnemyCombatGoal.tick` (dans `tick des ennemis du mod (EnemyEntity, vanilla compris)`) | 1.43 | `QuestService.onKill` | 1 | 3.23 | 52.37 | 983 | 1575 |
| cimes d2. pic : fin et nettoyage des 5 parties dans les Cimes (3 victoires, 2 arrêts) | 608 | 2175 | 2827 | 3044 | 18479 | 10.91 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 3.75 | `butin, coffres, économie (écouteurs de partie)` | 3 | 4.13 | 123 | 267 | 4213 |
| d3. pic : salle de brume (MistHallBuilder.build) | 402 | 173 | 191 | 3076 | 3179 | 3.07 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 3.07 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 1 | 1.31 | 139 | 56.88 | 3419 |
| d4. pic : reconstruction du lieu central (sanctuary rebuild) | 62 | 82.27 | 70.50 | 2764 | 2764 | 2.44 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 2.44 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 0 | 0.23 | 3.08 | 19.03 | 67.03 |
| e. fuite : 30 cycles création → fin (4 joueurs) | 8303 | 434 | 2603 | 3084 | 13077 | 13.04 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 5.19 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 7 | 0.83 | 104 | 115 | 931 |

## a. repos : 20 joueurs, aucune partie

- avant : entités 20 (mod 0), chunks chargés 1833, chunks forcés ou tenus 1, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 1833, tickets forcés 1
- après : entités 20 (mod 0), chunks chargés 1833, chunks forcés ou tenus 1, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.76 | 1.00 | 2.10 | 29.90 |
| BUILD | 0.84 | 1.20 | 2.20 | 30.90 |
| CLEANUP | 0.09 | 0.20 | 0.30 | 2.10 |
| COMBAT | 0.30 | 0.40 | 1.00 | 10.20 |
| MARKERS | 0.52 | 0.80 | 2.90 | 17.60 |
| SKILLS | 0.22 | 0.30 | 0.50 | 10.70 |
| QUESTS | 0.34 | 0.50 | 3.20 | 11.70 |
| MIST | 0.93 | 1.00 | 8.40 | 134 |
| OTHER | 0.74 | 1.10 | 3.40 | 24.50 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `MistTravel.tick` (MIST) | 602 | 0.56 | 0.93 | 134 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 602 | 0.51 | 0.84 | 30.90 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.46 | 0.76 | 29.90 |
| `SpellLab.tick` (OTHER) | 602 | 0.24 | 0.39 | 13.10 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.22 | 0.36 | 13.10 |
| `QuestService.tick` (QUESTS) | 602 | 0.21 | 0.34 | 11.70 |
| `ContentService.tick` (OTHER) | 602 | 0.21 | 0.34 | 11.40 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.18 | 0.30 | 10.20 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.13 | 0.22 | 10.70 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.09 | 0.16 | 6.10 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.05 | 0.09 | 2.10 |

## d0. pic : pose du lieu central (sanctuary place)

- avant : entités 21 (mod 1), chunks chargés 2733, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 2792, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2733, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.58 | 1.10 | 1.20 | 1.20 |
| BUILD | 789 | 3892 | 9936 | 9936 |
| CLEANUP | 0.05 | 0.20 | 0.20 | 0.20 |
| COMBAT | 0.49 | 0.90 | 5.50 | 5.50 |
| MARKERS | 0.77 | 1.50 | 10.70 | 10.70 |
| SKILLS | 0.28 | 0.60 | 2.20 | 2.20 |
| QUESTS | 0.19 | 0.40 | 0.50 | 0.50 |
| SANCTUARY | 299 | 594 | 1419 | 1419 |
| MIST | 0.57 | 1.40 | 1.60 | 1.60 |
| OTHER | 0.57 | 1.40 | 1.90 | 1.90 |
| COMMAND | 274 | 0.00 | 11509 | 11509 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 42 | 33.15 | 789 | 9936 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 78 | 12.44 | 160 | 976 |
| `commande : sanctuary place` (COMMAND) | 1 | 11.51 | 11509 | 11509 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 45 | 0.03 | 0.58 | 6.20 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 42 | 0.02 | 0.58 | 1.20 |
| `MistTravel.tick` (MIST) | 42 | 0.02 | 0.57 | 1.60 |
| `CombatTracker.tickLeftovers` (COMBAT) | 42 | 0.02 | 0.38 | 0.90 |
| `SpellLab.tick` (OTHER) | 42 | 0.01 | 0.34 | 1.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 42 | 0.01 | 0.24 | 0.60 |
| `ContentService.tick` (OTHER) | 42 | 0.01 | 0.23 | 0.80 |
| `QuestService.tick` (QUESTS) | 42 | 0.01 | 0.19 | 0.50 |
| `TrapPreviews.tick` (MARKERS) | 42 | 0.01 | 0.15 | 1.30 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.00 | 1.53 | 2.70 |
| `InstanceCleaner.tick` (CLEANUP) | 42 | 0.00 | 0.05 | 0.20 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.53 | 1.10 |

## b. lieu central : 20 joueurs

- avant : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 2562, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.41 | 0.50 | 0.80 | 4.20 |
| BUILD | 0.36 | 0.50 | 0.70 | 6.30 |
| CLEANUP | 0.04 | 0.10 | 0.10 | 3.50 |
| COMBAT | 0.17 | 0.30 | 0.30 | 3.10 |
| MARKERS | 0.32 | 0.40 | 0.70 | 24.80 |
| SKILLS | 0.13 | 0.20 | 0.30 | 0.70 |
| QUESTS | 0.12 | 0.20 | 0.30 | 3.40 |
| SANCTUARY | 124 | 213 | 313 | 939 |
| MIST | 0.40 | 0.70 | 0.90 | 9.90 |
| OTHER | 0.35 | 0.50 | 1.70 | 3.50 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1806 | 74.56 | 41.29 | 819 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.25 | 0.41 | 4.20 |
| `MistTravel.tick` (MIST) | 602 | 0.24 | 0.40 | 9.90 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 602 | 0.22 | 0.36 | 6.30 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.15 | 0.25 | 24.70 |
| `SpellLab.tick` (OTHER) | 602 | 0.11 | 0.19 | 1.70 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.10 | 0.17 | 3.10 |
| `ContentService.tick` (OTHER) | 602 | 0.10 | 0.16 | 3.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.08 | 0.13 | 0.70 |
| `QuestService.tick` (QUESTS) | 602 | 0.07 | 0.12 | 3.40 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.05 | 0.08 | 2.90 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.03 | 0.04 | 3.50 |

## d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues)

- avant : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 8294, tickets forcés 17
- après : entités 227 (mod 201), chunks chargés 8294, chunks forcés ou tenus 164, niveaux 3, emplacements 8

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 36.13 | 17.60 | 57.00 | 15900 |
| BUILD | 499 | 3050 | 3601 | 14109 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.30 |
| COMBAT | 42.79 | 56.30 | 832 | 10978 |
| ENEMY_AI | 328 | 2389 | 3961 | 15977 |
| ENEMY_GOAL | 61.77 | 296 | 2076 | 3258 |
| MARKERS | 68.19 | 127 | 486 | 13614 |
| FAMILIAR | 189 | 588 | 963 | 29441 |
| SKILLS | 16.76 | 22.50 | 44.00 | 4912 |
| QUESTS | 3.23 | 0.70 | 2.50 | 1804 |
| SANCTUARY | 130 | 228 | 348 | 7087 |
| MIST | 0.76 | 2.30 | 3.70 | 11.30 |
| NET | 40.80 | 52.90 | 92.20 | 23151 |
| LOOT | 6.38 | 3.30 | 23.00 | 3771 |
| OTHER | 54.30 | 2.50 | 16.50 | 42394 |
| COMMAND | 23.79 | 0.00 | 0.00 | 19033 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 800 | 398 | 497 | 86848 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 6680 | 246 | 36.89 | 12487 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 2400 | 104 | 43.43 | 6704 |
| `Familiars.tick` (FAMILIAR) | 927 | 82.52 | 89.02 | 27807 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 1854 | 68.70 | 37.05 | 3865 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 4801 | 49.50 | 10.31 | 3155 |
| `autres écouteurs de partie` (OTHER) | 2024 | 42.85 | 21.17 | 42347 |
| `MarkerService (écouteur de partie)` (MARKERS) | 1012 | 36.96 | 36.52 | 13357 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 1012 | 30.92 | 30.55 | 11037 |
| `NetServer (écouteur de partie)` (NET) | 1012 | 23.21 | 22.93 | 4090 |
| `démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)` (RUNS) | 20 | 22.11 | 1105 | 14259 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 19.03 | 3807 | 23693 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 4153 | 17.87 | 4.30 | 3673 |
| `tick de TrapCoreEntity` (MARKERS) | 10996 | 16.43 | 1.49 | 193 |
| `SkillService (écouteur de partie)` (SKILLS) | 1012 | 12.42 | 12.28 | 27813 |
| `HudSender (écouteur de partie)` (NET) | 1012 | 9.43 | 9.32 | 542 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 800 | 6.79 | 8.49 | 40879 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 4048 | 5.11 | 1.26 | 2021 |
| `CombatEvents (événements)` (COMBAT) | 5582 | 3.04 | 0.54 | 55.80 |
| `QuestService (écouteur de partie)` (QUESTS) | 1012 | 2.43 | 2.40 | 1803 |
| `RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)` (BUILD) | 5 | 1.34 | 269 | 420 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 1537 | 1.08 | 0.70 | 20.20 |
| `SkillEvents (événements)` (SKILLS) | 582 | 0.78 | 1.34 | 24.50 |
| `MistTravel.tick` (MIST) | 800 | 0.54 | 0.68 | 11.30 |
| `SpellLab.tick` (OTHER) | 800 | 0.32 | 0.41 | 12.30 |
| `CombatTracker.tickLeftovers` (COMBAT) | 800 | 0.29 | 0.37 | 5.00 |
| `ContentService.tick` (OTHER) | 800 | 0.27 | 0.34 | 17.10 |
| `RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)` (BUILD) | 5 | 0.23 | 46.96 | 75.80 |
| `SkillEvents (tick serveur)` (SKILLS) | 800 | 0.21 | 0.26 | 2.20 |
| `QuestService.tick` (QUESTS) | 800 | 0.16 | 0.20 | 14.60 |
| `TrapPreviews.tick` (MARKERS) | 800 | 0.11 | 0.14 | 2.10 |
| `MistTravel (événements)` (MIST) | 47 | 0.07 | 1.40 | 5.00 |
| `InstanceCleaner.tick` (CLEANUP) | 800 | 0.04 | 0.05 | 0.30 |

## c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers)

- avant : entités 226 (mod 200), chunks chargés 8294, chunks forcés ou tenus 164, niveaux 3, emplacements 8
- pendant (maximum) : chunks chargés 8776, tickets forcés 17
- après : entités 237 (mod 204), chunks chargés 8776, chunks forcés ou tenus 164, niveaux 3, emplacements 8
- en fin de charge : 79 ennemis du mod, 10 familiers, 56 noyaux de pièges, 5 boss (5 en phase 2), 11 salles libérées en tout, 231 entités dans le niveau

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 6.72 | 14.00 | 20.80 | 131 |
| BUILD | 0.91 | 1.90 | 2.50 | 17.30 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.30 |
| COMBAT | 35.52 | 42.80 | 790 | 3633 |
| ENEMY_AI | 911 | 1558 | 1927 | 6885 |
| ENEMY_GOAL | 125 | 614 | 1210 | 2616 |
| MARKERS | 43.33 | 82.60 | 127 | 1034 |
| FAMILIAR | 171 | 373 | 578 | 7635 |
| SKILLS | 8.92 | 23.80 | 41.30 | 218 |
| QUESTS | 3.66 | 0.90 | 46.80 | 1337 |
| SANCTUARY | 40.14 | 86.10 | 140 | 437 |
| MIST | 0.87 | 2.20 | 3.50 | 10.90 |
| NET | 10.39 | 25.00 | 42.10 | 268 |
| LOOT | 6.03 | 3.40 | 39.50 | 1612 |
| OTHER | 1.06 | 2.10 | 5.00 | 36.50 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 99715 | 1011 | 10.14 | 5297 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 67066 | 151 | 2.25 | 2539 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 12020 | 116 | 9.62 | 275 |
| `Familiars.tick` (FAMILIAR) | 6010 | 89.92 | 14.96 | 9788 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 82923 | 82.79 | 1.00 | 322 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 3606 | 48.23 | 13.37 | 399 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 6056 | 35.19 | 5.81 | 3632 |
| `tick de TrapCoreEntity` (MARKERS) | 67312 | 27.83 | 0.41 | 39.00 |
| `MarkerService (écouteur de partie)` (MARKERS) | 6056 | 21.58 | 3.56 | 1013 |
| `HudSender (écouteur de partie)` (NET) | 6056 | 12.27 | 2.03 | 214 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 1202 | 7.99 | 6.65 | 9936 |
| `CombatEvents (événements)` (COMBAT) | 51365 | 7.11 | 0.14 | 57.80 |
| `SkillService (écouteur de partie)` (SKILLS) | 6056 | 6.46 | 1.07 | 9789 |
| `GearEvents (événements)` (LOOT) | 168 | 5.60 | 33.32 | 1610 |
| `SkillEvents (événements)` (SKILLS) | 6659 | 4.02 | 0.60 | 143 |
| `QuestService.onKill` (QUESTS) | 168 | 4.00 | 23.80 | 1336 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 7819 | 2.52 | 0.32 | 32.20 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 24224 | 1.65 | 0.07 | 31.20 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 1202 | 1.09 | 0.91 | 17.30 |
| `MistTravel.tick` (MIST) | 1202 | 0.71 | 0.59 | 10.90 |
| `autres écouteurs de partie` (OTHER) | 12112 | 0.58 | 0.05 | 10.00 |
| `CombatTracker.tickLeftovers` (COMBAT) | 1202 | 0.39 | 0.32 | 12.40 |
| `SpellLab.tick` (OTHER) | 1202 | 0.38 | 0.32 | 5.70 |
| `MistTravel (événements)` (MIST) | 670 | 0.34 | 0.50 | 5.10 |
| `ContentService.tick` (OTHER) | 1202 | 0.32 | 0.27 | 35.50 |
| `SkillEvents (tick serveur)` (SKILLS) | 1202 | 0.24 | 0.20 | 2.00 |
| `QuestService (écouteur de partie)` (QUESTS) | 6056 | 0.23 | 0.04 | 0.50 |
| `NetServer (écouteur de partie)` (NET) | 6056 | 0.23 | 0.04 | 40.70 |
| `QuestService.tick` (QUESTS) | 1202 | 0.17 | 0.14 | 3.10 |
| `TrapPreviews.tick` (MARKERS) | 1202 | 0.13 | 0.11 | 2.30 |
| `RunEvents (événements)` (RUNS) | 168 | 0.09 | 0.52 | 5.80 |
| `InstanceCleaner.tick` (CLEANUP) | 1202 | 0.06 | 0.05 | 0.30 |

## d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts)

- avant : entités 265 (mod 220), chunks chargés 8776, chunks forcés ou tenus 164, niveaux 3, emplacements 8
- pendant (maximum) : chunks chargés 8776, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 22.45 | 0.80 | 5.80 | 4985 |
| BUILD | 1854 | 2716 | 2868 | 4156 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.20 |
| COMBAT | 4.83 | 1.00 | 4.50 | 977 |
| ENEMY_AI | 3.35 | 0.00 | 0.00 | 738 |
| ENEMY_GOAL | 0.61 | 0.00 | 0.00 | 138 |
| MARKERS | 1.67 | 1.10 | 5.30 | 256 |
| FAMILIAR | 0.23 | 0.00 | 0.00 | 51.30 |
| SKILLS | 3.40 | 0.70 | 1.70 | 711 |
| QUESTS | 1.48 | 0.50 | 4.00 | 273 |
| SANCTUARY | 44.21 | 88.50 | 316 | 365 |
| MIST | 0.67 | 1.50 | 6.90 | 8.80 |
| NET | 19.30 | 0.00 | 0.00 | 4361 |
| LOOT | 17.56 | 0.00 | 0.00 | 3969 |
| OTHER | 1.22 | 1.60 | 8.50 | 114 |
| COMMAND | 13.44 | 0.00 | 0.00 | 3038 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 226 | 419 | 1854 | 4156 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 678 | 9.99 | 14.74 | 328 |
| `fin de partie : restauration et récompenses d'un joueur (RunApplier.finish)` (RUNS) | 20 | 4.98 | 249 | 1163 |
| `NetServer (écouteur de partie)` (NET) | 45 | 4.35 | 96.59 | 2562 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 180 | 3.97 | 22.05 | 1885 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 3.04 | 608 | 10142 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 45 | 0.97 | 21.62 | 235 |
| `SkillService (écouteur de partie)` (SKILLS) | 45 | 0.71 | 15.77 | 147 |
| `QuestService (écouteur de partie)` (QUESTS) | 45 | 0.27 | 6.07 | 124 |
| `MarkerService (écouteur de partie)` (MARKERS) | 45 | 0.23 | 5.13 | 76.30 |
| `MistTravel.tick` (MIST) | 226 | 0.15 | 0.67 | 8.80 |
| `CombatTracker.tickLeftovers` (COMBAT) | 226 | 0.11 | 0.51 | 16.60 |
| `autres écouteurs de partie` (OTHER) | 90 | 0.11 | 1.26 | 15.50 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 226 | 0.09 | 0.40 | 4.10 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 226 | 0.09 | 0.39 | 6.20 |
| `SpellLab.tick` (OTHER) | 226 | 0.09 | 0.39 | 5.20 |
| `ContentService.tick` (OTHER) | 226 | 0.07 | 0.33 | 4.50 |
| `QuestService.tick` (QUESTS) | 226 | 0.06 | 0.27 | 4.40 |
| `SkillEvents (tick serveur)` (SKILLS) | 226 | 0.06 | 0.25 | 1.80 |
| `TrapPreviews.tick` (MARKERS) | 226 | 0.03 | 0.14 | 1.80 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 17 | 0.02 | 1.21 | 3.30 |
| `HudSender (écouteur de partie)` (NET) | 45 | 0.01 | 0.32 | 3.20 |
| `InstanceCleaner.tick` (CLEANUP) | 226 | 0.01 | 0.05 | 0.20 |

## cimes d1. pic : création de 5 parties à la suite dans les Cimes (génération, pose, entrée, premières vagues)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 11604, tickets forcés 17
- après : entités 262 (mod 242), chunks chargés 11544, chunks forcés ou tenus 374, niveaux 3, emplacements 8

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 6.42 | 5.90 | 9.30 | 2815 |
| BUILD | 449 | 3013 | 3046 | 16227 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.90 |
| COMBAT | 6.63 | 17.70 | 182 | 1251 |
| ENEMY_AI | 103 | 1218 | 2238 | 2608 |
| ENEMY_GOAL | 20.45 | 88.70 | 590 | 2615 |
| MARKERS | 11.35 | 53.50 | 124 | 2013 |
| FAMILIAR | 15.87 | 126 | 343 | 1130 |
| SKILLS | 2.68 | 4.00 | 12.60 | 1232 |
| QUESTS | 0.47 | 0.50 | 1.00 | 153 |
| SANCTUARY | 30.95 | 57.80 | 90.50 | 285 |
| MIST | 0.39 | 1.10 | 1.90 | 11.80 |
| NET | 6.29 | 7.00 | 20.80 | 8763 |
| LOOT | 0.67 | 1.50 | 3.40 | 264 |
| OTHER | 1.98 | 8.50 | 16.40 | 458 |
| COMMAND | 0.89 | 0.00 | 0.00 | 1501 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 1684 | 756 | 449 | 16227 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 13918 | 170 | 12.20 | 2579 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 5052 | 52.13 | 10.32 | 263 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 12005 | 34.83 | 2.90 | 2555 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 1360 | 17.01 | 12.51 | 114 |
| `MarkerService (écouteur de partie)` (MARKERS) | 765 | 15.62 | 20.42 | 1990 |
| `Familiars.tick` (FAMILIAR) | 680 | 9.83 | 14.46 | 573 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 765 | 9.62 | 12.57 | 1258 |
| `NetServer (écouteur de partie)` (NET) | 765 | 8.80 | 11.50 | 572 |
| `démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)` (RUNS) | 20 | 8.62 | 431 | 1484 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 6712 | 5.52 | 0.82 | 67.90 |
| `SkillService (écouteur de partie)` (SKILLS) | 765 | 3.99 | 5.22 | 816 |
| `tick de TrapCoreEntity` (MARKERS) | 2577 | 2.82 | 1.10 | 16.90 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 1684 | 2.19 | 1.30 | 3879 |
| `HudSender (écouteur de partie)` (NET) | 765 | 1.80 | 2.35 | 85.70 |
| `autres écouteurs de partie` (OTHER) | 1530 | 1.66 | 1.09 | 404 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 1.50 | 300 | 3211 |
| `CombatEvents (événements)` (COMBAT) | 8379 | 1.21 | 0.14 | 5.60 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 3060 | 1.13 | 0.37 | 146 |
| `tick des autres entités du mod` (OTHER) | 1058 | 1.01 | 0.95 | 32.20 |
| `RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)` (BUILD) | 5 | 0.63 | 126 | 189 |
| `MistTravel.tick` (MIST) | 1684 | 0.62 | 0.37 | 6.60 |
| `QuestService (écouteur de partie)` (QUESTS) | 765 | 0.57 | 0.74 | 152 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 2290 | 0.55 | 0.24 | 5.50 |
| `SpellLab.tick` (OTHER) | 1684 | 0.38 | 0.22 | 8.20 |
| `CombatTracker.tickLeftovers` (COMBAT) | 1684 | 0.35 | 0.21 | 4.50 |
| `ContentService.tick` (OTHER) | 1684 | 0.29 | 0.17 | 19.30 |
| `SkillEvents (événements)` (SKILLS) | 756 | 0.29 | 0.38 | 12.60 |
| `SkillEvents (tick serveur)` (SKILLS) | 1684 | 0.24 | 0.14 | 1.70 |
| `QuestService.tick` (QUESTS) | 1684 | 0.22 | 0.13 | 4.10 |
| `RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)` (BUILD) | 5 | 0.16 | 32.72 | 53.90 |
| `TrapPreviews.tick` (MARKERS) | 1684 | 0.14 | 0.08 | 2.00 |
| `InstanceCleaner.tick` (CLEANUP) | 1684 | 0.08 | 0.05 | 0.90 |
| `MistTravel (événements)` (MIST) | 50 | 0.04 | 0.77 | 11.20 |

## cimes c. charge : 5 parties x 4 joueurs dans les Cimes (ennemis, vagues, pièges, boss, familiers)

- avant : entités 264 (mod 244), chunks chargés 11544, chunks forcés ou tenus 374, niveaux 3, emplacements 8
- pendant (maximum) : chunks chargés 12056, tickets forcés 17
- après : entités 356 (mod 306), chunks chargés 12052, chunks forcés ou tenus 374, niveaux 3, emplacements 8
- en fin de charge : 214 ennemis du mod, 10 familiers, 19 noyaux de pièges, 5 boss (5 en phase 2), 6 salles libérées en tout, 350 entités dans le niveau

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 4.86 | 7.80 | 9.80 | 20.90 |
| BUILD | 4.45 | 1.30 | 102 | 999 |
| CLEANUP | 0.06 | 0.10 | 0.20 | 0.40 |
| COMBAT | 24.63 | 27.90 | 451 | 729 |
| ENEMY_AI | 1553 | 2345 | 2942 | 4013 |
| ENEMY_GOAL | 123 | 314 | 486 | 1566 |
| MARKERS | 37.01 | 65.80 | 235 | 479 |
| FAMILIAR | 121 | 215 | 288 | 925 |
| SKILLS | 4.75 | 10.60 | 14.50 | 121 |
| QUESTS | 1.59 | 0.80 | 18.60 | 857 |
| SANCTUARY | 29.29 | 47.40 | 66.20 | 244 |
| MIST | 0.55 | 1.30 | 1.90 | 36.90 |
| NET | 5.52 | 11.70 | 15.70 | 56.20 |
| LOOT | 2.90 | 2.70 | 7.50 | 374 |
| OTHER | 10.96 | 21.70 | 24.70 | 34.40 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 229457 | 1835 | 8.00 | 4338 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 120961 | 152 | 1.26 | 4304 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 12020 | 98.29 | 8.18 | 159 |
| `Familiars.tick` (FAMILIAR) | 6010 | 47.31 | 7.87 | 1365 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 3606 | 35.25 | 9.77 | 205 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 61044 | 32.25 | 0.53 | 47.50 |
| `MarkerService (écouteur de partie)` (MARKERS) | 6053 | 28.62 | 4.73 | 445 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 6053 | 21.56 | 3.56 | 724 |
| `tick de TrapCoreEntity` (MARKERS) | 22838 | 14.39 | 0.63 | 28.70 |
| `tick des autres entités du mod` (OTHER) | 7028 | 12.17 | 1.73 | 22.40 |
| `CombatEvents (événements)` (COMBAT) | 76013 | 7.70 | 0.10 | 38.20 |
| `HudSender (écouteur de partie)` (NET) | 6053 | 6.46 | 1.07 | 53.80 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 1202 | 5.79 | 4.82 | 1435 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 1202 | 5.35 | 4.45 | 999 |
| `SkillService (écouteur de partie)` (SKILLS) | 6053 | 3.35 | 0.55 | 1366 |
| `SkillEvents (événements)` (SKILLS) | 7312 | 2.15 | 0.29 | 105 |
| `GearEvents (événements)` (LOOT) | 166 | 1.97 | 11.88 | 371 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 24212 | 1.51 | 0.06 | 5.00 |
| `QuestService.onKill` (QUESTS) | 166 | 1.50 | 9.05 | 856 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 5783 | 1.34 | 0.23 | 54.40 |
| `autres écouteurs de partie` (OTHER) | 12106 | 0.47 | 0.04 | 3.40 |
| `MistTravel.tick` (MIST) | 1202 | 0.41 | 0.34 | 36.90 |
| `SpellLab.tick` (OTHER) | 1202 | 0.34 | 0.29 | 1.50 |
| `CombatTracker.tickLeftovers` (COMBAT) | 1202 | 0.33 | 0.28 | 13.90 |
| `MistTravel (événements)` (MIST) | 916 | 0.25 | 0.28 | 1.00 |
| `QuestService (écouteur de partie)` (QUESTS) | 6053 | 0.25 | 0.04 | 10.00 |
| `SkillEvents (tick serveur)` (SKILLS) | 1202 | 0.21 | 0.17 | 0.70 |
| `ContentService.tick` (OTHER) | 1202 | 0.20 | 0.16 | 4.60 |
| `NetServer (écouteur de partie)` (NET) | 6053 | 0.18 | 0.03 | 0.30 |
| `QuestService.tick` (QUESTS) | 1202 | 0.16 | 0.13 | 19.70 |
| `TrapPreviews.tick` (MARKERS) | 1202 | 0.14 | 0.12 | 0.50 |
| `InstanceCleaner.tick` (CLEANUP) | 1202 | 0.07 | 0.06 | 0.40 |
| `RunEvents (événements)` (RUNS) | 166 | 0.06 | 0.34 | 1.80 |

## cimes d2. pic : fin et nettoyage des 5 parties dans les Cimes (3 victoires, 2 arrêts)

- avant : entités 378 (mod 328), chunks chargés 12052, chunks forcés ou tenus 374, niveaux 3, emplacements 8
- pendant (maximum) : chunks chargés 11965, tickets forcés 17
- après : entités 27 (mod 3), chunks chargés 6053, chunks forcés ou tenus 118, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 6.23 | 0.50 | 0.80 | 3646 |
| BUILD | 2113 | 2783 | 2999 | 10914 |
| CLEANUP | 0.02 | 0.10 | 0.10 | 0.10 |
| COMBAT | 2.28 | 0.80 | 1.00 | 1206 |
| ENEMY_AI | 3.70 | 0.00 | 0.00 | 2247 |
| ENEMY_GOAL | 0.09 | 0.00 | 0.00 | 57.40 |
| MARKERS | 0.63 | 0.50 | 0.70 | 270 |
| FAMILIAR | 0.19 | 0.00 | 0.00 | 117 |
| SKILLS | 0.62 | 0.40 | 0.70 | 274 |
| QUESTS | 2.58 | 0.20 | 1.40 | 1499 |
| SANCTUARY | 33.53 | 58.10 | 85.20 | 195 |
| MIST | 0.16 | 0.40 | 0.80 | 1.00 |
| NET | 2.42 | 0.00 | 0.00 | 1469 |
| LOOT | 5.91 | 0.00 | 0.00 | 3592 |
| OTHER | 0.80 | 0.80 | 1.20 | 271 |
| COMMAND | 2.85 | 0.00 | 0.00 | 1732 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 608 | 1285 | 2113 | 10914 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1824 | 20.33 | 11.15 | 178 |
| `fin de partie : restauration et récompenses d'un joueur (RunApplier.finish)` (RUNS) | 20 | 3.64 | 182 | 732 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 180 | 3.59 | 19.96 | 1652 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 1.73 | 346 | 3750 |
| `QuestService (écouteur de partie)` (QUESTS) | 45 | 1.50 | 33.30 | 701 |
| `NetServer (écouteur de partie)` (NET) | 45 | 1.46 | 32.42 | 228 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 45 | 1.20 | 26.62 | 302 |
| `SkillService (écouteur de partie)` (SKILLS) | 45 | 0.27 | 6.06 | 26.40 |
| `MarkerService (écouteur de partie)` (MARKERS) | 45 | 0.24 | 5.29 | 98.10 |
| `CombatTracker.tickLeftovers` (COMBAT) | 608 | 0.18 | 0.29 | 2.00 |
| `autres écouteurs de partie` (OTHER) | 90 | 0.17 | 1.94 | 50.10 |
| `SpellLab.tick` (OTHER) | 608 | 0.16 | 0.26 | 1.20 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 608 | 0.15 | 0.25 | 4.50 |
| `SkillEvents (tick serveur)` (SKILLS) | 608 | 0.10 | 0.17 | 1.00 |
| `MistTravel.tick` (MIST) | 608 | 0.10 | 0.16 | 1.00 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 613 | 0.09 | 0.15 | 1.00 |
| `QuestService.tick` (QUESTS) | 608 | 0.07 | 0.12 | 16.50 |
| `ContentService.tick` (OTHER) | 608 | 0.06 | 0.09 | 0.50 |
| `TrapPreviews.tick` (MARKERS) | 608 | 0.02 | 0.04 | 0.20 |
| `InstanceCleaner.tick` (CLEANUP) | 608 | 0.01 | 0.02 | 0.10 |
| `HudSender (écouteur de partie)` (NET) | 45 | 0.01 | 0.23 | 0.90 |
| `CombatEvents (événements)` (COMBAT) | 5 | 0.00 | 0.30 | 0.70 |
| `SkillEvents (événements)` (SKILLS) | 5 | 0.00 | 0.20 | 0.40 |

## d3. pic : salle de brume (MistHallBuilder.build)

- avant : entités 27 (mod 3), chunks chargés 6051, chunks forcés ou tenus 114, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 6051, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.14 | 0.40 | 0.50 | 0.80 |
| BUILD | 145 | 77.20 | 3012 | 3069 |
| CLEANUP | 0.02 | 0.10 | 0.10 | 0.10 |
| COMBAT | 0.13 | 0.40 | 0.70 | 0.90 |
| MARKERS | 0.12 | 0.30 | 0.60 | 0.90 |
| SKILLS | 0.10 | 0.30 | 0.60 | 0.70 |
| QUESTS | 0.06 | 0.10 | 0.30 | 1.80 |
| SANCTUARY | 25.82 | 47.80 | 78.70 | 121 |
| MIST | 0.12 | 0.40 | 0.70 | 1.00 |
| OTHER | 0.20 | 0.50 | 0.90 | 1.70 |
| COMMAND | 0.70 | 0.00 | 0.00 | 282 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 402 | 58.43 | 145 | 3069 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1206 | 10.36 | 8.59 | 84.40 |
| `MistHallBuilder.build` (COMMAND) | 1 | 0.28 | 282 | 282 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 402 | 0.05 | 0.14 | 0.80 |
| `SpellLab.tick` (OTHER) | 402 | 0.05 | 0.13 | 1.20 |
| `CombatTracker.tickLeftovers` (COMBAT) | 402 | 0.05 | 0.13 | 0.90 |
| `MistTravel.tick` (MIST) | 402 | 0.05 | 0.12 | 1.00 |
| `SkillEvents (tick serveur)` (SKILLS) | 402 | 0.04 | 0.10 | 0.70 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 402 | 0.04 | 0.09 | 0.80 |
| `ContentService.tick` (OTHER) | 402 | 0.03 | 0.06 | 0.50 |
| `QuestService.tick` (QUESTS) | 402 | 0.02 | 0.06 | 1.80 |
| `TrapPreviews.tick` (MARKERS) | 402 | 0.01 | 0.03 | 0.20 |
| `InstanceCleaner.tick` (CLEANUP) | 402 | 0.01 | 0.02 | 0.10 |

## d4. pic : reconstruction du lieu central (sanctuary rebuild)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 2531, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.13 | 0.20 | 0.30 | 0.30 |
| BUILD | 39.63 | 4.50 | 2434 | 2434 |
| CLEANUP | 0.01 | 0.10 | 0.10 | 0.10 |
| COMBAT | 0.40 | 0.40 | 15.10 | 15.10 |
| MARKERS | 0.12 | 0.20 | 1.30 | 1.30 |
| SKILLS | 0.15 | 0.20 | 2.40 | 2.40 |
| QUESTS | 0.06 | 0.10 | 1.10 | 1.10 |
| SANCTUARY | 36.05 | 49.40 | 133 | 133 |
| MIST | 0.11 | 0.20 | 0.20 | 0.20 |
| OTHER | 0.65 | 0.30 | 27.80 | 27.80 |
| COMMAND | 4.95 | 0.00 | 307 | 307 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 62 | 2.46 | 39.63 | 2436 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 186 | 2.25 | 12.09 | 102 |
| `commande : sanctuary rebuild` (COMMAND) | 1 | 0.31 | 307 | 307 |
| `SpellLab.tick` (OTHER) | 62 | 0.04 | 0.58 | 27.70 |
| `CombatTracker.tickLeftovers` (COMBAT) | 62 | 0.02 | 0.38 | 15.10 |
| `SkillEvents (tick serveur)` (SKILLS) | 62 | 0.01 | 0.14 | 2.40 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 62 | 0.01 | 0.13 | 0.30 |
| `MistTravel.tick` (MIST) | 62 | 0.01 | 0.11 | 0.20 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 65 | 0.01 | 0.10 | 1.10 |
| `ContentService.tick` (OTHER) | 62 | 0.00 | 0.07 | 0.10 |
| `QuestService.tick` (QUESTS) | 62 | 0.00 | 0.06 | 1.10 |
| `TrapPreviews.tick` (MARKERS) | 62 | 0.00 | 0.02 | 0.10 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.00 | 0.33 | 0.90 |
| `InstanceCleaner.tick` (CLEANUP) | 62 | 0.00 | 0.01 | 0.10 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.10 | 0.30 |

## e. fuite : 30 cycles création → fin (4 joueurs)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 3888, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- bilan : entités, tickets forcés, niveaux et emplacements revenus au départ ; chunks chargés 2531 → 2531 (déchargement laissé à Minecraft)
- tables internes : aucune table n'a grandi

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 6.11 | 1.60 | 46.00 | 1106 |
| BUILD | 370 | 2521 | 3025 | 13045 |
| CLEANUP | 0.02 | 0.10 | 0.10 | 0.20 |
| COMBAT | 2.86 | 2.00 | 68.70 | 665 |
| ENEMY_AI | 8.64 | 48.40 | 70.60 | 372 |
| ENEMY_GOAL | 3.01 | 0.30 | 32.00 | 1384 |
| MARKERS | 3.97 | 8.80 | 26.70 | 1003 |
| FAMILIAR | 6.53 | 25.00 | 86.30 | 948 |
| SKILLS | 1.73 | 0.70 | 5.70 | 618 |
| QUESTS | 0.26 | 0.20 | 1.50 | 106 |
| SANCTUARY | 23.03 | 37.20 | 68.70 | 184 |
| MIST | 0.12 | 0.20 | 0.70 | 1.10 |
| NET | 3.82 | 1.00 | 10.20 | 1236 |
| LOOT | 1.70 | 0.40 | 1.80 | 985 |
| OTHER | 0.43 | 0.40 | 3.80 | 78.60 |
| COMMAND | 2.29 | 0.00 | 0.00 | 1224 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 8303 | 3068 | 370 | 13045 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 24909 | 191 | 7.68 | 163 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 9474 | 68.37 | 7.22 | 853 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 3840 | 31.40 | 8.18 | 112 |
| `NetServer (écouteur de partie)` (NET) | 2640 | 29.22 | 11.07 | 359 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 5969 | 25.00 | 4.19 | 831 |
| `démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)` (RUNS) | 120 | 23.14 | 193 | 491 |
| `MarkerService (écouteur de partie)` (MARKERS) | 2640 | 23.12 | 8.76 | 996 |
| `Familiars.tick` (FAMILIAR) | 1920 | 22.79 | 11.87 | 930 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 2640 | 22.13 | 8.38 | 670 |
| `fin de partie : restauration et récompenses d'un joueur (RunApplier.finish)` (RUNS) | 120 | 21.32 | 178 | 461 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 60 | 19.04 | 317 | 3038 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 10560 | 14.15 | 1.34 | 914 |
| `SkillService (écouteur de partie)` (SKILLS) | 2640 | 13.29 | 5.03 | 930 |
| `tick de TrapCoreEntity` (MARKERS) | 24128 | 8.66 | 0.36 | 25.30 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 8303 | 6.29 | 0.76 | 934 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 5341 | 3.40 | 0.64 | 83.20 |
| `HudSender (écouteur de partie)` (NET) | 2640 | 2.45 | 0.93 | 10.50 |
| `autres écouteurs de partie` (OTHER) | 5280 | 2.32 | 0.44 | 43.90 |
| `QuestService (écouteur de partie)` (QUESTS) | 2640 | 1.69 | 0.64 | 105 |
| `RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)` (BUILD) | 30 | 1.63 | 54.33 | 79.00 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 9374 | 0.97 | 0.10 | 9.90 |
| `MistTravel.tick` (MIST) | 8303 | 0.93 | 0.11 | 1.10 |
| `RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)` (BUILD) | 30 | 0.91 | 30.19 | 61.10 |
| `CombatEvents (événements)` (COMBAT) | 9851 | 0.89 | 0.09 | 14.30 |
| `CombatTracker.tickLeftovers` (COMBAT) | 8303 | 0.76 | 0.09 | 5.60 |
| `SpellLab.tick` (OTHER) | 8303 | 0.75 | 0.09 | 1.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 8303 | 0.65 | 0.08 | 0.80 |
| `ContentService.tick` (OTHER) | 8303 | 0.50 | 0.06 | 0.60 |
| `QuestService.tick` (QUESTS) | 8303 | 0.44 | 0.05 | 4.40 |
| `SkillEvents (événements)` (SKILLS) | 1322 | 0.40 | 0.30 | 2.50 |
| `TrapPreviews.tick` (MARKERS) | 8303 | 0.21 | 0.02 | 0.30 |
| `InstanceCleaner.tick` (CLEANUP) | 8303 | 0.18 | 0.02 | 0.20 |
| `MistTravel (événements)` (MIST) | 104 | 0.04 | 0.43 | 0.90 |
