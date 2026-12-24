# Changelog

All notable changes to Arcadia Dungeon are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html). One version number covers
every target; an entry that concerns only one of them says so, e.g. "(Forge 1.20.1)".

This mod is **server side only**: it has no client classes, and its screens are drawn by the shared
panel protocol in Arcadia Lib.

---

## [2.2.0] - 2026-12-24

### Added

- **An end screen** - When a run ends, a panel opens on the castle of the dungeon list: your time, whether
  it beats your record, the team, and every reward you received during the run, by name. That includes the
  items of a reward command, such as a lootbox. When the run is lost, Rivet tells you why: time is up, no
  lives left, or a boss that left.
- **Play again from there** - The button starts the dungeon, or joins the team that is already forming. On
  cooldown it is greyed out and the wait counts down next to it.
- **`settings.endScreen`** - `false` in the file of a dungeon turns the screen off for that dungeon, and so
  does `/arcadia_dungeon admin settings <dungeon> endscreen false`. The chat lines stay either way.

### Fixed

- A dungeon where nothing could spawn was still announced to everyone as started.

### Ajouts

- **Un écran de fin** - À la fin d'une partie, un panneau s'ouvre sur le château de la liste des donjons :
  ton temps, s'il bat ton record, l'équipe, et chaque récompense reçue pendant la partie, avec son nom. Les
  objets donnés par une commande, comme une lootbox, y sont aussi. Si la partie est perdue, Rivet te dit
  pourquoi : temps écoulé, plus de vies, ou un boss qui est parti.
- **Relancer depuis cet écran** - Le bouton lance le donjon, ou rejoint l'équipe qui se forme déjà. Pendant
  la recharge il est grisé, et l'attente défile à côté.
- **`settings.endScreen`** - `false` dans le fichier d'un donjon coupe l'écran pour ce donjon, tout comme
  `/arcadia_dungeon admin settings <donjon> endscreen false`. Les messages du chat restent dans tous les cas.

### Corrections

- Un donjon où rien ne pouvait apparaître était quand même annoncé à tout le monde.

---

## [2.1.0] - 2026-12-24

**Needs Arcadia Lib 2.3.0 or newer.**

### Added

- **A dungeon list you can read at a glance** - It opens on the castle scene of Arcadia Lib 2.3.0, in
  the theme the player picked. Your own run is at the top, then the teams that wait for players, the
  dungeons you can start and the closed ones, under headings when the list is long. The icon says the
  state: a bell for a team that recruits, a sword for a dungeon that is ready, bars for a locked one, a
  clock for a wait. A tick marks the dungeons you have cleared, and the row says how many players it
  takes. Hover it for the team, the lives, the time limit and your record.
- **The list keeps itself up to date** - Timers and teams move every second while it is open.

### Changed

- **A dungeon that would turn you down is greyed out and says why** - Team full, rooms used by another
  run, already in a run, new players first, nothing to fight in it yet. Before, the row could be
  clicked and the answer came in the chat.
- **`/arcadia_dungeon progression` and `status` say what the list says** - A dungeon on cooldown, in use
  or already recruiting was shown as available. A click in `progression` now joins the team that
  recruits, and does nothing on a closed dungeon. Colour codes in a name show as colours there; in the
  list, a name takes the colour of the theme so it stays readable in all ten.
- **Chat lines are shorter** - No more bars of `====`, no more `player(s)`, and `30m` instead of `1800s`.
  In French the mod now says "tu", like the hub.
  A line you never touched in `config/arcadia/dungeon/lang/` takes its new wording, a line you rewrote
  stays yours.

### Fixed

- **A click could open another dungeon** - When the list moved between what you saw and your click,
  the click went to the row that had taken its place.
- **Admin commands and wands answer in your language** - They were in French for everyone. Their text
  is in `config/arcadia/dungeon/lang/` with the rest, under `admin.*`.
- **The hub card on Forge 1.20.1 and NeoForge 26.1.2** was in French for everyone. Arcadia Lib 2.3.0
  now translates it.
- An error about a wave without mobs or a phase without minions no longer says `max: -1`.

**Il faut Arcadia Lib 2.3.0 ou plus récent.**

### Ajouts

- **Une liste des donjons qui se lit d'un coup d'œil** - Elle s'ouvre sur le château d'Arcadia Lib
  2.3.0, dans le thème choisi par le joueur. Ta partie en cours est tout en haut, puis les équipes qui
  attendent du monde, les donjons à lancer et ceux qui sont fermés, avec des titres quand la liste est
  longue. L'icône dit l'état : une cloche pour une équipe qui recrute, une épée pour un donjon prêt,
  des barreaux pour un donjon verrouillé, une horloge pour une attente. Une coche marque les donjons
  que tu as terminés, et la ligne dit à combien on y va. Au survol : l'équipe, les vies, le temps
  limite et ton record.
- **La liste se met à jour toute seule** - Les temps et les équipes bougent chaque seconde tant
  qu'elle est ouverte.

### Changements

- **Un donjon qui te refuserait est grisé et dit pourquoi** - Équipe complète, salles prises par une
  autre partie, déjà en partie, priorité aux nouveaux, rien à combattre pour l'instant. Avant, on
  pouvait cliquer et la réponse arrivait dans le chat.
- **`/arcadia_dungeon progression` et `status` disent la même chose que la liste** - Un donjon en
  recharge, occupé ou déjà en recrutement s'affichait comme disponible. Un clic dans `progression`
  rejoint maintenant l'équipe qui recrute, et ne fait rien sur un donjon fermé. Les codes couleur d'un
  nom y sont en couleur ; dans la liste, le nom prend la couleur du thème pour rester lisible dans les
  dix.
- **Les lignes du chat sont plus courtes** - Fini les barres de `====`, les `joueur(s)`, et `30m` au lieu
  de `1800s`. Le mod te tutoie, comme le hub. Une ligne jamais touchée dans
  `config/arcadia/dungeon/lang/` prend sa nouvelle formulation, une ligne que tu as réécrite reste la
  tienne.

### Correctifs

- **Un clic pouvait ouvrir un autre donjon** - Quand la liste bougeait entre ce que tu voyais et ton
  clic, le clic partait sur la ligne qui avait pris la place.
- **Les commandes d'administration et les baguettes répondent dans ta langue** - Elles étaient en
  français pour tout le monde. Leurs textes sont dans `config/arcadia/dungeon/lang/` avec les autres,
  sous `admin.*`.
- **La carte du hub sur Forge 1.20.1 et NeoForge 26.1.2** était en français pour tout le monde.
  Arcadia Lib 2.3.0 la traduit maintenant.
- Une erreur sur une vague sans mob ou une phase sans sbire n'affiche plus `max: -1`.

---

## [2.0.3] - 2026-11-17

### Fixed

- **The chorus totem threw players off the course** - The chorus totem of Artifacts saves a dying
  player by throwing them up to twenty blocks away, which in a dungeon can mean inside a wall or under
  the floor, with no way out. It no longer triggers during a run, and the chorus fruit can no longer
  be eaten there: both stay on cooldown until the player leaves the run. The list is
  `settings.lockedItems`; an item from a mod that is not installed is skipped.

### Added

- **`/arcadia_dungeon admin holes scan|fill|undo <dungeon>`** - Finds the closed spaces of the area
  that cannot be walked to from the course, lists the biggest, and fills their air with invisible
  barriers. Doors, slabs, fences and scripted walls count as open, anything open to the outside of the
  area is left alone, and blocks an entity stands in are skipped. `undo` takes the barriers away
  again. Fill and undo wait until nobody is running the dungeon.

### Correctifs

- **Le totem chorus envoyait les joueurs hors du parcours** - Le totem chorus d'Artifacts sauve un
  joueur mourant en le projetant jusqu'à vingt blocs plus loin, ce qui dans un donjon peut vouloir
  dire dans un mur ou sous le sol, sans issue. Il ne se déclenche plus pendant une partie, et le fruit
  de chorus ne peut plus y être mangé : les deux restent en recharge jusqu'à ce que le joueur quitte
  la partie. La liste est `settings.lockedItems` ; un objet d'un mod absent est ignoré.

### Ajouts

- **`/arcadia_dungeon admin holes scan|fill|undo <donjon>`** - Trouve les espaces fermés de la zone
  qu'on ne peut pas atteindre à pied depuis le parcours, liste les plus gros et remplit leur air de
  barrières invisibles. Portes, dalles, barrières et murs scriptés comptent comme ouverts, tout ce qui
  donne sur l'extérieur de la zone est laissé tel quel, et les blocs occupés par une entité sont
  sautés. `undo` retire ces barrières. Le remplissage et l'annulation attendent que plus personne ne
  joue le donjon.

---

## [2.0.2] - 2026-11-07

### Fixed

- **Bosses you could not hit, waves that never came** - A run followed its mobs through an object
  the game replaces whenever a chunk unloads, which happens as soon as nobody is near, typically when
  a player dies far from the entrance and respawns there. A wave read that as its mobs being dead and
  cleared itself, then the next one did the same, so nobody ever saw a mob. A boss came back from
  disk unknown to its run: hits did not count towards its phases, killing it ended nothing, and one
  unloaded during its five seconds of spawn protection stayed invulnerable for good. A run now
  follows its mobs by id and keeps the chunks they stand in loaded for as long as it needs them.
- **Leftovers from past runs** - A mob whose run ended while its chunk was unloaded, or whose server
  crashed, stayed in the world attached to nothing, invulnerable bosses included. It is now removed
  when its chunk loads, so the ones already in your world go away by themselves.
- **Minions protected their boss whatever the phase said** - Every summon made the boss immune. Only
  a phase with `requiredAction` set to `KILL_SUMMONS` does now, as the setting always said.
- **Mobs another mod refused** - A mod that cancels a spawn left the run waiting for a mob that was
  never in the world: its wave could not end, and a refused summon kept its boss immune for good.
- **A dungeon with no waves never spawned its boss** after a recruitment, and without a recruitment
  the bosses meant for the start of the run never came. Both ways of opening a run now do the same.
- **The final boss came early** - Killing a boss that came with the start of the run brought the
  final boss in the middle of the waves, and paused them.
- **Mobs that vanished** - A piglin zombified after fifteen seconds in the overworld and a zombie
  turned into a drowned in water. The new mob belonged to no run and was refused by the area while
  the old one was removed, so the mob disappeared, and a boss took its run with it. Dungeon mobs now
  stay what they are, and they no longer leave through portals.
- **Bosses gone without a death** - A boss removed without a death event, as the ender dragon and
  some modded bosses are, left the run waiting until its timer ran out. It now counts as defeated. A
  boss another mod removes comes back at the health and phase it had, and after three tries the run
  fails with a message and a line in the log naming what to check.
- **Mobs out of reach** - The spawn search looked at every block around the point and refused
  carpets, slabs and paths as floors, so in a carpeted room the nearest place it accepted was the
  roof or the far side of a wall. The configured point now comes first, and the search walks out
  from it through open space.
- **The world lost entities during a run** - An armor stand or a villager in the area of a running
  dungeon was deleted for good when its chunk loaded. Only monsters that would have despawned anyway
  are refused now, and starting a run now clears monsters only: villagers, animals, pets and named
  mobs stay.
- **Pillagers never attacked** - A pillager with no main hand configured stood there unarmed, since
  the game hands out its crossbow in a step dungeons skip. It now gets one. Write `minecraft:air` in
  `mainHand` to really leave it empty. Illusioners get their bow the same way.
- **The first phase of a boss was ignored** - Its multipliers, message and summons never applied, and
  a first phase below full health never started. Phases are also put in order when a config is read,
  so a file edited by hand no longer jumps straight to the last one.
- **Rewards lost on the death screen** - Items given to a dead player were lost with its inventory,
  which hit whoever was down when a teammate finished the boss, and a dead player lost its way back.
  Both now wait for the respawn.
- **Time warnings played only once** - They were remembered for the life of the server, so only a
  dungeon's first run after a restart announced them.
- **Leaving a recruitment closed the dungeon** - Whoever opened a recruitment and left put the dungeon
  on its availability timer for everyone, and was announced as having failed it.
- **Two runs at once** - A player in a run could start another one and was then pulled back by both.
- **What a phase command summons** was refused by the area, and so were the adds a modded boss spawns
  by itself. Both are let in now and leave with the run.
- **Phase speed** multiplied the default speed, not the one set in `customAttributes`.
- **Flight taken away for good** - A player who disconnected during a run did not get it back.
- **2147483647 lives left** - A dungeon with no death limit announced that after each death.
- **Attribute names between game versions** - On 26.1.2, `minecraft:generic.armor` and the like were
  unknown and ignored, so a dungeon written for 1.21.1 lost its armor. Either name works everywhere.
- **Mobs invisible in single player** - The area refused the client's copy of the run's mobs.
- **One broken dungeon stopped the whole server** - An exception in a dungeon's tick now goes to the
  log, once a minute, and the server keeps running.

### Added

- **Mobs nobody can reach are brought back** - Players are held inside the area, so a mob outside it
  can never be killed, and neither can one stuck in a wall. After five seconds it goes back to where
  it spawned. If nobody hits anything for two minutes, mobs that wandered off go back too, and after
  four minutes they come to the nearest player. A long walk to the next room moves nothing, and an
  optional boss nobody has to kill stays hidden. `settings.rescueStuckMobs` turns all of it off.
- **A boss's minions can always be found** - They glow after 15 seconds and are brought back to the
  boss after 30 if they strayed. After 60 seconds without a hit they come to the nearest player, and
  after `settings.summonLockMaxSeconds` (180 by default, 0 for never) the boss can be hit anyway. The
  warning now says how many are left.
- **`/arcadia_dungeon admin debug validate`** - Lists what is wrong with each dungeon's config:
  unknown mobs, items, effects and attributes, spawn points outside the area or in a dimension that
  does not exist, a boss after a wave that does not exist. The same list goes to the log at start
  and on reload. Nothing is refused because of it.
- **A dungeon says why it cannot start** - One with nothing in it, or monsters on Peaceful difficulty,
  now refuses with a message. Mobs and bosses that fail to spawn are named in the log. A dungeon with
  no waves whose bosses cannot come, because their mod was removed or an optional one stayed away,
  ends at once with no reward and no waiting time, instead of keeping its players until the timer.
- **Game tests on every target** - Forge 1.20.1 and NeoForge 26.1.2 now run them too, and a new one
  plays whole dungeons from the first wave to their completion.

### Changed

- **Your dungeons do not need any change** - Config files load as they are and the new settings take
  their default. Three things you may notice in a fight, because they are what the config always said:
  pillagers now shoot, a phase whose `requiredAction` is `NONE` no longer makes the boss immune, and a
  mob whose `customAttributes` raise its maximum health now starts with all of it, not at `health`.

### Correctifs

- **Boss qu'on ne pouvait pas taper, vagues qui n'arrivaient jamais** - Une partie suivait ses mobs
  à travers un objet que le jeu remplace dès qu'un chunk se décharge, ce qui arrive dès que personne
  n'est à proximité, typiquement quand un joueur meurt loin de l'entrée et réapparaît là-bas. Une
  vague prenait ça pour la mort de ses mobs et se terminait toute seule, puis la suivante faisait de
  même, et personne ne voyait jamais un mob. Un boss revenait du disque inconnu de sa partie : les
  coups ne comptaient plus pour ses phases, le tuer ne terminait rien, et un boss déchargé pendant
  ses cinq secondes de protection restait invulnérable pour de bon. Une partie suit désormais ses
  mobs par identifiant et garde chargés les chunks où ils se trouvent tant qu'elle en a besoin.
- **Restes des anciennes parties** - Un mob dont la partie s'est terminée pendant que son chunk était
  déchargé, ou dont le serveur a planté, restait dans le monde sans rien pour le gérer, boss
  invulnérables compris. Il est maintenant retiré au chargement de son chunk : ceux déjà présents
  dans votre monde disparaissent d'eux-mêmes.
- **Les sbires protégeaient leur boss quoi que dise la phase** - Chaque sbire rendait le boss immunisé.
  Seule une phase avec `requiredAction` à `KILL_SUMMONS` le fait désormais, comme l'a toujours dit
  ce réglage.
- **Mobs refusés par un autre mod** - Un mod qui annule une apparition laissait la partie attendre un
  mob qui n'a jamais été dans le monde : sa vague ne pouvait pas finir, et un sbire refusé gardait
  son boss immunisé pour de bon.
- **Un donjon sans vagues ne faisait jamais apparaître son boss** après un recrutement, et sans
  recrutement les boss prévus pour le début de la partie ne venaient jamais. Les deux façons de
  lancer une partie font maintenant la même chose.
- **Le boss final arrivait trop tôt** - Tuer un boss venu avec le début de la partie faisait venir le
  boss final au milieu des vagues, et les mettait en pause.
- **Mobs qui disparaissaient** - Un piglin se zombifiait après quinze secondes dans l'overworld et un
  zombie se changeait en noyé dans l'eau. Le nouveau mob n'appartenait à aucune partie et la zone le
  refusait pendant que l'ancien était retiré : le mob disparaissait, et un boss emportait sa partie
  avec lui. Les mobs de donjon restent désormais ce qu'ils sont, et ne partent plus par les portails.
- **Boss partis sans mourir** - Un boss retiré sans événement de mort, comme l'ender dragon et certains
  boss moddés, laissait la partie attendre jusqu'à la fin du temps. Il compte maintenant comme vaincu.
  Un boss retiré par un autre mod revient avec la vie et la phase qu'il avait, et après trois essais
  la partie échoue avec un message et une ligne de log qui dit quoi vérifier.
- **Mobs hors de portée** - La recherche d'apparition regardait chaque bloc autour du point et refusait
  les tapis, les dalles et les chemins comme sols : dans une salle avec des tapis, le premier endroit
  accepté était le toit ou l'autre côté d'un mur. Le point configuré passe maintenant en premier, et
  la recherche part de lui à travers l'espace libre.
- **Le monde perdait des entités pendant une partie** - Un porte-armure ou un villageois dans la zone
  d'un donjon en cours était supprimé pour de bon au chargement de son chunk. Seuls les monstres qui
  auraient de toute façon disparu sont maintenant refusés, et lancer une partie n'efface plus que les
  monstres : les villageois, les animaux, les familiers et les mobs nommés restent.
- **Les pillards n'attaquaient jamais** - Un pillard sans arme configurée restait là sans rien, car le
  jeu donne son arbalète à une étape que les donjons sautent. Il en reçoit une maintenant. Écrivez
  `minecraft:air` dans `mainHand` pour vraiment le laisser sans arme. Les illusionnistes reçoivent
  leur arc de la même façon.
- **La première phase d'un boss était ignorée** - Ses multiplicateurs, son message et ses sbires ne
  s'appliquaient jamais, et une première phase sous la vie maximale ne démarrait pas. Les phases sont
  aussi remises en ordre à la lecture d'une config, donc un fichier édité à la main ne saute plus
  directement à la dernière.
- **Récompenses perdues sur l'écran de mort** - Les objets donnés à un joueur mort disparaissaient avec
  son inventaire, ce qui touchait celui qui était à terre quand un coéquipier finissait le boss, et un
  joueur mort perdait son chemin de retour. Les deux attendent désormais la réapparition.
- **Les alertes de temps ne jouaient qu'une fois** - Elles étaient retenues pendant toute la vie du
  serveur, donc seule la première partie d'un donjon après un redémarrage les annonçait.
- **Quitter un recrutement fermait le donjon** - Celui qui ouvrait un recrutement puis partait mettait
  le donjon sous son délai de disponibilité pour tout le monde, et était annoncé comme ayant échoué.
- **Deux parties à la fois** - Un joueur en partie pouvait en lancer une autre et se faisait ensuite
  ramener par les deux.
- **Ce qu'une commande de phase invoque** était refusé par la zone, tout comme les renforts qu'un boss
  moddé fait apparaître lui-même. Ils entrent maintenant et repartent avec la partie.
- **La vitesse de phase** multipliait la vitesse par défaut, pas celle de `customAttributes`.
- **Le vol retiré pour de bon** - Un joueur déconnecté pendant une partie ne le récupérait pas.
- **2147483647 vies restantes** - Un donjon sans limite de morts annonçait cela après chaque mort.
- **Noms d'attributs entre versions du jeu** - En 26.1.2, `minecraft:generic.armor` et les autres
  étaient inconnus et ignorés : un donjon écrit pour la 1.21.1 perdait son armure. Les deux noms
  fonctionnent désormais partout.
- **Mobs invisibles en solo** - La zone refusait la copie côté client des mobs de la partie.
- **Un donjon cassé arrêtait tout le serveur** - Une exception pendant le tick d'un donjon va désormais
  dans le log, une fois par minute, et le serveur continue de tourner.

### Ajouts

- **Les mobs que personne ne peut atteindre sont ramenés** - Les joueurs sont retenus dans la zone,
  donc un mob en dehors ne peut jamais être tué, pas plus qu'un mob coincé dans un mur. Après cinq
  secondes, il retourne là où il est apparu. Si personne ne frappe rien pendant deux minutes, les
  mobs éloignés y retournent aussi, et après quatre minutes ils viennent au joueur le plus proche. Une
  longue marche jusqu'à la salle suivante ne déplace rien, et un boss optionnel que personne n'est
  obligé de tuer reste caché. `settings.rescueStuckMobs` désactive tout cela.
- **Les sbires d'un boss peuvent toujours être trouvés** - Ils brillent après 15 secondes et sont
  ramenés au boss après 30 s'ils se sont éloignés. Après 60 secondes sans un coup, ils viennent au
  joueur le plus proche, et après `settings.summonLockMaxSeconds` (180 par défaut, 0 pour jamais) le
  boss peut être frappé quand même. L'avertissement indique maintenant combien il en reste.
- **`/arcadia_dungeon admin debug validate`** - Liste ce qui ne va pas dans la config de chaque donjon :
  mobs, objets, effets et attributs inconnus, points d'apparition hors de la zone ou dans une dimension
  qui n'existe pas, boss après une vague qui n'existe pas. La même liste va dans le log au démarrage
  et au rechargement. Rien n'est refusé à cause d'elle.
- **Un donjon dit pourquoi il ne peut pas démarrer** - S'il ne contient rien, ou des monstres en
  difficulté Paisible, il refuse maintenant avec un message. Les mobs et boss qui n'apparaissent pas
  sont nommés dans le log. Un donjon sans vagues dont les boss ne peuvent pas venir, parce que leur mod
  a été retiré ou qu'un boss optionnel n'est pas venu, se termine aussitôt sans récompense ni temps
  d'attente, au lieu de garder ses joueurs jusqu'à la fin du temps.
- **Des game tests sur chaque cible** - Forge 1.20.1 et NeoForge 26.1.2 les exécutent aussi, et un
  nouveau joue des donjons entiers de la première vague jusqu'à la fin.

### Modifications

- **Vos donjons n'ont besoin d'aucun changement** - Les fichiers de config se chargent tels quels et
  les nouveaux réglages prennent leur valeur par défaut. Trois choses peuvent se remarquer en combat,
  parce que c'est ce que la config a toujours dit : les pillards tirent maintenant, une phase dont le
  `requiredAction` est `NONE` ne rend plus le boss immunisé, et un mob dont les `customAttributes`
  augmentent la vie maximale commence avec toute sa vie, plus à `health`.

---

## [2.0.1] - 2026-11-05

### Added

- **Language files you can edit** - The text players read now lives in
  `config/arcadia/dungeon/lang/en_us.json` and `fr_fr.json`, written on first start. Colour codes
  (`&6`) and placeholders (`%dungeon%`) work in every line, and a change is picked up by a restart
  or `/arcadia_dungeon admin debug reload`. An update adds the lines it brings and never touches
  the ones already there.
- **Your own language** - Copy `en_us.json` to, say, `es_es.json` and translate it. Players whose
  game is in that language get it, and a line the file does not have comes from `en_us`. To give
  everyone one language whatever their game is set to, write `{"language": "es_es"}` in
  `config/arcadia/dungeon/language.json`. The default, `"auto"`, follows each player's game.

### Fixed

- **Dungeon messages stayed in French whatever the config said** - Recruitment, countdowns, gates
  closing, waves, bosses, deaths, end of run, the leaderboards and the `status`, `progression`,
  `top` and `stats` commands were written into the code. They are all in the language files now.
- **`recruitmentMessage` was never read** - The field was saved in every dungeon and offered by
  `setmessage recruitment`, and the announcement ignored it. A dungeon's own text now replaces the
  announcement, with the join button after it.
- **The Dungeons panel could show raw keys** - A player without the mod on their client, which is
  the point of a server-side mod, read `arcadia_dungeon.panel.title` instead of a title. The server
  now sends the text itself.
- **`&c&l` lost its colour** - Each code replaced the one before it, so that line came out bold and
  white. Codes now combine the way the game reads them.

### Changed

- **Dungeon announcements are optional overrides** - `startMessage`, `completionMessage`,
  `failMessage`, `availabilityMessage` and `recruitmentMessage` are empty by default and the
  language files answer instead. A config still holding one of the old French defaults is treated
  as empty, and a message you wrote yourself is kept.

Admin commands (`/arcadia_dungeon admin ...`) and the example dungeon's content are still in French.

### Ajouts

- **Des fichiers de langue modifiables** - Le texte lu par les joueurs se trouve désormais dans
  `config/arcadia/dungeon/lang/en_us.json` et `fr_fr.json`, écrits au premier démarrage. Les codes
  couleur (`&6`) et les variables (`%dungeon%`) fonctionnent sur chaque ligne, et une modification
  est prise en compte au redémarrage ou avec `/arcadia_dungeon admin debug reload`. Une mise à jour
  ajoute ses nouvelles lignes sans jamais toucher à celles qui existent.
- **Votre propre langue** - Copiez `en_us.json` en `es_es.json`, par exemple, et traduisez-le. Les
  joueurs dont le jeu est dans cette langue la reçoivent, et une ligne absente du fichier vient de
  `en_us`. Pour imposer une langue à tout le monde quel que soit leur jeu, écrivez
  `{"language": "es_es"}` dans `config/arcadia/dungeon/language.json`. La valeur par défaut,
  `"auto"`, suit le jeu de chaque joueur.

### Correctifs

- **Les messages de donjon restaient en français quoi que dise la config** - Le recrutement, les
  comptes à rebours, la fermeture des portes, les vagues, les boss, les morts, la fin de partie, les
  classements et les commandes `status`, `progression`, `top` et `stats` étaient écrits dans le
  code. Tout se trouve maintenant dans les fichiers de langue.
- **`recruitmentMessage` n'était jamais lu** - Le champ était enregistré dans chaque donjon et
  proposé par `setmessage recruitment`, mais l'annonce l'ignorait. Le texte propre à un donjon
  remplace maintenant l'annonce, suivi du bouton pour rejoindre.
- **Le panneau Donjons pouvait afficher des clés brutes** - Un joueur sans le mod sur son client, ce
  qui est tout l'intérêt d'un mod server-side, lisait `arcadia_dungeon.panel.title` au lieu d'un
  titre. Le serveur envoie désormais le texte lui-même.
- **`&c&l` perdait sa couleur** - Chaque code remplaçait le précédent, la ligne sortait donc en gras
  et en blanc. Les codes se combinent maintenant comme le jeu les lit.

### Modifications

- **Les annonces de donjon deviennent des remplacements optionnels** - `startMessage`,
  `completionMessage`, `failMessage`, `availabilityMessage` et `recruitmentMessage` sont vides par
  défaut et les fichiers de langue prennent le relais. Une config qui contient encore l'un des
  anciens textes français par défaut est considérée comme vide, et un message écrit par vos soins
  est conservé.

Les commandes d'administration (`/arcadia_dungeon admin ...`) et le contenu du donjon d'exemple
restent en français.

---

## [2.0.0] - 2026-10-26
### Correctifs

- **Les pommes dorées ne faisaient rien dans un donjon** - Un donjon refuse tout effet bénéfique sauf autorisation préalable, et les pommes dorées sont censées être l’exception. L’autorisation était écrite à la fin de la consommation, que NeoForge signale après que les effets ont déjà été proposés et refusés : la pomme était donc mangée pour rien, sans Régénération ni Absorption, et sans Résistance ni Résistance au feu pour une pomme enchantée. Elle est maintenant écrite au début de la consommation, trente-deux ticks plus tôt, et la fenêtre ouverte est courte pour qu’une bouchée annulée ne laisse aucune brèche.

### Fixed

- **Golden apples did nothing inside a dungeon** - A dungeon refuses every beneficial effect unless it has been allowed in advance, and golden apples are meant to be the exception. The allowance was written when the apple finished being eaten, which NeoForge posts after the effects have already been offered and refused, so the apple was consumed for nothing: no Regeneration, no Absorption, and for an enchanted one no Resistance or Fire Resistance either. It is now written when the player starts eating, about thirty two ticks earlier, and the window it opens is short so a cancelled bite leaves no gap.


### Added

- **Translation files** — The panel wrote its own text, in French on two targets and English on the
  third, so whichever language a player chose, two targets of three answered in the other one. Ten
  keys now, with `en_us` and `fr_fr` on every target, and the French has its accents back.
- **A Dungeons panel in the hub** — Reached from the hub rather than by command, listing every
  dungeon with its state: recruiting, running, on cooldown, or already cleared.

### Changed

- **Three targets** — Forge 1.20.1 and NeoForge 26.1.2 join NeoForge 1.21.1, with the shared code
  under `common/<minecraft version>`.
- **The close button is gone** — The panel already prints "Press ESC to close" under its toolbar,
  so the button spent a column repeating the keyboard.

### Ajouts

- **Fichiers de traduction** — Le panneau écrivait son propre texte, en français sur deux cibles et
  en anglais sur la troisième : quelle que soit la langue choisie, deux cibles sur trois
  répondaient dans l'autre. Dix clés désormais, avec `en_us` et `fr_fr` sur chaque cible, et le
  français a retrouvé ses accents.
- **Un panneau Donjons dans le hub** — Accessible depuis le hub plutôt que par commande, listant
  chaque donjon avec son état : recrutement, en cours, en temps de recharge, ou déjà terminé.

### Modifications

- **Trois cibles** — Forge 1.20.1 et NeoForge 26.1.2 rejoignent NeoForge 1.21.1, le code partagé
  vivant sous `common/<version de minecraft>`.
- **Le bouton Fermer a disparu** — Le panneau écrit déjà « Press ESC to close » sous sa barre, donc
  le bouton dépensait une colonne à répéter le clavier.
