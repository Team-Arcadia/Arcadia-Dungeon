# Pièges « magie et mécanique »

Le marqueur `trap` pose un piège du mod : un mécanisme (modèle généré) avec un cœur de cristal, un déclencheur, un
télégraphe toujours visible avant le coup, un effet, une recharge, des liens vers d'autres pièges. Le serveur décide
de tout ; le client dessine depuis l'état synchronisé du noyau. Les anciens marqueurs (`arrow_trap`, `spike_trap`,
`fire_jet`, `pit`) restent valides et inchangés.

## Pièges

| id | Nom | Forme | Télégraphe min. | Coup | Dégâts de base | Recharge |
|---|---|---|---|---|---|---|
| `chain_snare` | Chaînes du portail | zone | 1,2 s : quatre portails au sol, cercle qui se charge, lueurs | quatre chaînes jaillissent, s'enroulent, menottes ; immobilise 2,4 s | 2 | 5 s |
| `pendulum` | Lame pendulaire | ligne | 1 s : cliquet, lame tirée en arrière | deux passages de lame sous un pivot à 3,5 blocs, étincelles | 6, poussée latérale | 3 s |
| `piston_wall` | Piston mural | ligne (3 de large) | 1,1 s : vapeur des évents, tête qui recule | tête qui jaillit, onde, poussière, secousse | 3, forte poussée | 4 s |
| `collapse_rift` | Dalles de la faille | zone | 1,5 s : fissures lumineuses, dalles qui tremblent, gravats | les vraies dalles tombent (dessinées), faille arcanique au fond | 2 / 0,5 s, ralentit | 8 s |
| `steam_vents` | Bouches de vapeur | ligne | 1 s : grilles qui rougissent dans l'ordre, sifflements | jets de vapeur l'un après l'autre | 3 par bouche, projette | 4 s |
| `tesla_coils` | Bobines à arc | ligne (2 bobines) | 1,2 s : bobines qui crépitent | arc électrique ramifié entre les bobines | 4 / 0,5 s, repousse | 5 s |
| `gear_grinder` | Broyeur d'engrenages | zone | 1,2 s : engrenages qui sortent des fentes | engrenages qui tournent à fond, étincelles | 1,5 / 0,4 s, ralentit | 5 s |
| `bolt_rain` | Pluie de boulons | zone | 1,3 s : cercle et faille au plafond | 24 boulons chauffés au rouge qui se plantent | 1,5 / 0,25 s | 6 s |
| `crystal_turret` | Tourelle de cristal | portée (`radius`) | 1,5 s : la tourelle sort du sol | quatre tirs : visée (trait rouge) 0,5 s avant chaque tir sur le point visé | 3 par tir | 7 s |
| `saw_rail` | Scie sur rail | ligne | 1 s : le rail s'allume, la scie s'emballe | aller-retour de la scie, étincelles | 5 par passage | 3 s |
| `rockfall` | Chute de rochers | zone | 1,7 s : craquement, poussière qui tombe du plafond, ombres au sol qui grandissent aux points d'impact (tirés par la seed de la partie) | 2 à 8 rochers sortent du plafond et s'écrasent l'un après l'autre, éclats, secousse ; pas de gravats (Cimes, docs/CIMES.md) | 5 sous un rocher, une fois par salve | 7 s |

Repères : une zone est la boîte du marqueur (pieds au niveau du bas de la boîte) ; une ligne part du noyau dans la
direction `facing` (nord par défaut) sur `length` blocs ; le noyau est au centre de la zone ou sur le bloc du
marqueur. Données : `core/.../trap/TrapKind` (temps, dégâts, couleurs), `TrapGeometry` (zone, ligne, lame, scie,
bouches, arc, commune au serveur et au client).

## Paramètres du marqueur `trap`

| Paramètre | Valeurs (défaut) | Rôle |
|---|---|---|
| `kind` | un id ci-dessus (`chain_snare`) | type de piège |
| `trigger` | `plate`, `beam`, `proximity`, `cyclic`, `lever`, `cleared`, `room`, `linked` (`plate`) | déclencheur |
| `telegraph_seconds` | 0 à 10 (0) | télégraphe voulu ; jamais sous le minimum du piège |
| `arm_seconds` | 0 à 60 (0) | délai d'armement au début de la partie |
| `cooldown_seconds` | 0 à 3600 (0 : celle du piège) | recharge après le coup ; période d'un piège cyclique |
| `once` | (false) | un seul coup, puis épuisé |
| `power` | 0,25 à 4 (1) | multiplicateur de dégâts |
| `length` | 1 à 16 (4) | longueur d'une ligne (2 au moins pour les bobines) |
| `radius` | 1 à 16 (4) | portée de `proximity`, `cleared` et de la tourelle |
| `offset_seconds` | 0 à 60 (0) | décalage du premier coup cyclique (séquences de pièges) |
| `chain_seconds` | 0 à 10 (0,5) | délai entre le déclenchement et celui des liens |
| `disarmable` | (true) | le noyau se désarme en le frappant |
| `pool` | `none`, `corridor`, `room`, `hall` (`none`) | famille : le type est tiré à la génération selon la seed (voir plus bas) ; `kind` sert alors de valeur pour l'éditeur |
| `chance` | 0,05 à 1 (1) | chance de base qu'un emplacement soit gardé ; sous 1, l'emplacement est facultatif |

Déclencheurs : `plate` pieds dans la zone dangereuse ; `beam` rayon arcanique tendu le long de la ligne à 0,4 bloc
du sol (visible) ; `proximity` joueur à moins de `radius` du noyau ; `cyclic` tous les `cooldown_seconds` ;
`lever` un levier lié bascule ; `cleared` les ennemis vus à moins de `radius` sont tous morts (examen chaque
seconde) ; `room` un joueur entre dans la salle (bornes de la pièce) ; `linked` seulement par un lien. Tout piège au
repos part aussi quand un lien le déclenche.

Liens : une `trigger_zone` ou un `lever` vers des pièges ; un piège vers d'autres pièges (chaînage, après
`chain_seconds`), une `hidden_door` ou une `wave_trigger`. Un piège déjà en cours ignore un lien : pas de boucle.
Un piège `linked` ou `lever` doit être visé par un lien (validateur des kits).

```json
{ "id": "piston_west", "type": "trap", "pos": [6, 5, 6], "facing": "east",
  "params": { "kind": "piston_wall", "trigger": "linked", "length": 4 }, "links": ["piston_east"] }
```

## Pièges des donjons générés

À la construction d'une instance, `core/.../generation/TrapDraw` tire les pièges de chaque pièce (flux de hasard
`traps` par pièce et par seed : la même seed donne les mêmes pièges, une pièce ne décale pas les autres) :

| Famille | Géométrie | Pièges (poids) |
|---|---|---|
| `corridor` | ligne en travers ou le long d'un passage | lame pendulaire 3, scie sur rail 3, bouches de vapeur 3, piston mural 2 |
| `room` | zone au sol (`box` obligatoire) | chaînes 3, broyeur 3, dalles de la faille 2, bobines 2 |
| `hall` | grande zone (`box` obligatoire) | tourelle 3, pluie de boulons 3, broyeur 1, chaînes 1 |

- Un emplacement à `chance` sous 1 est gardé avec la probabilité `min(1, chance + 0,06 x profondeur)` (profondeur
  = portes depuis le départ, plafonnée à 10) : la densité monte en s'enfonçant.
- Un emplacement facultatif ne porte ni ne reçoit de lien et n'est ni `linked` ni `lever` (validateur) : le retirer
  ne casse rien. Une famille demande `length` 2 au moins (bobines).
- Jamais de piège (ancien ou nouveau) dans la pièce de départ, la salle de boss ou une pièce de repos : refusé au
  chargement du kit, et retiré au tirage en seconde barrière.
- Rien ne bloque le passage : tout piège du mod passe par son télégraphe (minimum garanti), ne modifie aucun bloc
  et ne retire jamais plus de 45 % de la vie ; un couloir piégé se franchit en rythme.
- Les anciens pièges restent là où ils servent (fosse et lit de piques du sanctum, flèches de la salle piégée du kit
  de test).

## Justesse

- États : armement, repos, télégraphe, coup, recharge, épuisé, désarmé. Le télégraphe dure au moins son minimum
  (le tick du déclenchement ne compte pas) ; rien ne blesse avant la fin du télégraphe.
- Télégraphe visible : voyant du mécanisme qui clignote de plus en plus vite, halo rouge, cercle qui se charge sous
  la zone ou bande de danger qui rougit le long de la ligne, son d'annonce, puis annonce propre au piège.
- Tourelle : la visée se verrouille 0,5 s avant chaque tir sur un point ; qui s'en écarte n'est pas touché.
- Un coup ne retire jamais plus de 45 % de la vie maximale (`TrapKind.MAX_HIT_SHARE`).
- Équilibrage : dégâts x `power` x multiplicateur de profondeur de la salle (`DungeonDefinition.damageMultiplier`
  pour un joueur seul : un piège blesse chaque joueur, le groupe ne le rend pas plus fort).
- Désarmement : trois coups sur le noyau (mêlée ou projectile d'un joueur de la partie), à 0,3 s d'écart au moins,
  oubliés après 5 s ; le piège s'éteint pour la partie.

## Éditeur

Le type `trap` apparaît dans la fenêtre « Marqueur » avec ses paramètres typés (type, déclencheur, temps, liens).
Poser : outil Marqueur (une zone prend la sélection) ; lier : outil Lien (zone ou levier vers piège, piège vers
piège) ; un piège choisi montre le bouton **Tester le piège** : le serveur joue sur place le télégraphe et le coup
(avec les pièges liés), sans blesser personne, puis retire le noyau (`EditorService.OP_TRAP_TEST`, réponse
`trap_tested`). Enregistrement et chargement : format de marqueurs habituel (schéma 2), aucun changement pour les
anciens.

Commande des opérateurs : `/arcadia_dungeon traptest <piège>` pose un essai devant soi (sans dégâts),
`traptest clear` l'arrête.

## Donjons d'exemple

Kit `sanctum` (version 3) : `arrow_gallery` est la galerie des rouages (arc entre bobines au rayon, deux pistons
muraux chaînés armés par les plaques, piège de couloir cyclique tiré dans `corridor`) ; `pit_hall` tire ses quatre
dalles piégées dans `room` (la grande dans `hall`), bouches de vapeur à la place du jet de flammes, tourelle de
cristal à la sortie ; la fosse réelle et ses piques (anciens marqueurs) restent. Emplacements facultatifs :
couloirs et jonctions (`corridor`, chance 0,2 à 0,3), salles de combat à piliers, passerelles, inondée (`room`,
0,3 à 0,35), tribunes et salle des machines (`hall`, 0,35 et 0,4). Les dix pièges sortent sur 400 seeds.

Kit `test` (version 3) : couloirs (`corridor`, 0,3), salle à piliers (`room`, 0,3) et salle piégée (`room`, toujours,
à côté du piège à flèches).

| | |
|---|---|
| ![Chaînes du portail dans un donjon généré](images/pieges/donjon-chaines.png) | ![Lame pendulaire dans un couloir](images/pieges/donjon-pendule.png) |

## Code

- Cœur : `core/.../trap/TrapKind`, `TrapTrigger`, `TrapGeometry` ; marqueur `MarkerType.TRAP`.
- Serveur : `marker/ArcaneTrap` (états, déclencheurs, liens, désarmement), `TrapStrike` (coups, sons),
  `TrapPreviews` (essais hors partie), `TrapTestCommand` ; noyau `entity/TrapCoreEntity` (jamais sauvegardé, retiré
  en fin de partie ou d'essai). Aucun paquet ajouté : tout passe par les données de l'entité (protocole inchangé).
- Client : `client/entity/trap/TrapRenderer` et `TrapModel` (modèles générés), `client/trap/TrapClient` (suivi des
  noyaux, 64 au plus), `TrapGlow` (lumière et particules, moteur `client.fx`), `TrapSolids` (chaînes, dalles,
  boulons, engrenages, grilles, rail). Géométrie partagée avec le banc de sorts déplacée dans `client/fx/mesh`
  (`FxMesh`, `FxSolids`, `FxEmit`, `FxTerrain`).
- Modèles : `python tools/models/generate_trap_models.py` (sources `art/blockbench/trap_*.bbmodel`, textures
  `textures/entity/trap/`, géométries `client/entity/trap/*Geometry.java`).
- Budget : au plus 49 dalles ou engrenages et 24 boulons par piège, particules réduites avec la distance, rien au
  delà de 48 blocs ; aucune allocation par tick tant que personne n'est touché (sauf l'examen `cleared`, une fois
  par seconde).
- Tests : GameTests `TrapGameTests` (déclencheurs, télégraphe avant dégât, esquive de la tourelle, recharge et coup
  unique, liens et levier, désarmement, salle et plafond de dégâts, écriture et relecture, ancien format, essai de
  l'éditeur, nettoyage), `TrapDungeonGameTests` (chaque kit pose des pièges valides sur plusieurs seeds, même tirage
  pour la même seed, rien au départ ni chez le boss, chemin relié à pied après que tous ont frappé) ; tests `core`
  `TrapDrawTest` (400 seeds par kit) ; captures dans un donjon généré `-Pselftest=trapdungeon` ; captures
  `./gradlew :neoforge:runSelfTest --offline -Pselftest=traps`
  (`run/selftest/selftest-shots/traps-*`, copiées dans `docs/images/pieges`).
