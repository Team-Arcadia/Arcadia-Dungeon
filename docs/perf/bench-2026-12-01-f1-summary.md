# Banc de charge : résultats bruts

Machine : Windows 11 amd64, 24 cœurs logiques, Java 21.0.10 (Java HotSpot(TM) 64-Bit Server VM), tas max 7980 Mo.

## Vue d'ensemble

| Scénario | Ticks | Mod moy. µs | Mod p95 | Mod p99 | Mod max | Plus long blocage du mod (ms) | Cause | Idem hors ticks à GC (ms) | Cause | Ticks à GC | Tick entier moy. ms | Tick entier max ms | Alloc. mod Ko/tick | Alloc. thread Ko/tick |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| a. repos : 20 joueurs, aucune partie | 602 | 4.82 | 11.40 | 25.00 | 234 | 0.15 | `MistTravel.tick` | 0.15 | `MistTravel.tick` | 1 | 0.34 | 10.55 | 0.05 | 94.61 |
| d0. pic : pose du lieu central (sanctuary place) | 42 | 1994 | 9672 | 33576 | 33576 | 30.44 | `commande : sanctuary place` | 30.44 | `commande : sanctuary place` | 0 | 2.98 | 36.68 | 188 | 509 |
| b. lieu central : 20 joueurs | 602 | 117 | 223 | 344 | 1032 | 0.87 | `tick de SanctuaryNpc (vanilla compris)` | 0.87 | `tick de SanctuaryNpc (vanilla compris)` | 0 | 0.40 | 2.92 | 15.61 | 62.90 |
| d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues) | 788 | 1822 | 5359 | 9954 | 119654 | 113 | `MarkerService (écouteur de partie)` (dans `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)`) | 113 | `MarkerService (écouteur de partie)` | 3 | 2.94 | 121 | 230 | 711 |
| c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers) | 1202 | 1385 | 2411 | 4117 | 9709 | 8.53 | `CombatTracker (écouteur de partie)` (dans `RunManager.tick (hors écouteurs)`) | 8.53 | `CombatTracker (écouteur de partie)` | 5 | 2.43 | 12.54 | 494 | 890 |
| d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts) | 228 | 2077 | 2861 | 3255 | 33075 | 16.86 | `commande : partie (créer, rejoindre, lancer, arrêter)` | 16.86 | `commande : partie (créer, rejoindre, lancer, arrêter)` | 3 | 3.29 | 49.94 | 189 | 1885 |
| d3. pic : salle de brume (MistHallBuilder.build) | 402 | 280 | 675 | 3057 | 42482 | 40.45 | `MistHallBuilder.build` | 3.19 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 2 | 0.50 | 43.14 | 67.79 | 176 |
| d4. pic : reconstruction du lieu central (sanctuary rebuild) | 62 | 124 | 34.60 | 3408 | 3408 | 3.02 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 3.02 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 0 | 0.30 | 3.72 | 18.24 | 62.64 |
| e. fuite : 30 cycles création → fin (4 joueurs) | 8764 | 434 | 2625 | 3099 | 7512 | 6.73 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 6.53 | `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` | 23 | 0.81 | 86.63 | 92.38 | 628 |

## a. repos : 20 joueurs, aucune partie

- avant : entités 20 (mod 0), chunks chargés 1793, chunks forcés ou tenus 1, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 1802, tickets forcés 1
- après : entités 20 (mod 0), chunks chargés 1802, chunks forcés ou tenus 1, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.79 | 1.20 | 3.40 | 28.60 |
| BUILD | 0.87 | 1.60 | 5.50 | 23.00 |
| CLEANUP | 0.09 | 0.20 | 0.40 | 2.10 |
| COMBAT | 0.28 | 0.60 | 1.50 | 9.10 |
| MARKERS | 0.55 | 1.00 | 2.90 | 22.40 |
| SKILLS | 0.23 | 0.40 | 1.00 | 8.70 |
| QUESTS | 0.32 | 0.60 | 1.40 | 10.50 |
| MIST | 0.98 | 1.40 | 7.50 | 152 |
| OTHER | 0.72 | 1.30 | 3.00 | 17.80 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `MistTravel.tick` (MIST) | 602 | 0.59 | 0.98 | 152 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 602 | 0.52 | 0.87 | 23.00 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.47 | 0.79 | 28.60 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.23 | 0.39 | 18.20 |
| `SpellLab.tick` (OTHER) | 602 | 0.22 | 0.37 | 9.60 |
| `ContentService.tick` (OTHER) | 602 | 0.21 | 0.35 | 11.00 |
| `QuestService.tick` (QUESTS) | 602 | 0.19 | 0.32 | 10.50 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.17 | 0.28 | 9.10 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.14 | 0.23 | 8.70 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.10 | 0.17 | 6.40 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.05 | 0.09 | 2.10 |

## d0. pic : pose du lieu central (sanctuary place)

- avant : entités 23 (mod 3), chunks chargés 2702, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 2761, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2702, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.70 | 1.60 | 2.10 | 2.10 |
| BUILD | 1046 | 3208 | 12284 | 12284 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.20 |
| COMBAT | 0.47 | 1.10 | 4.90 | 4.90 |
| MARKERS | 0.69 | 1.20 | 8.80 | 8.80 |
| SKILLS | 0.31 | 0.70 | 2.00 | 2.00 |
| QUESTS | 0.25 | 0.60 | 1.00 | 1.00 |
| SANCTUARY | 219 | 704 | 1577 | 1577 |
| MIST | 0.62 | 1.40 | 1.50 | 1.50 |
| OTHER | 0.61 | 1.50 | 1.60 | 1.60 |
| COMMAND | 725 | 0.00 | 30445 | 30445 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 42 | 43.94 | 1046 | 12284 |
| `commande : sanctuary place` (COMMAND) | 1 | 30.44 | 30445 | 30445 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 60 | 9.12 | 152 | 888 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 42 | 0.03 | 0.70 | 2.10 |
| `MistTravel.tick` (MIST) | 42 | 0.03 | 0.62 | 1.50 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 45 | 0.02 | 0.53 | 6.10 |
| `CombatTracker.tickLeftovers` (COMBAT) | 42 | 0.02 | 0.37 | 1.20 |
| `SpellLab.tick` (OTHER) | 42 | 0.01 | 0.35 | 0.90 |
| `SkillEvents (tick serveur)` (SKILLS) | 42 | 0.01 | 0.28 | 1.00 |
| `ContentService.tick` (OTHER) | 42 | 0.01 | 0.25 | 0.80 |
| `QuestService.tick` (QUESTS) | 42 | 0.01 | 0.25 | 1.00 |
| `TrapPreviews.tick` (MARKERS) | 42 | 0.01 | 0.12 | 0.40 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.00 | 1.37 | 2.70 |
| `InstanceCleaner.tick` (CLEANUP) | 42 | 0.00 | 0.05 | 0.20 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.50 | 1.10 |

## b. lieu central : 20 joueurs

- avant : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 2562, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.43 | 0.70 | 1.20 | 3.60 |
| BUILD | 0.40 | 0.60 | 1.20 | 7.70 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 3.00 |
| COMBAT | 0.18 | 0.30 | 0.60 | 1.30 |
| MARKERS | 0.32 | 0.50 | 1.00 | 10.00 |
| SKILLS | 0.14 | 0.20 | 0.40 | 0.70 |
| QUESTS | 0.11 | 0.20 | 0.50 | 3.10 |
| SANCTUARY | 115 | 221 | 342 | 1030 |
| MIST | 0.42 | 0.70 | 1.40 | 22.20 |
| OTHER | 0.38 | 0.70 | 1.70 | 3.30 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1806 | 68.96 | 38.18 | 868 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 602 | 0.26 | 0.43 | 3.60 |
| `MistTravel.tick` (MIST) | 602 | 0.25 | 0.42 | 22.20 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 602 | 0.24 | 0.40 | 7.70 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 602 | 0.13 | 0.21 | 4.00 |
| `SpellLab.tick` (OTHER) | 602 | 0.12 | 0.20 | 1.70 |
| `ContentService.tick` (OTHER) | 602 | 0.11 | 0.18 | 3.10 |
| `CombatTracker.tickLeftovers` (COMBAT) | 602 | 0.11 | 0.18 | 1.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 602 | 0.08 | 0.14 | 0.70 |
| `QuestService.tick` (QUESTS) | 602 | 0.07 | 0.11 | 3.10 |
| `TrapPreviews.tick` (MARKERS) | 602 | 0.06 | 0.10 | 9.80 |
| `InstanceCleaner.tick` (CLEANUP) | 602 | 0.03 | 0.05 | 3.00 |

## d1. pic : création de 5 parties à la suite (génération, pose, entrée, premières vagues)

- avant : entités 23 (mod 3), chunks chargés 2562, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 8276, tickets forcés 17
- après : entités 228 (mod 202), chunks chargés 8276, chunks forcés ou tenus 164, niveaux 3, emplacements 8

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 10.78 | 17.30 | 27.40 | 4466 |
| BUILD | 697 | 3100 | 4435 | 57392 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.30 |
| COMBAT | 77.64 | 54.90 | 152 | 24199 |
| ENEMY_AI | 389 | 3023 | 4430 | 15087 |
| ENEMY_GOAL | 91.48 | 326 | 2353 | 15733 |
| MARKERS | 106 | 147 | 570 | 55455 |
| FAMILIAR | 168 | 554 | 1254 | 31902 |
| SKILLS | 18.06 | 20.60 | 50.00 | 8222 |
| QUESTS | 8.15 | 0.70 | 1.10 | 5650 |
| SANCTUARY | 118 | 192 | 343 | 4451 |
| MIST | 0.59 | 1.90 | 2.90 | 8.40 |
| NET | 67.50 | 30.20 | 148 | 44870 |
| LOOT | 16.97 | 2.90 | 11.70 | 11652 |
| OTHER | 0.73 | 1.80 | 2.80 | 36.10 |
| COMMAND | 52.29 | 0.00 | 0.00 | 41205 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 788 | 492 | 624 | 113329 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 6916 | 290 | 41.86 | 28632 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 2364 | 93.04 | 39.36 | 4338 |
| `Familiars.tick` (FAMILIAR) | 522 | 83.18 | 159 | 27383 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 5006 | 72.87 | 14.56 | 15737 |
| `MarkerService (écouteur de partie)` (MARKERS) | 607 | 72.65 | 120 | 54152 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 607 | 57.71 | 95.08 | 24186 |
| `RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)` (BUILD) | 5 | 52.50 | 10500 | 41791 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 1044 | 49.20 | 47.13 | 6830 |
| `NetServer (écouteur de partie)` (NET) | 607 | 44.91 | 73.98 | 24512 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 41.21 | 8241 | 66439 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 4217 | 19.22 | 4.56 | 3646 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 2428 | 13.37 | 5.51 | 5013 |
| `SkillService (écouteur de partie)` (SKILLS) | 607 | 12.74 | 21.00 | 27395 |
| `tick de TrapCoreEntity` (MARKERS) | 5846 | 9.85 | 1.69 | 301 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 788 | 8.49 | 10.78 | 57995 |
| `HudSender (écouteur de partie)` (NET) | 607 | 8.28 | 13.65 | 3639 |
| `QuestService (écouteur de partie)` (QUESTS) | 607 | 6.30 | 10.37 | 5648 |
| `RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)` (BUILD) | 5 | 4.52 | 904 | 3239 |
| `CombatEvents (événements)` (COMBAT) | 4057 | 3.07 | 0.76 | 30.40 |
| `SkillEvents (événements)` (SKILLS) | 584 | 1.29 | 2.20 | 646 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 1523 | 1.02 | 0.67 | 21.70 |
| `CombatTracker.tickLeftovers` (COMBAT) | 788 | 0.41 | 0.52 | 98.00 |
| `MistTravel.tick` (MIST) | 788 | 0.39 | 0.50 | 2.00 |
| `SpellLab.tick` (OTHER) | 788 | 0.26 | 0.33 | 6.00 |
| `SkillEvents (tick serveur)` (SKILLS) | 788 | 0.20 | 0.25 | 13.30 |
| `ContentService.tick` (OTHER) | 788 | 0.18 | 0.23 | 1.50 |
| `autres écouteurs de partie` (OTHER) | 607 | 0.14 | 0.23 | 8.80 |
| `QuestService.tick` (QUESTS) | 788 | 0.13 | 0.16 | 1.00 |
| `TrapPreviews.tick` (MARKERS) | 788 | 0.08 | 0.10 | 0.50 |
| `MistTravel (événements)` (MIST) | 48 | 0.07 | 1.47 | 5.90 |
| `InstanceCleaner.tick` (CLEANUP) | 788 | 0.04 | 0.05 | 0.30 |

## c. charge : 5 parties x 4 joueurs (ennemis, vagues, pièges, boss, familiers)

- avant : entités 229 (mod 203), chunks chargés 8276, chunks forcés ou tenus 164, niveaux 3, emplacements 8
- pendant (maximum) : chunks chargés 8776, tickets forcés 17
- après : entités 288 (mod 247), chunks chargés 8776, chunks forcés ou tenus 164, niveaux 3, emplacements 8
- en fin de charge : 92 ennemis du mod, 10 familiers, 56 noyaux de pièges, 5 boss (5 en phase 2), 10 salles libérées en tout, 286 entités dans le niveau

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 7.16 | 14.90 | 26.00 | 59.30 |
| BUILD | 0.85 | 1.90 | 2.30 | 10.70 |
| CLEANUP | 0.05 | 0.10 | 0.20 | 0.30 |
| COMBAT | 37.12 | 43.90 | 204 | 8156 |
| ENEMY_AI | 936 | 1479 | 2157 | 4323 |
| ENEMY_GOAL | 121 | 620 | 1106 | 3529 |
| MARKERS | 40.77 | 82.90 | 117 | 838 |
| FAMILIAR | 168 | 357 | 512 | 3695 |
| SKILLS | 7.98 | 20.50 | 44.90 | 129 |
| QUESTS | 4.18 | 0.80 | 5.70 | 2422 |
| SANCTUARY | 41.34 | 90.60 | 153 | 308 |
| MIST | 0.76 | 2.30 | 3.30 | 10.20 |
| NET | 10.88 | 33.90 | 56.30 | 304 |
| LOOT | 9.07 | 2.90 | 16.50 | 5121 |
| OTHER | 0.82 | 1.80 | 3.70 | 25.50 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 104354 | 1047 | 10.04 | 3003 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 64472 | 146 | 2.26 | 1439 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 12020 | 119 | 9.86 | 490 |
| `Familiars.tick` (FAMILIAR) | 6010 | 82.66 | 13.75 | 7768 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 78083 | 75.74 | 0.97 | 506 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 3606 | 49.57 | 13.75 | 230 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 6055 | 36.83 | 6.08 | 5106 |
| `tick de TrapCoreEntity` (MARKERS) | 67312 | 25.70 | 0.38 | 22.20 |
| `MarkerService (écouteur de partie)` (MARKERS) | 6055 | 20.78 | 3.43 | 819 |
| `HudSender (écouteur de partie)` (NET) | 6055 | 12.87 | 2.13 | 267 |
| `GearEvents (événements)` (LOOT) | 166 | 9.35 | 56.33 | 5119 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 1202 | 8.52 | 7.09 | 8531 |
| `CombatEvents (événements)` (COMBAT) | 50232 | 7.42 | 0.15 | 47.20 |
| `SkillService (écouteur de partie)` (SKILLS) | 6055 | 6.16 | 1.02 | 7769 |
| `QuestService.onKill` (QUESTS) | 166 | 4.65 | 28.01 | 2422 |
| `SkillEvents (événements)` (SKILLS) | 6417 | 3.16 | 0.49 | 47.30 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 7161 | 2.36 | 0.33 | 44.60 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 24220 | 1.55 | 0.06 | 31.80 |
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 1202 | 1.02 | 0.85 | 10.70 |
| `MistTravel.tick` (MIST) | 1202 | 0.55 | 0.46 | 6.70 |
| `MistTravel (événements)` (MIST) | 655 | 0.36 | 0.55 | 6.90 |
| `SpellLab.tick` (OTHER) | 1202 | 0.36 | 0.30 | 4.70 |
| `CombatTracker.tickLeftovers` (COMBAT) | 1202 | 0.35 | 0.29 | 3.50 |
| `autres écouteurs de partie` (OTHER) | 6055 | 0.32 | 0.05 | 8.20 |
| `ContentService.tick` (OTHER) | 1202 | 0.30 | 0.25 | 24.60 |
| `SkillEvents (tick serveur)` (SKILLS) | 1202 | 0.27 | 0.22 | 1.80 |
| `NetServer (écouteur de partie)` (NET) | 6055 | 0.21 | 0.03 | 1.30 |
| `QuestService (écouteur de partie)` (QUESTS) | 6055 | 0.20 | 0.03 | 0.40 |
| `QuestService.tick` (QUESTS) | 1202 | 0.17 | 0.15 | 2.30 |
| `TrapPreviews.tick` (MARKERS) | 1202 | 0.11 | 0.09 | 2.00 |
| `RunEvents (événements)` (RUNS) | 166 | 0.09 | 0.52 | 7.40 |
| `InstanceCleaner.tick` (CLEANUP) | 1202 | 0.06 | 0.05 | 0.30 |

## d2. pic : fin et nettoyage des 5 parties (3 victoires, 2 arrêts)

- avant : entités 293 (mod 248), chunks chargés 8776, chunks forcés ou tenus 164, niveaux 3, emplacements 8
- pendant (maximum) : chunks chargés 8785, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.32 | 0.60 | 1.20 | 13.70 |
| BUILD | 1903 | 2808 | 3094 | 5000 |
| CLEANUP | 0.04 | 0.10 | 0.20 | 0.30 |
| COMBAT | 5.94 | 0.90 | 1.20 | 1279 |
| ENEMY_AI | 3.99 | 0.00 | 0.00 | 910 |
| ENEMY_GOAL | 0.95 | 0.00 | 0.00 | 218 |
| MARKERS | 1.32 | 1.00 | 1.80 | 216 |
| FAMILIAR | 0.31 | 0.00 | 0.00 | 69.60 |
| SKILLS | 4.72 | 0.50 | 0.80 | 1031 |
| QUESTS | 6.82 | 0.50 | 2.40 | 1512 |
| SANCTUARY | 35.53 | 71.40 | 89.30 | 338 |
| MIST | 0.41 | 1.20 | 1.40 | 6.80 |
| NET | 22.67 | 0.00 | 0.00 | 5169 |
| LOOT | 25.48 | 0.00 | 0.00 | 5809 |
| OTHER | 0.74 | 1.40 | 6.70 | 39.90 |
| COMMAND | 64.80 | 0.00 | 0.00 | 14775 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 228 | 434 | 1903 | 5000 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 5 | 14.78 | 2955 | 16856 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 684 | 8.10 | 11.84 | 314 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 180 | 5.81 | 32.27 | 2048 |
| `NetServer (écouteur de partie)` (NET) | 45 | 5.15 | 115 | 2523 |
| `QuestService (écouteur de partie)` (QUESTS) | 45 | 1.51 | 33.59 | 932 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 45 | 1.27 | 28.33 | 396 |
| `SkillService (écouteur de partie)` (SKILLS) | 45 | 1.03 | 22.89 | 386 |
| `MarkerService (écouteur de partie)` (MARKERS) | 45 | 0.19 | 4.26 | 43.40 |
| `MistTravel.tick` (MIST) | 228 | 0.09 | 0.41 | 6.80 |
| `CombatTracker.tickLeftovers` (COMBAT) | 228 | 0.08 | 0.34 | 4.40 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 228 | 0.07 | 0.32 | 13.70 |
| `SpellLab.tick` (OTHER) | 228 | 0.07 | 0.29 | 5.00 |
| `ContentService.tick` (OTHER) | 228 | 0.06 | 0.28 | 15.50 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 228 | 0.06 | 0.27 | 4.30 |
| `SkillEvents (tick serveur)` (SKILLS) | 228 | 0.05 | 0.20 | 1.90 |
| `QuestService.tick` (QUESTS) | 228 | 0.04 | 0.19 | 3.90 |
| `autres écouteurs de partie` (OTHER) | 45 | 0.04 | 0.86 | 13.90 |
| `TrapPreviews.tick` (MARKERS) | 228 | 0.02 | 0.11 | 2.60 |
| `HudSender (écouteur de partie)` (NET) | 45 | 0.02 | 0.33 | 2.40 |
| `InstanceCleaner.tick` (CLEANUP) | 228 | 0.01 | 0.04 | 0.30 |

## d3. pic : salle de brume (MistHallBuilder.build)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 2714, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.16 | 0.30 | 0.70 | 5.50 |
| BUILD | 153 | 650 | 3015 | 3193 |
| CLEANUP | 0.03 | 0.10 | 0.10 | 0.20 |
| COMBAT | 0.18 | 0.40 | 1.00 | 4.60 |
| MARKERS | 0.20 | 0.40 | 1.10 | 5.40 |
| SKILLS | 0.11 | 0.20 | 0.50 | 1.90 |
| QUESTS | 0.10 | 0.20 | 0.50 | 4.10 |
| SANCTUARY | 25.33 | 37.80 | 87.50 | 307 |
| MIST | 0.24 | 0.50 | 1.40 | 8.10 |
| OTHER | 0.22 | 0.40 | 1.10 | 7.80 |
| COMMAND | 101 | 0.00 | 0.00 | 40447 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 402 | 61.60 | 153 | 3193 |
| `MistHallBuilder.build` (COMMAND) | 1 | 40.45 | 40447 | 40447 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 1206 | 10.17 | 8.43 | 267 |
| `MistTravel.tick` (MIST) | 402 | 0.10 | 0.24 | 8.10 |
| `CombatTracker.tickLeftovers` (COMBAT) | 402 | 0.07 | 0.18 | 4.60 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 402 | 0.06 | 0.16 | 5.50 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 402 | 0.06 | 0.15 | 3.60 |
| `SpellLab.tick` (OTHER) | 402 | 0.06 | 0.14 | 4.90 |
| `SkillEvents (tick serveur)` (SKILLS) | 402 | 0.04 | 0.11 | 1.90 |
| `QuestService.tick` (QUESTS) | 402 | 0.04 | 0.10 | 4.10 |
| `ContentService.tick` (OTHER) | 402 | 0.03 | 0.07 | 2.90 |
| `TrapPreviews.tick` (MARKERS) | 402 | 0.02 | 0.06 | 1.80 |
| `InstanceCleaner.tick` (CLEANUP) | 402 | 0.01 | 0.03 | 0.20 |

## d4. pic : reconstruction du lieu central (sanctuary rebuild)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 2531, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 0.11 | 0.20 | 0.40 | 0.40 |
| BUILD | 96.50 | 0.40 | 3024 | 3024 |
| CLEANUP | 0.02 | 0.10 | 0.10 | 0.10 |
| COMBAT | 0.21 | 0.20 | 5.20 | 5.20 |
| MARKERS | 0.28 | 0.30 | 6.80 | 6.80 |
| SKILLS | 0.11 | 0.20 | 1.90 | 1.90 |
| QUESTS | 0.06 | 0.10 | 0.20 | 0.20 |
| SANCTUARY | 20.54 | 31.70 | 94.20 | 94.20 |
| MIST | 0.16 | 0.30 | 0.70 | 0.70 |
| OTHER | 0.18 | 0.30 | 0.90 | 0.90 |
| COMMAND | 5.82 | 0.00 | 361 | 361 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 62 | 5.98 | 96.50 | 3024 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 183 | 1.27 | 6.96 | 84.20 |
| `commande : sanctuary rebuild` (COMMAND) | 1 | 0.36 | 361 | 361 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 65 | 0.01 | 0.21 | 5.90 |
| `MistTravel.tick` (MIST) | 62 | 0.01 | 0.16 | 0.70 |
| `CombatTracker.tickLeftovers` (COMBAT) | 62 | 0.01 | 0.13 | 0.50 |
| `SpellLab.tick` (OTHER) | 62 | 0.01 | 0.12 | 0.50 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 62 | 0.01 | 0.11 | 0.40 |
| `SkillEvents (tick serveur)` (SKILLS) | 62 | 0.01 | 0.09 | 0.30 |
| `CombatEvents (événements)` (COMBAT) | 3 | 0.01 | 1.67 | 4.70 |
| `ContentService.tick` (OTHER) | 62 | 0.00 | 0.06 | 0.40 |
| `QuestService.tick` (QUESTS) | 62 | 0.00 | 0.06 | 0.20 |
| `TrapPreviews.tick` (MARKERS) | 62 | 0.00 | 0.05 | 0.40 |
| `SkillEvents (événements)` (SKILLS) | 3 | 0.00 | 0.57 | 1.50 |
| `InstanceCleaner.tick` (CLEANUP) | 62 | 0.00 | 0.02 | 0.10 |

## e. fuite : 30 cycles création → fin (4 joueurs)

- avant : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- pendant (maximum) : chunks chargés 3918, tickets forcés 17
- après : entités 23 (mod 3), chunks chargés 2531, chunks forcés ou tenus 17, niveaux 3, emplacements 3
- bilan : entités, tickets forcés, niveaux et emplacements revenus au départ ; chunks chargés 2531 → 2531 (déchargement laissé à Minecraft)
- tables internes : aucune table n'a grandi

| Sous-système | moy. µs/tick | p95 | p99 | max |
|---|---|---|---|---|
| RUNS | 1.02 | 2.20 | 4.50 | 448 |
| BUILD | 364 | 2535 | 3030 | 6727 |
| CLEANUP | 0.03 | 0.10 | 0.10 | 0.30 |
| COMBAT | 3.60 | 2.60 | 79.20 | 1282 |
| ENEMY_AI | 9.59 | 52.10 | 81.40 | 2866 |
| ENEMY_GOAL | 2.59 | 0.30 | 40.70 | 1273 |
| MARKERS | 4.93 | 10.30 | 34.40 | 1437 |
| FAMILIAR | 6.84 | 27.20 | 93.80 | 1552 |
| SKILLS | 2.19 | 0.80 | 5.50 | 982 |
| QUESTS | 0.40 | 0.20 | 1.50 | 455 |
| SANCTUARY | 25.36 | 39.50 | 76.70 | 355 |
| MIST | 0.15 | 0.30 | 0.80 | 50.10 |
| NET | 5.07 | 1.90 | 19.20 | 2388 |
| LOOT | 2.14 | 0.40 | 2.40 | 1519 |
| OTHER | 0.27 | 0.50 | 3.10 | 46.00 |
| COMMAND | 5.79 | 0.00 | 0.00 | 3034 |

| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |
|---|---|---|---|---|
| `DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)` (BUILD) | 8764 | 3185 | 363 | 6727 |
| `tick de SanctuaryNpc (vanilla compris)` (SANCTUARY) | 26292 | 222 | 8.45 | 319 |
| `tick des ennemis du mod (EnemyEntity, vanilla compris)` (ENEMY_AI) | 9474 | 79.03 | 8.34 | 2827 |
| `commande : partie (créer, rejoindre, lancer, arrêter)` (COMMAND) | 60 | 50.77 | 846 | 5105 |
| `NetServer (écouteur de partie)` (NET) | 2640 | 39.36 | 14.91 | 1209 |
| `tick de FamiliarEntity (vanilla compris)` (FAMILIAR) | 3840 | 33.80 | 8.80 | 150 |
| `MarkerService (écouteur de partie)` (MARKERS) | 2640 | 32.09 | 12.15 | 1431 |
| `CombatTracker (écouteur de partie)` (COMBAT) | 2640 | 29.23 | 11.07 | 1294 |
| `Familiars.tick` (FAMILIAR) | 1920 | 26.10 | 13.59 | 1532 |
| `EnemyCombatGoal.tick` (ENEMY_GOAL) | 5979 | 22.72 | 3.80 | 948 |
| `butin, coffres, économie (écouteurs de partie)` (LOOT) | 10560 | 18.76 | 1.78 | 1436 |
| `SkillService (écouteur de partie)` (SKILLS) | 2640 | 17.76 | 6.73 | 1533 |
| `tick de TrapCoreEntity` (MARKERS) | 24128 | 9.31 | 0.39 | 37.50 |
| `RunManager.tick (hors écouteurs)` (RUNS) | 8764 | 8.93 | 1.02 | 1588 |
| `HudSender (écouteur de partie)` (NET) | 2640 | 5.06 | 1.92 | 97.90 |
| `tick des projectiles et zones (BoltEntity, HazardEntity)` (ENEMY_AI) | 5435 | 5.02 | 0.92 | 91.50 |
| `QuestService (écouteur de partie)` (QUESTS) | 2640 | 2.83 | 1.07 | 455 |
| `RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)` (BUILD) | 30 | 1.93 | 64.34 | 158 |
| `SpawnPreviews (tick et événements)` (MARKERS) | 9851 | 1.53 | 0.15 | 39.60 |
| `CombatTracker.tickLeftovers` (COMBAT) | 8764 | 1.28 | 0.15 | 15.70 |
| `MistTravel.tick` (MIST) | 8764 | 1.27 | 0.14 | 50.10 |
| `SpellLab.tick` (OTHER) | 8764 | 1.07 | 0.12 | 45.90 |
| `RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)` (BUILD) | 30 | 1.07 | 35.51 | 85.00 |
| `CombatEvents (événements)` (COMBAT) | 9861 | 1.01 | 0.10 | 6.40 |
| `SkillEvents (tick serveur)` (SKILLS) | 8764 | 0.83 | 0.09 | 2.90 |
| `autres écouteurs de partie` (OTHER) | 2640 | 0.77 | 0.29 | 14.80 |
| `QuestService.tick` (QUESTS) | 8764 | 0.68 | 0.08 | 19.20 |
| `SkillEvents (événements)` (SKILLS) | 1347 | 0.56 | 0.42 | 13.30 |
| `ContentService.tick` (OTHER) | 8764 | 0.50 | 0.06 | 7.40 |
| `TrapPreviews.tick` (MARKERS) | 8764 | 0.31 | 0.04 | 2.40 |
| `InstanceCleaner.tick` (CLEANUP) | 8764 | 0.23 | 0.03 | 0.30 |
| `MistTravel (événements)` (MIST) | 107 | 0.07 | 0.67 | 4.10 |
