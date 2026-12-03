# Dialogues

Ajouté le 29/11/2026. Dialogues JRPG des personnages du lieu central, réutilisables ailleurs (intro de boss, quêtes) : grande boîte en bas de l'écran, portrait animé, texte écrit lettre par lettre avec une petite voix, choix de réponses. Le serveur juge tout ; le client joue les répliques et renvoie un rang.

![Maître des donjons, choix](images/dialogue/dialogue-maitre-donjons-choix.png)

## En jeu

- **Clic droit sur un personnage** : son dialogue s'ouvre (`dungeon_dialogue/<rôle>.json`). Première visite : présentation, puis le menu ; ensuite un accueil court. Les choix ouvrent les écrans habituels (Donjons, Classes, Talents, marchand) ou mènent à une autre branche.
- **Aller droit au but** : case en bas de la boîte. Un habitué (dialogue déjà vu) qui l'a cochée va directement à l'écran du personnage. Se baisser en cliquant fait de même, toujours. Préférence gardée avec le monde.
- **Commandes** : clic, Espace, Entrée ou E accélèrent l'écriture, puis passent à la réplique suivante. Choix : 1 à 4, flèches (ou W et S) puis Entrée, ou la souris. Échap quitte. Le jeu ne se met pas en pause ; le monde reste visible.
- **Boss** : à l'apparition du Gardien des rouages, une scène (`boss/sanctum.json`) s'écrit pendant la caméra d'intro, qui dure d'autant ; le boss attend la fin (grâce serveur prolongée de 50 ticks par réplique, 400 au plus). Clic gauche ou Espace accélèrent. Première rencontre : trois répliques ; ensuite deux.

![Intro du boss](images/dialogue/dialogue-boss-colere.png)

## Données

`data/<ns>/dungeon_dialogue/<id>.json` (intro de boss : `boss/<donjon>.json`, joué si le donjon `<ns>:<donjon>` a un boss) :

```json
{ "schema_version": 1, "speaker": "merchant", "name": "entity.arcadia_dungeon.merchant",
  "voice": { "sound": "merchant", "pitch": 1.1 },
  "start": [ { "when": [ { "type": "first_visit" } ], "node": "intro" }, { "node": "menu" } ],
  "nodes": [
    { "id": "intro", "lines": [ { "text": "clé", "expression": "happy", "fallback": "texte si la clé manque" } ],
      "next": "menu" },
    { "id": "menu", "lines": [ { "text": "clé" } ], "choices": [
      { "text": "clé", "do": [ { "type": "open", "screen": "merchant" } ] },
      { "text": "clé", "when": [ { "type": "level_min", "level": 5 } ], "next": "intro" },
      { "text": "clé" } ] } ] }
```

- **Entrées** (`start`) : la première dont les conditions tiennent donne le nœud de départ.
- **Voix** (`voice`, facultatif, absent : muet) : `sound` parmi `sage`, `mentor`, `merchant`, `boss` (ou `none`), `pitch` hauteur de base entre 0,5 et 2 (1 par défaut). Un nœud peut avoir la sienne.
- **Nœud** : 1 à 6 répliques (`text` clé de traduction, `fallback` facultatif de 320 caractères au plus, `expression` : neutral, happy, serious, angry), puis 0 à 4 choix, ou `next`. `speaker`, `name` et `voice` d'un nœud remplacent ceux de l'arbre. `do` d'un nœud : actions à l'arrivée (pas d'écran).
- **Choix** : `when` (caché si une condition ne tient pas), `do`, `next` (absent : fin). Un choix qui ouvre un écran termine le dialogue.
- **Conditions** (`"not": true` inverse) : `level_min` / `level_max` (`level`, niveau de la classe choisie, 0 sans classe), `class` (`class` : identifiant ou `none`), `quest_active` / `quest_ready` / `quest_done` (`quest`, ou `daily` pour les quêtes du jour), `first_visit`, `flag` (`flag`).
- **Actions** : `open` (`screen` : dungeons, classes, talents, merchant, quests), `give_quest` / `complete_quest` (`quest`), `set_flag` / `clear_flag` (`flag`).
- Vérifié au chargement : nœuds suivis existants, 64 nœuds au plus, bornes, types, écrans connus ; un fichier faux est écarté avec la raison dans le journal.
- Quêtes : le système de quêtes est branché (`DialogueService.useQuests`, voir [QUETES.md](QUETES.md)) : `give_quest` donne ou accepte, `complete_quest` réclame une quête finie. Sans lui, quêtes simples retenues par `DialogueStore`.

Les répliques peuvent être réécrites par monde au menu d'administration ([ADMINISTRATION.md](ADMINISTRATION.md)) : le texte remplace celui du datapack pour toutes les langues, l'expression reste.

## Portraits et voix

- `python tools/models/generate_portraits.py [--preview fichier.png]` : bustes 64 × 64 en pixel art, planche de 4 expressions × 3 cases (repos, yeux fermés, bouche ouverte) par personnage, `textures/gui/portrait/<id>.png` : `dungeon_master`, `class_master`, `merchant`, `regent`, `champion` et `captain` (Cimes). Un portrait inconnu est dessiné en emblème.
- Animation (`client.dialogue.Portraits`) : clignement irrégulier (parfois double), bouche qui bat pendant l'écriture, respiration, balancement, rouage qui tourne derrière la tête à la couleur du personnage.
- Voix de baragouin (façon Animal Crossing) : sons `voice.sage` (maître des donjons, hauteur 0,95), `voice.mentor` (maître des classes, 1), `voice.merchant` (marchand, 1,1), `voice.boss` (Gardien, 0,85), quatre syllabes chacun (`sounds/voice/<id>_1..4.ogg`, tirées au hasard). Pendant l'écriture : une syllabe toutes les 2 à 3 lettres, jamais sur une espace ni une ponctuation, hauteur à ± 6 % de la base ; phrase finie par « ! » plus aiguë (× 1,15), par « ? » un peu (× 1,07) ; phrase qui traîne (« ... », « … ») plus grave (× 0,85), une syllabe toutes les 3 lettres et écriture à 70 % (sauf scène de boss chronométrée). La plus ancienne de trois syllabes est coupée. Catégorie Voix et paroles ; option « Voix des personnages » (onglet Options du hub, `npcVoices` dans `arcadia_dungeon-client.toml`). Rythme dans `core.dialogue.VoiceCadence` (JUnit). Le bip de `tools/audio/generate_voices.py` n'est plus utilisé.

## Réseau (version 12)

| Sens | Message | Contenu |
|---|---|---|
| S → C | `DialogueState` | fin, nœud (portrait, nom, voix (son, hauteur bornée au décodage), répliques, choix montrés, suite, préférence) ou scène ; 8 répliques et 4 choix au plus, bornés au décodage |
| C → S | `DialogueReply` | suite, choix (rang parmi les choix montrés), fermer, préférence ; numéro de session ; au plus tous les 4 ticks |

Refusés : sans dialogue ouvert, session périmée, rang hors liste, choix dont la condition ne tient plus (le nœud est renvoyé), personnage à plus de 8 blocs ou disparu (le dialogue se ferme), en partie.

## Code

- `core.dialogue` : arbre, nœuds, conditions, actions, lecture JSON (`DialogueParser`). JUnit `DialogueParserTest`.
- `dialogue` : `DialogueService` (ouverture, réponses, actions, scène de boss), `DialogueStore` (mémoire par joueur), `DialogueQuests`.
- `client.dialogue` : `DialogueScreen`, `DialogueOverlay` (scène), `DialogueBox` (dessin commun), `Typewriter`, `Portraits`, `DialogueClient`.
- `SanctuaryService.interact` passe par le dialogue ; `openScreen` ouvre l'écran d'un rôle. `CombatTracker.useIntro` prolonge la grâce du boss ; `BossIntro.extend` la caméra.
- GameTests `DialogueGameTests` (8, dont la voix de chaque personnage), `SoundGameTests.npcVoicesRegisteredAndFilesPresent` ; auto-test `-Pselftest=dialogue` (captures `dialogue-*`, `options-voix`, voix vérifiée pour chaque personnage et le boss).

## Non vérifié

Jamais joué : clic réel, voix de baragouin jamais entendues (auto-test muet : rythme, hauteurs et coupure des syllabes à juger à l'oreille), scène de boss sur une vraie partie (l'auto-test la joue seule, sans caméra), dialogue à 4 lignes en anglais à petite échelle d'interface.
