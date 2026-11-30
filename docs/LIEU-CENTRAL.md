# Lieu central

Ajouté le 29/11/2026. Un hub en jeu : une salle générée par script, trois personnages du mod qui ouvrent les écrans, un marchand qui achète et vend des pièces contre des rouages gagnés en donjon. La touche `J` reste utilisable partout.

![Le lieu central vu de l'entrée](images/sanctuary/lieu-entree.png)

## Règles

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

Personnages : `python tools/models/generate_npc_models.py` (même format que les ennemis) : textures 128 × 128, sources Blockbench `art/blockbench/dungeon_master.bbmodel`, `class_master.bbmodel`, `merchant.bbmodel`, géométries `client.entity.npc.*Geometry`. Animations en code (`client.entity.npc.NpcModel`) : respiration, tête qui suit, astrolabe qui tourne, sceaux des trois classes en orbite, lanterne et balance qui se balancent, salut au clic.

![Maître des donjons](images/sanctuary/lieu-maitre-donjons.png) ![Marchand](images/sanctuary/lieu-boutique-offre.png)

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
- GameTests `SanctuaryGameTests` (6) ; auto-test `-Pselftest=sanctuary` (captures `lieu-*`).

## Non vérifié

Jamais joué : clic réel sur un personnage (l'auto-test passe par le service), portée d'interaction vanilla, équilibrage des gains et des prix, sons de l'écran (auto-test muet), mise en page étroite du marchand (échelle 4 en 1080p), lieu posé sur un terrain en pente (la salle creuse et pose un sol plein, sans remblai autour).
