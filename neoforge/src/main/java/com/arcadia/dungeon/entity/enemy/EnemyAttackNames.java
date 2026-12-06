package com.arcadia.dungeon.entity.enemy;

import java.util.List;
import java.util.Map;

/**
 * Identifiants des attaques de chaque ennemi, dans l'ordre de leurs rangs : la source unique, lue par les
 * constructeurs des classes (client et serveur construisent donc la même table) et par l'aide du MCP et l'Atelier,
 * qui n'ont pas d'entité sous la main. Le rang d'une attaque (1, 2…) est celui du slot synchronisé {@code MOVE} et de
 * l'état de clip {@code attackN}. Ne jamais réordonner : les clips publiés et les données d'entité s'y fient.
 */
public final class EnemyAttackNames {

    public static final String[] SOLDIER = {"strike", "sweep", "combo", "bash", "parry"};
    public static final String[] MARKSMAN = {"shot", "fan", "retreat"};
    public static final String[] ARCANIST = {"glyph", "mend", "seeker", "blink"};
    public static final String[] COLOSSUS = {"charge", "stomp", "wave", "grab"};
    public static final String[] REGENT = {"slam", "charge", "volley", "summon", "eruption", "leap", "cross"};
    public static final String[] PEAKS_SQUIRE = {"slash", "cleave", "lunge"};
    public static final String[] PEAKS_BULWARK = {"shove", "quake", "ward"};
    public static final String[] PEAKS_PIKEMAN = {"thrust", "sweep", "backstep"};
    public static final String[] PEAKS_HOUND = {"bite", "pounce", "dart"};
    public static final String[] PEAKS_GOLEM = {"hurl", "barrage", "quake"};
    public static final String[] PEAKS_CAPTAIN = {"cleave", "charge", "rally", "plant", "stagger"};
    public static final String[] PEAKS_BANNER = {"pulse"};
    public static final String[] PEAKS_CHAMPION = {"cleave", "sweep", "lunge", "pillars", "shockwave", "plunge",
            "collapse"};

    private static final Map<String, String[]> BY_TYPE = Map.ofEntries(
            Map.entry("sanctum_soldier", SOLDIER),
            Map.entry("sanctum_marksman", MARKSMAN),
            Map.entry("sanctum_arcanist", ARCANIST),
            Map.entry("sanctum_colossus", COLOSSUS),
            Map.entry("sanctum_regent", REGENT),
            Map.entry("peaks_squire", PEAKS_SQUIRE),
            Map.entry("peaks_bulwark", PEAKS_BULWARK),
            Map.entry("peaks_pikeman", PEAKS_PIKEMAN),
            Map.entry("peaks_hound", PEAKS_HOUND),
            Map.entry("peaks_golem", PEAKS_GOLEM),
            Map.entry("peaks_captain", PEAKS_CAPTAIN),
            Map.entry("peaks_banner", PEAKS_BANNER),
            Map.entry("peaks_champion", PEAKS_CHAMPION));

    private EnemyAttackNames() {}

    /** Attaques d'un type d'ennemi (identifiant sans espace de noms) ; liste vide si le type n'en a pas. */
    public static List<String> of(String type) {
        String[] names = BY_TYPE.get(type);
        return names == null ? List.of() : List.of(names);
    }
}
