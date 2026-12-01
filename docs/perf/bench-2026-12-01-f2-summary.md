# Banc de charge : résultats bruts

Machine : Windows 11 amd64, 24 cœurs logiques, Java 21.0.10 (Java HotSpot(TM) 64-Bit Server VM), tas max 7980 Mo.

## Vue d'ensemble

| Scénario | Ticks | Mod moy. µs | Mod p95 | Mod p99 | Mod max | Plus long blocage du mod (ms) | Cause | Idem hors ticks à GC (ms) | Cause | Ticks à GC | Tick entier moy. ms | Tick entier max ms | Alloc. mod Ko/tick | Alloc. thread Ko/tick |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| a. repos : 20 joueurs, aucune partie | 602 | 5.34 | 12.50 | 28.60 | 360 | 0.23 | `MistTravel.tick` | 0.23 | `MistTravel.tick` | 3 | 0.35 | 15.25 | 0.05 | 50.02 |
| d0. pic : pose du lieu central (sanctuary place) | 42 | 1537 | 6678 | 16477 | 16477 | 15.54 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 15.54 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 0 | 2.39 | 17.67 | 48.29 | 296 |
| b. lieu central : 20 joueurs | 602 | 137 | 241 | 340 | 1551 | 1.29 | `tick de SanctuaryNpc (vanilla compris)` | 1.29 | `tick de SanctuaryNpc (vanilla compris)` | 0 | 0.39 | 1.89 | 15.53 | 67.50 |
| d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues) | 704 | 1866 | 5923 | 15239 | 59774 | 55.21 | `démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)` (dans `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)`) | 55.21 | `démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)` | 5 | 3.56 | 60.88 | 201 | 807 |
| c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers) | 1202 | 1508 | 2698 | 3634 | 9666 | 8.36 | `Familiars.tick` (dans `RunManager.tick (hors écouteurs)`) | 8.36 | `Familiars.tick` | 2 | 2.84 | 14.23 | 475 | 838 |
| d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts) | 238 | 2061 | 2820 | 2980 | 23892 | 9.44 | `commande : partie (créer, rejoindre, lancer, arrêter)` | 9.44 | `commande : partie (créer, rejoindre, lancer, arrêter)` | 1 | 3.79 | 40.73 | 178 | 1981 |
| d3. pic : salle de brume (MistHallBuilder.build) | 402 | 204 | 3049 | 3107 | 3150 | 3.09 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 3.09 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 0 | 0.45 | 5.53 | 44.83 | 158 |
| d4. pic : reconstruction du lieu central (sanctuary rebuild) | 62 | 145 | 102 | 3529 | 3529 | 3.01 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 3.01 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 0 | 0.36 | 4.02 | 17.78 | 64.50 |
| e. fuite : 30 cycles création → fin (4 joueurs) | 7949 | 480 | 2697 | 3112 | 7796 | 7.57 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 7.57 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 12 | 0.88 | 94.80 | 102 | 640 |

## a. repos : 20 joueurs, aucune partie

- avant : entités 20 (mod 0), chunks chargés 1802, chunks forcés ou tenus 1, niveaux 3, emplacements 2
- pendant (maximum) : chunks chargés 1802, tickets forcés 1
- après : entités 20 (mod 0), chunks chargés 1802, chunks forcés ou tenus 1, niveaux 3, emplacements 2

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.75 | 1.20 | 3.50 | 27.90 |
| BUILD | 0.88 | 1.50 | 4.30 | 31.90 |
| CLEANUP | 0.09 | 0.20 | 0.40 | 2.00 |
| COMBAT | 0.36 | 0.70 | 1.70 | 20.70 |
| MARKERS | 0.55 | 1.20 | 2.40 | 16.80 |
| SKILLS | 0.37 | 0.50 | 1.10 | 39.10 |
| QUESTS | 0.33 | 0.60 | 1.40 | 9.20 |
| MIST | 1.12 | 1.40 | 8.80 | 229 |
| OTHER | 0.88 | 1.60 | 7.10 | 43.90 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `MistTravel.tick` (MIST) | 602 | 0.68 | 1.12 | 229 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 602 | 0.53 | 0.88 | 31.90 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.45 | 0.75 | 27.90 |
| `ContentService.tick` (OTHER) | 602 | 0.28 | 0.47 | 42.90 |
| `SpellLab.tick` (OTHER) | 602 | 0.25 | 0.41 | 11.70 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.23 | 0.38 | 12.90 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.23 | 0.37 | 39.10 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.22 | 0.36 | 20.70 |
| `QuestService.tick` (QUESTS) | 602 | 0.20 | 0.33 | 9.20 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.10 | 0.17 | 6.90 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.05 | 0.09 | 2.00 |

## d0. pic : pose du lieu central (sanctuary place)

- avant : entités 23 (mod 3), chunks chargés 2702, chunks forcés ou tenus 17, niveaux 3, emplacements 2
- pendant (maximum) : chunks chargés 2761, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2702, chunks forcés ou tenus 17, niveaux 3, emplacements 2

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.62 | 1.60 | 1.60 | 1.60 |
| BUILD | 961 | 3511 | 15540 | 15540 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.20 |
| COMBAT | 0.44 | 1.00 | 4.70 | 4.70 |
| MARKERS | 0.68 | 1.60 | 7.40 | 7.40 |
| SKILLS | 0.29 | 0.60 | 1.80 | 1.80 |
| QUESTS | 0.20 | 0.40 | 0.70 | 0.70 |
| SANCTUARY | 224 | 572 | 670 | 670 |
| MIST | 0.70 | 1.70 | 2.00 | 2.00 |
| OTHER | 0.70 | 1.60 | 1.80 | 1.80 |
| COMMAND | 348 | 0.00 | 14614 | 14614 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 42 | 40.36 | 961 | 15540 |
| `commande : sanctuary place` (COMMAND) | 1 | 14.61 | 14614 | 14614 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 75 | 9.32 | 124 | 408 |
| `MistTravel.tick` (MIST) | 42 | 0.03 | 0.70 | 2.00 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 42 | 0.03 | 0.62 | 1.60 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 45 | 0.02 | 0.53 | 4.80 |
| `SpellLab.tick` (OTHER) | 42 | 0.02 | 0.44 | 1.20 |
| `CombatTracker.tickLeftovers` (COMBAT) | 42 | 0.01 | 0.35 | 1.00 |
| `SkillEvents (tick serveur)` (SKILLS) | 42 | 0.01 | 0.26 | 0.70 |
| `ContentService.tick` (OTHER) | 42 | 0.01 | 0.26 | 0.70 |
| `QuestService.tick` (QUESTS) | 42 | 0.01 | 0.20 | 0.70 |
| `TrapPreviews.tick` (MARKERS) | 42 | 0.00 | 0.12 | 0.30 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.00 | 1.30 | 2.50 |
| `InstanceCleaner.tick` (CLEANUP) | 42 | 0.00 | 0.05 | 0.20 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.43 | 0.90 |

## b. lieu central : 20 joueurs

- avant : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 2
- pendant (maximum) : chunks chargés 2562, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 2

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.45 | 0.50 | 1.60 | 22.60 |
| BUILD | 0.38 | 0.50 | 1.30 | 7.10 |
| CLEANUP | 0.06 | 0.10 | 0.60 | 7.00 |
| COMBAT | 0.19 | 0.30 | 0.60 | 1.10 |
| MARKERS | 0.33 | 0.50 | 1.40 | 6.10 |
| SKILLS | 0.16 | 0.20 | 0.40 | 17.20 |
| QUESTS | 0.31 | 0.20 | 0.70 | 114 |
| SANCTUARY | 135 | 236 | 337 | 1547 |
| MIST | 0.41 | 0.50 | 1.40 | 11.90 |
| OTHER | 0.38 | 0.50 | 1.50 | 3.50 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1806 | 80.95 | 44.82 | 1295 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.27 | 0.45 | 22.60 |
| `MistTravel.tick` (MIST) | 602 | 0.25 | 0.41 | 11.90 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 602 | 0.23 | 0.38 | 7.10 |
| `QuestService.tick` (QUESTS) | 602 | 0.18 | 0.31 | 114 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.14 | 0.23 | 3.20 |
| `SpellLab.tick` (OTHER) | 602 | 0.13 | 0.21 | 1.40 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.12 | 0.19 | 1.10 |
| `ContentService.tick` (OTHER) | 602 | 0.10 | 0.17 | 2.60 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.10 | 0.16 | 17.20 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.06 | 0.10 | 2.90 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.04 | 0.06 | 7.00 |

## d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues)

- avant : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 2
- pendant (maximum) : chunks chargés 8326, tickets forcés 17
- après : entités 217 (mod 191), chunks chargés 8326, chunks forcés ou tenus 164, niveaux 3, emplacements 7

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 51.06 | 20.10 | 32.30 | 24799 |
| BUILD | 670 | 3121 | 4622 | 10134 |
| CLEANUP | 0.06 | 0.10 | 0.20 | 0.30 |
| COMBAT | 62.30 | 76.40 | 897 | 13133 |
| ENEMY_AI | 436 | 3104 | 4731 | 7755 |
| ENEMY_GOAL | 89.89 | 420 | 1936 | 9029 |
| MARKERS | 62.04 | 190 | 527 | 9089 |
| FAMILIAR | 249 | 769 | 1662 | 40192 |
| SKILLS | 18.65 | 28.70 | 71.10 | 7073 |
| QUESTS | 3.97 | 0.80 | 4.00 | 2080 |
| SANCTUARY | 129 | 222 | 384 | 1356 |
| MIST | 0.88 | 2.60 | 3.40 | 10.70 |
| NET | 46.57 | 67.90 | 105 | 25696 |
| LOOT | 10.30 | 5.00 | 23.50 | 5431 |
| OTHER | 1.10 | 2.60 | 5.40 | 37.10 |
| COMMAND | 34.72 | 0.00 | 0.00 | 24441 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 704 | 468 | 665 | 55213 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 6637 | 288 | 43.46 | 11138 |
| `Familiars.tick` (FAMILIAR) | 530 | 115 | 218 | 39628 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 2112 | 90.77 | 42.98 | 658 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 4678 | 63.40 | 13.55 | 9028 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 1060 | 60.18 | 56.78 | 5140 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 615 | 40.10 | 65.21 | 12057 |
| `MarkerService (écouteur de partie)` (MARKERS) | 615 | 30.33 | 49.31 | 8596 |
| `démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)` (RUNS) | 20 | 27.96 | 1398 | 23092 |
| `NetServer (écouteur de partie)` (NET) | 615 | 25.74 | 41.85 | 4683 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 24.44 | 4888 | 30481 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 3986 | 20.60 | 5.17 | 3994 |
| `SkillService (écouteur de partie)` (SKILLS) | 615 | 12.14 | 19.74 | 39637 |
| `tick de TrapCoreEntity` (MARKERS) | 5933 | 12.05 | 2.03 | 257 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 704 | 7.99 | 11.35 | 46601 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 2460 | 7.25 | 2.95 | 2813 |
| `HudSender (écouteur de partie)` (NET) | 615 | 7.05 | 11.46 | 613 |
| `CombatEvents (événements)` (COMBAT) | 3917 | 3.46 | 0.88 | 142 |
| `QuestService (écouteur de partie)` (QUESTS) | 615 | 2.64 | 4.29 | 2078 |
| `RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)` (BUILD) | 5 | 2.05 | 410 | 685 |
| `RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)` (BUILD) | 5 | 1.54 | 307 | 1369 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 1407 | 1.23 | 0.88 | 44.70 |
| `SkillEvents (événements)` (SKILLS) | 562 | 0.75 | 1.33 | 28.90 |
| `MistTravel.tick` (MIST) | 704 | 0.56 | 0.79 | 10.70 |
| `SpellLab.tick` (OTHER) | 704 | 0.37 | 0.53 | 5.00 |
| `CombatTracker.tickLeftovers` (COMBAT) | 704 | 0.31 | 0.44 | 4.00 |
| `SkillEvents (tick serveur)` (SKILLS) | 704 | 0.24 | 0.34 | 7.00 |
| `ContentService.tick` (OTHER) | 704 | 0.24 | 0.34 | 4.20 |
| `autres écouteurs de partie` (OTHER) | 615 | 0.17 | 0.27 | 9.80 |
| `QuestService.tick` (QUESTS) | 704 | 0.16 | 0.23 | 5.40 |
| `TrapPreviews.tick` (MARKERS) | 704 | 0.12 | 0.17 | 12.20 |
| `MistTravel (événements)` (MIST) | 47 | 0.06 | 1.31 | 5.70 |
| `InstanceCleaner.tick` (CLEANUP) | 704 | 0.04 | 0.06 | 0.30 |

## c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers)

- avant : entités 219 (mod 193), chunks chargés 8330, chunks forcés ou tenus 164, niveaux 3, emplacements 7
- pendant (maximum) : chunks chargés 8776, tickets forcés 17
- après : entités 257 (mod 218), chunks chargés 8776, chunks forcés ou tenus 164, niveaux 3, emplacements 7
- en fin de charge : 82 ennemis du mod, 10 familiers, 56 noyaux de pièges, 5 boss (5 en phase 2), 12 salles libérées en tout, 248 entités dans le niveau

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 7.21 | 15.20 | 24.30 | 65.70 |
| BUILD | 0.93 | 2.00 | 2.30 | 3.40 |
| CLEANUP | 0.06 | 0.10 | 0.20 | 0.30 |
| COMBAT | 44.71 | 48.00 | 885 | 6414 |
| ENEMY_AI | 986 | 1681 | 2119 | 2828 |
| ENEMY_GOAL | 142 | 645 | 1221 | 4144 |
| MARKERS | 51.95 | 101 | 131 | 1027 |
| FAMILIAR | 193 | 411 | 677 | 4327 |
| SKILLS | 9.70 | 24.10 | 51.40 | 108 |
| QUESTS | 3.75 | 0.90 | 51.00 | 1336 |
| SANCTUARY | 45.92 | 107 | 176 | 236 |
| MIST | 1.07 | 2.30 | 3.30 | 13.20 |
| NET | 13.19 | 27.00 | 63.50 | 525 |
| LOOT | 7.45 | 3.60 | 52.00 | 3347 |
| OTHER | 1.19 | 2.30 | 3.10 | 27.40 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 101378 | 1085 | 10.70 | 4073 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 69689 | 171 | 2.45 | 4031 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 12020 | 127 | 10.60 | 649 |
| `Familiars.tick` (FAMILIAR) | 6010 | 104 | 17.31 | 8210 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 84074 | 98.44 | 1.17 | 336 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 3606 | 55.12 | 15.29 | 203 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 6059 | 43.90 | 7.25 | 6413 |
| `tick de TrapCoreEntity` (MARKERS) | 67312 | 31.83 | 0.47 | 87.70 |
| `MarkerService (écouteur de partie)` (MARKERS) | 6059 | 27.67 | 4.57 | 993 |
| `HudSender (écouteur de partie)` (NET) | 6059 | 15.61 | 2.58 | 508 |
| `CombatEvents (événements)` (COMBAT) | 52120 | 9.37 | 0.18 | 520 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 1202 | 8.57 | 7.13 | 8359 |
| `GearEvents (événements)` (LOOT) | 172 | 7.15 | 41.57 | 3343 |
| `SkillService (écouteur de partie)` (SKILLS) | 6059 | 6.80 | 1.12 | 8211 |
| `SkillEvents (événements)` (SKILLS) | 6948 | 4.43 | 0.64 | 74.70 |
| `QuestService.onKill` (QUESTS) | 172 | 4.11 | 23.92 | 1336 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 7041 | 2.78 | 0.39 | 37.10 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 24236 | 1.81 | 0.07 | 33.80 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 1202 | 1.11 | 0.93 | 3.40 |
| `MistTravel.tick` (MIST) | 1202 | 0.90 | 0.75 | 12.50 |
| `SpellLab.tick` (OTHER) | 1202 | 0.63 | 0.53 | 5.70 |
| `CombatTracker.tickLeftovers` (COMBAT) | 1202 | 0.45 | 0.37 | 3.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 1202 | 0.43 | 0.36 | 20.50 |
| `ContentService.tick` (OTHER) | 1202 | 0.41 | 0.34 | 27.10 |
| `autres écouteurs de partie` (OTHER) | 6059 | 0.39 | 0.06 | 9.90 |
| `MistTravel (événements)` (MIST) | 710 | 0.39 | 0.54 | 8.80 |
| `NetServer (écouteur de partie)` (NET) | 6059 | 0.24 | 0.04 | 1.20 |
| `QuestService (écouteur de partie)` (QUESTS) | 6059 | 0.20 | 0.03 | 0.40 |
| `QuestService.tick` (QUESTS) | 1202 | 0.20 | 0.16 | 1.30 |
| `TrapPreviews.tick` (MARKERS) | 1202 | 0.14 | 0.12 | 0.70 |
| `RunEvents (événements)` (RUNS) | 172 | 0.10 | 0.56 | 6.40 |
| `InstanceCleaner.tick` (CLEANUP) | 1202 | 0.07 | 0.06 | 0.30 |

## d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts)

- avant : entités 276 (mod 233), chunks chargés 8776, chunks forcés ou tenus 164, niveaux 3, emplacements 7
- pendant (maximum) : chunks chargés 8761, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 2

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 25.72 | 0.70 | 1.00 | 6014 |
| BUILD | 1912 | 2754 | 2884 | 2937 |
| CLEANUP | 0.09 | 0.20 | 0.20 | 0.30 |
| COMBAT | 5.67 | 0.90 | 1.50 | 1215 |
| ENEMY_AI | 3.81 | 0.00 | 0.00 | 908 |
| ENEMY_GOAL | 4.66 | 0.00 | 0.00 | 1110 |
| MARKERS | 1.77 | 1.30 | 1.60 | 264 |
| FAMILIAR | 0.25 | 0.00 | 0.00 | 60.00 |
| SKILLS | 3.93 | 0.70 | 0.80 | 848 |
| QUESTS | 1.59 | 0.50 | 0.80 | 316 |
| SANCTUARY | 52.84 | 78.20 | 88.50 | 98.20 |
| MIST | 0.84 | 1.40 | 1.60 | 2.10 |
| NET | 16.26 | 0.00 | 0.00 | 3869 |
| LOOT | 14.14 | 0.00 | 0.00 | 3365 |
| OTHER | 1.22 | 1.70 | 2.00 | 42.00 |
| COMMAND | 15.76 | 0.00 | 0.00 | 3751 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 238 | 455 | 1912 | 2937 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 714 | 12.56 | 17.59 | 67.90 |
| `fin de partie : restauration et récompenses d'un joueur (RunApplier.finish)` (RUNS) | 20 | 6.01 | 301 | 1326 |
| `NetServer (écouteur de partie)` (NET) | 45 | 3.84 | 85.34 | 1683 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 3.75 | 750 | 9439 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 180 | 3.37 | 18.70 | 1009 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 45 | 1.21 | 26.90 | 281 |
| `SkillService (écouteur de partie)` (SKILLS) | 45 | 0.85 | 18.82 | 210 |
| `QuestService (écouteur de partie)` (QUESTS) | 45 | 0.32 | 7.01 | 145 |
| `MarkerService (écouteur de partie)` (MARKERS) | 45 | 0.24 | 5.25 | 63.50 |
| `MistTravel.tick` (MIST) | 238 | 0.20 | 0.84 | 2.10 |
| `SpellLab.tick` (OTHER) | 238 | 0.16 | 0.67 | 1.80 |
| `CombatTracker.tickLeftovers` (COMBAT) | 238 | 0.13 | 0.56 | 17.50 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 238 | 0.12 | 0.51 | 1.50 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 238 | 0.11 | 0.45 | 12.60 |
| `ContentService.tick` (OTHER) | 238 | 0.09 | 0.38 | 1.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 238 | 0.09 | 0.37 | 0.80 |
| `QuestService.tick` (QUESTS) | 238 | 0.06 | 0.26 | 2.50 |
| `autres écouteurs de partie` (OTHER) | 45 | 0.04 | 0.90 | 14.60 |
| `TrapPreviews.tick` (MARKERS) | 238 | 0.04 | 0.15 | 0.80 |
| `HudSender (écouteur de partie)` (NET) | 45 | 0.03 | 0.63 | 12.30 |
| `InstanceCleaner.tick` (CLEANUP) | 238 | 0.02 | 0.09 | 0.30 |

## d3. pic : salle de brume (MistHallBuilder.build)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 2
- pendant (maximum) : chunks chargés 2714, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 2

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.18 | 0.40 | 0.50 | 0.70 |
| BUILD | 174 | 3005 | 3031 | 3088 |
| CLEANUP | 0.06 | 0.10 | 0.20 | 10.00 |
| COMBAT | 0.18 | 0.40 | 0.70 | 1.20 |
| MARKERS | 0.25 | 0.50 | 0.80 | 1.50 |
| SKILLS | 0.13 | 0.40 | 0.60 | 0.70 |
| QUESTS | 0.20 | 0.20 | 0.30 | 39.20 |
| SANCTUARY | 27.17 | 50.60 | 71.10 | 76.70 |
| MIST | 0.28 | 0.60 | 1.00 | 1.80 |
| OTHER | 0.33 | 0.80 | 1.40 | 1.90 |
| COMMAND | 1.69 | 0.00 | 0.00 | 681 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 402 | 69.78 | 174 | 3088 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1206 | 10.91 | 9.05 | 58.10 |
| `MistHallBuilder.build` (COMMAND) | 1 | 0.68 | 681 | 681 |
| `MistTravel.tick` (MIST) | 402 | 0.11 | 0.28 | 1.80 |
| `QuestService.tick` (QUESTS) | 402 | 0.08 | 0.20 | 39.20 |
| `SpellLab.tick` (OTHER) | 402 | 0.08 | 0.19 | 1.20 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 402 | 0.07 | 0.18 | 1.30 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 402 | 0.07 | 0.18 | 0.70 |
| `CombatTracker.tickLeftovers` (COMBAT) | 402 | 0.07 | 0.18 | 1.20 |
| `ContentService.tick` (OTHER) | 402 | 0.06 | 0.14 | 1.80 |
| `SkillEvents (tick serveur)` (SKILLS) | 402 | 0.05 | 0.13 | 0.70 |
| `TrapPreviews.tick` (MARKERS) | 402 | 0.03 | 0.06 | 0.30 |
| `InstanceCleaner.tick` (CLEANUP) | 402 | 0.02 | 0.06 | 10.00 |

## d4. pic : reconstruction du lieu central (sanctuary rebuild)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 2
- pendant (maximum) : chunks chargés 2531, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 2

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.16 | 0.30 | 0.60 | 0.60 |
| BUILD | 113 | 8.60 | 3009 | 3009 |
| CLEANUP | 0.04 | 0.10 | 0.20 | 0.20 |
| COMBAT | 0.16 | 0.20 | 1.90 | 1.90 |
| MARKERS | 0.23 | 0.50 | 2.40 | 2.40 |
| SKILLS | 0.11 | 0.20 | 0.90 | 0.90 |
| QUESTS | 0.08 | 0.20 | 0.30 | 0.30 |
| SANCTUARY | 22.91 | 34.20 | 91.40 | 91.40 |
| MIST | 0.22 | 0.40 | 1.00 | 1.00 |
| OTHER | 0.28 | 0.40 | 1.50 | 1.50 |
| COMMAND | 7.76 | 0.00 | 481 | 481 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 62 | 7.02 | 113 | 3009 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 180 | 1.41 | 7.84 | 73.60 |
| `commande : sanctuary rebuild` (COMMAND) | 1 | 0.48 | 481 | 481 |
| `MistTravel.tick` (MIST) | 62 | 0.01 | 0.22 | 1.00 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 65 | 0.01 | 0.17 | 1.70 |
| `SpellLab.tick` (OTHER) | 62 | 0.01 | 0.17 | 1.00 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 62 | 0.01 | 0.16 | 0.60 |
| `CombatTracker.tickLeftovers` (COMBAT) | 62 | 0.01 | 0.14 | 0.80 |
| `ContentService.tick` (OTHER) | 62 | 0.01 | 0.11 | 0.50 |
| `SkillEvents (tick serveur)` (SKILLS) | 62 | 0.01 | 0.10 | 0.50 |
| `QuestService.tick` (QUESTS) | 62 | 0.01 | 0.08 | 0.30 |
| `TrapPreviews.tick` (MARKERS) | 62 | 0.00 | 0.05 | 0.30 |
| `InstanceCleaner.tick` (CLEANUP) | 62 | 0.00 | 0.04 | 0.20 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.00 | 0.57 | 1.50 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.23 | 0.60 |

## e. fuite : 30 cycles création → fin (4 joueurs)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 2
- pendant (maximum) : chunks chargés 3910, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 2
- bilan : entités, tickets forcés, niveaux et emplacements revenus au départ ; chunks chargés 2531 → 2531 (déchargement laissé à Minecraft)
- tables internes : aucune table n'a grandi

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 8.45 | 1.90 | 58.80 | 2501 |
| BUILD | 401 | 2589 | 3027 | 6227 |
| CLEANUP | 0.03 | 0.10 | 0.10 | 0.30 |
| COMBAT | 4.40 | 4.10 | 92.70 | 1070 |
| ENEMY_AI | 9.82 | 54.00 | 80.60 | 458 |
| ENEMY_GOAL | 3.49 | 0.40 | 49.90 | 1227 |
| MARKERS | 5.30 | 11.80 | 31.70 | 1400 |
| FAMILIAR | 7.28 | 29.50 | 96.20 | 818 |
| SKILLS | 2.38 | 1.00 | 6.00 | 779 |
| QUESTS | 0.36 | 0.20 | 1.90 | 181 |
| SANCTUARY | 26.15 | 51.80 | 76.80 | 243 |
| MIST | 0.23 | 0.70 | 1.20 | 44.30 |
| NET | 5.50 | 3.90 | 22.10 | 2525 |
| LOOT | 2.31 | 0.40 | 2.50 | 1182 |
| OTHER | 0.35 | 0.80 | 3.50 | 44.50 |
| COMMAND | 2.92 | 0.00 | 0.00 | 1161 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 7949 | 3181 | 400 | 7570 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 23847 | 208 | 8.72 | 214 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 9474 | 73.44 | 7.75 | 1252 |
| `NetServer (écouteur de partie)` (NET) | 2640 | 38.24 | 14.48 | 523 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 3840 | 33.89 | 8.82 | 315 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 2640 | 32.74 | 12.40 | 1076 |
| `démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)` (RUNS) | 120 | 31.46 | 262 | 1464 |
| `MarkerService (écouteur de partie)` (MARKERS) | 2640 | 30.87 | 11.69 | 1391 |
| `fin de partie : restauration et récompenses d'un joueur (RunApplier.finish)` (RUNS) | 120 | 28.35 | 236 | 1093 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 6064 | 27.73 | 4.57 | 1227 |
| `Familiars.tick` (FAMILIAR) | 1920 | 23.99 | 12.49 | 799 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 60 | 23.20 | 387 | 4843 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 10560 | 18.36 | 1.74 | 1088 |
| `SkillService (écouteur de partie)` (SKILLS) | 2640 | 17.39 | 6.59 | 800 |
| `tick de TrapCoreEntity` (MARKERS) | 24128 | 9.47 | 0.39 | 23.60 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 7949 | 7.37 | 0.93 | 1133 |
| `HudSender (écouteur de partie)` (NET) | 2640 | 5.51 | 2.09 | 115 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 5477 | 4.59 | 0.84 | 47.20 |
| `QuestService (écouteur de partie)` (QUESTS) | 2640 | 2.31 | 0.87 | 180 |
| `RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)` (BUILD) | 30 | 2.10 | 70.01 | 243 |
| `MistTravel.tick` (MIST) | 7949 | 1.81 | 0.23 | 44.30 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 9002 | 1.46 | 0.16 | 13.80 |
| `SpellLab.tick` (OTHER) | 7949 | 1.41 | 0.18 | 44.50 |
| `CombatEvents (événements)` (COMBAT) | 9878 | 1.20 | 0.12 | 19.90 |
| `CombatTracker.tickLeftovers` (COMBAT) | 7949 | 1.05 | 0.13 | 23.30 |
| `RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)` (BUILD) | 30 | 1.04 | 34.53 | 74.00 |
| `SkillEvents (tick serveur)` (SKILLS) | 7949 | 0.97 | 0.12 | 10.90 |
| `autres écouteurs de partie` (OTHER) | 2640 | 0.73 | 0.28 | 28.90 |
| `ContentService.tick` (OTHER) | 7949 | 0.65 | 0.08 | 17.60 |
| `QuestService.tick` (QUESTS) | 7949 | 0.58 | 0.07 | 40.20 |
| `SkillEvents (événements)` (SKILLS) | 1232 | 0.55 | 0.45 | 18.30 |
| `TrapPreviews.tick` (MARKERS) | 7949 | 0.31 | 0.04 | 0.80 |
| `InstanceCleaner.tick` (CLEANUP) | 7949 | 0.20 | 0.03 | 0.30 |
| `MistTravel (événements)` (MIST) | 80 | 0.05 | 0.61 | 0.90 |
