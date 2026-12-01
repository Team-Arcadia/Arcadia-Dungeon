package com.arcadia.dungeon.core.fragment;

/**
 * Un fragment de récit ({@code dungeon_fragment/<id>.json}) : une stèle ou un pupitre à lire dans un donjon.
 *
 * @param id      identifiant complet ({@code arcadia_dungeon:peaks_fragment_1})
 * @param dungeon donjon qui le range dans le codex ({@code arcadia_dungeon:peaks})
 * @param order   rang dans le récit du donjon, de 1 à {@value #MAX_ORDER}
 * @param title   clé de traduction du titre (remplaçable par pack de ressources)
 * @param text    clé de traduction du texte
 * @param xp      expérience de classe donnée à la première lecture, de 0 à {@value #MAX_XP}
 */
public record FragmentDefinition(String id, String dungeon, int order, String title, String text, int xp) {

    public static final int MAX_ORDER = 64;
    public static final int MAX_XP = 1000;
    public static final int DEFAULT_XP = 10;
}
