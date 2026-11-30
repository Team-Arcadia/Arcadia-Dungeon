package com.arcadia.dungeon.core.talent;

import java.util.List;

/**
 * Un nœud de l'arbre. Position en grille ({@code column}, {@code row}) pour l'écran ; un point par rang.
 *
 * @param requires nœuds qui doivent avoir au moins un rang avant celui-ci (liens de l'arbre)
 * @param level    niveau de classe minimal
 * @param skill    compétence visée (id court, par exemple {@code bolt}), vide si l'effet n'en vise pas
 * @param param    paramètre de compétence visé ({@link TalentEffect#SKILL_PARAM}), vide sinon
 * @param value    valeur par rang (pour cent ou points), 0 pour un déblocage
 */
public record TalentNode(String id, int column, int row, int maxRank, List<String> requires, int level,
                         TalentEffect effect, String skill, String param, double value) {

    public TalentNode {
        requires = List.copyOf(requires);
        skill = skill == null ? "" : skill;
        param = param == null ? "" : param;
    }

    /** Clé du nom : {@code arcadia_dungeon.talent.<classe>.<nœud>}. */
    public String nameKey(String classId) {
        return "arcadia_dungeon.talent." + classId.substring(classId.indexOf(':') + 1) + "." + id;
    }

    /** Total donné à ce rang. */
    public double total(int rank) {
        return value * rank;
    }
}
