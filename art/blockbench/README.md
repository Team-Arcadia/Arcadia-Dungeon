# Modèles Blockbench des armes de classe

Un fichier `.bbmodel` par objet, au format « Java Block/Item », texture embarquée (32 × 32) :

| Fichier | Objet | Pointe (pixels du modèle) |
|---|---|---|
| `guardian_hammer.bbmodel` | marteau du Gardien | haut du pic, (8, 20.5, 8) |
| `guardian_bulwark.bbmodel` | rempart du Gardien | centre de l'emblème, face avant, (8, 8, 9.85) |
| `mage_staff.bbmodel` | bâton de cristal du Mage | pointe du cristal, (8, 24, 8) |
| `engineer_wrench.bbmodel` | clé de l'Ingénieur | entre les mâchoires, (8, 16.5, 8) |

## Source de vérité

Les `.bbmodel`, les modèles du jeu (`neoforge/src/main/resources/assets/arcadia_dungeon/models/item/*.json`)
et les textures (`.../textures/item/*.png`) sortent tous de `tools/models/generate_item_models.py` :

```powershell
python tools/models/generate_item_models.py
```

Le script est déterministe et réécrit les trois sortes de fichiers. Une retouche faite seulement dans
Blockbench est donc perdue au prochain lancement : soit on reporte la retouche dans le script
(liste de cubes de l'objet, champ `grip`, champ `tip`), soit on décide que Blockbench devient la
source pour cet objet et on le retire de `ITEMS` dans le script.

## Ouvrir et modifier

1. Blockbench → File → Open Model → le `.bbmodel`. La texture est embarquée ; son chemin relatif
   pointe aussi vers le PNG du mod.
2. Garder les contraintes du format Java : cubes entre -16 et 32, une seule rotation par cube,
   multiples de 22,5° jusqu'à 45°.
3. Texture : 16 cases de 8 × 8 (encre, encre claire, acier, acier sombre, cuivre, cuivre clair,
   cuivre sombre, laiton, bois, cuir, verre fumé, accent, lueur, accent sombre, rune, rivet).
   Chaque face prend une case entière. Les cubes de lueur ont l'ombrage coupé (`shade`).
4. Onglet Display : poses en main, inventaire, sol, cadre. Les valeurs du script recalent la pose
   des épées et du bouclier vanilla sur le point de prise (`grip`).

## Réexporter

File → Export → Export Block/Item Model, vers
`neoforge/src/main/resources/assets/arcadia_dungeon/models/item/<objet>.json`. Remettre ensuite la
texture sous la forme `arcadia_dungeon:item/<objet>` si Blockbench a écrit un autre chemin.

Le rempart a un second modèle, `guardian_bulwark_blocking.json` (même géométrie, pose de blocage),
choisi par la propriété `blocking`. Blockbench ne connaît qu'une pose par fichier : ce modèle-là
n'existe que dans le script. Si on réexporte `guardian_bulwark.json` à la main, y remettre le bloc
`overrides` vers `arcadia_dungeon:item/guardian_bulwark_blocking`.

## Tourelle de l'Ingénieur (entité)

`engineer_turret.bbmodel` (format « Modded Entity », box UV, texture 64 × 64 embarquée) sort de
`tools/models/generate_turret_model.py`, qui écrit aussi `textures/entity/turret.png` et la géométrie Java
`client/entity/TurretGeometry.java` (fichier généré). Mêmes règles : une retouche se reporte dans le script.
Les os `*_glow`, `flash` et `crystal` sont dessinés dans la passe émissive.

`sanctum_soldier`, `sanctum_marksman`, `sanctum_arcanist`, `sanctum_colossus` et `sanctum_regent` (ennemis du
sanctuaire, texture 128 × 128 embarquée) sortent de `tools/models/generate_enemy_models.py`, qui écrit aussi
`textures/entity/sanctum_*.png` et les géométries `client/entity/enemy/*Geometry.java` (fichiers générés). Os lus par
l’animation : `root`, `body`, `head`, `arm_r`, `arm_l`, `leg_r`, `leg_l`, `weapon`… ; os lumineux en passe émissive.
