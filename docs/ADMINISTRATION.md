# Administration des quêtes et dialogues

Ajouté le 29/11/2026. Un onglet du hub, réservé aux opérateurs, règle les quêtes et les dialogues d'un monde sans éditer de JSON. Le serveur juge tout : permission, valeurs, fréquence. Les réglages sont gardés dans la configuration du monde et passent devant le datapack.

![Liste et fiche](images/admin/admin-quetes.png)

## Accès

- **Hub** : onglet « Administration », le 8e, montré aux seuls opérateurs (permission 2). Le serveur revérifie la permission à chaque demande : un non-opérateur n'obtient rien, pas même l'état.
- **Commande** : `/arcadia_dungeon admin` ouvre le hub sur cet onglet. Triches : `/arcadia_dungeon cheat <joueur> level <1-20> [classe]`, `xp <n> [classe]`, `coins add|take|set <n>`, `talents add <n> [classe]`, `talents reset`, `gear <pièce> <rareté 0-4>`, `quests complete|reset`, `heal`, `class <classe>` (mêmes bornes et même journal ; sans limite de fréquence). Aussi : `admin quests reload` (relit le fichier du monde modifié à la main), `admin quests renew` (renouvellement forcé), `admin quests reset <joueur>` (oublie son journal).

## Sections

- **Quêtes** : liste (titre, liseré cuivre pour une quotidienne, doré pour une permanente, source : pack, monde, modifiée, retirée), fiche de la quête choisie : identifiant (`nom` seul devient `arcadia_dungeon:nom`), genre (quotidienne ou permanente), poids dans le tirage, objectif (ennemis, donjon, butin, compétences), cible ou rareté, nombre, options du donjon (sans tomber, minutes, joueurs), rouages, expérience, objets (`minecraft:bread*4, minecraft:apple`), titre gagné, titre et description (clé de traduction ou texte libre ; `%s` : nombre visé), aperçu. Boutons Enregistrer, Supprimer (second clic pour confirmer) et Rendre le datapack. Sous la liste : heure de renouvellement, nombre de quêtes du jour, Forcer le renouvellement (second clic).
- **Joueurs** : joueurs en ligne puis journaux gardés ; journal du joueur choisi (quêtes du jour et permanentes, état, avancée) ; Réinitialiser la progression (second clic) oublie quêtes et titres.
- **Triche** (ajoutée le 30/11/2026) : joueur visé à gauche (« Moi » par défaut, puis les autres joueurs ; seuls ceux en ligne sont acceptés), triches à droite, appliquées tout de suite sans rien écrire dans la configuration du monde :
  - **Classe** : classe visée par les lignes suivantes (son niveau sur le bouton) ; « Rendre active » la choisit sans autre restriction que celles d'un salon de partie.
  - **Niveau** : fixer le niveau (1 à 20, expérience mise au seuil) ou ajouter de l'expérience (1 à 15 700, plafonnée), pour la classe visée.
  - **Rouages** : ajouter, retirer (jamais sous 0) ou fixer (0 à 1 000 000).
  - **Talents** : ajouter des points en plus des niveaux (100 au plus par classe, gardés avec les talents) ; « Réinitialiser l'arbre » (second clic) rend tous les points et retire ceux donnés en plus.
  - **Équipement** : modèle de pièce (clic : le suivant), rareté (C, P, R, É, L), « Donner » : une pièce au niveau de la classe visée, statistiques tirées, dans le sac (refus si plein).
  - **Quêtes** : « Tout mener au but » (quêtes du jour acceptées, toutes les quêtes non réclamées au but, à réclamer comme d'habitude) ; « Oublier le journal » (second clic).
  - **Soin** : vie et faim pleines, feu éteint, énergie pleine et compétences rechargées en donjon.
  - Chaque triche est journalisée dans le log du serveur : `admin event=cheat kind=<n> by=<opérateur> target=<joueur> (<uuid>) detail=...` ; un refus : `admin event=cheat_refused`.
- **Ennemis** (ajoutée le 01/12/2026) : ennemis du mod à gauche (source : pack, monde, écarté) ; fiche à droite : PV, dégâts, armure, vitesse, recul, portée de suivi, XP lâchée à la mort, chance de butin (0 à 1), aperçu du modèle qui tourne, puis une ligne par attaque : active ou non (✔/✖), alerte (anticipation), reprise, recharge (ticks), portée, rayon, dégâts (multiplicateur). « Faire apparaître » pose l'ennemi à 4 blocs devant soi, avec les réglages enregistrés, pour l'essayer (4 au plus par opérateur, refusé en partie et en paisible) ; il est retiré seul au bout d'une minute, par le bouton ✖, à la déconnexion et à l'arrêt du serveur.
- **Donjons** (ajoutée le 01/12/2026) : donjons du datapack ; fiche : nom affiché (clé de traduction ou texte libre), kit (clic : le suivant), activé (désactivé : ni proposé dans le hub ni lancé), vies, joueurs min et max, durée maximale en minutes, salles min et max et profondeur du boss (vides : celles du kit), difficulté (× PV, × dégâts, × butin), boss (entité parmi les ennemis du mod, PV, dégâts, taille), XP par salle, du boss, de victoire, objets de fin (`minecraft:emerald*6, minecraft:diamond*2`).
- Ennemis et Donjons : Enregistrer, puis « Revenir à l'origine » (second clic) oublie le réglage du monde et rend la définition du datapack. Un réglage vaut pour les parties suivantes, jamais pour une partie déjà créée ou en cours.
- **Dialogues** : personnage (flèches) et ses nœuds ; répliques du nœud, la choisie se réécrit dans le champ du bas, ou revient à son texte d'origine. Le texte réécrit vaut pour toutes les langues ; l'expression du portrait reste.
- La réponse du serveur s'affiche en haut à droite cinq secondes : enregistré, appliqué (triche, avec le joueur et la valeur), refusé avec sa raison (celle de la lecture stricte), trop rapide, limite atteinte, écriture impossible.

![Saisie refusée](images/admin/admin-refus.png)

![Section Ennemis](images/admin/config-ennemis.png)

![Ennemi d'essai](images/admin/config-ennemi-essai.png)

![Section Donjons](images/admin/config-donjons.png)

![Donjon refusé](images/admin/config-refus.png)

![Onglet Triche](images/admin/admin-triche.png)

## Règles

- **Validation** : la quête part en JSON au format de `dungeon_quest` et passe par la même lecture stricte que le datapack (champs inconnus, bornes, types), puis par les registres : entité visée existante et créature, objets existants, donjon connu, effet de compétence connu. Heure 0 à 23, quêtes du jour 1 à 6, réplique de 1 à 320 caractères sans code de couleur. Un refus ne change rien.
- **Triches** : permission revérifiée, joueur visé en ligne (UUID valide), classe et pièce connues, chaque valeur bornée (niveau 1 à 20, expérience 1 à 15 700, rouages 1 à 1 000 000 ou 0 pour fixer, points 1 à 100 au total, rareté 0 à 4, aucune valeur pour les autres) ; un refus ne change rien.
- **Fréquence** : une demande tous les 4 ticks par joueur (triches comprises) ; au-delà, réponse « trop rapide ».
- **Priorité** : surcouche sur les définitions du datapack (`DataRegistry.useOverlay`) : quêtes du monde ajoutées ou à la place de celles du pack, quêtes du pack retirées, répliques remplacées. Appliquée tout de suite et à chaque `/reload`.
- **Effet immédiat** : les joueurs en ligne reçoivent leur journal à chaque changement. Une quête retirée disparaît du journal ; le tirage du jour en cours ne change qu'au prochain renouvellement. Une modification du nombre ou du poids vaut au prochain tirage.
- **Renouvellement forcé** : la génération du tirage augmente (nouvelle graine, toujours déterministe jour × joueur × génération) ; tous les journaux gardés reçoivent de nouvelles quêtes du jour, à accepter de nouveau.
- **Limites** : 128 quêtes écrites, 128 retraits, 256 répliques.

### Ennemis et donjons

- **Validation** : la fiche part entière en JSON au format du datapack (`dungeon_enemy`, `dungeon`, 4 096 caractères au plus) et passe par la même lecture stricte (champs inconnus, types, bornes), puis par les registres : ennemi et donjon connus du datapack, mêmes attaques que l'ennemi du datapack, entités, effets et objets existants, kit connu ; un nombre de salles propre au donjon est essayé sur le kit avec trois seeds avant d'être accepté. Un refus ne change rien.
- **Bornes** : ennemi : PV 1 à 4 096, dégâts 0 à 256, armure 0 à 30, vitesse 0,05 à 1, recul 0 à 1, suivi 4 à 64, XP 0 à 1 000, chance de butin 0 à 1 ; attaque : alerte 6 à 400 ticks, reprise 0 à 400 (au moins 26 pour l'enchaînement, 14 pour l'onde et la saisie, 16 pour le bond et la croix), recharge 0 à 400, portée 0,5 à 48, rayon 0,25 à 16, dégâts 0 à 16. Donjon : joueurs 1 à 4, vies 1 à 99, difficulté 0,1 à 10, salles 3 à 60 et profondeur du boss 2 à salles max − 1, boss PV 1 à 1 024, taille 0,0625 à 16, objets 1 à 99.
- **Parties suivantes** : un donjon est lu à la création de la partie ; les ennemis d'une partie lisent les réglages figés au début de son combat (`EnemyBook`). Un ennemi hors partie (essai, œuf) lit les réglages en vigueur.
- **Difficulté** : × PV et × dégâts multiplient vie et dégâts des ennemis et du boss (en plus des parts par joueur et par profondeur) ; × butin multiplie l'XP et les objets de fin, et le nombre de tirages de butin d'un ennemi vaincu (avec sa chance de butin ; partie décimale : chance d'un tirage de plus, tirée selon la seed).
- **Journal** : `admin event=enemy_save|enemy_restore|dungeon_save|dungeon_restore|enemy_test by=<opérateur> target=<id>` ; un non-opérateur : `admin event=content_denied`.

## Fichier

`serverconfig/arcadia_dungeon-admin.json` du monde, réécrit à chaque changement (fichier temporaire puis remplacement), relu au démarrage du serveur et par `admin quests reload`. Une quête fausse y est écartée avec sa raison dans le journal (y compris une quête lisible refusée par le serveur, donjon ou cible inconnus) : elle n'est pas appliquée mais reste dans le fichier, telle quelle, à chaque réécriture ; la réécrire ou la supprimer depuis le menu l'efface. Un fichier illisible est ignoré (réglages vides) et d'abord copié à côté (`arcadia_dungeon-admin.json.illisible-<date>`, signalé dans le journal) : la modification suivante, qui réécrit le fichier, ne perd rien.

```json
{ "schema_version": 1,
  "settings": { "reset_hour": 6, "daily_count": 3, "generation": 0 },
  "quests": { "arcadia_dungeon:ma_quete": { "schema_version": 1, "kind": "permanent", "title": "...", "...": "..." } },
  "removed": [ "arcadia_dungeon:hunt_soldiers" ],
  "lines": [ { "tree": "arcadia_dungeon:merchant", "node": "hello", "line": 0, "text": "Bienvenue !" } ] }
```

`reset_hour` et `daily_count` absents : valeurs du fichier `arcadia_dungeon-server.toml`.

Ennemis et donjons : `serverconfig/arcadia_dungeon-content.json` du monde, mêmes règles (écriture par fichier temporaire, relu au démarrage, élément faux écarté avec sa raison mais gardé tel quel, fichier illisible copié à côté). 64 ennemis et 64 donjons réglés au plus.

```json
{ "schema_version": 1,
  "enemies": { "arcadia_dungeon:sanctum_soldier": { "schema_version": 1, "health": 40, "xp": 5, "...": "..." } },
  "dungeons": { "arcadia_dungeon:sanctum": { "schema_version": 1, "difficulty": { "health": 1.5, "damage": 1, "loot": 2 }, "...": "..." } } }
```

## Réseau (version 13)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `AdminAction` | état, écrire / supprimer / rendre une quête (JSON de 2 048 caractères au plus), heure, nombre, renouvellement, voir / oublier un journal, voir un nœud, réécrire une réplique, relire ; bornes au décodage |
| C → S | `CheatAction` | triche : genre, joueur visé (vide : soi), classe, pièce, valeur ; textes de 128 caractères au plus |
| S → C | `AdminState` | réponse (dont « appliqué ») et raison, réglages, quêtes (160 au plus, JSON et source), joueurs, journal regardé, répliques du nœud regardé, joueur visé par la triche (classe, niveau, expérience, rouages, points en plus, niveaux par classe, modèles de pièces) ; aux seuls opérateurs |

Version 16 (01/12/2026) :

| Sens | Message | Contenu |
|---|---|---|
| C → S | `ContentAction` | état, régler / rendre un ennemi ou un donjon (JSON de 4 096 caractères au plus), poser / retirer les ennemis d'essai ; bornes au décodage |
| S → C | `ContentState` | réponse et raison, ennemis et donjons en vigueur (JSON et source : pack, monde, écarté ; 64 au plus), kits, boss possibles, ennemis d'essai vivants (8 au plus) ; aux seuls opérateurs |

`TalentState` accepte désormais jusqu'à 120 points disponibles (niveaux et points donnés en plus).

## Code

- `core.admin.WorldOverrides` : réglages du monde, lecture stricte et écriture ; `core.quest.QuestWriter` : quête vers JSON (relue à l'identique). JUnit `WorldOverridesTest`.
- `admin` : `AdminService` (permission, fréquence, actions, écriture puis application), `CheatService` (triches, bornes, journal, états renvoyés au joueur visé), `AdminStore` (fichier, surcouches des quêtes et des dialogues), `AdminStates` (état pour un opérateur). `command.AdminCommand`.
- `client.hub` : `AdminPage` (onglet, sections, réponse), `AdminQuestsView`, `AdminQuestDraft`, `AdminPlayersView`, `AdminDialoguesView`, `AdminCheatView`, `AdminList`, `AdminView`.
- Cœur : `PlayerProgress.withXp`, `QuestLog.finishAll`, `GearRoller.forge`, `Talents` (surcharges avec points en plus) ; `TalentStore.bonus`.
- Ennemis et donjons : `core.admin.ContentOverrides` (fichier), `core.enemy.EnemyWriter`, `core.dungeon.DungeonWriter`, `Difficulty`, `RoomLimits` (JUnit `ContentOverridesTest`) ; `admin.ContentService`, `ContentStore`, `ContentStates`, `TestEnemies` ; `entity.enemy.EnemyBook` (réglages figés par partie, ennemis d'essai) ; `client.hub.AdminEnemiesView`, `AdminDungeonsView`, `AdminContentView`, `AdminContentDraft`, `EntityPreview`.
- GameTests `ConfiguratorGameTests` (7, espace `-Pgametests=configurator` : non-opérateur refusé, réglage appliqué aux parties suivantes et gardé, retour à l'origine et donjon désactivé, bornes et minimums de sécurité refusés, attaque désactivée jamais lancée, ennemi d'essai posé puis retiré, paquets) ; auto-test `-Pselftest=configurator` (captures `config-*`).
- GameTests `AdminGameTests` (8) et `CheatGameTests` (8 : non-opérateur refusé, chaque triche appliquée, autre joueur visé, hors bornes refusés, fréquence, paquets) ; auto-test `-Pselftest=admin` (captures `admin-*`, dont `admin-triche`).

![Réplique réécrite](images/admin/admin-dialogues.png)

## Non vérifié

Ennemis et donjons : jamais joués ; clics et saisie réels dans les fiches, nom libre d'un donjon vu dans le hub et la barre du boss, partie lancée avec un nombre de salles réglé, ennemi d'essai sur un serveur dédié, fiche à 7 attaques (régent) sur un écran étroit.


Jamais joué : clics réels et saisie au clavier dans les champs, onglet sur un vrai serveur dédié avec un opérateur distant, défilement avec beaucoup de quêtes, écran étroit (fiche à deux colonnes pensée pour 640 × 360 en échelle 2), plusieurs opérateurs qui écrivent en même temps (le dernier gagne). Triche : recharge des compétences en donjon (pas de partie dans les GameTests de triche), commandes `cheat` non lancées, clics réels de l'onglet.
