# Idées retenues et leçons

Tri issu de l'audit du 29/11/2026. Ce n'est pas encore un cahier des charges : le MVP reste à choisir.

## Cœur du mod

- **Inventaire isolé en donjon avec kit contrôlé** : l'idée différenciante, pensée pour un serveur à 400+ mods.
- Boucle : lobby → vagues → boss à phases → résultat avec loot → retour hub → relance immédiate.
- Pool de vies partagé ; défaite avec gains partiels.
- Chrono comparé au record personnel.
- Configuration JSON versionnée et donjon d'exemple au premier démarrage.

## Publics

| Public | Ce qu'il attend |
|---|---|
| Joueur novice | jouer sans lire de documentation |
| Joueur compétitif | records, classement, optimisation |
| Admin | un premier donjon fonctionnel en moins de 30 minutes |
| Duo ou groupe | lobby partagé, victoire et défaite ensemble |

## Technique à reprendre (en réécrivant)

- Inventaire sauvegardé en base, restauré à la connexion.
- Placement des structures étalé sur les ticks, préparation NBT hors thread principal.
- Validation stricte des configs, limitation de débit des payloads.
- Commandes de debug prêtes avant la phase de validation.
- Palette « Copper Patina » : fond `#17120D`, cuivre `#D89255`, crème `#F3E7D3`, vert-de-gris `#6BA894`.
- Génération procédurale par seed sur grille, avec pièces décrites par un manifeste : voir [GENERATION.md](GENERATION.md). Elle remplace l'approche à sorties marquées à la laine.

## Fiabilité, dès le premier jour

- Suivre les mobs par UUID et garder leurs chunks chargés ; `isAlive()` faux ne veut pas dire mort.
- Vérifier le retour de `addFreshEntity`.
- Ne jamais annuler le chargement d'une entité venue du disque.
- Empêcher les conversions (piglin, noyé) et les passages de portail.
- Nettoyer les restes d'anciens runs, secourir les mobs coincés, chercher un spawn sûr.
- Bloquer le totem chorus et le fruit de chorus, combler les poches fermées.
- Persister les timers, refuser deux donjons dans la même zone.
- Aucune commande de config exécutée avec les droits console.
- Écritures en base hors du thread du jeu.
- Des GameTests qui jouent un donjon entier.

## Plus tard

Notifications toast, HUD complet, effets et audio de phase, marchand à catalogue aléatoire, spectateur, suivi admin en direct, classement hebdomadaire et saisons, carte joueur, badge MVP, cinématique de boss, monnaie et boutique de modificateurs (pont Create Numismatics optionnel), PNJ via Easy NPC, reliques.

## Méthode

1. MVP de 10 features maximum, et s'y tenir.
2. Une feature n'est obligatoire que si la boucle de jeu n'existe pas sans elle.
3. Un écran pilote validé en jeu avant de dupliquer.
4. Au 3ᵉ bug semblable, chercher la cause racine.
5. Validation par un vrai joueur, revue de code à mi-parcours.
6. Admin par JSON et commandes d'abord ; l'éditeur en jeu ensuite.
7. Code commun séparé du code de chaque loader si plusieurs cibles.
8. Se synchroniser avec l'équipe.
