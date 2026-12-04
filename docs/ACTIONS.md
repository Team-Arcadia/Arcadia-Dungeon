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
| `hits` | 8 au plus ; `form` `circle`, `cone`, `line`, `projectile` ; `range` 0,5 à 16 (rayon, portée) ; `width` 0,25 à 8 (ligne, projectile) ; `angle` 10 à 360 (cône) ; `offset` 0 à 8 (cercle avancé) ; `amount` 0 à 40 ; `scale` `flat` (points de vie) ou `attack` (× attaque du lanceur ennemi) ; `knock` 0 à 3 ; `speed` 0,25 à 3 blocs/tick |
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
s'arrête. Piste `anims` : lue et bornée, pas encore jouée (un ennemi lié garde l'animation de son attaque).

**Liaisons.** Au début d'une attaque d'ennemi ou de boss (`EnemyEntity`, ticks d'attaque), l'action liée part ; en
`replace`, le coup codé de l'attaque n'est pas porté (la suite de l'attaque, combos compris, reste codée) ; si
l'action n'a pas pu partir (lanceur occupé, plafond d'actions), le coup codé joue quand même. Une
compétence liée lance l'action après coût et recharge ; en `replace`, ni l'effet codé ni ses visuels ne jouent. Sans
action publiée, chaque crochet ne coûte qu'un test de table vide ; action retirée (`fx reset action.<nom>`) : le code
revient au coup suivant. **Essai** : `/arcadia_dungeon fx action <nom>` joue l'action depuis le joueur (permission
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

### Composed actions: format and server (English summary, FX3)

An action (`action.<name>`, published, stored, synced and versioned like an effect, never playable as one) is a
timeline of caster animation states, effects, sounds, announces and damage moments (`circle`, `cone`, `line`,
`projectile`; range, width, angle, offset, amount, knockback, all bounded). The server runs it alone: one action per
caster, 64 in total, at most 24 entity queries and 96 sends per tick; targets follow the existing combat rules
(skills' enemies for players, players the enemy may hit for enemies), never allies, never blocks. Optional bindings
`skill:<effect>` or `enemy:<ns:entity>@<attack>`, `add` or `replace`; removing the action brings back the coded
behaviour. Try it with `/arcadia_dungeon fx action <name>`. The animation track is parsed but not played yet. Proofs:
`FxActionTest`, `ActionGameTests`, `SkillGameTests.boundActionReplacesSkill`.

### Action composer (English summary, FX3)

Atelier, effects tab, **Actions** button: actions library (templates `empty`, `slash`, `slam`, `beam`, `shot`),
entries, properties, bindings (`skill:` or `enemy:` hooks, add or replace) and a track timeline like the Animate one
(animation, effects, sounds, warnings, damage). The 3D view plays effects where the server would, draws every hit's
shape on the ground around the dummy (caster faces +z) with draggable handles (reach, ahead, width, opening) and says
whether the preview target is hit. Try in game sends the draft to the server (`ActionTry`: 16 KiB, rate limited,
permission, full check, binds dropped) which plays it from the player; publishing sends `action.<name>`. Drafts in
`config/arcadia_dungeon/atelier/actions/`. MCP tools `atelier_action_*`. Pure edits: `FxActionEdit`.
