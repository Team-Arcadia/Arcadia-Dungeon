# Vision : un JRPG dans Minecraft

Ambition exprimée le 29/11/2026 : un JRPG dans Minecraft, avec un système complet de classes d'aventure et un côté interface soigné. Le reste de ce document est une **proposition**, à valider.

## Piliers

1. **Classes** : on choisit une classe, on la fait progresser, elle change la façon de jouer.
2. **Groupe** : des rôles complémentaires, un lobby commun, une victoire partagée.
3. **Donjons** : générés par seed (voir [GENERATION.md](GENERATION.md)), là où les classes s'expriment.
4. **Interface** : le mod doit se reconnaître au premier écran.

## Système de classes (proposition)

| Élément | Départ | Plus tard |
|---|---|---|
| Classes | 3 | davantage, sous-classes |
| Compétences par classe | 2 actives, 1 passive | arbre de compétences |
| Niveaux | 1 à 10, par classe | plafond relevé |
| Équipement | kit fourni par la classe | choix et amélioration |
| Changement de classe | libre, hors donjon | quêtes de déblocage |
| Combat | temps réel, touches dédiées | combos, synergies de groupe |

Règles :

- Classes et compétences **décrites en données** (JSON côté serveur), pas codées une par une.
- Le serveur décide de tout (dégâts, recharges, expérience) ; le client affiche et demande.
- Le code des classes ne dépend pas de celui des donjons.
- Une compétence change la façon de jouer, pas seulement une statistique.

## Interface

| Écran | Rôle |
|---|---|
| Choix de classe | découvrir et choisir |
| HUD de combat | vie, ressource, compétences et recharges, groupe |
| Résultat | butin, expérience, niveaux gagnés |
| Fiche de personnage | statistiques et compétences |
| Plus tard | arbre de compétences, journal, codex, dialogues avec portraits |

- Écrans Minecraft natifs (proposition), avec un petit jeu de composants commun : panneau, bouton, onglet, liste, jauge, infobulle.
- Lisible à toutes les échelles d'interface.
- Un écran pilote validé en jeu avant de faire les autres. Les maquettes inspirent, elles ne sont pas à copier au pixel près.

## Première tranche jouable

1. Choisir une classe parmi 3.
2. Lancer un donjon généré par seed, seul ou à deux.
3. Utiliser 2 compétences en combat.
4. Battre un boss, voir le résultat, gagner de l'expérience.

Tout le reste vient après que cette boucle est amusante.

## Décisions ouvertes

- Les classes agissent-elles **dans les donjons seulement** ou sur tout le serveur ? Proposition : donjons seulement. L'inventaire isolé rend l'équilibrage possible sur un modpack chargé ; titres et cosmétiques restent visibles partout.
- Combat en temps réel (proposition) ou au tour par tour ?
- Les noms et thèmes des 3 classes.
