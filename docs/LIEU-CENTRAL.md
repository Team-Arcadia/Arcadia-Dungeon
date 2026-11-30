# Lieu central

Ajouté le 29/11/2026. Un hub en jeu : une salle générée par script, trois personnages du mod qui ouvrent les écrans, un marchand qui achète et vend des pièces contre des rouages gagnés en donjon. La touche `J` reste utilisable partout.

![Le lieu central vu de l'entrée](images/sanctuary/hall-entree.png)

Avant l'habillage v2 (30/11/2026) : [entrée](images/sanctuary/lieu-entree.png), [vue haute](images/sanctuary/lieu-vue.png) ; après : [vue haute](images/sanctuary/hall-vue.png), [diagonale](images/sanctuary/hall-diagonale.png).

## Règles

- **Reconstruction** (opérateurs) : `/arcadia_dungeon sanctuary rebuild` repose le lieu déjà posé à sa place (même dimension, même origine, même arrivée) avec la structure actuelle : blocs remplacés, personnages retirés puis reposés, jamais en double (ceux d'un tronçon non chargé se retirent seuls au chargement, leur pose étant périmée). Un lieu posé par une version plus ancienne des blocs (`SanctuaryService.HALL_VERSION`, gardée dans `SanctuaryStore`) est signalé dans le journal au démarrage du serveur et aux opérateurs qui font `sanctuary go`. Sans reconstruction, un ancien lieu garde ses blocs et reçoit déjà les effets ; seul l'astrolabe en maillage n'est pas dessiné (l'ancien anneau de blocs le traverserait).
- **Pose** (opérateurs) : `/arcadia_dungeon sanctuary place` pose la salle autour de l'opérateur (il se retrouve à l'arrivée, le sol de la salle remplace le bloc sous ses pieds) ; `/arcadia_dungeon sanctuary place dungeon` la pose dans la dimension des donjons, à sa place réservée (0, 64, -4096), loin des instances. Un seul lieu par monde : le poser ailleurs retire les personnages de l'ancien (les blocs restent).
- **Aller au lieu** (tous) : `/arcadia_dungeon sanctuary go`, refusé en partie. Vers la dimension des donjons, le point de départ est mémorisé : `/arcadia_dungeon leave` y ramène.
- **Personnages** (entités `arcadia_dungeon:dungeon_master`, `class_master`, `merchant`) : immobiles, invulnérables (sauf `/kill`), ni poussés ni emmenés par un portail, gardés avec le monde. Ils suivent du regard les joueurs proches. Clic droit (au plus tous les 10 ticks, refusé en partie) : leur dialogue ([DIALOGUES.md](DIALOGUES.md)), dont les choix ouvrent l'écran du rôle ; directement l'écran en se baissant, ou pour un habitué qui a choisi « aller droit au but » :
  - maître des donjons : hub sur l'onglet **Donjons** (lobbies, lancement) ;
  - maître des classes : hub sur l'onglet **Classes** (Talents juste à côté) ;
  - marchand : écran du **marchand**.
  Le personnage salue (animation) et un effet `arcadia_dungeon:npc_greet` part aux joueurs proches.
- **Retour** : qui lance une partie depuis la salle y revient à la fin, à l'arrivée, quelle que soit l'issue (la position enregistrée par l'isolation d'inventaire est remplacée par l'arrivée, `SanctuaryStore.redirect`). Ailleurs, rien ne change.
- **Rouages** (monnaie de donjon, `WalletStore`, données du monde, à part de l'inventaire) : gagnés à la fin d'une partie par chaque joueur présent : par salle nettoyée, plus un bonus de victoire ; à la défaite, une part ; rien à l'abandon. Plafond 1 000 000.
- **Marchand** (serveur seul juge) : il faut être à 8 blocs au plus d'un marchand et hors partie.
  - Achat : la vitrine montre la pièce exacte que l'achat donne, tirée comme le butin d'une graine propre au joueur et à son nombre d'achats (`core.economy.Shop`) ; après un achat, la vitrine change. Refusé si la vitrine vue est périmée, si les rouages manquent, si le sac est plein, ou pour une arme de classe sans classe choisie. Niveau d'objet : niveau de la classe choisie + bonus de l'offre.
  - Vente : prix de rachat selon la rareté et le niveau d'objet, toujours sous le prix d'achat ; une pièce portée ne se vend pas.

## Données

`data/<ns>/dungeon_economy/default.json` :

```json
{ "schema_version": 1,
  "earn": { "room": 6, "victory": 40, "defeat_share": 0.5 },
  "sell": { "per_level": 1, "rarity": { "common": 3, "uncommon": 8, "rare": 20, "epic": 50, "legendary": 120 } },
  "shop": [ { "gear": "arcadia_dungeon:copper_coat", "rarity": "uncommon", "item_level_bonus": 0, "price": 40 } ] }
```

12 offres au plus ; une offre dont la pièce est inconnue est écartée de la vitrine. Au chargement, une offre dont la pièce revendue au niveau d'objet 20 rapporterait autant ou plus que son prix est signalée dans le journal (`Economy.moneyLoops`, boucle d'argent).

`data/<ns>/dungeon_sanctuary/hall.json` (écrit par le script) : structure, taille, arrivée, place et orientation de chaque personnage. Structure `data/arcadia_dungeon/structure/sanctuary/hall.nbt`.

## Génération

`python tools/sanctuary/generate_sanctuary.py` (même méthode et mêmes contrôles que le kit sanctum) : salle octogonale de 33 × 18 × 33, DA « Magie et mécanique » (pierre sombre polie, cuivre ciré, vitraux bleutés, lanternes, astrolabe de cuivre suspendu sous un oculus de verre, bassin de lumière), trois alcôves (porte de cristal du maître des donjons, autels aux couleurs des classes, comptoir du marchand), entrée au sud. Contrôles : traversée depuis l'arrivée, chaque personnage à portée d'une case accessible et sa place libre, lumière au moins 8 partout où l'on se tient, supports, aucun conteneur, sortie déterministe.

Version 2 des blocs (habillage) : colonnes à base à gradins et chapiteau de cuivre en encorbellement, nervures de cuivre au plafond, rose des vents à huit branches et couronne dentée au sol, pilastres de cuivre aux angles des pans droits (grilles d'aération, ampoules), arc de cuivre au-dessus de chaque alcôve, arche de l'entrée ; sur les quatre pans diagonaux, un panneau de machinerie (fonds sombres cerclés de cuivre derrière les engrenages, moyeu de lumière), deux vitraux rétroéclairés, deux conduites de vapeur (tiges de cuivre sur une bouche au sol) ; stands : tables de cartes et projecteurs du maître des donjons, quatre vitraux et quatre socles de cuivre allumés aux couleurs des classes chez le maître des classes, comptoir du marchand inchangé. Rien sous 6 blocs au centre : la vue de l'entrée vers les alcôves passe sous l'astrolabe. Contrôles du kit déplacés dans `tools/sanctuary/hall_checks.py`.

Personnages : `python tools/models/generate_npc_models.py` (même format que les ennemis) : textures 128 × 128, sources Blockbench `art/blockbench/dungeon_master.bbmodel`, `class_master.bbmodel`, `merchant.bbmodel`, géométries `client.entity.npc.*Geometry`. Animations en code (`client.entity.npc.NpcModel`) : respiration, tête qui suit, astrolabe qui tourne, sceaux des trois classes en orbite, lanterne et balance qui se balancent, salut au clic.

![Maître des donjons](images/sanctuary/lieu-maitre-donjons.png) ![Marchand](images/sanctuary/lieu-boutique-offre.png)

## Habillage côté client (`client.sanctuary`)

Le client retrouve le lieu sans message réseau : les trois personnages sont à des places fixes de la salle générée, on en déduit l'origine (`HallFrame`, recherche une fois par seconde, seulement si les trois places concordent). Puis :

- **Géométrie en cache** (`HallSolids`, `client.fx.mesh.FxBaked`) : chaque forme est construite une fois dans un tampon de sommets statique de la carte graphique (textures de blocs vanilla, ombrage cuit), puis posée à chaque image par une seule matrice. Trois engrenages de laiton et de cuivre qui s'engrènent sur chaque pan diagonal, couronne dentée qui tourne au sol autour du bassin, astrolabe (quatre anneaux qui tournent sur des axes différents autour d'un cœur de cristal qui pulse), huit conduites de cuivre (brides, volant, manomètre), colliers des tubes lumineux, huit cristaux flottants qui pulsent, balance à engrenages (fléau qui oscille, plateaux qui restent droits) et piles de pièces du marchand ; armes des quatre classes en lévitation sur les socles du maître des classes.
- **Lumières et particules** (`HallGlowFx`, `HallStandsFx`, dans le lot additif du moteur `client.fx`) : puits de lumière de l'oculus, lueur, étoiles et rais de l'astrolabe, moyeux des engrenages, tubes lumineux parcourus d'impulsions, vapeur (filet continu à la bouche, bouffée du volant toutes les 7,5 s, décalée par conduite), halo et attache des cristaux ; poussière dorée, lucioles arcaniques, brume basse posée à plat (atténuée près de la caméra) ; carte holographique des donjons qui tourne devant la porte de cristal (salles en plan, liaisons, salle en cours qui clignote, balayage, cônes des projecteurs) ; cercle de talents au sol devant le maître des classes (couleur qui passe d'une classe à l'autre, douze nœuds qui s'allument en vague), colonnes de lumière sous les armes, lueur des vitraux ; pièces qui scintillent chez le marchand.
- **Accueil** : à 4,5 blocs d'un personnage, il salue (animation locale), une onde et un halo à sa couleur partent de ses pieds, un son l'accompagne (carillon, résonance d'améthyste, pièces) ; au plus une fois toutes les 20 s, réarmé à 7 blocs ; présence douce tant qu'on reste près.
- **Sons** : nappe `mist/ambience` atténuée (volume 0,22, catégorie Ambiance) tant qu'on est dans la salle, souffle de chaque bouffée de vapeur, carillon de l'astrolabe ; la musique du lieu reste celle du directeur de musique.
- **Budget** : rien dessiné ni joué au-delà de 56 blocs du centre, chaque effet coupé au-delà de 44 blocs de la caméra, nombre de particules réglé par l'option vanilla « Particules » (100 %, 50 %, 20 %), environ 600 quads au plus (plafond du moteur : 8192) ; aucune allocation par image (tampons de travail en champs, formes en cache), rien côté serveur. « Flashs réduits » adoucit les pulsations et la lueur d'accueil ; aucun effet de caméra (la mise en scène des sorts ne s'applique pas ici).

![Maître des donjons](images/sanctuary/hall-maitre-donjons.png) ![Maître des classes](images/sanctuary/hall-maitre-classes.png) ![Marchand qui salue](images/sanctuary/hall-marchand-accueil.png)

## Interface

- Écran du marchand (`client.shop.MerchantScreen`) : vitrine (pièce, rareté, niveau, prix ; en rouge si trop cher), sac avec le prix de rachat au survol, fiche de la pièce choisie comparée à la pièce portée, Acheter ou Vendre ; solde qui compte jusqu'à sa nouvelle valeur ; « Approchez-vous du marchand » quand on ne peut plus commercer (l'écran redemande l'état chaque seconde).
- Rouages affichés sur la fiche de personnage du hub et gagnés à l'écran de résultat.
- Effets : `npc_greet` (cercle à la couleur du rôle, onde, glyphes qui montent, trois couleurs des classes en orbite pour le maître des classes) et `trade` (gerbe d'éclats dorés, anneau d'engrenage qui se resserre à l'achat, s'ouvre à la vente) dans `client.fx.SanctuaryFx`.

## Réseau (version 7)

| Sens | Message | Contenu |
|---|---|---|
| C → S | `ShopAction` | demande d'état, acheter (offre, achats vus), vendre (pièce) ; au plus tous les 4 ticks, codes vérifiés |
| S → C | `ShopState` | rouages, achats, commerce possible, ouvrir, vitrine (pièces), prix de rachat ; montants bornés au décodage |
| S → C | `HubState` | + onglet à ouvrir (aucun, dernier, Donjons, Classes), rouages |
| S → C | `RunResult` | + rouages gagnés |

## Code

- `core.economy` : règles (`Economy`), offre, bourse (`Wallet`), vitrine déterministe (`Shop`), lecture JSON ; `core.sanctuary` : plan et rôles. JUnit `EconomyTest`.
- `economy` : `WalletStore`, `EconomyService` (gains en fin de partie, achat, vente) ; `sanctuary` : `SanctuaryNpc`, `SanctuaryService` (pose, interactions, envoi), `SanctuaryStore` (lieu posé, retour).
- `client.sanctuary` : `HallFrame` (repère), `HallSolids` (géométrie en cache), `HallGlowFx` et `HallStandsFx` (additif), `HallClient` (branchement, accueil, sons) ; `client.fx.mesh.FxBaked` (maillage en cache réutilisable).
- GameTests `SanctuaryGameTests` (6) ; `SanctuaryHallGameTests` (2, espace `arcadia_dungeon_sanctuary`, `-Pgametests=sanctuary` : reconstruction refusée sans lieu, ancien lieu reconstruit à sa place sans doublon) ; auto-tests `-Pselftest=sanctuary` (captures `lieu-*`) et `-Pselftest=hall` (captures `hall-*` : vues d'ensemble aux places des anciennes captures, diagonale, trois stands, astrolabe, machinerie avec bouffée de vapeur, cercle de talents, accueil).

## Non vérifié

Habillage v2 vu seulement en captures : sons d'ambiance et d'accueil jamais entendus (auto-test muet), mouvement des engrenages et de la vapeur jamais vu en continu, rendu avec un pack de shaders (Iris/Oculus) non essayé (tampons de sommets dessinés par le shader de blocs vanilla), lieu modifié à la main par un serveur (le décor client suppose les places du plan), coût réel en images par seconde non mesuré.

Jamais joué : clic réel sur un personnage (l'auto-test passe par le service), portée d'interaction vanilla, équilibrage des gains et des prix, sons de l'écran (auto-test muet), mise en page étroite du marchand (échelle 4 en 1080p), lieu posé sur un terrain en pente (la salle creuse et pose un sol plein, sans remblai autour).
