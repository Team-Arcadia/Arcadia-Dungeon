# Les Cimes

Donjon `arcadia_dungeon:peaks` : une montagne-forteresse de chevaliers de pierre, taillée dans la roche. Ce document
couvre d'abord ses ennemis, son mini-boss et son boss ; le kit de salles, la génération en actes et les fragments de
récit s'y ajouteront.

![Les ennemis des Cimes](images/cimes/alignement.png)

Identité : roche sombre (ardoise, basalte, tuf), bronze et vert-de-gris, étoffes rouge sombre et ocre, filons de
cristal ambré lumineux. Statues qui s'animent : gestes lourds, anguleux, poids dans les épaules. Aucun engrenage, aucun
tuyau : rien de commun avec le sanctuaire. Les textes du donjon sont neutres (montagne, chevaliers, sans nom propre) et
remplaçables par datapack et pack de ressources.

## Ennemis

Tous suivent les règles de [ENNEMIS.md](ENNEMIS.md) : anticipation annoncée au sol, coup, reprise ; cible et point visé
figés au début du geste ; serveur seul juge ; données `dungeon_enemy/<entité>.json` (vie, dégâts, armure, vitesse, `xp`,
`loot_chance`, et par attaque anticipation, reprise, recharge, portée, rayon, dégâts, `enabled`), réglables dans le menu
d'administration et exportables en datapack.

| Entité | Rôle | Gestes (anticipation → coup) |
|---|---|---|
| `peaks_squire` Écuyer de roche | piétaille | `slash` : bande courte ; `cleave` (après deux tailles) : large bande ; `lunge` (cible à 3,5-7 blocs) : ligne tracée, course, sonné contre un mur |
| `peaks_bulwark` Porte-pavois | protège | pavois : 40 % seulement des dégâts de face, sauf pendant sa reprise ; `shove` : bande, fort recul ; `quake` : disque autour de lui ; `ward` : cercle ambré, puis les alliés du cercle ont Résistance II pendant 5 s |
| `peaks_pikeman` Piquier | tient à distance (4,5 blocs) | `thrust` : longue bande fine ; `sweep` (cible trop près) : disque qui repousse ; `backstep` (cible au contact) : bond en arrière sans dégât, puis riposte annoncée par sa propre bande 10 ticks avant |
| `peaks_hound` Molosse de pierre | harcèle | `bite` : bande très courte ; `pounce` (4-9 blocs) : cercle d'atterrissage, saut en cloche, coup à l'arrivée ; `dart` (après une morsure) : ligne à travers la cible, il ressort de l'autre côté |
| `peaks_golem` Golem de minerai | élite, contrôle la zone | `hurl` : disque de rocher sur la cible, rocher lancé à la fin de l'anticipation, impact 14 ticks après ; `barrage` : trois rochers (cible et deux côtés) à 6 ticks d'écart, dont les gravats brûlent 3 s ; `quake` : disque autour de lui |
| `peaks_captain` Capitaine à la bannière | mini-boss | voir plus bas |
| `peaks_champion` Champion des cimes | boss | voir plus bas |

Les rochers : la zone annoncée (`hazard`, style `ROCK`) porte les dégâts ; `peaks_rock` n'est que l'image du rocher en
vol (amas de blocs en volume, dessiné par le client sur sa trajectoire, sans paquet de mouvement), ni sauvegardée ni
invocable. Styles de zone ajoutés : `ROCK` (rocher), `RISE` (roche qui surgit), `WARD` (protection, sans danger).

## Mini-boss : Capitaine à la bannière

![Bannière plantée](images/cimes/capitaine-banniere.png)

Il porte une bannière dans le dos et la plante dès que le combat s'engage (`plant` : cercle ambré, puis l'entité
`peaks_banner` apparaît). Tant qu'elle est debout, toutes les 2 s (`pulse.cooldown_ticks`), les ennemis dans son rayon
(`pulse.radius`, 9 blocs) reçoivent Force et Résistance pour 3 s. Objectif secondaire : l'abattre (30 points de vie,
seuls les joueurs l'entament). Elle tombée : les alliés perdent leur élan aussitôt, le capitaine chancelle (`stagger`,
3 s à genoux : la fenêtre), et il lui faut 20 s avant d'en replanter une. Elle tombe aussi avec lui.

Autres gestes : `cleave` (large bande), `charge` (cible à plus de 5 blocs : ligne, course), `rally` (cercles de roche
d'où sortent deux écuyers, tant qu'il a moins de trois alliés ; en partie, renforts suivis par le combat et sans butin).

## Boss : Champion des cimes

![Champion des cimes](images/cimes/champion.png)

Colosse-chevalier de pierre à l'épée colossale. Portées et rayons suivent sa taille (`scale` du donjon). Trois phases :

| Phase | Entrée | Gestes |
|---|---|---|
| 1. Duel | début | `cleave` : large bande ; `sweep` : grand disque ; `lunge` (cible à plus de 6 blocs) : ligne, course, sonné contre un mur |
| 2. Piliers | seuil du donjon (`phase_two.health_threshold`) en partie, 66 % de sa vie hors partie | `pillars` : cercles fissurés (3, plus un par joueur, 6 au plus) autour du centre de l'arène, puis de vrais piliers de 3 blocs ; `shockwave` : disque sur toute l'arène, qui frappe tout joueur qu'aucun bloc ne cache du boss : on s'abrite derrière un pilier ; l'onde brise les piliers 8 ticks après |
| 3. Éboulement | 33 % de sa vie | l'arène se referme : le rayon sûr perd 1,5 bloc toutes les 8 s (`collapse.cooldown_ticks`) jusqu'à `collapse.range` (7 blocs), chaque palier fait tomber une couronne de rochers annoncés, et chaque seconde un rocher annoncé vise qui reste dehors ; `plunge` : rocher annoncé sous chaque joueur et disque autour de lui, puis il reste planté 3,5 s et encaisse 1,5 fois les dégâts : la fenêtre de contre-attaque |

![Piliers et onde de choc](images/cimes/champion-onde.png)

L'onde n'est lancée que lorsque la pose est finie et qu'au moins un pilier est monté sur ses 3 blocs (abri garanti) ;
sinon le boss attend et refait surgir des piliers. Les piliers sont posés et retirés par `world/WorldWork` (budget du serveur), jamais dans un bloc occupé ni sur un
joueur ; seuls les blocs réellement posés sont retenus et retirés (à l'onde, au bout de 30 s, en phase 3, à sa mort et
à son retrait ; gardés dans sa sauvegarde). Recherches d'entités : une par geste ou par seconde, jamais par tick.
Intro : mise en scène à l'entrée dans l'arène (voir « Introduction du champion »). Tenue de l'épée (`PeaksSwordGrip`) : chaque pose
donne la main droite, la direction de la lame et la part de la main gauche ; le solveur en tire les deux bras (rigides)
et l'arme, poignée dans les poings. Phase 1 : épée traînée derrière lui d'une main, pointe au sol, épaule droite basse ;
phases 2 et 3 : garde à deux mains ; coups lourds à deux mains, buste de profil. Mort mise en scène, 3,5 s calées sur
`peaks.champion_death` puis 2,5 s d'épée seule (`PeaksChampionEntity.DEATH_*`, 120 ticks avant le retrait de l'entité ;
la victoire, le butin et le nettoyage partent toujours du coup fatal) : il vacille, plante l'épée (1,0 s), tombe à
genoux dessus (1,5 s), ses filons s'éteignent par vagues du cœur aux extrémités, la roche craque (2,1 s), il s'effrite
de haut en bas, l'épée reste plantée avec une dernière lueur. Captures `docs/images/cimes/tenue-*.png` et
`mort-*.png` (`-Pselftest=peaks,champion` : le boss seul). Vie, dégâts et taille : fixés par le donjon selon le nombre
de joueurs et la difficulté, comme pour le sanctuaire.

![Éboulement](images/cimes/champion-eboulement.png)

### Introduction du champion

Ajoutée le 01/12/2026. Quand un joueur de la partie entre dans l'arène, le champion apparaît agenouillé au centre,
l'épée colossale plantée dans la roche, tourné vers le joueur le plus proche, et joue son entrée avant le combat.

| Temps (8 s, 160 ticks) | Champion (`PeaksBossPoses.entrance`) | Caméra (`BossIntro`, trajet `STAGED`) | Effets et sons (`BossIntroFx`) |
| --- | --- | --- | --- |
| 0 à 35 % | un genou à terre, tête basse, mains sur l'épée, presque éteint | sort du noir au ras du sol devant la lame, monte le long de lui | roche fendue qui rougeoie, fumée, braises ; `peaks.rock_crack` grave |
| 35 à 52 % | il force : tout le corps tremble, la lame remonte, ses filons d'ambre s'allument | tourne autour de lui | gravats par à-coups, muret d'ambre et poussière en volume, secousses ; `peaks.rock_crack`, `peaks.champion_sword` |
| 52 % | l'épée sort et part au-dessus de sa tête, il se relève | passe de trois quarts | gerbe de gravats, nuage de poussière, onde courte (anneau à bande verticale) ; `peaks.rock_impact` |
| 52 à 72 % | debout, épée haute | redescend en contre-plongée | les filons d'ambre courent dans le sol de l'arène |
| 72 à 90 % | rugit, cambré, bras écartés, cape et épaulières soulevées, lueur à blanc | contre-plongée, recule | onde et colonne d'ambre, étincelles, secousse ; `peaks.champion_roar` ; titre du boss à l'écran |
| 86 à 100 % | reprend sa garde | revient en douceur à la vue du joueur (1re ou 3e personne) | les filons s'éteignent |

![Départ au sol](images/cimes/intro-depart-sol.png)
![Arrachage](images/cimes/intro-arrachage.png)
![Rugissement et titre](images/cimes/intro-rugissement.png)

Ensuite seulement vient son dialogue (`dungeon_dialogue/boss/peaks*.json`), dans la boîte des personnages, avec sa
vignette : la caméra, revenue au joueur, se tourne vers lui comme pour les autres boss.

![Dialogue et vignette](images/cimes/intro-dialogue.png)

- Serveur (`combat.CombatBoss.stageIntro`) : un boss qui déclare une entrée (`ArcadiaBoss.introTicks`, `intro`) la joue
  une seule fois par partie, à sa première apparition, à la place de l'apparition commune (`boss_spawn`). Pendant
  toute la grâce (entrée puis dialogue : 160 ticks + 50 par réplique) il est sans IA et invulnérable, les joueurs de
  la partie ne prennent aucun dégât (`CombatTracker.shielded`, événement de dégât entrant annulé, protection qui
  tombe seule), la barre de boss est cachée. Un boss remis pendant sa grâce reste figé et intouchable. Un joueur
  arrivé après le début ne reçoit ni caméra ni dialogue : il voit le champion finir son geste (pose lue dans les
  données de l'entité : `introProgress`) et n'a ni barre ni musique de boss tant qu'il est figé.
- Annonce : paquet `skill_fx` existant, événements `boss_intro_staged` et `boss_intro_brief` (`BossTimelines`) ; aucun
  paquet ajouté, protocole inchangé (version 21).
- « Aller droit au but » (onglet Options du hub, préférence gardée par le serveur) : le joueur reçoit la version
  courte (2 s, 40 ticks : un seul plan, titre, retour) sans dialogue. Si tous les joueurs l'ont cochée, le champion
  joue lui aussi son entrée en 2 s et le combat commence aussitôt ; sinon il la joue en entier pour les autres.
- Passer : Espace, Entrée ou clic gauche (les touches d'une réplique) rendent la caméra et ouvrent le dialogue ; Échap
  passe tout. Le boss reste figé jusqu'à la fin de la grâce du serveur. L'option « Intro des boss » décochée : ni
  caméra ni bandes, le dialogue joue tout de suite.
- Caméra : `client.fx.CameraPath` (spline de Catmull-Rom par clés, le calcul du voyage dans la brume, que
  `MistCamera` utilise aussi) posée par le même mixin (`CameraMistMixin`) ; clés en angle, distance et hauteurs
  relatives au boss (distance bornée à 9,5 blocs). Seuls les joueurs à moins de 64 blocs sont emmenés.
- Musique : `peaks.music.boss` ne démarre qu'à la fin de l'intro (`MusicDirector`, `BossIntro.bossHeld`) ; le morceau
  de l'acte continue jusque-là.
- Vignettes : `python tools/models/generate_portraits.py` dessine aussi `champion` et `capitaine` (`captain`), heaume
  de roche cerclé d'ocre, fente du regard et filons d'ambre, couronne de monolithes et cœur d'ambre pour le
  champion ; `textures/gui/portrait/champion.png`, `captain.png`. Le champion la porte par le `speaker` de ses trois
  dialogues ; celle du capitaine est prête pour un futur dialogue.
- Preuves : GameTests `PeaksIntroGameTests` (`-Pgametests=peaks`) ; auto-test `-Pselftest=peaks` (images
  `intro-*.png`).

## Sons

Événements dédiés (`ModSounds`, `sounds.json`), sur des sons dédiés (`sounds/peaks/*.ogg`, générés puis convertis en OGG mono), qui remplacent les bruitages provisoires à d'autres
hauteurs. À produire : `peaks.step` (pas de pierre), `peaks.rock_crack` (roche qui craque, annonce), `peaks.rock_impact`
(rocher qui s'écrase), `peaks.rock_throw`, `peaks.hound_growl`, `peaks.hound_bite`, `peaks.shield_ward` (pavois planté),
`peaks.banner_plant`, `peaks.banner_pulse` (battement grave), `peaks.banner_break`, `peaks.captain_rally` (cri de
ralliement), `peaks.champion_roar`, `peaks.champion_sword` (lame colossale), `peaks.pillar_rise`, `peaks.pillar_break`,
`peaks.shockwave`, `peaks.collapse` (éboulement long), `peaks.champion_death`. Restent sur des sons vanilla : coups
reçus (ardoise), bouclier, enclume du mur heurté.

## Modèles

`python tools/models/generate_peaks_models.py` (formes dans `peaks_shapes.py`, peinture de la roche, des filons et de
l'héraldique) : textures, sources `art/blockbench/peaks_*.bbmodel`, géométries `client.entity.enemy.Peaks*Geometry`.
Animations en code : `PeaksPoses`, `PeaksBossPoses`. Effets : `client.fx.PeaksFx`.

## Preuves

- GameTests `PeaksGameTests` et `PeaksBossGameTests`, espace `arcadia_dungeon_peaks` (`-Pgametests=peaks`) : données,
  choix de l'IA, alerte avant tout dégât, recharges, pavois et rempart, repli, bond, rochers et gravats, bannière
  (plantée, galvanise, abattue, retirée avec le capitaine), trois phases, piliers (annoncés, posés, abri, brisés,
  retirés avec le boss), éboulement borné et annoncé, fenêtre de l'épée plantée, nettoyage à sa mort.
- Auto-test `-Pselftest=peaks` : anticipation et coup de chaque geste, bannière, phases du boss, mort, vues de contrôle
  du volume ; `-Pselftest=vitrine` : les huit modèles sur fond neutre.

## Fragments de récit

Huit gravures neutres (`peaks_fragment_1` à `peaks_fragment_8`) racontent l'ordre de chevaliers sans nom qui a taillé
la forteresse : 1 seuil, 2 mines, 3 forge, 4 corniche, 5 sanctuaire du sommet, 6 à 8 fragments cachés des pièces
latérales (confidences, bonus).

Données : `data/<ns>/dungeon_fragment/<id>.json`, rechargées avec les datapacks (`/reload`), parser et validation
dans `core/fragment` (`FragmentParser`, test `FragmentParserTest`).

```json
{ "schema_version": 1, "dungeon": "arcadia_dungeon:peaks", "order": 3,
  "title": "arcadia_dungeon.fragment.peaks_fragment_3.title",
  "text": "arcadia_dungeon.fragment.peaks_fragment_3.text", "xp": 10 }
```

- `dungeon` : donjon qui range le fragment dans le codex ; `order` : rang dans le récit (1 à 64, unique par donjon).
- `title`, `text` : clés de traduction, comme les répliques des dialogues : un datapack change la clé, un pack de
  ressources change le texte (fichiers de langue `fr_fr` / `en_us`). Texte court, 2 à 4 phrases.
- `xp` : expérience de classe donnée à la première lecture (0 à 1000, 10 par défaut ; 20 pour les fragments cachés).

Marqueur `fragment` (point, `facing` horizontal = côté gravé) : `fragment` = id du fragment, `style` = `stele`
(défaut : stèle d'ardoise à filon ambré) ou `lectern` (pupitre de bronze portant une tablette gravée). Au départ de la
partie, `marker/FragmentMarker` pose le bloc du mod `arcadia_dungeon:fragment_stele` (états `facing`, `style`, `lit`)
par `world/WorldWork`, avec l'id du fragment dans son entité de bloc ; aucun travail au tick. Modèles et textures :
`tools/models/generate_fragment_models.py` (source `art/blockbench/fragment_stele.bbmodel`).

Lecture : clic droit, permis en mode aventure (`fragment/FragmentSetup`, comme le coffre de donjon), à 6 blocs au plus,
une lecture par demi-seconde et par joueur. Le serveur marque le fragment découvert pour CE joueur
(`fragment/FragmentStore`, partie `fragments` du fichier du joueur : gardée à la mort et à la reconnexion), donne
l'expérience la première fois, joue `arcadia_dungeon:fragment.read` et envoie le codex (`net/FragmentState`) qui ouvre
l'écran de lecture (`client/fragment/FragmentScreen` : titre gravé, texte dévoilé ligne à ligne, « Fragment 3 / 8 »).
Le titre et le texte d'un fragment ne partent vers un joueur qu'une fois qu'il l'a découvert ; des autres, seul le
compte par donjon est envoyé. Le codex part aussi à la connexion et après `/reload`.

Indice : tant que le joueur n'a pas lu une stèle, son filon respire (halos face caméra, halo au sol, braises ambrées
qui montent, `client/fragment/FragmentGlow`) ; une stèle lue se tait.

Codex : onglet Quêtes du hub, bascule « Journal de quêtes | Codex » en tête (`client/hub/CodexView`) : par donjon, le
compte « 3 / 8 » et sa jauge, puis les fragments dans l'ordre ; les lus se relisent d'un clic, les autres restent
« ??? ».

Export : exporté sous un autre espace de noms, un donjon emporte ses fragments (`dungeon_fragment`, champ `dungeon`
réécrit) ; sous l'espace d'origine, le pack d'origine les fournit déjà. Les fragments ne se modifient pas en jeu
(pas de catégorie dans l'administration) : ils se règlent par datapack. Un datapack tiers sans pack de ressources
affiche les clés brutes (`title`, `text` sont des clés de traduction). Un pack de ressources ajouté à la main dans
`options.txt` doit être listé après `vanilla` et `mod_resources`, sinon il passe sous les ressources des mods ; par
l'écran des packs ou en pack serveur, l'ordre est bon.

## Éboulements

Deux mécanismes partagent la même chute (`marker/RockVolley`) : points d'impact tirés dans la zone par une graine
(seed de la partie, marqueur, déclenchement ; jamais `Math.random`), sol et plafond cherchés au-dessus de chacun, puis
pour chaque impact une zone annoncée `HazardEntity` style `ROCK` sans dégât (cercle, gravillons, poussière qui se
détache du plafond, éclats et secousse légère à l'impact) et un `PeaksRockEntity` retardé (`entity/enemy/PeaksRocks`) :
son ombre, un disque sombre légèrement bombé, grandit et fonce au sol dès le début du télégraphe, puis le rocher sort
du plafond et tombe en 12 ticks. Les dégâts sont portés par le mécanisme, au tick exact de l'impact, aux joueurs dont
les pieds sont sous le rocher (rayon + demi-largeur, jusqu'à 2,6 blocs au-dessus du sol), une fois par salve, bornés
par `TrapKind.hit` (45 % de la vie maximale au plus). Aucun dégât sans télégraphe.

**Piège `rockfall`** (marqueur `trap`, zone) : tous les déclencheurs, le désarmement (noyau : un étai de pierre fendu
cerclé de bronze, cœur d'ambre, `tools/models/generate_rockfall_models.py`), l'éditeur et l'essai sans dégâts comme les
autres pièges. Télégraphe 34 ticks au moins, 2 à 8 rochers (zone / 3) étalés sur 15 ticks. Pas de gravats.

**Événement `collapse`** (`marker/CollapseEvent`, zone) : une fois par partie. `trigger` : `proximity` (un joueur à
moins de `radius` blocs de la zone), `room` (entrée dans la salle), `linked` (visé par une `trigger_zone` ou un `lever`),
`cleared` (ennemis vus dans la salle puis tous morts, examen toutes les 20 ticks). Télégraphe `telegraph_seconds`, au
moins 44 ticks, grondement `peaks.collapse` et craquement ; 3 à 16 rochers (zone / 3) sur 16 ticks, dégâts selon
`power`. Puis les gravats (`marker/RubblePile`, bloc `arcadia_dungeon:rubble`, incassable, sans objet, texture de roche
fracturée à éclats ambrés générée par le même script) :

- tas tiré par la graine sur `height` blocs depuis le sol de chaque colonne : plein au centre, effrité au bord, jamais
  de colonne vide au sol ; posé de bas en haut par `world/WorldWork` (budget du serveur), uniquement dans des cases
  d'air mémorisées (une colonne s'arrête sous un bloc du décor), jamais dans une case où se tient un joueur ou une
  créature vivante : la case attend les examens suivants (toutes les 5 ticks) puis est abandonnée après 12 examens ;
- dégagement : une prise invisible (`entity/RubbleEntity`) enveloppe le tas ; tout coup d'un joueur qui la touche
  compte (clic gauche sur les gravats, même en mode aventure, attaque ou compétence), 4 ticks au moins entre deux
  coups. Il en faut `hits` x (1 + 0,35 par joueur en plus). Au-dessus du tas, un anneau de pierres d'ambre s'allume
  une à une (`client/fx/RubbleFx`), avec éclats et étincelles à chaque coup ;
- les gravats cèdent couche par couche (du haut, une toutes les 8 ticks, poussière, `peaks.rubble_clear`, secousse
  légère proche) quand les coups suffisent, et dans tous les cas après `clear_seconds` : minuteur du serveur,
  indépendant des joueurs.

Jamais de blocage définitif : le minuteur ci-dessus ; à la fin de la partie (`close`), tout ce qui a été posé est
retiré tout de suite ; un mécanisme qui tombe en erreur est fermé aussitôt par `MarkerRuntime` (gravats retirés) ; une
pose qui échoue dans `WorldWork` retire ce qu'elle avait posé. Un joueur ou une créature qui se retrouve dans un bloc
du tas en fait sauter la case à l'examen suivant (ni étouffement ni mob coincé). Seules les cases réellement posées, et
encore des gravats, sont retirées.

`chance` < 1 : tiré à la génération par `TrapDraw` comme les pièges facultatifs (chance qui monte avec la profondeur),
sur un flux de hasard à part (`collapses`) : un éboulement ne décale aucun tirage de piège ; retiré, il emporte la
`trigger_zone` ou le levier qui ne visaient que lui. Aucun éboulement dans une pièce sans piège (départ, boss, repos).

Sons (dédiés depuis, `sounds/peaks/` ; anciens branchements provisoires) : `peaks.dust_fall` (telegraph grave), `peaks.rubble_hit` (guardian_slam
aigu), `peaks.rubble_clear` (boss_slam grave), plus `peaks.rock_crack`, `peaks.rock_impact` et `peaks.collapse`.

Preuves : `RockfallGameTests` (espace `arcadia_dungeon_peaks`), `CollapseDrawTest` (core), selftest
`-Pselftest=rockfall` (captures `chute-rochers-*` et `eboulement-*`).

## Décors en volume, ciel et brouillard

### Marqueur `decor`

Décor dessiné par le client seulement : aucun bloc, aucune collision, aucune entité ni aucun tick serveur. Au départ
d'une partie, les marqueurs `decor` de l'instance (déjà tournés avec leur pièce) forment une liste statique
(`marker/DecorSync`), envoyée à chaque joueur à son entrée dans l'instance par le paquet `DecorState` (morceaux de 128
décors, 2 048 au plus), effacée à sa sortie ; aussi envoyée à l'opérateur qui visite un donjon posé par
`/arcadia_dungeon generate`. Le client (`client/decor`) garde la liste, l'oublie hors de la dimension des donjons, et ne
dessine que les décors à moins de 64 blocs et devant la caméra, les plus proches d'abord (48 au plus ; 28 et 12 avec
l'option « Particules » réduite ou minimale, qui règle aussi la densité des braises, brumes et particules).
Dans l'éditeur de salles, les décors de la pièce ouverte sont dessinés de même.

| `kind` | Forme | Rendu |
|---|---|---|
| `chain` | point (bloc sous le plafond) | grande chaîne pendue sous le point sur `length` blocs, maillons en volume alternés à 90°, platine de bronze, léger balancement ; `variant` 1 : lanterne de bronze au cœur d'ambre (halo), sinon crochet |
| `banner` | point, `facing` = côté visible | traverse de bronze à fleurons, tissu épais (deux faces et ourlets) de 2 × `scale` blocs de large et `length` de haut qui flotte ; héraldique neutre selon `variant` : 0 montagne rouge sombre, 1 épée ocre, 2 chevrons ardoise, 3 montagne et épée vert de cuivre, 4 à 7 mêmes motifs en cuir, basalte, bordeaux, nuit ; bas effiloché en queue d'aronde |
| `embers` | zone | braises (petits cubes émissifs qui tournent, halo) qui montent dans la zone et s'éteignent, lueur basse ; nombre selon le volume (12 à 40) |
| `mist` | zone | nappes de brume froide qui dérivent au ras du sol, s'effacent quand on y entre (jamais un voile sur l'écran) |
| `vein` | zone collée à la paroi, `facing` = normale | deux filons de grappes de cristaux ambrés en relief (prismes à pointe), gangue sombre, veines lumineuses, lueur qui respire |

`scale` (0,5 à 4) grossit maillons, bannière, braises et cristaux. Textures : `textures/entity/decor/decor.png`,
générées par `tools/models/generate_decor_textures.py`.

### Bloc `atmosphere` du donjon

Facultatif (absent : rendu habituel, cas du sanctum). Envoyé avec les décors ; appliqué tant que le joueur est dans
l'instance. La dimension des donjons a ses propres effets (`arcadia_dungeon:dungeon`, identiques au monde normal sans
atmosphère).

| Champ | Défaut | Bornes, effet |
|---|---|---|
| `sky` | (obligatoire) | `peaks` : dôme crépusculaire froid, lueur chaude au couchant, étoiles, deux rangs de pics enneigés, mer de nuages en rouleaux loin en contrebas (ni nuages ni pluie vanilla) ; `none` : ciel habituel |
| `fog_color` | `#8A95A8` | `#RRGGBB` |
| `fog_start`, `fog_end` | 24, 160 | 0 ≤ début < fin ≤ 512 blocs (la fin reste sous la distance de rendu) |
| `sky_top`, `sky_horizon` | `#1B2236`, `#C98A5A` | couleurs du haut du dôme et de l'horizon couchant |
| `ambient_particles` | `none` | `dust` : poussière autour du joueur ; `snow` : poussière en bas, neige poussée par le vent en haut |
| `altitude_fog` | `false` | brouillard plus proche et plus froid à mesure que le joueur monte (0 à 160 blocs au-dessus de l'origine de l'instance), vent d'altitude en boucle |

Bloc recommandé pour `dungeon/peaks.json` :

```json
"atmosphere": { "sky": "peaks", "fog_color": "#8C96AA", "fog_start": 32, "fog_end": 180,
  "sky_top": "#141B2E", "sky_horizon": "#D08A52", "ambient_particles": "snow", "altitude_fog": true }
```

### Sons

`peaks.ambient_wind` (vent, en boucle en altitude), `peaks.ambient_forge` (près des braises), `peaks.ambient_mine`
(près d'un filon), `peaks.chain_creak`, `peaks.banner_flap` (de temps en temps près d'un décor) ; musiques par acte
`peaks.music.threshold|galleries|heart|ascent|summit|boss`. Sons dédiés : `sounds/peaks/*.ogg` et `sounds/music/peaks_*.ogg`.

Musique par acte : à l'entrée, le serveur envoie une fois les zones des actes (paquet `ActZones` : une boîte par pièce
qui a un acte, `DecorSync.zones`). Le client (`client/ActMusic`) relit une fois par seconde la pièce où se tient le joueur
et joue l'événement sonore `<kit>.music.<acte>` de l'espace du kit (`<kit>.music.boss` pendant le boss) ; si
l'événement n'existe pas, la musique habituelle du donjon joue. Un autre kit à actes a donc sa musique par acte en
déclarant ses événements sonores, sans code. Dans une pièce de liaison sans acte, le morceau précédent continue.

### Preuve

`DecorGameTests` (`-Pgametests=peaks`), `AtmosphereParserTest` (core), auto-test `-Pselftest=decor` : chaque décor de
près, de loin, rasant, bannière et filon à deux instants, ciel au couchant, à l'est, en altitude, retour au rendu
normal après la sortie.

## Donjon, kit et preuves

### Données

- Donjons `data/arcadia_dungeon/dungeon/peaks.json` (« Les Cimes »), `peaks_hard.json` (« Les Cimes (difficile) »),
  `peaks_heroic.json` (« Les Cimes (héroïque) ») : même kit `arcadia_dungeon:peaks`, 1 à 4 joueurs, durée visée 15 à
  25 minutes (`max_duration_seconds` 3600 : large), atmosphère des Cimes (ciel, brume en altitude, neige). La
  difficulté est un champ du donjon (`difficulty` : vie, dégâts, butin), d'où trois entrées proposées au hub :

  | | vies | `difficulty` (vie / dégâts / butin) | groupes (écuyer, porte-pavois, piquier, molosse, golem) |
  |---|---|---|---|
  | normal | 3 | 1 / 1 / 1 | 3, 2, 2, 3, 1 (poids 10, 6, 6, 5, 2) |
  | difficile | 3 | 1,45 / 1,3 / 1,4 | 4, 3, 2, 4, 1 (golem poids 3) |
  | héroïque | 2 | 2,1 / 1,65 / 2 | 5, 3, 3, 5, 1 (golem poids 4) |

  Par joueur en plus : nombre +40 %, vie +30 %, dégâts +5 % ; par profondeur : +3 %, +3,5 %, +2 %.
- Boss `arcadia_dungeon:peaks_champion` : 520 PV, 10 dégâts, `scale` 1,6 ; `phase_two` au seuil 0,66 (résistance,
  renforts : écuyers et porte-pavois, molosses en héroïque). Intro : `dungeon_dialogue/boss/peaks*.json` (une par
  donjon, mêmes textes `arcadia_dungeon.dialogue.boss_peaks.*`).
- Butin : `dungeon_loot/peaks*.json` (ennemis, coffres, boss ; bonus de niveau d'objet +1 en difficile, +2 en
  héroïque) ; coffres `dungeon_chest_loot/peaks.json` (cuivre, or brut, émeraudes ; diamants en profondeur ; armes à
  partir de l'allure rare ; coffre du sommet `boss` : diamants, débris antiques, arme de classe épique ou mieux,
  pièces et expérience élevées).
- Hauteur : l'origine d'une instance est à y = 64 dans une dimension de 0 à 255 ; les plans peaks montent du niveau 0
  au niveau 9 (400 seeds, test core `PeaksHeightTest`), soit 224 au plus : il reste deux niveaux de marge. Le
  `max_level` 14 du manifeste dépasserait (64 + 15 × 16 = 304) : le test casse si un plan monte au-delà du niveau 11.
- Créateur : mode seed et aléatoire sur le vrai assembleur à actes (plan affiché) ; le mode manuel est refusé pour un
  kit à actes avec un message clair (« assemblage manuel non pris en charge pour un kit à actes : choisir une seed »).
  Les actes ne sont pas encore colorés dans le plan (il faudrait les envoyer dans `CreatorPlan`). L'éditeur de salles
  (`KitManifest.withMarkers`) garde `acts`, `forbidden_links` et les champs d'acte des pièces ; l'export en datapack
  copie ces fichiers tels quels (`PeaksToolingTest`).

### Kit : matières, lumière, dangers

- Lumière signature : les filons ambrés, blocs du mod `amber_vein` (roche sombre fendue de cristal, lumière 12) et
  `amber_vein_dense` (14), textures par `python tools/models/generate_amber_vein_block.py` (deux textures par bloc,
  tournées au hasard par le blockstate). Ils se posent en veines : lignes brisées en diagonale, épaisses d'un bloc,
  de deux par endroits (`decor.vein`, `vein_line`, `act2.seam`), appliques d'un nœud dense prolongé d'un éclat
  (`niche_lamp`, `wall_lamp`), aiguilles de roche à filon (`kitb.crystal`). Aucun froglight, shroomlight ni verre
  teinté : le complément de lumière (`analysis.auto_light`) loge un filon dans la paroi, pend une lanterne ou, en
  dernier recours à ciel ouvert, encastre une dalle de roche à filon dans le sol.
- Galeries : roche propre (`mine_rock` : strates inclinées d'ardoise, de basalte lisse et de tuf), sol damé
  (`mine_floor`), étais massifs de chêne noir ferrés de cuivre (`mine_prop`), ni or brut ni bloc de cuivre nu en
  paroi. Chaque pièce `mine_*` a son gabarit : galerie courante (8 de large, voûte à 5), galerie éboulée (voûte à
  4, poche à l'est), chambre inondée (10 de large), faille des filons (6 de large, haute de 8), coude à réduit,
  rotonde d'embranchement (voûte à 7), caverne (2 cellules), passage des pierres branlantes (pilier de roche au
  milieu, voûte à 8), rampe et grand puits.
- Pièges : chutes de pierres `rockfall` seulement (`mine_crusher` : une périodique, une à l'approche ;
  `forge_passage` : deux travées enchaînées ; `armory`, `chasm_bridge`, `wind_gap`).
- Éboulements `collapse` : `threshold_passage_collapsed`, `mine_gallery_collapsed`, `mine_fork` (branche ouest,
  `chance` 0,7), `mine_cavern`, `great_shaft` (passerelle de la stèle), `barracks` (`chance` 0,6), `great_forge`
  (devant la sortie), `ascent_stairs` et `ascent_stairs_snow` (départ d'une des deux volées de retour : l'autre
  reste libre), `ledge_path` (`chance` 0,8). Les gravats cèdent seuls en 20 à 35 s.
- Lave : jamais à l'air libre. Rigoles et fosses sous grille de cuivre (`lava_grate`), creuset de la forge fermé
  par une grille, grands braseros à cœur de roche à filon sous grille. Le gouffre de `chasm_bridge` n'a pas de
  lave : fond de basalte sombre, filons qui luisent au sol et au bas des parois ; le tablier (2 de large, 19 blocs
  de vide dessous) est bordé de chaînes tendues entre des bornes avec un garde invisible de deux blocs au-dessus :
  ni une chute ni une poussée ne mènent au fond.
- Culs-de-sac : toute pièce `side` a un coffre, celles des fragments 6 à 8 comprises (`mine_vein_alcove`,
  `heart_reliquary`, `eyrie`).

### Commandes

```bash
./gradlew :core:test --offline --tests '*Peaks*'
./gradlew :neoforge:runGameTestServer --offline -Pgametests=peaks          # PeaksDungeonGameTests et le reste des Cimes
./gradlew :neoforge:runSelfTest --offline -Pselftest=cimes                 # plan du Créateur, donjon entier, éboulement, stèle
./gradlew :neoforge:runSelfTest --offline -Pselftest=cimes -PcimesPieces=great_shaft,great_forge   # pièces seules (all : toutes)
```

### Preuves

- `PeaksDungeonGameTests` (espace `arcadia_dungeon_peaks`) : kit et trois donjons chargés et au hub ; chaque pièce
  dans les quatre rotations, marqueurs sur leurs blocs ; six seeds construites, reliées à pied et étanches, dans la
  hauteur du monde ; mécanismes démarrés (stèles posées, éboulements, vagues, coffres, décors) ; mise à l'échelle 1
  contre 4 joueurs et par difficulté ; tables de butin tirées ; une partie à un joueur (salle vidée puis libérée,
  capitaine sorti par sa vague, champion dans une arène d'au moins 25 × 25).
- Captures choisies : `docs/images/cimes/donjon-*.png`.

## Limites

- Les dernières retouches du champion (tenue de l'épée, pose à genoux, double effet de mort corrigé, portrait) ne
  sont couvertes que par les GameTests `peaks` ; la description et les captures ci-dessus n'ont pas été revues
  depuis.
- Le nouveau portrait n'a pas été vu en jeu.
