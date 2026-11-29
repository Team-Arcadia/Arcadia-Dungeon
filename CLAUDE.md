# CLAUDE.md

**Arcadia Dungeon — branche `client`** : mod Minecraft **client + serveur**, repris de zéro le 29/11/2026.

## Périmètre

- On travaille uniquement sur la branche `client`.
- La version serveur actuelle (branches `serverside-*`, `laforetbrut`) est un prototype voué à disparaître une fois le nouveau mod livré. D'ici là, ne modifier ni ses branches, ni son code, ni ses tags, ni ses releases : elle se lit comme référence.
- Pas de copier-coller depuis l'ancien code : on le relit comme référence et on réécrit.
- Repartir vraiment de zéro : les décisions des anciennes versions (écrans, choix d'interface) n'engagent à rien. La palette « Copper Patina » venait d'un ancien lore : point de départ possible, libre d'évoluer.

## État

Ambition : un JRPG dans Minecraft, avec classes d'aventure et interface soignée ([docs/VISION.md](docs/VISION.md)).

Version `3.0.0-alpha.1`. Fait : génération d'un donjon par seed à partir d'un kit, posé dans la dimension `arcadia_dungeon:dungeon` par `/arcadia_dungeon generate [seed] [kit]` ; `/arcadia_dungeon leave` pour revenir. Validé en jeu le 29/11/2026 (seed 42).

MVP (docs/MVP.md) codé et couvert par les GameTests (`./gradlew build :neoforge:runGameTestServer`, 72 tests à l'époque) : 3 classes (kit, énergie, 2 compétences, passif, niveaux 1 à 10), lobbies, inventaire isolé (copie dans le coffre et dans les données du joueur, grille et curseur compris), vies partagées, vagues, boss en 2 phases, résultat et récompenses, nettoyage étalé des instances, réseau validé côté serveur, écran hub, HUD, écran de résultat, fr/en. Jamais vu en jeu : rendu des écrans et du HUD, lisibilité du donjon (très sombre), parties à plusieurs vrais joueurs. Restes connus : constats mineurs de l'audit (notes-T7).

Lot visuels et interface : nouvelle DA « Magie et mécanique » (encre bleutée, verre fumé, filets cuivrés, couleur par classe), hub à onglets, HUD et résultat refaits, moteur d'effets `client.fx` (compétences, passifs, boss, caméra d'intro avec grâce serveur), options client FX, protocole réseau en version 2. Détail : docs/MVP.md (Interface). Jamais vu en jeu ; constats mineurs de l'audit FX restants (vidage au changement de niveau, filtre de l'atlas après rechargement, allocations HUD, jauge de charge absente).

Éditeur de salles (marqueurs, enregistrement des pièces en datapack du monde) dans ArcadiaBuild, dépendance facultative : [docs/EDITEUR.md](docs/EDITEUR.md). Mode « Éditeur de donjon » par le menu Éditeur > Mode, barre du mode (kit, pièce, enregistrer, fermer), profil de barre d'outils ; auto-test client `./gradlew :neoforge:runSelfTest --offline` ; manuel `docs/manuel/Editeur-de-donjon.pdf`.

Premier kit jouable `arcadia_dungeon:sanctum` (21 pièces, DA « Magie et mécanique », blocs vanilla) et son donjon, proposé par le hub : `tools/kit/generate_sanctum_kit.py` (contrôles de portes, traversée, étanchéité, lumière >= 8, supports, fluides, marqueurs, déterminisme), GameTests `SanctumGameTests` (76 tests en tout), visite en captures par l'auto-test (`-Pselftest=sanctum`, images dans `docs/images/sanctum`). Vu seulement en captures, pas encore joué.

Idées retenues et leçons : [docs/IDEES.md](docs/IDEES.md). Format des kits : [docs/KITS.md](docs/KITS.md). Recherche sur la génération : [docs/GENERATION.md](docs/GENERATION.md).

## Structure

```text
core/       Java pur (grille, kits, assembleur), sans Minecraft ; compilé aussi dans le mod
neoforge/   le mod : commande, chargement des kits, pose ; GameTests dans src/gametest
tools/      générateurs des kits (test, sanctum), monde de développement (Python, nbtlib)
```

## Commandes

```powershell
./gradlew build                          # compile et tests Java
./gradlew :neoforge:runGameTestServer    # tests en jeu
./gradlew :neoforge:runSelfTest --offline # auto-test client de l'éditeur (avec ArcadiaBuild), quitte seul
./gradlew :neoforge:runSelfTest --offline -Pselftest=sanctum # visite du kit sanctum en captures
python tools/kit/generate_sanctum_kit.py # kit sanctum (contrôles compris)
python docs/manuel/build.py              # manuel PDF de l'éditeur (Edge headless)
python tools/dev/make_test_world.py      # monde de test (avec une seed : donjon nu)
./gradlew :neoforge:runClient -Pworld="Test donjon"
```

- Le serveur de GameTest ne charge pas la dimension des donjons : les tests construisent dans leur propre monde.
- `DungeonAssembler`, `SeededRandom` ou le kit modifiés changent les donjons : le test témoin échoue, augmenter alors `Layout.ALGORITHM_VERSION` ou la `version` du kit.

## Références (hors de cette branche)

- Ancienne réécriture client/serveur : branches `dev` et `audit` (locale), dossier `../Arcadia-Dungeon`.
- Rapport d'audit : `../Arcadia-Dungeon/AUDIT-REPRISE.md`.
- Sauvegarde complète du 29/11/2026 : `D:\Arcadia\Sauvegardes\Arcadia-Dungeon_2026-11-29.tar.gz`.
- Version serveur : `origin/serverside-main`, dont `ERROR_LOG.md` et `CHANGELOG.md`.

## Décisions prises

- La nouvelle version du mod couvre à elle seule le serveur et le client. Elle ne cohabite pas avec la version serveur : elle garde le `mod_id` `arcadia_dungeon`.
- Conséquence : les joueurs doivent installer le mod.
- Cible de départ : NeoForge 1.21.1 seul (Java 21). Code indépendant du loader gardé à part, pour pouvoir ajouter d'autres versions ensuite.
- Ni BMAD (workflows, agents, artefacts `_bmad*`) ni TesseraUI.

## Décisions à prendre

- Numéro de version (3.0.0-alpha.1 par défaut, au-dessus de la 2.0.3 publiée).
- Reprise ou non des configs de donjons de la version serveur.
- Interface : écrans Minecraft natifs, Arcadia Lib ou autre bibliothèque.
- MVP : 10 features maximum.

## Règles

- Pas de `Co-Authored-By` ni de mention d'IA dans les commits.
- Dépôt public : vérifier ce qu'on pousse.
- Le lore du serveur est secret : jamais dans le dépôt, le jar, les messages de commit ni les tickets. Les notes qui en parlent vont dans `docs/prive/` (ignoré par git).
- Les textes narratifs d'un donjon viennent de la configuration du serveur et ne sont envoyés au client qu'une fois découverts.
