package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.ui.DockLayout;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Réglages d'interface de l'Atelier, gardés d'une séance à l'autre dans
 * {@code config/arcadia_dungeon/atelier/prefs.json} : largeurs des barres latérales, hauteur de la ligne de temps,
 * hauteur du panneau du haut de chaque barre, disposition des panneaux par mode et dispositions nommées, échelle d'interface, espace des poignées et touches
 * réassignées. Lu une fois (petit fichier), écrit hors du fil de rendu, par fichier temporaire.
 */
final class AtelierPrefs {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static AtelierPrefs instance;

    int left = 140;
    int right = 150;
    int dock = 120;
    /** Hauteur voulue du panneau du haut, par mode puis par côté (0 : hauteur par défaut). */
    int[][] top = new int[AtelierDock.MODES][2];
    /** Disposition des panneaux de chaque mode (texte de {@code DockLayout}) ; {@code null} : le préréglage. */
    String[] layouts = new String[AtelierDock.MODES];
    /** Dispositions enregistrées sous un nom (au plus 12). */
    Map<String, String> named = new LinkedHashMap<>();
    /** Échelle d'interface en pixels réels par pixel d'interface ; 0 : automatique. */
    int scale;
    /** Espace des poignées : 0 global, 1 local. */
    int space;
    /** Touches réassignées : identifiant d'action vers « touche:modificateurs ». */
    Map<String, String> keys = new LinkedHashMap<>();
    /** Caméra de chaque modèle à la fermeture : yaw, pitch, distance, cible x y z, orthographique (1) ; au plus 64. */
    Map<String, float[]> cams = new LinkedHashMap<>();
    /** Précision de la cuisson des courbes Bézier à l'export Bedrock : 0 fine, 1 normale, 2 légère. */
    int bake = 1;

    static final double[] BAKE = {0.01, com.arcadia.dungeon.core.anim.BezierBake.DEFAULT_TOLERANCE, 0.2};

    double bakeTolerance() {
        return BAKE[Math.max(0, Math.min(2, bake))];
    }

    static final int MAX_CAMS = 64;

    /** Garde la caméra d'un modèle ; les plus anciennes partent au-delà de {@link #MAX_CAMS}. */
    void camera(String id, AtelierView.Camera c) {
        cams.remove(id);
        cams.put(id, new float[] {c.yaw, c.pitch, c.dist, c.tx, c.ty, c.tz, c.ortho ? 1 : 0});
        while (cams.size() > MAX_CAMS) {
            cams.remove(cams.keySet().iterator().next());
        }
        save();
    }

    /** Remet la caméra gardée d'un modèle ; faux s'il n'y en a pas. */
    boolean restore(String id, AtelierView.Camera c) {
        float[] v = cams.get(id);
        if (v == null || v.length != 7) {
            return false;
        }
        for (float f : v) {
            if (!Float.isFinite(f)) {
                return false;
            }
        }
        c.yaw = v[0];
        c.pitch = Math.max(-90, Math.min(90, v[1]));
        c.dist = Math.max(AtelierView.Camera.MIN_DIST, Math.min(40, v[2]));
        c.tx = Math.max(-64, Math.min(64, v[3]));
        c.ty = Math.max(-64, Math.min(64, v[4]));
        c.tz = Math.max(-64, Math.min(64, v[5]));
        c.ortho = v[6] != 0;
        return true;
    }

    static AtelierPrefs get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    /** Revient aux réglages par défaut et les enregistre. */
    static void reset() {
        instance = new AtelierPrefs();
        instance.save();
    }

    private static Path file() {
        return AtelierClient.dir("").resolve("prefs.json");
    }

    private static AtelierPrefs load() {
        try {
            Path file = file();
            if (Files.isRegularFile(file) && Files.size(file) < 65536) {
                AtelierPrefs read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), AtelierPrefs.class);
                if (read != null) {
                    read.repair();
                    return read;
                }
            }
        } catch (Exception e) {
            // Fichier illisible : réglages par défaut, il sera réécrit.
        }
        return new AtelierPrefs();
    }

    /** Relit les réglages du disque à la prochaine demande (auto-test : fichier abîmé exprès). */
    static void forget() {
        AtelierIo.flush();
        instance = null;
    }

    /** Remet dans les bornes ce qui vient du disque. */
    private void repair() {
        left = Math.max(96, Math.min(320, left));
        right = Math.max(110, Math.min(320, right));
        dock = Math.max(64, Math.min(400, dock));
        scale = Math.max(0, Math.min(8, scale));
        space = space == 1 ? 1 : 0;
        // Chaque rangée est vérifiée : une seule rangée absente ou trop courte ferait planter le préréglage.
        int[][] heights = new int[AtelierDock.MODES][2];
        for (int i = 0; top != null && i < Math.min(AtelierDock.MODES, top.length); i++) {
            for (int j = 0; top[i] != null && j < Math.min(2, top[i].length); j++) {
                heights[i][j] = Math.max(0, Math.min(4000, top[i][j]));
            }
        }
        top = heights;
        if (layouts == null || layouts.length != AtelierDock.MODES) {
            layouts = java.util.Arrays.copyOf(layouts == null ? new String[0] : layouts, AtelierDock.MODES);
        }
        for (int i = 0; i < AtelierDock.MODES; i++) {
            if (layouts[i] != null && layouts[i].length() > DockLayout.MAX_TEXT) {
                layouts[i] = null;
            }
        }
        Map<String, String> kept = new LinkedHashMap<>();
        if (named != null) {
            for (Map.Entry<String, String> e : named.entrySet()) {
                if (kept.size() < AtelierDock.MAX_NAMED && e.getKey() != null && e.getKey().matches(AtelierDock.NAME)
                        && e.getValue() != null && e.getValue().length() <= DockLayout.MAX_TEXT) {
                    kept.put(e.getKey(), e.getValue());
                }
            }
        }
        named = kept;
        if (keys == null) {
            keys = new LinkedHashMap<>();
        }
        bake = Math.max(0, Math.min(2, bake));
        if (cams == null) {
            cams = new LinkedHashMap<>();
        }
        while (cams.size() > MAX_CAMS) {
            cams.remove(cams.keySet().iterator().next());
        }
    }

    /** Écrit les réglages hors du fil de rendu. */
    void save() {
        String json = GSON.toJson(this);
        // File ordonnée de l'Atelier : deux enregistrements rapprochés s'écrivent dans l'ordre demandé.
        AtelierIo.later(() -> {
            try {
                AtelierIo.write(file(), json.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                // Réglages de confort : une écriture ratée ne gêne pas l'édition.
            }
        });
    }
}
