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
- **Butin** (ajouté le 01/12/2026) : tables de butin des coffres ([BUTIN.md](BUTIN.md#tables-de-butin-des-coffres)). À gauche les tables (source : pack, monde, modifiée, retirée), Nouvelle (butin d'avant les tables), Dupliquer ; à droite la table choisie en trois onglets :
  - **Table** : identifiant (`nom` seul devient `arcadia_dungeon:nom`), pièces du donjon et objets du marqueur (cases), tirages min/max, bonus de niveau, poids des raretés, rouages min/max et XP de classe par allure de coffre.
  - **Entrées** : liste (ajouter, retirer ; 32 au plus) et fiche : genre (objet, pièce, emplacement), objet cherché par son identifiant ou son nom (4 résultats avec icône, clic pour choisir) ou « En main » (objet tenu), modèle de pièce (clic : le suivant), emplacement, poids, quantité, raretés min/max (clic : la suivante), profondeur de salle et joueurs min/max, allures admises (aucune : toutes).
  - **Simulateur** : allure, profondeur, joueurs, ouvertures (1 à 500, 100 par défaut), donjon dont la source `chest` donne les pièces ; « Ouvrir 100 fois » simule le brouillon tel quel, même non enregistré : pièces par rareté (barres), objets les plus fréquents (24 au plus), rouages min/moyenne/max, XP moyenne, coffres sans objet. Rien n'est écrit ni donné.
  - Enregistrer, Supprimer (second clic ; une table du pack est retirée, la table par défaut ne se supprime pas), Rendre le datapack, Relire (fichier du monde modifié à la main). Réponse du serveur en bas à droite.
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

- **Export** (ajoutée le 01/12/2026) : à gauche, export des réglages du monde en datapack : nom du pack (lettres, chiffres, `_` et `-`, 48 au plus), espace de noms (`arcadia_dungeon` par défaut), contenu (Tout, Butin, Ennemis, Donjons, Quêtes, Donjons créés, Kits), Exporter. À droite, les exports trouvés (dossiers `datapacks/<nom>` du monde marqués comme exports, archives `arcadia_dungeon_exports/<nom>.zip` du serveur) ; « Importer comme surcouche du monde » (second clic). Réponse en bas : lancé, puis terminé avec le nombre de fichiers et ce qui a été écrit, ou la raison du refus.
- **Historique** (ajoutée le 01/12/2026) : toutes les modifications du monde, la plus récente d'abord, 12 par page (◀ ▶), filtres Genre et Auteur (clic : la valeur suivante). Ligne : date, auteur, action, élément, genre. La modification choisie montre son état avant et après (JSON résumé, « celui du datapack » quand rien n'était réglé, « retiré ») et, si elle s'annule, « Annuler cette modification » (second clic).

![Section Export](images/admin/export-datapack.png)

![Section Historique](images/admin/historique.png) ![Modification annulée](images/admin/historique-annule.png)

## Export en datapack

`/arcadia_dungeon export <nom> [tout|butin|ennemis|donjons|quêtes|créés|kits] [namespace]` (opérateurs ; `quetes`, `crees` sans accents acceptés ; par défaut `tout` et `arcadia_dungeon`), ou la section Export.

- **Écrit** : `<monde>/datapacks/<nom>/` (pack.mcmeta au `pack_format` de la version, 48 pour 1.21.1 ; `arcadia_dungeon_export.json` qui le marque comme export) et `arcadia_dungeon_exports/<nom>.zip` à la racine du serveur. Un dossier `datapacks/<nom>` qui n'est pas un export du mod n'est jamais remplacé ; un export du même nom l'est (préparé à côté puis déplacé).
- **Contenu**, au format des dossiers que le mod lit :
  - quêtes du monde : `data/<ns>/dungeon_quest/<nom>.json` ; répliques réécrites : l'arbre du datapack avec la clé `arcadia_dungeon_admin.line` et le texte en `fallback` (`dungeon_dialogue`) ;
  - tables de butin des coffres : `dungeon_chest_loot` ; ennemis : `dungeon_enemy` et génériques `dungeon_custom_enemy` (effets, actions et liaisons publiés suivent dans `dungeon_fx` quand un générique cite une action ; import : `arcadia_dungeon.enemies.edit` exigé de l'auteur connecté) ; donjons : `dungeon` ;
  - quêtes et tables retirées : `data/<ns>/dungeon_removed/<nom du pack>.json` (`{"schema_version": 1, "quests": [...], "chest_loot": [...]}`), nouveau dossier lu par le mod : ce qu'il nomme est ôté des autres packs ;
  - donjons créés : `data/<ns>/dungeon_created/<nom>.json` (réglages du Créateur, sans identifiant : le donjon s'appelle `<ns>:created/<nom>`), nouveau dossier lu par le mod, à côté de ceux du monde (le monde passe devant) ;
  - kits modifiés par l'éditeur : les fichiers de `datapacks/arcadia_dungeon_kits/data` copiés tels quels ;
  - allures de personnages (modèle, échelle, boîte) : dossier `dungeon_npc_look`, avec la catégorie modèles.
- **Rechargé seul**, surcouches vidées, le pack redonne exactement le même contenu (vérifié par les GameTests). Les réglages de renouvellement (heure, nombre, génération) ne sont pas du contenu : non exportés.
- **Autre espace de noms** (partager sans écraser) : quêtes, tables, donjons et donjons créés sont renommés `<ns>:<chemin>` (un donjon emporte son `dungeon_loot`, un donjon créé suit son modèle renommé) ; ennemis (identifiant de l'entité), répliques, retraits et kits ne peuvent pas être renommés : laissés de côté, chacun avec une note dans la réponse.
- **Sans bloquer le serveur** : le contenu est préparé sur le thread serveur (quelques centaines de petits JSON), les fichiers et l'archive sont écrits ailleurs ; la réponse arrive en jeu à la fin (chat pour la commande, section Export). Un seul export ou import à la fois.

## Import

`/arcadia_dungeon import <nom>` ou « Importer » : le pack `datapacks/<nom>` s'il est un export, sinon `arcadia_dungeon_exports/<nom>.zip`. Lecture hors du thread serveur, bornée : 512 fichiers, 64 Kio par fichier, 4 Mio en tout ; un chemin d'archive avec `..`, une racine, une majuscule ou un caractère hors `a-z 0-9 _ . / -` refuse l'archive entière. Chaque élément passe ensuite par le service habituel (mêmes contrôles que le menu : lecture stricte, registres, limites), est écrit dans la configuration du monde et gardé dans l'historique (action `import`). Ennemis et donjons : seulement ceux que le datapack connaît ; donjons créés : ramenés à `arcadia_dungeon:created/<nom>`. Les kits et structures restent dans le pack (pas de surcouche possible). Réponse : appliqués, refusés et les trois premières raisons.

## Historique

- **Gardé** : chaque modification qui change un élément : quête (écrite, supprimée, rendue), réplique, réglage (heure, nombre, renouvellement forcé), table de butin, ennemi, donjon, donjon créé (enregistré, supprimé), allure de personnage (genre `npc`, cible = rôle, annulable : la version d'avant est restaurée), modèle de l'Atelier (genre `model` : publication, suppression, détachement), import ; pour mémoire seulement : pièce enregistrée par l'éditeur, triche, progression d'un joueur oubliée, export. Entrée : numéro, date, auteur (opérateur, source de la commande), genre, élément, action, état avant et après (texte canonique : `{"set": …}` au format du datapack, `{"removed": true}`, vide : rien de réglé).
- **Fichier** : `serverconfig/arcadia_dungeon-history.jsonl` du monde, une ligne JSON par modification, ajoutée à la fin. **Rotation** : à 500 lignes, le fichier devient `arcadia_dungeon-history.1.jsonl` (l'ancien `.1` est oublié) ; 1 000 modifications consultables au plus. Un état de plus de 8 192 caractères est tronqué et la modification ne s'annule plus. Une ligne illisible est écartée au démarrage (signalée dans le journal).
- **Annuler** : remet l'état d'avant par le service habituel (mêmes contrôles), seulement si l'élément est encore dans l'état d'après : sinon « l'élément a été modifié depuis : annulation refusée ». L'annulation est elle-même gardée (action `undo`, numéro annulé) et s'annule à son tour. Ne s'annulent pas : triches, pièces de l'éditeur, renouvellement forcé, exports.
- **Filtres** : le bouton de genre parcourt les genres présents, dont « Allure de personnage » (`npc`) et « Modèle » (`model`) ; la section Personnages a un bouton « Historique des allures » qui ouvre l'historique filtré sur `npc`. Détacher un modèle partout (`/arcadia_dungeon model detach <id> confirm`, ou l'Atelier) écrit une entrée annulable par porteur.
- Journal du serveur : `history event=recorded|undo`, `export event=written|failed`, `import event=applied`, `archive event=denied`.

## Règles

- **Validation** : la quête part en JSON au format de `dungeon_quest` et passe par la même lecture stricte que le datapack (champs inconnus, bornes, types), puis par les registres : entité visée existante et créature, objets existants, donjon connu, effet de compétence connu. Heure 0 à 23, quêtes du jour 1 à 6, réplique de 1 à 320 caractères sans code de couleur. Un refus ne change rien.
- **Triches** : permission revérifiée, joueur visé en ligne (UUID valide), classe et pièce connues, chaque valeur bornée (niveau 1 à 20, expérience 1 à 15 700, rouages 1 à 1 000 000 ou 0 pour fixer, points 1 à 100 au total, rareté 0 à 4, aucune valeur pour les autres) ; un refus ne change rien.
- **Fréquence** : une demande tous les 4 ticks par joueur (triches comprises) ; au-delà, réponse « trop rapide ».
- **Priorité** : surcouche sur les définitions du datapack (`DataRegistry.useOverlay`) : quêtes du monde ajoutées ou à la place de celles du pack, quêtes du pack retirées, répliques remplacées. Appliquée tout de suite et à chaque `/reload`.
- **Effet immédiat** : les joueurs en ligne reçoivent leur journal à chaque changement. Une quête retirée disparaît du journal ; le tirage du jour en cours ne change qu'au prochain renouvellement. Une modification du nombre ou du poids vaut au prochain tirage.
- **Renouvellement forcé** : la génération du tirage augmente (nouvelle graine, toujours déterministe jour × joueur × génération) ; tous les journaux gardés reçoivent de nouvelles quêtes du jour, à accepter de nouveau.
- **Limites** : 128 quêtes écrites, 128 retraits, 256 répliques.
- **Butin** : permission revérifiée (un non-opérateur n'obtient rien, pas même l'état), une demande tous les 4 ticks (« trop rapide » sinon) ; table lue par la même lecture stricte que le datapack (JSON de 6 000 caractères au plus), puis objets et modèles de pièces connus, emplacement pourvu ; identifiant de 64 caractères au plus ; simulation bornée (1 à 500 ouvertures, profondeur 0 à 64, joueurs 1 à 16, allure connue, donjon avec butin de coffre). Gardé dans un fichier à part, `serverconfig/arcadia_dungeon-loot.json` (même écriture sûre, même mise de côté d'un fichier illisible) ; journal `loot_admin event=save|delete|restore by=<opérateur> table=<id>`.

- **Export, import et historique** : permission revérifiée à chaque demande (un non-opérateur n'obtient rien, pas même l'état), une demande tous les 4 ticks ; nom de pack `[a-z0-9][a-z0-9_-]{0,47}` hors noms réservés (`arcadia_dungeon_kits`, noms de périphériques de Windows…), espace de noms `[a-z0-9_.-]{1,32}` sans `..` ni `minecraft` ; refusés entiers, jamais « réparés » ; chaque chemin écrit est vérifié dans le dossier prévu.

### Ennemis et donjons

- **Validation** : la fiche part entière en JSON au format du datapack (`dungeon_enemy`, `dungeon`, 4 096 caractères au plus) et passe par la même lecture stricte (champs inconnus, types, bornes), puis par les registres : ennemi et donjon connus du datapack, mêmes attaques que l'ennemi du datapack, entités, effets et objets existants, kit connu ; un nombre de salles propre au donjon est essayé sur le kit avec trois seeds avant d'être accepté. Un refus ne change rien.
- **Bornes** : ennemi : PV 1 à 4 096, dégâts 0 à 256, armure 0 à 30, vitesse 0,05 à 1, recul 0 à 1, suivi 4 à 64, XP 0 à 1 000, chance de butin 0 à 1 ; attaque : alerte 6 à 400 ticks, reprise 0 à 400 (au moins 26 pour l'enchaînement, 14 pour l'onde et la saisie, 16 pour le bond et la croix), recharge 0 à 400, portée 0,5 à 48, rayon 0,25 à 16, dégâts 0 à 16. Donjon : joueurs 1 à 4, vies 1 à 99, difficulté 0,1 à 10, salles 3 à 60 et profondeur du boss 2 à salles max − 1, boss PV 1 à 1 024, taille 0,0625 à 16, objets 1 à 99.
- **Parties suivantes** : un donjon est lu à la création de la partie ; les ennemis d'une partie lisent les réglages figés au début de son combat (`EnemyBook`). Un ennemi hors partie (essai, œuf) lit les réglages en vigueur.
- **Difficulté** : × PV et × dégâts multiplient vie et dégâts des ennemis et du boss (en plus des parts par joueur et par profondeur) ; × butin multiplie l'XP et les objets de fin, et le nombre de tirages de butin d'un ennemi vaincu (avec sa chance de butin ; partie décimale : chance d'un tirage de plus, tirée selon la seed).
- **Ennemis génériques** (`custom_enemies`, voir [ENNEMIS.md](ENNEMIS.md)) : créés ou réglés entiers (JSON de 8 192 caractères au plus), même lecture stricte que `dungeon_custom_enemy` puis contenu publié (modèle, actions, renforts) ; nœud `arcadia_dungeon.enemies.edit` en plus de l'administration (par défaut : qui a `arcadia_dungeon.admin`). Journal `admin event=custom_save|custom_delete|custom_enemy_test|custom_enemy_denied`.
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

Ennemis et donjons : `serverconfig/arcadia_dungeon-content.json` du monde, mêmes règles (écriture par fichier temporaire, relu au démarrage, élément faux écarté avec sa raison mais gardé tel quel, fichier illisible copié à côté). 64 ennemis, 64 donjons et 64 ennemis génériques (`custom_enemies`, ids neufs permis) réglés au plus.

```json
{ "schema_version": 1,
  "enemies": { "arcadia_dungeon:sanctum_soldier": { "schema_version": 1, "health": 40, "xp": 5, "...": "..." } },
  "dungeons": { "arcadia_dungeon:sanctum": { "schema_version": 1, "difficulty": { "health": 1.5, "damage": 1, "loot": 2 }, "...": "..." } },
  "custom_enemies": { "arcadia_dungeon:astral_colossus": { "schema_version": 1, "name": "Colosse astral", "...": "..." } } }
```

## Réseau (version 13, puis 17 et 18)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `AdminAction` | état, écrire / supprimer / rendre une quête (JSON de 2 048 caractères au plus), heure, nombre, renouvellement, voir / oublier un journal, voir un nœud, réécrire une réplique, relire ; bornes au décodage |
| C → S | `CheatAction` | triche : genre, joueur visé (vide : soi), classe, pièce, valeur ; textes de 128 caractères au plus |
| S → C | `AdminState` | réponse (dont « appliqué ») et raison, réglages, quêtes (160 au plus, JSON et source), joueurs, journal regardé, répliques du nœud regardé, joueur visé par la triche (classe, niveau, expérience, rouages, points en plus, niveaux par classe, modèles de pièces) ; aux seuls opérateurs |

Butin (protocole en version 17) :

| Sens | Message | Contenu |
|---|---|---|
| C → S | `LootAdminAction` | état, écrire (JSON de 6 000 caractères au plus), supprimer, rendre, simuler (table ou brouillon, donjon, allure, profondeur, joueurs, ouvertures), relire ; bornes au décodage |
| S → C | `LootAdminState` | réponse et raison, tables (64 au plus : identifiant, source, JSON), modèles de pièces, donjons, dernière simulation ; aux seuls opérateurs |
Ennemis et donjons (protocole en version 17, 01/12/2026) :

| Sens | Message | Contenu |
|---|---|---|
| C → S | `ContentAction` | état, régler / rendre un ennemi ou un donjon (JSON de 4 096 caractères au plus), poser / retirer les ennemis d'essai ; bornes au décodage |
| S → C | `ContentState` | réponse et raison, ennemis et donjons en vigueur (JSON et source : pack, monde, écarté ; 64 au plus), kits, boss possibles, ennemis d'essai vivants (8 au plus) ; aux seuls opérateurs |

Export et historique (protocole en version 18, 01/12/2026) :

| Sens | Message | Contenu |
|---|---|---|
| C → S | `ArchiveAction` | état, exporter (nom et espace de noms de 64 caractères au plus, catégorie 0 à 6), importer, page de l'historique (genre, auteur, page 0 à 10 000), annuler (numéro) ; bornes au décodage |
| S → C | `ArchiveState` | réponse et raison, export ou import en cours, packs importables (64 au plus), page de 12 modifications (avant et après résumés à 160 caractères), pages, total, genres et auteurs ; aux seuls opérateurs |

`TalentState` accepte désormais jusqu'à 120 points disponibles (niveaux et points donnés en plus).

## Code

- `core.admin.WorldOverrides` : réglages du monde, lecture stricte et écriture ; `core.quest.QuestWriter` : quête vers JSON (relue à l'identique). JUnit `WorldOverridesTest`.
- `admin` : `AdminService` (permission, fréquence, actions, écriture puis application), `CheatService` (triches, bornes, journal, états renvoyés au joueur visé), `AdminStore` (fichier, surcouches des quêtes et des dialogues), `AdminStates` (état pour un opérateur). `command.AdminCommand`.
- `client.hub` : `AdminPage` (onglet, sections, réponse), `AdminQuestsView`, `AdminQuestDraft`, `AdminPlayersView`, `AdminDialoguesView`, `AdminCheatView`, `AdminList`, `AdminView`.
- Cœur : `PlayerProgress.withXp`, `QuestLog.finishAll`, `GearRoller.forge`, `Talents` (surcharges avec points en plus) ; `TalentStore.bonus`.
- Ennemis et donjons : `core.admin.ContentOverrides` (fichier), `core.enemy.EnemyWriter`, `core.dungeon.DungeonWriter`, `Difficulty`, `RoomLimits` (JUnit `ContentOverridesTest`) ; `admin.ContentService`, `ContentStore`, `ContentStates`, `TestEnemies` ; `entity.enemy.EnemyBook` (réglages figés par partie, ennemis d'essai) ; `client.hub.AdminEnemiesView`, `AdminDungeonsView`, `AdminContentView`, `AdminContentDraft`, `EntityPreview`.
- GameTests `ConfiguratorGameTests` (7, espace `-Pgametests=configurator` : non-opérateur refusé, réglage appliqué aux parties suivantes et gardé, retour à l'origine et donjon désactivé, bornes et minimums de sécurité refusés, attaque désactivée jamais lancée, ennemi d'essai posé puis retiré, paquets) ; auto-test `-Pselftest=configurator` (captures `config-*`).
- GameTests `AdminGameTests` (8) et `CheatGameTests` (8 : non-opérateur refusé, chaque triche appliquée, autre joueur visé, hors bornes refusés, fréquence, paquets) ; auto-test `-Pselftest=admin` (captures `admin-*`, dont `admin-triche`).

- Butin : `admin.LootAdminService`, `gear.ChestTables` ; client `AdminLootView`, `AdminLootEntries`, `AdminLootSim`, `AdminLootDraft` ; GameTests `ChestTableGameTests` (`-Pgametests=chests` : non-opérateur refusé, données fausses refusées, table du monde gardée et appliquée, table par défaut = ancien butin, simulateur borné) ; auto-test `-Pselftest=loot`.

- Export et historique : `core.archive` (`HistoryLog` : fichier, rotation, pages ; `HistoryEntry` ; `ArchiveNames` : noms sûrs ; `PackRemovals` : retraits portés par un pack ; JUnit `ArchiveTest`) ; `archive` : `ArchiveSetup` (payloads, commandes, dossier `dungeon_removed`), `ArchiveService` (permission, fréquence, export et import hors du thread serveur, annulation), `DatapackExport`, `DatapackImport`, `ChangeLog` (avant / après autour de chaque écriture des services), `Elements` (état d'un élément, remise d'un état) ; `DataRegistry` : `useRemovals`, `onLoad`, `fresh`, `load`, `scan` ; `CreatorSetup.packCreated` (dossier `dungeon_created`) ; client `AdminExportView`, `AdminHistoryView`, `AdminArchiveAnswer`. GameTests `ExportGameTests` (`-Pgametests=export` : aller-retour export → rechargement seul = même contenu, puis import = même contenu, autre espace de noms, noms et archive malveillants refusés, pack étranger jamais remplacé, non-opérateur refusé, export hors du thread avec réponse, historique gardé, annulation sûre et refusée si modifié depuis, rotation, paquets) ; auto-test `-Pselftest=export` (captures `export-datapack`, `historique`, `historique-confirmer`, `historique-annule`).

![Réplique réécrite](images/admin/admin-dialogues.png)

![Écran Butin](images/loot/butin-table.png) ![Simulateur](images/loot/butin-simulateur.png)

## Non vérifié

Export et historique : pack exporté chargé par un vrai `/reload` ou un autre serveur (le test relit les dossiers comme le fait le rechargement, sans le lancer), gros export (des centaines de tables) chronométré, clics et saisie réels dans les sections, import d'une archive écrite à la main, plusieurs opérateurs qui exportent en même temps (le second est refusé : « déjà en cours »).

Ennemis et donjons : jamais joués ; clics et saisie réels dans les fiches, nom libre d'un donjon vu dans le hub et la barre du boss, partie lancée avec un nombre de salles réglé, ennemi d'essai sur un serveur dédié, fiche à 7 attaques (régent) sur un écran étroit.


Jamais joué : clics réels et saisie au clavier dans les champs, onglet sur un vrai serveur dédié avec un opérateur distant, défilement avec beaucoup de quêtes, écran étroit (fiche à deux colonnes pensée pour 640 × 360 en échelle 2), plusieurs opérateurs qui écrivent en même temps (le dernier gagne). Triche : recharge des compétences en donjon (pas de partie dans les GameTests de triche), commandes `cheat` non lancées, clics réels de l'onglet.
