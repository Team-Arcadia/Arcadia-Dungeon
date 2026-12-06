# Actions composées

Compositeur d'actions de l'Atelier (lot FX3) : une ligne de temps qui assemble animation, effets en données ([EFFETS.md](EFFETS.md)), sons, annonces et moments de dégâts, jouée par le serveur.

## Actions composées : format et serveur (lot FX3, 04/12/2026)

Une **action** est une ligne de temps jouée par le serveur : animation du lanceur, effets, sons, annonces et moments
de dégâts. Elle se publie comme un effet sous l'identifiant `action.<nom>` (mêmes paquets `FxUpload`/`FxSync`, même
permission `arcadia_dungeon.models.edit`, même fichier `effects/action.<nom>.json`, même historique, même manifeste) ;
elle n'est jamais jouable comme effet. Lecture et bornes : `core/fx/FxAction.java`, `FxActionJson.java`.

```json
{"schema_version": 1, "label": "Frappe", "length": 30,
 "anims": [{"t": 0, "state": "attack_1"}],
 "announces": [{"t": 0, "fx": "zone_rouge", "hit": 0}],
 "effects": [{"t": 12, "fx": "rune_burst", "at": "hit", "hit": 0}],
 "sounds": [{"t": 12, "sound": "arcadia_dungeon:skill.slam", "volume": 1, "pitch": 1}],
 "hits": [{"t": 12, "form": "circle", "range": 3, "offset": 2, "amount": 6, "knock": 0.5},
          {"t": 20, "form": "projectile", "range": 12, "width": 0.5, "speed": 1.5, "amount": 4}],
 "binds": [{"hook": "enemy:arcadia_dungeon:soldier@strike", "mode": "replace"}]}
```

| Champ | Bornes |
|---|---|
| `length` | 1 à 200 ticks ; chaque `t` dans `[0, length)` |
| pistes `anims`, `effects`, `sounds`, `announces` | 16 entrées chacune ; `fx` = effet connu (livré ou publié), refusé sinon (`fx_action_unknown_fx`) |
| `hits` | 8 au plus ; `form` `circle`, `cone`, `line`, `projectile` ; `range` 0,5 à 16 (rayon, portée) ; `width` 0,25 à 8 (ligne, projectile) ; `angle` 10 à 360 (cône) ; `offset` 0 à 8 (cercle avancé) ; `amount` 0 à 40 ; `scale` `flat` (points de vie) ou `attack` (× attaque du lanceur ennemi) ; `knock` 0 à 3 ; `speed` 0,25 à 3 blocs/tick ; `yaw` −180 à 180 degrés, facultatif (0 par défaut) : rotation propre de la forme autour du lanceur, dans le sens d'un lacet Minecraft (positif : vers sa droite, −x quand il regarde +z), ajoutée au lacet du lanceur ; elle tourne aussi l'annonce et l'effet liés au coup et la direction d'un projectile ; `both_ways` booléen, facultatif (faux par défaut) : une `line` s'étend aussi derrière le lanceur, sur la même portée (une branche de croix ou de diagonale se fait avec `yaw` ±45 et `both_ways`) |
| `binds` | 4 au plus ; `skill:<effet de compétence>` (`skill:bolt`, `skill:healing_circle`...) ou `enemy:<espace:entité>@<attaque>` (`enemy:arcadia_dungeon:soldier@strike`) ; `mode` `add` (défaut) ou `replace` ; un crochet n'est lié qu'à une action (`fx_action_hook_taken`) |

Effets et annonces : `at` `caster` (pieds du lanceur, son cap) ou `hit` (centre du coup lié) ; un coup lié (`hit`,
indice) donne au jeu son rayon (cercle) ou sa portée (autres formes), et à une annonce la durée jusqu'au coup : une
annonce faite d'un modèle de zone (`zone_circle`, `zone_cone`, `zone_line`, champ `fit`) a donc la taille exacte du
coup et se remplit jusqu'à lui. Tout nombre non fini, hors bornes, tout champ inconnu est refusé, au client comme au
serveur (même lecture).

**Exécution (serveur seul).** `skill/ActionRunner` : une action par lanceur, 64 en tout ; chaque tick, au plus 96
envois (effets, sons, annonces) et 24 recherches d'entités (un coup ou un pas de projectile chacun), le reste attend
le tick suivant ; 16 cibles au plus par coup. Cibles : un joueur frappe ce que ses compétences frappent
(`SkillEffects.isEnemy` en partie, un monstre hostile hors partie), jamais un joueur, un villageois, un familier ou un
mannequin ; un ennemi frappe les joueurs qu'il peut frapper (`EnemyEntity.canHit`). Dégâts au nom du lanceur
(`playerAttack` ou `mobAttack`), recul horizontal. Aucun bloc n'est touché : un mur arrête seulement le projectile,
simulé comme un point sans entité, qui frappe sa première cible et s'arrête. Le lanceur meurt ou disparaît : l'action
s'arrête. Piste `anims` : jouée depuis le lot FX4 (voir plus bas).

Point visé : au démarrage l'action retient une cible (celle du mob, sinon celle de l'attaque ennemie en cours et
son point visé relevé d'un bloc, sinon le regard du joueur à 16 blocs), remise à jour à chaque effet tant qu'elle vit.
Le projectile part vers elle ; chaque effet envoie ce point dans `SkillFx` (`hasTarget`, `tx`, `ty`, `tz`, protocole
38), et un effet lié à un coup `projectile` prend la direction du vol réel, sur la portée du coup. Côté client
`FxInstance` reçoit ce point et les trajectoires (`FxPaths`) s'y orientent.

**Liaisons.** Au début d'une attaque d'ennemi ou de boss (`EnemyEntity`, ticks d'attaque), l'action liée part. En
`add` (ajout), elle part au tick 1 et toute l'attaque codée joue avec elle (anticipation, zones annoncées, coup,
suite). En `replace`, elle part dès le tick 0 et **rien** de l'attaque codée ne joue : ni l'anticipation (sons, zones
annoncées), ni le coup, ni la suite (bond qui frappe à l'atterrissage, combos) ; l'ennemi garde seulement son
immobilité, son orientation et la durée de l'attaque. Si l'action n'a pas pu partir (lanceur occupé, plafond
d'actions), l'attaque codée joue en entier. Une
compétence liée lance l'action après coût et recharge ; en `replace`, ni l'effet codé ni ses visuels ne jouent. Sans
action publiée, chaque crochet ne coûte qu'un test de table vide ; action retirée (`fx reset action.<nom>`) : le code
revient au coup suivant. **Ennemi générique** (`dungeon_custom_enemy`, voir [ENNEMIS.md](ENNEMIS.md#ennemis-génériques-en-données)) :
l'action nommée par une attaque de sa définition part en `replace` au tick 0, avec la cible, sous le crochet
`enemy:custom:<id>@<attaque>` ; ce crochet se lie aussi comme les autres (une attaque sans action de définition).
**Essai** : `/arcadia_dungeon fx action <nom>` joue l'action depuis le joueur (permission
de l'Atelier). Preuves : JUnit `FxActionTest`, GameTests `ActionGameTests` (`-Pgametests=actions`, aussi dans la
suite par défaut) et `SkillGameTests.boundActionReplacesSkill`.

## Compositeur d'actions : éditeur (lot FX3, 04/12/2026)

Dans l'Atelier, mode Effets, le bouton **Actions** de la barre d'outils allume le compositeur (pas de menu J). Mêmes
cinq panneaux, autre contenu : **Actions** (créer depuis un modèle de départ `empty`, `slash` coup en cône, `slam`
frappe en cercle, `beam` rayon en ligne, `shot` tir ; dupliquer ; oublier le brouillon ; point ambre : brouillon,
bleu : publiée), **Entrées** (toutes les entrées rangées par piste, choisir, retirer, « + » par piste),
**Propriétés** (nom, durée, puis l'entrée choisie : temps, effet et départ lanceur ou coup lié, son, volume, hauteur,
état d'animation proposé parmi les clips du modèle ouvert ; pour un coup : forme, rayon ou portée, avance, ouverture,
largeur, vitesse, dégâts, « selon l'attaque du lanceur », recul), **Liaisons** (lier à une compétence `skill:` ou à
une attaque d'ennemi `enemy:`, mode ajout ou remplace, avertissement si une autre action publiée tient le crochet) et
**Pistes**, ligne de temps à pistes comme celle d'Animer : animation, effets (barre de vie de l'effet), sons,
annonces (étirées jusqu'au coup lié), dégâts (vol du projectile, grisé après la durée). Clic : choisir ; glisser :
déplacer au tick près ; règle : se placer.

La vue 3D joue les effets et annonces à leur tick, placés comme le serveur les place (pied du lanceur, centre d'un
cercle lié avec son rayon ou sa portée en contexte), et dessine au sol la forme de chaque coup autour du mannequin
(cap +z) : cercle, cône, ligne, couloir du projectile et sa balle en vol ; ambre le coup choisi, rouge au moment où
il frappe. Les poignées du coup choisi (portée, avance, largeur, ouverture) se tirent à la souris, un pas
d'annulation par glisser. La **cible d'aperçu** (bouton cible, à tirer au sol) dit « touchée » ou « hors du coup »
avec le test du serveur (`FxAction.inside`). Brouillons : `config/arcadia_dungeon/atelier/actions/<nom>.json`. Gestes
en Java pur et testés : `core/fx/FxActionEdit` (`FxActionEditTest`), nombres ramenés dans leurs bornes, coups liés
recalés au retrait d'un coup.

**Essai en jeu** : l'Atelier se ferme, le brouillon part au serveur par `ActionTry` (C → S, 16 Kio au plus refusés au
décodage, un essai par seconde et deux d'avance, permission `arcadia_dungeon.models.edit`, relecture complète,
effets connus du serveur exigés), liaisons retirées, joué depuis le joueur par `ActionRunner` avec les mêmes règles
de combat et budgets qu'une action publiée ; l'Atelier revient sur le volet Actions à la fin. Version réseau 37.
**Publication** : « Publier l'action » envoie `action.<nom>` par `FxUpload` (refusée d'avance si un effet est inconnu
ou un crochet déjà pris). **Liaison** : effective à la publication ; « Retirer l'action publiée » rend le
comportement codé. Outils MCP `atelier_action_*` (voir `MCP.md`). Preuves : `-Pselftest=fx` (`FxActionScenario` :
clics réels sur « + », la liste et la forme, poignées tirées, publication, essai joué par le serveur), MCP
(`McpToolsScenarioFx`).

![Compositeur : frappe en cône, poignées, cible touchée (1280 × 720)](images/fx/fx3-composeur.png)

![Compositeur en 1920 × 1080, liaison préparée](images/fx/fx3-composeur-1080.png)

![Essai en jeu joué par le serveur](images/fx/fx3-essai-monde.png)

## Compositeur fini (lot FX4, 04/12/2026)

**Animation jouée.** La piste `anims` est jouée par le serveur (`skill/ActionAnims`) : sur un ennemi ou un boss,
`attackN` (ou `attack_N`) joue son geste codé (`EnemyEntity.actionMove`, durées de l'attaque, borné au dernier geste
de l'ennemi), tout autre nom force l'état (`ClipHost.playState`, clip en données joué depuis son début chez les
clients, `client/anim/ClipClock`) ; un joueur balance le bras. À la fin de l'action, l'état d'avant revient. Une
action liée à une attaque d'ennemi ou de boss joue donc son animation en combat. **Essai** (bouton « Essayer », MCP,
`/arcadia_dungeon fx action <nom>`) : depuis le mannequin de l'Atelier que le joueur regarde (`model spawn <id>`,
24 blocs au plus, tourné vers le joueur), sinon depuis le joueur ; jamais depuis un vrai ennemi.

**Aperçu.** Le lanceur est le modèle ouvert joué par son entité (geste codé ou clip de l'état de la piste, au tick
près, tourné vers +z comme le serveur), le modèle immobile à défaut ; les annonces liées à un coup s'étirent jusqu'à
lui comme en jeu ; **Grande vue** (bouton caméra de la barre d'outils, jamais gardée dans la disposition) : la vue 3D
sur toute la largeur, la ligne de temps dessous ; **Cadrer** (bouton de la vue, touche de cadrage) et chaque nouvelle
action recadrent sur le lanceur et tous ses coups, de trois quarts, les coups partant vers la droite, à la taille
de la vue ; libellés des formes entiers (largeur selon le texte).

**Annonce au sol tirée d'un coup.** Propriétés d'un coup : état de son annonce (d'accord, approchée, à remettre
d'accord, aucune) et bouton « Créer l'annonce au sol du coup » ou « Remettre l'annonce d'accord » (`core/fx/
FxActionAnnounce`) : annonce livrée qui épouse la forme (cercle au centre du coup, cône de 60, 90 ou 120°, ligne large
ou fine au lanceur), liée au coup (rayon ou portée et durée jusqu'à la frappe donnés par le jeu), partie 20 ticks
avant la frappe au plus. Une annonce d'accord **suit le coup** : forme, ouverture, largeur ou temps changés, elle est
remise d'accord dans le même pas d'annulation ; changée à la main, elle n'est plus suivie (bouton pour la reprendre).
Le jeu ne transmet ni l'ouverture ni la largeur : une ouverture entre deux annonces livrées est dite « approchée ».

**Attaques prêtes** (modèles de départ, menu « + » des actions ; `core/fx/FxActionReady`). Effets et annonces livrés
avec le mod (`assets/arcadia_dungeon/arcadia_fx/`, connus de tout serveur : `zone_circle`, `zone_cone`,
`zone_cone_90`, `zone_cone_120`, `zone_line`, `zone_line_thin`, `ready_quake`, `ready_breath`, `ready_bolt`,
`ready_thrust`, écrits depuis le code par `./gradlew :core:test -Darcadia.writeFx=true`), sons du mod.

| Nom | Durée | Animation | Coups | Effets et sons |
|---|---|---|---|---|
| `ground_slam` Frappe au sol | 34 | `attack1` | cercle r 3,5 avancé de 2, tick 18, 7 PV, recul 0,9 | annonce cercle 0→18, `ready_quake` (ondes, fissures, éclats, secousse), `telegraph`, `guardian_slam`, `peaks.rock_impact` |
| `cone_breath` Souffle en cône | 40 | `attack2` | cône 6 × 60°, ticks 14, 20, 26, 3 PV chacun | annonce cône 0→14, `ready_breath` (flammes jetées vers l'avant), `mist.charge`, `staff_release`, `mist.release` |
| `bolt_volley` Salve de projectiles | 36 | `attack1` | trois projectiles 12 blocs, largeur 0,6, ticks 12, 17, 22, 3 PV | annonce ligne fine, `ready_bolt` sur la portée de chaque tir, `staff_charge`, `hunter_shot` ×3 |
| `line_thrust` Estoc en ligne | 30 | `attack1` | ligne 7 × 2, tick 16, 8 PV, recul 1,4 | annonce ligne, `ready_thrust` (lance de lumière), `telegraph`, `sword_swing`, `peaks.champion_sword` |
| `bolt_rain` Pluie d'éclairs | 44 | `attack1` | trois cercles r 1,75 à 2,5, 5 et 7,5 blocs devant, ticks 20, 26, 32, 5 PV | une annonce par coup (0, 6, 12), `storm_pillar`, `mist.charge`, `mage_impact` ×3 |
| `cross` Croix | 34 | `attack2` | quatre lignes 7 × 2 tournées de 0°, 90°, 180°, −90°, tick 18, 6 PV, recul 1 | une annonce ligne par branche (tournée comme elle), `ready_thrust` ×4, `telegraph`, `sword_swing` |

**Croix et diagonales.** Chaque coup a sa rotation propre (`yaw`, champ **Rotation** de l'Atelier, champ `yaw` de
`atelier_action_edit`) : l'action peut donc poser des branches à 45° (deux lignes `yaw` 45 et −45, avec
`both_ways` pour qu'elles traversent aussi le lanceur). Sans `yaw` ni `both_ways`, une action déjà publiée se lit et
joue comme avant. L'annonce et l'effet liés à un coup tourné sont tournés de la même façon, mais une annonce de ligne
ne dessine que l'avant de la branche : pour un coup `both_ways`, ajouter une seconde branche tournée de 180°.

**Essayer en jeu.** Atelier ouvert sur un modèle d'ennemi, mode Effets, bouton **Actions**, « + », nom, attaque
prête ; menu En jeu > « Poser un mannequin en jeu » (ou `/arcadia_dungeon model spawn <id>`), regarder le mannequin,
bouton **Essayer** : le mannequin se tourne vers le joueur et joue l'attaque (geste, annonce, effets, sons ; un
joueur en créatif n'est pas blessé). Pour un vrai combat : publier, lier `enemy:<espace:entité>@<attaque>` en
`replace`, faire venir l'ennemi (`/arcadia_dungeon debug spawn`). **Par MCP** : `atelier_action_open`
`{"name": "demo", "template": "ground_slam"}`, `atelier_action_view` `{"large": true}`, `atelier_action_play`
`{"playing": true}`, `atelier_action_try` `{"caster": "nearest_dummy"}` (ou `looked` après `player_look_at`, ou l'UUID du mannequin ; sans lui, le joueur lance et le mannequin reste immobile), `atelier_action_edit` `{"op": "announce", "index": 0}`.

Preuves : JUnit `FxActionReadyTest` (attaques valides, effets livrés égaux au code, annonce créée, suivie, remise
d'accord), GameTests `ActionAnimGameTests` (lot `actions_anim`, rien de publié : geste et état joués puis rendus,
essai depuis le mannequin regardé seulement, attaques prêtes acceptées par le serveur), auto-test `-Pselftest=fx`
(`FxReadyScenario`, captures ci-dessous), MCP (`McpToolsScenarioFx` : attaque prête, annonce qui suit le coup,
`atelier_action_view`), `tools/mcp/mcp_probe.py`.

![Frappe au sol : annonce qui court jusqu'au coup (grande vue, 1280 × 720)](images/fx/fx4-frappe-annonce.png)

![Frappe au sol : l'impact](images/fx/fx4-frappe-impact.png)

![Souffle en cône](images/fx/fx4-souffle.png)

![Salve de projectiles](images/fx/fx4-salve.png)

![Estoc en ligne](images/fx/fx4-estoc.png)

![Pluie d'éclairs : une annonce par coup](images/fx/fx4-pluie.png)

![Disposition normale : coup choisi, état de son annonce au sol](images/fx/fx4-composeur.png)

![Essai en jeu depuis le mannequin regardé](images/fx/fx4-essai-mannequin.png)

### Finished composer (English summary, FX4)

The animation track is played by the server (coded gesture `attackN` on an enemy or boss, forced clip state on other
mod entities, arm swing on a player; restored at the end), so a bound action animates in combat. Trying an action
plays it from the Atelier dummy the player looks at (turned to the player), else from the player. The preview plays
the open model's entity with the track's state, stretches warnings up to their hit, offers a large view and frames
the caster with all its hits. A hit's ground warning is made from its shape and reach in one click and follows the
hit afterwards (`FxActionAnnounce`). A hit has its own optional rotation `yaw` (-180..180 degrees, Minecraft yaw
sense, added to the caster's yaw; also turns its linked warning, effect and projectile direction) and a line may be
`both_ways` (reaches behind the caster too), so a cross or diagonal branches are possible. Six ready-made attacks
(`ground_slam`, `cone_breath`, `bolt_volley`, `line_thrust`, `bolt_rain`, `cross`) use shipped effects and mod sounds. MCP: `atelier_action_view`, edit ops `announce` and
`announce_all`, state fields `ready_attacks`, `hit_announces`, `large_view`.

### Composed actions: format and server (English summary, FX3)

An action (`action.<name>`, published, stored, synced and versioned like an effect, never playable as one) is a
timeline of caster animation states, effects, sounds, announces and damage moments (`circle`, `cone`, `line`,
`projectile`; range, width, angle, offset, amount, knockback, all bounded). The server runs it alone: one action per
caster, 64 in total, at most 24 entity queries and 96 sends per tick; targets follow the existing combat rules
(skills' enemies for players, players the enemy may hit for enemies), never allies, never blocks. Optional bindings
`skill:<effect>` or `enemy:<ns:entity>@<attack>`, `add` or `replace`; removing the action brings back the coded
behaviour. Try it with `/arcadia_dungeon fx action <name>`. The animation track is played since FX4 (below). Proofs:
`FxActionTest`, `ActionGameTests`, `SkillGameTests.boundActionReplacesSkill`.

### Action composer (English summary, FX3)

Atelier, effects tab, **Actions** button: actions library (templates `empty`, `slash`, `slam`, `beam`, `shot`),
entries, properties, bindings (`skill:` or `enemy:` hooks, add or replace) and a track timeline like the Animate one
(animation, effects, sounds, warnings, damage). The 3D view plays effects where the server would, draws every hit's
shape on the ground around the dummy (caster faces +z) with draggable handles (reach, ahead, width, opening) and says
whether the preview target is hit. Try in game sends the draft to the server (`ActionTry`: 16 KiB, rate limited,
permission, full check, binds dropped) which plays it from the player; publishing sends `action.<name>`. Drafts in
`config/arcadia_dungeon/atelier/actions/`. MCP tools `atelier_action_*`. Pure edits: `FxActionEdit`.
