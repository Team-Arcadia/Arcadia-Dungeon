# Banc de charge : résultats bruts

Machine : Windows 11 amd64, 24 cœurs logiques, Java 21.0.10 (Java HotSpot(TM) 64-Bit Server VM), tas max 7980 Mo.

## Vue d'ensemble

| Scénario | Ticks | Mod moy. µs | Mod p95 | Mod p99 | Mod max | Plus long blocage du mod (ms) | Cause | Idem hors ticks à GC (ms) | Cause | Ticks à GC | Tick entier moy. ms | Tick entier max ms | Alloc. mod Ko/tick | Alloc. thread Ko/tick |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| a. repos : 20 joueurs, aucune partie | 602 | 5.09 | 14.20 | 33.90 | 116 | 0.07 | `QuestService.tick` | 0.07 | `QuestService.tick` | 3 | 0.39 | 18.23 | 0.02 | 102 |
| d0. pic : pose du lieu central (sanctuary place) | 42 | 1593 | 825 | 51280 | 51280 | 50.42 | `commande : sanctuary place` | 50.42 | `commande : sanctuary place` | 0 | 2.26 | 53.79 | 182 | 237 |
| b. lieu central : 20 joueurs | 602 | 119 | 235 | 380 | 488 | 0.65 | `tick de SanctuaryNpc (vanilla compris)` | 0.28 | `tick de SanctuaryNpc (vanilla compris)` | 0 | 0.36 | 1.06 | 15.61 | 62.18 |
| d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues) | 161 | 13175 | 38923 | 102680 | 517183 | 517 | `RunApplier.build : InstanceChunks.force (chunks forcés, chargés tout de suite)` (dans `RunManager.tick (hors écouteurs)`) | 95.72 | `DungeonBuilder.tick` | 9 | 17.52 | 517 | 3096 | 5825 |
| c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers) | 1202 | 1415 | 2516 | 4204 | 24751 | 23.72 | `QuestService.onKill` (dans `RunManager.tick (hors écouteurs)`) | 23.72 | `QuestService.onKill` | 6 | 2.48 | 25.51 | 503 | 836 |
| d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts) | 111 | 4939 | 29889 | 34926 | 45763 | 45.68 | `InstanceCleaner.tick` | 45.68 | `InstanceCleaner.tick` | 5 | 7.49 | 64.06 | 488 | 3963 |
| d3. pic : salle de brume (MistHallBuilder.build) | 42 | 1528 | 35.80 | 63226 | 63226 | 63.20 | `MistHallBuilder.build` | 63.20 | `MistHallBuilder.build` | 0 | 1.67 | 63.54 | 239 | 281 |
| d4. pic : reconstruction du lieu central (sanctuary rebuild) | 62 | 86.92 | 34.40 | 3898 | 3898 | 3.83 | `commande : sanctuary rebuild` | 3.83 | `commande : sanctuary rebuild` | 0 | 0.24 | 4.54 | 28.52 | 71.00 |
| e. fuite : 30 cycles création → fin (4 joueurs) | 3412 | 1718 | 8544 | 26736 | 146254 | 146 | `DungeonBuilder.tick` | 136 | `RunApplier.build : InstanceChunks.force (chunks forcés, chargés tout de suite)` | 20 | 2.20 | 149 | 525 | 944 |

## a. repos : 20 joueurs, aucune partie

- avant : entités 20 (mod 0), chunks chargés 1824, tickets forcés 1, niveaux 3, emplacements 0
- pendant (maximum) : chunks chargés 1833, tickets forcés 1
- après : entités 20 (mod 0), chunks chargés 1833, tickets forcés 1, niveaux 3, emplacements 0

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.60 | 1.10 | 2.30 | 25.50 |
| BUILD | 0.33 | 0.70 | 1.70 | 18.10 |
| CLEANUP | 0.20 | 0.40 | 0.70 | 14.00 |
| COMBAT | 0.39 | 1.00 | 1.70 | 11.40 |
| MARKERS | 0.61 | 1.50 | 2.60 | 15.20 |
| SKILLS | 0.27 | 0.70 | 1.20 | 14.40 |
| QUESTS | 0.82 | 0.90 | 10.80 | 70.00 |
| MIST | 0.99 | 2.30 | 9.30 | 39.60 |
| OTHER | 0.87 | 2.30 | 4.00 | 18.80 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `MistTravel.tick` (MIST) | 602 | 0.59 | 0.99 | 39.60 |
| `QuestService.tick` (QUESTS) | 602 | 0.49 | 0.82 | 70.00 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.36 | 0.60 | 25.50 |
| `SpellLab.tick` (OTHER) | 602 | 0.27 | 0.44 | 11.00 |
| `ContentService.tick` (OTHER) | 602 | 0.26 | 0.43 | 11.90 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.25 | 0.42 | 10.90 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.24 | 0.39 | 11.40 |
| `DungeonBuilder.tick` (BUILD) | 602 | 0.20 | 0.33 | 18.10 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.16 | 0.27 | 14.40 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.12 | 0.20 | 14.00 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.11 | 0.19 | 5.60 |

## d0. pic : pose du lieu central (sanctuary place)

- avant : entités 23 (mod 3), chunks chargés 2733, tickets forcés 17, niveaux 3, emplacements 0
- pendant (maximum) : chunks chargés 2733, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2733, tickets forcés 17, niveaux 3, emplacements 0

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.45 | 1.00 | 1.30 | 1.30 |
| BUILD | 0.16 | 0.40 | 0.60 | 0.60 |
| CLEANUP | 0.16 | 0.40 | 0.50 | 0.50 |
| COMBAT | 0.46 | 1.10 | 4.50 | 4.50 |
| MARKERS | 0.64 | 1.00 | 9.40 | 9.40 |
| SKILLS | 0.27 | 0.60 | 2.40 | 2.40 |
| QUESTS | 1.32 | 0.50 | 49.00 | 49.00 |
| SANCTUARY | 388 | 821 | 1289 | 1289 |
| MIST | 0.60 | 1.30 | 1.80 | 1.80 |
| OTHER | 0.63 | 1.60 | 1.90 | 1.90 |
| COMMAND | 1200 | 0.00 | 50405 | 50405 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `commande : sanctuary place` (COMMAND) | 1 | 50.41 | 50405 | 50419 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 126 | 15.75 | 125 | 685 |
| `QuestService.tick` (QUESTS) | 42 | 0.06 | 1.32 | 49.00 |
| `MistTravel.tick` (MIST) | 42 | 0.03 | 0.60 | 1.80 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 45 | 0.02 | 0.51 | 7.10 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 42 | 0.02 | 0.45 | 1.30 |
| `CombatTracker.tickLeftovers` (COMBAT) | 42 | 0.02 | 0.38 | 1.10 |
| `SpellLab.tick` (OTHER) | 42 | 0.02 | 0.37 | 1.20 |
| `ContentService.tick` (OTHER) | 42 | 0.01 | 0.26 | 0.70 |
| `SkillEvents (tick serveur)` (SKILLS) | 42 | 0.01 | 0.23 | 0.80 |
| `DungeonBuilder.tick` (BUILD) | 42 | 0.01 | 0.16 | 0.60 |
| `InstanceCleaner.tick` (CLEANUP) | 42 | 0.01 | 0.16 | 0.50 |
| `TrapPreviews.tick` (MARKERS) | 42 | 0.00 | 0.09 | 0.30 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.00 | 1.20 | 2.60 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.53 | 1.20 |

## b. lieu central : 20 joueurs

- avant : entités 23 (mod 3), chunks chargés 2562, tickets forcés 17, niveaux 3, emplacements 0
- pendant (maximum) : chunks chargés 2562, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2562, tickets forcés 17, niveaux 3, emplacements 0

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.37 | 0.60 | 1.40 | 8.10 |
| BUILD | 0.13 | 0.20 | 0.60 | 7.40 |
| CLEANUP | 0.12 | 0.30 | 0.50 | 4.70 |
| COMBAT | 0.27 | 0.50 | 1.00 | 17.60 |
| MARKERS | 0.36 | 0.60 | 1.30 | 7.20 |
| SKILLS | 0.17 | 0.40 | 0.60 | 0.90 |
| QUESTS | 0.41 | 0.30 | 3.90 | 30.50 |
| SANCTUARY | 116 | 229 | 372 | 485 |
| MIST | 0.46 | 0.80 | 1.80 | 7.40 |
| OTHER | 0.42 | 0.80 | 1.70 | 7.10 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1806 | 70.58 | 39.08 | 653 |
| `MistTravel.tick` (MIST) | 602 | 0.27 | 0.46 | 7.40 |
| `QuestService.tick` (QUESTS) | 602 | 0.25 | 0.41 | 30.50 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.22 | 0.37 | 8.10 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.17 | 0.27 | 17.60 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.16 | 0.26 | 4.70 |
| `SpellLab.tick` (OTHER) | 602 | 0.14 | 0.23 | 1.40 |
| `ContentService.tick` (OTHER) | 602 | 0.12 | 0.20 | 6.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.10 | 0.17 | 0.90 |
| `DungeonBuilder.tick` (BUILD) | 602 | 0.08 | 0.13 | 7.40 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.07 | 0.12 | 4.70 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.06 | 0.10 | 3.20 |

## d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues)

- avant : entités 23 (mod 3), chunks chargés 2562, tickets forcés 17, niveaux 3, emplacements 0
- pendant (maximum) : chunks chargés 8507, tickets forcés 320
- après : entités 235 (mod 209), chunks chargés 8507, tickets forcés 320, niveaux 3, emplacements 5

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 232 | 46.30 | 833 | 33477 |
| BUILD | 7844 | 31463 | 92689 | 483612 |
| CLEANUP | 0.40 | 0.70 | 3.10 | 4.10 |
| COMBAT | 365 | 238 | 15383 | 23805 |
| ENEMY_AI | 1820 | 3818 | 7135 | 16436 |
| ENEMY_GOAL | 509 | 1985 | 6556 | 20122 |
| MARKERS | 535 | 940 | 14318 | 29925 |
| FAMILIAR | 884 | 1288 | 32409 | 33605 |
| SKILLS | 144 | 77.70 | 1617 | 14577 |
| QUESTS | 1.50 | 1.90 | 64.10 | 70.20 |
| SANCTUARY | 193 | 414 | 807 | 884 |
| MIST | 1.69 | 3.20 | 10.90 | 11.40 |
| NET | 326 | 111 | 3947 | 42358 |
| LOOT | 28.59 | 14.10 | 177 | 3750 |
| OTHER | 2.68 | 7.20 | 26.40 | 36.20 |
| COMMAND | 288 | 0.00 | 0.00 | 46437 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick` (BUILD) | 161 | 779 | 4840 | 95716 |
| `RunApplier.build : InstanceChunks.force (chunks forcés, chargés tout de suite)` (BUILD) | 5 | 438 | 87607 | 134576 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 6921 | 276 | 39.94 | 20591 |
| `Familiars.tick` (FAMILIAR) | 596 | 83.61 | 140 | 27224 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 4969 | 82.11 | 16.52 | 20135 |
| `MarkerService (écouteur de partie)` (MARKERS) | 681 | 72.95 | 107 | 28799 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 1192 | 58.93 | 49.44 | 7188 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 681 | 54.99 | 80.75 | 23844 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 46.44 | 9287 | 72065 |
| `RunApplier.build : PreparedDungeon.prepare (plan et gabarits)` (BUILD) | 5 | 45.58 | 9116 | 35707 |
| `NetServer (écouteur de partie)` (NET) | 681 | 42.40 | 62.26 | 20753 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 161 | 37.32 | 232 | 517089 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 483 | 30.83 | 63.83 | 712 |
| `SkillService (écouteur de partie)` (SKILLS) | 681 | 21.02 | 30.86 | 27228 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 4385 | 18.71 | 4.27 | 3700 |
| `tick de TrapCoreEntity` (MARKERS) | 6683 | 12.26 | 1.83 | 279 |
| `HudSender (écouteur de partie)` (NET) | 681 | 10.02 | 14.71 | 3938 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 2724 | 4.60 | 1.69 | 1739 |
| `CombatEvents (événements)` (COMBAT) | 4353 | 3.68 | 0.85 | 247 |
| `SkillEvents (événements)` (SKILLS) | 591 | 2.06 | 3.48 | 1353 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 910 | 0.95 | 1.05 | 17.60 |
| `MistTravel.tick` (MIST) | 161 | 0.20 | 1.26 | 8.20 |
| `autres écouteurs de partie` (OTHER) | 681 | 0.20 | 0.29 | 9.70 |
| `QuestService.tick` (QUESTS) | 161 | 0.19 | 1.19 | 69.50 |
| `SpellLab.tick` (OTHER) | 161 | 0.14 | 0.85 | 7.00 |
| `CombatTracker.tickLeftovers` (COMBAT) | 161 | 0.12 | 0.73 | 4.90 |
| `ContentService.tick` (OTHER) | 161 | 0.09 | 0.59 | 5.70 |
| `SkillEvents (tick serveur)` (SKILLS) | 161 | 0.09 | 0.59 | 2.30 |
| `MistTravel (événements)` (MIST) | 48 | 0.07 | 1.42 | 10.20 |
| `InstanceCleaner.tick` (CLEANUP) | 161 | 0.06 | 0.40 | 4.10 |
| `QuestService (écouteur de partie)` (QUESTS) | 681 | 0.05 | 0.07 | 3.10 |
| `TrapPreviews.tick` (MARKERS) | 161 | 0.05 | 0.28 | 2.90 |

## c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers)

- avant : entités 238 (mod 212), chunks chargés 8510, tickets forcés 320, niveaux 3, emplacements 5
- pendant (maximum) : chunks chargés 8809, tickets forcés 320
- après : entités 264 (mod 227), chunks chargés 8807, tickets forcés 320, niveaux 3, emplacements 5
- en fin de charge : 88 ennemis du mod, 10 familiers, 56 noyaux de pièges, 5 boss (5 en phase 2), 11 salles libérées en tout, 256 entités dans le niveau

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 7.69 | 15.00 | 32.80 | 99.10 |
| BUILD | 0.18 | 0.40 | 0.60 | 16.60 |
| CLEANUP | 0.15 | 0.40 | 0.50 | 2.80 |
| COMBAT | 37.20 | 39.10 | 846 | 5340 |
| ENEMY_AI | 946 | 1663 | 2551 | 4453 |
| ENEMY_GOAL | 124 | 535 | 976 | 2817 |
| MARKERS | 49.28 | 96.40 | 145 | 4377 |
| FAMILIAR | 166 | 376 | 558 | 3344 |
| SKILLS | 8.17 | 21.60 | 40.80 | 192 |
| QUESTS | 12.12 | 1.10 | 27.10 | 12737 |
| SANCTUARY | 39.96 | 90.00 | 164 | 277 |
| MIST | 0.93 | 2.40 | 3.60 | 16.40 |
| NET | 11.82 | 27.90 | 52.60 | 1094 |
| LOOT | 10.42 | 3.10 | 36.90 | 7627 |
| OTHER | 0.88 | 2.00 | 3.20 | 11.50 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 103412 | 1053 | 10.18 | 3473 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 69505 | 149 | 2.15 | 2026 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 12020 | 118 | 9.86 | 396 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 82035 | 82.68 | 1.01 | 578 |
| `Familiars.tick` (FAMILIAR) | 6010 | 81.52 | 13.56 | 23590 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 3606 | 47.97 | 13.30 | 261 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 6058 | 35.62 | 5.88 | 3983 |
| `tick de TrapCoreEntity` (MARKERS) | 67312 | 30.08 | 0.45 | 238 |
| `MarkerService (écouteur de partie)` (MARKERS) | 6058 | 26.39 | 4.36 | 4320 |
| `HudSender (écouteur de partie)` (NET) | 6058 | 13.99 | 2.31 | 1074 |
| `QuestService.onKill` (QUESTS) | 169 | 13.87 | 82.09 | 12736 |
| `GearEvents (événements)` (LOOT) | 169 | 10.99 | 65.00 | 7624 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 1202 | 9.15 | 7.61 | 23716 |
| `CombatEvents (événements)` (COMBAT) | 51923 | 8.71 | 0.17 | 173 |
| `SkillService (écouteur de partie)` (SKILLS) | 6058 | 5.52 | 0.91 | 23591 |
| `SkillEvents (événements)` (SKILLS) | 6784 | 4.00 | 0.59 | 162 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 7863 | 2.56 | 0.33 | 117 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 24232 | 1.53 | 0.06 | 26.00 |
| `MistTravel.tick` (MIST) | 1202 | 0.73 | 0.61 | 16.40 |
| `QuestService.tick` (QUESTS) | 1202 | 0.49 | 0.41 | 48.10 |
| `SpellLab.tick` (OTHER) | 1202 | 0.39 | 0.33 | 4.80 |
| `MistTravel (événements)` (MIST) | 691 | 0.38 | 0.55 | 10.50 |
| `CombatTracker.tickLeftovers` (COMBAT) | 1202 | 0.37 | 0.31 | 23.30 |
| `autres écouteurs de partie` (OTHER) | 6058 | 0.36 | 0.06 | 9.20 |
| `ContentService.tick` (OTHER) | 1202 | 0.31 | 0.26 | 5.10 |
| `SkillEvents (tick serveur)` (SKILLS) | 1202 | 0.30 | 0.25 | 2.10 |
| `DungeonBuilder.tick` (BUILD) | 1202 | 0.22 | 0.18 | 16.60 |
| `NetServer (écouteur de partie)` (NET) | 6058 | 0.21 | 0.04 | 8.50 |
| `QuestService (écouteur de partie)` (QUESTS) | 6058 | 0.20 | 0.03 | 1.00 |
| `InstanceCleaner.tick` (CLEANUP) | 1202 | 0.18 | 0.15 | 2.80 |
| `TrapPreviews.tick` (MARKERS) | 1202 | 0.14 | 0.12 | 2.20 |
| `RunEvents (événements)` (RUNS) | 169 | 0.09 | 0.55 | 6.60 |

## d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts)

- avant : entités 297 (mod 247), chunks chargés 8807, tickets forcés 320, niveaux 3, emplacements 5
- pendant (maximum) : chunks chargés 8797, tickets forcés 320
- après : entités 23 (mod 3), chunks chargés 2531, tickets forcés 17, niveaux 3, emplacements 0

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.39 | 0.80 | 4.50 | 5.40 |
| BUILD | 0.45 | 0.60 | 7.70 | 16.40 |
| CLEANUP | 4649 | 29816 | 34836 | 45676 |
| COMBAT | 9.37 | 1.20 | 5.60 | 972 |
| ENEMY_AI | 19.22 | 69.80 | 89.20 | 665 |
| ENEMY_GOAL | 1.40 | 0.00 | 0.00 | 155 |
| MARKERS | 2.92 | 1.50 | 7.00 | 242 |
| FAMILIAR | 0.51 | 0.00 | 0.00 | 56.20 |
| SKILLS | 9.87 | 0.80 | 2.50 | 1055 |
| QUESTS | 6.26 | 2.30 | 55.00 | 599 |
| SANCTUARY | 51.22 | 89.50 | 241 | 328 |
| MIST | 0.88 | 1.90 | 5.80 | 6.70 |
| NET | 47.50 | 0.00 | 0.00 | 5272 |
| LOOT | 37.38 | 0.00 | 0.00 | 4149 |
| OTHER | 1.43 | 2.20 | 9.30 | 42.00 |
| COMMAND | 102 | 0.00 | 0.00 | 11274 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `InstanceCleaner.tick` (CLEANUP) | 111 | 516 | 4649 | 45676 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 11.27 | 2255 | 15079 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 333 | 5.67 | 17.04 | 300 |
| `NetServer (écouteur de partie)` (NET) | 45 | 5.26 | 117 | 3000 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 180 | 4.15 | 23.05 | 1102 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 1304 | 1.47 | 1.13 | 54.40 |
| `SkillService (écouteur de partie)` (SKILLS) | 45 | 1.05 | 23.41 | 371 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 45 | 0.97 | 21.48 | 228 |
| `QuestService (écouteur de partie)` (QUESTS) | 45 | 0.60 | 13.30 | 496 |
| `MarkerService (écouteur de partie)` (MARKERS) | 45 | 0.22 | 4.84 | 55.30 |
| `MistTravel.tick` (MIST) | 111 | 0.10 | 0.88 | 6.70 |
| `QuestService.tick` (QUESTS) | 111 | 0.10 | 0.87 | 55.00 |
| `SpellLab.tick` (OTHER) | 111 | 0.07 | 0.63 | 5.60 |
| `CombatTracker.tickLeftovers` (COMBAT) | 111 | 0.07 | 0.62 | 5.60 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 111 | 0.06 | 0.54 | 4.80 |
| `DungeonBuilder.tick` (BUILD) | 111 | 0.05 | 0.45 | 16.40 |
| `ContentService.tick` (OTHER) | 111 | 0.05 | 0.44 | 4.40 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 111 | 0.04 | 0.39 | 5.40 |
| `SkillEvents (tick serveur)` (SKILLS) | 111 | 0.04 | 0.38 | 2.50 |
| `autres écouteurs de partie` (OTHER) | 45 | 0.04 | 0.90 | 13.00 |
| `TrapPreviews.tick` (MARKERS) | 111 | 0.02 | 0.21 | 2.50 |
| `HudSender (écouteur de partie)` (NET) | 45 | 0.02 | 0.37 | 4.00 |

## d3. pic : salle de brume (MistHallBuilder.build)

- avant : entités 23 (mod 3), chunks chargés 2531, tickets forcés 17, niveaux 3, emplacements 0
- pendant (maximum) : chunks chargés 2531, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, tickets forcés 17, niveaux 3, emplacements 0

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.11 | 0.20 | 0.70 | 0.70 |
| BUILD | 0.07 | 0.10 | 0.60 | 0.60 |
| CLEANUP | 0.08 | 0.10 | 0.40 | 0.40 |
| COMBAT | 0.13 | 0.20 | 1.30 | 1.30 |
| MARKERS | 0.18 | 0.30 | 1.00 | 1.00 |
| SKILLS | 0.10 | 0.20 | 0.70 | 0.70 |
| QUESTS | 0.08 | 0.20 | 0.50 | 0.50 |
| SANCTUARY | 21.72 | 28.20 | 79.60 | 79.60 |
| MIST | 0.21 | 0.40 | 1.40 | 1.40 |
| OTHER | 0.23 | 0.40 | 1.60 | 1.60 |
| COMMAND | 1505 | 0.00 | 63199 | 63199 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `MistHallBuilder.build` (COMMAND) | 1 | 63.20 | 63199 | 63199 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 126 | 0.92 | 7.27 | 52.70 |
| `MistTravel.tick` (MIST) | 42 | 0.01 | 0.21 | 1.40 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 42 | 0.01 | 0.13 | 0.80 |
| `CombatTracker.tickLeftovers` (COMBAT) | 42 | 0.01 | 0.13 | 1.30 |
| `SpellLab.tick` (OTHER) | 42 | 0.01 | 0.12 | 1.00 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 42 | 0.00 | 0.11 | 0.70 |
| `ContentService.tick` (OTHER) | 42 | 0.00 | 0.10 | 0.60 |
| `SkillEvents (tick serveur)` (SKILLS) | 42 | 0.00 | 0.10 | 0.70 |
| `InstanceCleaner.tick` (CLEANUP) | 42 | 0.00 | 0.08 | 0.40 |
| `QuestService.tick` (QUESTS) | 42 | 0.00 | 0.08 | 0.50 |
| `DungeonBuilder.tick` (BUILD) | 42 | 0.00 | 0.07 | 0.60 |
| `TrapPreviews.tick` (MARKERS) | 42 | 0.00 | 0.05 | 0.20 |

## d4. pic : reconstruction du lieu central (sanctuary rebuild)

- avant : entités 23 (mod 3), chunks chargés 2531, tickets forcés 17, niveaux 3, emplacements 0
- pendant (maximum) : chunks chargés 2531, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, tickets forcés 17, niveaux 3, emplacements 0

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.10 | 0.20 | 0.30 | 0.30 |
| BUILD | 0.07 | 0.10 | 0.20 | 0.20 |
| CLEANUP | 0.07 | 0.10 | 0.20 | 0.20 |
| COMBAT | 0.17 | 0.20 | 4.40 | 4.40 |
| MARKERS | 0.28 | 0.30 | 6.60 | 6.60 |
| SKILLS | 0.13 | 0.20 | 2.40 | 2.40 |
| QUESTS | 0.45 | 0.10 | 23.30 | 23.30 |
| SANCTUARY | 23.75 | 33.00 | 123 | 123 |
| MIST | 0.19 | 0.30 | 0.50 | 0.50 |
| OTHER | 0.19 | 0.30 | 0.40 | 0.40 |
| COMMAND | 61.52 | 0.00 | 3814 | 3814 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `commande : sanctuary rebuild` (COMMAND) | 1 | 3.81 | 3814 | 3827 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 186 | 1.42 | 7.66 | 87.60 |
| `QuestService.tick` (QUESTS) | 62 | 0.03 | 0.45 | 23.30 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 65 | 0.01 | 0.21 | 6.00 |
| `MistTravel.tick` (MIST) | 62 | 0.01 | 0.19 | 0.50 |
| `SpellLab.tick` (OTHER) | 62 | 0.01 | 0.10 | 0.20 |
| `CombatTracker.tickLeftovers` (COMBAT) | 62 | 0.01 | 0.10 | 0.20 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 62 | 0.01 | 0.10 | 0.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 62 | 0.01 | 0.09 | 0.20 |
| `ContentService.tick` (OTHER) | 62 | 0.01 | 0.08 | 0.20 |
| `InstanceCleaner.tick` (CLEANUP) | 62 | 0.00 | 0.07 | 0.20 |
| `DungeonBuilder.tick` (BUILD) | 62 | 0.00 | 0.07 | 0.20 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.00 | 1.40 | 3.90 |
| `TrapPreviews.tick` (MARKERS) | 62 | 0.00 | 0.06 | 0.10 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.73 | 2.20 |

## e. fuite : 30 cycles création → fin (4 joueurs)

- avant : entités 23 (mod 3), chunks chargés 2531, tickets forcés 17, niveaux 3, emplacements 0
- pendant (maximum) : chunks chargés 4279, tickets forcés 149
- après : entités 23 (mod 3), chunks chargés 4275, tickets forcés 17, niveaux 3, emplacements 0
- bilan : entités, tickets forcés, niveaux et emplacements revenus au départ ; chunks chargés 2531 → 4275 (déchargement laissé à Minecraft)
- tables internes : aucune table n'a grandi

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 8.62 | 3.30 | 23.40 | 2080 |
| BUILD | 808 | 5110 | 11899 | 146159 |
| CLEANUP | 757 | 2811 | 23079 | 37279 |
| COMBAT | 10.26 | 5.20 | 275 | 1482 |
| ENEMY_AI | 22.99 | 70.00 | 105 | 754 |
| ENEMY_GOAL | 8.45 | 22.20 | 152 | 3380 |
| MARKERS | 12.25 | 18.70 | 95.40 | 1550 |
| FAMILIAR | 17.80 | 70.30 | 163 | 941 |
| SKILLS | 5.99 | 2.40 | 84.90 | 1452 |
| QUESTS | 0.73 | 0.50 | 22.80 | 91.80 |
| SANCTUARY | 31.67 | 72.60 | 93.50 | 347 |
| MIST | 0.48 | 1.40 | 1.80 | 92.00 |
| NET | 15.48 | 7.50 | 435 | 4835 |
| LOOT | 5.39 | 0.80 | 53.80 | 1682 |
| OTHER | 0.70 | 2.00 | 8.60 | 36.30 |
| COMMAND | 12.50 | 0.00 | 513 | 2134 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `InstanceCleaner.tick` (CLEANUP) | 3412 | 2584 | 757 | 37279 |
| `DungeonBuilder.tick` (BUILD) | 3412 | 2054 | 602 | 146159 |
| `RunApplier.build : InstanceChunks.force (chunks forcés, chargés tout de suite)` (BUILD) | 30 | 701 | 23368 | 133813 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 10236 | 108 | 10.56 | 321 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 8575 | 73.62 | 8.59 | 3407 |
| `NetServer (écouteur de partie)` (NET) | 2640 | 47.28 | 17.91 | 4091 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 60 | 42.64 | 711 | 5437 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 3712 | 35.18 | 9.48 | 155 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 2640 | 32.84 | 12.44 | 1492 |
| `MarkerService (écouteur de partie)` (MARKERS) | 2640 | 30.98 | 11.74 | 1532 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 3412 | 29.43 | 8.62 | 135781 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 5837 | 28.84 | 4.94 | 3380 |
| `Familiars.tick` (FAMILIAR) | 1920 | 25.55 | 13.31 | 926 |
| `SkillService (écouteur de partie)` (SKILLS) | 2640 | 19.18 | 7.26 | 1052 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 10560 | 18.39 | 1.74 | 1588 |
| `tick de TrapCoreEntity` (MARKERS) | 23436 | 9.24 | 0.39 | 14.50 |
| `HudSender (écouteur de partie)` (NET) | 2640 | 5.55 | 2.10 | 431 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 5298 | 4.82 | 0.91 | 116 |
| `MistTravel.tick` (MIST) | 3412 | 1.58 | 0.46 | 92.00 |
| `QuestService.tick` (QUESTS) | 3412 | 1.32 | 0.39 | 82.20 |
| `CombatEvents (événements)` (COMBAT) | 9773 | 1.28 | 0.13 | 7.80 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 4493 | 1.22 | 0.27 | 8.60 |
| `QuestService (écouteur de partie)` (QUESTS) | 2640 | 1.18 | 0.45 | 90.40 |
| `RunApplier.build : PreparedDungeon.prepare (plan et gabarits)` (BUILD) | 30 | 0.93 | 30.91 | 65.10 |
| `SpellLab.tick` (OTHER) | 3412 | 0.91 | 0.27 | 10.40 |
| `CombatTracker.tickLeftovers` (COMBAT) | 3412 | 0.90 | 0.26 | 6.80 |
| `autres écouteurs de partie` (OTHER) | 2640 | 0.85 | 0.32 | 22.40 |
| `ContentService.tick` (OTHER) | 3412 | 0.64 | 0.19 | 26.70 |
| `SkillEvents (tick serveur)` (SKILLS) | 3412 | 0.63 | 0.18 | 6.20 |
| `SkillEvents (événements)` (SKILLS) | 1338 | 0.62 | 0.47 | 10.80 |
| `TrapPreviews.tick` (MARKERS) | 3412 | 0.35 | 0.10 | 2.90 |
| `MistTravel (événements)` (MIST) | 106 | 0.06 | 0.59 | 3.70 |
