# Format des kits (schéma 1)

Un kit est un datapack : un manifeste dans `data/<namespace>/dungeon_kit/<nom>.json` et ses structures dans `data/<namespace>/structure/`.

Exemple complet : le kit de test `arcadia_dungeon:test`, produit par `tools/kit/generate_test_kit.py`. La méthode et ses origines sont dans [GENERATION.md](GENERATION.md).

## Grille

| Règle | Valeur |
|---|---|
| Cellule | 16 × 16 × 16 |
| Taille d'une pièce | en cellules, `[x, y, z]` |
| Sol d'une porte | y = 4 dans la cellule |
| Ouverture | blocs 5 à 10 le long du mur, 5 de haut |

Le kit doit fermer lui-même ses pièces : rien ne doit donner sur le vide.

## Manifeste

```json
{
  "schema_version": 1,
  "version": 1,
  "generation": {
    "min_pieces": 12, "max_pieces": 24, "min_boss_depth": 5,
    "min_level": -1, "max_level": 2, "max_radius": 12
  },
  "pieces": [
    {
      "id": "corridor_straight",
      "structure": "arcadia_dungeon:test/corridor_straight",
      "kind": "corridor",
      "role": "combat",
      "weight": 20,
      "max_count": 0,
      "size": [1, 1, 1],
      "exits": [
        { "side": "north", "cell": [0, 0, 0] },
        { "side": "south", "cell": [0, 0, 0] }
      ],
      "markers": { "wave_spawns": [[7, 5, 7]] }
    }
  ]
}
```

| Champ | Valeurs |
|---|---|
| `kind` | `start`, `corridor`, `junction`, `room`, `vertical`, `antechamber`, `boss`, `dead_end` |
| `role` | `combat` (défaut), `trap`, `rest`, `treasure`, `boss` |
| `weight` | chance relative d'être tirée |
| `max_count` | exemplaires par donjon, 0 pour illimité |
| `markers` | `player_spawns`, `wave_spawns`, `boss_spawns`, `chests`, en blocs locaux |

## Obligations (vérifiées au chargement)

- Au moins une pièce `start` (avec un marqueur `player_spawns`), une `antechamber` et une `boss`.
- `antechamber` : exactement deux sorties ; la salle de boss se branche sur la seconde.
- `boss` et `dead_end` : exactement une sortie.
- Au moins un `dead_end` de 1 × 1 × 1 avec `max_count` à 0.
- Chaque sortie est sur le bord de sa pièce.

Un kit invalide est ignoré, avec la raison dans le journal du serveur.

## Seeds

La même seed, le même kit et le même algorithme donnent le même donjon. Changer l'ordre, le poids ou la liste des pièces change les donjons : augmenter alors `version`.
