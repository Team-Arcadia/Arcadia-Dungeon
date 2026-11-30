# MVP

Défini le 29/11/2026. Il valide une seule boucle : **choisir une classe → former un groupe → faire un donjon généré par seed → battre le boss → voir le résultat et progresser → relancer**.

## Les 10 features

| # | Feature | Contenu |
|---|---|---|
| F1 | Classes | 4 classes décrites en JSON (Chasseur ajouté le 29/11/2026, voir [CHASSEUR.md](CHASSEUR.md)), 2 compétences actives et 1 passive chacune, kit d'équipement, niveaux 1 à 20 par classe (arbre de talents depuis le 29/11/2026, voir [TALENTS.md](TALENTS.md)) |
| F2 | Hub | écran de choix de classe (avec fiche : niveau, compétences) et de lancement de donjon |
| F3 | Partie | lobby de 1 à 4 joueurs, décompte, construction, entrée, fin (victoire, défaite, abandon), retour, relance |
| F4 | Inventaire isolé | l'inventaire est mis de côté et rendu dans tous les cas, y compris déconnexion et redémarrage |
| F5 | Salles et vagues | les mobs d'une salle apparaissent à la première entrée d'un joueur |
| F6 | Boss | un boss à 2 phases, barre de vie |
| F7 | Vies partagées | 3 vies pour le groupe ; à 0, défaite |
| F8 | Récompenses | expérience de classe, objets à la victoire, part d'expérience à la défaite, rien à l'abandon |
| F9 | HUD de combat | vie du groupe, énergie, compétences et recharges, vies, chrono, boss |
| F10 | Résultat et record | écran de fin, chrono, record personnel par donjon |

Hors MVP : arbre de compétences, marchand, spectateur libre, codex, dialogues, classement, éditeur en jeu, compatibilité Curios et Accessories, économie.

## Choix par défaut (modifiables)

- Les classes agissent **dans les donjons seulement**.
- Combat en temps réel. Écrans Minecraft natifs, sans bibliothèque d'interface.
- Tout le contenu (classes, donjons, kits) vient de datapacks.
- Le serveur décide de tout ; le client affiche et envoie des demandes validées côté serveur.

## Architecture

`core/` : Java pur, testé en JUnit. Aucune dépendance à Minecraft (Gson uniquement).

| Paquet `core` | Rôle |
|---|---|
| `grid`, `kit`, `generation` | existant |
| `clazz` | définitions de classes et compétences, lecture JSON |
| `dungeon` | définitions de donjons, lecture JSON |
| `progression` | expérience, niveaux, record personnel |
| `run` | machine d'état d'une partie : phases, vies, chrono, salles, récompenses |

`neoforge/` : paquets sous `com.arcadia.dungeon`.

| Paquet | Rôle |
|---|---|
| `data` (ou `kit`) | chargement des datapacks |
| `profile` | profils persistés avec le monde |
| `inventory` | isolation de l'inventaire |
| `run` | lobbies, cycle de vie, protection |
| `world` | dimension, construction, nettoyage |
| `combat` | vagues, boss, suivi des mobs |
| `skill` | effets des compétences |
| `net` | payloads |
| `client` | écrans, HUD, touches ; chargé côté client seulement |

Aucun service ne mélange deux responsabilités. Au-delà de 500 lignes, une classe se découpe.

## Données

Fichiers fournis par le mod, remplaçables par datapack :

- `data/<ns>/dungeon_class/<id>.json` : classes `guardian`, `mage`, `engineer`.
- `data/<ns>/dungeon/<id>.json` : au moins le donjon `arcadia_dungeon:test`.
- `data/<ns>/dungeon_kit/<id>.json` : voir [KITS.md](KITS.md).
- `data/<ns>/dungeon_enemy/<entité>.json` : caractéristiques et attaques des ennemis du mod, voir [ENNEMIS.md](ENNEMIS.md).
- `data/<ns>/dungeon_talent/<classe>.json` : arbre de talents d'une classe, voir [TALENTS.md](TALENTS.md).
- `data/<ns>/dungeon_gear/<id>.json` et `data/<ns>/dungeon_loot/<donjon>.json` : pièces d'équipement et butin des donjons, voir [BUTIN.md](BUTIN.md).
- `data/<ns>/dungeon_economy/default.json` et `data/<ns>/dungeon_sanctuary/hall.json` : rouages, marchand et plan du lieu central, voir [LIEU-CENTRAL.md](LIEU-CENTRAL.md).

Chaque JSON porte `schema_version`. Un fichier invalide est ignoré avec une raison claire dans le journal. Chaque champ lu doit servir.

### Classe

Nom et description par clés de traduction, PV et énergie de base, gains par niveau, kit (objet, quantité, emplacement), un passif, deux compétences (identifiant d'effet, coût, recharge, paramètres numériques).

| Classe | Compétence 1 | Compétence 2 | Passif |
|---|---|---|---|
| `guardian` (Gardien) | `charge` : élan et dégâts | `ward` : résistance aux alliés proches | `sturdy` : armure et résistance au recul |
| `mage` (Mage) | `bolt` : trait à distance | `healing_circle` : soin des alliés proches | `focus` : énergie régénérée plus vite |
| `engineer` (Ingénieur) | `turret` : tourelle temporaire qui tire | `slow_bomb` : dégâts et ralentissement en zone | `tinker` : recharges réduites |
| `hunter` (Chasseur) | `volley` : pluie de flèches, dégâts et ralentissement en zone | `pounce` : le familier bondit, mord et entrave | `familiar` : familier qui suit, chasse et revient après sa chute |

Attaque de base facultative (bloc `basic_attack`, `schema_version` inchangé) : `melee_combo` (Gardien, Ingénieur : `hits`, `window_seconds`, `finisher_bonus`) ou `missile` (Mage, Chasseur avec l'arc : `damage`, `damage_per_level`, `cost`, `cooldown_seconds`, `range`, et pour le tir chargé `charge_multiplier`, `charge_cost`, `charge_radius`).

Pas de dégâts entre alliés.

### Donjon

Kit, nombre de joueurs (min, max), vies (3), délai de réapparition (5 s), durée maximale (30 min), groupes de mobs des salles (type, quantité, poids), multiplicateurs par joueur supplémentaire et par profondeur, boss (type, nom, PV, dégâts, échelle, seuil de phase 2, effets de phase 2 et renforts), récompenses (expérience par salle, par boss, à la victoire, fraction à la défaite, objets).

## Partie

`LOBBY → COUNTDOWN → BUILDING → ACTIVE → ENDED`, puis nettoyage.

- Un joueur est dans une seule partie à la fois.
- Mort en donjon : **la mort est annulée** (aucun objet perdu), le joueur passe en spectateur, puis revient au départ en consommant une vie.
- Déconnexion : le joueur quitte la partie ; à sa reconnexion, inventaire et position sont rendus. Partie vide : fin en abandon.
- Arrêt ou crash du serveur : la partie est perdue ; chacun récupère inventaire et position à la connexion ; l'instance est nettoyée ensuite.
- Protection : mode aventure, ni casse ni pose de blocs, pas de jet d'objets, commandes de téléportation bloquées (liste dans la définition du donjon), pas de changement de dimension hors du mod.
- Après la fin, l'instance est vidée sur plusieurs ticks et son emplacement réutilisé.

## Inventaire isolé

Avant tout changement, l'état complet (inventaire, armure, main secondaire, mode de jeu, expérience, santé, faim, effets, position) est **enregistré avec le monde et marqué à sauvegarder**. Il n'est effacé qu'après restauration réussie. Ne jamais écraser un enregistrement existant. Les récompenses sont données après la restauration ; ce qui ne rentre pas tombe aux pieds du joueur.

## Fiabilité (obligatoire)

- Suivre les mobs par UUID et garder les chunks de l'instance chargés pendant la partie.
- `isAlive()` faux ne signifie pas mort : vérifier `getRemovalReason()`. Un mob retiré sans mourir ne doit jamais bloquer la partie.
- Vérifier le retour de `addFreshEntity`.
- Ne jamais annuler l'arrivée d'une entité chargée depuis le disque.
- Mobs persistants, sans conversion ni passage de portail ; les restes d'anciennes parties sont supprimés.
- Un boss qui ne peut pas apparaître, ou retiré sans mourir plus de trois fois, arrête la partie : jamais de victoire.
- En difficulté pacifique, aucune partie ne se lance et celle en cours s'arrête.
- Aucune commande tirée d'un fichier de données n'est exécutée.
- Pas d'entrée-sortie bloquante ni d'allocation inutile à chaque tick (tick des parties sans copie de liste, événements vides sans allocation).
- Une exception d'un écouteur de partie est journalisée et n'arrête ni les autres écouteurs ni le tick du serveur.
- Un joueur à terre (spectateur) sorti de son instance (menu spectateur) revient au départ de la sienne.
- La tourelle ne tire qu'en ligne de vue.
- Journaux structurés pour le début, la fin et les erreurs d'une partie.

## Réseau

| Sens | Message | Contenu |
|---|---|---|
| C → S | `HubRequest` | demande d'état |
| C → S | `HubAction` | choisir une classe, créer, rejoindre, quitter, lancer |
| C → S | `UseSkill` | emplacement 0 ou 1 |
| C → S | `AbandonRun` | abandon |
| S → C | `HubState` | profil, classes, donjons, lobbies |
| S → C | `RunHud` | état de la partie, au plus toutes les 10 ticks et aux changements |
| S → C | `RunResult` | résultat, durée, record, expérience, objets |
| C → S | `GearAction` | équipement de donjon : état, porter, retirer, jeter, vu |
| S → C | `GearState` | équipement de donjon : sac, pièces portées, modifiable ou non |
| C → S | `TalentAction` | talents : état, acheter un rang, réinitialiser, placer une compétence |
| S → C | `TalentState` | talents : arbre de la classe choisie, rangs, points, compétences connues et placées |
| C → S | `ShopAction` | marchand : état, acheter, vendre |
| S → C | `ShopState` | marchand : rouages, vitrine, prix de rachat, commerce possible |
| C → S | `DialogueReply` | dialogue : suite, choix (rang parmi les choix montrés), fermer, préférence « aller droit au but » |
| S → C | `DialogueState` | dialogue : nœud (portrait, répliques, choix montrés), fin, ou scène d'intro de boss |
| C → S | `QuestAction` | quêtes : journal, réclamer une quête finie, porter un titre ; au plus tous les 4 ticks |
| S → C | `QuestState` | quêtes : journal (quêtes du jour et permanentes, avancée, récompenses), titres, temps avant renouvellement, notification |
| C → S | `AdminAction` | menu d'administration (opérateurs, permission vérifiée à chaque demande) : état, écrire, supprimer ou rendre une quête, heure et nombre des quêtes du jour, renouvellement forcé, journal d'un joueur (voir, oublier), réplique réécrite, relecture ; au plus tous les 4 ticks |
| S → C | `AdminState` | menu d'administration : réponse et raison, réglages, quêtes (JSON, source), joueurs, journal regardé, répliques du nœud regardé ; aux seuls opérateurs |
| C → S | `EditorRequest` | éditeur de salles (opérateurs) : état et liste des pièces |
| S → C | `EditorState` | éditeur de salles : session, marqueurs, problèmes, réponse |

Un payload par agrégat, pas par écran. Tout message entrant est validé et limité en fréquence.

## Commandes

`/arcadia_dungeon hub`, `class <id>`, `lobby create <donjon> [seed]`, `lobby join <joueur>`, `lobby start`, `leave`, `sanctuary go`, et pour les opérateurs `generate`, `admin stop <joueur>`, `editor open <kit> <pièce>`, `editor save`, `editor close`, `sanctuary place [dungeon]`, `admin` (menu d'administration), `admin quests reload`, `admin quests renew`, `admin quests reset <joueur>`. La boucle entière doit rester jouable sans les écrans.

## Interface

Direction artistique « Magie et mécanique » (remplace « Copper Patina ») : fond d'encre très sombre légèrement bleuté, verre fumé, filets cuivrés fins, lumière chaude. Couleur signature par classe : Gardien `#F2B544`, Mage `#6FA8FF`, Ingénieur `#5CF2B0`, Chasseur `#FF7A6B` ; danger `#FF5A4E`, soin `#7CFF9B`. Animations d'interface de 150 à 250 ms avec courbes d'atténuation, rien de clignotant. Police de Minecraft. Lisible aux échelles 1 à 4 sur 1920 × 1080. Touches reconfigurables : `J` hub, `R` et `G` compétences, `V` ordre au familier (accroupi : rappel). Textes en français et en anglais.

Ce qui existe (code client sous `com.arcadia.dungeon.client`, jamais chargé sur serveur dédié) :
- Composants maison : panneau verre fumé, bouton animé, onglets, jauges, cartes, infobulles, transitions.
- Hub plein écran à onglets : Personnage, Équipement, Talents, Classes, Donjons (liste, seed, créer/rejoindre, lobby avec « prêt » et lancement), Options (réglages FX).
- HUD de combat : portrait, vie et énergie, 2 compétences avec recharge circulaire, vies du groupe, chrono, membres. Écran de résultat animé.
- Moteur d'effets `client.fx` : payload `skill_fx` (serveur → joueurs proches), timelines en trois temps (anticipation, impact, rémanence : `SkillTimelines`, `BossTimelines`). Un seul lot additif par image, dessiné en fin de rendu du niveau avec le shader core `arcadia_dungeon:fx` : atlas 1024 px sans rejet alpha à cœur blanc, et motifs procéduraux animés (flammes arcaniques, arcs électriques, bulles à fresnel, cercles tracés progressivement par classe, ondes déchirées, faisceaux) ; repli sur le shader vanilla et l'atlas s'il ne compile pas. Primitives : rubans continus à dégradé, colonnes, éclairs ramifiés à graine fixe, cercles orientés ; 2048 particules maison plafonnées (étincelles étirées qui rebondissent, braises, éclats, runes, hexagones) et débris de blocs vanilla. Post-effets optionnels (`shaders/post/fx.json`) : bloom des effets, distorsion d'onde, impact frames 2-3 images réservées au lanceur, désaturation ; ne tournent que pendant un effet, préchauffés à l'entrée en donjon, éteints si la chaîne ne compile pas. Caméra : trauma², secousse directionnelle à ressort, FOV resserré puis élargi, ralenti visuel à la mort du boss. Sons vanilla superposés par paliers. Signature : Gardien or et lumière sacrée, Mage arcane runique, Ingénieur électrique et hexagonal ; effets lancés depuis la pointe de l'objet tenu. Moments des passifs (coup encaissé, énergie pleine, compétence rechargée) et aura du boss en phase 2. Effets vidés au changement de niveau. Les compétences n'envoient plus de particules vanilla. Atlas généré par `tools/fx/generate_fx_atlas.py`. Notice MIT (God Wand) : `THIRD_PARTY.md`.
- Boss : apparition, alerte de proximité au sol, phase 2, mort, barre de boss DA, caméra d'intro de 3 s (Échap la passe, désactivable) ; le serveur laisse le boss sans IA pendant ces 3 s.
- Options client : intensité du tremblement (0 à 1), flashs réduits, post-effets on/off, intro de boss on/off.
- Protocole réseau en version 7 (lieu central et marchand). Jauge de charge du bâton autour du viseur (anneau qui se remplit, quatre crans, couleur chaude et un éclat à la charge pleine ; première personne seulement). Textes du HUD gardés tant que leurs valeurs ne changent pas (aucune allocation par image au repos). Jamais vu en jeu.
- Animations du joueur (`client.anim`, poses en images clés de `core.fx.PoseClips` avec courbes anticipation, frappe, retour) : appliquées en fin de `HumanoidModel.setupAnim` (seul mixin du mod, client, `arcadia_dungeon.mixins.json`) et à l'objet en 1re personne (`RenderHandEvent`). Marteau : frappe horizontale, revers, coup écrasant à deux mains (onde et étincelles dorées) ; clé : deux tours de clé puis estoc (arcs verts) ; garde nette du rempart levé ; poses des six compétences et du missile. Le serveur compte l'enchaînement (coups pleins, fenêtre de la classe) et ajoute le bonus du dernier coup ; dégâts vanilla sinon. Chaque coup part aux joueurs proches par `skill_fx` (au plus tous les 3 ticks) ; le joueur local prédit sa pose.
- Bâton du Mage : clic droit = missile arcanique, lâché au relâchement, trait tické côté serveur (1,6 bloc/tick), en partie et pour le Mage seulement (refus affiché sinon), énergie et recharge de la classe ; dessiné depuis la pointe du cristal. Tir chargé : clic droit maintenu au moins `SkillTimelines.MISSILE_CHARGE` (20 ticks) compté par le serveur (utilisation d'objet vanilla, aucun message ajouté) ; dégâts × `charge_multiplier`, coût `charge_cost` (refus sans repli si l'énergie manque), éclat qui touche les mobs de la partie à `charge_radius` blocs de l'impact ; effet `arcadia_dungeon:charged_missile` (trait épais doublé d'un éclair, runes, dôme et onde au sol). Pendant la charge, pose à deux mains bâton pointé et, pour les autres joueurs (ou à la troisième personne), éclats aspirés, anneaux qui se resserrent puis cercle runique fixe à la pointe (`client.fx.StaffChargeFx`), tintement à la charge pleine. Captures `-Pselftest=staff`.
- Armes de classe (paquet `item`, onglet créatif du mod, sans recette, pile de 1, incassables, nom à la couleur de la classe) : Gardien `guardian_hammer` en main et `guardian_bulwark` en main secondaire (bloque comme un bouclier, pose propre quand il bloque), Mage `mage_staff` (bâton à cristal), Ingénieur `engineer_wrench` (clé à engrenage et cellule lumineuse), Chasseur `hunter_bow` (arc composite à poulies, se tend en trois poses et tire au relâchement comme le bâton). Elles remplacent les armes vanilla des kits (l'arbalète et les flèches de l'Ingénieur sont retirées) ; les compétences restent sur `R` et `G`. Modèles 3D Blockbench (sources dans `art/blockbench/`) et textures 32 × 32 générés par `tools/models/generate_item_models.py` : encre, cuivre, laiton, acier, accent et lueur de la classe (cubes sans ombrage). Rendu jamais vu en jeu.
- Tourelle de l'Ingénieur : entité `arcadia_dungeon:turret` (non vivante, invulnérable, sans collision, jamais sauvegardée ni invocable, retirée en fin de durée, de partie et au rechargement) à la place du porte-armure ; modèle Blockbench « Modded Entity » (`art/blockbench/engineer_turret.bbmodel`), géométrie Java `client.entity.TurretGeometry` et texture 64 × 64 générées par `tools/models/generate_turret_model.py` ; déploiement 0,5 s, tête qui suit la cible (visée en données d'entité), recul et éclat de bouche au tir, bobines et cristal qui pulsent, repli 0,5 s puis désintégration en étincelles vertes ; l'éclair part de la bouche du canon. Rendu jamais vu en jeu.
- Familier du Chasseur : entité vivante `arcadia_dungeon:familiar` (jamais sauvegardée ni invocable, sans butin, insensible aux joueurs) menée par le serveur (`skill.Familiars`) ; modèle « Modded Entity » `art/blockbench/hunter_familiar.bbmodel`, géométrie `client.entity.FamiliarGeometry` et texture générées par `tools/models/generate_familiar_model.py` ; trot, souffle, queue, engrenage, morsure, bond, rappel et chute animés en code (`FamiliarModel`), lueurs corail en passe émissive. Détail : [CHASSEUR.md](CHASSEUR.md). Vu en captures, pas encore joué.
- Ennemis du sanctuaire (paquet `entity.enemy`, rendu `client.entity.enemy`, effets `client.fx.EnemyFx`) : soldat, arbalétrier, arcaniste, colosse et boss Gardien des rouages, attaques annoncées au sol puis frappées, zones et traits portés par des entités sans sauvegarde (aucun message réseau ajouté), phase 2 du boss qui embrase l'arène. Détail : [ENNEMIS.md](ENNEMIS.md). Vu en captures seulement, jamais joué.

- Butin et équipement de donjon (paquets `gear`, `core.gear`, écran `client.hub.EquipmentPage`, fiches `client.gear`, effet `client.fx.LootFx`) : pièces tirées par seed, salée par un compteur de tirages par joueur (ennemis hors renforts invoqués, coffres, boss) selon des tables JSON, cinq raretés aux couleurs de la DA, statistiques et effet spécial dès rare, gardées dans un profil d'équipement à part de l'inventaire, appliquées en donjon seulement ; onglet Équipement du hub, butin à l'écran de résultat, colonne de lumière à la trouvaille. Détail : [BUTIN.md](BUTIN.md). Vu en captures seulement, jamais joué.

- Talents (paquets `talent`, `core.talent`, écran `client.hub.TalentsPage`, effets `client.fx.TalentSkillFx`) : arbre par classe en JSON (12 nœuds), un point par niveau (niveau maximal 20), achat vérifié par le serveur, réinitialisation, deux emplacements actifs parmi les compétences de la classe et la compétence débloquée (Fracture, Chute d'astre, Surcadençage). Détail : [TALENTS.md](TALENTS.md). Vu en captures seulement, jamais joué.

- Lieu central (paquets `sanctuary`, `economy`, `core.economy`, `core.sanctuary`, écran `client.shop.MerchantScreen`, rendu `client.entity.npc`, effets `client.fx.SanctuaryFx`) : salle générée par `tools/sanctuary/generate_sanctuary.py`, posée par `sanctuary place`, trois personnages du mod (maître des donjons : onglet Donjons ; maître des classes : onglet Classes ; marchand : achat et vente de pièces), rouages gagnés en partie, retour au lieu central en fin de partie. Détail : [LIEU-CENTRAL.md](LIEU-CENTRAL.md). Vu en captures seulement, jamais joué.

- Dialogues (paquets `dialogue`, `core.dialogue`, `client.dialogue`) : clic sur un personnage du lieu central = dialogue JRPG (boîte laiton et cristal, portrait animé à 4 expressions, nom en cartouche, texte lettre par lettre avec une voix de baragouin par personnage (syllabes, plus aiguë sur « ! », plus grave sur « ... », option pour couper), 2 à 4 choix au clavier et à la souris) dont les choix ouvrent les écrans ; arbres en JSON (`dungeon_dialogue`), conditions et actions jugées par le serveur ; « aller droit au but » pour les habitués ; scène d'intro du Gardien des rouages pendant la caméra d'intro. Protocole réseau en version 12 depuis les voix. Détail : [DIALOGUES.md](DIALOGUES.md). Vu en captures seulement, jamais joué.

- Quêtes (paquets `quest`, `core.quest`, `client.quest`, onglet `QuestsPage`) : trois quêtes du jour par joueur tirées chaque jour réel à heure fixe (réglages serveur), acceptées auprès du maître des donjons, plus des quêtes permanentes données par les personnages ; objectifs ennemis d'un type, donjon fini (sans tomber, en moins de X minutes, à plusieurs), butin d'une rareté, compétences lancées ; récompenses rouages, expérience, objets, titre ; suivi serveur gardé avec le monde, notification et onglet Quêtes du hub. Protocole réseau en version 9. Détail : [QUETES.md](QUETES.md). Vu en captures seulement, jamais joué.
- Administration (paquets `admin`, `core.admin`, onglet `AdminPage` réservé aux opérateurs, commande `admin`) : quêtes créées, modifiées, supprimées sans JSON (objectif, cible, nombre, récompenses, quotidienne ou non, poids), heure de renouvellement et nombre de quêtes du jour, renouvellement forcé, journal d'un joueur vu ou oublié, répliques des personnages réécrites ; gardé dans `serverconfig/arcadia_dungeon-admin.json` du monde, prioritaire sur le datapack, appliqué sans rechargement ; validation serveur stricte et fréquence limitée. Protocole réseau en version 10. Détail : [ADMINISTRATION.md](ADMINISTRATION.md). Vu en captures seulement.

Hors MVP : éditeur de salles dans ArcadiaBuild (dépendance facultative), voir [EDITEUR.md](EDITEUR.md).

## Pièges

Marqueur `trap` : dix pièges magie et mécanique pilotés par données (type, déclencheur, télégraphe minimal,
recharge, coup unique, liens, désarmement), dégâts serveur plafonnés, essai depuis l'éditeur. Détail :
[PIEGES.md](PIEGES.md).

## Tests

- `core` : JUnit pour chaque règle.
- Serveur : GameTests, lançables par `./gradlew :neoforge:runGameTestServer`. Ce serveur ne charge pas la dimension des donjons : les services doivent recevoir le niveau à utiliser, pour que les tests passent par le monde de test.
- Chaque règle de fiabilité et chaque cas de restauration d'inventaire a un test.
- Un test joue une partie complète, de la création du lobby au résultat.
- Parties à plusieurs (`MultiplayerGameTests`, 2 à 4 FakePlayer) : lobby (plein, double jonction, hôte, prêts, départ et déconnexion en lobby), kit de chaque classe, vies partagées (morts par l'événement NeoForge), récompenses, butin et rouages par joueur, départ et déconnexions en partie, spectateur ramené dans son instance.
- Chasseur (`HunterGameTests`, 8 tests) : familier posé, qui suit, mord la cible du maître, obéit (attaque, rappel, payload validé et limité), revient après sa chute, retiré en fin de partie et à la déconnexion ; pluie, bond, flèche de l'arc, marque et talents du familier.
- Découpe : aucune classe au-delà de 500 lignes (`RunManager` / `RunApplier`, `CombatTracker` / `CombatBoss`, `EditorService` / `EditorMarkers` / `EditorSave`, `FxDraw` / `FxDrawShapes`, `BossFxHandlers` / `BossBar`, tests et scénarios découpés de même).

## Fini quand

`./gradlew build :neoforge:runGameTestServer` passe, puis un joueur réel fait la boucle complète dans le client sans commande d'opérateur.
