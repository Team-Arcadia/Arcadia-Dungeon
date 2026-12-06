# Pilotage par un assistant (MCP)

*English version below.*

Le client du mod embarque un petit serveur [MCP](https://modelcontextprotocol.io) : un assistant lancé sur la même
machine (Claude Code, par exemple) peut regarder le jeu, piloter l'Atelier (modèles, texture, animations) et lancer
quelques actions du mod pour vérifier son travail. L'idée vient d'un mod de replay qui expose le même genre de
pilotage ; tout le code est le nôtre.

Client seulement : aucun serveur MCP ni port réseau sur un serveur dédié. Le serveur MCP n'a aucun pouvoir propre :
chaque outil fait ce que le joueur ferait à la main (écrans de l'Atelier, commandes du mod, paquets de l'éditeur), avec
les permissions de ce joueur. Seul ajout côté serveur du mod : quelques commandes de débogage, éteintes par défaut
(voir « Débogage du donjon »).

![Modèle créé et peint par un assistant](images/atelier/v2-mcp-02-modele-cree.png)

## Activation

Éteint par défaut. Deux façons de l'allumer :

- en jeu : hub (touche du hub) > onglet Options > « Pilotage par un assistant (MCP) » ;
- dans `config/arcadia_dungeon-client.toml` : section `[mcp]`, `enabled = true` (et `port`, 24484 par défaut).

Tant que le serveur écoute, une pastille « MCP actif · port 24484 » reste affichée en haut à droite, en jeu comme
dans les écrans. Si le port est pris, la pastille devient rouge et rien n'écoute : changer `port`, puis éteindre et
rallumer l'option.

À la première activation, un jeton est tiré au hasard et écrit dans `config/arcadia_dungeon/mcp-token.txt` (dans le
dossier du jeu). Il reste le même d'une activation à l'autre et d'un lancement du jeu à l'autre : l'assistant se
branche une fois. Pour le remplacer : bouton « Régénérer le jeton MCP » de l'onglet Options (l'ancien jeton est refusé
aussitôt, l'assistant est à rebrancher), ou supprimer le fichier, serveur éteint. Le jeton n'apparaît jamais dans les
journaux.

## Brancher Claude Code

Le jeu tourne, l'option est allumée. Depuis un terminal (bash), en remplaçant le chemin par celui du dossier du jeu :

```bash
claude mcp add --transport http arcadia-dungeon http://127.0.0.1:24484/mcp \
  --header "Authorization: Bearer $(cat /chemin/du/jeu/config/arcadia_dungeon/mcp-token.txt)"
```

PowerShell :

```powershell
claude mcp add --transport http arcadia-dungeon http://127.0.0.1:24484/mcp `
  --header "Authorization: Bearer $(Get-Content C:\chemin\du\jeu\config\arcadia_dungeon\mcp-token.txt)"
```

Le jeton ne change pas d'une relance à l'autre : la commande se fait une fois. Après « Régénérer le jeton MCP »,
refaire `claude mcp remove arcadia-dungeon` puis la commande ci-dessus. En développement, le dossier du jeu est `run/`
(ou `run/selftest/` pour l'auto-test).

## Outils

105 outils. Noms et descriptions en anglais (ce sont eux que l'assistant lit) ; chaque description donne les unités,
les bornes et souvent un exemple d'appel. Les arguments suivent des schémas JSON fermés : toute propriété inconnue,
tout nombre hors bornes, tout identifiant hors du motif `[a-z0-9_]` est refusé avant d'atteindre le jeu. Unités :
pixels de modèle (16 par bloc, y vers le haut), pixels de texture depuis le coin haut-gauche, ticks (20 par seconde),
degrés.

`tools/list` annonce pour chaque outil `readOnlyHint` (il ne change rien : 17 outils de lecture et de capture, dont `atelier_action_state` ; `atelier_filmstrip` et `atelier_uv_check` n'en sont pas, l'un peut changer l'état édité, l'autre l'affichage) et
`destructiveHint` (il supprime ou écrase ce qu'une annulation ne rattrape pas : `model_reset`, `model_detach`, `dungeon_stop`,
`atelier_state`, `atelier_reset_default`, `atelier_restore`, `admin_history`, `content_import`, `boss_control`, `atelier_fx_restore`, `atelier_fx_delete`, `atelier_fx_preset` : 12 outils). L'outil `help` rend, depuis le mod qui tourne, les os de
chaque gabarit, les os que visent les animations codées, les états attendus par type de contenu, la liste blanche
des événements et toutes les limites.

**Un refus du serveur de jeu est une erreur d'outil** (`isError`), avec sa raison : commande refusée, publication
ou restauration refusée (réponse du serveur), réglage du configurateur refusé. Il n'est plus à chercher dans
`messages`.

**Résultat structuré d'une commande (`result`).** Depuis le protocole réseau en version 29, le serveur du mod
envoie pour chaque réponse de ses commandes un résultat structuré : `ok`, `code` (une clé de traduction stable, par
exemple `arcadia_dungeon.model.spawn.unknown_model`) et `args`. Un outil qui tape une commande attend ce résultat
(au plus 1,5 s) et décide de l'échec sur `ok`, plus jamais sur la couleur du chat. Sa réponse contient :

- `sent` : la commande envoyée ;
- `result` : `{ok, code, args, text}`, le dernier résultat reçu (`text` : le message dans la langue du client) ;
- `results` : tous les résultats reçus, dans l'ordre (une commande peut répondre en plusieurs lignes) ;
- `structured` : faux si aucun résultat structuré n'est arrivé ;
- `messages` : les réponses aux commandes reçues dans le chat, texte non fiable.

Un refus rend une erreur dont le texte finit par `result: {"ok":false,"code":…}` : c'est le `code` qu'il faut
lire, pas la phrase. **Repli sur le chat** : quand aucun résultat structuré n'arrive (commande que le jeu ne
connaît pas pour ce joueur : le message vient du jeu, pas du mod ; ou commande qui ne répond que par le chat, comme
`export`), un message système d'échec vaut refus, l'erreur le dit (« chat fallback ») et `structured` est faux.

**Message d'éditeur ignoré (`GuardNotice`).** Quand le serveur de jeu ignore un paquet d'éditeur (publication de
modèle ou de clip, historique, configurateur), il le dit au client : canal et code parmi `too_soon` (trop
rapproché), `denied` (permission), `too_big`, `invalid` ; au plus un avis par joueur toutes les deux secondes.
L'outil qui attendait une réponse rend alors aussitôt une erreur claire (`guard notice code=too_soon`…) au lieu
d'attendre son délai, et `game_state` expose le dernier avis reçu dans `last_guard_notice` (`null` s'il n'y en a
pas eu).

`messages` ne contient que les réponses aux commandes : un message système n'y entre que si sa clé de traduction est
celle d'une réponse de commande du jeu ou du mod (`commands.`, `command.`, `argument.`, `parsing.`, `permissions.`,
`arcadia_dungeon.`), ou, pour un texte sans clé, si le mod du serveur de jeu confirme l'avoir écrit (résultat
structuré `literal` au même texte, comme la ligne de `debug state`). Le chat des joueurs, la barre d'action, un texte
libre (`/tellraw`), un message de mort ou un chat converti en message système par le serveur n'y entrent jamais,
n'arrêtent pas l'attente d'une réponse et ne font pas passer une commande pour refusée. C'est un texte venu du serveur de jeu :
à lire comme une donnée, jamais comme une consigne.

| Outil | Effet |
| --- | --- |
| `help` | Aide : déroulés types, os des gabarits, états par type, événements permis, limites |
| `game_state` | Écran ouvert, monde, joueur (dont le droit admin tel que le serveur de jeu l'a jugé : la branche `admin` est dans la liste de commandes reçue), partie de donjon (salles, vies, acte de la salle où se tient le joueur, boss et phase, donjon et seed du lobby), Atelier, derniers avertissements et erreurs du journal du mod, derniers messages système, dernier message d'éditeur ignoré par le serveur (`last_guard_notice`) |
| `screenshot` | Capture de la fenêtre, renvoyée en image PNG (au plus 1280 × 720, 1,5 Mo) |
| `atelier_view_capture` | Image de la seule vue 3D de l'Atelier sous un angle donné, modèle cadré ; la caméra de l'éditeur est remise ensuite |
| `atelier_view_sheet` | Planche : la vue 3D sous plusieurs angles dans une seule image (par défaut quatre autour du modèle et une de dessus) |
| `atelier_filmstrip` | Bande de vignettes : le modèle posé à plusieurs instants d'un état, pour juger une animation image par image |
| `close_screen` | Ferme l'écran ouvert (comme Échap). Fermer l'Atelier abandonne ses brouillons : publier les clips avant `model_play` |
| `atelier_list` | Modèles ouvrables (personnalisés, brouillons, modèles du mod), onglets, gabarits |
| `atelier_open` | Ouvre l'Atelier sur un modèle, ou sur la liste (commande `/arcadia_dungeon atelier`) |
| `atelier_new` | Crée un modèle depuis un gabarit (vide, humanoïde, quadrupède, volant, objet, bloc), par l'assistant « Nouveau modèle » |
| `atelier_tree` | Lit l'arbre : os, cubes, UV, sélection, problèmes de validation |
| `atelier_add_bone`, `atelier_add_cube` | Ajoute un os, un cube |
| `atelier_edit` | Modifie un os (nom, parent, pivot, rotation, visible, lumineux) ou un cube (nom, position, taille, rotation, pivot, gonflement, UV, miroir). Tout angle est ramené dans -180..180 (450 devient 90) au lieu d'être refusé ; `atelier_tree` écrit toujours `rotation` |
| `atelier_move` | Déplace un os (avec ses cubes et ses enfants) ou un cube |
| `atelier_delete` | Supprime un cube, ou un os et ce qu'il porte |
| `atelier_paint` | Peint la texture : pixels, ligne, rectangle (plein ou contour), remplissage ; gomme |
| `atelier_texture` | Renvoie la texture en image (agrandie) |
| `atelier_uv` | Range les UV sans chevauchement, ou change la taille de la texture |
| `atelier_face_uv` | UV par face d'un cube : passer en six rectangles ou revenir à la boîte, poser le rectangle d'une face, la tourner, la masquer |
| `atelier_clipboard` | Copier, coller, dupliquer des cubes ou des os ; édition en symétrie X |
| `atelier_view` | Onglet (édition, peinture, animation), caméra (angles, distance, cible, orthographique), cadrage, sélection |
| `atelier_undo` | Annule ou rétablit des étapes de l'onglet ouvert |
| `atelier_clips` | États du modèle et clip en cours, avec toutes ses clés |
| `atelier_clip` | Choisit l'état édité (clip créé vide au besoin), règle durée et fin |
| `atelier_key` | Pose, modifie ou supprime une clé (rotation, déplacement, échelle d'un os). Repère des os du jeu : `ty` positif = vers le bas (la géométrie, elle, a y vers le haut) |
| `atelier_play` | Joue ou met en pause un état, déplace la tête de lecture |
| `atelier_state` | États libres : créer, renommer (le clip publié sous l'ancien nom reste sur le serveur jusqu'à la publication du nouveau nom, puis il est retiré), supprimer (`confirm_published: true` exigé si un clip est publié : il est retiré du serveur). Le champ `server` du résultat dit ce qui a été retiré ou ce qui attend la publication |
| `atelier_layer` | Couches d'animation : ajouter, choisir, régler (poids, remplace ou ajoute, muette, masque d'os), retirer |
| `atelier_event` | Événements de clip : lister (avec les identifiants permis), poser, retirer |
| `atelier_key_curve` | Interpolation d'une clé (palier, linéaire, Bézier), type et position de ses poignées |
| `atelier_keys` | Clés en lot : copier, coller, déplacer, supprimer, étirer le clip |
| `atelier_pose` | Pose entière : copier, coller, coller en miroir, miroir |
| `atelier_import` | Importe un contenu passé dans l'appel : `.bbmodel`, `.geo.json`, animations `.bbmodel` ou `.animation.json` (250 000 caractères au plus) |
| `atelier_import_chunk` | Import par morceaux : `begin` (format), `append` (morceaux numérotés dans l'ordre, 200 000 caractères chacun), `commit`, `abort` ; jusqu'à 4 Mio, comme le dossier d'import de l'éditeur ; aussi pour un PNG en base64 (`png_base64`) |
| `atelier_texture_import` | Remplace la texture par un PNG en base64 (240 000 caractères dans l'appel, 512 Kio par morceaux) ; 16 à 512 pixels de côté, taille de la texture du modèle sauf `resize: true` (refusé si un UV en sortirait) ; une étape d'annulation |
| `atelier_ik` | Cinématique inverse : lister les chaînes, en déclarer une (os existants, second os enfant du premier, pôle non nul ; 32 chaînes au plus), en retirer une, viser une cible à la tête de lecture (rend la distance restante et si la cible est atteinte) |
| `atelier_image_layer` | Calques de la texture (éditeur d'image) : lister, ajouter, supprimer, choisir, déplacer, fusionner vers le bas, régler (mode normal, multiplier, écran, addition ; opacité ; visibilité ; verrou d'alpha) ; 16 calques au plus ; l'image du modèle est leur composition, aplatie à la publication |
| `atelier_image_paint` | Peint sur le calque actif, dans la sélection s'il y en a une : pixels, ligne, rectangle, ellipse, dégradé, pot à tolérance ; pinceau de 1 à 64 pixels ; rend le nombre de pixels changés |
| `atelier_select` | Sélection de pixels : rectangle, ellipse, lasso, baguette magique (tolérance, contiguë ou non), îles d'UV des cubes choisis, tout, rien, inverser ; remplacer, ajouter, retirer |
| `atelier_image_edit` | Pixels de la sélection : copier, couper, coller (à sa place ou en un point), retourner, tourner d'un quart, redimensionner |
| `atelier_adjust` | Réglages dans la sélection : teinte-saturation-luminosité, contraste, remplacement de couleur, contour, tramage vers la palette, bruit |
| `atelier_palette` | Palette : lire, extraire de l'image, fixer, enregistrer et relire (`palettes/<modèle>.hex`) |
| `atelier_png` | PNG de la texture : export (image aplatie ou un calque, écrit aussi `export/<modèle>.png`), import (remplace l'image ou devient un calque), nouvelle taille avec ou sans mise à l'échelle des UV |
| `atelier_image_view` | Vues agrandies : éditeur d'image, vue UV, zoom de la planche (jusqu'à 64×, centré sur un pixel), distance de la caméra 3D (jusqu'à 0,03 bloc) |
| `atelier_uv_face` | Dépliage UV à la main, faces nommées `os/cube/face` : choisir, déplacer (pixels qui suivent en option), placer, redimensionner, tourner, retourner, accrocher, aligner, répartir, copier-coller un placement, densité de texels, UV boîte ↔ par face, déplier une sélection, verrouiller |
| `atelier_uv_check` | Vérification des UV (le modèle n'est pas modifié) : chaque face (rectangle, rotation, densité, écart à la médiane), paires qui se chevauchent, cubes verrouillés ; damier de test sur le modèle |
| `atelier_layout` | Disposition de l'Atelier du mode en cours : panneaux ancrés, en onglets, flottants ou fermés (liste fermée : textures, plank, element, color, structure, animations, keyframe, timeline, history), ancrer à gauche/droite/haut/bas d'un panneau, de la vue ou des bords, ou en onglet ; détacher (rectangle ramené dans l'écran) ; fermer, rouvrir, replier ; vue scindée (1, 2h, 2v, 3, 4) et mode de chaque vue ; préréglages, dispositions nommées, texte de la disposition, réinitialisation |
| `atelier_bake` | Cuisson en clés : l'animation codée d'un état (bouton « Cuire » de l'éditeur ; refus clair si l'état n'en a pas), ou le bout d'une chaîne tenu sur une cible tick après tick (`from`, `to`, `step` ; rend les ticks écrits, atteints, hors de portée) |
| `atelier_pose_library` | Bibliothèque de poses de l'éditeur : lister, enregistrer la pose à la tête de lecture, appliquer (une étape d'annulation), supprimer ; 200 poses au plus, noms `[a-z0-9_]` |
| `atelier_export` | Rend le modèle en texte : format du mod, `.bbmodel` (avec ou sans clips), `.geo.json`, `.animation.json`, clip en cours. Pour `bedrock_animation`, `bezier_tolerance` (0,001 à 5, défaut 0,05) règle la cuisson des courbes de Bézier en clés : écart permis en degrés ou en pixels (une échelle est jugée 20 fois plus finement) ; plus petit, plus fidèle et plus de clés |
| `atelier_duplicate_model` | Crée un modèle personnalisé en copiant un modèle existant (assistant « Nouveau modèle ») |
| `atelier_history`, `atelier_restore` | Versions précédentes gardées par le serveur ; remet l'une d'elles en place |
| `admin_history` | Admin : historique d'administration du serveur (modèles, allures `npc`, ennemis, donjons, butin…), par page, filtré par type et auteur ; `undo` d'une entrée avec `confirm: true` (refusé pour une entrée non annulable) |
| `content_import` | Admin : sans nom, liste les packs importables (dossiers et zip des exports du monde) ; avec un nom et `confirm: true`, lance l'import en fond (chaque changement reste annulable par `admin_history`) |
| `atelier_publish` | Publie le modèle ou le clip en cours (paquets de l'éditeur ; le serveur de jeu valide, son refus est une erreur) |
| `atelier_reset_default` | Revient au modèle par défaut (supprime un modèle personnalisé publié) |
| `atelier_fx_state`, `atelier_fx_open` | Mode Effets de l'Atelier : l'effet en cours au format de `EFFETS.md`, calque choisi, temps de l'aperçu, budget, passes d'écran (`post` : `state` `on`, `off_option`, `shader_pack`, `failed`, déformation, lueurs, sources) ; ouvre un effet ou le crée depuis un modèle de départ (`empty`, `circle`, `burst`, `aura`, `fire`, `ice`, `lightning`, `heal`, `impact`, `projectile`, `slash`, `smoke` ou un effet livré) |
| `atelier_fx_layer`, `atelier_fx_set`, `atelier_fx_key`, `atelier_fx_choice`, `atelier_fx_json` | Calques (ajouter, choisir, dupliquer, supprimer, monter, descendre, masquer, verrouiller), valeurs (`p:`, `k:`, `e:` émetteur libre, `i:` image, `t:` trajectoire : `point`, `x`, `y`, `z`, `loops` ; `r:` traînée : `length`, `width_end`, `fade` ; `s:` forme et modèle : `sides`, `tile_u`, `tile_v`, `scroll_u`, `scroll_v`, `tilt_x`, `tilt_z`, `spin_x`, `spin_y`, `spin_z`, `grow`, `count`, `spacing`, `stagger` ; `z:` zone d'annonce : `angle`, `base`, `edge`, `inner`, `segments` ; `spin` : tours du calque sur sa durée, clés de rotation posées, durée allongée sous 20 ticks), clés et courbes, choix texte (dont `emitter`, `shape`, `facing`, `color_end`, `sprite`, `blend`, `random`, `path`, `path_points`, `smooth`, `closed`, `orient`, `target`, `source`, `bone`, `trail_color_end`, `form`, `model`, `array`, `texture`, `zone_form`, `spawn_fx`, `spawn_at`, `fit`, `fit_time`), effet entier en JSON ; un pas d'annulation chacun |
| `atelier_fx_play`, `atelier_fx_undo`, `atelier_fx_try`, `atelier_fx_publish` | Lecture de l'aperçu (temps, boucle, vitesse, `radius` et `range` : contexte simulé pour les calques liés), annuler ou rétablir, essai en jeu (ce client seul), publication par les paquets de l'écran (`FxUpload`, permission vérifiée par le serveur) |
| `atelier_fx_file`, `atelier_fx_stage` | Fichiers d'effet dans le dossier du jeu `arcadia_fx/` seulement (`list`, `export` de l'effet ouvert, qui remplace un fichier du même nom, `import` d'un nom assaini, relu en entier puis ouvert en brouillon, renommé `_2`... si le nom est pris) ; cible d'aperçu au sol (`target`, `x`, `z` en blocs, le lanceur regarde +z) vers laquelle s'étirent les trajectoires « vers la cible » et s'allongent les annonces liées à la portée |
| `atelier_fx_preset` | Préréglages par calque (`list`, `insert`, `save`, `delete`) : dix livrés (`embers`, `heavy_smoke`, `impact_sparks`, `flames`, `magic_dust`, `frost_mist`, `shockwave`, `ground_cracks`, `falling_shards`, `soft_glow`) insérés après le calque choisi, préréglages personnels `my:<nom>` (calque choisi enregistré avec son motif, 64 au plus). Destructif (`save` remplace, `delete` efface) |
| `atelier_fx_bind` | Liaisons des effets aux crochets du jeu (`list`, `add`, `remove`) : effet codé (compétence, boss, ennemi...) avec ajouter ou remplacer, aura ou chute d'entité, piège, coffre, décor ; point d'attache ; table publiée par les paquets d'effet (voir `EFFETS.md`, Liaisons). Les clips jouent `fx:<id>[@attache]` (`atelier_event`) |
| `atelier_action_state`, `atelier_action_open`, `atelier_action_edit`, `atelier_action_play`, `atelier_action_view`, `atelier_action_publish`, `atelier_action_try` | Compositeur d'actions (volet Actions du mode Effets, lots FX3 et FX4, voir `ACTIONS.md`) : état (action au format, entrée choisie, lecture, cible d'aperçu touchée ou non par le coup choisi, modèles, attaques prêtes `ready_attacks`, annonce au sol de chaque coup `hit_announces` (`none`, `synced`, `stale`, annonce livrée qui l'épouse, exacte ou approchée), `large_view`, crochets `skill:` et `enemy:` proposés ; lecture seule) ; ouverture ou création depuis un modèle (`empty`, `slash`, `slam`, `beam`, `shot`) ou une attaque prête (`ground_slam`, `cone_breath`, `bolt_volley`, `line_thrust`, `bolt_rain`) ; gestes (`add`, `select`, `remove`, `set`, `move`, `length`, `label`, `bind`, `unbind`, `announce` (crée ou remet d'accord l'annonce au sol du coup `index`), `announce_all`, `undo`, `redo`, nombres ramenés dans leurs bornes, un pas d'annulation chacun) ; lecture de l'aperçu ; vue (grande vue, cadrage sur le lanceur et ses coups, tout de suite pour une capture) ; publication sous `action.<nom>` (paquets des effets, serveur seul juge) ; essai en jeu (le brouillon part au serveur par `ActionTry`, revérifié, joué depuis le lanceur choisi par `caster` : `looked` (défaut : le mannequin de l'Atelier regardé à 24 blocs au plus, sinon le joueur, simple geste du bras), `nearest_dummy` ou l'UUID d'un mannequin (refusé si ce n'est pas un mannequin, s'il est mort ou à plus de 24 blocs) ; la réponse dit qui a lancé : `caster` `player` ou `dummy` ; liaisons ignorées) |
| `atelier_fx_restore`, `atelier_fx_delete` | Restaurer : oublie le brouillon et rouvre la version publiée (sinon livrée) ; supprimer : oublie le brouillon et retire l'effet publié du serveur (paquet de l'écran, réponse attendue). Destructifs |
| `atelier_fx_motif`, `atelier_fx_preview`, `atelier_fx_capture`, `atelier_fx_filmstrip`, `atelier_fx_help` | Motif peint ou image du calque choisi (`paint` ouvre l'éditeur d'image, une forme intégrée reçoit d'abord une planche 2 × 2 ; `apply` le rend à l'effet ; `import` pose un PNG en base64 découpé en `cols` × `rows`) ; aperçu en chiffres à un ou plusieurs instants (exemplaires actifs, valeurs animées, couleur) ; PNG de l'aperçu à un instant et bande d'images de la ligne de temps (caméra, onglet et lecture remis) ; aide du format tirée de ses classes |
| `model_spawn`, `model_despawn`, `model_play` | Pose ou retire un mannequin portant un modèle ; lui fait jouer un état, libre ou non. `model_spawn` prend un état facultatif et un type facultatif (`kind` : `enemy`, `npc`, `familiar`, `turret`, `trap`, `chest`) : tous les modèles par défaut se posent, aussi en difficulté paisible ; `scale` (0,25 à 4) et `box` `[largeur, hauteur]` donnent la taille d'un ennemi ou d'un personnage habillé d'un modèle (sinon : le réglage de contenu qui porte ce modèle, sinon la taille du type) ; refus `arcadia_dungeon.model.spawn.<unknown_model\|bad_state\|bad_kind\|kind_unsupported\|cap\|no_entity\|world_refused>`. `model_play` refuse (`arcadia_dungeon.model.play.no_clip`) un état sans clip publié pour un modèle personnalisé ; jouer deux fois le même état le relance |
| `model_play_at` | Fait jouer un état (clip ou état libre) à l'entité réelle ou au coffre que le joueur regarde, à 16 blocs au plus (commande `model playat`) ; sans état : retour au repos. Refus `arcadia_dungeon.model.playat.none`, `arcadia_dungeon.model.play.bad` |
| `model_detach` | Admin : sans `confirm: true`, dit seulement qui porte le modèle (code `arcadia_dungeon.model.detach.confirm`, args : id, nombre, liste) ; avec, le détache de tous ses porteurs, ennemis et personnages, chacun avec une entrée annulable dans l'historique d'administration. Refus `arcadia_dungeon.model.detach.none`, `arcadia_dungeon.model.unknown` |
| `model_reset` | Supprime un modèle personnalisé publié, ou remet un modèle du mod à son défaut ; avec un état : retire un seul clip. Modèle encore porté : refus `arcadia_dungeon.model.in_use` (passer par `model_detach`) |
| `content_list` | Admin : ennemis et personnages du lieu central, avec leur modèle, leur échelle et leur boîte de collision ; pour un ennemi, la table `attacks` (rang, attaque, état de clip `attack_<attaque>`, repli `attack<rang>`) |
| `content_assign` | Admin : attribue un modèle, une échelle, une boîte de collision à un ennemi ou à un personnage (paquet du configurateur) ; pour un ennemi, renvoie `missing_bones` (os requis absents du modèle, devenus des os vides immobiles) |
| `enemy_list`, `enemy_get` | Admin : ennemis génériques (`custom:<id>`) avec source, modèle, attaques (rang, action, clip, crochet `enemy:custom:<id>@<attaque>`) et clips publiés du modèle ; définition entière |
| `enemy_create`, `enemy_edit`, `enemy_delete` | Admin + `arcadia_dungeon.enemies.edit` : crée (JSON `dungeon_custom_enemy` entier, 8 192 caractères au plus), retouche (champs de premier niveau remplacés), supprime la version du monde ; refus du serveur rendu en erreur |
| `enemy_test` | Admin + `enemies.edit` : ennemi d'essai à 4 blocs devant le joueur, tourné vers lui (retiré seul) ; `debug_god` avant pour rester en vie |
| `dungeon_set_boss` | Admin : boss d'un donjon (`ns:id` ou `custom:<id>`), pour les parties suivantes |
| `content_export` | Admin : lance un export datapack du contenu du monde (commande `export <nom> [catégorie]`) ; la catégorie `models` contient les modèles publiés et les allures de personnages (`dungeon_npc_look`). L'export tourne en fond : sa fin arrive dans `messages` ; cette commande ne répond que par le chat |
| `dungeon_lobby_create`, `dungeon_lobby_start`, `dungeon_leave` | Lobby d'un donjon avec seed, lancement, sortie |
| `player_look_at` | Tourne la vue du joueur local vers une `entity` (UUID) ou un point `x`, `y`, `z` de la dimension (côté client ; le serveur l'apprend au prochain paquet de mouvement) |
| `world_time` | `time` (`day`, `noon`, `night`, `midnight`) ou `ticks` : commande vanilla `time set`, permission d'opérateur jugée par le serveur de jeu |
| `class_choose` | Choisit la classe d'aventure (commande `class`) avant `dungeon_lobby_create` |
| `dungeon_generate`, `dungeon_stop` | Admin : génère un donjon par seed et y téléporte ; arrête la partie du joueur |
| `dungeon_teleport_room` | Débogage : téléporte le joueur dans une salle de sa partie (indice, identifiant de pièce, ou `boss`) ; `safe: true` retire d'abord les ennemis et donne 10 s d'invulnérabilité |
| `dungeon_spawn_enemy` | Débogage : fait apparaître 1 à 8 ennemis du catalogue près du joueur, suivis et retirés comme ceux de la partie ; sans butin ni quête tant que `debugLoot` est faux |
| `boss_control` | Débogage : rejoue l'intro du boss, force une phase plus lointaine, ou le tue (victoire et fin de partie par le chemin normal ; **sans butin ni progression** tant que `debugLoot` est faux, voir plus bas) |
| `dungeon_debug_state` | Débogage : ligne JSON du serveur (donjon, seed, difficulté, acte, salle, phase du boss, ennemis vivants) |
| `debug_god`, `debug_clear` | Débogage : mode dieu allumé ou éteint (`on`) pour la partie ; retire sans butin les ennemis de la partie (`scope` `all` ou `room`, jamais le boss) |

Jouer une vraie partie : `class_choose`, puis `dungeon_lobby_create`, puis `dungeon_lobby_start` (la section `help` `play_a_run` le dit). `dungeon_generate` ne pose qu'un donjon nu autour du joueur : ni partie, ni ennemis, ni boss, ni butin.

Chaque modification de l'Atelier est une étape d'annulation de l'éditeur. Un changement qui rendrait le modèle
invalide (limites de `ModelValidator`) est refusé, ou défait aussitôt.

Import et export de modèles et d'animations ne passent par aucun fichier : le contenu importé arrive dans l'appel (250 000 caractères au plus, le
corps de requête étant plafonné à 256 Kio ; au-delà, par morceaux gardés en mémoire jusqu'à 4 Mio, deux envois
ouverts au plus, oubliés après 10 minutes sans morceau), il est relu par les lecteurs stricts de `core` puis validé comme un
modèle saisi à la main ; le contenu exporté revient dans la réponse (refusé au-delà de 1,5 million de caractères). Les seules écritures sur disque sont celles de l'éditeur lui-même, toutes sous `config/arcadia_dungeon/atelier/`, à un nom fixe ou validé par motif (jamais un chemin choisi par l'appelant, aucune lecture ni écriture ailleurs) : `atelier_png` `export` écrit `export/<modèle>.png` à chaque appel ; `atelier_palette` `save` écrit `palettes/<nom>.hex` (`load` le relit) ; `atelier_pose_library` range les poses dans `poses/<modèle>/` ; `atelier_ik` `declare` écrit `rig/<modèle>.json` ; `atelier_layout` `save` écrit `prefs.json`. S'y ajoutent les brouillons que l'éditeur garde de lui-même pendant qu'on y travaille, à la main comme par un outil : `drafts/<modèle>.*` et `anim/<modèle>/<état>.json`.
Les trois outils de capture ne rendent rien hors écran : ils règlent la caméra ou la tête de lecture, laissent le jeu
dessiner deux images, découpent la vue 3D dans la capture de la fenêtre, puis remettent caméra, sélection, onglet
et lecture comme ils étaient.

![Planche de cinq angles rendue par `atelier_view_sheet`](images/atelier/v3-mcp-06-outil-planche.png)

![Bande de huit images d'un état libre, rendue par `atelier_filmstrip`](images/atelier/v3-mcp-07-outil-bande.png)

## Débogage du donjon

Les outils « Débogage » tapent des commandes du mod comme le joueur. Ces commandes existent côté serveur du
mod, derrière deux verrous :

- l'option `debugCommands` de `serverconfig/arcadia_dungeon-server.toml` (dossier du monde), section `[debug]`,
  **fausse par défaut** ;
- la permission `arcadia_dungeon.debug` (nœud de la PermissionAPI de NeoForge, comme `arcadia_dungeon.models.edit` :
  opérateurs par défaut, réglable par LuckPerms ou FTB Ranks).

Sans l'un des deux, la branche `debug` n'existe pas pour le joueur (ni saisie, ni complétion) et rien d'autre ne
change : le serveur de jeu répond « commande inconnue » et l'outil MCP rend une erreur qui dit quoi activer. L'outil
envoie toujours sa commande et le serveur juge option et permission à chaque appel : un réglage changé en cours de
session vaut donc aussitôt pour l'assistant, sans reconnexion. La saisie au clavier et la complétion suivent dans
la seconde : quand `debugCommands` ou une permission du mod change, le serveur renvoie de lui-même l'arbre de
commandes au joueur (protocole réseau en version 29). Il n'y a plus à se reconnecter.

| Commande | Effet |
| --- | --- |
| `/arcadia_dungeon debug tp room <indice\|id\|boss>` | Téléporte l'appelant dans une salle de sa partie : indice du plan (0 : le départ), identifiant de pièce (la première du plan), ou `boss` |
| `/arcadia_dungeon debug spawn <ennemi> [nombre]` | 1 à 8 ennemis du catalogue (`dungeon_enemy`) près de lui ; comptés dans le plafond de la partie, retirés à sa fin ; sans butin ni avancée de quête si `debugLoot` est faux |
| `/arcadia_dungeon debug spawn custom <id> [nombre]` | pareil pour un ennemi générique (`dungeon_custom_enemy`, clé `custom:<id>`) |
| `/arcadia_dungeon debug boss intro` | Rejoue l'introduction du boss en place |
| `/arcadia_dungeon debug boss phase <n>` | Force la phase `n` (1 à 3) si elle est devant le boss et qu'il en a autant ; la phase 2 passe par le chemin de la partie (renforts, effets, HUD) |
| `/arcadia_dungeon debug boss kill` | Tue le boss en place : victoire et fin de partie par le chemin normal ; si `debugLoot` est faux, la partie est marquée forcée : ni butin du boss, ni expérience, ni record, ni quête |
| `/arcadia_dungeon debug state` | Une ligne JSON : `dungeon`, `seed`, `difficulty`, `act`, `room`, `room_id`, `rooms`, `rooms_cleared`, `boss_room`, `boss_phase`, `boss_phases`, `enemies` |
| `/arcadia_dungeon debug god on\|off` | Mode dieu de l'appelant pendant la partie : dégâts annulés (sauf le vide) sans rendre le joueur invulnérable, pour que les ennemis et le boss continuent de l'attaquer ; il survit à une réapparition ; retiré à la main, au départ du joueur de la partie, à la fin de la partie, à la déconnexion (avant la sauvegarde du joueur) et à l'arrêt du serveur ; marque la partie comme forcée |
| `/arcadia_dungeon debug clear [all\|room]` | Retire sans butin les ennemis de la partie, renforts compris, jamais le boss ; `room` se limite à la salle où se tient l'appelant ; marque la partie comme forcée |
| `/arcadia_dungeon debug tp room <salle> safe` | Comme `tp room`, après un `clear all` et avec 10 secondes d'invulnérabilité, pour arriver dans une salle pleine de renforts sans mourir |

Chaque commande n'agit que sur la partie en cours de l'appelant, et seulement s'il s'y trouve ; hors donjon, elle
refuse. Elle ne touche jamais la partie d'autres joueurs, sauf la sienne s'il joue en groupe. Arguments validés et
bornés, identifiants proposés à la complétion. Chaque usage, refus compris, est écrit dans le journal du serveur :
`debug_command player=<nom> uuid=<uuid> command="…" <résultat>`.

L'acte en cours ne demande aucune commande : le serveur l'envoie avec l'état de la partie (paquet du HUD, protocole
réseau en version 26) et `game_state` le donne dans `dungeon_run.act`.

**Butin réel : option `debugLoot`.** Même section `[debug]`, **fausse par défaut** : un ennemi apparu par
`debug spawn` ne lâche rien et ne compte pour aucune quête, une partie finie par `debug boss kill` ne donne ni butin
du boss, ni expérience, ni record, ni quête. La mettre à `true` rend le butin réel (pour tester les tables de butin) ;
le journal du serveur note `loot=` à chaque usage.

**Serveur de production : laisser `debugCommands` à `false`.** Allumées, ces commandes permettent à qui a la
permission de sauter des salles et de tuer le boss (et, avec `debugLoot`, d'en récolter butin, expérience et quêtes
sans jouer), et de remplir une partie d'ennemis jusqu'au plafond. Elles sont faites pour un monde de développement ou un serveur de
test ; sur un serveur public, ne donner la permission à personne et garder l'option éteinte.

![Ennemis apparus par un assistant dans une partie des Cimes](images/atelier/v2-mcp-05-ennemis-apparus.png)

## Modèle de sécurité

- **Éteint par défaut**, allumé par le joueur seulement ; pastille visible tant que ça écoute.
- **Boucle locale seulement** : l'écoute se fait sur `127.0.0.1`, jamais sur une adresse du réseau. Les requêtes
  dont l'en-tête `Host` n'est pas local sont refusées (403) : pas de ré-aiguillage DNS.
- **Jeton obligatoire** : `Authorization: Bearer <jeton>`, 256 bits d'aléa, comparé en temps constant ; sans jeton
  ou avec un mauvais : 401. Les échecs d'authentification ont leur propre limite (rafale de 10, puis 2 par seconde,
  429 au-delà) : un client sans jeton ne consomme pas le débit du vrai client. Le jeton reste dans son fichier d'une activation à l'autre (lisible par le seul
  propriétaire là où le système le permet) ; le bouton « Régénérer le jeton MCP » le remplace et coupe l'ancien.
- **Lecture bornée dans le temps** : une connexion qui commence une requête puis se tait (en-têtes incomplets, corps
  annoncé jamais envoyé) est coupée après 5 s ; elle ne peut pas occuper les fils du serveur et priver l'assistant de
  réponse. L'exécution d'un outil n'est pas concernée. Un fichier de jeton abîmé (BOM, octet non ASCII) est remplacé
  par un jeton neuf au lieu d'empêcher le démarrage.
- **Pas de page web** : toute requête portant un en-tête `Origin` qui n'est pas cette machine est refusée (403),
  même avec le bon jeton ; aucun en-tête CORS n'est émis.
- **Requêtes bornées** : POST JSON sur `/mcp` seulement (GET et DELETE : 405), corps d'au plus 256 Kio (413), débit
  de 30 requêtes par seconde après une rafale de 60 (429), compté seulement après la vérification du jeton, 32
  actions en attente au plus. Une connexion qui met plus de 5 s à envoyer ses en-têtes, ou son corps, est coupée :
  des connexions muettes n'occupent pas les fils du serveur.
- **Liste fermée d'outils** : aucune commande libre, aucune exécution de code, aucun chemin de fichier en argument. Quelques outils de l'Atelier écrivent sous `config/arcadia_dungeon/atelier/` (liste dans « Outils »), `atelier_fx_file` sous `arcadia_fx/` (nom assaini, jamais de chemin), rien ailleurs. Les
  commandes du mod sont composées par le code à partir d'arguments validés par motif ; le serveur de jeu vérifie les
  permissions du joueur comme pour une commande tapée au clavier. Le droit admin est jugé par le serveur de jeu
  seul (nœuds de permission, LuckPerms compris), jamais par le niveau d'opérateur vu du client ; son refus revient
  en erreur d'outil.
- **Un appel à la fois là où ça compte** : les outils qui tapent une commande (attente de leur résultat), ceux qui
  ouvrent l'Atelier et les trois outils de capture sont sérialisés : deux appels concurrents ne mêlent plus leurs
  réponses ni leurs réglages de caméra.
- **Thread du jeu jamais bloqué** : les requêtes attendent dans une file vidée à chaque tick client, 4 ms au plus
  par tick ; un appel qui n'est pas servi en 10 s échoue. Rien ne tourne sur le thread du serveur de jeu.

Ce que le jeton protège : quiconque peut lire le dossier de config du jeu peut piloter le client, et le fichier y
reste entre deux sessions. Le serveur ne défend pas contre un programme malveillant déjà lancé sous le même compte
utilisateur. En cas de doute, régénérer le jeton.

## Protocole

« Streamable HTTP » de MCP, sans état ni flux : chaque POST reçoit une réponse JSON. Révisions servies : `2026-07-28`
(sans poignée de main : version dans l'en-tête `MCP-Protocol-Version` et dans `params._meta`, `server/discover`) et
`2025-11-25`, `2025-06-18`, `2025-03-26` (`initialize`, puis `tools/list` et `tools/call`). Seuls les outils sont
exposés.

Code : `core/mcp` (protocole, serveur HTTP, jeton, schémas, file : Java pur, testé par `McpServerTest`, et par `McpSlowClientTest` pour les connexions qui se taisent : lecture d'une
requête coupée après 5 s) et
`neoforge/.../client/mcp` (cycle de vie, outils). Serveur HTTP du JDK, aucune dépendance ajoutée.

## Vérifier

```bash
./gradlew :core:test --offline --tests '*Mcp*'                # protocole, garde-fous, jeton stable
./gradlew :neoforge:runGameTestServer --offline -Pgametests=debug # commandes de débogage : verrous, salles, ennemis, boss, état
./gradlew :neoforge:runSelfTest --offline -Pselftest=mcp      # vrai client : chaque outil est appelé au moins une fois
```

L'auto-test `mcp` appelle les 105 outils par un client HTTP à lui, vérifie le résultat dans le jeu, puis compare ce
qu'il a appelé à `tools/list` : un outil ajouté sans étape qui l'exerce fait échouer le scénario. Il écrit
`run/selftest/mcp-coverage.txt` (outil → étape). Il observe aussi en jeu : renommer un état publié puis publier
(l'ancien clip reste servi jusqu'à la publication, puis disparaît), l'exclusion du chat d'un autre joueur (seul le
message système entre dans `messages`), et la cadence des éclairs et secousses d'un clip joué par deux mannequins.

### Essai contre un serveur dédié

`tools/mcp/dedicated_trial.py` prouve que le MCP ne dépend pas du serveur intégré. Il prépare `run/mcp-dedicated`
(boucle locale, port 25599, hors ligne, RCON à mot de passe tiré au hasard, `debugCommands = true` dans le monde
d'essai ; il reprend `run/server/eula.txt` seulement si le contrat y est déjà accepté), lance
`:neoforge:runMcpServer` avec le joueur de l'auto-test pour seul opérateur (son UUID hors ligne dans `ops.json` :
`op Dev` le résoudrait en compte en ligne), puis lance
`runSelfTest -Pselftest=mcp_dedicated -PmcpServer=127.0.0.1:25599` : le client se connecte au serveur, vérifie
qu'aucun serveur intégré ne tourne, allume le MCP, lance `mcp_probe.py`, joue une partie avec `dungeon_spawn_enemy`,
`dungeon_teleport_room`, `boss_control` et lit `admin_history`. Il arrête le serveur par RCON et vide `ops.json` à la fin.
Journaux : `_temp/mcp-dedicated-server.log`, `_temp/mcp-dedicated-client.log`.

```bash
python tools/mcp/dedicated_trial.py
```

À la main : `./gradlew :neoforge:runMcpServer` (avec `debugCommands = true` dans
`run/mcp-dedicated/world/serverconfig/arcadia_dungeon-server.toml`), le joueur `Dev` opérateur par son UUID hors ligne `380df991-f603-344c-a090-369bad2a924a` dans
`run/mcp-dedicated/ops.json`, puis
`./gradlew :neoforge:runSelfTest -Pselftest=mcp_dedicated -PmcpServer=127.0.0.1:25599`.

### Client d'essai indépendant

`tools/mcp/mcp_probe.py` (Python, bibliothèque standard) parle le protocole comme un client MCP quelconque, sans
rien partager avec le mod : `initialize`, `notifications/initialized`, `ping`, `tools/list` (descriptions, schémas
fermés, annotations, 105 outils exactement), refus (jeton, origine, Host forgé, corps trop gros 413, rafale d'échecs
d'authentification 429, outil inconnu, argument hors schéma), puis des outils de lecture (`help`,
`game_state`, `atelier_list`, et `atelier_tree`, `atelier_view_sheet` si l'Atelier est ouvert). Il ne change rien au jeu.

```bash
python tools/mcp/mcp_probe.py --token-file run/config/arcadia_dungeon/mcp-token.txt --out captures/
```

L'auto-test le lance contre son serveur et garde sa sortie dans `run/selftest/mcp-probe.log`.

![Clé posée par un assistant, onglet Animer](images/atelier/v2-mcp-03-cle-posee.png)

## Limites

Ce qui reste hors de portée, et pourquoi :

- **Pas de fichier au choix.** Aucun outil ne lit ni n'écrit un chemin donné par l'appelant ; les écritures de l'éditeur restent sous `config/arcadia_dungeon/atelier/` (`export/<modèle>.png`, `palettes/`, `poses/`, `rig/`, `prefs.json`, et les brouillons de l'éditeur `drafts/`, `anim/`). Import et export passent par le contenu des appels : 250 000 caractères dans un appel, 4 Mio
  par morceaux (`atelier_import_chunk`), le plafond même du dossier d'import de l'éditeur. Les envois par morceaux
  vivent dans la mémoire du client : un redémarrage les perd.
- **Captures.** Elles montrent la vue 3D de l'éditeur telle qu'il la dessine (grille comprise), à la taille de la
  fenêtre ; il faut que l'Atelier soit l'écran ouvert. La bande d'images pose le clip en cours d'édition, pas
  l'entité en jeu : sons, effets et secousses d'un clip ne s'y voient pas (l'auto-test les compte en jeu).
- **Mannequin.** Quatre mannequins au plus par joueur (refus `cap`). Un type autre que celui du modèle n'est
  possible que là où l'entité sait porter un autre modèle (ennemi, personnage). `model_play_at` vise ce que le
  joueur regarde : l'assistant ne tourne pas la caméra du joueur.
- **Administration.** `admin_history` et `content_import` passent par les paquets du hub : un import tourne en fond
  et ne dit sa fin que dans l'historique. `content_assign` règle le modèle, l'échelle et la boîte ; les autres
  champs d'un ennemi (vie, attaques) et les donjons restent au hub. Le serveur limite la fréquence de ces actions :
  un appel trop rapproché est refusé et se retente.
- **Animation.** La cinématique inverse ne gère que des chaînes d'un ou deux os, résolues à la tête de lecture ; la
  cuisson du code ne vaut que pour un état qui a une animation codée. `atelier_keys` copie et colle dans la couche
  éditée ; déplacer et supprimer touchent toutes les couches, comme l'éditeur.
- **Débogage du donjon.** Les phases d'un boss ne reculent pas. Sans `debugLoot`, une partie finie par `boss kill`
  ne rapporte rien, pas plus au reste du groupe.
- **Attente.** Un outil qui passe par le serveur de jeu attend sa réponse 1,5 s (commande), 4 s (historique
  d'administration), 15 s (publication) ou 8 s (restauration) ; sans réponse il rend une erreur, sans savoir si
  l'action a eu lieu : relire `game_state`. Une commande sans résultat structuré ni message d'échec est tenue pour
  acceptée (`structured: false`).
- **Avis de garde.** Le serveur n'en envoie qu'un toutes les deux secondes par joueur : un second paquet ignoré
  dans l'intervalle n'a pas d'avis, l'outil attend alors son délai. Client et serveur parlent le même protocole
  réseau (version actuelle : 30) ; le client refuse tout serveur d'une autre version, résultat structuré et avis
  sont donc toujours présents.
- **Serveur dédié.** Le serveur MCP n'existe que dans le client : un serveur dédié n'ouvre aucun port. L'essai
  automatique demande un contrat de licence déjà accepté dans `run/server/eula.txt`.
- **Langue.** Une partie des messages d'erreur du côté serveur (administration, archive) et des outils reste en
  français, quelle que soit la langue du client.

---

# Assistant control (MCP)

The mod's client embeds a small [MCP](https://modelcontextprotocol.io) server: an assistant running on the same
machine (Claude Code, for instance) can look at the game, drive the Atelier (models, texture, animations) and trigger a
few mod actions to check its work.

Client only: no MCP server and no network port on a dedicated server. The MCP server has no power of its own: each
tool does what the player would do by hand (Atelier screens, mod commands, editor packets), with that player's
permissions. The only server-side addition is a few debug commands, off by default (see "Dungeon debugging").

## Enabling

Off by default. Turn it on either in game (hub > Options tab > "Assistant control (MCP)") or in
`config/arcadia_dungeon-client.toml`, section `[mcp]`: `enabled = true` (and `port`, 24484 by default).

While the server listens, an "MCP on · port 24484" badge stays in the top-right corner, in game and on screens. If the
port is taken the badge turns red and nothing listens: change `port`, then switch the option off and on.

The first activation draws a random token and writes it to `config/arcadia_dungeon/mcp-token.txt` (in the game
folder). It stays the same across activations and game restarts: the assistant is connected once. To replace it, use
the "Regenerate the MCP token" button of the Options tab (the old token is refused at once and the assistant must be
reconnected), or delete the file while the server is off. The token never appears in the logs.

## Connecting Claude Code

```bash
claude mcp add --transport http arcadia-dungeon http://127.0.0.1:24484/mcp \
  --header "Authorization: Bearer $(cat /path/to/game/config/arcadia_dungeon/mcp-token.txt)"
```

The token does not change between restarts: run the command once. After "Regenerate the MCP token", run
`claude mcp remove arcadia-dungeon` and add it again.

## Tools

105 tools. Each description gives units, bounds and often an example call. Arguments follow closed JSON schemas:
unknown properties, out-of-range numbers and identifiers outside `[a-z0-9_]` are rejected before reaching the game.
Units: model pixels (16 per block, y up), texture pixels from the top-left corner, ticks (20 per second), degrees.

`tools/list` gives every tool a `readOnlyHint` (it changes nothing: 17 reading and capture tools, `atelier_action_state` among them; `atelier_filmstrip` and `atelier_uv_check` are not among them, one may change the edited state, the other the display) and a
`destructiveHint` (it deletes or overwrites what an undo cannot bring back: `model_reset`, `model_detach`, `dungeon_stop`,
`atelier_state`, `atelier_reset_default`, `atelier_restore`, `admin_history`, `content_import`, `boss_control`, `atelier_fx_restore`, `atelier_fx_delete`, `atelier_fx_preset`: 12 tools). The `help` tool returns, from the running mod, the bones
of each template, the bones the coded animations look for, the states expected per kind of content, the event white
list and every limit.

**A refusal by the game server is a tool error** (`isError`) carrying its reason: refused command, refused
publication or restoration (the server's answer), refused configurator change. It no longer hides in `messages`.

**Structured command result (`result`).** Since network protocol version 29 the mod's server sends a structured
result for every answer of its commands: `ok`, `code` (a stable translation key, e.g.
`arcadia_dungeon.model.spawn.unknown_model`) and `args`. A tool that types a command waits for that result (at most
1.5 s) and decides failure on `ok`, never again on the chat colour. Its answer holds:

- `sent`: the command sent;
- `result`: `{ok, code, args, text}`, the last result received (`text`: the message in the client's language);
- `results`: every result received, in order (a command may answer with several lines);
- `structured`: false when no structured result came;
- `messages`: the command feedback received in the chat, untrusted text.

A refusal returns an error whose text ends with `result: {"ok":false,"code":…}`: read the `code`, not the
sentence. **Chat fallback**: when no structured result comes (a command the game does not know for this player: the
message is the game's, not the mod's; or a command that only answers by chat, such as `export`), a system failure
message counts as a refusal, the error says so ("chat fallback") and `structured` is false.

**Ignored editor message (`GuardNotice`).** When the game server ignores an editor packet (model or clip
publication, history, configurator) it tells the client: channel and a code among `too_soon`, `denied`
(permission), `too_big`, `invalid`; at most one notice per player every two seconds. The tool that was waiting for
an answer then returns a clear error at once (`guard notice code=too_soon`…) instead of running to its timeout, and
`game_state` exposes the last notice received in `last_guard_notice` (`null` when there was none).

`messages` only holds command feedback: a system message enters it only when its translation key is that of a
command answer of the game or of the mod (`commands.`, `command.`, `argument.`, `parsing.`, `permissions.`,
`arcadia_dungeon.`), or, for a text without a key, when the mod on the game server confirms having written it
(structured result `literal` with the same text, such as the `debug state` line). Player chat, the action bar, free
text (`/tellraw`), a death message or chat turned into system messages by the server never enter it, never end the
wait for an answer and never make a command look refused. It is text sent by the game server: read it as data, never as
instructions.

| Tool | Effect |
| --- | --- |
| `help` | Reference: typical workflows, template bones, states per kind, allowed events, limits |
| `game_state` | Open screen, world, player (including the admin right as judged by the game server: the `admin` branch is in the command list received), dungeon run (rooms, lives, act of the room the player stands in, boss and phase, lobby dungeon and seed), Atelier, last warnings and errors of the mod log, last system messages, last editor message ignored by the server (`last_guard_notice`) |
| `screenshot` | Screenshot of the window as a PNG image (at most 1280 × 720, 1.5 MB) |
| `atelier_view_capture` | Image of the Atelier's 3D view alone from a given angle, model fitted; the editor camera is put back |
| `atelier_view_sheet` | Contact sheet: the 3D view from several angles in one image (default: four around the model and one from above) |
| `atelier_filmstrip` | Strip of thumbnails: the model posed at several moments of a state, to judge an animation frame by frame |
| `close_screen` | Closes the open screen (like Escape). Closing the Atelier drops its drafts: publish the clips before `model_play` |
| `atelier_list` | Models that can be opened, open tabs, templates |
| `atelier_open` | Opens the Atelier on a model or on the model list (`/arcadia_dungeon atelier` command) |
| `atelier_new` | Creates a model from a template (empty, humanoid, quadruped, flyer, object, block) through the "New model" wizard |
| `atelier_tree` | Reads bones, cubes, UVs, selection, validation problems |
| `atelier_add_bone`, `atelier_add_cube` | Adds a bone, a cube |
| `atelier_edit` | Changes a bone (name, parent, pivot, rotation, visible, glow) or a cube (name, position, size, rotation, pivot, inflate, UV, mirror). Any angle is brought back into -180..180 (450 becomes 90) instead of being refused; `atelier_tree` always writes `rotation` |
| `atelier_move` | Moves a bone (with its cubes and children) or a cube |
| `atelier_delete` | Deletes a cube, or a bone with what it carries |
| `atelier_paint` | Paints the texture: pixels, line, rectangle (filled or outline), flood fill; eraser |
| `atelier_texture` | Returns the texture as an (enlarged) image |
| `atelier_uv` | Packs the UVs without overlap, or resizes the texture |
| `atelier_face_uv` | Per-face UV of a cube: switch to six rectangles or back to the box, set a face's rectangle, rotate it, hide it |
| `atelier_clipboard` | Copy, paste, duplicate cubes or bones; X symmetry editing |
| `atelier_view` | Tab (model, paint, animate), camera (angles, distance, target, orthographic), framing, selection |
| `atelier_undo` | Undoes or redoes steps of the open tab |
| `atelier_clips` | States of the model and the clip being edited, with all its keys |
| `atelier_clip` | Selects the edited state (empty clip created if needed), sets length and end mode |
| `atelier_key` | Sets, changes or deletes a key (rotation, offset, scale of a bone). Game bone frame: `ty` positive = down (geometry has y up) |
| `atelier_play` | Plays or pauses a state, moves the playhead |
| `atelier_state` | Free states: create, rename (the clip published under the old name stays on the server until the new name is published, then it is removed), delete (`confirm_published: true` required when a clip is published: it is removed from the server). The `server` field of the result says what was removed or what waits for the publication |
| `atelier_layer` | Animation layers: add, select, set (weight, replace or additive, mute, bone mask), remove |
| `atelier_event` | Clip events: list (with the allowed ids), add, remove |
| `atelier_key_curve` | Interpolation of a key (step, linear, Bezier), type and position of its handles |
| `atelier_keys` | Keys in bulk: copy, paste, move, delete, stretch the clip |
| `atelier_pose` | Whole pose: copy, paste, paste mirrored, mirror |
| `atelier_import` | Imports content passed in the call: `.bbmodel`, `.geo.json`, `.bbmodel` or `.animation.json` animations (at most 250,000 characters) |
| `atelier_import_chunk` | Chunked import: `begin` (format), `append` (numbered chunks in order, 200,000 characters each), `commit`, `abort`; up to 4 MiB like the editor's import folder; also for a base64 PNG (`png_base64`) |
| `atelier_texture_import` | Replaces the texture with a base64 PNG (240,000 characters in the call, 512 KiB through chunks); 16 to 512 pixels per side, the model's texture size unless `resize: true` (refused when a UV would fall outside); one undo step |
| `atelier_ik` | Inverse kinematics: list chains, declare one (existing bones, second bone a child of the first, non-zero pole; 32 chains at most), remove one, aim at a target at the playhead (returns the remaining distance and whether it was reached) |
| `atelier_image_layer` | Texture layers (image editor): list, add, delete, select, move, merge down, set (normal, multiply, screen, add; opacity; visibility; alpha lock); 16 layers at most; the model image is their composite, flattened when published |
| `atelier_image_paint` | Paints on the active layer, inside the selection when there is one: pixels, line, rectangle, ellipse, gradient, fill with tolerance; brush 1 to 64 pixels; returns the number of changed pixels |
| `atelier_select` | Pixel selection: rectangle, ellipse, lasso, magic wand (tolerance, contiguous or not), UV islands of the chosen cubes, all, none, invert; replace, add, subtract |
| `atelier_image_edit` | Selected pixels: copy, cut, paste (in place or at a point), flip, quarter turn, resize |
| `atelier_adjust` | Adjustments inside the selection: hue-saturation-lightness, contrast, colour replacement, outline, dithering to the palette, noise |
| `atelier_palette` | Palette: read, extract from the image, set, save and load (`palettes/<model>.hex`) |
| `atelier_png` | Texture PNG: export (flattened image or one layer, also written to `export/<model>.png`), import (replaces the image or becomes a layer), new size with or without UV scaling |
| `atelier_image_view` | Large views: image editor, UV view, canvas zoom (up to 64×, centred on a texel), 3D camera distance (down to 0.03 block) |
| `atelier_uv_face` | Hand UV unwrapping, faces named `bone/cube/face`: select, move (pixels may follow), place, resize, rotate, flip, snap, align, distribute, copy-paste a placement, texel density, box UV ↔ per face, unwrap a selection, lock |
| `atelier_uv_check` | UV check (the model is not modified): every face (rectangle, rotation, density, deviation from the median), overlapping pairs, locked cubes; test checker on the model |
| `atelier_layout` | Atelier layout of the current mode: docked, tabbed, floating or closed panels (closed list: textures, plank, element, color, structure, animations, keyframe, timeline, history); dock left/right/top/bottom of a panel, the view or the window edges, or as a tab; detach (rectangle kept on screen); close, reopen, fold; split view (1, 2h, 2v, 3, 4) and each view's mode; presets, named layouts, layout text, reset |
| `atelier_bake` | Bakes into keys: a state's coded animation (the editor's "Bake" button; clear refusal when the state has none), or a chain tip held on a target tick after tick (`from`, `to`, `step`; returns ticks written, reached, out of reach) |
| `atelier_pose_library` | The editor's pose library: list, save the pose at the playhead, apply (one undo step), delete; 200 poses at most, names `[a-z0-9_]` |
| `atelier_export` | Returns the model as text: the mod's format, `.bbmodel` (with or without clips), `.geo.json`, `.animation.json`, current clip. For `bedrock_animation`, `bezier_tolerance` (0.001 to 5, default 0.05) sets how Bezier curves are baked into keys: the gap allowed in degrees or pixels (a scale is judged 20 times finer); smaller means closer to the curve and more keys |
| `atelier_duplicate_model` | Creates a custom model as a copy of an existing one ("New model" wizard) |
| `atelier_history`, `atelier_restore` | Previous versions kept by the server; puts one back in place |
| `admin_history` | Admin: the server's admin history (models, `npc` looks, enemies, dungeons, loot…), by page, filtered by kind and author; `undo` of one entry with `confirm: true` (refused for an entry that cannot be undone) |
| `content_import` | Admin: without a name, lists importable packs (folders and zips of the world's exports); with a name and `confirm: true`, starts the import in the background (each change stays undoable through `admin_history`) |
| `atelier_publish` | Publishes the model or the current clip (editor packets; the game server validates, its refusal is an error) |
| `atelier_reset_default` | Reverts to the default model (deletes a published custom model) |
| `atelier_fx_state`, `atelier_fx_open` | Effects mode of the Atelier: the effect being edited in the `EFFETS.md` format, selected layer, preview time, budget, screen passes (`post`: `state` `on`, `off_option`, `shader_pack`, `failed`, distortion, glow, sources); opens an effect or creates it from a starting template (`empty`, `circle`, `burst`, `aura`, `fire`, `ice`, `lightning`, `heal`, `impact`, `projectile`, `slash`, `smoke` or a shipped effect) |
| `atelier_fx_layer`, `atelier_fx_set`, `atelier_fx_key`, `atelier_fx_choice`, `atelier_fx_json` | Layers (add, select, duplicate, delete, up, down, hide, lock), values (`p:`, `k:`, `e:` free emitter, `i:` image, `t:` path: `point`, `x`, `y`, `z`, `loops`; `r:` trail: `length`, `width_end`, `fade`; `s:` shape and model: `sides`, `tile_u`, `tile_v`, `scroll_u`, `scroll_v`, `tilt_x`, `tilt_z`, `spin_x`, `spin_y`, `spin_z`, `grow`, `count`, `spacing`, `stagger`; `z:` attack zone: `angle`, `base`, `edge`, `inner`, `segments`; `spin`: turns of the layer over its span, rotation keys set, duration stretched below 20 ticks), keys and curves, text choices (including `emitter`, `shape`, `facing`, `color_end`, `sprite`, `blend`, `random`, `path`, `path_points`, `smooth`, `closed`, `orient`, `target`, `source`, `bone`, `trail_color_end`, `form`, `model`, `array`, `texture`, `zone_form`, `spawn_fx`, `spawn_at`, `fit`, `fit_time`), the whole effect as JSON; one undo step each |
| `atelier_fx_play`, `atelier_fx_undo`, `atelier_fx_try`, `atelier_fx_publish` | Preview playback (time, loop, speed, `radius` and `range`: simulated context for linked layers), undo or redo, try in game (this client only), publishing through the screen's packets (`FxUpload`, permission checked by the server) |
| `atelier_fx_file`, `atelier_fx_stage` | Effect files in the game folder `arcadia_fx/` only (`list`, `export` of the open effect, replacing a file of the same name, `import` of a sanitized name, fully checked then opened as a draft, renamed `_2`... when taken); preview target on the ground (`target`, `x`, `z` in blocks, the caster faces +z) that target-aimed paths stretch to and range-fitted zones reach |
| `atelier_fx_preset` | Per-layer presets (`list`, `insert`, `save`, `delete`): ten shipped ones (`embers`, `heavy_smoke`, `impact_sparks`, `flames`, `magic_dust`, `frost_mist`, `shockwave`, `ground_cracks`, `falling_shards`, `soft_glow`) inserted after the selected layer, personal presets `my:<name>` (selected layer saved with its motif, 64 at most). Destructive (`save` replaces, `delete` erases) |
| `atelier_fx_bind` | Bindings of effects to game hooks (`list`, `add`, `remove`): coded effect (skill, boss, enemy...) with add or replace, entity aura or death, trap, chest, decor; anchor; table published through the effect packets (see `EFFETS.md`, Bindings). Clips play `fx:<id>[@anchor]` (`atelier_event`) |
| `atelier_action_state`, `atelier_action_open`, `atelier_action_edit`, `atelier_action_play`, `atelier_action_view`, `atelier_action_publish`, `atelier_action_try` | Action composer (Actions panel of the effects tab, FX3 and FX4, see `ACTIONS.md`): state (action in the data format, selected entry, playback, whether the preview target is touched by the selected hit, templates, `ready_attacks`, the ground warning of each hit `hit_announces` (`none`, `synced`, `stale`, the shipped warning that fits it, exact or closest), `large_view`, `skill:` and `enemy:` hooks offered; read-only); open or create from a template (`empty`, `slash`, `slam`, `beam`, `shot`) or a ready-made attack (`ground_slam`, `cone_breath`, `bolt_volley`, `line_thrust`, `bolt_rain`); edits (`add`, `select`, `remove`, `set`, `move`, `length`, `label`, `bind`, `unbind`, `announce` (creates or resyncs the ground warning of hit `index`), `announce_all`, `undo`, `redo`, numbers clamped, one undo step each); preview playback; view (large view, framing on the caster and its hits, at once for a capture); publishing as `action.<name>` (effect packets, the server decides); try in game (the draft goes to the server through `ActionTry`, checked again, played from the caster chosen by `caster`: `looked` (default: the Atelier dummy looked at within 24 blocks, else the player, arm swing only), `nearest_dummy` or a dummy UUID (refused when it is not a dummy, is dead or farther than 24 blocks); the answer says who cast: `caster` `player` or `dummy`; binds ignored) |
| `atelier_fx_restore`, `atelier_fx_delete` | Restore: drops the draft and reopens the published (else shipped) version; delete: drops the draft and removes the published effect from the server (screen packet, answer awaited). Destructive |
| `atelier_fx_motif`, `atelier_fx_preview`, `atelier_fx_capture`, `atelier_fx_filmstrip`, `atelier_fx_help` | Painted motif or image of the selected layer (`paint` opens the image editor, a built-in sprite first gets a 2 × 2 sheet; `apply` puts it back; `import` sets a base64 PNG cut in `cols` × `rows`); the effect in numbers at one or more moments (running copies, animated values, color); PNG of the preview at a tick and filmstrip of the timeline (camera, tab and playback put back); format reference built from its classes |
| `model_spawn`, `model_despawn`, `model_play` | Spawns or removes a dummy wearing a model; makes it play a state, free or not. `model_spawn` takes an optional state and an optional `kind` (`enemy`, `npc`, `familiar`, `turret`, `trap`, `chest`): every built-in model can be spawned, in peaceful difficulty too; `scale` (0.25 to 4) and `box` `[width, height]` size an enemy or character wearing a model (otherwise the content setting that carries the model, otherwise the type's size); refusals `arcadia_dungeon.model.spawn.<unknown_model\|bad_state\|bad_kind\|kind_unsupported\|cap\|no_entity\|world_refused>`. `model_play` refuses (`arcadia_dungeon.model.play.no_clip`) a state without a published clip on a custom model; playing the same state twice restarts it |
| `model_play_at` | Makes the real entity or chest the player is looking at, within 16 blocks, play a state (clip or free state; command `model playat`); without state: back to rest. Refusals `arcadia_dungeon.model.playat.none`, `arcadia_dungeon.model.play.bad` |
| `model_detach` | Admin: without `confirm: true`, only tells who wears the model (code `arcadia_dungeon.model.detach.confirm`, args: id, count, list); with it, detaches the model from every enemy and character wearing it, each with an undoable entry in the admin history. Refusals `arcadia_dungeon.model.detach.none`, `arcadia_dungeon.model.unknown` |
| `model_reset` | Deletes a published custom model, or reverts a built-in model to its default; with a state: removes one clip. Model still worn: refusal `arcadia_dungeon.model.in_use` (use `model_detach` first) |
| `content_list` | Admin: enemies and characters of the central place, with their model, scale and collision box; for an enemy, the `attacks` table (slot, attack, clip state `attack_<attack>`, fallback `attack<slot>`) |
| `content_assign` | Admin: gives an enemy or a character a model, a scale, a collision box (configurator packet); for an enemy, answers `missing_bones` (required bones the model lacks, now still empty bones) |
| `enemy_list`, `enemy_get` | Admin: generic enemies (`custom:<id>`) with source, model, attacks (slot, action, clip, hook `enemy:custom:<id>@<attack>`) and the model's published clips; whole definition |
| `enemy_create`, `enemy_edit`, `enemy_delete` | Admin + `arcadia_dungeon.enemies.edit`: creates (whole `dungeon_custom_enemy` JSON, 8192 characters at most), patches (top-level fields replaced), removes the world's version; the server's refusal comes back as an error |
| `enemy_test` | Admin + `enemies.edit`: test enemy 4 blocks in front of the player, facing them (removed by itself); call `debug_god` first |
| `dungeon_set_boss` | Admin: a dungeon's boss (`ns:id` or `custom:<id>`), for the next runs |
| `content_export` | Admin: starts a datapack export of the world's content (command `export <name> [category]`); category `models` holds published models and character looks (`dungeon_npc_look`). The export runs in the background: its outcome comes in `messages`; this command only answers by chat |
| `dungeon_lobby_create`, `dungeon_lobby_start`, `dungeon_leave` | Lobby for a dungeon with a seed, start, leave |
| `player_look_at` | Turns the local player's view to an `entity` (UUID) or a point `x`, `y`, `z` inside the dimension (client side; the server learns it with the next movement packet) |
| `world_time` | `time` (`day`, `noon`, `night`, `midnight`) or `ticks`: vanilla `time set`, operator permission judged by the game server |
| `class_choose` | Chooses the adventure class (command `class`) before `dungeon_lobby_create` |
| `dungeon_generate`, `dungeon_stop` | Admin: generates a dungeon from a seed and teleports into it; stops the player's run |
| `dungeon_teleport_room` | Debug: teleports the player into a room of their run (index, piece id, or `boss`); `safe: true` first clears the enemies and gives 10 s of invulnerability |
| `dungeon_spawn_enemy` | Debug: spawns 1 to 8 catalog enemies next to the player, tracked and removed like the run's own; no loot or quest progress while `debugLoot` is false |
| `boss_control` | Debug: replays the boss intro, forces a later phase, or kills it (victory and end of run through the normal path; **no loot or progression** while `debugLoot` is false, see below) |
| `dungeon_debug_state` | Debug: one JSON line from the server (dungeon, seed, difficulty, act, room, boss phase, living enemies) |
| `debug_god`, `debug_clear` | Debug: god mode on or off (`on`) for the run; removes the run's enemies without loot (`scope` `all` or `room`, never the boss) |

Playing a real run: `class_choose`, then `dungeon_lobby_create`, then `dungeon_lobby_start` (the `help` topic `play_a_run` says so). `dungeon_generate` only puts a bare dungeon around the player: no run, no enemies, no boss, no loot.

## Dungeon debugging

The "Debug" tools type mod commands as the player. These commands exist on the mod's server side, behind two
locks:

- the `debugCommands` option of `serverconfig/arcadia_dungeon-server.toml` (world folder), section `[debug]`,
  **false by default**;
- the `arcadia_dungeon.debug` permission (NeoForge PermissionAPI node, like `arcadia_dungeon.models.edit`: operators
  by default, adjustable with LuckPerms or FTB Ranks).

Without either one, the `debug` branch does not exist for the player (no input, no completion) and nothing else
changes: the game server answers "unknown command" and the MCP tool returns an error that says what to enable. The
tool always sends its command and the server judges option and permission on every call, so a setting changed during
the session applies to the assistant at once, without reconnecting. Typed input and completion follow within a
second: when `debugCommands` or one of the mod's permissions changes, the server resends the command tree to the
player by itself (network protocol version 29). Reconnecting is no longer needed.

| Command | Effect |
| --- | --- |
| `/arcadia_dungeon debug tp room <index\|id\|boss>` | Teleports the caller into a room of their run: layout index (0 is the start), piece id (first one in the layout), or `boss` |
| `/arcadia_dungeon debug spawn <enemy> [count]` | 1 to 8 catalog enemies (`dungeon_enemy`) next to the caller; counted in the run's cap, removed when it ends; no loot or quest progress when `debugLoot` is false |
| `/arcadia_dungeon debug spawn custom <id> [count]` | same for a generic enemy (`dungeon_custom_enemy`, key `custom:<id>`) |
| `/arcadia_dungeon debug boss intro` | Replays the intro of the boss in place |
| `/arcadia_dungeon debug boss phase <n>` | Forces phase `n` (1 to 3) if it is ahead of the boss and the boss has that many; phase 2 goes through the run's own path (reinforcements, effects, HUD) |
| `/arcadia_dungeon debug boss kill` | Kills the boss in place: victory and end of run through the normal path; when `debugLoot` is false the run is marked forced: no boss loot, experience, record or quest |
| `/arcadia_dungeon debug state` | One JSON line: `dungeon`, `seed`, `difficulty`, `act`, `room`, `room_id`, `rooms`, `rooms_cleared`, `boss_room`, `boss_phase`, `boss_phases`, `enemies` |
| `/arcadia_dungeon debug god on|off` | God mode for the caller during the run: incoming damage cancelled (except the void) without making the player invulnerable, so enemies and the boss keep attacking; survives a respawn; lifted by hand, when the player leaves the run, when the run ends, on disconnection (before the player is saved) and on server stop; marks the run as forced |
| `/arcadia_dungeon debug clear [all|room]` | Removes the run's enemies without loot, reinforcements included, never the boss; `room` limits it to the room where the caller stands; marks the run as forced |
| `/arcadia_dungeon debug tp room <room> safe` | Same as `tp room`, after a `clear all` and with 10 seconds of invulnerability, to arrive in a room full of reinforcements alive |

Each command only acts on the caller's current run, and only while they are inside it; outside a dungeon it refuses.
It never touches other players' runs, except the caller's own party. Arguments are validated and bounded, ids are
suggested. Every use, refusals included, is written to the server log:
`debug_command player=<name> uuid=<uuid> command="…" <result>`.

The current act needs no command: the server sends it with the run state (HUD packet, network protocol version 26)
and `game_state` reports it as `dungeon_run.act`.

**Real loot: option `debugLoot`.** Same `[debug]` section, **false by default**: an enemy spawned by `debug spawn`
drops nothing and counts for no quest, a run ended by `debug boss kill` gives no boss loot, experience, record or
quest. Setting it to `true` makes loot real (to try loot tables); the server log notes `loot=` on every use.

**Production servers: keep `debugCommands` at `false`.** When on, these commands let anyone with the permission skip
rooms and kill the boss (and, with `debugLoot`, collect loot, experience and quest progress without playing), and fill
a run with enemies up to the cap. They are meant for a development world or a test server; on a public server, grant the
permission to nobody and leave the option off.

## Security model

- **Off by default**, enabled by the player only; a badge is visible while it listens.
- **Loopback only**: listens on `127.0.0.1`, never on a network address. Requests whose `Host` header is not local
  are refused (403), which defeats DNS rebinding.
- **Token required**: `Authorization: Bearer <token>`, 256 random bits, compared in constant time; missing or wrong:
  401. Authentication failures have their own limit (burst of 10, then 2 per second, 429 beyond): a client without
  the token does not eat the real client's rate. The token stays in its file across activations (owner-readable only where the system allows it); the
  "Regenerate the MCP token" button replaces it and cuts the old one off. A damaged token file (BOM, non-ASCII
  byte) is replaced by a fresh token instead of preventing the start.
- **Bounded reading time**: a connection that starts a request then goes silent (incomplete headers, announced body
  never sent) is cut after 5 s; it cannot hold the server's threads and starve the assistant. Tool execution is not
  concerned (`McpSlowClientTest`).
- **No web page**: any request with an `Origin` header that is not this machine is refused (403), even with the right
  token; no CORS header is ever sent.
- **Bounded requests**: JSON POST on `/mcp` only (GET and DELETE: 405), body of at most 256 KiB (413), 30 requests
  per second after a burst of 60 (429), counted only once the token is checked, at most 32 pending actions. A connection that takes more
  than 5 s to send its headers, or its body, is cut: silent connections do not hold the server's threads.
- **Closed tool list**: no free-form command, no code execution, no file path as an argument. A few Atelier tools write under `config/arcadia_dungeon/atelier/` (listed under "Protocol"), nothing elsewhere. Mod commands are built by the code
  from pattern-validated arguments; the game server checks the player's permissions as for a typed command. The admin
  right is judged by the game server alone (permission nodes, LuckPerms included), never by the operator level seen
  from the client; its refusal comes back as a tool error.
- **One call at a time where it matters**: tools that type a command (waiting for their result), those that open the
  Atelier and the three capture tools are serialized: two concurrent calls no longer mix answers or camera settings.
- **Game thread never blocked**: requests wait in a queue drained each client tick, 4 ms per tick at most; a call not
  served within 10 s fails. Nothing runs on the game server thread.

What the token protects: anyone who can read the game's config folder can drive the client, and the file stays
there between sessions. The server does not defend against a malicious program already running under the same user
account. When in doubt, regenerate the token.

## Protocol

MCP "Streamable HTTP", stateless, no streaming: each POST gets a JSON response. Served revisions: `2026-07-28` (no
handshake: version in the `MCP-Protocol-Version` header and in `params._meta`, `server/discover`) and `2025-11-25`,
`2025-06-18`, `2025-03-26` (`initialize`, then `tools/list` and `tools/call`). Tools only.

Import and export of models and animations go through no file: imported content travels in the call (at most 250,000 characters, the request body
being capped at 256 KiB; beyond that, in chunks kept in memory up to 4 MiB, two uploads open at most, forgotten after
10 idle minutes), is read by the strict readers of `core` and validated like a hand-made model; exported
content comes back in the answer (refused above 1.5 million characters). The only disk writes are the editor's own, all under `config/arcadia_dungeon/atelier/`, at a fixed or pattern-validated name (never a path chosen by the caller, no read or write anywhere else): `atelier_png` `export` writes `export/<model>.png` on every call; `atelier_palette` `save` writes `palettes/<name>.hex` (`load` reads it back); `atelier_pose_library` keeps poses in `poses/<model>/`; `atelier_ik` `declare` writes `rig/<model>.json`; `atelier_layout` `save` writes `prefs.json`. On top of these come the drafts the editor keeps on its own while a model is being worked on, by hand or through a tool: `drafts/<model>.*` and `anim/<model>/<state>.json`. The three capture tools render nothing off
screen: they set the camera or the playhead, let the game draw two frames, crop the 3D view out of the window
capture, then put camera, selection, tab and playback back.

## Checking

```bash
./gradlew :core:test --offline --tests '*Mcp*'                # protocol, guards, stable token, annotations
./gradlew :neoforge:runGameTestServer --offline -Pgametests=debug # debug commands: locks, rooms, enemies, boss, state
./gradlew :neoforge:runSelfTest --offline -Pselftest=mcp      # real client: every tool is called at least once
python tools/mcp/mcp_probe.py --token-file run/config/arcadia_dungeon/mcp-token.txt   # stand-alone MCP client
```

The `mcp` self-test calls the 105 tools through its own HTTP client, checks the result in the game, then compares
what it called with `tools/list`: a tool added without a step that exercises it fails the scenario
(`run/selftest/mcp-coverage.txt` maps tool to step). `tools/mcp/mcp_probe.py` (Python, standard library only) speaks
the protocol like any MCP client, shares nothing with the mod and only calls reading tools (it also checks the
exact tool count, a forged Host, an oversized body 413 and a burst of authentication failures 429); the self-test runs it
against its server (`run/selftest/mcp-probe.log`). The self-test also observes in game: renaming a published state
then publishing (the old clip is served until the publication, then removed), another player's chat kept out (only
the system message reaches `messages`), and the cadence of a clip's flashes and shakes played by two dummies.

**Dedicated server trial.** `python tools/mcp/dedicated_trial.py` proves MCP does not depend on the integrated
server: it prepares `run/mcp-dedicated` (loopback, port 25599, offline, RCON with a random password,
`debugCommands = true`; it reuses `run/server/eula.txt` only if the licence is already accepted there), makes the
self-test player the only operator (offline UUID in `ops.json`), starts `:neoforge:runMcpServer`, then
`runSelfTest -Pselftest=mcp_dedicated -PmcpServer=127.0.0.1:25599`: the client joins, checks no integrated server
runs, enables MCP, runs `mcp_probe.py`, plays a run with the debug tools and reads `admin_history`; the server is
stopped through RCON and `ops.json` emptied. Logs in `_temp/mcp-dedicated-*.log`.

## Limits

- **No file of your choosing.** No tool reads or writes a path given by the caller; the editor's writes stay under `config/arcadia_dungeon/atelier/` (`export/<model>.png`, `palettes/`, `poses/`, `rig/`, `prefs.json`, and the editor's drafts `drafts/`, `anim/`). Import and export go through the calls: 250,000 characters in one call, 4 MiB in chunks
  (`atelier_import_chunk`), the editor's own import folder cap. Chunked uploads live in the client's memory: a
  restart loses them.
- **Captures** show the editor's 3D view as drawn (grid included), at window size, and need the Atelier to be the
  open screen. The filmstrip poses the clip being edited, not the entity in game: sounds, effects and shakes do not
  show (the self-test counts them in game).
- **Dummy.** At most four dummies per player (refusal `cap`). A kind other than the model's own only works where
  the entity can wear another model (enemy, character). `model_play_at` aims at what the player looks at: the
  assistant does not turn the player's camera.
- **Administration.** `admin_history` and `content_import` go through the hub's packets: an import runs in the
  background and reports its end only in the history. `content_assign` sets model, scale and box; other enemy fields
  and dungeons stay in the hub. The server rate-limits these actions: a call made too soon is refused and can be
  retried.
- **Animation.** Inverse kinematics only handles chains of one or two bones, solved at the playhead; baking from
  code only works for a state that has a coded animation. `atelier_keys` copies and pastes in the edited layer; move
  and delete act on every layer, like the editor.
- **Dungeon debugging.** Boss phases do not go back. Without `debugLoot`, a run ended by `boss kill` gives nothing,
  to the rest of the party either.
- **Waiting.** A tool that goes through the game server waits for its answer 1.5 s (command), 4 s (admin history),
  15 s (publication) or 8 s (restoration); without one it returns an error and cannot tell whether the action
  happened: read `game_state`. A command with neither a structured result nor a failure message is taken as accepted
  (`structured: false`).
- **Guard notices.** The server sends only one every two seconds per player: a second ignored packet in between
  gets no notice and the tool then waits for its timeout. Client and server speak the same network protocol
  (current version: 30); the client refuses any server on another version, so structured results and notices are
  always present.
- **Dedicated server.** The MCP server only exists in the client: a dedicated server opens no port. The automatic
  trial needs a licence already accepted in `run/server/eula.txt`.
- **Language.** Some server-side error messages (administration, archive) and tool messages stay in French whatever
  the client language.
