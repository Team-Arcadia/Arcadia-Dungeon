# Atelier de modèles : socle

Les modèles du mod (ennemis, personnages, familier, tourelle, pièges, coffres) sont des données : le staff peut les
remplacer sur un serveur en marche, sans redémarrage ni mise à jour du mod. Ce document décrit le socle (format,
flux, limites). L'éditeur en jeu qui s'appuie dessus viendra dans un second lot.

## Ce qui est remplaçable

34 modèles, listés dans `core/model/ModelLimits.IDS` : les 13 ennemis (`sanctum_*`, `peaks_*`), les 3 personnages
(`dungeon_master`, `class_master`, `merchant`), `hunter_familiar`, `engineer_turret`, les 11 pièges (`trap_*`) et les
5 coffres (`chest_*`).

Hors du socle : les armes, les sceptres et les pièces d'équipement (ce sont des modèles d'objets du jeu, pas des
pièces de modèle : les rendre remplaçables demande de réécrire leur rendu) et la stèle (un bloc). Leurs fichiers
`.bbmodel` sont quand même lus et réécrits par les tests d'aller-retour.

## Format (`schema_version` 1)

Un fichier JSON par modèle, lu et écrit par `core/model/ModelJson`, validé par `ModelValidator`.

```json
{
  "schema_version": 1,
  "texture": {"width": 128, "height": 128},
  "bones": [
    {"name": "root", "parent": "", "pivot": [0, 0, 0], "rotation": [0, 0, 0], "glow": false, "visible": true, "cubes": []},
    {"name": "body", "parent": "root", "pivot": [0, 12, 0], "rotation": [0, 0, 0], "glow": false, "visible": true, "cubes": [
      {"name": "torse", "from": [-4, 12, -2.5], "size": [8, 9, 5], "inflate": 0.25, "uv": [62, 0]},
      {"name": "lame", "from": [0, 0, 0], "size": [1, 6, 1], "pivot": [0.5, 3, 0], "rotation": [0, 0, 45],
       "faces": {"north": {"uv": [0, 32, 1, 38]}, "up": {"uv": [2, 32, 3, 33], "rotation": 90}}}
    ]}
  ]
}
```

- Repère : celui d'un modélisateur à cubes. Pixels (16 par bloc), y vers le haut, face du modèle vers -z, pivots et
  coins absolus, rotations en degrés. `core/model/GameSpace` fait la conversion vers le repère du jeu (la même que
  les générateurs Python, arrondie comme eux à quatre décimales).
- Os : `name` unique, `parent` (vide pour une racine, toujours déclaré avant ses enfants), `pivot`, `rotation` de
  repos, `glow` (dessiné dans la passe émissive), `visible` (faux : ses propres cubes ne sont pas dessinés).
- Cube : `from`, `size`, `inflate` ; `uv` (UV boîte, coin du dépliage) ou `faces` (UV par face en pixels, coin
  haut-gauche puis bas-droit, `rotation` 0, 90, 180 ou 270 ; une face absente n'est pas dessinée) ; `mirror` (UV boîte
  seulement) ; `pivot` et `rotation` pour une rotation propre au cube.
- Bornes : 256 os, 2048 cubes, texture de 512 pixels de côté au plus, noms `[a-z0-9_]` de 48 caractères au plus,
  coordonnées et tailles finies entre -1024 et 1024, pas de taille négative, UV dans la texture, parent connu (ce qui
  exclut les cycles). Fichier JSON de 768 Kio au plus, PNG de 512 Kio au plus.

## Passerelle `.bbmodel`

`core/model/BbModel` lit et écrit le format de fichier `.bbmodel` (du JSON) ; aucun code tiers n'est repris.

- Lecture : arbre (`outliner`), cubes (`elements` : UV boîte ou par face, gonflement, rotation propre), première
  texture embarquée en base64. Les cubes hors de tout groupe vont dans un os `root` ajouté ; les éléments qui ne sont
  pas des cubes sont ignorés ; les noms sont ramenés à `[a-z0-9_]`.
- Écriture : un fichier au gabarit « entité moddée », texture embarquée, identifiants stables.
- Convention du dépôt : un groupe de couleur 4 est un os lumineux.

## Modèles par défaut

Chaque modèle est livré deux fois, depuis la même source (les formes Python de `tools/models`) :

- la classe Java générée (`client/**/**Geometry.java`), gardée comme repli ;
- la donnée `assets/arcadia_dungeon/arcadia_models/<id>.json`, écrite par `python tools/models/export_model_json.py`
  depuis `art/blockbench/<id>.bbmodel`. À relancer après tout générateur de modèle.

Un pack de ressources peut remplacer ces fichiers. Le test `ModelParityTest` relit les sources Java générées et
vérifie que donnée et classe décrivent la même géométrie (os, parents, poses, cubes, UV, os lumineux).

## Rendu

- `client/model/ModelBakery` construit les pièces de modèle du jeu depuis une donnée. Un cube à UV boîte donne
  exactement le cube de la géométrie compilée ; un cube tourné devient une pièce enfant `os#rang` ; les UV par face
  sont réécrits polygone par polygone (accès par réflexion aux polygones du jeu ; en cas d'échec, journal une fois et
  dépliage en boîte).
- `client/model/ModelLibrary` est le registre : chaque rendu appelle `ModelLibrary.bake(id)` quand il est construit.
  Ordre de choix : modèle publié par le serveur, sinon donnée par défaut, sinon géométrie compilée (donnée absente
  ou invalide, journal une fois).
- Animations : elles visent les os par indice. Les premiers os rendus sont donc ceux de la géométrie compilée, dans
  son ordre ; un os que la donnée n'a plus est remplacé par une pièce vide (journal une fois, rien ne plante) ; les os
  ajoutés suivent et sont dessinés (passe normale ou émissive selon `glow`).
- `ModelLibrary.requiredBones(id)` donne les os que les animations du modèle visent par leur nom (bras, tête, arme,
  couvercle du coffre…). Les renommer ou les supprimer fige ces mouvements : l'éditeur s'en servira pour prévenir.
- Diagnostic : `-PcompiledModels` (propriété `arcadia_dungeon.models.compiled`) force les géométries compilées,
  pour comparer des captures.

## Publication par le staff

1. Le client découpe le JSON et le PNG en morceaux de 30 Kio (`net/ModelUpload`, 43 morceaux au plus) et en envoie
   un tous les deux ticks (`client/model/ModelClient.publish`).
2. Le serveur passe chaque morceau par `PacketGuard` : limiteur d'un morceau par tick et par joueur, puis permission
   `arcadia_dungeon.models.edit` (opérateurs par défaut). Un morceau limité ou refusé jette l'envoi, sans réponse.
3. Le modèle recollé est vérifié hors du thread serveur (`ModelStore.check`) : identifiant connu, tailles, JSON au
   format et dans les bornes, PNG dont l'en-tête annonce les dimensions du modèle. L'image n'est jamais décodée par
   le serveur.
4. S'il est bon, il est gardé en mémoire et écrit plus tard (`archive/DeferredFiles`) dans
   `<monde>/arcadia_dungeon/models/<id>.json` et `<id>.png`. La version remplacée part dans
   `models/history/<id>/` (les 10 dernières) et la modification est notée dans l'historique d'administration
   (`serverconfig/arcadia_dungeon-history.jsonl`, genre `model`).
5. Le serveur l'envoie à tous les joueurs (`net/ModelChunk`), deux morceaux par joueur et par tick au plus. Un joueur
   qui se connecte reçoit de la même façon tous les modèles du monde.
6. Le client recolle, revérifie tout, charge la texture (texture dynamique) et reconstruit les rendus d'entités et
   de blocs à la fin du tick : le modèle change à l'écran sans redémarrage. C'est le chemin d'un rechargement de
   ressources, limité aux rendus ; il ne se produit qu'à une publication ou à la connexion.
7. Retour au défaut : `ModelUpload.reset(id)` ou la commande ; les fichiers sont supprimés, les joueurs reviennent
   au modèle par défaut.

Le publieur reçoit `net/ModelResult` (accepté, ou la raison du refus). Lecture pour tous ; aucune permission pour
recevoir les modèles. Protocole réseau en version 22.

## Commandes et export

```text
/arcadia_dungeon model list          modèles modifiés sur ce monde
/arcadia_dungeon model reset <id>    retour au modèle par défaut
/arcadia_dungeon model reload        relit le dossier du monde (hors du thread serveur) et renvoie tout
/arcadia_dungeon export <nom> modèles    catégorie « modèles » de l'export (aussi dans « tout »)
/arcadia_dungeon import <nom>            les modèles du pack sont publiés comme le ferait le staff
```

Les trois premières demandent `arcadia_dungeon.models.edit`. Dans un export, les modèles sont rangés dans
`data/<espace>/arcadia_models/<id>.json` et `<id>.png` ; à l'import, 16 Mio de modèles au plus par pack, et chaque
modèle repasse par les mêmes vérifications.

## Clips d'animation : publication

Les clips d'animation (lot A3) suivent le chemin des modèles, avec leurs propres paquets. Protocole réseau en
version 24.

1. Le client découpe le JSON du clip en morceaux de 30 Kio (`net/AnimUpload(model, state, index, total, data)`,
   9 morceaux au plus) et en envoie un tous les deux ticks (`ModelClient.publishClip(model, state, json)`, à la suite
   de ce qui attend déjà). `total` = 0 retire le clip (`ModelClient.resetClip(model, state)`).
2. Le serveur passe chaque morceau par `PacketGuard` (garde `anims`) : limiteur d'un morceau par tick et par joueur,
   puis permission `arcadia_dungeon.models.edit`. Un morceau limité ou refusé jette l'envoi, sans réponse.
3. Le clip recollé est vérifié hors du thread serveur (`model/AnimStore.check`) : identifiant de modèle connu
   (`ModelLimits.known`), nom d'état sûr (`AnimJson.validState` : `[a-z0-9_]`, 32 caractères au plus), 256 Kio au
   plus (`AnimJson.MAX_JSON_BYTES`), JSON au format et dans les bornes (`AnimJson.parse`). De retour sur le thread
   serveur : 24 clips au plus par modèle (`AnimJson.MAX_STATES` ; remplacer un clip déjà publié reste permis). Le
   serveur ne lit rien d'autre du clip : il garde et renvoie les octets tels quels.
4. S'il est bon, il est gardé en mémoire et écrit plus tard (`archive/DeferredFiles`) dans
   `<monde>/arcadia_dungeon/models/<id>/anim/<etat>.json`. La version remplacée ou retirée part dans
   `models/history/<id>/anim/<etat>/` (les 10 dernières) et la modification est notée dans l'historique
   d'administration (genre `anim`, cible `<id>/<etat>`, sans annulation).
5. Le serveur l'envoie à tous (`net/AnimSync(model, state, index, total, data)`, `total` = 0 pour un retrait), deux
   morceaux de clip par joueur et par tick au plus ; un joueur qui se connecte reçoit de la même façon tous les
   clips du monde. Le morceau de rang 0 recommence l'assemblage côté client.
6. Le client recolle (`ModelClient.receive(AnimSync)`) et donne le clip à `ClipLibrary.applyPublished`, qui le
   revérifie ; un retrait rend l'état au clip par défaut ou au code. À la déconnexion, `ModelClient.clear` appelle
   `ClipLibrary.clearPublished`.

Le publieur reçoit le `net/ModelResult` des modèles : `id` est l'identifiant du modèle, `reset` vaut vrai pour un
retrait, `problem` est vide si le clip est accepté, sinon la raison (préfixée par `clip <etat> :` pour un clip
refusé à la vérification). Les bornes des deux paquets (rang, nombre de morceaux, taille d'un morceau, longueur des
noms) sont vérifiées au décodage.

Démarrage et `/arcadia_dungeon model reload` relisent aussi les clips hors du thread serveur (`AnimStore.read` : un
fichier invalide, au nom interdit ou au-delà du 24e est signalé dans le journal et ignoré).

```text
/arcadia_dungeon model list                  modèles modifiés, puis clips publiés (modèle, état, taille, auteur)
/arcadia_dungeon model reset <id>            le modèle et tous ses clips publiés reviennent au défaut
/arcadia_dungeon model reset <id> <etat>     retire ce seul clip
```

Export et import : la catégorie « modèles » emporte les clips dans
`data/<espace>/arcadia_models/<id>/anim/<etat>.json` ; à l'import chaque clip repasse par les mêmes vérifications
(256 Kio par fichier, budget de 16 Mio partagé avec les modèles).

Preuves : `neoforge/src/gametest/.../AnimGameTests.java`, espace `-Pgametests=models` (publication en morceaux,
fichier écrit et clip renvoyé, refus, permission, limiteur, bornes des paquets, retrait, connexion, fichiers et
relecture, export puis import).

## Preuves

```powershell
./gradlew :core:test --offline --tests '*Model*'                       # format, validateur, bbmodel, parité
./gradlew :neoforge:runGameTestServer --offline -Pgametests=models     # publication, refus, garde, connexion, fichiers, export
./gradlew :neoforge:runSelfTest --offline -Pselftest=vitrine           # vitrine, puis un modèle publié et retiré à chaud
./gradlew :neoforge:runSelfTest --offline -Pselftest=vitrine -PcompiledModels  # la même avec les géométries compilées
```

Captures du remplacement à chaud : `docs/images/atelier/a1-modele-publie.png` et `a1-modele-defaut.png`.

## Restes connus

- UV par face : construits et relus, jamais vus en jeu (aucun modèle par défaut n'en a).
- (Corrigé le 02/12/2026, voir « Corrections d'audit ») La reconstruction ne touche plus que le rendu du modèle
  changé.
- L'auteur d'un modèle n'est pas gardé dans le fichier : après un redémarrage, `model list` ne le connaît plus (il
  reste dans l'historique d'administration).
- Les versions rangées dans `models/history/` ne sont pas encore proposées en jeu (ce sera l'écran Historique de
  l'éditeur).

## Éditeur en jeu (lot A2, 02/12/2026)

L'Atelier est un outil d'ArcadiaBuild, comme l'éditeur de salles ([EDITEUR.md](EDITEUR.md)) ; il ne s'ouvre pas
depuis le hub (touche J), qui n'a pas de section « Modèles ».

- Branchement (`integration/arcadiabuild`, journal « Atelier de modèles branché sur ArcadiaBuild ») : outil « Atelier
  de modèles » de la palette (`AtelierTool`, identifiant `arcadia_dungeon:model_atelier`, nœud ArcadiaBuild
  `arcadiabuild.tool.arcadia_dungeon.model_atelier`, icône `textures/gui/sprites/tool/model_atelier.png` dessinée
  ici), groupe « Modèles » du profil de barre d'outils du mode « Éditeur de donjon », et onglet « Atelier de
  modèles » du menu Fenêtre > Outils (`AtelierWindow`). Les options de l'outil et l'onglet montrent le même panneau
  (`AtelierPanel`) : choix du modèle avec son état, « Ouvrir dans l'Atelier », « Tous les modèles » ; un clic dans le
  monde avec l'outil ouvre le modèle choisi.
- Permission : comme les outils de l'éditeur de salles, le client ne fait que demander (`ToolActions`) ; le serveur
  juge (`ModelService.onAtelierOpen` : `PacketGuard` « models_open » puis `arcadia_dungeon.models.edit`, identifiant
  connu ou vide) et répond par `net/AtelierOpen`, qui ouvre l'écran.
- Raccourci : `/arcadia_dungeon atelier [id]` (même permission, même réponse).
- Sans identifiant : la liste `client/atelier/AtelierListScreen` (recherche, état par défaut / modifié / brouillon,
  vignette du modèle choisi ; un second clic sur une ligne ou « Ouvrir dans l'Atelier » ouvre l'éditeur). Avec un
  identifiant : l'écran plein `client/atelier/AtelierScreen`.
- Agencement : voir « Interface » plus bas (barre de menus, onglet, barre d'outils, trois colonnes, barre d'état) ;
  les fenêtres de choix (import, « Nouveau à partir de », historique) défilent à la molette.

- Vue 3D (`AtelierView`, `AtelierMesh`) : caméra en orbite (clic droit ou molette : tourner, Maj : déplacer, molette :
  zoom), grille, axes, vues face / côté / dessus / perspective, fil de fer, trois fonds, silhouette d'un joueur. Le
  maillage est relevé sur les pièces cuites par `ModelBakery` (ce que le jeu dessinera) et n'est refait que quand le
  modèle change ; il sert aussi au lancer de rayon (sélection, peinture sur le modèle).
- Structure (à droite) : os et cubes, œil (visible), soleil (lumineux), cadenas (verrouillé) avec info-bulle, glisser
  pour changer de parent, double-clic ou F2 pour renommer ; dupliquer, supprimer, copier / coller par le menu Édition
  et les raccourcis ; un os visé par les animations (`ModelLibrary.requiredBones`, dossier doré) demande une
  confirmation.
- Outils : déplacer, taille, tourner, pivot (poignées et champs numériques, gonflement), pas 1 / 0,5 / 0,25 / 0,125,
  miroir X (os `*_r` / `*_l`), « Ranger les UV » (`AtelierUv` : place libre pour un nouveau cube, rangement sans
  chevauchement, les pixels suivent).
- Peinture (`AtelierPaint`) : crayon, gomme, pot, pipette, trait, rectangle, taille, opacité, miroir, palette et
  couleurs récentes, sur le modèle ou sur la planche ; texture ×2 ; PNG lu depuis `import/<id>.png`.
- Aperçu animé (`AtelierPreview`) : le brouillon remplace le modèle chez ce client seul (`ModelLibrary.preview`) et
  une vraie entité joue repos, marche, chaque attaque, mort (ouverture pour un coffre), avec vitesse et pause.
- Annulation commune au modèle et à la peinture (128 étapes), brouillon local `config/arcadia_dungeon/atelier/drafts/`
  écrit hors du fil de rendu et repris à l'ouverture, import `atelier/import/*.bbmodel`, export
  `atelier/export/<id>.bbmodel` et `.png`, « Nouveau à partir de ».
- Publication (flux du socle), retour au défaut, historique : `net/ModelHistoryAsk` (liste ou restauration, gardé par
  `PacketGuard` puis la permission, fichiers lus hors du thread serveur) et `ModelHistoryList`. Protocole en version 23.

Preuve : `./gradlew :neoforge:runSelfTest --offline -Pselftest=atelier` (captures `docs/images/atelier/01-…` à
`23-…`). L'auto-test ouvre l'Atelier depuis ArcadiaBuild (outil choisi, panneau, réponse du serveur), puis passe par
les entrées de l'écran (`mouseClicked`, `mouseDragged`, `mouseReleased`, `keyPressed`, `charTyped`) aux coordonnées
de la dernière image : clics sur les boutons, les lignes de l'arbre et de la liste, glisser d'une poignée, glisser
dans l'arbre, cadre de sélection, saisie numérique et renommage au clavier, touches G / R / Tab / F1 / F2 / Échap,
entrées de la barre de menus (titre du menu puis entrée : Importer, Exporter, Annuler, Historique…),
fenêtres de choix (import, « Nouveau à partir de » avec molette, historique et restauration) ; il vérifie qu'aucun
bouton ne déborde et que le hub n'a pas de section « Modèles ».

Restes : touches non réassignables ; un geste d'attaque de
l'aperçu se joue à la vitesse du jeu ; la palette et le panneau ImGui d'ArcadiaBuild ne sont pas cliqués par
l'auto-test (il appelle ce qu'appellent l'icône et les boutons) ; raccourcis avec Ctrl ou Maj (annuler, copier,
dupliquer, ajout à la sélection) et pointeur réel jamais essayés ; un clic dans la fenêtre d'historique moins d'une
demi-seconde après son ouverture est ignoré par le limiteur du serveur, sans message ; restauration d'historique
sans GameTest ; non essayé avec des shaders.

## Animations par clés (lot A3, 02/12/2026)

- Moteur `core/anim` (Java pur) : `AnimClip` (durée en ticks, fin une fois / boucle / tenue, couches « remplace » ou
  « ajoute » avec poids, masque d'os, muet, solo ; repères ; événements son / effet / repère), `AnimCurve` (clés par
  canal, palier / linéaire / Bézier, poignées auto bornées par défaut), `AnimJson` (`schema_version` 1, bornes :
  1200 ticks, 8192 clés, 8 couches, 64 événements, 256 Kio ; champs inconnus gardés), `CompiledClip` (os résolus en
  indices, un échantillon par tick, lecture sans allocation, os « plus court chemin » échantillonnés en quaternions),
  `AnimBlend` (fondu, masque, additif), `AnimBaker` (cuire une animation codée en clés), `BbAnim` (animations d'un
  `.bbmodel`), `Skeleton`, `IkRig`, `IkSolver` (deux os analytique avec pôle, visée à un os, limites, miroir `_r`/`_l`).
- Valeurs : écarts au repos dans le repère des os du jeu, angles d'Euler en degrés par canal (`rx ry rz`), pixels
  (`tx ty tz` ; `ty` positif = vers le bas, repère des os du jeu, la géométrie ayant y vers le haut), échelles (`sx sy sz`). Un canal sans clé laisse passer l'animation codée.
- Rendu (`client/anim/ClipLibrary`, branché dans `EnemyModel.setupAnim`) : table d'états `idle`, `walk`, `death`,
  `hurt`, `intro`, `attack1`… ; chaque attaque se joue aussi par son état nommé `attack_<id de l'attaque>` (par
  exemple `attack_slam`, le régent), essayé avant `attack<rang>` : la correspondance rang → attaque est la table
  `EnemyAttackNames` (classe de l'ennemi), affichée par `content_list` et `help states`, et l'Atelier propose les états
  nommés dans la liste des états d'un ennemi ; ordre de choix : brouillon de l'Atelier, clip publié, clip par défaut
  (`assets/arcadia_dungeon/arcadia_anims/<modèle>/<état>.json`), sinon le code. Mode `overlay` (le code tourne, le clip
  recouvre ses canaux) ou `replace` (le code de l'état n'est pas appelé). Le temps vient des données d'entité ; le
  repère `strike` est recalé sur l'anticipation du serveur, que le clip ne peut pas changer.
- Rig : `assets/arcadia_dungeon/arcadia_rigs/<id>.json` ou `config/arcadia_dungeon/atelier/rig/<id>.json`, sinon déduit
  des noms (`arm_*`, `leg_*`, `hind_*`, `head`). La cinématique inverse est un outil d'édition : son résultat est cuit
  en clés de rotation.
- Onglet « Animer » (`client/atelier/AtelierAnim`) : liste des états (code / clip / brouillon), ligne de temps (feuille
  de clés par os, courbes avec F3, fenêtre de dégâts du serveur en rouge sur la règle, lecture seule), outils Tourner /
  Déplacer / IK, clé automatique, copier / coller / miroir de pose, bibliothèque de poses
  (`config/…/atelier/poses/<id>/`), pelure d'oignon, « Créer depuis le code », aperçu sur l'entité vivante, « Publier
  le clip », « Revenir au code », import / export des animations en `.bbmodel`. Brouillons : `config/…/atelier/anim/<id>/`.
- Restes connus : seuls les ennemis (`EnemyModel`) lisent la table d'états (PNJ, familier, tourelle, pièges, coffres :
  pas encore) ; l'état `intro` n'est déclenché par aucun rendu ; les événements `fx` sont gardés mais pas joués (son
  seulement) ; une seule couche est éditable dans l'onglet ; les poignées de Bézier ne se tirent pas à la souris ;
  signes des animations `.bbmodel` vérifiés contre la documentation du format, pas dans le logiciel (voir « Échanges
  et synchronisation ») ; clips par défaut relus à la connexion seulement.

Preuve : `./gradlew :core:test --offline --tests '*Anim*' --tests '*Ik*'` ; `-Pgametests=models` ;
`-Pselftest=atelier` (captures `docs/images/atelier/anim-01-…` à `anim-12-…`).

## Interface (02/12/2026) : agencement d'un modélisateur de bureau

Demande : l'écran reprend la disposition, les panneaux, les modes et les touches de Blockbench. Rien n'en est copié :
ni code, ni icône (les nôtres sont des grilles de 11 × 11 dessinées dans `client/atelier/AtelierUi`), ni logo.

- Thème sombre gris-bleu, accent bleu pour l'outil actif, le mode actif, la sélection et la tête de lecture ; seul
  « Publier » reste doré.
- De haut en bas : barre de menus (Fichier, Édition, puis Transformer et UV en Édition, Image en Peinture, Animation
  et Image clé en Animer, Affichage, Aide) ; onglet du document (croix : fermer, « + » : liste des modèles) ; barre
  d'outils : outils du mode en icônes à gauche (info-bulle au survol), accrochage 1 / 0,5 / 0,25 / 0,125, miroir ; à
  droite le sélecteur Édition | Peinture | Animer puis « Publier » (« Publier le clip » en mode Animer).
- Barre latérale gauche : Textures (vignette, nom, taille, texture ×2) et UV (onglets des six faces, planche avec les
  rectangles UV de la sélection, « Ranger les UV ») en Édition ; Textures et Peinture (planche à plat sur laquelle on
  peint, zoom) en Peinture ; Animations (états avec leur source : code, clip, brouillon) et Image clé en Animer.
- Vue 3D au centre : quadrillage fin sur le bloc central, grandes lignes autour, contour bleu clair de la sélection,
  trois boutons en haut à droite (fond, fil de fer, silhouette), repère d'axes cliquable en bas à droite (X : vue de
  côté, Y : dessus, Z : face). En mode Animer, la ligne de temps est sous la vue.
- Barre latérale droite : Élément (position, taille et gonflement, pivot, rotation, coin de couleur par axe) ou
  Couleur (pastille, code hexadécimal, carré saturation/luminosité, barre de teinte, récentes, palette) ou Os, puis
  Structure (compteur choisis / total, ajout d'un cube ou d'un os, os seuls en mode Animer).
- Barre d'état : nom du modèle, aperçu animé, dernier message (quelques secondes) puis aides de touches du mode,
  étapes à annuler, images par seconde.
- Les panneaux se replient d'un clic sur leur en-tête.
- Touches (préréglage de la référence) : V déplacer, S taille, R tourner, P pivot ; Ctrl+Z / Ctrl+Y ; Ctrl+C / Ctrl+V ;
  Ctrl+D ; Suppr ; Ctrl+A tout sélectionner ; F2 renommer ; H masquer ; 1 / 3 / 7 / 5 vues ; Espace lecture ; K clé ;
  F3 courbes ; F1 liste des raccourcis. G reste un second raccourci de « déplacer ».

Écarts connus avec la référence (après la passe 2, voir plus bas) : pas de calques ni de tampon, de dégradé ou de
sélection en peinture.

## Corrections d'audit (lot FIX, 02/12/2026)

- Envoi en morceaux : limiteur à seau de jetons (`PacketGuard` : 8 morceaux d'avance, un par tick) ; un envoi
  abandonné répond une erreur ; l'écran cesse d'attendre après 200 ticks sans réponse.
- Rendu : chaque rendu du mod compare `ModelLibrary.generation(id)` et recuit son seul modèle ; les rendus des autres
  mods ne sont jamais reconstruits ; les modèles par défaut sont lus une fois (vidés au rechargement des ressources).
- Deux éditeurs : `ModelUpload` porte l'empreinte de la version de départ ; base périmée = refus « conflit » avec le
  nom de l'autre (republier écrase) ; l'écran ouvert recharge une version publiée ailleurs s'il n'a rien de modifié,
  sinon prévient. Protocole réseau en version 25.
- Historique : la restauration recharge le document ; avec un travail non publié, il faut la confirmer.
- Modèle sans cube visible : refusé par le serveur et par l'écran ; os requis absents : confirmation avant l'envoi.
- UV par face : publication refusée par défaut (`allowFaceUvModels` de `arcadia_dungeon-server.toml`), leur rendu
  n'étant pas prouvé avec Sodium / Embeddium.
- Plafond global des modèles et clips publiés : `maxPublishedModelsMb` (24 Mio par défaut) ; les morceaux sont
  découpés à l'envoi (octets gardés une seule fois). Manifeste par empreinte et cache client : voir « Échanges et
  synchronisation » plus bas.
- `model reload` : vide d'abord les écritures en attente et se refait si une publication le croise.
- Disque : texture écrite avant la géométrie, puis `<id>.sum` (empreinte de la paire, vérifiée à la relecture) ; un
  échec d'écriture prévient le staff connecté (une alerte par minute au plus).

## Interface, passe 2 (lot U1, 02/12/2026)

Retour d'essai : « pas super ergo et pas super belle ». L'agencement ne change pas ; la matière et les gestes, si.
Rien ne vient d'un autre projet : jetons, icônes et tracés sont les nôtres.

Apparence :
- `AtelierTheme` : tous les jetons (fonds d'encre, filets cuivrés éclairés par le haut, tailles, durées). Un rôle par
  accent : bleu arcane pour ce qu'on manipule (sélection, outil actif, focus), ambre pour ce qu'on touche (survol,
  tête de lecture, valeur glissée), bronze pour la structure (titres, filets) ; « Publier » reste le seul bouton plein.
- Coins : pas de rectangle arrondi anticrénelé dans le mod, donc le repli de la charte, des coins coupés d'un pixel
  (`AtelierUi.soft`). Panneaux séparés par 2 px de vide, en-têtes nets, ombre sous ce qui flotte seulement.
- Icônes : planche `textures/gui/atelier/icons.png` produite par `tools/atelier/generate_icons.py` (contour d'une
  épaisseur, 64 icônes), teintée au rendu (`AtelierIcons`). Plus aucune icône en caractères.
- Texte à l'échelle 1, sans ombre ; graduations de la ligne de temps à 0,75 seulement quand un pixel d'interface
  vaut au moins deux pixels réels. Un libellé trop long est coupé avec « … » et repris en info-bulle ; les aides de
  la barre d'état disparaissent en entier plutôt que d'être coupées.
- Survols et sélections en fondu, info-bulle avec le raccourci sur chaque bouton, messages en notification (3 s,
  en bas à droite) en plus de la barre d'état.
- Vue 3D : grille en fondu, disque de sol, contour de sélection bleu, poignées épaisses qui passent à l'ambre au
  survol, silhouette du joueur atténuée.
- Ligne de temps : pistes alternées, clés en losange, tête de lecture ambre avec poignée, zone de dégâts hachurée.
- Accueil (`AtelierListScreen`, `AtelierThumbs`) : une vignette rendue par modèle, recherche, état (défaut, publié,
  brouillon).

Gestes :
- Séparateurs redimensionnables (gauche, droite, ligne de temps, hauteur du panneau du haut) et panneaux repliables,
  mémorisés avec le reste dans `config/arcadia_dungeon/atelier/prefs.json` (`AtelierPrefs`).
- Champ numérique : clic pour saisir, glisser horizontal pour faire varier (Maj : dixième de pas, Ctrl : pas entier),
  une seule étape d'annulation.
- Clic droit : arbre, vue 3D, ligne de temps (clé, état), planche de texture.
- Plusieurs modèles ouverts en onglets (`AtelierTabs`), pastille ambre sur un onglet non enregistré, confirmation
  avant de perdre un travail (fermer un onglet, importer, « Nouveau à partir de », revenir au défaut).
- Poignées en repère global ou local (Ctrl+L), double-clic ou F2 pour renommer, glisser-déposer dans l'arbre avec
  repère d'insertion, recherche dans l'arbre (Ctrl+F).
- Raccourcis reconfigurables (Ctrl+K : clic sur une ligne puis la touche ; retour arrière : aucun ; bouton
  « Préréglage Blockbench »), palette de commandes (F4), liste d'historique cliquable (Ctrl+H).
- Courbes : poignées de Bézier tirées à la souris (la clé passe en poignées libres).
- Molette : zoom vers le curseur ; Maj+F : cadrer la sélection.
- Échelle d'interface propre à l'Atelier (`AtelierScale`, Ctrl + / Ctrl −, automatique par défaut), toujours au
  moins 640 × 360 pixels d'interface ; l'échelle du jeu revient à la fermeture.

Code : `AtelierScreen` (plus de 2 000 lignes) est découpé ; aucun fichier de `client/atelier` ne dépasse environ
500 lignes. État dans `AtelierScreenState`, barres dans `AtelierBars`, panneaux dans `AtelierSide` et `AtelierTree`,
vue dans `AtelierViewport`, fenêtres dans `AtelierOverlays` et `AtelierMenus`, actions dans `AtelierActions` et
`AtelierPublish`, touches dans `AtelierKeys`.

Preuve : `./gradlew :neoforge:runSelfTest --offline -Pselftest=atelier` joue en plus : glisser d'un champ,
séparateur tiré puis ramené, panneau replié (relu dans `prefs.json`), menus contextuels (arbre, texture, vue, clé),
palette de commandes, touche réassignée puis utilisée, liste d'historique, recherche, double-clic, deux onglets,
confirmation, poignée de Bézier, fenêtre en 640 × 360 et 1920 × 1080 sans bouton qui déborde. Captures :
`docs/images/atelier/v2-01-accueil.png` à `v2-20-animation-640x360.png`.

Restes : coins réellement arrondis ; calques de peinture. (La création depuis zéro est faite : section suivante.)

## Créer un modèle depuis zéro (lot U2, 02/12/2026)

« Nouveau modèle » : bouton de l'accueil, menu Fichier de l'éditeur, palette de commandes, Ctrl+Maj+N. L'assistant
(`AtelierNewScreen`) demande :

- un identifiant (`a-z`, `0-9`, `_`, 32 caractères au plus ; refusé s'il est déjà pris par un modèle du mod, un
  modèle personnalisé, un brouillon ou un onglet ouvert ; `history` et `anim` sont réservés) ;
- un nom affiché (48 caractères au plus, champ racine `name` du JSON, gardé par le serveur) ;
- une taille de texture carrée : 16, 32, 64, 128, 256 ou 512 (les tailles trop petites pour le gabarit sont grisées) ;
- un point de départ : vide (un os `root`), un gabarit maison, « dupliquer un modèle » ou « importer un `.bbmodel` ».

Gabarits (`core` `ModelTemplates`, écrits pour ce mod) : humanoïde, quadrupède, créature volante, objet ou arme, bloc
décoratif. Leurs os portent les noms attendus par les animations codées et les chaînes d'IK du type correspondant
(l'humanoïde a `root`, `leg_r`, `leg_l`, `body`, `head`, `core`, `arm_r`, `weapon`, `arm_l`, `shield`). La texture
naît transparente ; « Une couleur par cube » remplit les UV de chaque cube d'une teinte pour voir le volume.

Le modèle s'ouvre en brouillon local ; « Publier » en fait un **modèle personnalisé** :

- même chemin que les modèles par défaut modifiés : mêmes vérifications et plafonds (`ModelLimits`), même permission,
  mêmes paquets bornés, historique (`create`, `delete`), synchro à la connexion, export et import en datapack ;
- 64 modèles personnalisés au plus par monde (`ModelLimits.MAX_CUSTOM`), relus au démarrage depuis
  `<monde>/arcadia_dungeon/models/<id>.json` ;
- listés en tête de l'accueil avec l'étiquette « perso » ; le nom affiché apparaît dans la barre d'état ;
- supprimables : touche Suppr sur l'accueil (deux appuis), « Revenir au défaut » dans l'éditeur (confirmation) ou
  `/arcadia_dungeon model reset <id>` ; ses clips partent avec lui. La suppression est **refusée** tant qu'un ennemi
  le porte (le message nomme les ennemis).

### Habiller un ennemi

Les définitions d'ennemis ont un champ facultatif `model` (identifiant d'un modèle du mod ou personnalisé). Il se
règle dans le menu d'administration, onglet Ennemis, champ « Modèle » ; vide = modèle d'origine. Un modèle
personnalisé introuvable est refusé à l'enregistrement ; s'il disparaît ensuite, l'ennemi retombe sur son modèle
d'origine. L'identifiant voyage par une donnée synchronisée de l'entité, le rendu vient de `ModelLibrary`
(`EnemyRenderer.wear`).

Animations : les animations codées du type sont toujours jouées. Un os qu'elles demandent et que le modèle n'a pas
devient à la cuisson un os vide (sans cube), rattaché au parent qu'il a dans le modèle par défaut du type (sinon à la
racine) : seul ce point reste immobile (`ModelLibrary.bakeAs`, `RequiredBones.placeholders`). Le journal le dit une
fois par couple hôte/modèle (`models event=missing_bones host=… model=… bones=[…]`). À la publication, l'Atelier
liste les os manquants pour les ennemis qui portent vraiment ce modèle (table de contenu reçue), sinon pour tous les
ennemis (`ModelHosts`) ; le menu admin et `content_assign` (champ `missing_bones`) donnent la même réponse. Les clips
publiés pour le modèle sont joués dans tous les cas. Un modèle personnalisé accepte des états libres (nom au choix), joués
par la commande d'aperçu.

```
/arcadia_dungeon model spawn <id> [etat|-] [type]   mannequin habillé du modèle, devant soi
/arcadia_dungeon model despawn                      retire ses mannequins
```

Depuis la passe 4, le mannequin existe pour tous les types (voir « En jeu » plus bas) et se pose aussi par le
menu « En jeu » de l'Atelier.

Le mannequin est inoffensif (sans IA, invulnérable, muet), réservé à la permission de l'Atelier, limité à 4 par
joueur, retiré au bout de 5 minutes, à la déconnexion et à l'arrêt du serveur ; il reste en difficulté paisible (l'ennemi mannequin n'y disparaît pas). Un corps donné (`scale`, `box`) ou le réglage de contenu qui porte le modèle fixe son échelle ; rejouer le même état le relance ; `model play` refuse un état sans clip publié.

Preuves : `core` `ModelTemplatesTest` ; GameTests `CustomModelGameTests` ; `-Pselftest=atelier` crée un modèle vide
(deux cubes, peinture, publication), puis un humanoïde depuis le gabarit (clé d'animation, clip publié), l'attribue
au soldat, vérifie le rendu de l'ennemi vivant, le refus de suppression, le mannequin et l'accueil. Captures :
`docs/images/atelier/v2-nouveau-01-assistant.png` à `v2-nouveau-13-accueil-personnalises.png`.

Restes : pas de définitions de PNJ en données ni d'onglet PNJ, donc pas de champ `model` pour eux ; le configurateur
n'a ni échelle ni boîte de collision ; dans l'auto-test, l'attribution passe par `ContentService.saveEnemy` (ce
qu'appelle l'onglet Ennemis) et non par des clics dans le hub.

## Modèles et animations pour tout le contenu (passe 3, 02/12/2026)

- **Personnages du lieu central** : le hub d'administration a une section « Personnages ». Le champ Modèle habille
  un personnage d'un modèle de l'Atelier (vide : son modèle d'origine ; modèle introuvable ou qui ne se cuit pas :
  repli sur l'origine). Fichier `<monde>/arcadia_dungeon/npcs.json`, lu hors du thread serveur au démarrage.
- **Échelle et boîte de collision** : champs `scale` (0,25 à 4), `box_width` (0 ou 0,2 à 4) et `box_height` (0 ou
  0,2 à 6) d'un ennemi ou d'un personnage, acceptés seulement avec un modèle personnalisé. Le serveur valide, pose
  l'attribut d'échelle du jeu et synchronise la boîte : client et serveur ont les mêmes dimensions. Un ennemi déjà
  en place garde son corps ; un personnage en place prend le nouveau réglage au tick suivant. La boîte est
  multipliée par l'échelle (échelle 4 et boîte 4 × 6 : jusqu'à 16 × 24 blocs). Le 1,5 de l'aide n'est qu'un exemple.
  Pour le boss d'un donjon, l'échelle du donjon (`boss.scale`) se **multiplie** à celle du réglage au lancement de la
  partie (réglage 3 sur un donjon d'échelle 1,8 : 5,4) ; l'attribut du jeu borne le produit à 16.
- **Clips pour tout** : personnages (`idle`, `walk`, `talk`), familier (`idle`, `walk`, `bite`, `pounce`,
  `recall`), tourelle (`idle`, `deploy`, `fold`, `shoot`), pièges (`idle`, `warn`, `trigger`, `off`) et coffres
  (`idle`, `open`). Sans clip publié, l'animation codée joue comme avant.
- **États libres** : menu Clip, « Nouvel état… », « Renommer l'état… », « Supprimer l'état ». Un état libre se joue
  par l'aperçu, par `/arcadia_dungeon model spawn <id> <état>` et par `/arcadia_dungeon model play [état]`, qui
  fait jouer l'état aux mannequins du joueur (sans argument : retour au repos). Renommer un état publié ne retire
  rien tout de suite : l'ancien clip reste sur le serveur jusqu'à la publication acceptée du nouveau nom (la ligne
  d'état le dit) ; supprimer un état publié demande un second clic, puis retire son clip du serveur.
- **Couches** : menu Clip, « Ajouter une couche additive » (8 au plus), poids par pas de 0,25, mode remplace ou
  ajoute, masque d'os. Le panneau Image clé montre la couche active ; les clés vont sur elle.
- **Événements de clip** : clic droit sur la règle, ou menu Clip : son, effet, secousse. Liste blanche dans
  `core/anim/AnimEvents` : sons de l'espace `arcadia_dungeon` seulement, effets `flash`, `shockwave`, `sparks`,
  `smoke`, `glow`, secousses `light`, `medium`, `strong`. Le serveur refuse tout clip qui en sort ; le client ne
  rejoue pas un même son, un même effet ni une secousse à moins de 10 ticks par source (éclair `flash` : 20 ticks par
  source et un par seconde au plus, toutes sources confondues). Un clip en boucle de moins de 20 ticks qui porte un
  `flash` ou une secousse est refusé. Les coffres ne jouent pas les événements.
- **UV par face** : clic droit sur la planche de texture : « Passer en UV par face », puis déplacer, élargir,
  tourner d'un quart de tour ou masquer la face de l'onglet actif ; « Revenir à l'UV boîte » défait. L'export et
  l'import `.bbmodel` gardent les six rectangles. La publication d'un modèle en UV par face reste soumise à
  `allowFaceUvModels`.
- **Échelle par défaut** : selon la fenêtre, 1 jusqu'à 540 px de haut, 2 en 1280 × 720 et 1920 × 1080, 3 en
  2560 × 1440 (jamais moins de 640 × 360 unités d'interface).
- **Refus de permission** : un paquet d'administration refusé affiche « Permission requise » au joueur, une fois
  par minute au plus.
- Protocole réseau 27 (`ContentState` porte les personnages, actions `SAVE_NPC` et `RESTORE_NPC`).

Restes : voir « Limites » en fin de document.

Captures : `docs/images/atelier/v3-01-configurateur-personnages.png` à `v3-20-animer-2560x1440.png`.

## Échanges et synchronisation (passe 3, 02/12/2026)

- **Manifeste** : à la connexion le serveur n'envoie plus les contenus mais leur liste (`net/ModelManifest`, pages
  de 200 entrées, 16 pages au plus) : une clé (`<modèle>` ou `<modèle>/<état>` pour un clip), une empreinte SHA-256
  et une taille. Le client garde ce qui est déjà appliqué sous la même empreinte, reprend du cache disque ce qu'il
  y trouve, et ne demande que le reste (`net/ModelWant`, borné et limité en débit derrière `PacketGuard`).
  Un second login ne télécharge donc rien ; un modèle republié est renvoyé seul.
- **Cache disque du client** : `<dossier du jeu>/arcadia_dungeon/cache/sync/<empreinte>.bin` (`core/sync/SyncCache`),
  lu et écrit hors du thread client, empreinte revérifiée à chaque lecture (un fichier abîmé est jeté et le contenu
  redemandé). Borné à 64 Mio et 1024 fichiers ; nettoyé à chaque connexion : les plus anciens par date de dernier
  usage, les fichiers étrangers et les écritures interrompues partent. Le supprimer est sans risque.
- **Envoi compressé** : `core/sync/SyncPack` compresse (deflate) un contenu s'il y gagne au moins 10 % ; la
  décompression n'alloue jamais plus que la taille annoncée. Empreinte et flux compressé sont calculés une seule
  fois par contenu, hors du thread serveur (`model/SyncWire`). Les plafonds de taille par modèle, par clip et
  global (`maxPublishedModelsMb`) sont inchangés. Protocole réseau 28.
- **Bedrock** : Fichier → Exporter écrit aussi `atelier/export/<id>.geo.json` (géométrie, `format_version` 1.12.0)
  et, depuis l'onglet Animer, `<id>.animation.json` (1.8.0). L'import accepte `.geo.json` (1.12.0 et ancien 1.8.0)
  comme modèle et `.animation.json` comme animations. Perdu à l'export : os lumineux, noms de cubes, poignées de
  courbe libres (relues en courbe automatique), secousses et marqueurs ; les couches sont aplaties. Les
  expressions Molang sont refusées à l'import : constantes seulement.
- **Signes des animations `.bbmodel`** : la page publique « The .bbmodel format » du wiki de Blockbench dit, pour
  la version 5.0 du format, que les valeurs des clés étaient jusque-là inversées sur l'axe x pour la position et
  sur les axes x et y pour la rotation, et qu'elles ne le sont plus ; les groupes sont aussi écrits à part de
  l'arbre. `core/anim/BbAnim.sign` porte cette règle (fichier en format 5 : rotation x et y, position x et y
  retournées vers le jeu ; avant : position y seule), `meta.format_version` choisit. Les fichiers d'essai
  `core/src/test/resources/exchange/hand_v4.bbmodel` et `hand_v5.bbmodel`, écrits à la main d'après cette page,
  décrivent le même geste dans les deux conventions et donnent le même clip ; l'aller-retour export puis import
  redonne le clip à 2e-3 près.

Non vérifié, faute d'avoir ouvert le vrai Blockbench : qu'un fichier exporté s'y ouvre et s'y joue dans le bon sens
(les deux conventions sont cohérentes entre elles et avec la documentation, pas confrontées au logiciel) ; le sens de
l'axe z des positions ; les fichiers Bedrock n'ont été relus ni par Blockbench ni par le jeu Bedrock.

Preuves : `:core:test --tests '*Sync*' --tests '*Bedrock*' --tests '*BbAnim*' --tests '*BbModel*'` ;
`-Pgametests=models` (second login sans morceau, modèle changé renvoyé seul) ; `-Pselftest=vitrine` (modèle repris
du cache sans rien redemander).

## Pilotage complet par un assistant (passe 3, 02/12/2026)

Tout ce que l'Atelier sait faire a son outil MCP (`docs/MCP.md`, 55 outils) : états libres, couches et poids,
événements de clip, UV par face, interpolation et poignées de Bézier, copier, coller, dupliquer, symétrie, poses,
import et export `.bbmodel` et Bedrock (contenu dans l'appel, aucun fichier), copie et suppression d'un modèle,
historique et restauration, attribution d'un modèle et d'une échelle à un ennemi ou à un personnage, captures de la
seule vue 3D (un angle, planche de plusieurs angles, bande d'images d'un état). Les outils passent par les mêmes
méthodes que l'interface ; trois accès ont été ouverts pour eux dans l'éditeur : `AtelierNewScreen.pickSource`,
`AtelierAnim.importClips` et `AtelierScreen.restoreVersion`.

Preuve : `-Pselftest=mcp` appelle chaque outil et vérifie le résultat dans l'éditeur ; captures
`docs/images/atelier/v3-mcp-01-…` à `v3-mcp-08-…`.

### Derniers outils (passe 4, 02/12/2026)

L'assistant a maintenant 65 outils : `atelier_ik` (chaînes de cinématique inverse déclarées dans `rig/<id>.json`,
cible visée à la tête de lecture), `atelier_bake` (animation codée d'un état cuite en clés, comme le bouton
« Cuire », ou bout de chaîne tenu sur une cible tick après tick), `atelier_pose_library` (bibliothèque de poses :
lister, enregistrer, appliquer, supprimer ; code sorti dans `AtelierPoseLibrary`), `atelier_texture_import` (PNG en
base64, 16 à 512 pixels, taille vérifiée avant le décodage) et `atelier_import_chunk` (contenu jusqu'à 4 Mio en
morceaux). Côté administration : `admin_history` (page, filtre, annulation) et `content_import` (packs importables).
Le chemin de l'éditeur est le même que celui de l'interface : `AtelierAnim.declareRig`, `AtelierAnim.library()`.

## En jeu, résultats structurés et détachement (passe 4, 02/12/2026)

Protocole réseau 29. L'éditeur a un menu **En jeu** (aussi dans la palette de commandes) ; chaque entrée envoie
une commande du mod et lit sa réponse structurée, pas le chat.

| Entrée du menu | Commande | Effet |
|---|---|---|
| Poser un mannequin en jeu | `model spawn <id> [état ou -] [type]` | mannequin du modèle ouvert, devant soi ; dans l'onglet Animer il joue l'état choisi |
| Jouer l'état sur mes mannequins | `model play <état>` | tous les mannequins du joueur, de tous types |
| Mannequins au repos | `model play` | retour à l'animation habituelle |
| Retirer mes mannequins | `model despawn` | |
| Jouer en jeu sur la cible regardée | `model playat <état>` | l'entité réelle ou le coffre que le joueur regarde (portée 16) |
| Arrêter (cible regardée) | `model playat -` | |
| Détacher ce modèle partout | `model detach <id>` puis `model detach <id> confirm` | voir plus bas |

- **Mannequins de tous les types** : `type` parmi `enemy`, `npc`, `familiar`, `turret`, `trap`, `chest`. Un modèle
  par défaut prend le type de son entité (personnage, familier, tourelle, piège, coffre, ennemi) sans rien demander.
  Un modèle personnalisé ouvre une petite fenêtre : **Ennemi** ou **Personnage** (les autres entités ne portent
  que leur propre modèle : refus `kind_unsupported`). Mannequins non persistants, 4 au plus par joueur, retirés
  au bout de 5 minutes. Le mannequin montre la version **publiée**, pas le brouillon.
- **État joué** : un état forcé se voit quand un clip de ce nom est publié (ou en brouillon chez ce client) ; sans
  clip, l'entité garde son animation habituelle et le serveur répond quand même « joué ». Exception : un coffre
  mannequin joue l'ouverture codée pour l'état `open`. L'état reste joué une fois l'écran fermé ; le panneau de
  l'outil d'ArcadiaBuild a quatre boutons (mannequin du modèle choisi, rejouer le dernier état sur la cible
  regardée, arrêter, retirer les mannequins) et affiche la réponse du serveur.
- **Résultats structurés** : le serveur envoie pour chaque commande du mod un `CommandResult` (réussite, clé de
  traduction, arguments) ; l'Atelier affiche ce texte dans la langue du client, en barre d'état et en
  notification (vert ou rouge). Les refus de mannequin sont `arcadia_dungeon.model.spawn.<code>` :
  `unknown_model`, `bad_state`, `bad_kind`, `kind_unsupported`, `cap`, `no_entity`, `world_refused`.
  Sans la permission de l'Atelier, les commandes de modèles ne sont pas dans l'arbre du joueur : le menu le dit
  sans rien envoyer. L'arbre est renvoyé dans la seconde quand une permission ou `debugCommands` change.
- **Message ignoré** : quand le serveur ignore un message de l'éditeur (`GuardNotice` : `too_soon`, `denied`,
  `too_big`, `invalid`, au plus un avis par 40 ticks), la publication d'un modèle ou d'un clip, la restauration
  ou la demande d'historique en attente s'arrête avec ce texte au lieu d'attendre.
- **Détacher partout** : « Détacher ce modèle partout » demande d'abord au serveur qui porte le modèle, puis ouvre
  une fenêtre de confirmation qui nomme les porteurs (4 au plus, puis « … »). Confirmer détache ennemis et
  personnages ; chacun a son entrée dans l'historique d'administration, annulable. La même fenêtre s'ouvre seule
  quand la suppression d'un modèle personnalisé est refusée parce qu'il est porté ; après le détachement, la
  suppression se redemande.
- **Allures de personnages** : elles sont dans l'historique d'administration (genre « Allure de personnage ») et
  dans l'export en datapack (catégorie modèles, dossier `dungeon_npc_look`). La section Personnages du
  configurateur le dit et a un bouton « Historique des allures » (historique filtré).
- Code : `client/atelier/AtelierInGame`, `client/ServerReplies`, attente levée dans `AtelierPublish.guards`.

Preuve : `-Pselftest=atelier` (`AtelierV4Scenario`) pose par le menu un mannequin du marchand, du familier, de la
tourelle, d'un coffre, d'un piège, puis d'un modèle personnalisé en personnage et en ennemi, joue et arrête un
état sur le coffre regardé, vérifie le refus `cap` affiché, le raccourci vers l'historique des allures, la
suppression refusée qui propose de détacher, le détachement confirmé et une demande d'historique ignorée.
Captures : `docs/images/atelier/v4-01-…` à `v4-10-…`.

## UV tirés à la souris, événements des coffres, fichiers hors du fil de rendu (passe 5, 02/12/2026)

- **Rectangles d'UV par face à la souris** (`client/atelier/AtelierUvDrag`, mode Édition, panneau UV) : avec un cube
  en UV par face choisi, la face de l'onglet actif porte huit poignées (coins et milieux des bords). Glisser
  l'intérieur du rectangle le déplace ; glisser un bord ou un coin le redimensionne. Un clic sur le rectangle d'une
  autre face du cube rend cette face active. Les bords tombent toujours sur un pixel entier de la texture, le
  rectangle reste dans la texture et garde au moins un pixel de côté ; le sens (retourné) et la rotation de la face
  sont gardés. Le geste vaut pour tous les cubes choisis en UV par face (même écart, borné pour que tous restent
  valides) et ne fait qu'une étape d'annulation (« Déplacer l'UV d'une face », « Redimensionner l'UV d'une face »).
  Le menu du clic droit (un pixel à la fois, tourner, masquer) et l'outil `atelier_face_uv` restent.
- **Événements de clip des coffres** : un coffre joue les événements (son, effet, secousse, éclair) de tout clip
  qu'il joue, et plus seulement d'un état forcé : clip d'ouverture (`open`) ou de repos (`idle`) d'un coffre de
  donjon (bloc du mod et coffre du jeu rendu par le mod dans un donjon), état forcé d'un bloc (`model playat`),
  coffre mannequin (`model spawn chest_<allure>`), et aperçu de l'Atelier (joués là où se tient le joueur). Les
  événements se posent comme pour un ennemi : onglet Animer d'un modèle `chest_<allure>`, menu Animation >
  événements (son du mod, effet, secousse) au tick de la tête de lecture, puis « Publier le clip ». Mêmes listes
  blanches et mêmes délais par source (`core/anim/AnimEvents`).
- **Fichiers hors du fil de rendu** (`client/atelier/AtelierIo`) : une seule file pour toutes les lectures et
  écritures locales de l'Atelier, dans l'ordre demandé ; écriture atomique (fichier `.tmp`, puis déplacement
  atomique, avec repli sur un remplacement simple). Y passent : brouillons de modèles (écriture, suppression),
  brouillons de clips (lus à l'ouverture de l'onglet Animer, sans attendre sur le fil de rendu), bibliothèque de
  poses (liste, lecture, écriture), rig déclaré (le rig déduit des noms sert en attendant), import d'animations
  (lecture et analyse, 4 Mio au plus), export `.bbmodel` / Bedrock des animations, et la réduction en clés de
  « Créer depuis le code » (l'échantillonnage du code reste sur le fil du client, il pose l'entité). Le résultat
  est appliqué sur le fil du client ; la ligne de temps affiche « En cours… » à la place du compteur de ticks.
- **Annulation bornée en octets** (`AtelierHistory`, pile dans `core/image/ImageHistory`) : 128 étapes, et 32 Mio
  d'images en tout pour annuler et rétablir ; au-delà, les étapes les plus anciennes partent.
- **Annulation par zones** (`ImageHistory`, `ImageDelta`, `PixelPatch`) : une étape tout juste gardée ne tient que
  des références ; dès que l'étape suivante commence (ou qu'on annule), elle ne garde plus que les zones changées
  (blocs de 64 pixels) de l'image composée et de chaque calque, plus les réglages et l'ordre des calques. Les
  calques se retrouvent d'une étape à l'autre par leur identité ; un calque disparu ou une image d'une autre taille
  est gardé entier. Annuler rend des tableaux neufs (ou des calques partagés marqués « à copier avant d'écrire ») :
  aucun tableau tenu ailleurs (geste en cours, image affichée) n'est écrit. Preuve : `core` `ImageHistoryTest`
  (aller-retour annuler/rétablir avec calques, fusion, taille, sélection, déplacement ; 65 étapes en 512 × 512 sous
  8 Mio).
- **Pinceau** : un coup de pinceau ne recopie et ne renvoie à la carte graphique que son rectangle
  (`AtelierTouched`, `AtelierView.sync`) ; l'image entière ne repart qu'après une annulation, un import, un
  changement de taille ou un changement d'onglet.
- **Retour au défaut** : le brouillon local du modèle est supprimé tout de suite et n'est pas réécrit (ni par la
  sauvegarde régulière, ni à la fermeture pendant l'attente du serveur) ; le modèle ne revient plus comme
  « modifié » à l'ouverture suivante.
- **Note « échelle et boîte »** (configurateur, section Personnages) : elle dit ce qui vaut pour le modèle saisi.
  Sans modèle personnalisé : échelle 1 et boîte du type, réglages ignorés. Avec : l'échelle réglée et la boîte
  réelle en jeu (boîte réglée, ou celle du type si le champ vaut 0, multipliée par l'échelle). Hors bornes : le
  serveur refusera.
- **Noms coupés** : dans la feuille de clés, un nom d'os coupé a une info-bulle avec le nom complet (l'arbre de la
  structure l'avait déjà) ; le texte « Clé au tick … » du panneau Image clé est coupé à la largeur du panneau.

Preuve : `-Pselftest=atelier` (`AtelierV5Scenario`) tire le rectangle de la face nord à la souris (déplacement de 3
et 2 pixels malgré une arrivée entre deux pixels, coin bas-droit, arrêt aux bords de la texture, chaque geste
annulé d'un coup), vérifie qu'un coup de crayon n'envoie qu'un pixel, que le brouillon disparaît après le retour
au défaut, puis pose un son, un effet et une secousse sur un clip de `chest_boss`, le publie et attend que le
coffre mannequin les joue. Captures : `docs/images/atelier/v5-01-…` à `v5-04-…`.

## Peinture fine, éditeur d'image et dépliage UV à la main (passe 6, 02/12/2026)

**Défaut reproduit** (modèle en texture 512) : la planche du panneau de gauche faisait toujours tenir toute la
texture dans le panneau (environ 0,3 pixel d'écran par pixel de texture : une touche couvrait 3 pixels et le pixel
visé n'était pas celui peint) ; aucun zoom ni déplacement de la planche ; pinceau de 1 à 8 seulement ; vue 3D
arrêtée à 0,4 bloc avec un plan de coupe proche fixe de 0,05 bloc (on traversait le modèle avant de voir un pixel) ;
dans la vue 3D, un geste rapide ne posait qu'un point par évènement de souris (trous). Ce qui est levé :

- **Planche zoomable** (`AtelierCanvas`) : molette vers le curseur par paliers entiers (¼, ½, 1, 2, 3, 4, 6, 8, 12,
  16, 24, 32, 48, 64×) ; avec des paliers entiers, chaque pixel de texture tombe sur des pixels d'écran entiers et
  le pixel sous le curseur est exactement celui peint. Grille de pixels dès 8×, case du pinceau entourée, damier
  sous les pixels transparents, coordonnées du pixel visé au pied du panneau, bouton du milieu pour déplacer.
- **Pinceau de 1 à 64 pixels** : `[` et `]` (réassignables), ou clic sur « Pinceau n ».
- **Vue 3D** : distance minimale 0,03 bloc, plan de coupe proche qui suit la distance (1 % de la distance), zoom
  vers le curseur gardé ; le pointé lit le pixel par arrondi inférieur exact des UV (`AtelierStroke.texel`).
- **Loupe** : dans la vue 3D en mode Peinture et dans l'éditeur d'image (zoom < 8×), 9 × 9 pixels autour du pixel
  visé, agrandis, avec ses coordonnées.
- **Tracé continu** : dans la vue 3D, le trajet de la souris entre deux évènements est rééchantillonné au
  demi-pixel d'écran ; deux points voisins sur la même face sont reliés en ligne de texture.
- **Performances** : un coup de pinceau ne recompose et ne renvoie que son rectangle (`AtelierLayers.touch`,
  `AtelierTouched`) ; une étape d'annulation garde les calques sans copier leurs pixels (copie à la première
  retouche du calque) et compte en octets dans la borne de 32 Mio. Les plafonds de taille restent à 512 (pas de
  texture 1024 : le format, le réseau et la validation sont bornés à 512).

**Éditeur d'image** (`AtelierImage`, `AtelierImageOps`, `AtelierImageDraw`, cœur `core/image`) : bouton « Éditeur
d'image » de la barre d'outils de Peinture, ou `P`. La texture prend toute la vue (zoom jusqu'à 64×, grille, zoom
vers le curseur, `Ctrl+0` tout voir) et la vue 3D devient un aperçu réduit dans le coin, mis à jour en direct.
- **Calques** (panneau du bas à gauche) : ajouter, supprimer, monter, descendre, fusionner vers le bas, masquer,
  opacité par pas de 10 %, verrou d'alpha, modes normal, multiplier, écran, addition ; 16 au plus. L'image du
  modèle est la composition des calques ; ils sont enregistrés avec le brouillon (`drafts/<id>.layers`, compressé,
  8 Mio au plus) et aplatis à la publication. Ranger les UV, importer un PNG à la place de l'image ou changer la
  taille aplatit les calques.
- **Outils** : pinceau `B`, crayon `N`, gomme `E`, pot `G` (tolérance), dégradé `Maj+G` (couleur principale vers
  secondaire), ligne `Maj+U`, rectangle `U`, ellipse `Ctrl+Maj+U`, pipette `I` (ou `Alt+clic`), tampon `S`
  (`Alt+clic` : source), sélection rectangle `M`, ellipse `Maj+M`, lasso `L`, baguette magique `W` (tolérance,
  contiguë ou non), déplacer la sélection `V` (`Alt` : copie). `Maj` ajoute à la sélection, `Alt` retire. `X`
  échange les couleurs. Symétrie horizontale (`M` de la Peinture) et verticale (panneau Réglages).
- **Sélection** : tout `Ctrl+A`, rien `Ctrl+D`, inverser `Ctrl+Maj+I`, îles d'UV des cubes ou faces choisis ;
  copier, couper, coller (`Ctrl+C`, `Ctrl+X`, `Ctrl+V`), effacer (`Suppr`), retourner, tourner d'un quart,
  ×2 et ÷2 (menu Image et clic droit dans l'image). Les outils de peinture restent dans la sélection.
- **Réglages** (panneau du bas à droite) : teinte ±15°, saturation, luminosité, contraste, remplacer la couleur
  secondaire par la principale, contour automatique, tramage ordonné vers la palette, bruit ; palette (cliquer une
  case = couleur principale ; extraire de l'image, enregistrer et importer `palettes/<id>.hex`) ; importer un PNG
  (`import/<id>.png`) à la place de l'image ou comme calque, exporter le PNG aplati (`export/<id>.png`) ; texture
  ×2 ou ÷2 avec les UV, ou toile ×2 avec les UV en place.
- **Îles d'UV** par-dessus l'image, nom de l'os, du cube et de la face avec la densité au survol ; `Ctrl+clic` sur
  une île choisit son cube.
- Tous les raccourcis sont dans l'écran des raccourcis (réassignables) ; ceux de l'éditeur ne valent que dans
  l'éditeur et passent avant ceux de la Peinture.

**Dépliage UV à la main** (`AtelierUvTools`, cœur `core/model/UvLayout`) : bouton « Dépliage UV » de la barre
d'outils d'Édition, ou `U`. La texture prend toute la vue avec toutes les faces de tous les cubes (UV boîte vues
comme six îles) ; aperçu 3D dans le coin, où un clic choisit la face visée.
- Clic sur une île : la face (`Maj` : en plus) ; glisser : déplacer au pixel près (`Ctrl` au relâché : accrocher aux
  autres îles) ; coin bas-droit d'une face seule : redimensionner. Une étape d'annulation par geste.
- `R` / `Maj+R` tourner d'un quart, `H` / `Maj+H` retourner, `S` accrocher, `Ctrl+C` / `Ctrl+V` copier-coller un
  placement, aligner et répartir (menu UV), `B` UV boîte ↔ par face des cubes choisis, `D` densité de texels
  uniforme (la médiane du modèle ; écart de chaque face affiché au survol), `W` déplier la sélection seule (UV
  boîte dans la place libre, pixels qui suivent), `L` verrouiller : « Ranger » ne bouge plus ces îles, `M` les
  pixels suivent l'île quand on la tire, `K` damier de test sur le modèle (la texture n'est pas touchée).
  Toucher une face d'un cube en UV boîte le passe en UV par face.
- Chevauchements surlignés en rouge (sur la vue UV et sur la planche du mode Édition), faces choisies en ambre,
  îles verrouillées en bronze.

**Assistant** : dix outils de plus (75 en tout), voir `docs/MCP.md` : `atelier_image_layer`, `atelier_image_paint`,
`atelier_select`, `atelier_image_edit`, `atelier_adjust`, `atelier_palette`, `atelier_png`, `atelier_image_view`,
`atelier_uv_face`, `atelier_uv_check`.

**Preuves** : `:core:test` (`ImageEditorTest` : fusions, calques, enregistrement, sélections, transformations,
réglages, palette ; `UvLayoutTest` : îles, UV par face, densité, chevauchements, gestes, rangement autour des
îles verrouillées) ; auto-test `atelier` (`AtelierV6Scenario`) : texture passée en 512, un clic dans la vue 3D ne
change qu'un pixel, celui visé, retrouvé dans le PNG ; zoom 3D au minimum ; pinceau jusqu'à 64 ; planche à 64× ;
éditeur à 64× avec un pixel posé sous le curseur ; deux calques en multiplier ; baguette magique ; teinte +120° ;
PNG importé en calque ; face d'UV tirée de (3, 1) puis tournée ; chevauchement détecté puis annulé ; verrou ;
damier. Auto-test `mcp` : les dix outils. Captures `docs/images/atelier/v4-peinture-*`, `v4-image-*`, `v4-uv-*`.

![Un seul pixel peint dans la vue 3D, loupe](images/atelier/v4-peinture-01-pixel-unique-vue-3d-et-loupe.png)

![Planche à 64× avec la grille de pixels](images/atelier/v4-peinture-03-planche-zoom-64-grille.png)

![Éditeur d'image : deux calques en multiplier](images/atelier/v4-image-02-deux-calques-multiplier.png)

![Dépliage UV : face déplacée et tournée à la main](images/atelier/v4-uv-01-face-deplacee-et-tournee.png)

![Dépliage UV : chevauchement surligné](images/atelier/v4-uv-02-chevauchement-surligne.png)

## Panneaux déplaçables et vue scindée (passe 7, 02/12/2026)

Retour de l'utilisateur : « pouvoir déplacer les menus, scinder les écrans, c'est vraiment pratique » (comme dans
l'éditeur de salles ArcadiaBuild). L'éditeur de salles utilise les fenêtres ancrables d'ImGui ; son API pour les mods
intégrés (`fr.arcadia.build.api.EditorWindow`) ne fait qu'ajouter une fenêtre ImGui flottante et n'expose ni l'arbre
d'ancrage, ni les préréglages, ni un écran Minecraft classique : l'Atelier reproduit donc les mêmes gestes avec son
propre arbre d'ancrage, en Java pur (`core/ui/DockLayout`, testé par `DockLayoutTest`).

- **Déplacer** : on tire un panneau par son en-tête (ou par son onglet). Pendant le geste, des carrés d'ancrage
  apparaissent, comme dans l'éditeur de salles : une croix au milieu du panneau ou de la vue survolés (gauche,
  droite, haut, bas, et au centre « en onglet ») et un carré au milieu de chacun des quatre bords de la fenêtre ;
  la place obtenue est montrée en bleu. Lâché sur un carré, le panneau s'y ancre ; lâché ailleurs, il **flotte**.
- **Onglets** : plusieurs panneaux dans la même pile ; clic sur un onglet pour le montrer, clic sur l'onglet montré
  pour replier la pile, onglet tiré pour le sortir.
- **Flottants** : déplacés par leur en-tête, agrandis par le coin bas droit, toujours ramenés dans l'écran (taille
  minimale, jamais perdus quand la fenêtre rétrécit), au-dessus des panneaux ancrés ; un clic dans un flottant ne
  touche jamais ce qui est dessous. Tirés sur un carré, ils se ré-ancrent. Un panneau lâché sur le carré central
  d'un flottant s'y empile en onglet (la fenêtre garde sa place quand son premier onglet part ; texte de disposition
  `a+b@1:x:y:l:h`) ; clic droit « Détacher » sur un onglet le sort en fenêtre à lui.
- **Redimensionner** : séparateurs entre panneaux (filet ambre au survol) ; une colonne garde sa largeur en pixels
  quand la fenêtre change de taille, les parts proportionnelles restent proportionnelles ; tailles minimales
  (90 × 40 pour un panneau, 120 × 80 pour la vue) tenues quand c'est possible, sinon partage au prorata.
- **Fermer, rouvrir** : croix de l'en-tête ; menu Affichage, une case par panneau du mode (Textures, UV ou
  Peinture/Calques, Élément, Couleur, Structure ou Réglages, Animations, Image clé, Ligne de temps, Historique). Un
  panneau rouvert revient à sa dernière place. Clic droit sur un en-tête : détacher, ancrer à un bord, replier,
  fermer.
- **Historique** (nouveau panneau, fermé par défaut) : les étapes à annuler, la plus récente en haut ; un clic
  revient juste avant l'étape.
- **Vue scindée** (menu Disposition) : 1 vue, 2 côte à côte, 2 l'une sur l'autre, 3 ou 4. Chaque vue a sa caméra et
  son mode (menu en haut à gauche de la vue) : perspective, face, côté, dessus, ou image (la texture en grand en
  Peinture, la planche d'UV en Édition) ; la sélection est commune. Un clic ou la molette dans une vue lui donne la
  main (filet bleu) ; F6 passe à la vue suivante. Séparateurs de la grille tirables.
- **Dispositions** : une par mode (Édition, Peinture, Animer), gardée dans `prefs.json` et retrouvée en changeant de
  mode ; dispositions nommées (12 au plus, « Enregistrer la disposition… », chargement et suppression dans le menu
  Disposition) ; préréglages « Blockbench » (l'agencement d'origine), « Peinture large » (vue 3D et image côte à
  côte, panneaux en onglets à droite) et « Animation » (ligne de temps sur toute la largeur, deux vues) ;
  « Réinitialiser la disposition ».
- **Raccourcis** (réassignables, écran des touches) : F6 vue suivante ; « Une seule vue », « Deux vues côte à côte »,
  « Quatre vues », « Réinitialiser la disposition » et « Enregistrer la disposition » sans touche par défaut, comme
  dans l'éditeur de salles ; tout est aussi dans la palette de commandes (F4).
- **MCP** : `atelier_layout` lit et règle la disposition (liste fermée de panneaux, de cibles et de zones), voir
  `docs/MCP.md`.

Preuves : `:core:test --tests com.arcadia.dungeon.core.ui.*` (insérer, retirer, onglets, flottants ramenés dans
l'écran, vue en 4, texte relu et refusé, tailles minimales, repli) ; `-Pselftest=atelier` (`AtelierV7Scenario` :
gestes de souris réels de la gauche vers la droite, en onglet, en flottant, vue en 4, mode quitté puis retrouvé,
disposition enregistrée, réinitialisée puis rechargée, préréglages, fenêtre en 1280 × 720 sans panneau perdu) ;
captures `docs/images/atelier/v4-disposition-*.png`.

### Movable panels and split view (English summary)

Every Atelier panel is moved by its header (or tab): while dragging, docking squares show a cross in the middle of
the hovered panel or view (left, right, top, bottom, centre = as a tab) and one square in the middle of each window
edge, with a blue preview of the resulting place; dropped elsewhere, the panel floats. Floating panels move by their
header, resize by their bottom right corner and are always kept on screen. Splitters resize; columns keep their
pixel width. Panels close with their header cross and reopen from the View menu at their last place; right click on
a header detaches, docks to an edge, folds or closes. A new History panel lists the undo steps. The Layout menu
splits the central view into 1, 2 (side by side or stacked), 3 or 4 views, each with its own camera and mode
(perspective, front, side, top, or image: the texture in Paint, the UV sheet in Model), selection shared; F6 moves
to the next view. Each mode keeps its own layout; named layouts (12 at most) can be saved, loaded and deleted;
presets "Blockbench", "Wide paint" and "Animation"; "Reset layout". The MCP tool `atelier_layout` reads and sets
the layout.

## Mode Effets (lot F2, 03/12/2026)

Quatrième mode, à côté d'Édition, Peinture et Animer : créateur d'effets en données (cercles assemblés, motifs peints
avec symétrie radiale, ligne de temps à clés, aperçu sur le modèle ouvert, essai en jeu, publication). Détails et
captures : [`EFFETS.md`](EFFETS.md#éditeur--mode-effets-de-latelier-lot-f2-03122026).

Liaisons (lot F3, 03/12/2026) : menu « Liaisons » du mode Effets (lier l'effet ouvert à une compétence, un boss, un
ennemi, un piège, un coffre, un décor, un personnage, le familier ou la tourelle, ajouter ou remplacer, point
d'attache) ; en mode Animation, l'événement Effet propose aussi `fx:<id>`. Détails :
[`EFFETS.md`](EFFETS.md#liaisons--un-effet-utilisable-partout-lot-f3-03122026).

## Nouvelle ligne de temps d'Animer (lot T1, 03/12/2026)

La ligne de temps est refaite (`client/atelier/AtelierAnimTimeline` et ses bandes) ; format des clips et protocole
inchangés.

- **Barre de lecture** : Clés|Courbes, début, image précédente, lecture, image suivante, fin, boucle, vitesse, durée
  (clic : saisie, le clip est étiré), fin du clip ; à droite zoom −, « Tout voir » (touche `\`), zoom +.
- **Règle** : glisser pour parcourir ; repères tirés à la souris (clic : tête de lecture dessus), début de boucle tiré ;
  tête de lecture avec son tick. Coin gauche : filtre des pistes et œil des pistes vides (masquées par défaut).
- **Événements**, toujours en haut et repliables : pistes Effets, Sons, Secousse, dédoublées quand des blocs se
  chevauchent. Un bloc dure le temps réel de l'effet (vie de l'effet en données) ou du son (lu dans le `.ogg`). Blocs
  tirés (aimantés aux ticks, repères et autres blocs ; Alt sans aimant), choix multiple (Maj, Ctrl, rectangle),
  Suppr, Ctrl+C/V/D, annuler. Double-clic sur un vide ou « + » : ajout. Touche E : recherche, Entrée pose à la tête.
- **Bibliothèque** à droite (Effets / Sons), repliable, ouverte d'office sur un dock large : recherche, clic (pose à
  la tête), glisser sur une piste (à l'instant lâché) ou sur un os de la vue 3D (attache `@bone:<os>`), survol =
  aperçu sur le modèle (son joué une fois), « Nouvel effet… » (créé dans l'onglet Effets puis posé au retour).
- **Panneau de gauche** du bloc choisi : effet, attache, os, instant, plus tôt/plus tard, dupliquer, supprimer,
  « Modifier l'effet » (onglet Effets ; « ◀ Retour au clip » ramène au même état sans rien perdre).
- **Pistes d'os** : hiérarchie du modèle repliable, résumé des clés (et de celles des enfants quand l'os est replié),
  canaux Rot/Pos/Éch repliés par défaut, os choisi synchronisé avec Structure. Molette : pistes ; Ctrl+molette : zoom
  au curseur ; Maj+molette ou clic du milieu : glisser dans le temps. Hauteur : séparateur du dock (150 par défaut).
- **Clic droit** : vide, clé, bloc, piste d'événements ou règle proposent tous l'ajout d'un événement.

Preuves : `EventLanesTest` (sous-pistes, aimant, décalage borné, durée Ogg) ; étapes « ligne de temps » des auto-tests
`atelier` et `fx` (ajout par glisser, déplacement, Ctrl+D, Suppr, annuler/rétablir, recherche E, aller-retour
« Modifier l'effet », aucun débordement). Captures :

![Ligne de temps en 1280 × 720](images/atelier/tl-1280x720.png)
![Ligne de temps en 1920 × 1080](images/atelier/tl-1920x1080.png)

## Limites

Ce qui n'est pas fait, toutes passes confondues :

- **Coffres** : les événements de clip sont prouvés en jeu sur le coffre mannequin ; le bloc de coffre partage le
  même code mais n'a pas d'étape d'auto-test.
- **État joué en jeu** : sans clip publié du nom demandé, rien ne change à l'écran (sauf `open` sur un coffre
  mannequin) alors que le serveur répond « joué ».
- **Traductions** : les refus des validateurs et des formats du `core` sont des codes (`core/model/Problem`, clés
  `arcadia_dungeon.model.problem.<code>`, protocole réseau 30) traduits chez celui qui les affiche ; quelques textes
  en dur restent en français (une partie du `core`, administration, archive, MCP).
- **Cinématique inverse** : pas au-delà de deux os (jugée inutile).
- **Interface** : un flottant n'accepte que des onglets (pas d'ancrage sur ses bords) ; tirer la fenêtre par un
  onglet déplace toute la fenêtre.
- **Sauvegarde** : le modèle et le corps d'un ennemi ne sont pas écrits dans sa sauvegarde (un ennemi rechargé
  reprend le réglage en vigueur).
- **UV par face** : les rectangles se tirent à la souris (passe 5) et toutes les faces se placent à la main dans la
  vue UV (passe 6) ; la publication reste soumise à `allowFaceUvModels`.
- **Textures 1024** : non, le format, le réseau et la validation restent bornés à 512.
- **Échanges** : rien n'a été relu par le vrai Blockbench ni par le jeu Bedrock (voir plus haut) ; Molang refusé.
- **Assistant** : tout l'éditeur a son outil, cinématique inverse (chaînes d'un ou deux os), cuisson du code ou
  d'une cible, bibliothèque de poses et texture PNG seule compris ; ce qui reste hors de portée (captures à la
  taille de la fenêtre, attentes du serveur) est dans `docs/MCP.md`, section Limites.

---

*English summary (free states, events).* Renaming a published free state removes nothing at once: the old clip stays
on the server until the new name is published and accepted; deleting a published state asks for a second click.
Clip effects and shakes play at most once per 10 ticks per source (`flash`: 20 ticks, and one per second overall); a
looping clip shorter than 20 ticks carrying a `flash` or a shake is refused.

*English summary.* Every Atelier capability now has an MCP tool (see `docs/MCP.md`, 55 tools): free states, layers,
clip events, per-face UV, key interpolation and Bezier handles, copy/paste/duplicate/symmetry, poses, `.bbmodel` and
Bedrock import/export through the call (no file access), model copy and deletion, version history and restoration,
giving a model and a scale to an enemy or a character, and captures of the 3D view alone (one angle, contact sheet,
filmstrip of a state). Still not done: chests do not play clip events; an enemy's
model and body are not written to its save; per-face UV rectangles cannot be dragged with the mouse; exchange files were never opened in the real
Blockbench or in Bedrock; since pass 4 the assistant also has tools for inverse kinematics, baking (from code
or an IK target), the pose library, PNG texture import and chunked import up to 4 MiB (65 tools).

*English summary (pass 4, protocol 29).* The editor has an **In game** menu: place a dummy of the open model (every
kind: enemy, character, familiar, turret, trap, chest; a custom model asks enemy or character), play the chosen
state on your dummies or on the looked-at target (`model playat`), stop, remove dummies, and detach the model
everywhere (a confirmation window names the wearers; each detachment is an undoable admin history entry; the same
window opens when deleting a worn model is refused). Command answers are structured results shown in the client
language in the status bar; a publication or history request the server ignored stops with the server's reason
instead of waiting. A forced state only shows when a clip of that name is published, except `open` on a chest dummy.
Character looks are now in the admin history and in the datapack export (`dungeon_npc_look`).

*English summary (pass 6: fine painting, image editor, hand UV unwrapping).* Cause of the coarse painting: the left
plank always fitted the whole texture in the panel (about 0.3 screen pixel per texel at 512), the brush stopped at
8, the 3D view stopped at 0.4 block with a fixed 0.05 near plane, and fast 3D strokes left gaps. Now the plank zooms
toward the cursor in integer steps up to 64× with a pixel grid, the brush goes from 1 to 64 (`[` and `]`), the 3D view
comes down to 0.03 block with a near plane that follows the distance, a magnifier shows the aimed texel, and 3D strokes
are resampled every half screen pixel. The **image editor** (`P` in Paint mode) shows the texture full-size with a live
3D thumbnail: layers (16, normal/multiply/screen/add, opacity, alpha lock, saved with the draft and flattened when
published), selections (rectangle, ellipse, lasso, magic wand, UV islands, invert), copy/cut/paste, flip, rotate,
resize, brush/pencil/eraser/fill/gradient/line/rectangle/ellipse/eyedropper/clone stamp, symmetry, hue-saturation-
lightness, contrast, colour replacement, outline, dithering, noise, palettes, PNG import (replace or as a layer) and
export, texture resize with or without UV scaling, UV islands with their cube name on hover. **Hand UV unwrapping**
(`U` in Edit mode): every face of every cube as an island; select (also in the 3D thumbnail), drag, resize, rotate,
flip, snap, align, distribute, copy/paste a placement, box ↔ per-face UV, uniform texel density, unwrap a selection,
lock islands so that packing leaves them alone, overlaps highlighted in red, pixels that follow the island, test
checker. Ten MCP tools cover all of it (75 tools). Textures stay capped at 512.
