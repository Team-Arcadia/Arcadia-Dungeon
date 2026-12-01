# HANDOFF F1 (perf thread principal) — à supprimer une fois repris

Branche `perf-f1-tick` (depuis 15264f2). Branche jetable `f1-bench-tmp` = mon travail + `bench-perf` fusionné (banc adapté
à la salle de brume étalée), pour mesurer seulement.

## Fait
- `world/WorldWork` : file commune, budget en temps par tick partagé à tour de rôle (`BuildBudget`, 2 ms, horloge lue
  toutes les 64 opérations), journal des pas > 20 ms.
- `world/InstanceChunks` : tickets de région asynchrones (niveau 31, forceTicks), `Hold.ready()` sans chargement
  bloquant (chunks + voisins directs), seulement les chunks des pièces, libération progressive (16/tick), compteur
  `heldChunks()`, purge des chunks forcés hérités dans la dimension des donjons au démarrage, `keepAwake()`.
  `force(box)` (atelier, bancs) garde les chunks forcés du jeu (chargement immédiat).
- `world/TemplatePlacement` : pose d'un gabarit bloc par bloc comme `placeInWorld` (même ordre, même graine de butin,
  eau), drapeaux sans voisins, passe des formes à la fin. Identique bloc pour bloc (GameTest `world`).
- `DungeonBuilder` (attente chunks, pose coupable au milieu d'une pièce, formes, délai max, avancement),
  `InstanceCleaner` (sections vides sautées, budget, fenêtres de 32 chunks, chunks rendus même en échec),
  `TemplateWork` (lieu central étalé ; atelier : pose immédiate mais sans voisins + vidage par sections).
- `RunApplier` : plan hors thread (`world/Planner`), avancement en barre d'action, prise des chunks des pièces.
- Salle de brume : plan hors thread, pose étalée, bâtie au démarrage, l'arrivée attend (<= 180 ticks) sinon annule.
- Mobs d'une salle : plafond + 5 par tick (`combat/SpawnQueue`) ; `EnemyCombatGoal` : chemin décalé par entité et non
  recalculé si la cible n'a pas bougé ; `RegentEntity.adds()` 1 fois/s ; `MistTravel` ne balaie plus une salle vide.

## Reste (BLOQUANT pour fusion)
- Suite complète : 12 GameTests de l'espace principal échouent (skills/familier/tourelle « aucun dégât »,
  `mobsTrackedByUuidInForcedChunks` « UUID suivi introuvable », `removedWithoutDyingNeverBlocks`,
  `talentsApplyInDungeonOnly`). Les lots world, creator, spawnwaves, enemies, mist, sanctuary, chests passent (hors
  `marksmanFanVolley`, déjà instable sur 15264f2). Piste : entités des chunks pris par ticket de région pas
  « accessibles/animées » comme avec des chunks forcés quand seuls des FakePlayer sont là. Essai à faire : dans
  `RunApplier.planned`, prendre aussi les chunks avec `setChunkForced` (comparer), ou attendre
  `level.areEntitiesLoaded(chunk)` dans `Hold.ready()`, ou vérifier l'ordre file de pose / `CombatSupport.enter`.
  Autre piste : `SpawnQueue` (5 mobs/tick) ou le premier chemin décalé (`EnemyCombatGoal.start`).
- Selftest `mist` et `creator` non lancés.

## Reprendre
`./gradlew build :neoforge:runGameTestServer --offline` (journal : grep « failed at »), puis le rapport.
