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
  - coffre marqué (`chest`) ouvert : table `chest`, une fois par joueur et par coffre (le coffre vanilla s'ouvre normalement) ;
  - victoire : table `boss` pour chaque joueur présent à la fin.
- Chaque pièce va aussitôt dans le sac (48 places). Sac plein : la pièce n'est pas ajoutée, le joueur est prévenu (jeter des pièces dans le hub). Le butin trouvé avant un abandon reste acquis.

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

## Réseau (version 5)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `GearAction` | demande d'état, porter, retirer, jeter, vu ; au plus tous les 4 ticks, codes vérifiés |
| S → C | `GearState` | sac, pièces portées, capacité, classe choisie, modifiable (faux en partie) |
| S → C | `RunResult` | + butin de la partie |

## Code

- `core.gear` : modèles, tirage déterministe (`GearRoller`), sac (`GearBag`), totaux plafonnés (`GearBonuses`), lecture JSON (`GearParser`) ; JUnit `GearTest`.
- `gear` : `GearStore` (données du monde), `GearService` (demandes, bonus), `LootService` (sources du butin), `GearEvents`.
- `skill.GearEffects` : dégâts, critique, vol de vie, regain ; `SkillService` : vie, vitesse, énergie et recharges.
- GameTests `GearGameTests` (8) ; auto-test `-Pselftest=gear` (5 captures).

## Non vérifié

Jamais joué : équilibrage des tables et des valeurs, sons de l'effet en jeu (auto-test muet), fiche flottante au survol (l'auto-test ne bouge pas la souris), mise en page étroite de l'onglet (échelle 4 en 1080p).
