# Éditeur de salles

Un opérateur ouvre une pièce d'un kit dans un atelier, la modifie avec les outils d'ArcadiaBuild (API publique 0.2, `docs/API.md` de son dépôt), y pose les [marqueurs](KITS.md#marqueurs), puis l'enregistre dans un datapack du monde. La génération suivante utilise la pièce enregistrée.

ArcadiaBuild est une dépendance **facultative**. Sans lui, le mod marche comme avant. Les commandes `editor` restent disponibles : on peut ouvrir une pièce, la retoucher à la main et l'enregistrer, mais il n'y a ni outils de marqueurs ni surimpressions.

État : codé, couvert par les GameTests côté serveur (`EditorGameTests`) et par l'auto-test client (`./gradlew :neoforge:runSelfTest`, voir [Tests](#tests)). Manuel utilisateur : [manuel/Editeur-de-donjon.pdf](manuel/Editeur-de-donjon.pdf) (`python docs/manuel/build.py`).

## Installation

- Joueur ou serveur : ArcadiaBuild 0.2.0 ou plus récent, sur le serveur et sur le client de chaque bâtisseur. Arcadia Dungeon déclare `arcadiabuild` en dépendance `optional`.
- Développement :
  1. Dans le dépôt ArcadiaBuild : `./gradlew publishToMavenLocal`. Le jar (imgui embarqué) arrive dans `~/.m2/repository/fr/arcadia/arcadiabuild/0.2.0/`.
  2. Ici, `neoforge/build.gradle` trouve ce jar. Il compile alors le paquet `integration.arcadiabuild` (en `compileOnly`) et le charge dans `runClient` (configuration `localRuntime`).
  3. Sans le jar, ou avec `-PnoArcadiaBuild`, ce paquet n'est pas compilé et le build l'annonce.
- `runServer` ne charge pas ArcadiaBuild : copier le jar dans `run/server/mods`.
- Les GameTests ne le chargent jamais.

Droits : il faut être opérateur (niveau 2), vérifié par le serveur à chaque action. Il faut aussi les nœuds d'ArcadiaBuild : `arcadiabuild.use` et `arcadiabuild.tool.arcadia_dungeon.editor_marker`, `…editor_link`, `…editor_remove`, `…editor_move`, `…editor_session`. Ces nœuds sont créés au niveau op 2 par défaut.

## Flux

1. **Ouvrir** : dans l'éditeur d'ArcadiaBuild, menu **Éditeur > Mode > Éditeur de donjon**. Sans pièce ouverte, l'atelier s'ouvre sur la dernière pièce éditée (`config/arcadia_dungeon-editor.properties`), sinon sur la première du kit par défaut (`arcadia_dungeon:test`). Aussi : la fenêtre « Pièces du kit » (menu Fenêtre > Outils), ou `/arcadia_dungeon editor open <kit> <pièce>`.
   - La pièce est posée sans rotation dans l'**atelier** : la dimension des donjons, en `x = 256 × emplacement`, `y = 64`, `z = -65 536`. C'est loin des instances, alignées sur `z = 0`.
   - L'emplacement est d'abord vidé, et ses chunks restent chargés jusqu'à la fermeture.
   - Le joueur est mené dans l'ouverture de la première porte. Son point de retour est mémorisé, comme pour `generate`.
   - Il y a une seule session par joueur et une seule par pièce, 16 sessions au plus. Il n'y a pas de repli sur le monde courant, pour ne pas écraser de terrain : sans la dimension des donjons, l'ouverture est refusée.
2. **Mode donjon** : à l'arrivée, le client est dans le mode « Éditeur de donjon » d'ArcadiaBuild, la fenêtre « Marqueur » reste fermée (elle s'ouvre avec l'outil Marqueur ou un marqueur choisi, se ferme au changement d'outil, contre le bord droit de la vue), et l'éditeur se rouvre seul s'il était ouvert (la téléportation le ferme). Tous les outils de construction restent permis.
   - **Barre du mode** (sous l'en-tête, en permanence) : Kit, Pièce, version, « Enregistrée » / « Non enregistrée », Enregistrer, Fermer, dernière réponse. Choisir une pièce l'ouvre à la place (op `switch` : la session change côté serveur, sans retour au point de départ).
   - **Modifications non enregistrées** (marqueurs, blocs posés ou cassés à la main, éditions d'ArcadiaBuild via `BatchEditEvent.Post`) : changer de pièce ou fermer pose la question Enregistrer (puis continue) / Abandonner / Annuler. Le serveur refuse aussi `switch` sans `discard` (`UNSAVED`).
   - **Barre d'outils** : profil temporaire « Éditeur de donjon » (les 4 outils du donjon, sélection, construction, forme, règle) ; le profil d'avant revient à la sortie.
   - **Sortir** : Éditeur > Mode > Normal (ou décocher), ou Fermer : même question s'il y a des modifications.
3. **Surimpressions**, visibles tant que l'éditeur est actif :

   | Élément | Rendu |
   |---|---|
   | Pièce | contour, nom, kit et version |
   | Cellules | grille de 16³, si la pièce en a plusieurs |
   | Portes | ouverture au contrat (sol à y = 4, blocs 5 à 10, 5 de haut), en vert, avec la face |
   | Apparitions | cadre et étiquette `type : id [facing]`, en rouge |
   | Coffres, repos | idem, en or |
   | Pièges | idem, en orange |
   | Passages | idem, en bleu |
   | Vagues | idem, en violet |
   | Liens | ligne, de la couleur de la source |

4. **Outils** (barre d'outils d'ArcadiaBuild) :
   - **Marqueur** : un clic pose le type choisi, devant la face cliquée (option) ou sur le bloc. Un type à zone prend la sélection d'ArcadiaBuild si elle existe (option). L'orientation « auto » prend la face cliquée. Un identifiant vide donne `<type>_<n>`.
   - **Lien** : clic sur A, puis sur B. Si seul B → A est permis (une porte, puis son levier), le lien est posé dans ce sens. Un lien qui existe déjà est retiré.
   - **Supprimer marqueur** : retire le marqueur visé et les liens vers lui.
   - **Déplacer** : clic sur le marqueur, puis sur sa nouvelle place (coin minimal). La taille ne change pas.
5. **Fenêtre « Marqueur »** :
   - Champs du marqueur : type, identifiant, orientation, et les paramètres typés du schéma de `core` (entier, nombre, durée en secondes, case, identifiant, choix, objets `id*nombre`).
   - Validation en direct, avec le lecteur et le validateur des kits : les raisons s'affichent.
   - Marqueur choisi : Reprendre (le charger dans les champs), Appliquer (sur place, liens gardés), Retirer.
   - Problèmes de la pièce renvoyés par le serveur, puis Enregistrer et Fermer.
   - Seuls les paramètres différents de leur défaut sont envoyés, comme dans un manifeste écrit à la main.
6. **Enregistrer** (bouton, ou `/arcadia_dungeon editor save`). Le serveur procède dans cet ordre :
   1. Il refuse, avec les raisons, si un marqueur est invalide, si le kit obtenu ne se relit pas, ou si une porte est bouchée : un bloc solide dans l'ouverture d'une sortie.
   2. Il lit les blocs de la pièce (`StructureTemplate.fillFromWorld`, entités exclues).
   3. Il écrit dans `<monde>/datapacks/arcadia_dungeon_kits/` : `pack.mcmeta`, `data/<ns>/structure/<chemin>.nbt` et `data/<ns>/dungeon_kit/<kit>.json`. Le manifeste est celui qui est chargé ; seuls les marqueurs de la pièce et `version` (+ 1) changent. Un kit en schéma 1 passe en schéma 2.
   4. Il remplace le kit dans `KitRegistry` et la structure dans le cache du serveur : la génération suivante les utilise sans `/reload`.
   - Le jar n'est jamais réécrit.
   - Un datapack du monde passe devant les ressources du mod. Il est activé automatiquement au démarrage suivant ou par `/reload`.
   - Supprimer le dossier rend la version du mod.
7. **Exporter vers les sources** (case de la fenêtre, développement seulement) : écrit aussi le manifeste et la structure dans `neoforge/src/main/resources`, à côté du dossier `run/`.
   - Le kit de test est produit par `tools/kit/generate_test_kit.py`, qui l'écrase.
   - Il faut donc reporter les changements dans le script, sinon le test témoin et les tests du kit dérivent.
8. **Fermer** (bouton, ou `/arcadia_dungeon editor close`) : la pièce est retirée de l'atelier, les chunks sont libérés et le joueur revient à son point de retour. Ce qui n'est pas enregistré est perdu. Une déconnexion ferme aussi la session.

## Apparition des ennemis

Le marqueur `wave_trigger` se règle entièrement depuis la fenêtre « Marqueur », sans JSON. Tous les champs sont
facultatifs : un ancien marqueur (`group`, `count`, lié par une `trigger_zone`) garde exactement son comportement (une
vague, tout de suite, aux `mob_spawn` liés ou à son point). Règles pures dans `core.spawn.WavePlan`, contrôles dans
`core.kit.marker.WaveRules`, mécanisme `marker.WaveTrigger`.

| Champ | Valeurs (défaut) | Rôle |
|---|---|---|
| `entries` | 1 à 8 entrées `{ entity, count 1 à 20, level 1 à 5 }` | ennemis de la vague, dans l'ordre ; remplacent `group` et `count` |
| `group`, `count` | identifiant, 1 à 20 (3) | ancien réglage, montré seulement sans entrée ; `group` vide : le type tiré pour la salle |
| `mode` | `immediate`, `waves`, `continuous` (`immediate`) | tout d'un coup ; vagues successives ; un mob à la cadence |
| `waves` | 1 à 10 (1) | mode `waves` : nombre de vagues |
| `next_at_percent` | 0 à 100 (100) | mode `waves` : la suivante quand ce pourcentage de la précédente est mort (0 : délai seul) |
| `wave_delay_seconds` | 0 à 600 s (0) | mode `waves` : la suivante au bout de ce délai, même sans mort (0 : morts seules) |
| `interval_seconds` | 0,5 à 60 s (3) | mode `continuous` : cadence (le premier mob part tout de suite) |
| `max_alive` | 1 à 30 (6) | mode `continuous` : plafond de vivants simultanés |
| `duration_seconds`, `total` | 0 à 3 600 s, 0 à 200 (0, 0) | mode `continuous` : arrêt à la durée ou au total (0 : jamais, la partie l'arrête) |
| `trigger` | `linked`, `room`, `lever`, `cleared` (`linked`) | lien (zone, piège, levier, autre vague) ; joueur dans la salle ; levier lié ; ennemis de la salle tous morts. Tous acceptent aussi un lien |
| `box` / `radius` | zone, 0 à 16 (0) | zone d'apparition : la boîte du marqueur, ou un disque autour du point. Sans zone : les `mob_spawn` liés à tour de rôle, sinon le point |
| `per_player` | 0 à 1 (0) | nombre (et plafond) × `1 + per_player × (joueurs - 1)` |
| `depth_scaling` | booléen (faux) | vie et dégâts selon la profondeur de la salle (sinon comme une salle de départ, l'ancien calcul) |

- **Niveau** d'une entrée : + 25 % de vie et + 15 % de dégâts par niveau au-dessus de 1, après le multiplicateur du donjon.
- **Au sol** : dans une zone, un mob apparaît sur un bloc porteur, pieds et tête hors des blocs pleins et des fluides
  (une marche au-dessus de la zone, trois blocs en dessous) ; douze essais au hasard, sinon le point du marqueur.
- **Liens** : un levier peut viser une vague (`trigger: lever`) ; une vague peut viser une autre vague, lancée quand
  tous ses mobs sont morts (« mort d'un groupe »).
- **Limites** : 40 mobs par vague (échelle comprise), 60 vivants par marqueur. Les mobs sont suivis par la partie
  comme ceux de l'ancienne vague (retirés à la fin, ne comptent pas dans la salle).
- **Ennemis autorisés** (`marker.SpawnCatalog`) : monstres du mod et de Minecraft, hors boss (`wither`, `ender_dragon`,
  `warden`, `elder_guardian`, `giant`, `illusioner`, `sanctum_regent`). Le serveur refuse les autres à la pose et à
  l'apparition.
- **Contrôles** (refus à l'enregistrement, raisons dans la fenêtre) : déclencheur `linked` sans lien, `lever` sans
  levier, paramètre écrit qui ne sert pas au mode choisi, `group`/`count` avec `entries`, `radius` sur une zone ou avec
  des `mob_spawn` liés, plus de 40 mobs par vague, mode `waves` sans condition pour passer à la suivante.

![Fenêtre Marqueur d'une vague](images/vagues/vagues-editeur-fenetre.png)

Fenêtre « Marqueur » (type `wave_trigger`) : lignes d'entrées (ennemi choisi dans la liste des autorisés, nombre,
niveau, Retirer ; Ajouter un ennemi ; taille d'une vague), puis seulement les paramètres du mode choisi. Un paramètre
caché n'est pas envoyé. Bouton **Tester les vagues** sur la vague choisie.

Aperçu dans le monde : cercle du rayon et places au sol où les mobs peuvent apparaître (cases violettes, 64 par vague,
256 en tout), recalculés à chaque nouvel état de la pièce (les chunks pas encore chargés au premier état n'en montrent
aucune jusqu'au suivant).

![Aperçu : places au sol de la zone](images/vagues/vagues-editeur-apercu.png)

Essai (`spawn_test`, `marker.SpawnPreviews`) : la vague choisie part tout de suite, quel que soit son déclencheur, avec
les vagues qu'elle enchaîne ; les autres restent au repos. Mobs marqués : leurs coups, explosions, dégradations, butin
et expérience sont annulés. Fin et nettoyage : vagues finies et mobs morts (+ 2 s), 2 minutes au plus, nouvel essai,
fermeture de la session, déconnexion, arrêt du serveur ; un mob marqué dont l'essai n'existe plus est retiré à son
retour dans le monde. Opération lourde (20 ticks entre deux), 8 essais au plus sur le serveur ; refusée en difficulté
paisible (réponse `peaceful` : les monstres disparaîtraient aussitôt). Protocole inchangé (opération de session
d'ArcadiaBuild, réponse `spawn_tested`).

![Essai sur place : les soldats de la première vague dans la zone](images/vagues/vagues-editeur-essai.png)

Preuves : `./gradlew :neoforge:runGameTestServer --offline -Pgametests=spawnwaves` (`SpawnWaveGameTests` : ancien
marqueur inchangé, vagues aux morts puis vague enchaînée, vagues au délai, flux continu cadence / plafond / total,
levier et salle vidée, échelle et zone au sol, ennemis autorisés, essai sans dégâts et nettoyé, tick sans allocation),
`core` `WavePlanTest`, captures `./gradlew :neoforge:runSelfTest --offline -Pselftest=spawnwaves` (fenêtre, aperçu,
essai).

## Réseau et contrôles

- Le serveur fait foi. Le client vise et envoie ; le serveur applique, valide, puis renvoie l'état (`EditorState`).
- **Modifications** : elles passent par `ToolActions` d'ArcadiaBuild. ArcadiaBuild contrôle le débit, les nœuds, la portée et le chunk chargé. `EditorService.onToolUse` revalide ensuite tout :
  - opérateur, session ouverte ;
  - valeurs bornées : identifiant de 32 caractères au plus, paramètres de 4 096 au plus, relus par `MarkerParser` ;
  - position dans la pièce, 128 marqueurs au plus par pièce ;
  - fréquence : 2 ticks entre deux actions, 20 pour ouvrir, enregistrer ou fermer.
- **Lecture** : `EditorRequest`, payload du mod (opérateurs seuls, 10 ticks), demande l'état et la liste des pièces.
- Le protocole du mod passe en version 4 (`EditorState.dirty`).

## Code

| Où | Quoi |
|---|---|
| `core/.../kit/Doors` | contrat des portes : blocs de l'ouverture d'une sortie |
| `core/.../kit/KitManifest` | réécriture du manifeste (marqueurs d'une pièce, version + 1), relecture obligatoire |
| `core/.../kit/marker/MarkerWriter` | marqueurs vers JSON, relisible par `MarkerParser` |
| `neoforge/.../editor` | `EditorService` (sessions, marqueurs, validation, enregistrement), `EditorSession`, `KitPack` (datapack), `EditorAnswer` |
| `neoforge/.../net/EditorState`, `EditorRequest` | payloads |
| `neoforge/.../client/editor/EditorClientState` | état reçu par le client (sans ArcadiaBuild) |
| `neoforge/.../integration/arcadiabuild` | outils, actions serveur, surimpressions, fenêtres, mode ; chargé par réflexion si `arcadiabuild` est présent |
| `tools/editor/make_icons.py` | icônes des outils |

## Tests

- `./gradlew build :neoforge:runGameTestServer` : `EditorGameTests` (sessions, marqueurs, enregistrement, changement de pièce, garde, modifications de blocs).
- `./gradlew :neoforge:runSelfTest --offline` : vrai client (dossier `run/selftest`, ArcadiaBuild copié dans `run/selftest/mods`), monde plat neuf, puis scénarios `mode`, `markers`, `pieces`, `save`, `leave`, `sanctum` (visite du kit sanctum) ; quitte seul, code 0 si tout passe. Rapport `run/selftest/selftest-report.json`, captures `run/selftest/selftest-shots/` (reprises par le manuel). Ne pas toucher la souris ni le clavier (environ 1 minute). `-Pselftest=markers,pieces` pour certains scénarios (`world` tourne toujours, `mode` dès qu'un scénario de l'éditeur est demandé). Le menu n'est pas cliqué : le test appelle `onMenuEnter` / `onMenuExit`, ce qu'appelle l'entrée du menu ; les outils reçoivent un clic construit (`Tool.onUse`), comme depuis la vue.

## Limites connues

- Il n'existe pas de validateur de traversée en Java (il est seulement dans `generate_test_kit.py`). L'enregistrement ne vérifie que l'ouverture des portes.
- Les raisons de refus sont en français : ce sont celles du validateur des kits.
- La structure enregistrée remplace le gabarit en cache. Un donjon en cours de construction au même moment peut mêler l'ancienne et la nouvelle version de la pièce.
- Après un arrêt brutal, les blocs et les chunks forcés de l'atelier restent en place. La prochaine ouverture du même emplacement les nettoie.
- Une pièce est éditée sans rotation. Les marqueurs tournent avec elle à la génération ([KITS.md](KITS.md#marqueurs)).

## Créateur

Le Créateur assemble un donjon entier à partir d'un kit, montre son plan, le fait jouer en partie test et l'enregistre comme donjon jouable. Opérateurs seuls (niveau 2), vérifié par le serveur à chaque action.

### Ouvrir

- Dans l'éditeur d'ArcadiaBuild : fenêtre **Créateur** (menu Fenêtre > Outils) : Ouvrir le Créateur, Partie test, Retour à l'éditeur.
- Sans ArcadiaBuild : `/arcadia_dungeon creator`.

### Écran

| Zone | Contenu |
|---|---|
| Gauche | Kit ; mode **Seed** (fixée), **Au hasard** (seed de chaque partie), **Manuel** ; seed (texte ou nombre, comme au hub) et dé ; pièces min et max, profondeur minimale du boss (`kit` = valeur du kit) ; départ et boss imposés ; donjon **modèle** (ennemis, boss, vies, récompenses, butin) ; nom, Enregistrer, Supprimer ; donjons créés, Charger |
| Centre | **Plan** vu de dessus : pièces à la couleur de leur type, profondeur, liens d'entrée, icônes (départ vert, ennemis rouge, coffres or, pièges orange, boss rose, repos turquoise), étage montré (bouton en haut à droite), info-bulle par pièce |
| Droite (mode Manuel) | Pièces du kit qui entrent à la porte choisie, avec leur rotation ; Annuler, Effacer |
| Haut | Partie test, Avec les proches, Retour à l'éditeur |

- Le plan est calculé par le serveur avec le vrai assembleur (`CreatorAssembly`) : c'est exactement le donjon que donnera la partie. Changer un réglage redemande le plan au tick suivant (au plus un toutes les 3 ticks côté client, 2 côté serveur).
- Sans réglage, le plan d'une seed est celui de `/arcadia_dungeon generate` et des parties du hub. Limites, départ et boss imposés passent par un kit dérivé (même ordre des pièces).
- **Manuel** : cliquer une porte ouverte (cadre cuivré clignotant), puis une pièce à droite. Mêmes règles que l'assembleur : place libre et dans les limites du kit, chaque autre sortie donne sur une cellule libre, `max_count`, une seule antichambre, boss seulement derrière elle, pas deux repos de suite. Les portes laissées ouvertes sont fermées par le premier cul-de-sac du kit. Le plan est jouable une fois le boss posé.

### Partie test

- **Partie test** : vraie partie (ennemis, pièges, boss, vies) sur les réglages, sans récompense, compte à rebours compris. Sans classe choisie, la première classe est prise. Refusée en Paisible ou si l'on est déjà dans une partie.
- **Avec les proches** : les joueurs à moins de 24 blocs qui ont une classe rejoignent le lobby avant le lancement.
- **Retour à l'éditeur** (bouton, fenêtre ou `/arcadia_dungeon creator back`) : la partie est arrêtée pour tous (abandon) si l'opérateur l'a lancée, l'inventaire est rendu, l'instance est nettoyée par le nettoyage des parties, et l'opérateur revient à la position exacte (dimension, place, regard) d'où il a lancé la partie, l'atelier compris.

### Donjons créés

- **Enregistrer** : nom de 1 à 32 caractères (texte libre, montré tel quel), identifiant `arcadia_dungeon:created/<nom>` ; refusé si le plan ne se fait pas ou si une structure manque. Un même nom remplace le donjon. 48 donjons créés au plus par monde.
- Gardés dans `serverconfig/arcadia_dungeon-creator.json` du monde (kit, mode, seed, limites, pièces imposées, pas manuels, modèle). Fichier absent : rien ne change (mondes d'avant le Créateur).
- Ajoutés aux donjons par une couche de `DataRegistry` (`addLayer`, appliquée après la surcouche d'administration, sans la remplacer) : le maître des donjons les propose, `lobby create` les accepte. Le butin est celui du modèle (même couche sur `dungeon_loot`).
- À la construction de l'instance, `CreatorLayouts` donne le plan des réglages (seed fixée, seed de la partie en mode Au hasard, ou assemblage manuel).

### Réseau et contrôles

- `CreatorAction` (C → S) : ouvrir, plan, partie test, retour, enregistrer, supprimer, charger ; réglages bornés au décodage (128 caractères par identifiant, 96 pièces posées, nom de 32) puis relus par le serveur (`CreatorSpec.problems`).
- `CreatorPlan` (S → C) : kits, modèles, donjons créés, pièces du kit, réglages relus, plan (256 pièces, 2 048 icônes au plus), portes et candidats.
- Fréquence : 2 ticks pour le plan, 10 pour les autres actions. Un non-opérateur ne reçoit rien.
- Protocole du mod en version 16.

### Code

| Où | Quoi |
|---|---|
| `core/.../creator` | `CreatorSpec` (réglages), `CreatorAssembly` (plan par seed ou manuel), `ManualAssembler` (portes, candidats, fermeture), `CreatedDungeon` (nom, identifiant, JSON) |
| `neoforge/.../creator` | `CreatorService` (actions, enregistrement, couches), `CreatorTests` (parties test), `CreatorPlans` (plan envoyé), `CreatorStore` (fichier du monde), `CreatorLayouts` (plan d'une partie), `CreatorSetup` (payloads, commandes), payloads |
| `neoforge/.../client/creator` | `CreatorClient` (brouillon, envoi), `CreatorScreen`, `PlanView` (carte) |
| `integration/arcadiabuild/CreatorWindow` | fenêtre de l'éditeur |

### Tests

- `./gradlew :core:test --tests '*CreatorAssemblyTest*'` : plan d'une seed identique à l'assembleur, mode Au hasard, limites et boss imposés, assemblage manuel jusqu'au boss et refus, JSON.
- `./gradlew :neoforge:runGameTestServer --offline -Pgametests=creator` : `CreatorGameTests` (plan = génération pour une seed et changement de seed, manuel valide et refusé, partie test aller et retour avec nettoyage, donjon créé enregistré, listé et joué puis supprimé, non-opérateur refusé).
- `./gradlew :neoforge:runSelfTest --offline -Pselftest=creator` : captures `creator-plan`, `creator-plan-seed`, `creator-manuel`, `creator-partie-test`, `creator-retour`.

### Export et historique

- Chaque pièce enregistrée par l'éditeur, chaque donjon créé enregistré ou supprimé est gardé dans l'historique du monde (section Historique du menu d'administration, [ADMINISTRATION.md](ADMINISTRATION.md#historique)) ; un donjon créé s'annule depuis l'historique (même contrôles que l'enregistrement), une pièce non (structure).
- `/arcadia_dungeon export <nom> créés|kits` : donjons créés en `data/<ns>/dungeon_created/<nom>.json` (relus par le mod depuis n'importe quel datapack, nom `<ns>:created/<nom>`, le monde passe devant) ; kits modifiés copiés depuis `datapacks/arcadia_dungeon_kits`. L'import ramène les donjons créés dans le monde ; les kits restent dans le pack.

### Limites

- Pas de maquette 3D dans le monde : seulement le plan 2D.
- Le plan vu de dessus superpose les étages (le bouton d'étage atténue les autres).
- Une partie test compte comme une partie pour les quêtes et les rouages (récompenses du donjon à zéro seulement).
- Un donjon créé dont le kit ou le modèle disparaît n'est plus proposé (le fichier le garde).
