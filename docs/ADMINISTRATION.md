# Administration des quêtes et dialogues

Ajouté le 29/11/2026. Un onglet du hub, réservé aux opérateurs, règle les quêtes et les dialogues d'un monde sans éditer de JSON. Le serveur juge tout : permission, valeurs, fréquence. Les réglages sont gardés dans la configuration du monde et passent devant le datapack.

![Liste et fiche](images/admin/admin-quetes.png)

## Accès

- **Hub** : onglet « Administration », le 8e, montré aux seuls opérateurs (permission 2). Le serveur revérifie la permission à chaque demande : un non-opérateur n'obtient rien, pas même l'état.
- **Commande** : `/arcadia_dungeon admin` ouvre le hub sur cet onglet. Aussi : `admin quests reload` (relit le fichier du monde modifié à la main), `admin quests renew` (renouvellement forcé), `admin quests reset <joueur>` (oublie son journal).

## Sections

- **Quêtes** : liste (titre, liseré cuivre pour une quotidienne, doré pour une permanente, source : pack, monde, modifiée, retirée), fiche de la quête choisie : identifiant (`nom` seul devient `arcadia_dungeon:nom`), genre (quotidienne ou permanente), poids dans le tirage, objectif (ennemis, donjon, butin, compétences), cible ou rareté, nombre, options du donjon (sans tomber, minutes, joueurs), rouages, expérience, objets (`minecraft:bread*4, minecraft:apple`), titre gagné, titre et description (clé de traduction ou texte libre ; `%s` : nombre visé), aperçu. Boutons Enregistrer, Supprimer (second clic pour confirmer) et Rendre le datapack. Sous la liste : heure de renouvellement, nombre de quêtes du jour, Forcer le renouvellement (second clic).
- **Joueurs** : joueurs en ligne puis journaux gardés ; journal du joueur choisi (quêtes du jour et permanentes, état, avancée) ; Réinitialiser la progression (second clic) oublie quêtes et titres.
- **Dialogues** : personnage (flèches) et ses nœuds ; répliques du nœud, la choisie se réécrit dans le champ du bas, ou revient à son texte d'origine. Le texte réécrit vaut pour toutes les langues ; l'expression du portrait reste.
- La réponse du serveur s'affiche en haut à droite cinq secondes : enregistré, refusé avec sa raison (celle de la lecture stricte), trop rapide, limite atteinte, écriture impossible.

![Saisie refusée](images/admin/admin-refus.png)

## Règles

- **Validation** : la quête part en JSON au format de `dungeon_quest` et passe par la même lecture stricte que le datapack (champs inconnus, bornes, types), puis par les registres : entité visée existante et créature, objets existants, donjon connu, effet de compétence connu. Heure 0 à 23, quêtes du jour 1 à 6, réplique de 1 à 320 caractères sans code de couleur. Un refus ne change rien.
- **Fréquence** : une demande tous les 4 ticks par joueur ; au-delà, réponse « trop rapide ».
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

## Réseau (version 10)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `AdminAction` | état, écrire / supprimer / rendre une quête (JSON de 2 048 caractères au plus), heure, nombre, renouvellement, voir / oublier un journal, voir un nœud, réécrire une réplique, relire ; bornes au décodage |
| S → C | `AdminState` | réponse et raison, réglages, quêtes (160 au plus, JSON et source), joueurs, journal regardé, répliques du nœud regardé ; aux seuls opérateurs |

## Code

- `core.admin.WorldOverrides` : réglages du monde, lecture stricte et écriture ; `core.quest.QuestWriter` : quête vers JSON (relue à l'identique). JUnit `WorldOverridesTest`.
- `admin` : `AdminService` (permission, fréquence, actions, écriture puis application), `AdminStore` (fichier, surcouches des quêtes et des dialogues), `AdminStates` (état pour un opérateur). `command.AdminCommand`.
- `client.hub` : `AdminPage` (onglet, sections, réponse), `AdminQuestsView`, `AdminQuestDraft`, `AdminPlayersView`, `AdminDialoguesView`, `AdminList`, `AdminView`.
- GameTests `AdminGameTests` (8) ; auto-test `-Pselftest=admin` (captures `admin-*`).

![Réplique réécrite](images/admin/admin-dialogues.png)

## Non vérifié

Jamais joué : clics réels et saisie au clavier dans les champs, onglet sur un vrai serveur dédié avec un opérateur distant, défilement avec beaucoup de quêtes, écran étroit (fiche à deux colonnes pensée pour 640 × 360 en échelle 2), plusieurs opérateurs qui écrivent en même temps (le dernier gagne).
