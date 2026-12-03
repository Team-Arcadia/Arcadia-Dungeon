package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.Skeleton;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Bibliothèque de poses d'un modèle ({@code config/…/atelier/poses/<id>/<nom>.json}) : lister, enregistrer la pose
 * de la tête de lecture, l'appliquer en clés, la retirer. Toute lecture et écriture passe par la file de fichiers de
 * l'atelier (jamais sur le fil de rendu) ; les rappels arrivent sur le fil du client. Noms {@code [a-z0-9_]},
 * {@value #MAX_POSES} poses au plus par modèle.
 */
public final class AtelierPoseLibrary {

    private final AtelierAnimClip ed;
    private final AtelierAnimPose owner;

    AtelierPoseLibrary(AtelierAnimClip ed, AtelierAnimPose owner) {
        this.ed = ed;
        this.owner = owner;
    }

    /** Poses gardées au plus par modèle dans la bibliothèque. */
    static final int MAX_POSES = 200;
    /** Nom d'une pose de la bibliothèque (nom de fichier sans extension). */
    static final java.util.regex.Pattern POSE_NAME = java.util.regex.Pattern.compile("[a-z0-9_]{1,48}");

    /** Nom de pose admis : {@code [a-z0-9_]{1,48}}, hors noms que Windows réserve à un périphérique (nul, con, com1…). */
    public static boolean validPose(String name) {
        return name != null && POSE_NAME.matcher(name).matches()
                && !com.arcadia.dungeon.core.model.ModelLimits.reservedName(name);
    }

    private Path poseFolder() {
        return AtelierClient.dir("poses").resolve(ed.doc.id);
    }

    /** Noms des poses de la bibliothèque, lus hors du fil de rendu ; {@code done} reçoit la liste triée. */
    public void listPoses(java.util.function.Consumer<List<String>> done) {
        Path folder = poseFolder();
        ed.files.job(() -> names(folder), done);
    }

    private static List<String> names(Path folder) {
        List<String> out = new ArrayList<>();
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.list(folder)) {
                files.limit(MAX_POSES * 2L).map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                        .map(n -> n.substring(0, n.length() - 5)).filter(AtelierPoseLibrary::validPose)
                        .sorted().limit(MAX_POSES).forEach(out::add);
            } catch (IOException ignored) {
                // Dossier illisible : bibliothèque vide.
            }
        }
        return out;
    }

    /**
     * Range la pose à la tête de lecture sous {@code name} (remplace une pose du même nom). {@code done} (fil du
     * client) reçoit vrai si le fichier est écrit, faux si le nom est invalide ou la bibliothèque pleine.
     */
    public void savePose(String name, java.util.function.Consumer<Boolean> done) {
        if (!validPose(name)) {
            ed.screen.say("anim.pose_bad", AtelierTheme.TEXT_DIM, String.valueOf(name));
            if (done != null) {
                done.accept(false);
            }
            return;
        }
        Skeleton sk = owner.skeleton();
        float[] pose = owner.pose(ed.playhead);
        JsonObject root = new JsonObject();
        for (int b = 0; b < sk.size(); b++) {
            JsonArray a = new JsonArray();
            boolean any = false;
            for (int ch = 0; ch < 9; ch++) {
                a.add(pose[b * 9 + ch]);
                any |= Math.abs(pose[b * 9 + ch] - (ch >= 6 ? 1 : 0)) > 1.0e-3;
            }
            if (any) {
                root.add(sk.names[b], a);
            }
        }
        String text = root.toString();
        Path folder = poseFolder();
        Path file = folder.resolve(name + ".json");
        ed.files.<Boolean>job(() -> {
            if (!Files.isRegularFile(file) && names(folder).size() >= MAX_POSES) {
                return false;
            }
            AtelierAnimFiles.write(file, text);
            return Files.isRegularFile(file);
        }, ok -> {
            boolean written = Boolean.TRUE.equals(ok);
            ed.screen.say(written ? "anim.pose_saved" : "anim.pose_bad", written ? AtelierTheme.SUCCESS
                    : AtelierTheme.TEXT_DIM, name);
            if (done != null) {
                done.accept(written);
            }
        });
    }

    /** Retire une pose de la bibliothèque (hors du fil de rendu) ; {@code done} reçoit vrai si elle existait. */
    public void deletePose(String name, java.util.function.Consumer<Boolean> done) {
        if (!validPose(name)) {
            if (done != null) {
                done.accept(false);
            }
            return;
        }
        Path file = poseFolder().resolve(name + ".json");
        ed.files.<Boolean>job(() -> {
            try {
                return Files.deleteIfExists(file);
            } catch (IOException e) {
                return false;
            }
        }, ok -> {
            if (done != null) {
                done.accept(Boolean.TRUE.equals(ok));
            }
        });
    }

    /** Pose de la bibliothèque, lue hors du fil de rendu, clés posées à son arrivée ; {@code done} (fil du client) reçoit vrai si les clés sont posées. */
    public void loadPose(String name, java.util.function.Consumer<Boolean> done) {
        if (!validPose(name)) {
            ed.screen.say("anim.pose_bad", AtelierTheme.TEXT_DIM, String.valueOf(name));
            if (done != null) {
                done.accept(false);
            }
            return;
        }
        Path file = poseFolder().resolve(name + ".json").normalize();
        if (!file.startsWith(AtelierClient.dir("poses"))) {
            ed.screen.say("anim.pose_bad", AtelierTheme.TEXT_DIM, name);
            if (done != null) {
                done.accept(false);
            }
            return;
        }
        ed.files.<Map<String, float[]>>job(() -> {
            try {
                if (!Files.isRegularFile(file) || Files.size(file) > 256 * 1024) {
                    return null;
                }
                Map<String, float[]> read = new java.util.LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> e : JsonParser.parseString(Files.readString(file))
                        .getAsJsonObject().entrySet()) {
                    JsonArray a = e.getValue().getAsJsonArray();
                    float[] values = new float[Math.min(9, a.size())];
                    for (int ch = 0; ch < values.length; ch++) {
                        values[ch] = a.get(ch).getAsFloat();
                    }
                    read.put(e.getKey(), values);
                }
                return read;
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }, read -> {
            if (read == null) {
                ed.screen.say("anim.pose_bad", AtelierTheme.TEXT_DIM, name);
                if (done != null) {
                    done.accept(false);
                }
                return;
            }
            Skeleton sk = owner.skeleton();
            float[] pose = sk.neutral();
            for (Map.Entry<String, float[]> e : read.entrySet()) {
                int b = sk.index(e.getKey());
                for (int ch = 0; b >= 0 && ch < e.getValue().length; ch++) {
                    float v = e.getValue()[ch];
                    pose[b * 9 + ch] = Float.isFinite(v) ? v : pose[b * 9 + ch];
                }
            }
            ed.push();
            owner.writePose(pose, new ArrayList<>(read.keySet()));
            ed.changed(true);
            ed.screen.say("anim.pose_loaded", AtelierTheme.TEXT_DIM, name);
            if (done != null) {
                done.accept(true);
            }
        });
    }
}
