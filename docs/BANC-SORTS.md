# Banc d'essai de sorts

Série de sorts d'essai à trier (dix sorts revus en grand spectacle, cinq grands sorts) : chacun mêle un élément magique (portail, faille, cercle de cristal, énergie
arcane) qui fait apparaître ou alimente un élément mécanique concret (chaînes, pistons, engrenages, mâchoire,
boulons, grappin, vapeur, arcs électriques). Aucun lien avec les classes ni les parties : réservé aux opérateurs.

## Utilisation

```text
/arcadia_dungeon spelltest            liste cliquable (survol : description)
/arcadia_dungeon spelltest <sort>     lance le sort sur la créature visée (32 blocs)
/arcadia_dungeon spelltest dummy      pose un mannequin d'entraînement (husk immobile, sans attaque, 200 PV)
/arcadia_dungeon spelltest clear      retire les mannequins du niveau
```

Permission 2 (opérateurs). Les sorts de zone partent du point visé s'il n'y a pas de créature ; les sorts marqués
« cible » exigent une créature. Les mannequins sont des husks : mode de difficulté autre que paisible.

## Mise en scène commune

Chaque sort suit le même déroulé (`client/fxlab/LabCharge`, `LabStage`), en plus de sa part propre :

- **Charge** (12 à 36 ticks, `LabSpell.charge`) : cercles en maillage qui se tracent, traits qui convergent vers un
  cœur qui grossit, runes qui montent, blocs du terrain qui se soulèvent, écran qui s'assombrit (voile et vignette
  dessinés sous la lumière des sorts), sifflement qui monte et deux battements sourds ; grands sorts : cercle dans
  le ciel relié au cœur par un faisceau, bandes de cinéma.
- **Relâche** : flash coloré, secousse, coup de FOV, onde de distorsion, ralenti et image d'impact pour les grands
  sorts ; mur d'onde de choc cylindrique, anneau au sol, colonne de lumière, rayons, blocs du terrain projetés.
- **Trace** : fissures et rayons lumineux qui restent au sol 60 ticks après l'effet puis s'effacent.

Matière : géométrie additive en maillage (`client/fx/mesh/FxMesh`, partagée avec les pièges : anneaux épais en croix, murs d'onde, gyroscopes, colonnes,
pointes, traits) dans le lot du moteur `client.fx` (`FxDraw.quad`, tranche de la case `HALO` de l'atlas généré par
`tools/fx/generate_fx_atlas.py`) ; chaînes et engrenages en maillage (`FxSolids.link`, `FxSolids.gear`) ; vrais
blocs du terrain (`FxTerrain` : état du bloc lu chez le client et dessiné soulevé, en orbite ou projeté, creux
sombre à sa place). Le monde n'est jamais modifié : rien à restaurer, rien qui fuit.

Option client `spellCinematics` (0 à 1, onglet Options du hub « Mise en scène des sorts ») : pondère voile, bandes,
flash, secousse, ralenti et FOV ; à 0, plus rien. `reducedFlashes` et `shakeIntensity` s'appliquent en plus.

## Sorts

Temps : charge, puis coup compté depuis la relâche.

| id | Nom | Magie | Mécanique | Effet serveur |
|---|---|---|---|---|
| `chain_portal` | Chaînes du portail | cercle arcanique, quatre portails | chaînes de fer qui jaillissent, s'enroulent, se tendent ; menottes | 2 dégâts, immobilise jusqu'à 70 ticks (cible) |
| `spring_jaw` | Mâchoire à ressort | cercle de cristal violet, éclair au claquement | piège de fer à ressorts qui claque | 6 dégâts, immobilise jusqu'à 44 ticks (cible) |
| `grapple` | Grappin arcanique | portail à la main, traînée | crochet à trois griffes au bout d'une chaîne | ramène la cible, 1 dégât (cible) |
| `piston_rift` | Faille à pistons | faille lumineuse, cercles par piston | six pistons qui jaillissent en séquence, vapeur | projette en l'air, 4 dégâts, une fois par créature |
| `punch_ring` | Couronne de poinçons | cercle autour du lanceur, onde | dix pieux de fer chauffés au rouge | repousse, 4 dégâts |
| `gear_grinder` | Broyeur d'engrenages | cercle, cristaux aux moyeux | trois engrenages de cuivre qui s'engrènent, étincelles | 1 dégât / 10 ticks et ralentissement, rayon 3 |
| `bolt_rain` | Pluie de boulons | faille dans le ciel | 24 boulons chauffés au rouge qui se plantent | 1,5 dégât / 5 ticks, rayon 3 |
| `shock_anvil` | Enclume de choc | portail au-dessus de la cible | enclume, onde de poussière, débris, fissures rougeoyantes | 8 (centre) ou 5 dégâts, repousse, rayon 3 |
| `tesla_chain` | Arc en chaîne | cristal à la main, cercles | paratonnerres qui jaillissent, bagues de laiton chauffées | 4 dégâts par bond, 4 bonds au plus à 6 blocs (cible) |
| `steam_geyser` | Geyser de vapeur | sceau fissuré | tuyère de cuivre rivetée, jet de vapeur, rivets projetés | projette en l'air, 3 dégâts, rayon 1,8 |
| `chain_gate` | Porte des chaînes | portail au sol, cercles géants, cercle dans le ciel | douze chaînes en maillage qui montent en arche et se referment, blocs du sol en lévitation | 4 dégâts et immobilise 50 ticks, rayon 6 |
| `engine_heart` | Cœur de machine | sphère arcanique, éclairs, gyroscope | trois engrenages qui s'emballent, blocs du terrain aspirés en orbite puis projetés | aspire (rayon 9) puis 10 (centre) ou 6 dégâts, repousse, rayon 6 |
| `gear_arch` | Arche d'engrenages | neuf cercles d'ingénieur dans le ciel | neuf engrenages géants en arche, 40 pieux chauffés à blanc qui se plantent | 1,5 dégât / 6 ticks et ralentissement, rayon 5 |
| `crystal_spire` | Flèche de cristal | cercle, cœur, rayons et éclairs | tourelle d'améthyste cerclée de bagues de cuivre qui sort du sol et y rentre | 8 tirs de 3 dégâts sur les créatures à 10 blocs |
| `sky_hammer` | Marteau-pilon céleste | cercle dans le ciel, colonne de lumière | tête de piston géante sur tige rivetée, impact qui projette le terrain | 12 (centre) ou 7 dégâts, projette, rayon 6 |

Réglages : `fxlab/LabSpell`. Sons : vanilla et `sounds/sfx` du mod, aucun ajouté. Budget : au plus ~2 000 quads
additifs et ~200 blocs dessinés par grand sort à pleine qualité, réduits avec la distance (`fx.lod`) ; aucune
entité ni bloc posé, tout est dessiné chez le client.

## Code

- Serveur : `fxlab/` (`LabSpell` temps et identifiants, `SpellLab` coups programmés, immobilisations et mannequins,
  `SpellLabCommand`). Effets visuels envoyés par le paquet `skill_fx` existant (`arcadia_dungeon:lab_<id>`) aux
  joueurs à 64 blocs : protocole inchangé.
- Serveur des grands sorts : `fxlab/SpellLabGrand` ; la flèche de cristal envoie un effet par tir (phase = tir).
- Client : `client/fxlab/` (`LabClient` enregistrement et suivi, `LabFx` déroulé charge/relâche/trace,
  `LabCharge` part commune, `LabStage` mise en scène ; dans `client/fx/mesh` (partagé avec les pièges,
  docs/PIEGES.md) : `FxMesh` maillages lumineux, `FxTerrain` blocs du terrain, `FxSolids` géométrie pleine (modèles
  de blocs vanilla, pavés texturés, maillons et engrenages), `FxEmit` étincelles, vapeur, éclats ; `LabBindFx`, `LabStrikeFx`, `LabFieldFx`, `LabGrandFx`, `LabGrandFx2`).
  Part lumineuse par le moteur `client.fx` ; `FxDraw.quad` (quad libre) ajouté au moteur pour les maillages.
- Tests : GameTests `SpellLabGameTests` et `SpellLabGrandGameTests` (zones, immobilisation, aspiration, tirs,
  terrain intact, plus rien en attente après les sorts), captures
  `./gradlew :neoforge:runSelfTest --offline -Pselftest=spells` : quatre par sort (charge, pic, suite, trace),
  `run/selftest/selftest-shots/spells-*-sort-<nom>-<n>-<moment>.png`.

## Après le tri

- Supprimer un sort : sa valeur de `LabSpell`, son `case` dans `SpellLab.cast` (ou `SpellLabGrand.cast`), sa classe interne côté client, ses
  deux clés de traduction (`arcadia_dungeon.spelltest.<id>.name/.desc`) et sa ligne du scénario.
- Promouvoir un sort : réécrire l'effet serveur comme effet de compétence (`core.clazz.SkillEffect`, données de
  classe) et déplacer son dessin dans `client.fx` ; la géométrie de `client/fx/mesh` y est déjà.
- Retirer le banc : paquets `fxlab` et `client/fxlab`, les deux lignes d'enregistrement (`ArcadiaDungeon`,
  `ArcadiaDungeonClient`), les clés `arcadia_dungeon.spelltest.*`, le scénario `spells`, `SpellLabGameTests` et
  `SpellLabGrandGameTests` ; l'option `spellCinematics` (`FxConfig`, `OptionsPage`, clés
  `arcadia_dungeon.options.spell_cinematics*`) et `FxDraw.quad` peuvent rester ou partir avec lui ; `client/fx/mesh` reste (les pièges en dépendent).
