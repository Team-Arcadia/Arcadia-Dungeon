# Chasseur

Ajouté le 29/11/2026. Quatrième classe (`dungeon_class/hunter.json`, couleur `#FF7A6B`) : tir à distance avec un arc et une bête d'horlogerie qui chasse avec lui.

## Classe

- **Arc** `hunter_bow` (attaque de base `missile`) : la flèche part au relâchement du clic droit ; tendu au moins 1 s (`SkillTimelines.MISSILE_CHARGE`), c'est un tir chargé (dégâts × 2,2, 16 d'énergie, éclat de 1,5 bloc). Mêmes règles serveur que le bâton du Mage (`StaffItem`, `Missiles`) ; l'effet est choisi par l'objet tenu (`hunter_arrow`, `charged_arrow`). Pose d'arc vanilla et modèle qui se tend (`pull`, `pulling`, trois poses), jauge du viseur corail (`StaffChargeFx`).
- **Pluie de flèches** (`volley`, R) : au point visé ramené au sol, dégâts et ralentissement dans le rayon.
- **Bond** (`pounce`, G) : le familier saute sur le mob visé (à défaut sa cible), le mord (dégâts de la compétence × bonus de dégâts du familier) et l'entrave ; refusé sans familier présent (`NO_FAMILIAR`) ou sans cible (`NO_TARGET`), rien n'est dépensé.
- **Marque du chasseur** (`mark`, débloquée par talent au niveau 6) : le mob visé prend `damage_multiplier` fois plus de dégâts des joueurs (et de leurs familiers) pendant la durée, brille, et le familier le traque (`HunterMarks`).
- **Passif `familiar`** : `health`, `damage` par morsure, `respawn_seconds`.

## Familier

Entité `arcadia_dungeon:familiar` (`FamiliarEntity`, vivante, jamais sauvegardée ni invocable, sans butin ni expérience, insensible aux joueurs et aux autres familiers), sans intelligence propre : le serveur la mène depuis `skill.Familiars`, une fois par tick de partie.

- Posé à côté du maître à son entrée en donjon (après les talents et l'équipement).
- Suit son maître (à plus de 3,5 blocs), téléporté près de lui au-delà de 18 blocs ou s'il change de dimension.
- Cible : l'ordre en cours (commande, bond, marque), puis le dernier mob de la partie frappé par le maître (coup, flèche, compétence), puis le plus proche du maître dans 10 blocs et en vue ; jamais plus loin que 16 blocs du maître. Morsure à portée toutes les secondes : coup de mob du familier, le maître en cause (butin, quêtes et marque lui reviennent, le mob mordu le retient comme agresseur), sans l'équipement ni les talents du maître ; elle passe l'invulnérabilité laissée par un coup du maître et n'en laisse aucune.
- Commandes (payload `familiar_command`, une toutes les 5 ticks au plus) : `V` attaque le mob visé (24 blocs), accroupi + `V` le rappelle (il revient et ignore les ennemis 4 s).
- Tombé : son corps s'effondre, puis il revient après le délai du passif (réduit par les talents, 60 % au plus), dès que le maître est en partie et debout.
- Retiré au départ du maître (sortie, abandon, déconnexion), en fin de partie et à l'arrêt du serveur ; aucune entité ne survit à la partie.
- HUD : case à droite des compétences (empreinte, anneau de vie, voile et secondes du retour, liseré chaud au rappel). Champ `familiar` de `RunHud` (protocole en version 11).

## Talents

`dungeon_talent/hunter.json`, 12 nœuds : Œil perçant (critique), Cœur lié (vie du familier), Crocs affûtés (dégâts du familier), Remontage rapide (retour du familier), Bond sauvage (dégâts du bond), Empennage (dégâts), Averse (rayon de la pluie), Carquois vif (recharge de la pluie), Endurance de piste (énergie), Marque du chasseur (déblocage), Traque patiente (durée de la marque), Instinct de meute (dégâts du familier, niveau 12). Nouveaux effets de talent : `familiar_health`, `familiar_damage`, `familiar_respawn` (pour cent, `TalentLoadout.Familiar`).

## Rendu et sons

- Modèles générés : arc par `tools/models/generate_item_models.py` (repos et trois poses tendues), familier par `tools/models/generate_familiar_model.py` (`client.entity.FamiliarGeometry`, `art/blockbench/hunter_familiar.bbmodel`), quatrième sceau du maître des classes par `tools/models/generate_npc_models.py`.
- Animations du familier en code (`FamiliarModel`) : trot en diagonale, souffle, queue, engrenage, morsure, bond, rappel, chute sur le flanc ; lueurs corail (cœur, yeux, dos) en passe émissive.
- Effets `client.fx` : `HunterFx` (flèches, pluie de flèches et ronces d'entrave), `FamiliarFx` (bond, marque qui suit la cible, apparition, morsure, chute).
- Sons composés depuis ceux du mod (`sounds.json`, hauteur et volume) : `hunter_shot`, `hunter_volley`, `familiar_bite`, `familiar_howl`, `familiar_summon`, `familiar_down`.

## Preuves

GameTests `HunterGameTests` ; captures `./gradlew :neoforge:runSelfTest --offline -Pselftest=hunter` (`docs/images/hunter`). Vu en captures, pas encore joué.
