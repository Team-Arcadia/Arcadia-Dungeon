package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ciel, brouillard et particules d'ambiance propres à un donjon (bloc facultatif {@code atmosphere} du JSON). Rendu
 * purement client, appliqué tant que le joueur est dans l'instance. {@link #NONE} : rendu habituel de la dimension.
 *
 * @param sky              {@link #SKY_NONE} ou {@link #SKY_PEAKS} (dôme crépusculaire, mer de nuages, pics lointains)
 * @param fogColor         couleur du brouillard (0xRRGGBB)
 * @param fogStart         début du brouillard, en blocs
 * @param fogEnd           fin du brouillard, en blocs (plus grand que le début)
 * @param skyTop           couleur du haut du dôme
 * @param skyHorizon       couleur de l'horizon
 * @param ambientParticles {@link #PARTICLES_NONE}, {@link #PARTICLES_DUST} ou {@link #PARTICLES_SNOW} (poussière en bas
 *                         de l'instance, neige en haut : la hauteur choisit)
 * @param altitudeFog      vrai : brouillard plus dense et plus froid à mesure que le joueur monte dans l'instance
 */
public record Atmosphere(String sky, int fogColor, double fogStart, double fogEnd, int skyTop, int skyHorizon,
                         String ambientParticles, boolean altitudeFog) {

    public static final String SKY_NONE = "none";
    public static final String SKY_PEAKS = "peaks";
    public static final String PARTICLES_NONE = "none";
    public static final String PARTICLES_DUST = "dust";
    public static final String PARTICLES_SNOW = "snow";
    public static final double MAX_FOG = 512;

    /** Aucun bloc {@code atmosphere} : rien ne change. */
    public static final Atmosphere NONE = new Atmosphere(SKY_NONE, 0, 0, 0, 0, 0, PARTICLES_NONE, false);

    public boolean isNone() {
        return equals(NONE);
    }

    /** Problèmes de bornes, vide si le bloc est valide. */
    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        if (isNone()) {
            return problems;
        }
        if (!SKY_NONE.equals(sky) && !SKY_PEAKS.equals(sky)) {
            problems.add(Problem.of("dungeon_atmosphere_sky"));
        }
        if (!PARTICLES_NONE.equals(ambientParticles) && !PARTICLES_DUST.equals(ambientParticles)
                && !PARTICLES_SNOW.equals(ambientParticles)) {
            problems.add(Problem.of("dungeon_atmosphere_ambient_particles"));
        }
        if (!(fogStart >= 0 && fogEnd > fogStart && fogEnd <= MAX_FOG)) {
            problems.add(Problem.of("dungeon_atmosphere_fog_start_end", (int) MAX_FOG));
        }
        for (int color : new int[] {fogColor, skyTop, skyHorizon}) {
            if (color < 0 || color > 0xFFFFFF) {
                problems.add(Problem.of("dungeon_atmosphere_color_range"));
                break;
            }
        }
        return problems;
    }

    /** Lit {@code #RRGGBB} ; -1 si le texte n'est pas une couleur (refusé ensuite par {@link #problems()}). */
    public static int color(String text) {
        String t = text == null ? "" : text.strip();
        if (t.length() != 7 || t.charAt(0) != '#') {
            return -1;
        }
        try {
            return Integer.parseInt(t.substring(1), 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }
}
