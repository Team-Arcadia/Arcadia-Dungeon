# Sceptre de brume

Objet d'opérateur, purement visuel : un sort cinématique qui emmène le joueur dans une salle au-dessus d'une mer de
brume, puis l'en ramène. Aucun effet de jeu.

## Deux allures à comparer (01/12/2026)

Le sceptre est refait pour coller au palais de brume ; deux versions coexistent le temps de choisir, l'ancien sceptre
reste disponible. L'allure est gardée sur l'objet (composant `arcadia_dungeon:scepter_style`, sans composant =
ancien sceptre) ; le serveur juge le voyage de la même façon pour les trois (opérateur seulement, retour exact,
déconnexion).

- `/arcadia_dungeon mist give [lantern|key|classic] [joueurs]` : lanterne par défaut ; `give <joueurs>` reste accepté.
- Silhouette commune : long manche fin en laiton sombre, bagues gravées de runes, pommeau à étages, chaînette de
  quatre maillons et petit engrenage qui se balance avec le mouvement du porteur (ressort amorti : marche, course,
  saut, balayage du regard). La teinte suit la boule de la salle (`OrbTint`), connue dès la connexion (paquet
  `mist_scene` de type `SYNC`, silencieux ; protocole en version 20).
- **A, lanterne du palais** : coupole de laiton en huit pétales sur quatre colonnettes, anneau qui tourne dessous,
  petite boule de cristal flottante à flamme vivante (jumelle de la grande boule), brume qui coule de la lanterne le
  long du manche. Repos : flamme qui vacille, anneau qui tourne, lueur qui respire. Marche : la boule et la chaînette
  traînent. Charge : colonnettes qui s'écartent, coupole qui se soulève et s'ouvre en fleur, boule qui monte et
  grossit, brume qui coule vers le haut, cercle au sol (celui de l'ancien sceptre, à la teinte de la boule). Plein :
  flamme et anneau figés net, éclat. Relâche : sceptre planté, coupole refermée d'un coup sec, onde de choc, brume qui
  jaillit en gerbe, puis la cinématique existante.
- **B, clé de la porte** : arc de laiton en plein cintre (la porte du fond de la salle), voile de lumière bleu-noir
  tendu dedans, sphères lumineuses sur le pourtour. Repos : le voile ondule, rides de lumière. Charge : sceptre tendu
  devant soi à deux mains, l'arc grandit, le voile s'illumine, six marches de lumière se dessinent au sol vers une
  porte esquissée. Relâche : poussée puis quart de tour (déclic `mist.release` aigu, `mist.door`), une grande porte de
  lumière s'ouvre au bout des marches (vantaux de voile qui pivotent, lumière derrière, brume qui en sort) ; la caméra
  avance et passe la porte, la brume la couvre au passage (téléportation toujours à couvert), puis le vol habituel.
  Retour : porte de sortie derrière le joueur, la caméra en sort jusqu'à ses yeux.
- Retirer la version non retenue : la constante de `ScepterStyle`, ses classes (`ScepterHeadLantern` et
  `LanternGestureFx`, ou `ScepterHeadKey` et `KeyGestureFx` avec les branches `KEY` de `MistGesture`,
  `MistGesturePose`, `MistScepterRender`, `MistCinematic`, `MistCamera`), sa variante dans
  `tools/models/generate_scepter_variants.py` et sa ligne `VARIANT_STYLES` dans `generate_scepter_model.py`, ses
  fichiers générés, ses lignes de langue.
- Code : `ScepterItemRenderer` (rendu de l'objet `builtin/entity` dans toutes les vues : corps du modèle généré, tête
  en maillage `FxSolids` peint aux cases de la texture générée, lueurs `ScepterGlow`, chaînette), `ScepterSway`
  (retard par porteur), `ScepterHeadLantern`, `ScepterHeadKey`, `LanternGestureFx`, `KeyGestureFx` ; modèles
  `python tools/models/generate_scepter_variants.py` (sources `art/blockbench/mist_scepter_lantern.bbmodel`,
  `mist_scepter_key.bbmodel`).
- Captures : `-Pselftest=sceptre` (les deux seules) ou `-Pselftest=mist` (puis l'ancien) ; meilleures dans
  `docs/images/sceptre/` (`lantern-*`, `key-*` : repos, mi-charge, plein, relâche en 1re et 3e personne ; `key-porte-3p`,
  `key-passage`, `key-sortie-porte`) et vitrine `mist_scepter_lantern.png`, `mist_scepter_key.png`
  (`-Pselftest=vitrine`).
- Jamais vu : le geste d'un autre joueur, le retard en marche (aucune capture en mouvement), la teinte chez un
  joueur arrivé avant un changement fait hors de la salle (paquet `SYNC` non couvert par les GameTests).

## Utilisation

- `/arcadia_dungeon mist give [lantern|key|classic] [joueurs]` : donne le sceptre (`arcadia_dungeon:mist_scepter`,
  non fabriquable, hors de l'onglet créatif).
- Clic droit maintenu : charge (couleurs qui se retirent, voile, battement, geste ci-dessous). Relâché après 1,2 s :
  départ ; avant, annulation. Un non-opérateur est refusé par le serveur.
- Dans la salle : clic en visant la boule de cristal = teinte suivante (vert, rouge, bleu, noir) ;
  `/arcadia_dungeon mist tint <green|red|blue|black>` ; la teinte est gardée avec le monde.
- Retour : marcher dans la porte de lumière (est), relever le sceptre, ou `/arcadia_dungeon mist leave`.
- Réglage serveur (`arcadia_dungeon-server.toml`, section `mist`) : `companionRadius`, rayon des joueurs emmenés avec
  le lanceur (0 par défaut : seul). Chacun a sa propre cinématique et son siège.

## Geste

Vu en 1re et en 3e personne, et par les autres joueurs (aucun paquet : l'utilisation d'un objet est déjà synchronisée
par le jeu ; relâché après `MistTravel.CHARGE_TICKS` = départ, avant = annulation).

- Charge (son `mist.charge`, battements `mist.heartbeat`) : le sceptre monte devant soi puis au-dessus de la tête, main
  libre ouverte ; il se dresse, pivote et s'élève ; le cristal s'illumine ; les trois couronnes quittent le modèle,
  grandissent et orbitent autour du joueur ; un cercle de laiton et de cristal se trace au sol (pièces de laiton,
  éclats de cristal qui sortent du sol) ; la brume rampe vers le joueur ; vent ascendant (poussières en spirale,
  cape soulevée). En 1re personne, le sceptre monte dans le champ, se balance et tremble de plus en plus.
- Plein (`mist.charge_full`) : pause, éclat du cristal et trait de lumière, les couronnes se verrouillent à plat
  sur l'axe du joueur (taille, cristal, sol) puis avancent par crans d'horloge.
- Relâche (`mist.release`) : le sceptre est planté au sol à deux mains (il glisse dans la main jusqu'au sol), onde
  de choc dans le cercle, rayons, couronnes abattues au sol, traits de lumière des six éclats, colonne de lumière,
  la brume jaillit ; la brume de l'écran monte 6 ticks plus tard et la caméra extérieure n'est reprise par la
  cinématique qu'une fois l'écran couvert.
- Annulation : retour fluide à la pose, les couronnes reviennent sur le sceptre, le cercle s'enfonce.
- Options : `reducedFlashes` (éclats, flashs d'écran atténués), `shakeIntensity` (secousses), `spellCinematics`
  (flash, champ de vision, onde à l'écran).

Code (`client/mist`) : `MistGesture` (état par joueur, au plus 8, sons des autres joueurs, cape), `MistGesturePose`
(bras en 3e personne via `PlayerPoses`, objet en 1re personne), `MistScepterRender` (couche du rendu du joueur qui
dessine le sceptre orienté par le geste, objet vanilla masqué par la propriété `arcadia_dungeon:gesture`, modèle
`mist_scepter_bare` sans couronnes, lueur du cristal), `MistGestureFx` (lumières), `MistGestureSolids` (couronnes et
pièces du cercle en géométrie pleine, `FxSolids.rim`).

## Déroulé

1. Départ : la brume monte et couvre l'écran ; la téléportation a lieu à couvert (`MistTravel.COVER_TICKS`), y compris
   par-dessus l'écran de chargement.
2. Vol (`MistCinematic`, `MistCamera`) : sous la mer de nuages, percée, orbite large autour du palais, plongée vers la
   porte, travelling dans le hall, la boule s'allume, fondu, assis au siège du haut.
3. Retour : brume, téléportation à couvert, redescente vers la position et la dimension d'origine exactes.

Interface masquée, bandes noires, entrées gelées pendant le voyage. Options client respectées : `spellCinematics` à 0
(simple fondu, sans vol), `reducedFlashes`, `shakeIntensity`.

## Technique

- Dimension `arcadia_dungeon:mist_hall` (`data/arcadia_dungeon/dimension*`), ciel et brouillard propres
  (`client/mist/MistSky`), aucun mob, heure figée.
- Salle bâtie par code en blocs vanilla à la première visite (`mist/MistHallBuilder`, `MistHall.VERSION` pour
  reconstruire) : île flottante, colonnade, coupole à oculus, table, sièges, alcôve, porte.
- Mise en scène côté client (`client/mist`) : mer de nuages, lueurs, rayons, engrenages du ciel, boule (cœur de cristal,
  flamme, anneaux), poussière, brume entre les colonnes, porte de lumière, constellations des dossiers.
- Réseau : paquet `mist_scene` (S → C, deux octets bornés ; `SYNC` : teinte seule, à la connexion et au changement),
  protocole en version 20. Le serveur décide et téléporte.
- Sûreté : point d'origine gardé dans les données du joueur jusqu'au retour (déconnexion pendant le voyage ou dans la
  salle : retour à la reconnexion), dégâts annulés en voyage et dans la salle, salle incassable sauf opérateur en
  créatif, sièges (présentoirs invisibles) retirés dès qu'ils sont vides.
- Modèle : `python tools/models/generate_scepter_model.py` (quatre images de rotation des couronnes, propriété
  `arcadia_dungeon:spin` ; `mist_scepter_bare` sans couronnes et `mist_scepter_hidden` vide pour le geste).
- Sons : `mist.*` et `music.mist` dans `sounds.json`, branchés pour l'instant sur des sons existants du mod (hauteur
  changée) ; leurs fichiers propres iront dans `sounds/mist/`.

## Preuves

- `./gradlew :neoforge:runGameTestServer --offline -Pgametests=mist` (`MistGameTests`).
- `./gradlew :neoforge:runSelfTest --offline -Pselftest=mist` (captures `run/selftest/selftest-shots/mist-*`, dont
  le geste : `geste-1p-*` et `geste-3p-*` pour début, mi-charge, annulation, verrouillage, plein, relâche, colonne ;
  `geste-salle-*` au retour depuis la salle).
- Jamais vu : le geste d'un autre joueur (pas de partie à plusieurs dans l'auto-test).
