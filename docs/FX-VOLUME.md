# Volume des effets

Audit du 01/12/2026 : effets dessinés en quads plats, fixes dans le monde ou dans le repère d'un objet, qui se
réduisent à un trait vus par la tranche (signalé sur la boule du sceptre lanterne en 1re personne). Règle retenue :

| Primitive | Traitement |
| --- | --- |
| halo, lueur, étincelle, particule | sprite tourné vers le point de vue (déjà le cas de `FxDraw.sprite`, `halo`, `flare`, `glyph`, `shield`, `shockSphere`) |
| orbe, cœur, projectile | vraie sphère maillée fresnel (`FxVolume.sphere`, géométrie `FxSphere` en cache, 96 quads) |
| cercle, rune, marque au sol, disque orienté | reste plat, double face (culling coupé), plus une « tranche » : la même image aplatie face à la caméra quand on la voit de profil (`FxVolume.edge`) |
| faisceau, colonne, traînée | ruban tourné vers la caméra autour de son axe (déjà le cas de `band`, `beam`, `streak`, `ribbon`, `lightning`) ou plans croisés (`FxVolume.crossed`) |
| onde de choc au sol | anneau avec une bande verticale (`FxVolume.shockBand` / `wall`) |

Aides communes : `client/fx/FxVolume.java` (sphère, plans croisés, bande, tranche), `client/fx/FxSphere.java`
(sphère unité en cache). Comparaison : `-Darcadia_dungeon.fx.flat=true` (par exemple dans `JAVA_TOOL_OPTIONS` avant
`runSelfTest`) coupe ce volume ajouté pour retrouver le rendu d'avant.

## Trouvé et corrigé

Appels de primitives plates trouvés (hors `FxDraw`, `FxMesh`) : `client/fx` 102, `client/fxlab` 49, `client/mist` 20,
`client/trap` 14, `client/sanctuary` 12, `client/chest` 7 ; `client/dialogue` : interface seulement, non concerné.

| Effet | Fichier:ligne | Correction |
| --- | --- | --- |
| Boule de la lanterne (verre, anneau, flamme) | `mist/ScepterHeadLantern.java:166-192` | sphère fresnel en volume, flamme en trois plans croisés autour de l'axe, cœur et reflet face caméra |
| Sprites des têtes de sceptre (lanterne, clé) | `mist/ScepterGlow.java:79` (`face`) | tournés vers le point de vue (caméra ramenée dans le repère par l'inverse de la pose), et non plus seulement parallèles à l'écran |
| Voile de la clé | `mist/ScepterHeadKey.java:150, 186` | deux feuillets décalés, liseré lumineux sur tout le contour (ruban face caméra), colonne de brume quand on le voit de profil |
| Disques orientés (`disc`, `ground`, `groundCore`) : 41 appels | `fx/FxDraw.java:177-187` | tranche |
| Cercles magiques (`circle`, `groundCircle`) : 75 appels | `fx/FxDraw.java:193-205` | tranche |
| Ondes de choc au sol (`shockRing`) : 37 appels | `fx/FxDraw.java:218-230` | bande verticale et tranche |
| Orbe d'énergie (`FxMesh.orb`, banc de sorts) | `fx/mesh/FxMesh.java:159` | sphère fresnel |
| Pointe verticale (`FxMesh.spike`) : un seul plan | `fx/mesh/FxMesh.java:194` | deux plans perpendiculaires à l'axe quelle que soit sa direction |
| Rayons au sol et autour de la boule (`FxMesh.rays`) | `fx/mesh/FxMesh.java:258` | section croisée (rayon debout) |
| Boule de la salle de brume | `mist/MistHallFx.java:89` | sphère fresnel en plus du bouclier |
| Missile arcanique (tête) | `fx/WeaponFx.java:328` | sphère fresnel |
| Projectiles ennemis (carreau, flamme, orbe arcanique) | `fx/EnemyFx.java:215` | sphère fresnel |
| Orbes de butin des coffres | `chest/ChestFx.java:308` | sphère fresnel |

## Reste plat volontairement

- Brume et nuages en nappes (`mist/MistWorldFx.java:117`), reflet de la boule sur la table : nappes vues d'au-dessus,
  la tranche ne s'ajoute pas quand la caméra est au-dessus du disque (elle voilerait l'écran).
- Traits radiaux et graduations du cercle du geste (`mist/MistGestureFx.java:204`), marches de lumière de la clé
  (giron plat, mais contremarche verticale et nez en faisceau), lumière dans la porte de la clé et porte de lumière de
  la salle : plans par nature, bordés de faisceaux face caméra et de halos.
- Plan holographique des stands (`sanctuary/HallStandsFx.java:112`) : plan bordé de faisceaux.
- Anneaux `FxMesh.ring` / `flatRing`, murs `FxMesh.wall`, colonnes `FxMesh.pillar`, solides `FxSolids`, `FxBaked` : déjà
  en volume (bande dans le plan et bande le long de la normale, plans croisés, vrais maillages).

## Grande porte du sceptre clé

Avant : deux pavés bleu nuit qui pivotaient (un carré noir) sous un cadre de traits lumineux, sans encadrement plein,
et le décor visible à travers l'ouverture. Maintenant `mist/KeyDoor.java` (porte du geste et porte de sortie, même
code) : seuil à deux marches bordées de laiton, montants sur plinthes avec pilastres, chapiteaux de cuivre, arc en
plein cintre de treize voussoirs et archivolte, clé de voûte frappée d'un engrenage, moulures de laiton sur les deux
faces ; ouverture de 3,2 × 5,1 blocs (2,7 fois le joueur) ; deux vantaux découpés au cintre (bandes dont le haut suit
l'arc, dépassement caché dans les voussoirs, aucun jour fermé), épais, à panneaux de bronze en relief, pentures et
gonds de laiton, engrenage et constellation gravés en bleu pâle lumineux, liseré lumineux sur l'arête centrale et le
cintre, matière bleu nuit texturée en dégradé. Les vantaux pivotent sur leurs gonds vers le lanceur (accélération
douce, rebond de 6 % en fin de course, 14 ticks) ; lame de lumière dans l'entrebâillement ; la porte sort du sol à la
fin de la charge et y rentre. Derrière les vantaux, fond de brume opaque découpé à la forme de l'arc (bandes en pleine
lumière, plus clair au centre, plus sombre vers l'arc, brume qui dérive, lueur qui pulse, deux faces) : jamais le
décor à travers l'ouverture ; devant, couches de brume en parallaxe, lueur bleu-noir, volutes qui coulent sur les
marches. La caméra passe entre les vantaux ; en traversant le fond, l'écran se couvre d'une brume bleu nuit
(`KeyDoor.fog`, `MistOverlay`) qui rejoint le voile du voyage. Porte d'essai pour l'auto-test : `KeyDoor.test`.
Captures : `-Pselftest=sceptre`, `porte-{fermee,entrouverte,ouverte}-{face,trois-quarts,profil,dos-trois-quarts,dos}`,
`porte-ouverte-passage`, `porte-ouverte-traversee`, `porte-entrouverte-pres` ; images choisies dans
`docs/images/fx-volume/`.

## Preuve

`compileJava` ; auto-tests ciblés `-Pselftest=` `sceptre`, `mist`, `spells`, `traps`, `chests`, `enemymoves`, `hall`
(tous verts), avec trois vues par effet (`Angles` : rasante, de côté à la hauteur de l'effet, de dessus ; tangage en
1re et 3e personne pour le sceptre et le geste), et rendu plat d'avant (`-Darcadia_dungeon.fx.flat=true`) pour
`enemymoves` et `chests`. Images dans `docs/images/fx-volume/` : `lanterne-1p.png`, `lanterne-1p-haut.png`,
`angles-sceptre.png`, `cle-porte-1p.png`, `cle-porte-3p.png`, `porte-planche.png`, `onde-rasant.png`,
`coffre-rasant.png`.
