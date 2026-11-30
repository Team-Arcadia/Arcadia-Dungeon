# Talents

Ajouté le 29/11/2026. Un arbre de talents par classe : bonus passifs, compétences modifiées et une compétence de plus à débloquer, choisie pour l'un des deux emplacements actifs.

![Talents du Mage](images/talents/talents.png)

## Règles

- **Points** : un par niveau de classe (le niveau maximal passe de 10 à 20, seuils d'expérience prolongés jusqu'à 15 700). Un point par rang.
- **Achat** (serveur seul juge, `core.talent.Talents`) : nœud connu, rang maximal non atteint, niveau de classe au moins celui du nœud, tous les nœuds requis appris, un point libre. Sinon la réponse dit pourquoi (traduite).
- **Réinitialisation** gratuite : tous les points rendus, emplacements remis aux deux compétences de la classe.
- **Emplacements actifs** (`R` et `G`) : deux compétences parmi celles de la classe et celles débloquées. Mettre une compétence déjà placée dans l'autre emplacement échange les deux.
- **Rien ne change en partie** : achats, réinitialisation et placements sont refusés dès le salon et en donjon (le serveur et l'écran).
- **En donjon seulement** : les talents sont pris à l'entrée (`SkillService`, comme l'équipement) : vie (modificateur `talent_health`, retiré à la sortie), énergie maximale, énergie rendue, dégâts et critique (ajoutés à ceux de l'équipement dans `GearEffects`), compétences actives modifiées.
- **Plafonds** : coût d'une compétence réduit de 60 % au plus, recharge de 50 % au plus (avant passif et équipement), critique 50 %. Un paramètre modifié qui sortirait des valeurs permises garde sa valeur d'origine.
- **Données qui changent** : les choix enregistrés sont remis d'aplomb à chaque lecture (nœud disparu retiré, rang plafonné ; tout rendu s'il manque des points ou un prérequis ; emplacements de la classe si une compétence n'est plus disponible).
- Un arbre qui ne va pas avec sa classe (compétence ou paramètre inconnu) est écarté, une erreur au journal : la classe se joue sans talent.

## Arbres livrés

12 nœuds par classe, 25 rangs en tout pour 20 points au niveau maximal : il faut choisir. Deux branches (soutien à gauche, attaque à droite) partent de la racine ; la compétence débloquée (niveau 6) demande les deux, puis deux nœuds la renforcent (le dernier au niveau 12).

| Classe | Compétence débloquée | Effet |
|---|---|---|
| Gardien | Fracture (`slam`) | coup au sol : dégâts, recul et ralentissement autour du lanceur |
| Mage | Chute d'astre (`meteor`) | cible marquée au sol, impact 16 ticks plus tard (dégâts en zone) |
| Ingénieur | Surcadençage (`overclock`) | vitesse, énergie rendue x2 et recharges deux fois plus rapides pendant 8 s |

Les talents ne modifient pas les rayons ni les durées des compétences existantes : les effets visuels ont des tailles fixes (passer un rayon dans `skill_fx` le permettrait).

## Données

`data/<ns>/dungeon_talent/<classe>.json`, même identifiant que la classe (`dungeon_talent/mage.json` pour `arcadia_dungeon:mage`). Lu par `core.talent.TalentParser`, testé par JUnit (`TalentTest`) ; un champ inconnu est refusé.

```json
{
  "schema_version": 1,
  "skills": [ { "effect": "meteor", "cost": 45, "cooldown_seconds": 12, "params": { "damage": 10, "radius": 3.5, "range": 24 } } ],
  "nodes": [
    { "id": "insight", "column": 2, "row": 0, "effect": "energy", "max_rank": 3, "value": 10 },
    { "id": "sharpened", "column": 3, "row": 2, "effect": "skill_param", "max_rank": 2, "requires": ["potency"],
      "skill": "bolt", "param": "damage", "value": 20 },
    { "id": "starfall", "column": 2, "row": 4, "effect": "unlock_skill", "requires": ["mending", "potency"],
      "level": 6, "skill": "meteor" }
  ]
}
```

- `skills` : compétences débloquables (même format que dans une classe), chacune débloquée par un seul nœud ; 5 au plus (8 compétences connues avec les 3 de la classe, borne du paquet `TalentState`).
- Nœud : `id` (minuscules, chiffres, `_`), `column` (0 à 4) et `row` (0 à 6) dans la grille de l'écran, `max_rank` (1 à 5, 1 par défaut), `requires` (nœuds définis avant lui, 8 au plus), `level` (1 par défaut), `effect`, `skill`, `param`, `value` (par rang).
- Effets : `health` (points, au plus 20 par rang), `energy` (au plus 50), `energy_regen`, `damage`, `crit`, `cooldown` (pour cent), `skill_param` (un paramètre de la compétence, pour cent : seulement ceux qui ne sont ni entiers ni fractions), `skill_cost`, `skill_cooldown` (pour cent), `unlock_skill` (un rang, aucune valeur).
- Nom d'un nœud : `arcadia_dungeon.talent.<classe>.<id>` ; description construite depuis l'effet (`arcadia_dungeon.talent.effect.<effet>`).

## Code

- `core.talent` : `TalentTree` (règles de l'arbre, accord avec la classe), `TalentBuild` (choix d'un joueur), `Talents` (achat, réinitialisation, emplacements, remise d'aplomb, bonus), `TalentLoadout` (ce qui est pris à l'entrée).
- Serveur : `talent.TalentService` (demandes, état), `talent.TalentStore` (données du monde `arcadia_dungeon_talents`, à part de la progression et de l'inventaire).
- Réseau (protocole en version 6) : `TalentAction` C → S (état, acheter, réinitialiser, placer ; au plus tous les 4 ticks, mal formée : ignorée et journalisée), `TalentState` S → C (arbre, rangs, points, compétences connues, emplacements ; bornes vérifiées au décodage). Le hub et le HUD suivent les compétences placées.
- Écran : onglet Talents du hub (`client.hub.TalentsPage`, dessin `TalentUi`) : nœuds reliés en équerre façon circuit, état lisible (éteint, achetable qui bat, appris, au maximum), pastilles de rang, fiche au survol, achat au clic ; emplacements actifs et compétences connues avec un bouton par touche ; réinitialisation confirmée.
- Effets : `client.fx.TalentSkillFx` (temps dans `SkillTimelines`, poses dans `PoseClips`).

![Survol](images/talents/survol.png)
![Effets](images/talents/effets.png)
![Éclat](images/talents/eclat.png)

## Preuves

- GameTests `TalentGameTests` (104 tests en tout) : arbres chargés, achats acceptés et refusés, réseau validé et limité, réinitialisation et refus en partie, effets en donjon seulement (vie, dégâts, charge renforcée, Fracture), Chute d'astre qui tombe après son délai, Surcadençage, persistance (déconnexion, sauvegarde, données abîmées), aller-retour des payloads.
- Auto-test : `./gradlew :neoforge:runSelfTest --offline -Pselftest=talents` (onglet, survols, effets des trois compétences).
- Jamais vu en jeu ni joué.
