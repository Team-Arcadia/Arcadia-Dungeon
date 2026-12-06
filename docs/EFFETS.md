# Effets en données

Un effet est un fichier JSON (`schema_version: 1`) : des **calques** posés sur une **ligne de temps** en ticks.
Lu par `core/fx/FxEffectJson`, écrit par `FxEffectWriter`, rendu côté client par `DataFx` (aucune allocation par
image, niveau de détail selon la distance).

## Effet

| Champ | Rôle |
|---|---|
| `label` | nom affiché |
| `length` | durée d'un tour (ticks, ≤ 600) |
| `loop`, `life` | boucle, durée de vie totale en boucle |
| `seed` | graine (runes, éclairs, particules) |
| `color` | `"caster"` : teinte de la classe du lanceur par défaut |
| `motifs` | PNG en base64 (≤ 4, côté 8 à 128 en puissance de deux, ≤ 48 Kio) |
| `layers` | ≤ 32 calques |

## Calques

Types : `ring`, `runes`, `polygon` (`sides`, `step` pour les étoiles), `glyphs` (`text`), `motif` (`motif` = indice),
`wave`, `beam`, `sphere` (`mode` volume, shield, hex, shock ; un dôme = sphère à hauteur 0), `column` (`mode` flame,
beam, electric), `arc` (`sweep`), `lightning`, `particles` (`kind` spark, ember, shard, glyph, hexbit, puff ; `rate`,
`life`, `speed`, `gravity`), `light`, `shake`, `flash` (`ticks`), `sound` (liste blanche, `volume`, `pitch`), `image` (objet `image`, voir plus bas),
`trail` (ruban, objet `trail`, voir plus bas), `shape` (forme 3D) et `model` (modèle de l'Atelier), objet `shape`, voir
plus bas.

Communs : `start`, `end`, `repeat` + `every` (copies décalées), `seed`, `plane` (ground, wall, camera),
`tint` (inherit, fixed, caster), `segments`, `dash`.

## Émetteur libre et images (lot FX2, 04/12/2026)

Facultatifs, toujours en `schema_version: 1` : un effet sans ces objets se lit et se rend comme avant. Protocole réseau
en version 33.

`emitter` (calque `particles` seulement) : `shape` (point, line, circle, disc, sphere, cone, box ; défaut point),
`pitch` (-90 à 90, défaut 90 : vers le haut), `yaw` (-180 à 180, autour du regard du lanceur), `spread` (0 à 180 ;
bord exact du cône pour `cone`), `outward` (0 à 1, part tournée vers l'extérieur de la forme), `speed_var`,
`life_var`, `size_var`, `spin_var` (0 à 1), `drag` (0 à 0,5 par tick), `spin` (-45 à 45 degrés par tick), `size_end`
(0 à 4), `fade_in` (0 à 0,5), `fade_out` (0 à 1), `color_end` (`#RRGGBB`/`#AARRGGBB`), `burst` (0 à 128, au début
de chaque exemplaire), `facing` (camera, velocity, ground), `stretch` (0 à 8). Débit, vie, vitesse, gravité :
`rate`, `life`, `speed`, `gravity` du calque ; `size` = taille de la forme, `height` = hauteur de la boîte, `width` =
taille d'une particule. Budget : `rate × vie max (life × (1 + life_var)) + burst`, par exemplaire.

`image` (calques `image` et `particles` ; sur des particules, il suffit à rendre l'émetteur libre) : `motif` (rang
d'un motif de l'effet ; absent : forme intégrée), `sprite` (halo, ring, star, runes, sacred, gear, streak, flare,
shard, glyph, hex, cracks, smoke, shock, dot, rays ; défaut dot), `cols`, `rows` (1 à 16), `frames` (1 à cols ×
rows), `fps` (0 à 60 ; 0 : étalées sur la durée du calque ou la vie de la particule), `blend` (additive, normal),
`random` (première image tirée). Coût d'un calque image : 1 quad.

```json
{"type": "particles", "rate": 6, "life": 30, "speed": 0.42, "gravity": 0.02,
 "emitter": {"shape": "cone", "spread": 24, "color_end": "#ffff3010", "facing": "velocity", "stretch": 3},
 "image": {"sprite": "flare"}}
{"type": "image", "plane": "camera", "image": {"motif": 0, "cols": 4, "rows": 4, "fps": 10}}
```

Rendu (`client/fx/FxEmitters`, `FxMotifPass`) : réserve fixe de 1024 particules libres, 1280 quads d'image par image
(mélange normal puis additif, un appel par texture), rien au-delà de 96 blocs, rafale et débit réduits au loin.
Refus codés `fx_layer_field`, `fx_choice`, `fx_range`, `fx_motif_missing`, `fx_particles`. Preuves : JUnit
`FxEmitterTest`, auto-test `-Pselftest=fx` (`FxFreeScenario`, captures `fx2-*`).
Dans l'Atelier, le panneau du calque affiche un bandeau « Rafale ignorée » (rafale posée sur un calque qui n'émet pas de particules) et « Halo trop grand » (lumière au-delà de 12 blocs, ramenée au plafond).

![Effet libre en jeu](images/fx/fx2-monde-2.png)

## Trajectoires et traînées (lot FX2, 04/12/2026)

Facultatifs, toujours en `schema_version: 1` ; protocole réseau en version 34.

`path` (tout calque visible, pas les effets d'écran) : `points` (2 à 16 objets `{x, y, z}` en blocs, ±32 ; x à
droite, y en haut, z devant le lanceur), `smooth` (Catmull-Rom passant par les points), `closed`, `orient` (le calque
tourne avec la tangente : plan mur, sol), `target` (quand le jeu fournit une cible, l'axe z la vise et la courbe
s'étire pour que le dernier point la touche ; sinon la courbe part devant), `loops` (0,25 à 8 parcours par
exemplaire). La position suit la courbe en plus du décalage x, y, z du calque. Cible : un effet lié joué sur son
porteur (`feet`, `head`, `weapon`, `bone:`) reçoit le point de l'événement comme cible quand il en est loin ; la
commande `fx play` et les clips n'en ont pas. Préréglages de l'éditeur : droite, arc, orbite, spirale, hélice.

Calque `trail`, objet `trail` : `source` (`layer` : les positions passées du calque, trajectoire et clés ; `bone` : un
os du porteur), `bone`, `length` (2 à 40 ticks), `width_end` (part de la largeur de tête), `fade` (0 à 1),
`color_end`. Largeur de tête : propriété `width`. Coût : deux quads par tick de durée, 32 au plus. Os : posé par
l'animation dans l'aperçu d'Animer ; en jeu, relevé à chaque tick sur le porteur suivi ou le lanceur, os au repos
tourné avec le corps (l'animation en cours n'est pas suivie), sans porteur le ruban suit le calque.

```json
{"type": "trail", "path": {"points": [{"y": 1}, {"x": -1.5, "y": 4, "z": 3}, {"y": 1.2, "z": 7}],
  "smooth": true, "target": true}, "trail": {"length": 18, "width_end": 0.05, "color_end": "#00ff4010"}}
{"type": "trail", "trail": {"source": "bone", "bone": "blade_vein", "length": 12}}
```

Rendu : `client/fx/FxPaths` (repère, cible), `FxTrails` (ruban tourné vers l'œil, historique d'os par effet, un
seul os relevé par effet), rien d'alloué par image ; segments réduits au loin. Éditeur : sections « Trajectoire » et
« Traînée » du panneau Propriétés, courbe et poignées dans la vue (glisser : au sol à la hauteur du point, Maj : en
hauteur). Refus `fx_path_points`, `fx_trail_bone`, `fx_layer_field`. Preuves : JUnit `FxPathTest`, auto-test
`-Pselftest=fx` (`FxTrailScenario`).

![Comète en arc avec sa traînée, rubans en orbite et en hélice](images/fx/fx2-trajectoire-2.png)

![Trajectoire éditée dans l'Atelier, poignées](images/fx/fx2-atelier-trajectoire.png)

![Traînée d'os dans l'aperçu d'Animer](images/fx/fx2-animer-trainee.png)

## Formes 3D et modèles (lot FX2, 04/12/2026)

Facultatifs, toujours en `schema_version: 1` ; protocole réseau en version 35.

Calque `shape` : forme en volume. Calque `model` : un modèle de l'Atelier connu du client (modèle par défaut du mod ou
modèle personnalisé publié), par son id ; un id que le client ne connaît pas ne dessine rien et ne fait pas d'erreur
(repli silencieux), un id mal formé est refusé (`fx_shape_model`). Les deux prennent l'objet `shape` :

| Champ | Rôle |
|---|---|
| `form` | `cube`, `crystal` (bipyramide), `torus` (anneau 3D), `cylinder` et `cone` (ouverts : tubes de lumière), `tornado` (entonnoir tordu qui ondule), `cross` (trois plans debout croisés) ; calque `shape`, défaut `cube` |
| `model` | id du modèle, obligatoire pour un calque `model`, interdit ailleurs |
| `sides` | facettes autour (3 à 32, défaut 12) ; tube d'un anneau : la moitié, entre 4 et 8 |
| `tile_u`, `tile_v` | répétitions de la texture autour et en hauteur (1 à 8) |
| `scroll_u`, `scroll_v` | défilement de la texture, répétitions par seconde (-4 à 4) |
| `tilt_x`, `tilt_z` | inclinaisons fixes, degrés (-180 à 180) ; le cap est la propriété `rotation` |
| `spin_x`, `spin_y`, `spin_z` | rotations sur les trois axes, degrés par tick (-45 à 45) |
| `grow` | part de la durée de l'exemplaire pendant laquelle la forme jaillit (0 à 1, petit dépassement) |
| `count`, `array`, `spacing`, `stagger` | copies (1 à 16) en `circle` (rayon `spacing`, tournant avec `rotation`) ou en `line` (vers l'avant, écart `spacing`) ; `stagger` retarde la croissance de chaque copie |

Propriétés : `size` (rayon ou demi-côté ; échelle d'un modèle, 1 : taille réelle), `height` (hauteur des formes
hautes, 0 : deux fois la taille), `width` (épaisseur du tube d'un anneau 3D), `rotation`, `x`, `y`, `z`, `opacity`,
couleur. Texture d'une forme : l'objet `image` du calque (forme intégrée ou motif peint, planche animée comprise,
mélange additif ou normal) ; sans image, la forme est une lumière unie ombrée (bord lumineux, dessus plus clair).
Un modèle est centré sur le point du calque et garde sa texture ; la couleur du calque le teinte.

```json
{"type": "shape", "shape": {"form": "tornado", "tile_u": 2, "tile_v": 3, "scroll_v": -1.2, "grow": 0.25},
 "image": {"sprite": "streak"}, "keys": {"size": [{"t": 0, "v": 1.25}], "height": [{"t": 0, "v": 4.2}]}}
{"type": "shape", "shape": {"form": "crystal", "sides": 6, "count": 6, "spacing": 3, "stagger": 0.6, "grow": 0.3}}
{"type": "model", "shape": {"model": "chest_legendary", "count": 3, "spacing": 4.6, "spin_y": 2}}
```

Coût : facettes de la forme (cube 6, cristal 2 × `sides`, anneau `sides` × tube, cylindre et cône `sides`, tornade 4 ×
`sides`, plan croisé 3), multipliées pour une forme texturée par les coupes de la texture là où elle se répète
(`FxShape.pieces`), puis par `count` ; un modèle compte 32 par copie. Rendu (`client/fx/FxShapes`, `FxModelPass`) :
rien d'alloué par image, facettes réduites au loin (niveau de détail), lumière unie et atlas additif dans le lot des
effets (bloom), motifs et mélange normal par la passe des motifs (1280 quads) ; 48 copies de modèle par image au
plus, aucune au-delà de 48 blocs, maillage cuit une fois par id et recuit quand le modèle change. Éditeur : sections
« Forme » (forme ou modèle, texturée, facettes, répétitions, défilement) et « Rotation et copies » du panneau
Propriétés. Preuves : JUnit `FxShapeTest`, auto-test `-Pselftest=fx` (`FxShapeScenario`).

![Tornade, anneau 3D aux runes, cristaux en cercle, piques en ligne, cube, coffres en orbite](images/fx/fx2-formes-2.png)

![Les sept formes dans l'Atelier, section Forme](images/fx/fx2-atelier-formes.png)

## Modèles de départ et confort (lot FX2, 04/12/2026)

« Nouvel effet » propose, en plus de `empty`, `circle`, `burst` et `aura`, huit modèles sans cercle magique faits
des calques libres : `fire` (flammes, braises, fumée, lueur, en boucle), `ice` (couronne de cristaux 3D, cristal
central, éclats, onde, givre au sol), `lightning` (éclairs répétés, fissures, rayons, étincelles, éclair d'écran,
secousse), `heal` (deux rubans en hélice, étoiles qui montent, étoile de lumière), `impact` (onde, choc, fissures
ardentes, débris, poussière, secousse), `projectile` (boule, cœur, traînée et étincelles sur une trajectoire droite
qui vise la cible quand le jeu en fournit une, éclat posé à l'arrivée), `slash` (ruban en arc, fil de lame, éclat, étincelles), `smoke` (volutes, fumée sombre, voile au
sol, en boucle). Ils ne teintent pas à la couleur du lanceur. Code : `core/fx/FxStarters.java`.

« Tourner » (section Animé, calques qui ont une rotation) pose deux clés de rotation, 0 puis tours × 360°, linéaires
sur la durée du calque : sens horaire ou inverse, ½, 1, 2 ou 4 tours, ou arrêt. Un calque de moins de 20 ticks est
allongé à 20, et l'effet avec lui s'il le faut (message dans la barre d'état). Un calque d'un tick affiche
« Durée d'un tick : figé » sous son titre. MCP : `atelier_fx_set spin <tours>`. Code : `core/fx/FxSpin.java`.

« Ajouter un calque » ouvre d'abord les familles (Particules et images, Formes et volumes, Énergie et lumière, Écran et
son, puis Cercle magique), chacune ouvrant ses sortes. Le panneau Cercle se plie seul quand l'effet n'a aucun calque de
cercle et se déplie quand il en retrouve un. Preuves : JUnit `FxStartersTest`, auto-test `-Pselftest=fx`
(`FxStarterScenario`, captures en 1280 × 720 et 1920 × 1080, aucun bouton hors de l'écran).

![Feu](images/fx/fx2-depart-fire.png)

![Glace](images/fx/fx2-depart-ice.png)

![Impact](images/fx/fx2-depart-impact.png)

![Fumée](images/fx/fx2-depart-smoke.png)

![Menu Ajouter par familles](images/fx/fx2-atelier-ajouter.png)

![Tourner, en 1920 × 1080](images/fx/fx2-atelier-1080.png)

## Calques courts et lumière (lot L9, 05/12/2026)

- **Calques courts** : quand la ligne de temps est comprimée sur une action courte (`fit_time`, étirement < 1), le
  moteur ne l'échantillonne que tous les `1 / étirement` ticks. Un calque (ou un exemplaire `repeat`) est désormais
  tenu pour commencé dès que son début tombe dans l'intervalle franchi (`FxEffect.crossed(prevT, t, start, span)`) :
  il émet au moins une fois, le débit des particules est multiplié par les ticks de ligne franchis, et sons et éclairs
  d'écran ne sont plus sautés. La `burst` s'applique à tout calque de particules, avec ou sans émetteur libre.
- **Lumière** : un calque `light` est un halo face caméra en mélange additif. Taille bornée à `MAX_LIGHT_SIZE`
  (12 blocs, après l'échelle du contexte `fit`) ; somme d'alpha des halos d'une instance bornée à `MAX_LIGHT_ALPHA`
  (1,5) par image ; alpha multiplié par `clamp((distance - 0,5 taille) / (0,5 taille))` : la caméra à l'intérieur du
  halo ne voit plus un écran blanc. `FxEffectLimits.lightWarning` signale une taille au-delà du plafond
  (`fx_light_big`) sans refuser l'effet.

## Annonces, effets composés, contexte, préréglages (lot FX3, 04/12/2026)

**Annonces d'attaque.** Calque `zone` (famille « Composer ») : forme au sol qui se remplit avec `progress` (0 à 1).
Objet `zone` : `form` (`circle`, `cone`, `line`), `angle` (cône, 10 à 360°, 60 par défaut), `base` (opacité du fond
pas encore rempli, 0,3), `edge` (largeur du liseré, 0,1), `inner` (trou central d'un cercle ou d'un cône, 0 à 0,95),
`segments` (8 à 64, 40). Dimensions exactes en blocs : `size` est le rayon du cercle, la portée du cône, la longueur
de la ligne ; `width` la largeur de la ligne. Coût : 4 par segment (+2 pour un cône), 8 pour une ligne. Trois modèles
prêts dans « Nouvel effet » : `zone_circle` (rayon 4), `zone_cone` (6 blocs, 60°), `zone_line` (8 × 2) ; 40 ticks,
remplissage rouge de 0 à 34 puis éclair de frappe de 34 à 40, liés au contexte (ci-dessous). Code :
`core/fx/FxZone.java`, `core/fx/FxAnnounces.java`, `client/fx/FxZones.java`.

**Effets composés.** Calque `effect` : lance un autre effet connu (`spawn.fx`, livré ou publié) au début du calque
(`spawn.at` = `start`) ou à l'arrivée au bout de sa trajectoire (`end`). L'effet lancé part du point et de la
direction du calque à cet instant, garde la cible et le contexte du parent, et se dessine dans l'instance du parent
(aucune place de moteur en plus). Refus, au client comme au serveur, sur tout l'arbre : effet inconnu
(`fx_spawn_unknown`), cycle (`fx_spawn_cycle`), plus de 3 niveaux (`fx_spawn_depth`), plus de 32 lancements
(`fx_spawn_many`), coût, particules ou sons cumulés au-delà du budget d'un effet (`fx_spawn_cost`,
`fx_spawn_particles`, `fx_spawn_sounds`) ; republier un effet lancé qui casserait un parent publié est refusé
(`fx_spawn_breaks`). Code : `core/fx/FxCompose.java`, `client/fx/FxSpawns.java`, `model/FxStore.composition`.

**Échelle liée au contexte.** Champ de calque `fit` : `none` (défaut), `radius` ou `range`. Quand le jeu fournit le rayon
ou la portée (en blocs), un calque à trajectoire s'allonge pour que son point le plus éloigné tombe à cette distance
(sa taille reste), tout autre calque est mis à l'échelle pour que sa taille de départ l'égale : une zone de rayon
posé 4 jouée avec un rayon de 2,5 mesure 2,5 blocs. Repli 1 quand le jeu ne fournit rien, facteur 16 au plus. Champ d'effet `fit_time` : l'effet s'étire sur la durée de l'action
(facteur borné de 0,25 à 4), les effets lancés gardent leur propre rythme. Le jeu passe le contexte par `SkillFx`
(rayon et portée 0 à 64, durée 0 à 600 ticks, rien quand inconnu) ; commande `fx play <id> [rayon] [portée]
[durée]`. L'aperçu de l'Atelier simule rayon et portée (section « Contexte »), pas la durée. Aucune compétence,
aucun boss n'envoie encore de contexte : rien ne change tant qu'un effet n'est pas lié.

**Préréglages par calque.** « Ajouter un calque > Préréglages » insère, après le calque choisi, un calque tout fait :
`embers`, `heavy_smoke`, `impact_sparks`, `flames`, `magic_dust`, `frost_mist`, `shockwave`, `ground_cracks`,
`falling_shards`, `soft_glow`, `screen_shock`, `heat_haze` (déformation, voir plus bas). « Enregistrer le calque choisi… » le garde comme préréglage personnel `my:<nom>`
(effet d'un calque avec son motif, `config/arcadia_dungeon/atelier/fx_presets/`, 64 au plus, relu avec toutes les
bornes du format). MCP : `atelier_fx_preset` (`list`, `insert`, `save`, `delete`), `atelier_fx_set z:<nom>`,
`atelier_fx_choice` `zone_form`, `spawn_fx`, `spawn_at`, `fit`, `fit_time`, `atelier_fx_play` `radius`/`range`.
Code : `core/fx/FxLayerPresets.java`, `client/atelier/AtelierFxPresets.java`, `AtelierFxCompose.java`.

Les effets au format d'avant (sans ces champs) se lisent et se dessinent comme avant. Protocole réseau 36. Preuves :
JUnit `FxComposeTest`, auto-test `-Pselftest=fx` (`FxComposeScenario` : publication, refus d'un cycle et d'un effet
inconnu, contexte reçu, éditeur en 1280 × 720 et 1920 × 1080).

![Annonces cercle, cône et ligne liées au contexte](images/fx/fx3-zones.png)

![Salve : éclats lancés au bout des trajectoires](images/fx/fx3-compose.png)

![Annonce en cône dans l'Atelier](images/fx/fx3-atelier-zone.png)

![Menu des préréglages](images/fx/fx3-atelier-prereglages.png)

![Calque effet lancé à l'arrivée](images/fx/fx3-atelier-compose.png)

![Annonce en ligne, en 1920 × 1080](images/fx/fx3-atelier-1080.png)

## Aperçu en situation, vignettes, fichiers (lot FX3, 04/12/2026)

- **Cible d'aperçu** : bouton cible de la barre d'outils du mode Effets. Une silhouette rouge se pose au sol six blocs
  devant le mannequin (le lanceur, tourné vers +z) et se tire à la souris dans la vue (au sol, bornée à 48 blocs). Les
  trajectoires « vers la cible » s'y étirent ; sans portée simulée, les calques liés à la portée s'allongent jusqu'à
  elle. L'effet garde son cap pour que poignées et courbes restent justes. MCP : `atelier_fx_stage`.
- **Vignettes** : chaque ligne visible de la liste des effets montre jusqu'à trois calques dessinés (icône de leur
  sorte, teinte et opacité au temps de la boucle) et un trait de progression. Rien n'est dessiné hors de la liste
  visible, rien n'est lu du disque (un brouillon non ouvert montre sa version publiée).
- **Export, import** : menu Fichier. L'export écrit l'effet ouvert dans `<jeu>/arcadia_fx/<id>.json` (remplace un
  fichier du même nom) après relecture complète. L'import propose les fichiers de ce dossier seulement (64 au plus,
  nom assaini en `[a-z0-9_]`, liens ignorés, 256 Kio au plus), relit tout (format, bornes, composition) et ouvre une
  copie en brouillon, renommée `_2`, `_3`... si le nom est pris. MCP : `atelier_fx_file`.
- Changer d'effet ne vide plus que les particules de l'aperçu (posées sous le monde) ; celles du jeu restent.

## Déformation d'écran et lueurs (lot FX3, 04/12/2026)

**Calque `distort`** (famille « Écran ») : déforme l'image autour du point du calque, sans aucun quad (coût 0). Mode
`shock` (défaut) : onde de rayon `size` × `progress` et d'épaisseur `width` (blocs) qui pousse l'image vers
l'extérieur ; posée au sol (`plane` `ground`), elle s'aplatit à l'écran comme le sol vu en biais. Mode `heat` : disque
de rayon `size` où l'air tremble et monte. Force = `intensity` × `opacity`, 1 au plus (`fx_screen_strong` au-delà),
4 calques `distort` au plus par effet (`fx_distorts`) ; les deux refus valent au client et au serveur (même lecture du
format). La couleur ne compte pas. Les calques suivent trajectoire, `x`/`y`/`z` et échelle liée au contexte comme les
autres. Préréglages `screen_shock` (onde de 5 blocs en 16 ticks) et `heat_haze` (air qui tremble au-dessus du point).

**Rendu.** Passe d'écran du client (`shaders/post/fx.json`, `fx_composite`) : 4 sources à la fois, tous effets
confondus, les plus fortes gardées, ignorées au-delà de 64 blocs ou hors de l'écran ; tableaux fixes, aucune
allocation par image (`client/fx/FxDistort.java`, `FxPost.java`). L'onde de choc des effets codés passe par la même
passe (même allure qu'avant). Dans l'Atelier, la passe est jouée sur la vue du mode Effets, découpée à son cadre, et un
trait bleu léger montre où porte la déformation (aide d'édition, jamais en jeu) ; l'aperçu d'Animer ne la montre pas.

**Lueurs.** Le halo des effets est flouté à deux échelles (serré à 480 × 270, large à 240 × 135) et adouci sur les
pixels déjà clairs : la lumière se lit sur un sol sombre sans blanchir les zones claires.

**Coupures propres.** Options du hub : « Déformation » (0 à 100 %, 0 la coupe, `screenDistortion` dans
`arcadia_dungeon-client.toml`) et « Lueurs » (0 à 100 %, `glowIntensity`) ; « Effets d'écran » coupe tout. Sous un pack de
shaders (Iris, Oculus : API publique lue par réflexion, relue chaque seconde) les passes tournent après l'image finale
du pack ; API muette : lueurs, déformation et images d'impact coupées par prudence ([`SHADERS.md`](SHADERS.md)). Une chaîne qui ne compile pas ou lève une erreur en tournant est coupée
jusqu'au prochain rechargement des ressources (F3+T), avec une ligne au journal ; les effets du monde restent
visibles. L'Atelier dit pourquoi une déformation ne se voit pas. MCP : `atelier_fx_state.post` (`state` = `on`,
`off_option`, `shader_pack`, `failed` ; `distortion`, `glow`, `last_sources`, passes), `atelier_fx_help.distort`.

Les effets au format d'avant se lisent et se dessinent comme avant (seul le halo large s'ajoute aux lueurs). Preuves :
JUnit `FxDistortTest`, auto-test `-Pselftest=fx` (`FxDistortScenario` : effet publié joué, option à 0, pack de shaders
simulé, échec simulé de la passe puis rechargement, refus serveur d'une déformation trop forte et de 5 calques,
aperçu de l'Atelier déformé puis coupé).

![Onde de choc au sol : le dallage se plie au passage de l'anneau](images/fx/fx3-distorsion.png)

![Air qui tremble au-dessus d'une flamme](images/fx/fx3-distorsion-chaleur.png)

![Même instant, déformation coupée dans les options](images/fx/fx3-distorsion-coupee.png)

![Aperçu de l'Atelier : le mannequin tremble, traits bleus des zones](images/fx/fx3-atelier-distorsion.png)

## Actions composées et compositeur (lot FX3)

Format « action », exécution serveur, liaisons et éditeur : voir [ACTIONS.md](ACTIONS.md).

## Clés animées

`keys.<propriété>` = liste `{t, v, e?}` ; `e` ∈ step, linear, in, out, smooth, back. Propriétés : size, opacity,
rotation, height, x, y, z, width, progress, intensity, color (`#RRGGBB` ou `#AARRGGBB`).

## Validation

Bornes par champ puis budget : coût ≤ 2048, particules ≤ 512, 8 sons au plus, éclair d'écran ≤ 0,8, secousse ≤ 2,
10 ticks au moins entre deux effets d'écran. Chaque refus est un code `fx_*` traduit en fr/en.

## Publication

`FxUpload` (client → serveur, par morceaux, permission `MODELS_EDIT`) → `<monde>/arcadia_dungeon/effects/<id>.json`
avec historique ; manifeste SHA-256 sous la clé `fx/<id>`, cache client, `FxSync` à la demande.
Commande : `/arcadia_dungeon fx play|action|list|reset|reload`. Exemples livrés : `assets/arcadia_dungeon/arcadia_fx/`
(générés par `tools/fx/generate_fx_effects.py`). Captures : `docs/images/fx/`.

## Éditeur : mode Effets de l'Atelier (lot F2, 03/12/2026)

Quatrième mode de l'Atelier (bouton « Effets », touche de mode), le modèle ouvert sert de mannequin à l'aperçu.
Panneaux ancrables : **Effets** (liste, créer depuis un modèle de départ `empty`/`circle`/`burst`/`aura` ou un effet
livré, dupliquer, supprimer), **Calques** (ajouter par icône, réordonner, masquer, verrouiller), **Propriétés**
(curseurs, saisie au clic, choix, couleur par roue TSV, losange de clé par propriété animable), **Cercle**
(assembleur vu de dessus : pièces anneau, pointillé, runes, polygone, étoile, glyphes, motif, arc ; rayon tiré à la
souris), **Ligne de temps** (règle, barres de calque déplacées ou étirées, clés, courbe de la propriété suivie avec
ses losanges et le choix de l'adoucissement). Lecture, pause, boucle, vitesse ×0,25 à ×2 ; annuler/rétablir par
instantanés ; « Essayer en jeu » joue le brouillon aux pieds du joueur sur ce seul client puis rouvre l'Atelier.
Un calque **motif** se peint dans l'éditeur d'image existant (symétrie radiale 3 à 12 parts, `img.radial`), puis
« Appliquer au motif » le rend à l'effet. Brouillons : `config/arcadia_dungeon/atelier/fx/<id>.json`. Publication
par `FxUpload` (aucun paquet nouveau). Pilotage : outils `atelier_fx_*` (voir `MCP.md`). Le cœur des gestes est en
Java pur et testé (`FxEdit`, `FxPresets`, `RadialSymmetry`, `FxEditTest`). Preuve : `-Pselftest=fx`, captures
`fx-atelier-*`.

![Mode Effets : effet « cercle », calques, courbe du rayon](images/fx/atelier-cercle.png)

![Motif peint avec la symétrie radiale par 8](images/fx/atelier-motif.png)

![Motif rendu à l'effet, aperçu sur le mannequin](images/fx/atelier-motif-applique.png)

Restes : l'aperçu de la secousse d'écran n'est qu'un cadre qui tremble.

## Liaisons : un effet utilisable partout (lot F3, 03/12/2026)

Un effet publié (ou livré) s'attache aux moments du jeu par une **table des liaisons** (`core/fx/FxBindings`,
`FxBinding`), publiée comme un effet sous l'identifiant réservé `bindings` : mêmes paquets (`FxUpload`, `FxSync`),
même permission (`arcadia_dungeon.models.edit`), même manifeste (`fx/bindings`), même fichier
(`effects/bindings.json`) et même historique. `bindings` n'est jamais un nom d'effet. Protocole réseau en version 32.

```json
{"schema_version": 1, "bindings": [
  {"hook": "effect:arcadia_dungeon:bolt@1", "fx": "rune_burst", "mode": "replace", "at": "target"},
  {"hook": "entity:arcadia_dungeon:familiar", "fx": "class_aura", "at": "feet", "follow": true},
  {"hook": "trap:pendulum@active", "fx": "magic_circle", "at": "bone:blade"}
]}
```

Crochets (`<sorte>:<sujet>[@<moment>]`) :

| Crochet | Quand | Couvre |
|---|---|---|
| `effect:<effet codé>[@<phase>]` | l'effet codé est joué (toutes phases, ou une : 0 lancement, 1 impact, 2 fin...) | compétences, passifs, boss (`boss_spawn`, `boss_telegraph`, `boss_phase_two`, `boss_death`, intros), ennemis (`enemy_impact`), tourelle, familier, coffres (ouverture), personnages (`npc_greet`, `trade`), butin |
| `entity:<type>` / `@death` | aura permanente tant que l'entité est proche / à sa chute | ennemis, boss, personnages, familier, tourelle, mannequins, joueurs (`minecraft:player`) |
| `trap:<piège>` / `@telegraph`, `@active`, `@disarmed` | aura tant que le piège est armé / à l'annonce, au déclenchement, au désarmement | les onze pièges |
| `chest:<allure>` / `@open` | aura tant que le coffre est fermé / à son ouverture pour ce joueur | commun, rare, épique, légendaire, boss |
| `decor:<sorte>` | aura permanente | `chain`, `banner`, `embers`, `mist`, `vein` |

`mode` : `add` (défaut) ou `replace` (crochets `effect:` seulement : l'effet codé n'est pas joué). **Repli** : un
effet lié inconnu du client ne joue rien et ne remplace rien, l'effet codé revient. `at` : `target` (défaut, le point
de l'événement), `feet`, `head`, `weapon` (os d'arme ou de main droite, sinon devant la main droite),
`bone:<os>` (position de repos de l'os dans le modèle de l'Atelier qui habille l'entité, tournée avec le corps ; l'animation
en cours n'est pas suivie). `follow` : l'effet suit son porteur. Bornes : 256 liaisons, 4 par crochet, pas deux fois
le même effet sur un crochet ; refus codés `fx_bind_*` traduits.

**Clips d'animation** : l'événement « Effet » d'un clip accepte `fx:<id>` et `fx:<id>@<attache>` (pieds par défaut,
l'effet suit le porteur), en plus de la liste fermée ; vérifié à la publication du clip par le serveur et à la
réception. Un même effet par source toutes les 10 ticks.

Côté client : `client/fx/FxBinds` (effets codés via `FxEngine.receive`, coffres, clips), `FxBindWatch` (auras et
moments des entités, pièges et décors, un passage tous les 4 ticks, 32 blocs, 12 sources d'aura au plus) et
`FxAnchor` (points d'attache). Sans liaison d'une sorte, rien n'est cherché. Purement visuel : le serveur ne joue
aucune règle d'après la table.

**Configurateur** : menu « Liaisons » du mode Effets de l'Atelier : « Lier cet effet… » (sorte, sujet, moment, ajouter
ou remplacer, point d'attache, nom d'os) publie aussitôt la table ; « Liaisons publiées… » les liste (celles de
l'effet ouvert d'abord) et retire celle choisie après confirmation. L'état du mode (`atelier_fx_state`) donne
`bound_to`. MCP : `atelier_fx_bind` (`list`, `add`, `remove`). Événement de clip : mode Animation, événement Effet,
les effets connus y sont proposés en `fx:<id>`.

Preuves : JUnit `FxBindingsTest`, GameTests `FxBindingGameTests` (`-Pgametests=fx`), auto-test `-Pselftest=fx`
(`FxBindScenario` : table publiée et revenue, effet de compétence remplacé, aura du joueur, clip `fx:<id>@head`,
repli, retrait ; capture `fx-liaison-aura`).

Restes : la teinte « lanceur » d'un effet lié est blanche (la classe du lanceur n'est pas connue du client pour un
effet codé) ; l'os suivi est pris au repos ; jamais vu en jeu par une personne.

### Liaisons d'un boss précis et état joué (lot L8, 05/12/2026)

Les effets codés `boss_spawn`, `boss_phase_two` et `boss_death` valent pour **tous** les boss : une liaison
`effect:arcadia_dungeon:boss_phase_two` s'applique au régent comme à tout autre. La sorte `boss:` cible un seul boss :

| Crochet | Moment |
|---|---|
| `boss:<type>` (ou `@aura`) | aura permanente de ce boss (s'ajoute à `entity:<type>`) ; `<type>` vaut `custom:<id>` pour un ennemi générique, comme dans `entity:` |
| `boss:<type>@spawn` | apparition (`boss_spawn`) |
| `boss:<type>@phase<N>` (N 0 à 15) | passage de phase (`boss_phase_two` → `phase2`) |
| `boss:<type>@death` | chute (`boss_death`) |

`<type>` est la clé du type d'entité (`arcadia_dungeon:sanctum_regent`). Côté client, `FxBinds.onEffect` cherche
d'abord `boss:<type du lanceur>@<moment>`, et seulement s'il n'y en a pas, les crochets généraux `effect:` : une
liaison propre au boss masque donc la générale pour ce boss. `mode: replace` y est permis (l'effet codé n'est pas joué
pour ce boss).

**État joué** (problème #12) : une liaison `boss:` peut porter `state` (nom d'état de clip, par exemple `roar`),
`state_ticks` (1 à 200, 40 par défaut) et `freeze_ticks` (0 à 200 : le boss n'a plus d'IA, donc n'attaque pas,
pendant ce temps ; sans effet si le boss est déjà figé, par exemple pendant l'introduction). `fx` devient alors
facultatif. C'est le **serveur** qui la résout (`combat/BossBindings`, appelé par `CombatBoss` à l'apparition, au
passage en phase 2 et à la chute) : il lit la table dans `FxStore`, appelle `ClipHost.playState(state)` puis rend
l'état vide après `state_ticks` ; l'état est synchronisé, donc vu par tous. `state` sur une autre sorte est refusé
(`fx_bind_state`). Rappel (Q3) : `replace` sur une action liée supprime aussi l'anticipation et la suite codées ;
`add` garde l'ancien sens.

```json
{"hook": "boss:arcadia_dungeon:sanctum_regent@phase2", "fx": "rune_burst", "state": "roar",
 "state_ticks": 30, "freeze_ticks": 30}
```

Atelier : sorte « Boss précis » dans « Lier cet effet… » (sujets : ennemis du mod et génériques `custom:<id>` ;
moments aura, apparition, phase 2, chute ; ajouter ou remplacer ; attache ; puis « État joué par le boss » : Aucun,
ou nom de l'état, durée `state_ticks` et gel `freeze_ticks` saisis). MCP : `atelier_fx_bind` accepte `boss:…` et `state`, `state_ticks`,
`freeze_ticks` (sans `fx`, l'effet ouvert n'est pas lié quand `state` est donné). Preuves : JUnit
`FxBindingsTest.bossHooksAreAcceptedAndRefused`, `stateOnlyOnBossBindings` ; GameTest
`FxBindingGameTests.phaseBindingPlaysAState`.

### Effects mode (English summary)

Fourth Atelier mode: effect library, layers, properties with sliders and an HSV picker, a top-view circle assembler,
a timeline with keys and eased curves, live preview around the open model, try in game, publish via `FxUpload`.
Motif layers are painted in the image editor with radial symmetry. MCP tools: `atelier_fx_*`. Since FX2, particles
layers take a free emitter (`emitter` object: shape, direction, spread, variations, drag, spin, size/opacity/colour
over life, burst, facing) and an `image` (built-in sprite or painted motif, flipbook sheet, fps, blend); the new
`image` layer draws such an image facing the camera, on the ground or on a wall. Any visible layer can follow a
`path` (2 to 16 points, linear or smooth, closed, oriented, aimed at the game target when there is one) and the new
`trail` layer draws a ribbon behind the layer's own motion or a bone of the bearer (posed in the Animate preview,
rest pose in game). The new `shape` layer draws a 3D form (cube, crystal, torus, open cylinder and cone,
twisted tornado, crossed planes) and the new `model` layer an Atelier model known to the client by its id (nothing
when unknown); both take a `shape` object: texture from the layer image, tiled and scrolling, fixed tilts and spins
on three axes, growth, copies in a circle or a line with stagger. Network protocol 35.

### Bindings (English summary)

A published effect is attached to game hooks by a bindings table published like an effect under the reserved id
`bindings`: `effect:<coded id>[@phase]` (skills, bosses, enemies, turret, familiar, chests, characters; add or
replace, falling back to the coded effect when the data effect is unknown), `entity:<type>[@death]`,
`trap:<kind>[@telegraph|@active|@disarmed]`, `chest:<style>[@open]`, `decor:<kind>`,
`boss:<type>[@spawn|@phase<N>|@death]` (one boss, checked before `effect:`; may carry `state`/`state_ticks`/`freeze_ticks`, played by the server); anchors `target`, `feet`,
`head`, `weapon`, `bone:<name>`; optional follow. Animation clips play `fx:<id>[@anchor]` directly. Atelier menu
"Bindings", MCP tool `atelier_fx_bind`. Network protocol 32.

### Attack zones, composed effects, context, presets (English summary, FX3)

New `zone` layer: a ground circle, cone or line filled by `progress`, exact sizes in blocks (`size` = radius, cone
range or line length, `width` = line width), ready templates `zone_circle`, `zone_cone`, `zone_line`. New `effect`
layer: launches another known effect at its start or at the end of its path; the whole tree is checked on the client
and the server (unknown child, cycle, depth over 3, over 32 launches, summed budget, a republished child that would
break a parent). Layer `fit` (`radius`, `range`) and effect `fit_time` scale an effect to the context the game gives
(`SkillFx` radius, range, duration; fallback 1; `fx play <id> [radius] [range] [duration]`). Per-layer presets (twelve
shipped, personal `my:<name>` saved from the selected layer), MCP tool `atelier_fx_preset`. Old effects read and draw
as before. Network protocol 36.

### Screen distortion and glow (English summary, FX3)

New `distort` layer (Screen family, no quads): mode `shock` (ring of radius `size` × `progress`, thickness `width`,
flattened like the ground when lying on it) or `heat` (shimmering disc of radius `size`); strength = `intensity` ×
`opacity`, 1 at most, 4 such layers per effect, both checked by client and server. Client screen pass with 4 sources
at once, fixed arrays, also played on the Atelier Effects view (clipped to it, light blue hint rings). Two-scale glow
softened over bright pixels. Hub options "Distortion" (0 turns it off) and "Glow"; "Screen effects" turns all off; a shader
mod whose API does not answer (Iris/Oculus, see `SHADERS.md`) or a failing pass turns the screen passes off cleanly until the next resource
reload. MCP: `atelier_fx_state.post`, `atelier_fx_help.distort`. Presets `screen_shock`, `heat_haze`.

### Staging, thumbnails, files (English summary, FX3)

Preview target (toolbar button, drag it on the ground; MCP `atelier_fx_stage`): target-aimed paths stretch to it and
range-fitted layers reach it when no range is simulated. Animated thumbnails in the effects list (visible rows only,
up to three layers, no disk read). Export/import through the game folder `arcadia_fx/` only (sanitized names, full
check, imported as a new draft; MCP `atelier_fx_file`). Switching effects no longer clears in-game particles.

### Composed actions (English summary, FX3)

See [ACTIONS.md](ACTIONS.md).
