# Ennemis et boss du sanctuaire

Ennemis propres au mod, utilisés par le donjon `arcadia_dungeon:sanctum` (vagues des salles, marqueurs `mob_spawn` et
`wave_trigger` du kit, boss). Le donjon `test` garde ses mobs vanilla. Les ennemis du donjon des Cimes (écuyer,
porte-pavois, piquier, molosse, golem, capitaine à la bannière, champion en trois phases) suivent les mêmes règles et
sont décrits dans [CIMES.md](CIMES.md).

![Anticipation : alertes au sol des quatre rôles](images/enemies/ennemis-anticipation.png)

## Rôles

| Entité | Rôle | Attaques (anticipation → coup) |
|---|---|---|
| `sanctum_soldier` Soldat d'airain | mêlée | `strike` : bande courte devant lui ; `sweep` (après deux estocs) : disque autour de lui ; `combo` : trois coups, chacun annoncé par sa bande 7 ticks avant, le dernier plus large et plus lourd ; `bash` (cible à 3,5-7 blocs) : ligne tracée, charge au bouclier ; `parry` (juste après avoir été frappé) : garde qui ne garde que 20 % des coups de face, puis riposte annoncée (× 1,5 si une parade a réussi) |
| `sanctum_marksman` Arbalétrier à ressort | tireur, garde ~9 blocs | `shot` : ligne de visée figée sur la position de la cible, puis carreau sur cette ligne ; `fan` (en alternance avec le tir) : trois lignes ouvertes sur 30°, puis trois carreaux ; `retreat` (cible à moins de 4 blocs) : piège à ressort annoncé sous lui, bond en arrière, le piège claque 16 ticks après |
| `sanctum_arcanist` Arcaniste | lanceur, soutien | `glyph` : cercle sous la cible qui éclate 8 ticks après le geste ; `mend` : soigne un allié blessé (< 70 %) et lui donne une garde ; `seeker` (glyphe en recharge) : ligne violette, puis orbe lent qui s'infléchit vers la cible (angle borné, on le sème) ; `blink` (cible à moins de 3,5 blocs) : décharge annoncée sous lui et marque d'arrivée à 6 blocs, puis il disparaît |
| `sanctum_colossus` Colosse à vapeur | lent, charge | `charge` : ligne tracée, course droite, sonné s'il heurte un mur ; `wave` (charge en recharge) : cinq cercles en file qui éclatent l'un après l'autre (3 ticks d'écart) ; `stomp` : disque autour de lui ; `grab` (coup au sol en recharge) : bande courte, la cible est saisie, tenue 12 ticks puis projetée |
| `sanctum_regent` Gardien des rouages | boss | voir plus bas |

Règles communes :

- Trois temps : anticipation (la zone est annoncée au sol, la pose monte, les lueurs s'intensifient et tremblent à la
  fin), coup (3 ticks), reprise (l'ennemi est ouvert). Cible et point visé sont figés au début : sortir de la zone suffit
  à esquiver.
- Le serveur décide de tout. L'état visible passe par des données d'entité (attaque en cours, instant de départ,
  durées) et par deux entités sans sauvegarde : `hazard` (zone annoncée, disque ou bande) et `bolt` (trait). Aucun
  message réseau ajouté, protocole inchangé.
- Ne frappent que les joueurs que le combat autorise (ceux de leur partie), ni créatifs ni spectateurs.
- IA en goals : approcher ou garder sa distance, regarder, choisir une attaque prête (distance, ligne de vue, coup
  reçu, recharges, alternance), rester planté pendant l'attaque. Aucun coup sans alerte : chaque coup d'un
  enchaînement, chaque cercle d'une onde, le piège et l'atterrissage ont la leur.
- Animations par geste (`EnemyPoses`) lues des mêmes données d'entité : anticipation, coup, reprise, et pour les
  gestes à plusieurs temps (enchaînement, saisie, bond) une chronologie dérivée des constantes de l'entité.
- Sons vanilla choisis par rôle (métal, ressorts, améthyste, vapeur, cloches).

## Boss : Gardien des rouages

![Boss au repos](images/enemies/boss-repos.png)

| Attaque | Quand | Lecture |
|---|---|---|
| `slam` fracas | cible à 4,5 blocs | les deux bras levés, cercle de braises autour de lui |
| `charge` | cible à plus de 6 blocs, en vue | ligne tracée, course, sonné contre un mur |
| `volley` salve | en vue | 5 lignes de visée en éventail (7 en phase 2), puis autant de braises |
| `summon` appel | renforts < 3 | cercles de cuivre au sol, d'où sortent 2 soldats (et un arcaniste en phase 2) |
| `cross` croix des rouages | phase 2, cible à 7 blocs | quatre bandes de braises en croix, puis quatre en diagonale 14 ticks plus tard |
| `leap` bond | phase 2, cible à plus de 6 blocs, en vue | cercle de braises sous la cible, saut en cloche de 14 ticks, frappe à l'atterrissage |

Charge et salve alternent. Phase 2 au seuil du donjon (`phase_two.health_threshold`) en partie, à mi-vie hors partie :
onde de choc, plastrons ouverts sur le cœur, lueur rouge, et l'arène change : toutes les 5 s (`eruption`), une zone de
braises annoncée sous chaque joueur de l'arène et en 4 points au hasard, qui brûle 4 s (dégâts toutes les 10 ticks).
Un anneau de braises suit aussi chaque fracas. Barre de boss, intro caméra et grâce d'intro : celles du combat existant
(`CombatTracker`), qui donne aussi au boss l'étendue de sa salle.

![Phase 2 : arène embrasée](images/enemies/boss-phase2.png)

Renforts appelés en partie : suivis par le combat comme ceux de la phase 2 (`CombatTracker.summon`), retirés en fin de
partie ; hors partie, plafonnés à 5 ennemis autour de lui. Retiré sans mourir, le boss revient (règle du combat) ; trop
souvent, la partie s'arrête sans victoire.

## Données

`data/<ns>/dungeon_enemy/<entité>.json` (`schema_version` 1), identifiant du fichier = celui de l'entité, remplaçable
par datapack. Vie, dégâts, armure, vitesse, résistance au recul, portée de suivi, et par attaque : `windup_ticks`,
`recover_ticks`, `cooldown_ticks`, `range`, `radius`, `damage` (multiplicateur des dégâts d'attaque ; pour `mend`,
fraction de la vie soignée). Facultatifs : `xp` (orbes lâchés à la mort sous les coups d'un joueur, 0 à 1 000, 0 par défaut), `loot_chance`
(chance qu'un ennemi vaincu en partie fasse tirer son butin, 0 à 1, 1 par défaut) et, par attaque, `enabled` (faux :
l'IA ne la lance jamais). Bornes vérifiées (`core.enemy.EnemyParser`) ; minimums de sécurité : anticipation d'au moins
6 ticks (aucun coup sans alerte lisible), reprise d'au moins 26 ticks pour `combo`, 14 pour `wave` et `grab`, 16 pour
`leap` et `cross`, et aux Cimes 14 pour `barrage`, 12 pour `backstep`, 10 pour `pounce` et `shockwave` (leur suite
tombe pendant la reprise). Sans fichier valide, les valeurs de la classe Java
s'appliquent. Les vagues multiplient ensuite vie et dégâts ; le donjon fixe vie, dégâts et taille du boss, et sa
difficulté (`difficulty`) multiplie vie et dégâts de tous.

Réglables en jeu par les opérateurs (menu d'administration, section Ennemis, voir
[ADMINISTRATION.md](ADMINISTRATION.md)) : réglages gardés avec le monde, prioritaires sur le datapack. Les ennemis
d'une partie lisent les réglages figés au début de son combat (`EnemyBook`) : un réglage vaut pour les parties
suivantes. Les vagues multiplient ensuite vie et dégâts ; le donjon fixe vie, dégâts et taille du boss.

## Ennemis génériques (en données)

Un ennemi ou un boss neuf, sans classe Java : `data/<ns>/dungeon_custom_enemy/<id>.json` (`schema_version` 1), lu par
`core.enemy.custom.CustomEnemyParser`, réécrit à l'identique par `CustomEnemyWriter`. Sa clé d'ennemi, partout où un
id d'entité est attendu, est `custom:<id>` (par exemple `custom:arcadia_dungeon:astral_colossus`). Le rendu en données vient au lot suivant
(en attendant, l'entité n'est pas dessinée chez le client).

- **Obligatoires** : `name` (48 caractères au plus), `model` (modèle de l'Atelier), statistiques aux bornes des
  ennemis codés (`health`, `damage`, `armor`, `speed`, `knockback_resistance`, `follow_range`), `attacks`.
- **Corps** : `scale`, `box_width`, `box_height` comme un modèle personnalisé, et plafond effectif des génériques :
  `box_height × scale` ≤ 12 blocs, `box_width × scale` ≤ 6 (refus `custom_enemy_height` / `custom_enemy_width`).
- **`movement`** (facultatif) : `style` `melee` (avance jusqu'à `keep[1]`), `ranged` (garde `[keep[0], keep[1]]`,
  recule en dessous) ou `mixed` (distance de l'attaque la plus lourde) ; `keep` `[min, max]` entre 0 et 48 ;
  `strafe` ; `turn_speed` (degrés par tick, 1 à 180, 10 par défaut). Par défaut : corps à corps, `[0, 2]`.
- **`attacks`** : 1 à 12, ids `[a-z0-9_]` uniques. Chacune : `windup_ticks` (6 à 400), `recover_ticks` et
  `cooldown_ticks` (0 à 400), `range` `[min, max]` entre 0 et 48 ; facultatifs `action` (action composée publiée :
  ses formes de coup font les dégâts, multipliés par `damage` de l'ennemi ; sans action, coup au contact générique de
  rayon `radius`, 1,5 par défaut, et de multiplicateur `damage`, 1 par défaut), `weight` (1 à 100, tirage pondéré),
  `phases` (phases permises, 1 = la première ; toutes par défaut), `needs_sight`, `clip` (`attack_<id>` par défaut).
- **`boss`** (facultatif) : `bar` (`pink`, `blue`, `red`, `green`, `yellow`, `purple`, `white`), `intro_clip`,
  `phases` : jusqu'à 4 seuils `at` en ordre strictement décroissant dans ]0, 1[ (fraction de la vie), chacun avec
  `clip`, `clip_ticks` (40 par défaut quand `clip` est donné seul), `invulnerable_ticks` (0 à 400), `speed_factor` (0,25 à 4) et `reinforcements`
  (`entity`, `count`) : 8 renforts au plus par phase, 24 en tout.
- **Jugé par le serveur** (`CustomEnemyValidator.problems(définition, contenu)`) : modèle et actions publiés
  (`custom_enemy_model_missing`, `custom_enemy_action_missing`), renforts existants (`custom_enemy_entity_missing`)
  et jamais boss, ni le générique lui-même (`custom_enemy_entity_boss`) : pas de boucle de renforts. Côté serveur,
  `data.CustomEnemyContent` fournit ce contenu (`ModelStore`, actions publiées, `EnemyKey`). À la lecture des
  datapacks (`dungeon_custom_enemy`, lu avant les donjons), seules les règles internes et les renforts codés sont
  jugés : modèle et actions sont publiés avec le monde, après les datapacks.

**Entité** (`entity.enemy.CustomEnemyEntity`, type `arcadia_dungeon:custom_enemy`, petite taille de base) : un seul type
pour tous les génériques, la définition portée par la donnée synchronisée `DEF` (gardée en NBT, avec la phase). Taille
réelle par `box_width`/`box_height` et `scale` (comme un modèle personnalisé). Une entité sans définition valide est
retirée à son premier tick, avec une ligne de journal (`custom_enemy event=undefined`). En partie, la définition est
figée au début du combat comme les réglages des ennemis codés (`EnemyBook`).

- **Clé d'ennemi** (`entity.enemy.EnemyKey`) : `custom:<id>` pour un générique, l'id du type pour les autres. Elle sert
  aux donjons (boss, groupes, renforts : `custom:<id>` accepté par `DungeonValidator` et `GameContent`), à
  `MobSpawner` (qui pose `DEF` avant la préparation), aux réglages figés, aux quêtes `KILL`, au butin, aux crochets
  `enemy:custom:<id>@<attaque>` et aux liaisons `entity:` / `boss:`, et à `debug spawn custom <id>`.
- **IA** : tirage pondéré, par le hasard de l'entité, parmi les attaques prêtes (recharge finie, distance dans `range`,
  phase permise, vue si `needs_sight`) ; rien de prêt : il se déplace. `melee` avance jusqu'à `keep[1]` ; `ranged`
  avance au-delà de `keep[1]`, recule sous `keep[0]`, se décale de côté dans sa bande si `strafe` ; `mixed` prend la
  bande `range` de l'attaque la plus lourde parmi celles prêtes dans la seconde (sinon la plus proche de l'être).
  Rotation bornée à `turn_speed` degrés par tick.
- **Coup** : l'action de l'attaque part au tick 0 avec sa cible (crochet `enemy:custom:<id>@<attaque>`), rien de codé
  ne joue ; sans action (ou action refusée), coup au contact générique : bande annoncée au sol (portée `range[1]`,
  demi-largeur `radius`), puis coup devant lui. Le clip de l'attaque (`clip` ou `attack_<id>`) est porté au client
  par la donnée `MOVE_CLIP`.
- **Phases** : `phaseCount` = 1 + nombre de seuils. En partie, un boss qui a ses propres seuils (`ArcadiaBoss.threshold`)
  les fait passer avant celui du donjon : la phase 2 passe par le chemin de la partie (barre, effets et renforts du
  donjon), chaque phase y ajoute ses propres renforts (`CombatTracker.summon`, sans butin). Hors partie, il applique
  ses seuils lui-même et pose ses renforts (24 vivants au plus), non persistants et marqués de leur boss
  (`arcadia_dungeon_add_of`) : ils sont retirés avec lui (mort, essai nettoyé, déchargé) et au chargement s'il n'est
  plus là. Au passage : clip de phase pendant `clip_ticks`,
  invulnérabilité `invulnerable_ticks`, vitesse × `speed_factor`, liaison `boss:custom:<id>@phase<N>` jouée par le
  boss lui-même (une fois). Les phases ne reculent pas. Intro mise en scène si `intro_clip` est donné ; mort par
  l'effondrement habituel, victoire par `CombatBoss` inchangé. Un générique sans `boss` est un ennemi ordinaire
  (butin, pas de barre).
- **Rendu** (`client/entity/enemy/CustomEnemyRenderer`) : ni géométrie ni pose Java. Il cuit le modèle porté seul
  (`ModelLibrary.bakeStandalone`, os dans l'ordre de la définition, recuit quand le modèle change) et ne joue que des
  clips en données, dans cet ordre : état forcé (clip de phase comme `roar`, `intro_clip`), `death`, attaque (état
  `MOVE_CLIP`, puis `attackN` avec N = rang dans `attacks`), `hurt`, `walk`, `idle`. Sans clip : pose de repos et
  léger balancement de la racine (pas de statue figée) ; sans clip `death`, la bascule vanilla. Os `glow` en pleine
  lumière. Échelle par l'attribut vanilla `SCALE` (`scale` de la définition), ombre à l'échelle, distance de rendu
  d'au moins 128 blocs (`shouldRenderAtSqrDistance`). Modèle absent chez le client : rien n'est dessiné. À la
  publication d'un modèle personnalisé, l'Atelier signale les clips manquants (`idle`, `walk`, aucun clip d'attaque).
  Auto-test client : `-Pselftest=customenemy` (repos, marche, attaque, `roar`, mort, géant d'échelle 3 à 80 blocs).

### Créés dans le monde, exportés, administrés (lot L15)

- **Monde** : section `custom_enemies` de `serverconfig/arcadia_dungeon-content.json` (`{id: json}` au format
  `dungeon_custom_enemy`, 64 au plus). Branchée sur le registre par `DataRegistry.addLayer` : un id neuf est **créé**,
  un id du datapack est remplacé ; la suppression rend celui du datapack s'il existe, et elle est refusée
  (`custom_enemy_in_use`, liste des citants) tant qu'un donjon en vigueur ou un autre générique cite `custom:<id>` ;
  une partie déjà ouverte crée encore ses ennemis par sa copie figée. Au démarrage, les génériques du monde sont
  fusionnés **avant** le jugement des ennemis et donjons réglés (un donjon dont le boss est un générique du monde
  reste appliqué). Une définition qui viole les règles internes est écartée (non appliquée, gardée dans le fichier) et journalisée ; modèle et actions
  sont jugés à la publication (`CustomEnemyContent.problems`) et à l'usage. À l'usage, un modèle ou une action non publiés journalisent un avertissement (`dungeon_custom_enemy <id> : champ ...`), une fois par id et par champ.
- **Réseau** : `ContentAction` `SAVE_CUSTOM` (9), `DELETE_CUSTOM` (10), `TEST_CUSTOM` (11, ennemi d'essai devant
  l'opérateur, retiré seul) ; JSON de 8 192 caractères au plus pour `SAVE_CUSTOM` seulement (4 096 pour les autres
  genres, au décodage comme au serveur). `ContentState.customs` envoie les génériques aux admins (source `DATAPACK`,
  `OVERRIDDEN`, `CREATED` ou `SET_ASIDE`) et leurs clés `custom:<id>` rejoignent la liste des boss possibles. Aucune
  définition n'est envoyée aux joueurs : le rendu passe par les données d'entité (`DEF`, `MODEL`, `MOVE_CLIP`, échelle,
  boîte, phase). Protocole 40.
- **Droits** : `PacketGuard("content")` (fréquence) et administration, plus le nœud `arcadia_dungeon.enemies.edit`
  (par défaut : qui a `arcadia_dungeon.admin`). Refus : `admin event=custom_enemy_denied`. Le nœud est aussi exigé de
  l'auteur connecté pour l'annulation de l'historique et l'import d'un pack (`content_custom_denied`).
- **Coût** : `maxLiveCustomEnemiesPerRun` (section `performance` de `arcadia_dungeon-server.toml`, 8 par défaut, 1 à 64)
  génériques vivants au plus par partie, en plus de `maxLiveEnemiesPerRun` ; renforts et actions déjà bornés.
- **Donjons** : `boss.entity`, `mob_groups`, renforts et vagues acceptent `custom:<id>` ; le formulaire Donjons de
  l'administration propose les génériques parmi les boss.
- **Export / import** : la catégorie `ennemis` écrit aussi `dungeon_custom_enemy/` (même id ; sous un autre espace de
  noms, laissés de côté avec une note, et chaque donjon qui cite un générique est signalé :
  `export_dungeon_cites_custom`). Quand un générique cite une action publiée, les effets, actions composées et liaisons
  publiés sont écrits dans `dungeon_fx/<id>.json` ; l'import les publie (effets, puis actions, puis liaisons) avant les
  génériques. Notes : modèle de l'Atelier hors catégorie Modèles (`export_custom_enemy_model`), action introuvable
  (`export_custom_enemy_actions`). L'import lit les modèles d'abord, puis les génériques avant les donjons. Historique : genre `custom_enemy`
  (avant/après, annulable).
- **MCP** (`client/mcp/EnemyTools`, mêmes paquets donc mêmes droits) : `enemy_list`, `enemy_get`, `enemy_create`,
  `enemy_edit`, `enemy_delete`, `enemy_test`, `dungeon_set_boss` (voir [MCP.md](MCP.md)).
- **En jeu, sans MCP** : section **Génériques** du menu d'administration (`AdminCustomEnemiesView`, même paquet et
  mêmes droits). « Nouvel ennemi » ouvre une fiche : identifiant (fixé après le premier enregistrement), nom, modèle
  publié, PV, dégâts, vitesse, échelle, boîte (largeur ≤ 6, hauteur ≤ 12), mouvement (contact, distance, mixte),
  bouton Boss ; une ligne par attaque (identifiant, action composée, anticipation, portée max, poids, phases
  `1,2`, clip ; « + attaque », « - ») avec les clips publiés du modèle rappelés dessous ; pour un boss, une ligne par
  phase (seuil de PV, clip joué 40 ticks, invulnérabilité en ticks, renforts `clé*nombre, …`). Enregistrer, Supprimer (second clic),
  Faire apparaître. Les champs non montrés (armure, recul, expérience, garde, recharge…) sont gardés tels quels, ou
  pris par défaut pour une fiche neuve (`core/enemy/custom/CustomEnemyForm`). La validation reste celle du serveur.
- **Atelier** : menu En jeu > « Créer un ennemi avec ce modèle » ouvre cette fiche préremplie (modèle publié requis).
  Le volet Actions propose `enemy:custom:<id>@<attaque>` pour chaque attaque des génériques, et l'assistant de
  liaison des effets propose `custom:<id>` parmi les sujets `entity:` et `boss:`.
- **Pas encore fait** : choix d'un générique comme boss dans le Créateur (il n'a pas de choix de boss ; passer par la
  section Donjons ou un donjon modèle).

## Modèles et rendu

`tools/models/generate_enemy_models.py` produit pour chaque ennemi la texture 128 × 128, la source Blockbench
(`art/blockbench/sanctum_*.bbmodel`) et la géométrie Java (`client.entity.enemy.*Geometry`, fichiers générés). Os
communs lus par `EnemyPoses` (animations en code : marche, respiration, anticipation, coup, reprise, effondrement) ;
os lumineux dessinés dans une passe émissive. Effets (`client.fx.EnemyFx`, `HazardFx`) : alertes au sol, éclats,
braises, traits, morts, aura du boss en phase 2, avec le moteur `client.fx`.

## Déplacement des gros corps

Tous les ennemis utilisent `BigBodyNavigation`. Le jeu cherche un chemin pour une emprise de `floor(largeur + 1)`
cases posée à partir du bloc central, puis vise une demi-case à côté : un corps large (boîte réglée × échelle) ne
trouvait aucun chemin entre des piliers et restait planté. À partir de 2 blocs de large, l'emprise vaut `ceil(largeur)`
cases (au plus 6, décision Q2), centrée sur le corps, et le corps vise le centre de l'emprise de chaque nœud (tolérance 0,6 bloc,
pour ne pas couper les angles). La largeur est relue à chaque recherche. Sous 2 blocs, navigation du jeu inchangée.
Pour un gros corps seulement (2 blocs de large ou plus), si aucun chemin utile n'existe (aucun, ou qui finit loin de
la cible), que la cible est en vue et qu'il y a du sol devant (au plus 2 blocs plus bas), `EnemyCombatGoal` guide le
corps droit vers elle (consigne renouvelée chaque tick, arrêtée au bord d'un vide). Un gros corps de plus de 2 blocs
de haut monte au moins une marche d'un bloc. Les petits corps gardent la navigation et le pas du jeu (ils ne marchent
pas vers un joueur vu de l'autre côté d'un gouffre ; GameTest `smallEnemyDoesNotWalkIntoAGap`). Un plafond de 1,8 bloc a été essayé puis écarté : le chemin rase les obstacles et le corps
entier s'y accroche.

## Preuves

- GameTests `CustomEnemyGameTests` (`-Pgametests=customenemies`) : apparition par `custom:<id>` et retrait sans
  définition, tirage pondéré déterministe à graine fixe, tireur qui recule sous `keep[0]`, seuils 0,66 puis 0,33
  avec clip, invulnérabilité et renforts bornés, boss générique d'un donjon de test (ses seuils en partie, victoire à
  sa mort). JUnit `CustomEnemyParserTest`, `CustomEnemyHooksTest`.
- GameTest `BigEnemyNavGameTests` : salle 21 × 21 à quatre piliers 3 × 3, régent de 5,8 × 11,6 blocs au centre,
  joueur dans un coin ; le bord du corps arrive à moins de 2 blocs du joueur (`-Pgametests=enemies`).

- GameTests `EnemyGameTests` (apparition et données, alerte avant le coup, coup devant et pas derrière, esquive du
  glyphe, soin, carreau, charge et coup au sol, salve, appel, phase 2 et arène, fin des zones) et `EnemyRunGameTests`
  (le sanctum fait apparaître les ennemis du mod, mobs retirés sans bloquer, régent en phase 2, victoire à sa mort,
  régent retiré sans victoire).
- GameTests `EnemyPatternGameTests` : déclenchement par l'IA, alerte avant tout dégât, coup, recharge pour chaque
  geste ajouté. Espace `arcadia_dungeon_enemies` avec les deux autres classes : `-Pgametests=enemies`.
- Auto-test client `-Pselftest=enemies` : 10 captures (repos, anticipation, coup, mort, boss au repos, fracas, charge,
  salve, appel, phase 2 de nuit) ; `-Pselftest=enemymoves` : 22 captures, anticipation et coup de chaque geste ajouté.
