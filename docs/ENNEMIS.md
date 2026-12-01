# Ennemis et boss du sanctuaire

Ennemis propres au mod, utilisés par le donjon `arcadia_dungeon:sanctum` (vagues des salles, marqueurs `mob_spawn` et
`wave_trigger` du kit, boss). Le donjon `test` garde ses mobs vanilla. Les ennemis du donjon des Cimes (écuyer,
porte-pavois, piquier, molosse, golem, capitaine à la bannière, champion en trois phases) suivent les mêmes règles et
sont décrits dans [CIMES.md](CIMES.md).

![Anticipation : alertes au sol des quatre rôles](images/enemies/ennemis-anticipation.png)

## Rôles

| Entité | Rôle | Attaques (anticipation → coup) |
|---|---|---|
| `sanctum_soldier` Soldat d'airain | mêlée | `strike` : bande courte devant lui ; `sweep` (après deux estocs) : disque autour de lui ; `combo` : trois coups, chacun annoncé par sa bande 7 ticks avant, le dernier plus large et plus lourd ; `bash` (cible à 3,5-7 blocs) : ligne tracée, charge au bouclier ; `parry` (juste après avoir été frappé) : garde qui ne garde que 20 % des coups de face, puis riposte annoncée (× 1,5 si une parade a réussi) |
| `sanctum_marksman` Arbalétrier à ressort | tireur, garde ~9 blocs | `shot` : ligne de visée figée sur la position de la cible, puis carreau sur cette ligne ; `fan` (en alternance avec le tir) : trois lignes ouvertes sur 30°, puis trois carreaux ; `retreat` (cible à moins de 4 blocs) : piège à ressort annoncé sous lui, bond en arrière, le piège claque 16 ticks après |
| `sanctum_arcanist` Arcaniste | lanceur, soutien | `glyph` : cercle sous la cible qui éclate 8 ticks après le geste ; `mend` : soigne un allié blessé (< 70 %) et lui donne une garde ; `seeker` (glyphe en recharge) : ligne violette, puis orbe lent qui s'infléchit vers la cible (angle borné, on le sème) ; `blink` (cible à moins de 3,5 blocs) : décharge annoncée sous lui et marque d'arrivée à 6 blocs, puis il disparaît |
| `sanctum_colossus` Colosse à vapeur | lent, charge | `charge` : ligne tracée, course droite, sonné s'il heurte un mur ; `wave` (charge en recharge) : cinq cercles en file qui éclatent l'un après l'autre (3 ticks d'écart) ; `stomp` : disque autour de lui ; `grab` (coup au sol en recharge) : bande courte, la cible est saisie, tenue 12 ticks puis projetée |
| `sanctum_regent` Gardien des rouages | boss | voir plus bas |

Règles communes :

- Trois temps : anticipation (la zone est annoncée au sol, la pose monte, les lueurs s'intensifient et tremblent à la
  fin), coup (3 ticks), reprise (l'ennemi est ouvert). Cible et point visé sont figés au début : sortir de la zone suffit
  à esquiver.
- Le serveur décide de tout. L'état visible passe par des données d'entité (attaque en cours, instant de départ,
  durées) et par deux entités sans sauvegarde : `hazard` (zone annoncée, disque ou bande) et `bolt` (trait). Aucun
  message réseau ajouté, protocole inchangé.
- Ne frappent que les joueurs que le combat autorise (ceux de leur partie), ni créatifs ni spectateurs.
- IA en goals : approcher ou garder sa distance, regarder, choisir une attaque prête (distance, ligne de vue, coup
  reçu, recharges, alternance), rester planté pendant l'attaque. Aucun coup sans alerte : chaque coup d'un
  enchaînement, chaque cercle d'une onde, le piège et l'atterrissage ont la leur.
- Animations par geste (`EnemyPoses`) lues des mêmes données d'entité : anticipation, coup, reprise, et pour les
  gestes à plusieurs temps (enchaînement, saisie, bond) une chronologie dérivée des constantes de l'entité.
- Sons vanilla choisis par rôle (métal, ressorts, améthyste, vapeur, cloches).

## Boss : Gardien des rouages

![Boss au repos](images/enemies/boss-repos.png)

| Attaque | Quand | Lecture |
|---|---|---|
| `slam` fracas | cible à 4,5 blocs | les deux bras levés, cercle de braises autour de lui |
| `charge` | cible à plus de 6 blocs, en vue | ligne tracée, course, sonné contre un mur |
| `volley` salve | en vue | 5 lignes de visée en éventail (7 en phase 2), puis autant de braises |
| `summon` appel | renforts < 3 | cercles de cuivre au sol, d'où sortent 2 soldats (et un arcaniste en phase 2) |
| `cross` croix des rouages | phase 2, cible à 7 blocs | quatre bandes de braises en croix, puis quatre en diagonale 14 ticks plus tard |
| `leap` bond | phase 2, cible à plus de 6 blocs, en vue | cercle de braises sous la cible, saut en cloche de 14 ticks, frappe à l'atterrissage |

Charge et salve alternent. Phase 2 au seuil du donjon (`phase_two.health_threshold`) en partie, à mi-vie hors partie :
onde de choc, plastrons ouverts sur le cœur, lueur rouge, et l'arène change : toutes les 5 s (`eruption`), une zone de
braises annoncée sous chaque joueur de l'arène et en 4 points au hasard, qui brûle 4 s (dégâts toutes les 10 ticks).
Un anneau de braises suit aussi chaque fracas. Barre de boss, intro caméra et grâce d'intro : celles du combat existant
(`CombatTracker`), qui donne aussi au boss l'étendue de sa salle.

![Phase 2 : arène embrasée](images/enemies/boss-phase2.png)

Renforts appelés en partie : suivis par le combat comme ceux de la phase 2 (`CombatTracker.summon`), retirés en fin de
partie ; hors partie, plafonnés à 5 ennemis autour de lui. Retiré sans mourir, le boss revient (règle du combat) ; trop
souvent, la partie s'arrête sans victoire.

## Données

`data/<ns>/dungeon_enemy/<entité>.json` (`schema_version` 1), identifiant du fichier = celui de l'entité, remplaçable
par datapack. Vie, dégâts, armure, vitesse, résistance au recul, portée de suivi, et par attaque : `windup_ticks`,
`recover_ticks`, `cooldown_ticks`, `range`, `radius`, `damage` (multiplicateur des dégâts d'attaque ; pour `mend`,
fraction de la vie soignée). Facultatifs : `xp` (orbes lâchés à la mort sous les coups d'un joueur, 0 à 1 000, 0 par défaut), `loot_chance`
(chance qu'un ennemi vaincu en partie fasse tirer son butin, 0 à 1, 1 par défaut) et, par attaque, `enabled` (faux :
l'IA ne la lance jamais). Bornes vérifiées (`core.enemy.EnemyParser`) ; minimums de sécurité : anticipation d'au moins
6 ticks (aucun coup sans alerte lisible), reprise d'au moins 26 ticks pour `combo`, 14 pour `wave` et `grab`, 16 pour
`leap` et `cross`, et aux Cimes 14 pour `barrage`, 12 pour `backstep`, 10 pour `pounce` et `shockwave` (leur suite
tombe pendant la reprise). Sans fichier valide, les valeurs de la classe Java
s'appliquent. Les vagues multiplient ensuite vie et dégâts ; le donjon fixe vie, dégâts et taille du boss, et sa
difficulté (`difficulty`) multiplie vie et dégâts de tous.

Réglables en jeu par les opérateurs (menu d'administration, section Ennemis, voir
[ADMINISTRATION.md](ADMINISTRATION.md)) : réglages gardés avec le monde, prioritaires sur le datapack. Les ennemis
d'une partie lisent les réglages figés au début de son combat (`EnemyBook`) : un réglage vaut pour les parties
suivantes. Les vagues multiplient ensuite vie et dégâts ; le donjon fixe vie, dégâts et taille du boss.

## Modèles et rendu

`tools/models/generate_enemy_models.py` produit pour chaque ennemi la texture 128 × 128, la source Blockbench
(`art/blockbench/sanctum_*.bbmodel`) et la géométrie Java (`client.entity.enemy.*Geometry`, fichiers générés). Os
communs lus par `EnemyPoses` (animations en code : marche, respiration, anticipation, coup, reprise, effondrement) ;
os lumineux dessinés dans une passe émissive. Effets (`client.fx.EnemyFx`, `HazardFx`) : alertes au sol, éclats,
braises, traits, morts, aura du boss en phase 2, avec le moteur `client.fx`.

## Preuves

- GameTests `EnemyGameTests` (apparition et données, alerte avant le coup, coup devant et pas derrière, esquive du
  glyphe, soin, carreau, charge et coup au sol, salve, appel, phase 2 et arène, fin des zones) et `EnemyRunGameTests`
  (le sanctum fait apparaître les ennemis du mod, mobs retirés sans bloquer, régent en phase 2, victoire à sa mort,
  régent retiré sans victoire).
- GameTests `EnemyPatternGameTests` : déclenchement par l'IA, alerte avant tout dégât, coup, recharge pour chaque
  geste ajouté. Espace `arcadia_dungeon_enemies` avec les deux autres classes : `-Pgametests=enemies`.
- Auto-test client `-Pselftest=enemies` : 10 captures (repos, anticipation, coup, mort, boss au repos, fracas, charge,
  salve, appel, phase 2 de nuit) ; `-Pselftest=enemymoves` : 22 captures, anticipation et coup de chaque geste ajouté.
