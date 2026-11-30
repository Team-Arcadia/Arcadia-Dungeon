# Génération procédurale par seed

Recherche du 29/11/2026, à partir de la conversation « Build Minecraft Krokmou organique » (06/10 et 19/10/2026) et de ses deux prototypes. Les kits servent d'exemples : ce qu'on reprend, c'est la **méthode**.

| Prototype | Dossier | Contenu | Vu en jeu |
|---|---|---|---|
| Kit Mine | `D:\Arcadia\Perso\donjon-mine-kit` | 16 pièces, 5 connecteurs et bouchons | construit dans un monde de démo |
| L'Usine Noire | `D:\Arcadia\Perso\donjon-usine-kit` | 19 pièces, 5 connecteurs et bouchons | non, d'après la conversation (Atelier seulement) |

Les deux utilisent des blocs de Create. Le premier est qualifié de prototype par son auteur.

> Cette note décrit les prototypes. Le format utilisé par le mod, dérivé d'elle, est dans [KITS.md](KITS.md).

## 1. Le principe

Trois étages indépendants :

```text
pièces .nbt + manifeste JSON   →   assembleur (seed)    →   pose dans le monde
      (contenu, hors mod)          (calcul pur, sans MC)      (NeoForge)
```

Le mod ne connaît aucun kit en particulier : il lit un manifeste. On ajoute un donjon sans toucher au code.

## 2. Contrat de grille

Tout repose sur lui : il rend les raccords exacts et les collisions triviales.

| Règle | Valeur |
|---|---|
| Cellule | 16 × 16 × 16 |
| Taille d'une pièce | multiple de la cellule (1×1×1, 1×2×1, 2×2×2) |
| Sol des portes | y = 4 dans la cellule, +16 par niveau |
| Ouverture | 6 de large (x ou z de 5 à 10) × 5 de haut |
| Sortie | une face (`north`, `south`, `east`, `west`) d'une cellule précise |
| Connecteur / bouchon | 8 × 7 × 2, à cheval sur la jonction (un bloc dans chaque pièce) |
| Niveaux | cellules de y = −1 à 2, soit 64 blocs de haut |

## 3. Fabriquer une pièce

Les prototypes les génèrent en Python (`numpy`, `nbtlib`) ; le contrat vaut aussi pour des pièces bâties en jeu et exportées au bloc de structure.

1. Remplir le volume (roche ou coque d'usine).
2. Creuser ou meubler : tunnels et bulles bruités (mine), salles et machines (usine).
3. Déclarer les portes, et les percer **après** les murs.
4. Poser les marqueurs de gameplay en coordonnées locales : `spawn_vagues`, `spawn_boss`, `spawn_joueurs`, `coffres`.
5. Exporter en `.nbt` (`structure_void` pour les cases à ne pas écraser).
6. Ajouter l'entrée au manifeste.
7. Contrôler dans un monde de démo : chaque pièce nommée, plus quelques donjons assemblés.

Entrée de manifeste :

```json
{
  "id": "galerie_droite",
  "structure": "arcadia_mine:galerie_droite",
  "kind": "couloir",
  "role": "combat",
  "danger": 2,
  "weight": 30,
  "cells": [1, 1, 1],
  "size": [16, 16, 16],
  "exits": [
    { "side": "north", "cell": [0, 0, 0], "floor_y": 4 },
    { "side": "south", "cell": [0, 0, 0], "floor_y": 4 }
  ],
  "markers": { "spawn_vagues": [[8, 5, 5]], "spawn_boss": [], "spawn_joueurs": [], "coffres": [] }
}
```

`role` et `danger` n'existent que dans le manifeste de l'Usine.

`kind` : `depart`, `couloir`, `jonction`, `salle`, `vertical`, `grande_salle`, `antichambre`, `boss`, `fin`. `role` (rythme) : `combat`, `piege`, `repos`, `tresor`, `boss`.

## 4. L'assembleur (version « Usine », la plus aboutie)

Croissance en arbre à partir de la pièce de départ, sur une grille d'occupation.

1. Poser le départ avec une rotation tirée au sort.
2. Pour chaque sortie ouverte, **réserver la cellule en face**.
3. Tirer une sortie ouverte (l'antichambre passe en priorité tant que le boss manque).
4. Lister les candidats : chaque pièce × 4 rotations × sortie compatible. Un candidat est valide si son empreinte est libre et si toutes ses autres sorties donnent sur des cellules libres et non réservées.
5. Appliquer les règles de rythme : une seule antichambre, après 8 pièces ; sa sortie mène au boss ; pas deux salles de repos de suite ; pièges espacés ; nombre d'exemplaires limité.
6. Tirer un candidat selon les poids, puis recommencer jusqu'au plafond de pièces.
7. Fermer chaque sortie restante par un cul-de-sac.
8. Si le résultat est trop petit ou sans boss, relancer avec une sous-seed déduite de la seed (jusqu'à 400 essais).

La même seed donne le même donjon, essais compris.

### Rotation

Pour une pièce de largeur `W` et profondeur `D`, un point local `(x, z)` tourné autour de l'origine puis recalé :

| Rotation | Point | Décalage de pose (`StructureTemplate`) |
|---|---|---|
| aucune | (x, z) | (0, 0) |
| 90° horaire | (D−1−z, x) | (D−1, 0) |
| 180° | (W−1−x, D−1−z) | (W−1, D−1) |
| 90° antihoraire | (z, W−1−x) | (0, W−1) |

Les prototypes utilisent `(W−1, 0)` et `(0, D−1)` pour les quarts de tour : c'est juste uniquement parce que leurs pièces sont carrées au sol. La même transformation s'applique aux marqueurs, aux cellules de sortie et aux orientations des blocs.

## 5. Mesures sur 1 000 seeds par kit

Contrôles : chevauchements, sorties donnant sur le vide, pièces et boss accessibles, unicité du boss ; déterminisme sur les 50 premières seeds. Pour l'Usine, aussi les règles d'antichambre et de repos. Calcul seul, rien n'a été posé en jeu.

| Mesure | Mine | Usine |
|---|---|---|
| Anomalies | aucune | aucune |
| Pièces (min / médiane / max) | 14 / 22 / 22 | 22 / 36 / 46 |
| Réussite au 1ᵉʳ essai | 54 % | 79 % |
| Essais au pire | 11 | 6 |
| Pièces entre départ et boss | 2 / 6 / 16 | 3 / 5 / 11 |
| Portes bouchées (médiane) | 10 | 0 |
| Boucles | 0 | 0 |
| Blocs enregistrés par donjon | 90 000 à 266 000 | 147 000 à 377 000 |
| Emprise maximale (X × Y × Z) | 256 × 64 × 240 | 272 × 64 × 256 |
| Temps par donjon (Python) | ≈ 4 ms | ≈ 7 ms |

La réservation des cellules et les culs-de-sac de l'Usine suppriment les embranchements qui ne mènent nulle part.

### Défauts à corriger en portant

| Défaut | Correction |
|---|---|
| Le plafond de 24 pièces est dépassé dans 999 cas sur 1 000, à cause des culs-de-sac ajoutés à la fin | compter les sorties ouvertes dans le budget |
| Le boss peut être à 2 ou 3 pièces du départ | imposer une distance minimale |
| Après tous les essais, le « meilleur » plan est renvoyé même sans boss | échouer explicitement |
| Toujours un arbre | ajouter des boucles plus tard, si le jeu le demande |

## 6. Portage dans le mod

### Découpage

- `core/` (Java pur) : modèle du manifeste, validateur, tirage aléatoire, assembleur, rotation. Testable en JUnit sans lancer Minecraft.
- Partie NeoForge : chargement du kit en datapack (`data/<ns>/structure/*.nbt` + manifeste), pose, marqueurs, coffres.

### Déterminisme

- Générateur aléatoire fixé par nous (SplitMix64) ou `java.util.Random`, jamais celui du monde.
- Parcourir les pièces dans l'ordre du manifeste ; aucune décision issue de l'ordre d'un `HashMap` ou `HashSet`.
- Poids entiers.
- Un flux par usage, dérivé de la seed : plan, connecteurs, vagues, butin, pièges (`traps`, un flux par pièce). Changer la décoration ne change pas le plan.
- Sous-seed d'essai obtenue par mélange de `(seed, essai)`.
- Seed texte convertie en nombre (FNV-1a, déjà utilisé dans l'ancien code).
- Enregistrer avec chaque run : seed, version du kit, version de l'algorithme. Modifier un kit change les donjons obtenus.
- Test témoin : empreinte du plan pour quelques seeds.

Les seeds ne donneront pas les mêmes donjons qu'en Python : seules les règles sont portées.

### Pose

- Valider le plan **avant** de toucher au monde.
- Étaler la pose sur plusieurs ticks, une pièce après l'autre, chunks chargés.
- Espacer les instances de plus que l'emprise maximale.
- Poser les connecteurs après les pièces.
- Faire apparaître joueurs, vagues et boss sur les marqueurs ; `danger` et la profondeur règlent la difficulté.

### Pièges tirés par seed

Après l'assemblage, `core/.../generation/TrapDraw` passe sur chaque pièce posée : un marqueur `trap` à famille
(`pool` : `corridor`, `room`, `hall`) reçoit un type tiré par poids parmi les pièges compatibles avec sa géométrie ;
un emplacement facultatif (`chance` sous 1) est gardé avec une chance qui monte de 0,06 par porte depuis le départ
(plafond à 10 portes). Les deux tirages d'un emplacement sont toujours faits, dans l'ordre du manifeste : garder ou
non un piège ne change pas le type des suivants. Rien n'est tiré dans la pièce de départ, la salle de boss ou une
pièce de repos. Le plan n'en dépend pas : seuls les marqueurs de l'instance changent (`world.InstanceMarkers`).
Règles et familles : [PIEGES.md](PIEGES.md#pièges-des-donjons-générés).

### Pièges connus

- Les coordonnées absolues cassent à la pose : pas de colle Create (châssis radial à la place).
- Moteurs créatifs cachés dans les murs, sinon les joueurs les récupèrent.
- Les kits dépendent de Create : à livrer à part, pas dans le mod.
- À tester en jeu : redémarrage des réseaux cinétiques et des contraptions après la pose.

## 7. Par rapport à l'ancienne génération

| | Ancien code (`ProceduralDungeonService`) | Grille + manifeste |
|---|---|---|
| Raccords | blocs de laine détectés dans les structures | déclarés dans le manifeste |
| Collisions | bloc par bloc | par cellule |
| Pièces | codées en Java | données |
| Taille d'un donjon | 7 pièces, ≈ 1,1 million de blocs (essai du 11/07) | 14 à 46 pièces, < 400 000 blocs |
| Échecs | `socket_solver_failed` observés | aucun sur 2 000 plans |

Les 10 pièces NBT de l'ancien projet n'ont pas des tailles multiples de 16 : il faudrait les retailler pour ce contrat.

## 8. Questions ouvertes

- Pièces générées par script, bâties à la main, ou les deux ? Dans le second cas, prévoir un outil en jeu qui écrit le manifeste.
- Le premier kit de référence : Mine, Usine, ou un nouveau, minimal et sans Create, pour développer le mod ?
- Plafond de pièces et distance minimale au boss.
