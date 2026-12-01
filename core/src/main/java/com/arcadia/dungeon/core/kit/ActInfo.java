package com.arcadia.dungeon.core.kit;

/**
 * Place d'une pièce dans un kit à actes (docs/KITS.md, « Actes »).
 *
 * @param act      identifiant de l'acte, vide pour une pièce commune à tous les actes
 * @param slot     emplacement que la pièce peut tenir dans la séquence d'un acte ({@code liaison}, {@code signature},
 *                 {@code side}...), vide hors kit à actes
 * @param style    famille de décor, pour les raccords interdits ({@code forbidden_links}), vide : aucune règle
 * @param group    pièces qui sont des variantes de décor l'une de l'autre : jamais deux à la suite ; vide : l'identifiant
 * @param directed vrai si la première sortie est toujours l'entrée et la deuxième la suite du chemin
 */
public record ActInfo(String act, String slot, String style, String group, boolean directed) {

    public static final ActInfo NONE = new ActInfo("", "", "", "", false);

    /** Emplacement des pièces à une seule sortie qui ferment les sorties latérales. */
    public static final String SIDE = "side";
    /** Emplacement de la salle majestueuse obligatoire de chaque acte. */
    public static final String SIGNATURE = "signature";
}
