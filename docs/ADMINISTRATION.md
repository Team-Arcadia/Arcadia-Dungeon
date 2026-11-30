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
- **Dialogues** : personnage (flèches) et ses nœuds ; répliques du nœud, la choisie se réécrit dans le champ du bas, ou revient à son texte d'origine. Le texte réécrit vaut pour toutes les langues ; l'expression du portrait reste.
- La réponse du serveur s'affiche en haut à droite cinq secondes : enregistré, appliqué (triche, avec le joueur et la valeur), refusé avec sa raison (celle de la lecture stricte), trop rapide, limite atteinte, écriture impossible.

![Saisie refusée](images/admin/admin-refus.png)

![Onglet Triche](images/admin/admin-triche.png)

## Règles

- **Validation** : la quête part en JSON au format de `dungeon_quest` et passe par la même lecture stricte que le datapack (champs inconnus, bornes, types), puis par les registres : entité visée existante et créature, objets existants, donjon connu, effet de compétence connu. Heure 0 à 23, quêtes du jour 1 à 6, réplique de 1 à 320 caractères sans code de couleur. Un refus ne change rien.
- **Triches** : permission revérifiée, joueur visé en ligne (UUID valide), classe et pièce connues, chaque valeur bornée (niveau 1 à 20, expérience 1 à 15 700, rouages 1 à 1 000 000 ou 0 pour fixer, points 1 à 100 au total, rareté 0 à 4, aucune valeur pour les autres) ; un refus ne change rien.
- **Fréquence** : une demande tous les 4 ticks par joueur (triches comprises) ; au-delà, réponse « trop rapide ».
- **Priorité** : surcouche sur les définitions du datapack (`DataRegistry.useOverlay`) : quêtes du monde ajoutées ou à la place de celles du pack, quêtes du pack retirées, répliques remplacées. Appliquée tout de suite et à chaque `/reload`.
- **Effet immédiat** : les joueurs en ligne reçoivent leur journal à chaque changement. Une quête retirée disparaît du journal ; le tirage du jour en cours ne change qu'au prochain renouvellement. Une modification du nombre ou du poids vaut au prochain tirage.
- **Renouvellement forcé** : la génération du tirage augmente (nouvelle graine, toujours déterministe jour × joueur × génération) ; tous les journaux gardés reçoivent de nouvelles quêtes du jour, à accepter de nouveau.
- **Limites** : 128 quêtes écrites, 128 retraits, 256 répliques.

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

## Réseau (version 13)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `AdminAction` | état, écrire / supprimer / rendre une quête (JSON de 2 048 caractères au plus), heure, nombre, renouvellement, voir / oublier un journal, voir un nœud, réécrire une réplique, relire ; bornes au décodage |
| C → S | `CheatAction` | triche : genre, joueur visé (vide : soi), classe, pièce, valeur ; textes de 128 caractères au plus |
| S → C | `AdminState` | réponse (dont « appliqué ») et raison, réglages, quêtes (160 au plus, JSON et source), joueurs, journal regardé, répliques du nœud regardé, joueur visé par la triche (classe, niveau, expérience, rouages, points en plus, niveaux par classe, modèles de pièces) ; aux seuls opérateurs |

`TalentState` accepte désormais jusqu'à 120 points disponibles (niveaux et points donnés en plus).

## Code

- `core.admin.WorldOverrides` : réglages du monde, lecture stricte et écriture ; `core.quest.QuestWriter` : quête vers JSON (relue à l'identique). JUnit `WorldOverridesTest`.
- `admin` : `AdminService` (permission, fréquence, actions, écriture puis application), `CheatService` (triches, bornes, journal, états renvoyés au joueur visé), `AdminStore` (fichier, surcouches des quêtes et des dialogues), `AdminStates` (état pour un opérateur). `command.AdminCommand`.
- `client.hub` : `AdminPage` (onglet, sections, réponse), `AdminQuestsView`, `AdminQuestDraft`, `AdminPlayersView`, `AdminDialoguesView`, `AdminCheatView`, `AdminList`, `AdminView`.
- Cœur : `PlayerProgress.withXp`, `QuestLog.finishAll`, `GearRoller.forge`, `Talents` (surcharges avec points en plus) ; `TalentStore.bonus`.
- GameTests `AdminGameTests` (8) et `CheatGameTests` (8 : non-opérateur refusé, chaque triche appliquée, autre joueur visé, hors bornes refusés, fréquence, paquets) ; auto-test `-Pselftest=admin` (captures `admin-*`, dont `admin-triche`).

![Réplique réécrite](images/admin/admin-dialogues.png)

## Non vérifié

Jamais joué : clics réels et saisie au clavier dans les champs, onglet sur un vrai serveur dédié avec un opérateur distant, défilement avec beaucoup de quêtes, écran étroit (fiche à deux colonnes pensée pour 640 × 360 en échelle 2), plusieurs opérateurs qui écrivent en même temps (le dernier gagne). Triche : recharge des compétences en donjon (pas de partie dans les GameTests de triche), commandes `cheat` non lancées, clics réels de l'onglet.
