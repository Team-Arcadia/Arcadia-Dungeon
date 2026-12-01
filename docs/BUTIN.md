# Butin et équipement de donjon

Ajouté le 29/11/2026. Butin façon JRPG : des pièces d'équipement du mod, tirées par seed, qui ne servent qu'en donjon.

![Équipement](images/gear/equipement.png)

## Règles

- **Équipement à part** : les pièces vivent dans le profil d'équipement du joueur (`GearStore`, données du monde), jamais dans l'inventaire vanilla. L'isolation d'inventaire n'y touche pas : une déconnexion, un crash ou une restauration ratée ne font rien perdre.
- **Quatre emplacements** : arme, armure, talisman, anneau. L'arme de classe est liée à la classe de qui la trouve et ne sert qu'à elle (marteau, bâton, clé).
- **Raretés** (couleurs de la DA) : commune (parchemin), peu commune (vert de patine), rare (bleu arcane), épique (violet), légendaire (or forgé). Une statistique de plus par rang (1, 2, 2, 3, 4) ; un effet spécial à partir de rare.
- **Statistiques** (entières) : dégâts (%), points de vie, énergie, recharge réduite (%), coup critique (%, dégâts x1,5). Valeur tirée entre 70 et 100 % du maximum, qui croît de 12 % par niveau d'objet et selon la rareté (x1 à x2,4). Totaux portés plafonnés (100 %, 40, 60, 35 %, 40 %).
- **Effets spéciaux** : vol de vie (part des dégâts infligés rendue), regain (énergie à chaque ennemi vaincu), célérité (vitesse). Valeur fixée par la rareté, total plafonné.
- **Niveau d'objet** : niveau de la classe + bonus de la table (1 à 20).
- **En donjon seulement** : bonus pris à l'entrée (`SkillService`), retirés à la sortie avec les autres modificateurs du mod. L'équipement ne change pas pendant une partie (serveur et écran).
- **Butin personnel** : chaque joueur entré tire le sien, graine = seed de la partie + numéro de tirage du joueur + source + numéro + joueur (`GearRoller.seed`).
  - **Numéro de tirage** : compteur par joueur (`GearStore`, sauvegardé), pris au premier butin d'une partie puis avancé. Rejouer la même seed (même après un abandon) ne redonne donc pas les mêmes pièces : pas de butin connu d'avance à rejouer pour le revendre. Au premier tirage (0), la graine est celle de la seed seule.
  - ennemi de la partie vaincu par un joueur (le boss et les renforts qu'il invoque exceptés, marqués `arcadia_dungeon_lootless` : il en rappelle tant que le combat dure) : table `enemy` pour chaque joueur entré, numéro = rang de l'ennemi vaincu ;
  - coffre de donjon marqué (`chest`) ouvert : table `chest`, une fois par joueur et par coffre ; les pièces restent au coffre jusqu'à ce que le joueur les prenne (écran de butin, plus bas) ;
  - victoire : table `boss` pour chaque joueur présent à la fin.
- Chaque pièce (sauf celles d'un coffre, prises à la main) va aussitôt dans le sac (48 places). Sac plein : la pièce n'est pas ajoutée, le joueur est prévenu (jeter des pièces dans le hub). Le butin trouvé avant un abandon reste acquis.

## Données

`data/<ns>/dungeon_gear/<id>.json` : modèle de pièce.

```json
{ "schema_version": 1, "slot": "weapon", "name": "arcadia_dungeon.gear.class_weapon", "bound": "class",
  "stats": ["damage", "crit", "cooldown", "energy", "health"] }
```

`slot` : `weapon`, `armor`, `charm`, `ring`. La première statistique est toujours tirée. `bound: "class"` (facultatif) : nom suivi de `.<classe>`.

`data/<ns>/dungeon_loot/<donjon>.json` : butin d'un donjon, même identifiant que le donjon ; chaque source est facultative.

```json
{ "schema_version": 1, "sources": {
    "enemy": { "chance": 0.14, "rolls": 1, "item_level_bonus": 0,
               "rarity": { "common": 58, "uncommon": 28, "rare": 10, "epic": 3.5, "legendary": 0.5 },
               "entries": [ { "gear": "arcadia_dungeon:copper_coat", "weight": 3 } ] },
    "chest": { ... }, "boss": { ... } } }
```

Livré : `class_weapon`, `copper_coat`, `cog_talisman`, `focus_ring` ; tables `sanctum` et `test`. Une pièce inconnue d'une table est écartée au tirage.

## Interface

- Hub, onglet **Équipement** (touche 2) : pièces portées et bonus qu'elles donneront en donjon pour la classe choisie, sac en grille (nouvelles pièces d'abord, puis par rareté), fiche de la pièce choisie comparée à la pièce portée (écart par statistique ▲/▼), Porter/Retirer, Jeter (confirmation, refusé pour une pièce portée). Survol : fiche flottante. Maj+clic ou second clic : porter/retirer.
- Écran de résultat : le butin de la partie, pièce par pièce, avec une note par rareté ; fiche comparée au survol.
- En donjon : message de butin dans la barre d'action, et effet `arcadia_dungeon:loot` (`client.fx.LootFx`) vu seulement par qui trouve : onde, étincelles, cercle par rang, colonne de lumière à la couleur de la rareté, braises (rare+), rayons et éclat (légendaire).
- Icônes : arme de la classe, et `gear_coat`, `gear_talisman`, `gear_ring` (objets d'affichage, jamais donnés) générés par `tools/models/generate_gear_icons.py`.

![Comparaison](images/gear/comparaison.png) ![Résultat](images/gear/resultat.png)

![Colonnes de butin](images/gear/butin.png)

## Coffres de donjon

Ajouté le 01/12/2026, bloc du mod le même jour. Les coffres marqués (`chest`) sont un vrai bloc du mod, `arcadia_dungeon:dungeon_chest`, avec son écran de butin ; le coffre vanilla ne sert plus au butin.

- **Bloc** (`block.DungeonChestBlock`, `DungeonChestBlockEntity`) : orientation et allure dans l'état du bloc (`facing`, `style` 0 à 4), qui l'a ouvert gardé dans le bloc (état ouvert par joueur). Incassable en survie (dureté -1, résistance aux explosions maximale, immobile), sans objet ni butin vanilla (aucun doublon du coffre vanilla), boîte de visée d'un bloc plein (les grands modèles débordent), collision de 14 pixels. Rendu par son propre `BlockEntityRenderer` (`client.chest.DungeonChestBlockRenderer`, mêmes modèles cuits que plus bas).
- **Pose** : au début de la partie, le marqueur `chest` remplace ce qui est à sa place (coffre vanilla d'un ancien kit ou de la structure, vidé d'abord, ou rien) par ce bloc, orienté comme le coffre remplacé ou comme le marqueur ; l'allure est écrite ensuite (`marker.ChestReveal`). Un coffre vanilla encore marqué dans une instance déjà posée est converti au premier clic (aucun écran vanilla). Les coffres vanilla non marqués de la dimension des donjons gardent le modèle commun (rendu du coffre vanilla remplacé, gardé pour la compatibilité).
- **Cinq allures** (`core.gear.ChestStyle`), purement visuelles : commun (bois et fer), rare (bois, laiton, cuivre, cristal bleu), épique (acier sombre à runes, cristaux violets), légendaire (or massif, engrenages de flanc, couronne et cristal), boss (plus grand, engrenage arrière, trois cristaux). Paramètre `style` du marqueur (`auto` par défaut) ; en `auto`, tirage selon la seed de la partie et la position, plus beau dans les salles profondes, boss dans la salle du boss.
- **La rareté des pièces ne change pas** : elle reste tirée à l'ouverture, par joueur (règles plus haut). L'allure ne la prédit pas ; la lueur d'un coffre fermé reste donc neutre (blanc chaud qui pulse, poussière de lumière). L'effet de trouvaille (`LootFx`) montre toujours la vraie rareté à qui trouve.
- **Ouverture** (serveur, `gear.ChestLootService`) : clic droit d'un joueur entré, partie active, à portée de clic (portée du joueur + 1,5). Première ouverture par ce joueur : selon la table de butin du coffre (plus bas ; par défaut, le comportement d'avant les tables), son équipement est tiré (source `chest` du donjon), ses objets vanilla aussi (table vanilla du marqueur, graine seed + position + joueur, ou copie de sa liste : chacun les siens), puis les entrées de la table ; rouages (table par défaut : 3 à 7 commun, 6 à 11 rare, 10 à 17 épique, 16 à 26 légendaire, 24 à 38 boss) et expérience de classe (6, 10, 16, 24, 36) crédités aussitôt. L'animation est envoyée à lui seul (`ChestReveal`, message `skill_fx` `arcadia_dungeon:dungeon_chest` : phase = allure, + 8 si ouvert pour lui) : chacun voit le coffre ouvert seulement s'il l'a ouvert. À l'entrée, chaque joueur reçoit l'allure et son propre état de tous les coffres.
- **Écran de butin** (`client.chest.ChestLootScreen`) : l'animation complète se joue d'abord en vue libre, sans écran, la caméra se rapproche un peu (champ de vision resserré de 12 %, réglé par l'option vanilla des effets de champ de vision), puis l'écran s'ouvre (1,7 à 2,5 s selon l'allure). Cadre de laiton à rivets, cristaux à la couleur du coffre, engrenages qui font un cran par seconde. Les objets apparaissent un par un (0,38 s) : halo et anneau, rayons dès rare, étincelles dès épique, bannière « Épique ! » ou « Légendaire ! » qui claque (secousse pour le légendaire), sons `loot_rare`, `loot_legendary`, tic. Fiche de l'objet survolé ou choisi : pièce comparée à celle portée au même emplacement (écart par statistique), ou pile vanilla (infobulle, « Objet de partie »). Rouages et expérience défilent ensuite. Boutons Prendre, Tout prendre, Fermer. Clavier : flèches, Entrée ou Espace (prendre ; la première pression fait tout apparaître), Maj+Entrée ou A (tout prendre), Échap ou E (fermer). Souris : clic choisit, second clic ou Maj+clic prend. Ne met pas le jeu en pause. Coffre rouvert : écran tout de suite, objets restants seulement.
- **Prise** (serveur seul juge) : demandes `ChestLootAction` limitées à une tous les 2 ticks, partie active, joueur entré, même niveau, à portée (sinon « Trop loin »), objet désigné par son numéro. L'objet est retiré du coffre avant d'être rangé : une seule prise par objet, quel que soit le nombre de clics ; chaque joueur a ses objets, l'un ne touche pas ceux de l'autre. Pièce : dans le sac (`LootService.store` : butin de la partie, quêtes) ; sac plein : elle reste au coffre. Pile vanilla : dans l'inventaire ; inventaire plein : le reste de la pile reste au coffre (jamais lâché au sol). Le client voit l'objet s'envoler à la réponse.
- **Butin non pris** (choix le plus sûr) : fermer l'écran laisse le reste au coffre pour ce joueur (rouvrir le coffre le montre). À la fin de la partie, à l'abandon ou à la déconnexion (le joueur quitte la partie), ses pièces d'équipement non prises vont d'office dans son sac et comptent dans le butin de l'écran de résultat ; seul un sac plein les perd (avertissement au journal). Ses objets vanilla non pris disparaissent avec l'instance, comme le reste de l'inventaire de partie.
- **Animation** (`client.chest.ChestModel`) : la serrure se déverrouille (engrenages qui s'emballent, cadran qui tourne d'un quart), les loquets sautent, le coffre tremble, le couvercle s'ouvre avec un rebond et le fond s'illumine ; le coffre reste ouvert pour qui l'a ouvert jusqu'au changement de niveau. Au repos, les engrenages font un cran par seconde.
- **Effets** (`client.chest.ChestFx`) : cercle de mécanisme et clic sur la serrure, étincelles des loquets, poussière au lever du couvercle, puis selon l'allure : halo et poussière dorée (commun) ; rayons et éclats de cristal (rare) ; colonne de lumière, anneaux qui montent, cercle au sol et runes (épique) ; explosion de lumière dorée, rayons jusqu'au ciel, gerbe d'étincelles, pièces d'or et engrenages qui volent (légendaire, boss). Le butin sort en arc (orbes qui retombent devant le coffre). Sons composés : `loot_rare`, `loot_legendary`, `coins`, `secret_door`, sons vanilla de coffre, levier, trappe et améthyste. Flashs atténués par `reducedFlashes`, tremblement réglé par l'option du tremblement.
- **Performance** : modèles cuits une fois (`DungeonChestRenderer`), aucune allocation à l'image, lueur et particules au-delà de 32 et 20 blocs coupées, rendu limité à la distance d'affichage des blocs animés, particules du moteur plafonnées et réduites avec la distance.
- **Modèles** : `python tools/models/generate_chest_models.py` (formes dans `chest_shapes.py`), sources `art/blockbench/chest_<allure>.bbmodel`, textures `textures/entity/chest/`. Créés de zéro dans la DA « Magie et mécanique ».

![Coffres fermés](images/chests/coffres-fermes.png) ![Coffre légendaire](images/chests/coffre-legendary-4-effets.png)

![Coffre épique](images/chests/coffre-epic-4-effets.png) ![Coffre de boss](images/chests/vitrine-chest_boss.png)

![Écran de butin](images/chests/butin-3-legendaire.png) ![Comparaison](images/chests/butin-4-survol-comparaison.png)

## Tables de butin des coffres

Ajouté le 01/12/2026. Ce que donne un coffre de donjon est une table nommée, réglable en jeu sans JSON (menu d'administration, section Butin : [ADMINISTRATION.md](ADMINISTRATION.md)).

- **Choix** : paramètre `loot` du marqueur `chest` (liste déroulante « Table de butin » de la fenêtre Marqueur de l'éditeur ; absent : `arcadia_dungeon:default`). Une table inconnue (retirée, mal écrite) donne la table par défaut, jamais un coffre vide ; sans table par défaut, le butin d'avant les tables (codé en dur).
- **Table par défaut** (`dungeon_chest_loot/default.json`) : reproduit exactement l'ancien butin : pièces de la source `chest` du donjon (même graine), objets vanilla du marqueur, rouages et expérience d'avant par allure, aucune entrée (compteur de tirages du joueur inchangé). Vérifié par JUnit (`ChestTableTest`) et GameTest (`defaultTableGivesTheOldLoot`).
- **Contenu d'une table** : `dungeon_gear` (pièces de la source `chest` du donjon, oui par défaut), `marker_items` (objets vanilla du marqueur, oui par défaut), `rolls` (tirages d'entrées, 0 à 8), `item_level_bonus`, `rarity` (poids des raretés des pièces des entrées), `coins` (rouages min et max par allure, 0 à 100 000), `xp` (expérience de classe par allure, 0 à 10 000), `entries` (32 au plus).
- **Entrée** : un objet (`item`, du mod ou vanilla), un modèle de pièce (`gear`) ou une pièce d'un emplacement (`slot` : `weapon`, `armor`, `charm`, `ring`, modèle tiré parmi ceux de l'emplacement) ; `weight` (0 exclu à 1 000), `count` (1 à 64 : quantité d'objets, ou nombre de pièces), `rarity` (bornes `min`/`max` des pièces, tirage selon les poids de la table restreints aux bornes), `when` : `depth` (profondeur de la salle du coffre, 0 à 64), `styles` (allures admises ; absent : toutes), `players` (joueurs de la partie, 1 à 16). Une entrée dont les conditions ne tiennent pas n'est pas tirée.
- **Tirage** : graine des entrées = graine de la pièce du coffre (seed, numéro de tirage du joueur, position, joueur) salée à part ; objets en piles pleines (27 piles au plus), objet inconnu écarté au tirage (journal).

```json
{ "schema_version": 1, "dungeon_gear": true, "marker_items": false, "rolls": { "min": 1, "max": 3 },
  "item_level_bonus": 1, "rarity": { "uncommon": 50, "rare": 35, "epic": 12, "legendary": 3 },
  "coins": { "common": { "min": 8, "max": 14 }, "...": "..." }, "xp": { "common": 10, "...": "..." },
  "entries": [ { "item": "minecraft:diamond", "weight": 1, "when": { "depth": { "min": 4, "max": 64 } } },
               { "slot": "ring", "weight": 2, "rarity": { "min": "rare", "max": "legendary" } } ] }
```

Champs tous facultatifs (valeur par défaut : celle d'avant les tables) ; lecture stricte (champ inconnu, type ou borne fausse : table refusée avec le nom du champ). Livrées : `default` et `treasure` (exemple : or, émeraudes, diamant en profondeur, anneau rare et plus, talisman des beaux coffres, arme de classe à plusieurs).

- **Priorité** : `serverconfig/arcadia_dungeon-loot.json` du monde (tables écrites et tables du pack retirées, 64 au plus chacune) passe devant le datapack (surcouche de `DataRegistry`), relu au démarrage et par Relire ; un changement vaut tout de suite pour les coffres ouverts ensuite, et après chaque `/reload`. Une table fausse du fichier est écartée (journal) mais gardée telle quelle à la réécriture ; un fichier illisible est copié à côté (`.illisible-<date>`).
- **Rétrocompatibilité** : anciens kits et anciens coffres sans `loot` : table par défaut, même butin. Le marqueur accepte désormais `loot` seul (sans `loot_table` ni `items`).

![Table](images/loot/butin-table.png) ![Entrées](images/loot/butin-entrees.png)

![Simulateur](images/loot/butin-simulateur.png)

## Réseau (version 5)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `GearAction` | demande d'état, porter, retirer, jeter, vu ; au plus tous les 4 ticks, codes vérifiés |
| S → C | `GearState` | sac, pièces portées, capacité, classe choisie, modifiable (faux en partie) |
| S → C | `RunResult` | + butin de la partie |
| S → C | `ChestLootState` | coffre, allure, première ouverture, rouages, expérience, avertissement, objets restants (40 au plus : pièce ou pile) |
| C → S | `ChestLootAction` | coffre, prendre (numéro), tout prendre, fermer ; au plus tous les 2 ticks |

Coffres de donjon : protocole en version 15. Tables de butin : version 16, 17 avec le configurateur et le Créateur (`LootAdminAction`, `LootAdminState`, voir ADMINISTRATION.md).

## Code

- `core.gear` : modèles, tirage déterministe (`GearRoller`), sac (`GearBag`), totaux plafonnés (`GearBonuses`), lecture JSON (`GearParser`) ; JUnit `GearTest`.
- `gear` : `GearStore` (données du monde), `GearService` (demandes, bonus), `LootService` (sources du butin), `GearEvents`.
- `skill.GearEffects` : dégâts, critique, vol de vie, regain ; `SkillService` : vie, vitesse, énergie et recharges.
- GameTests `GearGameTests` (8) ; auto-test `-Pselftest=gear` (5 captures).
- Coffres : `block` (bloc et données), `marker.ChestMarker` (pose, conversion, objets vanilla), `marker.ChestReveal` (allure, état ouvert par joueur), `gear.ChestLootService` (ouverture, prises, rangement d'office), `client.chest` (rendus, animation, effets, lueur, `ChestLootClient`, écran `ChestLootScreen`, `ChestLootDraw`, `LootSlot`, `LootCounters`) ; GameTests `ChestGameTests` (`-Pgametests=chests` : conversion, ouverture, prise unique, deux joueurs, déconnexion, inventaire et sac pleins, distance, ancien coffre vanilla) ; JUnit `ChestStyleTest` ; auto-test `-Pselftest=chests` (chaque allure, puis le bloc et son écran de butin) et vitrine (`dungeon_chest_block`).

- Tables de butin : `core.gear.ChestTable` (modèle), `ChestTableJson` (lecture stricte, écriture), `ChestTableRoller` (tirage, simulateur), `ChestTableOverrides` (fichier du monde) ; JUnit `ChestTableTest` ; `gear.ChestTables` (registre, surcouche, fichier), `admin.LootAdminService` ; client `client.hub.AdminLootView`, `AdminLootEntries`, `AdminLootSim`, `AdminLootDraft` ; champ de l'éditeur `integration.arcadiabuild.LootTableChoice` ; GameTests `ChestTableGameTests` (`-Pgametests=chests`) ; auto-test `-Pselftest=loot` (captures `loot-*`).

## Non vérifié

Tables de butin : jamais jouées ; champ « Table de butin » de la fenêtre Marqueur (ImGui d'ArcadiaBuild) jamais vu à l'écran ; saisie réelle au clavier et clics de l'écran Butin (l'auto-test appelle les méthodes) ; simulation faite au niveau 10 de la classe Gardien, objets du marqueur non simulés.

Jamais joué : équilibrage des tables et des valeurs, coffres de donjon et écran de butin vus seulement en captures (sons, survol à la souris, clavier, plusieurs vrais joueurs, champ de vision), sons de l'effet en jeu (auto-test muet), fiche flottante au survol (l'auto-test ne bouge pas la souris), mise en page étroite de l'onglet (échelle 4 en 1080p).
