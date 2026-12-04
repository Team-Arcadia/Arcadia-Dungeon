# Créateur d'effets

*English version below.*

Le mod permet de créer ses propres effets visuels (cercles magiques, éclairs, auras, colonnes de feu, particules,
secousses et éclairs d'écran, sons) sans écrire de code, puis de les attacher à n'importe quel moment du jeu. Tout se
fait dans l'Atelier, en mode **Effets**, ou par un assistant branché sur le MCP du client. Le format des fichiers est
décrit dans [`EFFETS.md`](EFFETS.md) ; cette page est le guide d'usage.

## En bref

| Étape | Où | Quoi |
|---|---|---|
| Créer | Atelier, mode Effets | partir d'un modèle (`empty`, `circle`, `burst`, `aura`) ou d'un effet livré |
| Assembler | panneau Cercle | anneaux, pointillés, runes, polygones, étoiles, glyphes, arcs, motif peint |
| Peindre | éditeur d'image, symétrie radiale | un motif PNG (8 à 128 px, puissance de deux), rendu à l'effet |
| Émettre | calque Particules, « Émetteur libre » | forme (point, ligne, cercle, disque, sphère, cône, boîte), direction, dispersion, rafale, vie, image |
| Image animée | calque Image | forme intégrée ou image peinte, planche colonnes × rangées, images par seconde, plan |
| Animer | ligne de temps | clés par propriété (taille, opacité, rotation, progression, couleur...), adoucissements |
| Essayer | « Essayer en jeu » | joué aux pieds du joueur, sur ce seul client |
| Publier | « Publier » | envoyé au serveur, gardé avec historique, synchronisé à tous les clients |
| Lier | menu « Liaisons » | compétence, boss, ennemi, piège, coffre, décor, personnage, familier, tourelle |
| Animer un modèle | mode Animation, événement Effet | `fx:<id>` ou `fx:<id>@<attache>` dans un clip |

Effets livrés avec le mod : `magic_circle`, `rune_burst`, `storm_pillar`, `class_aura`. Un effet publié du même nom
les remplace ; « Restaurer » ou `/arcadia_dungeon fx reset <id>` les fait revenir.

## Qui peut quoi

Créer, essayer et regarder : quiconque a accès à l'Atelier (brouillons locaux, rien n'est envoyé). Publier, retirer et lier : la permission de l'Atelier
(`arcadia_dungeon.models.edit`), jugée par le serveur. Commandes (même permission) :
`/arcadia_dungeon fx play <id>`, `action <nom>` (action composée, voir EFFETS.md), `list`, `reset <id>`, `reload`.

## Bornes

Un effet tient en 256 Kio, 600 ticks, 32 calques, 4 motifs. Le serveur refuse au-delà d'un coût de dessin de 2048,
de 512 particules, de 8 sons, d'un éclair d'écran à plus de 0,8 ou d'une secousse à plus de 2 ; 128 effets publiés au
plus, dans le budget commun des modèles. Chaque refus arrive traduit dans la langue du joueur. Côté rendu : niveau de
détail selon la distance, 1280 quads d'image (motifs, images, particules libres) par image au plus, 1024 particules
libres vivantes au plus (rien dessiné au-delà de 96 blocs), 12 sources d'aura au plus en même temps, auras
cherchées à moins de 32 blocs tous les 4 ticks.

## Particules libres et images animées (lot FX2)

Un calque **Particules** neuf a un **émetteur libre** (interrupteur dans la section Apparence ; éteint, le jet d'origine
revient). Sections repliables du panneau Propriétés : **Émetteur** (forme, inclinaison, cap, dispersion, vers
l'extérieur, rafale au début de chaque exemplaire), **Mouvement** (écart de vitesse, frottement, rotation et son écart),
**Sur la vie** (écarts de vie et de taille, taille finale, apparition, effacement, couleur finale `#RRGGBB`), **Image**
(forme intégrée parmi seize, ou motif peint `n°k` ; planche colonnes × rangées, images, images par seconde, 0 : étalées
sur la vie ; mélange additif ou normal ; première image au hasard ; orientation face caméra, étirée selon la vitesse ou
à plat au sol). Le débit, la vie, la vitesse et la gravité restent dans Apparence ; la propriété animable « Rayon » donne
la taille de la forme, « Hauteur » celle de la boîte, « Largeur » la taille d'une particule.

Le calque **Image** montre une forme intégrée ou une image peinte (planche animée) face caméra, au sol ou au mur,
jouée à ses images par seconde ou étalée sur sa durée. « Peindre ou importer l'image » ouvre l'éditeur d'image (une
forme intégrée reçoit d'abord une planche 2 × 2 à retoucher) ; un PNG du joueur déposé dans
`config/arcadia_dungeon/atelier/import/<document>.png` (carré, 8 à 128 px, puissance de deux ; le nom du document est
celui de l'onglet ouvert, `fxmotif_<n>_<effet>`) est repris à l'ouverture, comme l'import de l'éditeur d'image.

![Gerbe en cône étirée, fumée en mélange normal, éclats d'une planche animée, image face caméra, rayons au sol](images/fx/fx2-monde-1.png)

![Émetteur libre dans l'Atelier, sections repliées](images/fx/fx2-atelier-emetteur.png)

![Calque image : planche 4 × 4 importée, 12 images par seconde](images/fx/fx2-atelier-image.png)

## Trajectoires et traînées (lot FX2)

Tout calque visible peut suivre une trajectoire (droite, arc, orbite, spirale, hélice, ou points tirés à la souris
dans la vue ; vers la cible quand le jeu en donne une) ; le calque « Traînée » dessine un ruban derrière son propre
mouvement ou derrière un os du porteur (épée, main). Détails : `EFFETS.md`. Protocole réseau 34.

![Comète et traînées en jeu](images/fx/fx2-trajectoire-2.png)

## Formes 3D et modèles (lot FX2)

Le calque « Forme 3D » dessine un volume : cube, cristal, anneau 3D, cylindre, cône, tornade ou plan croisé, en
lumière unie ombrée ou texturé (forme intégrée ou image peinte, répétée et qui défile). Le calque « Modèle » montre un
modèle de l'Atelier par son id (un modèle que le client ne connaît pas ne montre rien). Les deux s'inclinent et
tournent sur les trois axes, jaillissent au début (croissance) et se répètent en cercle ou en ligne, avec un décalage
d'une copie à l'autre. Sections « Forme » et « Rotation et copies » du panneau Propriétés. Détails : `EFFETS.md`.
Protocole réseau 35.

![Formes 3D et coffres en jeu](images/fx/fx2-formes-2.png)

![Les sept formes dans l'Atelier](images/fx/fx2-atelier-formes.png)

## Modèles de départ et confort (lot FX2)

Huit modèles de départ sans cercle : feu, glace, foudre, soin, impact, projectile, coup d'épée, fumée. « Tourner »
pose les clés de rotation d'un calque (sens, tours) et allonge une durée trop courte ; un calque d'un tick est signalé
figé. « Ajouter un calque » est rangé par familles et le panneau Cercle reste plié sans calque de cercle. Détails :
`EFFETS.md`.

![Foudre](images/fx/fx2-depart-lightning.png)

![Coup d'épée](images/fx/fx2-depart-slash.png)

## Annonces, effets composés, contexte, préréglages (lot FX3)

Calque « Zone » : cercle, cône ou ligne au sol qui se remplit, aux dimensions exactes en blocs, avec trois modèles
prêts (`zone_circle`, `zone_cone`, `zone_line`). Calque « Effet » : lance un autre effet au début ou au bout de sa
trajectoire ; cycles, profondeur au-delà de 3 et budget cumulé refusés par l'éditeur et par le serveur. Échelle liée
au contexte : un calque suit le rayon ou la portée de l'action, l'effet peut s'étirer sur sa durée (repli 1 sans
contexte). Préréglages par calque (braises, fumée lourde, étincelles d'impact...) et préréglages personnels
enregistrés depuis le calque choisi. Détails : `EFFETS.md`.

![Annonces cercle, cône et ligne](images/fx/fx3-zones.png)

![Préréglages](images/fx/fx3-atelier-prereglages.png)

Calque « Déformation » : onde de choc qui plie l'image ou air qui tremble, force bornée, 4 au plus par effet ; lueurs
floutées à deux échelles. Options « Déformation » et « Lueurs » du hub ; gardées sous un pack de shaders reconnu
([`SHADERS.md`](SHADERS.md)), coupées proprement si l'API du mod de shaders ne répond pas ou si la passe échoue. Détails : `EFFETS.md`.

![Onde de choc au sol](images/fx/fx3-distorsion.png)

Compositeur d'actions (bouton « Actions » du mode Effets) : pistes animation, effets, sons, annonces et dégâts comme
la ligne de temps d'Animer, forme des coups au sol réglable à la souris avec la cible d'aperçu, essai en jeu joué par
le serveur, publication `action.<nom>`, liaison à une compétence ou à une attaque d'ennemi. Outils
`atelier_action_*`. Détails : `EFFETS.md`.

![Compositeur d'actions](images/fx/fx3-composeur.png)

## Pilotage par un assistant

Outils `atelier_fx_*` du serveur MCP du client (aide, état, ouverture, calques, propriétés, clés, motif, aperçu,
bande d'images, capture, essai, publication, restauration, suppression, liaisons, préréglages). Ils passent par les mêmes gestes
et les mêmes paquets que l'écran : aucun pouvoir en plus. Voir [`MCP.md`](MCP.md).

## Restes connus

L'aperçu de la secousse n'est qu'un cadre qui tremble ; la teinte « lanceur » d'un effet lié à un effet codé est
blanche ; un os suivi est pris dans sa position de repos ; l'auto-test MCP des outils ajoutés en dernier
(`-Pselftest=mcp`) reste à passer ; particules libres en mélange normal non triées par distance ; facettes des formes en mélange normal
non triées non plus ; un modèle est dessiné au repos (pas d'animation) ; aucune compétence n'envoie encore de contexte (rayon, portée, durée) ; l'aperçu ne simule pas la durée ; la déformation a été vue en captures sous six packs de shaders ([`SHADERS.md`](SHADERS.md)), pas dans l'aperçu d'Animer ; jamais vu en jeu par une personne.

---

# Effect creator

The mod lets you make your own visual effects (magic circles, lightning, auras, fire columns, particles, screen
shakes and flashes, sounds) without code, then attach them to any moment of the game. Everything happens in the
Atelier, **Effects** mode, or through an assistant connected to the client MCP. The file format is described in
[`EFFETS.md`](EFFETS.md); this page is the user guide.

## At a glance

| Step | Where | What |
|---|---|---|
| Create | Atelier, Effects mode | start from a template (`empty`, `circle`, `burst`, `aura`) or a shipped effect |
| Assemble | Circle panel | rings, dashes, runes, polygons, stars, glyphs, arcs, painted motif |
| Paint | image editor, radial symmetry | a PNG motif (8 to 128 px, power of two), applied back to the effect |
| Emit | Particles layer, "Free emitter" | shape (point, line, circle, disc, sphere, cone, box), direction, spread, burst, life, image |
| Animated image | Image layer | built-in sprite or painted image, cols × rows sheet, frames per second, plane |
| Animate | timeline | keys per property (size, opacity, rotation, progress, color...), easing |
| Try | "Try in game" | played at the player's feet, on this client only |
| Publish | "Publish" | sent to the server, kept with history, synced to every client |
| Bind | "Bindings" menu | skill, boss, enemy, trap, chest, decor, character, familiar, turret |
| Model animation | Animation mode, Effect event | `fx:<id>` or `fx:<id>@<anchor>` in a clip |

Shipped effects: `magic_circle`, `rune_burst`, `storm_pillar`, `class_aura`. A published effect with the same name
overrides them; "Restore" or `/arcadia_dungeon fx reset <id>` brings them back.

## Who can do what

Create, try and preview: anyone with access to the Atelier (local drafts, nothing is sent). Publish, remove and bind: the Atelier permission
(`arcadia_dungeon.models.edit`), checked by the server. Commands (same permission):
`/arcadia_dungeon fx play <id>`, `list`, `reset <id>`, `reload`.

## Limits

An effect fits in 256 KiB, 600 ticks, 32 layers, 4 motifs. The server refuses a draw cost above 2048, more than 512
particles, more than 8 sounds, a screen flash above 0.8 or a shake above 2; 128 published effects at most, within
the shared model budget. Every refusal arrives translated in the player's language. Rendering: level of detail by
distance, at most 1280 image quads (motifs, images, free particles) per frame, at most 1024 live free particles
(nothing drawn beyond 96 blocks), at most 12 aura sources at once, auras looked up within 32 blocks every
4 ticks.

## Free particles and animated images (FX2)

A new **Particles** layer has a **free emitter** (switch in the Look section; off brings back the original jet).
Folding sections of the Properties panel: **Emitter** (shape, pitch, heading, spread, outward, burst at the start of
each copy), **Motion** (speed spread, drag, spin and its spread), **Over life** (life and size spreads, end size, fade
in, fade out, end colour), **Image** (one of sixteen built-in sprites or a painted motif; cols × rows sheet, frames,
frames per second, 0 spreads them over the life; additive or normal blend; random first frame; facing camera,
stretched by speed or flat on the ground). The **Image** layer shows a built-in sprite or a painted (animated) sheet
facing the camera, on the ground or on a wall. "Paint or import the image" opens the image editor; a player PNG put in
`config/arcadia_dungeon/atelier/import/<document>.png` is taken at opening. Network protocol 34.

## Paths and trails (FX2)

Any visible layer can follow a path (line, arc, orbit, spiral, helix, or points dragged in the view; toward the target
when the game provides one); the "Trail" layer draws a ribbon behind its own motion or behind a bone of the bearer.
Network protocol 34.

## 3D shapes and models (FX2)

The "3D shape" layer draws a volume (cube, crystal, 3D ring, cylinder, cone, tornado, crossed planes), plain shaded
light or textured (built-in sprite or painted image, tiled and scrolling). The "Model" layer shows an Atelier model by
its id (nothing when the client does not know it). Both tilt and spin on three axes, grow in, and repeat in a circle
or a line with a stagger. Sections "Shape" and "Rotation and copies" of the Properties panel. Network protocol 35.

## Starting templates and comfort (FX2)

Eight starting templates without a magic circle: fire, ice, lightning, heal, impact, projectile, sword slash, smoke.
"Spin" sets a layer's rotation keys (direction, turns) and stretches a duration that is too short; a one-tick layer is
flagged as frozen. "Add layer" is grouped by family and the Circle panel stays folded without a circle layer.

## Attack zones, composed effects, context, presets (FX3)

"Zone" layer: a ground circle, cone or line that fills up, exact sizes in blocks, three ready templates. "Effect"
layer: launches another effect at its start or at the end of its path; cycles, depth over 3 and summed budget are
refused by the editor and the server. Context scaling: a layer follows the action's radius or range, the effect can
stretch over its duration (fallback 1). Per-layer presets and personal presets saved from the selected layer.

## Screen distortion and glow (FX3)

"Distortion" layer: a shockwave bending the picture or shimmering heat, bounded strength, 4 per effect at most;
two-scale glow. Hub options "Distortion" and "Glow"; kept under a recognised shader pack
([`SHADERS.md`](SHADERS.md)), turned off cleanly if the shader mod API does not answer or if the pass fails. See
`EFFETS.md`.

## Staging, thumbnails, files (FX3)

A preview target dummy can be dragged on the ground in the Effects view; target-aimed paths stretch to it. The
effects list shows small animated thumbnails (visible rows only). Effects export to and import from `arcadia_fx/` in
the game folder, fully checked, never a free path. Switching the edited effect only clears preview particles. See
`EFFETS.md`.

## Assistant control

Client MCP tools `atelier_fx_*` (help, state, open, layers, properties, keys, motif, preview, filmstrip, capture,
try, publish, restore, delete, bindings, presets). They go through the same gestures and packets as the screen: no extra
power. See [`MCP.md`](MCP.md).

## Known gaps

The shake preview is only a shaking frame; the "caster" tint of an effect bound to a coded effect is white; a
followed bone uses its rest position; the MCP self-test of the last tools added (`-Pselftest=mcp`) is still to be
run; free particles and normal-blend shape facets are not sorted by distance; a model layer shows the model at rest
(no animation); no skill sends context yet (radius, range, duration); the preview does not simulate the duration; distortion seen in screenshots under six shader packs ([`SHADERS.md`](SHADERS.md)), not in the Animate preview; never seen in game by a person.
