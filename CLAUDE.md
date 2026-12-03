# CLAUDE.md

**Arcadia Dungeon — branche `client`** : mod Minecraft **client + serveur**, repris de zéro le 29/11/2026.

## Périmètre

- On travaille uniquement sur la branche `client`.
- La version serveur actuelle (branches `serverside-*`, `laforetbrut`) est un prototype voué à disparaître une fois le nouveau mod livré. D'ici là, ne modifier ni ses branches, ni son code, ni ses tags, ni ses releases : elle se lit comme référence.
- Pas de copier-coller depuis l'ancien code : on le relit comme référence et on réécrit.
- Repartir vraiment de zéro : les décisions des anciennes versions (écrans, choix d'interface) n'engagent à rien. La palette « Copper Patina » venait d'un ancien lore : point de départ possible, libre d'évoluer.

## État

Ambition : un JRPG dans Minecraft, avec classes d'aventure et interface soignée ([docs/VISION.md](docs/VISION.md)).

Version `3.0.0-alpha.1`. Fait : génération d'un donjon par seed à partir d'un kit, posé dans la dimension `arcadia_dungeon:dungeon` par `/arcadia_dungeon generate [seed] [kit]` ; `/arcadia_dungeon leave` pour revenir. Validé en jeu le 29/11/2026 (seed 42).

MVP (docs/MVP.md) codé et couvert par les GameTests (`./gradlew build :neoforge:runGameTestServer`, 72 tests à l'époque) : 3 classes (kit, énergie, 2 compétences, passif, niveaux 1 à 10), lobbies, inventaire isolé (copie dans le coffre et dans les données du joueur, grille et curseur compris), vies partagées, vagues, boss en 2 phases, résultat et récompenses, nettoyage étalé des instances, réseau validé côté serveur, écran hub, HUD, écran de résultat, fr/en. Jamais vu en jeu : rendu des écrans et du HUD, lisibilité du donjon (très sombre), parties à plusieurs vrais joueurs. Restes connus : constats mineurs de l'audit (notes-T7).

Lot visuels et interface : nouvelle DA « Magie et mécanique » (encre bleutée, verre fumé, filets cuivrés, couleur par classe), hub à onglets, HUD et résultat refaits, moteur d'effets `client.fx` (compétences, passifs, boss, caméra d'intro avec grâce serveur), options client FX, protocole réseau en version 2. Détail : docs/MVP.md (Interface). Jamais vu en jeu ; constats mineurs de l'audit FX traités depuis (vidage au changement de niveau, filtre de l'atlas, allocations du HUD, jauge de charge : voir Finition).

Éditeur de salles (marqueurs, enregistrement des pièces en datapack du monde) dans ArcadiaBuild, dépendance facultative : [docs/EDITEUR.md](docs/EDITEUR.md). Mode « Éditeur de donjon » par le menu Éditeur > Mode, barre du mode (kit, pièce, enregistrer, fermer), profil de barre d'outils ; auto-test client `./gradlew :neoforge:runSelfTest --offline` ; manuel `docs/manuel/Editeur-de-donjon.pdf`.

Premier kit jouable `arcadia_dungeon:sanctum` (21 pièces, DA « Magie et mécanique », blocs vanilla) et son donjon, proposé par le hub : `tools/kit/generate_sanctum_kit.py` (contrôles de portes, traversée, étanchéité, lumière >= 8, supports, fluides, marqueurs, déterminisme), GameTests `SanctumGameTests` (76 tests en tout), visite en captures par l'auto-test (`-Pselftest=sanctum`, images dans `docs/images/sanctum`). Vu seulement en captures, pas encore joué.

Ennemis du sanctuaire et boss (soldat, arbalétrier, arcaniste, colosse, Gardien des rouages en 2 phases dont l'arène s'embrase) : entités du mod, modèles générés par `tools/models/generate_enemy_models.py`, données `dungeon_enemy/*.json`, attaques annoncées au sol (`client.fx`), utilisés par le donjon sanctum ; GameTests `EnemyGameTests` et `EnemyRunGameTests` (87 tests en tout), captures `-Pselftest=enemies`. Patterns
d'attaque (30/11/2026) : plusieurs gestes par ennemi choisis par l'IA serveur (enchaînement, charge au bouclier,
parade ; salve, recul et piège ; orbe guidé, saut de phase ; onde, saisie ; bond et croix du régent en phase 2), chacun
annoncé au sol, animations par geste ; GameTests `EnemyPatternGameTests` (espace `enemies`), captures
`-Pselftest=enemymoves`. Détail : [docs/ENNEMIS.md](docs/ENNEMIS.md). Vu en captures, pas encore joué.

Butin et équipement de donjon : pièces du mod (arme de classe, armure, talisman, anneau), cinq raretés, statistiques tirées par seed et effet spécial dès rare, tombées des ennemis, des coffres marqués et du boss selon `dungeon_loot/<donjon>.json` ; profil d'équipement à part de l'inventaire (`GearStore`), bonus en donjon seulement, onglet Équipement du hub, butin à l'écran de résultat, effet de trouvaille ; protocole réseau en version 5 ; GameTests `GearGameTests` (95 tests en tout), captures `-Pselftest=gear`. Détail : [docs/BUTIN.md](docs/BUTIN.md). Vu en captures, pas encore joué.

Talents : arbre par classe (`dungeon_talent/<classe>.json`, 12 nœuds : bonus, compétences modifiées, une compétence débloquée par classe : Fracture, Chute d'astre, Surcadençage), un point par niveau, niveau maximal porté à 20, réinitialisation, deux emplacements actifs choisis dans l'onglet Talents du hub ; serveur seul juge, données à part (`TalentStore`) ; protocole réseau en version 6 ; GameTests `TalentGameTests` (104 tests en tout), captures `-Pselftest=talents`. Détail : [docs/TALENTS.md](docs/TALENTS.md). Vu en captures, pas encore joué.

Lieu central : salle générée par `tools/sanctuary/generate_sanctuary.py` (contrôles du kit), posée par `/arcadia_dungeon sanctuary place [dungeon]` (opérateurs), `sanctuary go` pour tous ; trois personnages du mod (modèles `tools/models/generate_npc_models.py`) : maître des donjons (onglet Donjons), maître des classes (onglet Classes), marchand (achat et vente de pièces contre des rouages, `dungeon_economy/default.json`) ; rouages gagnés en fin de partie, retour au lieu central si on en est parti ; protocole réseau en version 7 ; GameTests `SanctuaryGameTests`, captures `-Pselftest=sanctuary`. Détail : [docs/LIEU-CENTRAL.md](docs/LIEU-CENTRAL.md). Vu en captures, pas encore joué. Habillage v2 (30/11/2026) : salle enrichie (machinerie, stands) et décor client en maillage mis en cache (`client.sanctuary` : engrenages, astrolabe, conduites, cristaux, carte holographique, armes des classes, balance) ; `/arcadia_dungeon sanctuary rebuild` met à jour un lieu déjà posé ; GameTests `-Pgametests=sanctuary`, captures `-Pselftest=hall`.

Finition : tir chargé du bâton du Mage (clic droit maintenu, durée comptée par le serveur, dégâts multipliés et éclat en zone, effets `charged_missile` et `client.fx.StaffChargeFx`, pose de charge) et jauge de charge autour du viseur ; classes de plus de 500 lignes découpées (`RunApplier`, `CombatBoss`, `EditorMarkers`, `EditorSave`, `FxDrawShapes`, `BossBar`) ; GameTests à plusieurs joueurs (`MultiplayerGameTests`) ; restes d'audit traités : écouteurs de partie isolés, tick sans allocation, spectateur ramené dans son instance, tourelle en ligne de vue, refus « pas l'hôte » au lancement, textes du HUD en cache. Protocole inchangé (version 7). Captures `-Pselftest=staff`. Vu en captures, pas encore joué. Restes connus : récompenses en objets perdues si la restauration échoue, chargement forcé synchrone des chunks, `Wire.text` borné à 128 sans borne aux données, rempart dessiné autour des joueurs proches et non des protégés.

Audit du jeu traité : renforts invoqués par un boss sans butin, graine du butin salée par un compteur de tirages par joueur (`GearStore`, même seed rejouée = autres pièces), bornes du paquet talents vérifiées au chargement des arbres, revente au-dessus de l'achat signalée au chargement de l'économie ; GameTests `LootRulesGameTests` (119 tests en tout). Restent à trancher : `sanctuary go` ouvert à tous et lieu central cassable, ferme de coffres par abandon (pièces aléatoires, plus connues d'avance).

Dialogues : clic sur un personnage du lieu central = dialogue JRPG (portraits animés générés par `tools/models/generate_portraits.py`, voix de baragouin par personnage (`voice` du JSON, syllabes `sounds/voice/`, rythme `VoiceCadence`, option `npcVoices`), texte lettre par lettre, 2 à 4 choix qui ouvrent les écrans ou mènent à une branche), arbres `dungeon_dialogue/*.json` jugés par le serveur (conditions niveau, classe, quête, première visite, drapeau ; actions écran, quête, drapeau), « aller droit au but » ou clic baissé pour les habitués, scène d'intro du Gardien des rouages qui prolonge la caméra et la grâce du boss ; protocole réseau en version 8 ; GameTests `DialogueGameTests` (127 tests en tout), captures `-Pselftest=dialogue`. Détail : [docs/DIALOGUES.md](docs/DIALOGUES.md). Vu en captures, pas encore joué.

Quêtes : trois quêtes du jour par joueur (tirage déterministe jour × joueur, renouvelées à heure fixe, réglages serveur `arcadia_dungeon-server.toml`), acceptées auprès du maître des donjons, et quatre quêtes permanentes données par les personnages ; objectifs ennemis d'un type, donjon fini (sans tomber, en moins de X minutes, à plusieurs), butin d'une rareté, compétences ; récompenses rouages, expérience, objets, titre ; journal serveur gardé avec le monde (`QuestStore`), notification et onglet Quêtes du hub, condition de dialogue `quest_ready` ; `dungeon_quest/*.json` ; protocole réseau en version 9 ; GameTests `QuestGameTests` (134 tests en tout), captures `-Pselftest=quests`. Détail : [docs/QUETES.md](docs/QUETES.md). Vu en captures, pas encore joué.

Administration : onglet du hub réservé aux opérateurs (et `/arcadia_dungeon admin`) pour les quêtes et dialogues sans JSON : quêtes créées, modifiées, supprimées ou rendues au datapack, heure de renouvellement, nombre de quêtes du jour, renouvellement forcé, journal d'un joueur vu ou oublié, répliques des personnages réécrites ; gardé dans `serverconfig/arcadia_dungeon-admin.json` du monde, prioritaire sur le datapack (surcouche de `DataRegistry`), appliqué sans rechargement ; permission, validation et fréquence jugées par le serveur ; titres et descriptions de quête en clé ou texte libre ; protocole réseau en version 10 ; GameTests `AdminGameTests` (142 tests en tout), captures `-Pselftest=admin`. Détail : [docs/ADMINISTRATION.md](docs/ADMINISTRATION.md). Vu en captures, pas encore joué.

Chasseur, 4e classe : arc `hunter_bow` (tir au relâchement, tir chargé en le tendant, mêmes règles que le bâton), familier (bête d'horlogerie `arcadia_dungeon:familiar` qui suit son maître en donjon, mord sa cible, touche `V` pour attaquer la cible visée et accroupi + `V` pour le rappel, retour après sa chute, retiré en fin de partie et à la déconnexion), compétences pluie de flèches et bond, marque du chasseur débloquée par talent, arbre de 12 nœuds dont bonus du familier (vie, dégâts, retour), effets `client.fx` (`HunterFx`, `FamiliarFx`), sons composés depuis les existants, widget du familier dans le HUD, quatrième sceau du maître des classes ; protocole réseau en version 11 ; GameTests `HunterGameTests` (150 tests en tout), captures `-Pselftest=hunter`. Détail : [docs/CHASSEUR.md](docs/CHASSEUR.md). Vu en captures, pas encore joué.

Voix des personnages : baragouin façon Animal Crossing dans les dialogues (`voice.sage`, `voice.mentor`, `voice.merchant`, `voice.boss`, 4 syllabes chacun dans `sounds/voice/`), voix et hauteur de base dans le JSON du dialogue, une syllabe toutes les 2 à 3 lettres, plus aiguë sur « ! », plus grave et lente sur « ... », catégorie Voix, option `npcVoices` ; protocole réseau en version 12 ; GameTests (152 tests en tout), captures `-Pselftest=dialogue`. Détail : [docs/DIALOGUES.md](docs/DIALOGUES.md). Jamais entendu en jeu.

Banc d'essai de sorts (opérateurs, à trier) : quinze sorts magie et mécanique (chaînes du portail, mâchoire à ressort, grappin, faille à pistons, couronne de poinçons, broyeur d'engrenages, pluie de boulons, enclume de choc, arc en chaîne, geyser de vapeur, et les grands sorts porte des chaînes, cœur de machine, arche d'engrenages, flèche de cristal, marteau-pilon céleste), chacun avec charge, relâche mise en scène (voile, bandes de cinéma, flash, secousse, ralenti, FOV ; option client `spellCinematics`), maillages lumineux, chaînes et engrenages en maillage, vrais blocs du terrain soulevés côté client (monde jamais modifié), trace au sol ; `/arcadia_dungeon spelltest <sort>` sur la créature visée, `spelltest dummy` pour un mannequin ; code isolé (`fxlab`, `client.fxlab`), paquet `skill_fx` existant (protocole inchangé) ; GameTests `SpellLabGameTests` et `SpellLabGrandGameTests`, captures `-Pselftest=spells` (quatre par sort). Détail : [docs/BANC-SORTS.md](docs/BANC-SORTS.md). Vu en captures, pas encore joué.

Pièges magie et mécanique : marqueur `trap` (dix pièges : chaînes du portail, lame pendulaire, piston mural, dalles de la faille, bouches de vapeur, bobines à arc, broyeur d'engrenages, pluie de boulons, tourelle de cristal, scie sur rail), déclencheurs plaque, rayon arcanique, proximité, cycle, levier, groupe vaincu, entrée de salle, lien ; télégraphe minimal garanti (voyant, cercle qui se charge, bande de danger, sons), coup plafonné à 45 % de la vie, recharge ou coup unique, chaînage entre pièges, désarmement en frappant le noyau ; noyau `TrapCoreEntity` aux modèles générés par `tools/models/generate_trap_models.py`, effets `client.trap` sur la géométrie partagée `client/fx/mesh` ; essai depuis l'éditeur (bouton Tester le piège) et `/arcadia_dungeon traptest` ; anciens pièges inchangés ; kit sanctum en version 2 avec les nouveaux pièges ; protocole inchangé (version 12) ; GameTests `TrapGameTests` (186 tests en tout), captures `-Pselftest=traps`. Détail : [docs/PIEGES.md](docs/PIEGES.md). Vu en captures, pas encore joué.

Coffres de donjon (01/12/2026) : vrai bloc du mod `arcadia_dungeon:dungeon_chest` posé par le marqueur `chest` (anciens coffres vanilla marqués convertis), incassable en survie, sans objet ; cinq allures (commun, rare, épique, légendaire, boss ; paramètre `style`, `auto` par défaut) dans l'état du bloc ; état ouvert et butin par joueur (équipement, objets du marqueur, rouages et expérience) tirés à l'ouverture par le serveur et gardés au coffre ; animation de serrure et couvercle en vue libre, caméra un peu rapprochée, puis écran de butin JRPG (`client.chest.ChestLootScreen` : objets un par un, bannière « Légendaire ! », comparaison avec la pièce portée, rouages et XP qui défilent, Prendre / Tout prendre, clavier et souris) ; prise jugée par le serveur (portée, une fois par objet, sac ou inventaire plein : reste au coffre ; pièces non prises rangées d'office à la fin ou au départ) ; protocole réseau en version 15. Modèles `tools/models/generate_chest_models.py`, GameTests `ChestGameTests` (`-Pgametests=chests`), captures `-Pselftest=chests`, vitrine. Détail : [docs/BUTIN.md](docs/BUTIN.md). Vu en captures, pas encore joué.

Tables de butin des coffres (01/12/2026) : table nommée choisie par le paramètre `loot` du marqueur `chest` (liste déroulante dans la fenêtre Marqueur ; défaut `arcadia_dungeon:default` = butin d'avant, exactement), `dungeon_chest_loot/<id>.json` (pièces du donjon, objets du marqueur, entrées objet/pièce/emplacement avec poids, quantité, raretés, conditions profondeur/allure/joueurs, rouages et XP par allure) ; configuration du monde `serverconfig/arcadia_dungeon-loot.json` prioritaire, appliquée sans rechargement ; section Butin du menu d'administration (tables, entrées avec recherche d'objet et objet en main, simulateur « ouvrir 100 fois ») ; protocole réseau en version 16 ; GameTests `ChestTableGameTests` (`-Pgametests=chests`), captures `-Pselftest=loot`. Détail : [docs/BUTIN.md](docs/BUTIN.md). Vu en captures, pas encore joué.

Export en datapack et historique (01/12/2026) : sections Export et Historique du menu d'administration, `/arcadia_dungeon export <nom> [tout|butin|ennemis|donjons|quêtes|créés|kits] [namespace]` et `import <nom>` (opérateurs) ; surcouches du monde, donjons créés et kits écrits au format chargé par le mod dans `<monde>/datapacks/<nom>` et `arcadia_dungeon_exports/<nom>.zip`, hors du thread serveur ; nouveaux dossiers lus `dungeon_removed` (retraits) et `dungeon_created` ; pack rechargé seul = même contenu ; import comme surcouche ; journal `serverconfig/arcadia_dungeon-history.jsonl` (rotation à 500 lignes, deux fichiers), filtres, pages, annulation refusée si l'élément a changé depuis ; protocole réseau en version 18 ; GameTests `ExportGameTests` (`-Pgametests=export`), JUnit `ArchiveTest`, captures `-Pselftest=export`. Détail : [docs/ADMINISTRATION.md](docs/ADMINISTRATION.md). Vu en captures, pas encore joué.

Serveur public et performance (01/12/2026) : banc de charge `-Pgametests=bench` (hors suite normale, sonde `perf.Probe` autour des points d'entrée ; chiffres dans [docs/PERF.md](docs/PERF.md)) ; marques d'entités en pièces jointes (`server.EntityMarks`), liste blanche de commandes (`CommandPolicy`), nœuds de permission (`ModPermissions`, utilisés aussi par les paquets admin et `/arcadia_dungeon perf`), protection des dimensions, `arcadia_dungeon-server.toml` (section performance), file des parties, préchargements au démarrage ; paquets admin gardés par `net.PacketGuard` (limiteur puis nœud), états découpés, simulateur hors thread, import étalé, écritures différées (`archive.DeferredFiles`) ; un fichier par joueur (`player.PlayerData`, écrit hors thread, migration `LegacyMigration`) ; un seul arrêt propre (`PlayerDataSetup` : écritures différées puis fichiers de joueurs) ; protocole réseau en version 19 ; GameTests `-Pgametests=server`, `-Pgametests=playerdata`.

Ennemis des Cimes (01/12/2026), premier lot du donjon `arcadia_dungeon:peaks` (montagne-forteresse de chevaliers de pierre ; noms neutres seulement) : écuyer, porte-pavois (pavois de face, rempart pour ses alliés), piquier (tient à distance, repli et riposte), molosse (bond, traversée), golem de minerai (rochers lancés, gravats), capitaine à la bannière (mini-boss : bannière `peaks_banner` qui galvanise les ennemis tant qu'elle est debout, à abattre) et champion des cimes (boss en trois phases : duel, piliers de roche posés par `WorldWork` qui abritent de l'onde de choc, éboulement qui referme l'arène et fenêtre de l'épée plantée) ; styles de zone `ROCK`, `RISE`, `WARD`, rocher en vol `peaks_rock` (image seule) ; modèles `tools/models/generate_peaks_models.py`, animations `PeaksPoses` et `PeaksBossPoses`, effets `client.fx.PeaksFx`, sons `peaks.*` dédiés (`sounds/peaks/`) ; protocole inchangé ; GameTests `-Pgametests=peaks`, captures `-Pselftest=peaks`, vitrine. Kit de salles, génération en actes et donjon : à venir. Détail : [docs/CIMES.md](docs/CIMES.md). Vu en captures, pas encore joué.

Donjon des Cimes (01/12/2026), deuxième lot : kits à actes (`acts`, `forbidden_links`, `act`/`slot`/`style`/`group`/`directed` ; `core/generation/ActAssembler`, kits sans acte inchangés), kit `arcadia_dungeon:peaks` (42 pièces, 5 actes, `tools/kit/generate_peaks_kit.py`), donjons `peaks`, `peaks_hard`, `peaks_heroic`, marqueurs `fragment` (stèles à lire, `dungeon_fragment/*.json`, suivi par joueur, Codex dans l'onglet Quêtes du hub), `decor` (chaînes, bannières, braises, brume, filons rendus en volume par le client) et `collapse` (éboulement de salle : gravats `arcadia_dungeon:rubble` dégagés à coups ou seuls après un délai), piège `rockfall`, bloc `atmosphere` du donjon (ciel, brouillard, neige dessinés par le client), tables de butin `peaks` ; protocole réseau en version 21. Détail : [docs/CIMES.md](docs/CIMES.md), [docs/KITS.md](docs/KITS.md#actes). Vu en captures, jamais joué.

Atelier de modèles, socle (02/12/2026) : les 34 modèles d'entités et de coffres sont aussi des données (`core/model` : `ModelDefinition`, `ModelJson`, `ModelValidator`, passerelle `.bbmodel` `BbModel` ; modèles par défaut `assets/arcadia_dungeon/arcadia_models/<id>.json` écrits par `tools/models/export_model_json.py`), rendus par `client/model/ModelBakery` et choisis par `client/model/ModelLibrary` (surcouche du serveur, donnée par défaut, géométrie Java compilée en repli ; os absent ignoré, os requis par les animations exposés) ; le staff publie un modèle (permission `arcadia_dungeon.models.edit`, morceaux bornés, `PacketGuard`), gardé dans `<monde>/arcadia_dungeon/models/`, envoyé à tous et appliqué à chaud ; `/arcadia_dungeon model list|reset <id>|reload`, catégorie « modèles » de l'export ; protocole réseau en version 22 ; JUnit `*Model*`, GameTests `-Pgametests=models`, vitrine. Armes et sceptres (modèles d'objets) hors du socle. Éditeur en jeu (`client/atelier`) : outil « Atelier de modèles » d'ArcadiaBuild (`integration/arcadiabuild` : `AtelierTool`, `AtelierPanel`, `AtelierWindow` ; le serveur juge la permission, `ModelService.onAtelierOpen`), pas d'entrée dans le hub ; raccourci `/arcadia_dungeon atelier [id]` ; protocole réseau en version 23 ; auto-test par les entrées souris et clavier de l'écran, jamais manié par une personne. Détail : [docs/ATELIER.md](docs/ATELIER.md). Vu en captures, pas encore joué. Passe 4 (02/12/2026, protocole réseau 29) : menu « En jeu » de l'Atelier (`client/atelier/AtelierInGame`) sur les commandes `model spawn <id> [état|-] [type]` (mannequins de tous les types), `model play`, `model playat [état|-]` (cible regardée) et `model detach <id> [confirm]` (fenêtre de confirmation avec les porteurs), réponses lues dans les résultats structurés (`client/ServerReplies` : `CommandResult`, `GuardNotice`), allures de personnages dans l'historique et l'export ; auto-test `AtelierV4Scenario`, captures `v4-*`.

Débogage du donjon pour le MCP (02/12/2026) : `/arcadia_dungeon debug tp room|spawn|boss intro|phase|kill|state` derrière l'option serveur `debug.debugCommands` (fausse par défaut, à laisser éteinte en production) et la permission `arcadia_dungeon.debug`, usages journalisés (`command/DebugCommand`) ; outils MCP `dungeon_teleport_room`, `dungeon_spawn_enemy`, `boss_control`, `dungeon_debug_state` (`client/mcp/DebugTools`), acte en cours dans le paquet du HUD et dans `game_state` ; jeton MCP stable dans son fichier, bouton « Régénérer le jeton MCP » ; protocole réseau en version 26 ; GameTests `-Pgametests=debug`, auto-test `-Pselftest=mcp`. Détail : [docs/MCP.md](docs/MCP.md). Passe 4 (02/12/2026) : 65 outils (`atelier_ik`, `atelier_bake`, `atelier_pose_library`, `atelier_texture_import`, `atelier_import_chunk` en mémoire jusqu'à 4 Mio, `admin_history`, `content_import`), limite propre aux échecs d'authentification, droit admin jugé par le serveur seul, outils de commande et de capture sérialisés ; option serveur `debug.debugLoot` (fausse par défaut : `debug spawn` et `debug boss kill` ne donnent ni butin, ni expérience, ni record, ni quête) ; essai contre un serveur dédié `python tools/mcp/dedicated_trial.py` (run `mcpServer`, dossier `run/mcp-dedicated`, auto-test `-Pselftest=mcp_dedicated -PmcpServer=127.0.0.1:25599`).

Idées retenues et leçons : [docs/IDEES.md](docs/IDEES.md). Format des kits : [docs/KITS.md](docs/KITS.md). Recherche sur la génération : [docs/GENERATION.md](docs/GENERATION.md).

## Structure

```text
core/       Java pur (grille, kits, assembleur), sans Minecraft ; compilé aussi dans le mod
neoforge/   le mod : commande, chargement des kits, pose ; GameTests dans src/gametest
tools/      générateurs des kits (test, sanctum), monde de développement (Python, nbtlib)
```

## Commandes

```powershell
./gradlew build                          # compile et tests Java
./gradlew :neoforge:runGameTestServer    # tests en jeu
./gradlew :neoforge:runSelfTest --offline # auto-test client de l'éditeur (avec ArcadiaBuild), quitte seul
./gradlew :neoforge:runSelfTest --offline -Pselftest=sanctum # visite du kit sanctum en captures
./gradlew :neoforge:runSelfTest --offline -Pselftest=enemies # ennemis et boss en captures
./gradlew :neoforge:runSelfTest --offline -Pselftest=enemymoves # patterns d'attaque des ennemis : anticipation et coup
./gradlew :neoforge:runGameTestServer --offline -Pgametests=enemies # GameTests des ennemis seuls
./gradlew :neoforge:runGameTestServer --offline -Pgametests=peaks # GameTests des ennemis, du mini-boss et du boss des Cimes
./gradlew :neoforge:runSelfTest --offline -Pselftest=peaks # ennemis des Cimes : chaque geste, bannière, phases du boss
./gradlew :neoforge:runSelfTest --offline -Pselftest=gear # équipement, résultat et butin en captures
./gradlew :neoforge:runSelfTest --offline -Pselftest=talents # onglet Talents et effets des compétences débloquées
./gradlew :neoforge:runSelfTest --offline -Pselftest=sanctuary # lieu central, personnages, écrans, marchand
./gradlew :neoforge:runSelfTest --offline -Pselftest=hall # habillage du lieu central : vues, stands, effets, accueil
./gradlew :neoforge:runSelfTest --offline -Pselftest=staff # tir chargé du bâton, jauge du viseur
./gradlew :neoforge:runSelfTest --offline -Pselftest=dialogue # dialogues des personnages et scène du boss
./gradlew :neoforge:runSelfTest --offline -Pselftest=quests # contrats du jour, onglet Quêtes, notification
./gradlew :neoforge:runSelfTest --offline -Pselftest=admin # menu d'administration des quêtes et dialogues
./gradlew :neoforge:runSelfTest --offline -Pselftest=hunter # Chasseur : arc, familier, effets, classes et talents
./gradlew :neoforge:runSelfTest --offline -Pselftest=spells # banc d'essai de sorts, quatre captures par sort
./gradlew :neoforge:runSelfTest --offline -Pselftest=traps # pièges : éditeur, puis télégraphe et coup de chaque piège
./gradlew :neoforge:runSelfTest --offline -Pselftest=trapdungeon # pièges tirés selon la seed dans un donjon sanctum généré
./gradlew :neoforge:runSelfTest --offline -Pselftest=vitrine # vitrine des modèles (ennemis, personnages, pièges, armes) sur fond neutre, images dans docs/images/vitrine
./gradlew :neoforge:runSelfTest --offline -Pselftest=chests # coffres de donjon : allures, ouverture, bloc et écran de butin
./gradlew :neoforge:runGameTestServer --offline -Pgametests=chests # GameTests des coffres de donjon seuls
./gradlew :neoforge:runSelfTest --offline -Pselftest=loot # écran Butin du menu d'administration et simulateur
./gradlew :neoforge:runGameTestServer --offline -Pgametests=spawnwaves # apparition des ennemis configurée (vagues, flux, déclencheurs, essai)
./gradlew :neoforge:runSelfTest --offline -Pselftest=spawnwaves # fenêtre Marqueur des vagues, aperçu de la zone, essai sur place
./gradlew :neoforge:runGameTestServer --offline -Pgametests=export # export en datapack (aller-retour), import, historique, annulation
./gradlew :neoforge:runSelfTest --offline -Pselftest=export # sections Export et Historique du menu d'administration
/arcadia_dungeon export <nom> [tout|butin|ennemis|donjons|quêtes|créés|kits] [namespace] # en jeu, opérateurs
/arcadia_dungeon import <nom>            # en jeu : un export comme surcouche du monde
./gradlew :neoforge:runSelfTest --offline -Pselftest=cimes # visite des Cimes : plan du Créateur, donjon entier, éboulement, stèle
./gradlew :neoforge:runSelfTest --offline -Pselftest=cimes -PcimesPieces=great_shaft,great_forge # pièces seules (all : toutes)
./gradlew :neoforge:runSelfTest --offline -Pselftest=fragments # stèles, écran de lecture, codex (aussi : decor, rockfall)
./gradlew :core:test --offline --tests '*Peaks*' # kit peaks : 400 seeds, hauteur, outils
./gradlew :core:test --offline --tests '*Model*' # modèles en données : format, validateur, bbmodel, parité avec le Java
./gradlew :neoforge:runGameTestServer --offline -Pgametests=models # modèles publiés : validation, garde, connexion, export
./gradlew :neoforge:runSelfTest --offline -Pselftest=atelier # Atelier de modèles (outil d'ArcadiaBuild, éditeur en jeu) de bout en bout, images dans docs/images/atelier
python tools/kit/generate_peaks_kit.py   # kit peaks (contrôles compris)
python tools/models/generate_enemy_models.py # modèles, textures et géométries des ennemis
python tools/models/generate_peaks_models.py # modèles, textures et géométries des ennemis des Cimes
python tools/models/generate_gear_icons.py # icônes des pièces d'équipement
python tools/kit/generate_sanctum_kit.py # kit sanctum (contrôles compris)
python tools/sanctuary/generate_sanctuary.py # lieu central (contrôles compris)
python tools/models/generate_npc_models.py # personnages du lieu central
python tools/models/generate_familiar_model.py # familier du chasseur
python tools/models/generate_trap_models.py # mécanismes des pièges
python tools/models/generate_portraits.py # portraits des dialogues
python tools/models/generate_chest_models.py # coffres de donjon (cinq allures)
python tools/models/export_model_json.py # modèles par défaut en données (après tout générateur de modèle)
python tools/audio/generate_voices.py    # ancien bip de voix (plus utilisé : syllabes dans sounds/voice/)
python docs/manuel/build.py              # manuel PDF de l'éditeur (Edge headless)
python tools/dev/make_test_world.py      # monde de test (avec une seed : donjon nu)
./gradlew :neoforge:runClient -Pworld="Test donjon"
```

- Le serveur de GameTest ne charge pas la dimension des donjons : les tests construisent dans leur propre monde.
- `DungeonAssembler`, `SeededRandom` ou le kit modifiés changent les donjons : le test témoin échoue, augmenter alors `Layout.ALGORITHM_VERSION` ou la `version` du kit.

## Références (hors de cette branche)

- Ancienne réécriture client/serveur : branches `dev` et `audit` (locale), dossier `../Arcadia-Dungeon`.
- Rapport d'audit : `../Arcadia-Dungeon/AUDIT-REPRISE.md`.
- Sauvegarde complète du 29/11/2026 : `D:\Arcadia\Sauvegardes\Arcadia-Dungeon_2026-11-29.tar.gz`.
- Version serveur : `origin/serverside-main`, dont `ERROR_LOG.md` et `CHANGELOG.md`.

## Décisions prises

- La nouvelle version du mod couvre à elle seule le serveur et le client. Elle ne cohabite pas avec la version serveur : elle garde le `mod_id` `arcadia_dungeon`.
- Conséquence : les joueurs doivent installer le mod.
- Cible de départ : NeoForge 1.21.1 seul (Java 21). Code indépendant du loader gardé à part, pour pouvoir ajouter d'autres versions ensuite.
- Ni BMAD (workflows, agents, artefacts `_bmad*`) ni TesseraUI.

## Décisions à prendre

- Numéro de version (3.0.0-alpha.1 par défaut, au-dessus de la 2.0.3 publiée).
- Reprise ou non des configs de donjons de la version serveur.
- Interface : écrans Minecraft natifs, Arcadia Lib ou autre bibliothèque.
- MVP : 10 features maximum.

## Règles

- Pas de `Co-Authored-By` ni de mention d'IA dans les commits.
- Dépôt public : vérifier ce qu'on pousse.
- Le lore du serveur est secret : jamais dans le dépôt, le jar, les messages de commit ni les tickets. Les notes qui en parlent vont dans `docs/prive/` (ignoré par git).
- Les textes narratifs d'un donjon viennent de la configuration du serveur et ne sont envoyés au client qu'une fois découverts.
