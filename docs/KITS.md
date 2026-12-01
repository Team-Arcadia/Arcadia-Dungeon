# Format des kits (schéma 2)

Un kit est un datapack : un manifeste dans `data/<namespace>/dungeon_kit/<nom>.json` et ses structures dans `data/<namespace>/structure/`.

Exemple complet : le kit de test `arcadia_dungeon:test`, produit par `tools/kit/generate_test_kit.py`. Premier vrai kit jouable : `arcadia_dungeon:sanctum`, voir [Kit sanctum](#kit-sanctum). La méthode et ses origines sont dans [GENERATION.md](GENERATION.md).

Le schéma 2 ajoute les [marqueurs](#marqueurs) typés. Un kit en schéma 1 se lit toujours : son objet `markers` y tient lieu de `points` et il n'a aucun marqueur typé.

## Grille

| Règle | Valeur |
|---|---|
| Cellule | 16 × 16 × 16 |
| Taille d'une pièce | en cellules, `[x, y, z]` |
| Sol d'une porte | y = 4 dans la cellule |
| Ouverture | blocs 5 à 10 le long du mur, 5 de haut |

Le kit doit fermer lui-même ses pièces : rien ne doit donner sur le vide.

## Manifeste

```json
{
  "schema_version": 2,
  "version": 2,
  "generation": {
    "min_pieces": 12, "max_pieces": 24, "min_boss_depth": 5,
    "min_level": -1, "max_level": 2, "max_radius": 12
  },
  "pieces": [
    {
      "id": "corridor_straight",
      "structure": "arcadia_dungeon:test/corridor_straight",
      "kind": "corridor",
      "role": "combat",
      "weight": 20,
      "max_count": 0,
      "size": [1, 1, 1],
      "exits": [
        { "side": "north", "cell": [0, 0, 0] },
        { "side": "south", "cell": [0, 0, 0] }
      ],
      "points": { "wave_spawns": [[7, 5, 7]] },
      "markers": [
        { "id": "arrows", "type": "arrow_trap", "pos": [0, 6, 7], "facing": "east" }
      ]
    }
  ]
}
```

| Champ | Valeurs |
|---|---|
| `kind` | `start`, `corridor`, `junction`, `room`, `vertical`, `antechamber`, `boss`, `dead_end` |
| `role` | `combat` (défaut), `trap`, `rest`, `treasure`, `boss` |
| `weight` | chance relative d'être tirée |
| `max_count` | exemplaires par donjon, 0 pour illimité |
| `points` | `player_spawns`, `wave_spawns`, `boss_spawns`, `chests`, en blocs locaux (s'appelle `markers` en schéma 1) |
| `markers` | liste de marqueurs typés (schéma 2), voir [Marqueurs](#marqueurs) |

## Obligations (vérifiées au chargement)

- Au moins une pièce `start` (avec un point `player_spawns`), une `antechamber` et une `boss`.
- `antechamber` : exactement deux sorties ; la salle de boss se branche sur la seconde.
- `boss` et `dead_end` : exactement une sortie.
- Au moins un `dead_end` de 1 × 1 × 1 avec `max_count` à 0.
- Chaque sortie est sur le bord de sa pièce.
- Les marqueurs respectent les règles de [Validation](#validation).

Un kit invalide est ignoré, avec la raison dans le journal du serveur.

## Seeds

La même seed, le même kit et le même algorithme donnent le même donjon. Changer l'ordre, le poids ou la liste des pièces change les donjons : augmenter alors `version`. Changer les marqueurs aussi : le test témoin `goldenMarkersDoNotDrift` le signale.

## Marqueurs

Un marqueur décrit ce qui vit dans une pièce pendant la partie : apparitions, coffres, repos, pièges, passages. L'éditeur de salles ([EDITEUR.md](EDITEUR.md), dans ArcadiaBuild) les pose ; ils s'écrivent aussi à la main.

```json
{
  "id": "vault_lever",
  "type": "lever",
  "pos": [4, 6, 7],
  "facing": "north",
  "params": {},
  "links": ["vault_door"]
}
```

| Champ | Règle |
|---|---|
| `id` | unique dans la pièce, `a-z`, `0-9`, `_`, 32 caractères au plus |
| `type` | un des types ci-dessous |
| `pos` | `[x, y, z]` en blocs locaux à la pièce (de 0 à taille - 1) |
| `box` | `{ "min": [x, y, z], "max": [x, y, z] }`, bornes comprises, à la place de `pos` pour les types à zone |
| `facing` | `north`, `east`, `south`, `west`, `up`, `down`, selon le type |
| `params` | paramètres typés du type ; ceux qui manquent prennent leur valeur par défaut |
| `links` | identifiants d'autres marqueurs de la même pièce |

Les durées s'écrivent en secondes (`*_seconds`). Les marqueurs subissent la même rotation que leur pièce : position, zone et orientation horizontale tournent comme les blocs de la structure (`up` et `down` ne bougent pas).

### Validation

Le kit entier est refusé, avec la pièce, le marqueur et la raison dans le journal, si :

- le type, un champ ou un paramètre est inconnu, ou une valeur est mal typée ou hors limites ;
- `pos` et `box` manquent ou sont là tous les deux, `box` est donné à un type ponctuel, ou `box.min` dépasse `box.max` ;
- la position sort de la pièce, ou une porte ou une fosse dépasse 1 024 blocs ;
- `facing` manque alors qu'il est obligatoire, ou est donné à un type qui n'en a pas l'usage ;
- deux marqueurs ont le même `id` ; un lien vise un `id` absent, le marqueur lui-même ou un type non accepté ;
- un levier ou une zone n'a aucun lien ; un piège `linked` n'est visé par aucune `trigger_zone` ; une vague `trigger: linked` n'est visée par aucun lien, ou `trigger: lever` par aucun levier (autres règles des vagues : EDITEUR.md) ; une zone vise un piège qui n'est pas `linked` ;
- un piège `trap` à famille `room` ou `hall` n'a pas de zone ; un piège facultatif (`chance` sous 1) porte ou reçoit un lien ;
- un piège, quel qu'il soit, est dans la pièce de départ, la salle de boss ou une pièce de repos ;
- un paramètre est écrit sans servir (`interval_seconds` d'un piège `linked`, `cooldown_seconds` d'une zone `once`) ;
- un coffre n'a ni `loot`, ni `loot_table`, ni `items`, ou a à la fois `loot_table` et `items` ;
- une pièce a à la fois des points `wave_spawns` et des `mob_spawn`, ou `boss_spawns` et `boss_spawn` ; un `boss_spawn` est hors d'une salle de boss.

### Apparitions, coffres, repos

| Type | Forme | `facing` | Paramètres (défaut) |
|---|---|---|---|
| `mob_spawn` | point | - | `group` : type de mob imposé à ce point (celui tiré pour la salle) ; `weight` 1 à 100 (1) |
| `boss_spawn` | point | - | aucun |
| `chest` | point | horizontal, facultatif | `loot` (facultatif) : table de butin du mod (`dungeon_chest_loot`, défaut `arcadia_dungeon:default`, voir BUTIN.md) ; `loot_table` : table vanilla, ou `items` : `[{ "item", "count" }]` (27 au plus, 1 à 64), facultatifs avec `loot` ; `style` (facultatif) : allure du coffre, `auto` (défaut), `common`, `rare`, `epic`, `legendary`, `boss` (voir BUTIN.md) |
| `rest_point` | point | - | `radius` 1 à 16 (4), `heal` 0 à 40 PV (2), `interval_seconds` (2), `safe` (true) |

- `mob_spawn` remplace les points `wave_spawns` : une pièce qui en a est une salle de combat. Le poids répète le point : le i-ème mob va au i-ème point de la liste ainsi répétée (avec `a` de poids 1 et `b` de poids 2 : `a`, `b`, `b`, `a`…).
- `boss_spawn` remplace `boss_spawns`.
- `chest` : au début de la partie, ce qui est à cet endroit (coffre vanilla de la structure, vidé, ou rien) devient le coffre de donjon du mod `arcadia_dungeon:dungeon_chest`, orienté comme le coffre remplacé ou comme le marqueur, à l'allure choisie par `style`. Les objets du marqueur (`loot_table` ou `items`) sont tirés pour chaque joueur à sa première ouverture (graine : seed de la partie, position, joueur), avec son butin d'équipement, et montrés par l'écran de butin (BUTIN.md). Un coffre vanilla reste accepté dans les structures (anciens kits) : il est converti.
- `rest_point` : à chaque battement, soigne les joueurs à moins de `radius` blocs ; `safe` repousse les mobs de la partie qui s'approchent.

### Pièges

| Type | Forme | `facing` | Paramètres (défaut) |
|---|---|---|---|
| `arrow_trap` | point | obligatoire | `trigger` `cyclic` ou `linked` (`cyclic`), `interval_seconds` (2), `damage` 0,5 à 40 (4), `speed` 0,5 à 4 (1,6) |
| `spike_trap` | point ou zone | - | `trigger` `step`, `cyclic` ou `linked` (`step`), `damage` 0,5 à 40 (6), `delay_seconds` 0 à 10 (0,5), `interval_seconds` (3) |
| `trap` | point ou zone | horizontale (nord) | `kind`, `trigger`, `telegraph_seconds`, `arm_seconds`, `cooldown_seconds`, `once`, `power`, `length`, `radius`, `offset_seconds`, `chain_seconds`, `disarmable`, `pool`, `chance` : voir [PIEGES.md](PIEGES.md) |
| `fire_jet` | point | obligatoire | `trigger` `cyclic` ou `linked` (`cyclic`), `duration_seconds` 0,25 à 10 (1,5), `interval_seconds` (4), `length` 1 à 8 (3), `damage` 0 à 40 (2) |
| `pit` | point ou zone | - | `trigger` `step` ou `linked` (`step`), `delay_seconds` 0 à 10 (1), `restore_seconds` (10 ; 0 : jamais) |

Déclenchement :

- `cyclic` : tous les `interval_seconds`, en permanence.
- `linked` : par une `trigger_zone` qui le vise. Une plaque de pression de la structure n'est qu'un décor : c'est la zone qui compte.
- `step` : un joueur met le pied dans la zone du piège ; le coup part après `delay_seconds`, puis le piège se réarme après `interval_seconds`.

Effets :

- `arrow_trap` : tire une vraie flèche depuis le bloc du marqueur (un distributeur dans le mur, par exemple), non ramassable ; ses flèches sont retirées en fin de partie.
- `spike_trap` : la zone est celle où se tiennent les pieds des joueurs (le bloc au-dessus du sol) ; blesse ceux qui y sont au moment du coup. Un déclic prévient pendant le délai.
- `fire_jet` : flammes sur `length` blocs devant le marqueur pendant `duration_seconds` ; met en feu et blesse.
- `pit` : la zone est le sol qui s'effondre quand un joueur s'y tient ; le kit construit le fond de la fosse dessous, dans la pièce. Le sol revient après `restore_seconds`, jamais sur un joueur.

### Passages

| Type | Forme | `facing` | Paramètres (défaut) | `links` |
|---|---|---|---|---|
| `hidden_door` | point ou zone | - | `layer_seconds` 0,05 à 5 (0,25), `close_after_seconds` (0 : reste ouverte), `sound` : identifiant de son (`minecraft:block.piston.contract`) | - |
| `lever` | point | facultatif | aucun | `hidden_door`, `trap`, `wave_trigger` ; au moins un |
| `trigger_zone` | point ou zone | - | `once` (true), `cooldown_seconds` (2, avec `once: false`) | `hidden_door`, pièges `linked`, `wave_trigger` ; au moins un |
| `wave_trigger` | point ou zone | - | `group` : type de mob (celui tiré pour la salle), `count` 1 à 20 (3) ; facultatifs : `entries`, `mode`, `trigger`, vagues, flux continu, `radius`, `per_player`, `depth_scaling` (voir [EDITEUR.md](EDITEUR.md#apparition-des-ennemis)) | `mob_spawn` (sinon sa zone ou son point) ; autre `wave_trigger` (lancé quand tous ses mobs sont morts) |

- `hidden_door` : les blocs de la zone, mémorisés au début, disparaissent couche par couche depuis le haut avec le son à chaque couche, puis réapparaissent depuis le bas. Une couche ne se referme jamais sur un joueur : elle attend. Les blocs ne préviennent pas leurs voisins : rien ne se casse autour.
- `lever` : un levier vanilla réel, à poser dans la structure ; sinon il est posé, orienté par `facing` (horizontal : sur un mur, `up` : au sol, `down` : au plafond). En mode aventure, le clic sur un levier marqué est autorisé explicitement. Abaissé, il ouvre ses portes ; relevé, il les referme. Tout ce qui le bascule compte (son état est lu dans le monde).
- `trigger_zone` : un joueur qui a les pieds dans la zone déclenche ses liens : ouvre les portes, arme les pièges, lance les vagues.
- `wave_trigger` : se déclenche une fois par partie. Sans paramètre nouveau : une seule vague, comme avant. Avec : entrées (ennemi, nombre, niveau), plusieurs vagues ou flux continu, déclencheur propre (`room`, `lever`, `cleared`), zone au sol et mise à l'échelle (EDITEUR.md, « Apparition des ennemis »). Ses mobs sont suivis et retirés en fin de partie comme les renforts du boss, sans compter dans la salle.

### Exemple : le caveau du kit de test

```json
"markers": [
  { "id": "vault_door", "type": "hidden_door",
    "box": { "min": [6, 5, 8], "max": [9, 8, 8] }, "params": { "layer_seconds": 0.3 } },
  { "id": "vault_lever", "type": "lever", "pos": [4, 6, 7], "facing": "north", "links": ["vault_door"] },
  { "id": "vault_chest", "type": "chest", "pos": [7, 5, 10], "facing": "north",
    "params": { "loot_table": "minecraft:chests/simple_dungeon" } }
]
```

### Exemple : plaque piégée, embuscade, fosse et repos

```json
"markers": [
  { "id": "plate", "type": "trigger_zone", "box": { "min": [7, 5, 7], "max": [8, 5, 8] },
    "links": ["flames", "ambush"] },
  { "id": "flames", "type": "fire_jet", "pos": [15, 5, 7], "facing": "west",
    "params": { "trigger": "linked", "length": 6 } },
  { "id": "left", "type": "mob_spawn", "pos": [2, 5, 12] },
  { "id": "right", "type": "mob_spawn", "pos": [13, 5, 12], "params": { "weight": 2 } },
  { "id": "ambush", "type": "wave_trigger", "pos": [8, 5, 12],
    "params": { "group": "minecraft:skeleton", "count": 4 }, "links": ["left", "right"] },
  { "id": "spikes", "type": "spike_trap", "box": { "min": [3, 5, 3], "max": [5, 5, 4] },
    "params": { "damage": 4, "delay_seconds": 0.4 } },
  { "id": "fall", "type": "pit", "box": { "min": [10, 4, 2], "max": [12, 4, 4] },
    "params": { "restore_seconds": 8 } },
  { "id": "campfire", "type": "rest_point", "pos": [8, 5, 2], "params": { "radius": 3 } }
]
```

### En partie

À la construction, les pièges à famille sont tirés selon la seed (`TrapDraw`), puis les marqueurs sont tournés avec leur pièce, menés en coordonnées du monde et enregistrés dans l'instance (`world.InstanceMarkers`). Au début de la partie, `marker.MarkerService` en tire les mécanismes : il mémorise les blocs des portes et des fosses, remplit les coffres et pose les leviers manquants, puis les fait vivre à chaque tick, sur le serveur seul. Les présences sont examinées tous les 5 ticks, sans allocation au tick. Un mécanisme en erreur est mis hors service et la partie continue. À la fin, les flèches sont retirées ; les blocs partent avec le nettoyage de l'instance. Effets : sons et particules vanilla sobres, aucun nouveau message réseau.

## Kit sanctum

Premier kit jouable, dans la DA « Magie et mécanique » : sanctuaire arcano-mécanique ancien (deepslate et blackstone polis, cuivre ciré et oxydé, vitraux rétroéclairés, lanternes sur chaînes, améthyste, eau et lave en accents). Blocs vanilla 1.21.1. Le donjon `arcadia_dungeon:sanctum` (`data/arcadia_dungeon/dungeon/sanctum.json`) l'utilise et le hub le propose ; le kit et le donjon `test` restent ceux des tests.

```powershell
python tools/kit/generate_sanctum_kit.py   # structures data/arcadia_dungeon/structure/sanctum/*.nbt et dungeon_kit/sanctum.json
```

Le script construit chaque pièce avec des outils communs (coque avec portes au contrat et cadres, maçonnerie, pilastres à applique, corniche, chemins de sol, lustres, lanternes suspendues, vitraux, piliers) et un hasard seedé par pièce pour les détails. Il s'arrête à la première faute :

- portes : sol plein, ouverture de 6 × 5 vide, montants et linteau pleins, sur le bord de la pièce ;
- traversée à pied de porte à porte (hauteur 2, marche d'un bloc, place pour sauter), portes cachées fermées puis ouvertes ;
- étanchéité : l'air accessible ne sort que par les portes ;
- lumière : propagation de la lumière de bloc dans la pièce seule, au moins 8 sur toute case où l'on se tient (marches et dalles comptées comme opaques) ;
- supports (lanternes, bougies, cristaux, leviers) et fluides (aucune source ne coule) ;
- marqueurs (règles ci-dessus, positions accessibles, coffre sur un bloc de coffre) ;
- déterminisme : le kit est construit deux fois, octets comparés.

| Pièce | Genre, rôle | Taille | Contenu |
|---|---|---|---|
| `entrance` | départ, repos | 1 | vitrail rétroéclairé, moteur de cristal, trois portes |
| `hall_straight`, `hall_crystal`, `hall_turn` | couloirs | 1 | voûte à arcs ; vitrines de géode ; angle à engrenage |
| `hall_junction`, `hall_cross` | jonctions | 1 | console mécanique ; rotonde au pilier de cristal |
| `hall_stairs` | vertical | 1 × 2 × 1 | deux volées, palier, passerelle haute, lustre |
| `hall_pillars`, `lava_bridges`, `flooded_hall`, `gallery` | salles de combat | 1 | piliers ; passerelles sur la lave ; eau éclairée par le fond et cascade ; tribunes de tireurs |
| `engine_hall` | salle de combat | 2 × 1 × 1 | cuves de lave vitrées, pistons, volants |
| `arrow_gallery` | couloir piège | 1 | galerie des rouages : arc entre bobines, pistons muraux chaînés, piège de couloir tiré (lame, scie, vapeur, piston) |
| `pit_hall` | salle piège | 1 | quatre dalles piégées tirées selon la seed (chaînes, broyeur, faille, bobines ; tourelle ou boulons sur la grande), fosse sur lit de piques, bouches de vapeur, tourelle de cristal, embuscade |
| `vault` | trésor (cul-de-sac) | 1 | mur fissuré ouvert au levier, coffre sur socle d'or |
| `fountain` | repos | 1 | bassin, colonne de cristal, bancs, `rest_point` |
| `antechamber` | antichambre, repos | 1 | colonnade, braseros d'âmes, grande porte, `rest_point` |
| `arena` | boss | 2 × 1 × 2 | balcon, grand escalier, arène en contrebas, murs de lave vitrés, piliers pour se couvrir |
| `shrine`, `collapsed`, `archive` | culs-de-sac | 1 | oratoire ; éboulis ; archives avec coffret |

Pièges tirés selon la seed (version 3 du kit, [PIEGES.md](PIEGES.md#pièges-des-donjons-générés)) : emplacements facultatifs `corridor` dans les couloirs et jonctions, `room` dans les salles à piliers, aux passerelles et inondée, `hall` aux tribunes et dans la salle des machines ; le script vérifie que chaque emplacement est praticable (sol dessous, deux blocs d'air) et qu'une ligne de couloir n'est coupée par aucun bloc, et qu'aucun piège n'est au départ, chez le boss ou au repos.

Contrôles en jeu : `core` `SanctumKitTest` (1 000 seeds, toutes les pièces tirées) et GameTests `SanctumGameTests` (kit et donjon chargés et proposés, chaque pièce dans les quatre rotations avec ses marqueurs sur leurs blocs, 12 donjons construits, reliés et étanches, mécanismes démarrés). Visite en images : `./gradlew :neoforge:runSelfTest --offline -Pselftest=sanctum` (captures dans `run/selftest/selftest-shots`, une sélection dans [images/sanctum](images/sanctum)).

| | |
|---|---|
| ![Départ](images/sanctum/depart.jpg) | ![Passerelles sur la lave](images/sanctum/combat-passerelles.jpg) |
| ![Salle inondée](images/sanctum/combat-inondee.jpg) | ![Fosses](images/sanctum/piege-fosses.jpg) |
| ![Flèches](images/sanctum/piege-fleches.jpg) | ![Caveau ouvert](images/sanctum/tresor.jpg) |
| ![Fontaine](images/sanctum/repos.jpg) | ![Antichambre](images/sanctum/antichambre.jpg) |
| ![Arène](images/sanctum/arene.jpg) | |

## Actes

Un kit peut imposer une structure en actes (facultatif ; un kit sans `acts` s'assemble exactement comme avant, mêmes donjons pour les mêmes seeds). Le chemin principal est alors posé acte par acte, étape par étape (`core/generation/ActAssembler`, appelé par `DungeonAssembler.assemble`), avec retour en arrière quand une pièce ne trouve pas sa place ; `Layout.actOf(index)` donne l'acte de chaque pièce.

```json
"acts": [
  { "id": "threshold", "sequence": [ { "slot": "gate" }, { "slot": "liaison", "count": [1, 2] }, { "slot": "signature" } ] }
],
"forbidden_links": [ ["mine", "ledge"] ],
"pieces": [ { "id": "...", "act": "threshold", "slot": "liaison", "style": "hall", "group": "threshold_passage", "directed": false } ]
```

| Champ | Règle |
|---|---|
| `acts[].sequence` | étapes dans l'ordre du chemin ; chaque étape pose `count` pièces (entier ou `[min, max]`, 12 au plus, défaut 1) tirées par poids parmi les pièces de l'acte dont le `slot` est celui de l'étape (`slot` : un nom ou une liste) |
| `forbidden_links` | paires de `style` qui ne se touchent jamais par une porte |
| pièce `act`, `slot` | acte et emplacement ; `act` vide seulement pour une pièce `side` commune |
| pièce `style` | famille de décor, pour `forbidden_links` |
| pièce `group` | variantes de décor d'une même pièce : jamais deux à la suite (ni deux pièges, ni deux repos) tant qu'un autre choix existe |
| pièce `directed` | la 1re sortie est toujours l'entrée et la 2e la suite du chemin (escaliers, salles signature) ; pour `start`, la 1re est la suite |

Obligations vérifiées au chargement : chaque acte a une étape `signature` obligatoire ; la première étape du premier acte pose la pièce `start`, la dernière du dernier acte la pièce `boss`, précédée d'une étape de pièces de rôle `rest` ; une pièce du chemin a au moins deux sorties ; les sorties qui ne servent ni d'entrée ni de suite sont fermées par une pièce `slot: "side"` à une seule sortie, de l'acte ou commune (salle secrète, trésor, alcôve) ; le Créateur refuse le mode manuel pour un kit à actes.

## Kit peaks

Kit du donjon des Cimes ([CIMES.md](CIMES.md)) : 42 pièces en 5 actes (`threshold`, `galleries`, `heart`, `ascent`, `summit`), une salle signature par acte (`hall_of_colossi`, `great_shaft`, `great_forge`, `cloud_ledge`, `summit_arena`), repos avant le mini-boss et avant le boss, montée réelle d'acte en acte, toute pièce `side` porte un coffre (un fragment seul ne suffit pas : il ne récompense qu'une fois par joueur). Marqueurs propres : `fragment`, `decor`, `collapse`, piège `rockfall` (CIMES.md). Blocs vanilla, plus les deux blocs de filon du mod `arcadia_dungeon:amber_vein` (lumière 12) et `amber_vein_dense` (lumière 14), seule source de lumière ambrée du kit.

Règles du kit, refusées par le générateur (`tools/kit/peaks/checks.py`) : pièges `rockfall` seulement (aucun mécanisme d'horlogerie) ; éboulements `collapse` dans 8 pièces au moins, dont la signature des Galeries, celle du Cœur et 2 pièces de l'Ascension, jamais au départ, au repos ni chez le boss, `clear_seconds` de 5 à 120 ; aucune lave à l'air libre (sous grille ou sous pierre) ; aucun bloc lumineux vanilla nu (froglight, shroomlight, verre teinté) ; lumière de 8 au moins partout où l'on marche.

```powershell
python tools/kit/generate_peaks_kit.py   # paquet tools/kit/peaks/, contrôles compris (portes, traversée, étanchéité, lumière, marqueurs, déterminisme)
```

Contrôles : `core` `PeaksKitTest` (400 seeds : actes dans l'ordre, signatures, repos, montée, aucune feuille sans coffre, raccords, déterminisme, toutes les pièces tirées), `PeaksHeightTest`, `PeaksToolingTest` ; GameTests `PeaksDungeonGameTests` ; captures `-Pselftest=cimes` (`-PcimesPieces=<ids>|all` pour les pièces seules).
