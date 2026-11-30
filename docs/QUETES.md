# Quêtes

Ajouté le 29/11/2026. Quêtes données par les personnages du lieu central, par le dialogue : trois quêtes du jour par joueur, renouvelées chaque jour réel à heure fixe, et quelques quêtes permanentes. Le serveur seul suit l'avancée et donne les récompenses ; le client reçoit le journal et l'affiche (notification, onglet Quêtes du hub).

![Contrats du jour](images/quetes/quetes-dialogue-contrats.png)

## En jeu

- **Quêtes du jour** : chaque jour (heure fixe, réglable), trois quêtes sont tirées pour chaque joueur dans le pool des quêtes quotidiennes. Elles sont **proposées** : il faut les accepter auprès du maître des donjons (Avez-vous du travail ? > Les contrats du jour). Elles n'avancent qu'une fois acceptées. Au jour suivant, nouveau tirage, à accepter de nouveau ; ce qui n'a pas été réclamé est perdu.
- **Quêtes permanentes** : données une fois par un personnage. Maître des donjons, registre des descentes : Première descente (finir le sanctuaire), puis Briseur de rouages (abattre trois fois le Gardien). Maître des classes, après un conseil : L'épreuve du maître (200 compétences). Marchand, « Un service à rendre ? » : Chasseur de légendes (une pièce légendaire).
- **Réclamer** : une quête finie se réclame dans l'onglet Quêtes (bouton Réclamer) ou auprès du personnage (« Contrats remplis », « Le Gardien des rouages est tombé »). Une seule fois, hors partie. L'expérience va à la classe choisie (sans classe, la réclamation attend).
- **Titres** : certaines quêtes donnent un titre ; le dernier gagné est porté, les autres se choisissent en pied de l'onglet Quêtes.
- **Notification** : quête acceptée, objectif atteint, récompense reçue, nouvelles quêtes du jour ; verre fumé en haut à droite, cinq secondes. Pas de notification par-dessus l'onglet Quêtes ouvert (il montre déjà le changement).

![Journal](images/quetes/quetes-journal.png)

![Objectif atteint](images/quetes/quetes-notification.png)

## Objectifs

| Type | Compte | Options |
|---|---|---|
| `kill` | un ennemi de donjon vaincu par un joueur du groupe : compté pour chaque joueur entré de la partie | `target` : entité (`any` ou absent : toute) |
| `dungeon` | une partie gagnée, pour chaque joueur présent à la fin | `target` : donjon ; `no_death` : sans tomber (jugé par joueur) ; `max_minutes` : durée de la phase active ; `min_players` : joueurs à la fin (la difficulté monte avec le groupe : le jeu n'a pas d'autre réglage de difficulté) |
| `loot` | une pièce d'équipement trouvée et rangée | `rarity` : rareté minimale |
| `skill` | une compétence lancée (pas l'attaque de base) | `target` : effet (`bolt`, `meteor`…) |

## Données

`data/<ns>/dungeon_quest/<nom>.json` :

```json
{ "schema_version": 1, "kind": "daily", "weight": 10,
  "title": "clé", "description": "clé (%s : nombre visé)",
  "objective": { "type": "dungeon", "target": "arcadia_dungeon:sanctum", "count": 1, "no_death": true, "max_minutes": 12, "min_players": 2 },
  "reward": { "coins": 90, "xp": 220, "items": [ { "item": "minecraft:golden_apple", "count": 1 } ], "title": "clé du titre" } }
```

- `kind` : `daily` (dans le pool, `weight` 1 à 1000, 10 par défaut) ou `permanent` (sans poids). `count` 1 à 10 000.
- Récompense : rouages et expérience 0 à 100 000, 4 objets au plus, titre facultatif ; jamais vide.
- `title`, `description` et le titre gagné : clé de traduction ou texte libre (64 caractères, 128 pour la description, sans code de couleur ; `%s` : nombre visé). Le texte libre sert surtout au menu d'administration.
- Vérifié au chargement : champs inconnus refusés, bornes, raretés, entités visées existantes et créatures, objets existants. Un fichier faux est écarté avec la raison dans le journal.
- Livrées : 12 quotidiennes (ennemis de chaque type, ménage, descente du jour, sans une égratignure, au pas de course, force du nombre, trouvailles, exercices) et 4 permanentes.

## Réglages (serveur)

Fichier `serverconfig/arcadia_dungeon-server.toml` du monde, section `quests` : `dailyCount` (1 à 6, 3), `resetHour` (0 à 23, 6), `timeZone` (`Europe/Paris`, `UTC`… ; vide : fuseau du serveur).

Le menu d'administration ([ADMINISTRATION.md](ADMINISTRATION.md)) choisit l'heure et le nombre de quêtes du jour pour un monde : ces choix passent devant le fichier de réglages ; il peut aussi forcer un renouvellement (nouvelle graine de tirage).

Le journal ne se renouvelle que quand le jour avance : un jour qui recule (heure de renouvellement ou fuseau changés, horloge reculée) ne refait pas le tirage de la veille et garde les réclamations ; seul le renouvellement forcé tire de nouveau.

## Dialogues

- Le système de quêtes est branché sur les dialogues (`DialogueService.useQuests`). `give_quest` donne une quête permanente, `complete_quest` la réclame ; `quest_active`, `quest_done` et la nouvelle condition `quest_ready` (objectif atteint, pas encore réclamée).
- `daily` désigne l'ensemble des quêtes du jour : `give_quest daily` les accepte, `complete_quest daily` réclame toutes celles qui sont finies ; `quest_active daily` (acceptées, pas toutes réclamées), `quest_ready daily` (au moins une à réclamer), `quest_done daily` (toutes réclamées).
- Écran `quests` pour l'action `open` : onglet Quêtes du hub.

## Réseau (version 9)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `QuestAction` | journal, réclamer (identifiant), porter un titre ; au plus tous les 4 ticks |
| S → C | `QuestState` | quêtes (64 au plus, 4 objets chacune), état, avancée bornée par le but, récompenses, titres, secondes avant renouvellement, notification ; bornes vérifiées au décodage |

Le journal part à la demande, à chaque acceptation, objectif atteint, réclamation et changement de jour ; une simple avancée est groupée (au plus deux envois par seconde et par joueur).

## Code

- `core.quest` : définitions, lecture JSON (`QuestParser`), tirage et jour (`QuestBoard` : jour à heure fixe dans un fuseau, tirage au poids sans remise, graine jour × joueur, indépendant de l'ordre du pool), journal d'un joueur (`QuestLog`). JUnit `QuestTest`.
- `quest` : `QuestService` (dialogues, événements, réclamations, envois groupés, changement de jour), `QuestStore` (journal gardé avec le monde), `QuestRewards`, `QuestStates`, `QuestConfig`.
- Branchements : `LootService.useObserver`, `SkillService.useObserver`, `RunListener.playerDowned`, `LivingDeathEvent` (ennemis de donjon).
- `client.quest.QuestToast`, `client.hub.QuestsPage` (onglet Quêtes, 6e).
- GameTests `QuestGameTests` (7) ; `DialogueGameTests.questActionsAreJudgedByTheServer` passe par le vrai système ; auto-test `-Pselftest=quests` (captures `quests-*`).

![Après réclamation](images/quetes/quetes-reclamees.png)

## Non vérifié

Jamais joué : clic réel sur Réclamer et les titres, défilement des colonnes avec beaucoup de quêtes permanentes, notification pendant une vraie partie (par-dessus le HUD), changement de jour sur un serveur qui tourne (le test le fait avec une horloge simulée), titre porté visible ailleurs que dans le journal (pas encore affiché au-dessus du joueur).
