package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxEffectWriter;
import com.arcadia.dungeon.core.json.DataException;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Export et import d'un effet en fichier, dans un seul dossier du jeu ({@code <jeu>/arcadia_fx/}) : aucun chemin libre,
 * le nom du fichier est assaini en identifiant ({@link FxEffectLimits#sanitizeId}), la taille bornée, le contenu relu
 * en entier ({@link FxEffectJson#check}) puis la composition vérifiée avant de devenir un brouillon. Les fichiers
 * sont petits et lus sur action de l'utilisateur, jamais par image.
 */
public final class AtelierFxFiles {

    static final String FOLDER = "arcadia_fx";
    /** Fichiers proposés à l'import au plus. */
    static final int MAX_LISTED = 64;

    private AtelierFxFiles() {}

    /** Exporte l'effet ouvert de l'écran. */
    public static Result exportOpen(AtelierScreen s) {
        AtelierFxSession.Draft d = s.fx.draft();
        return export(d.id, d.effect());
    }

    /** Résultat : identifiant obtenu, ou problème (clé traduisible ou message) si {@code ok} est faux. */
    public record Result(boolean ok, String value) {}

    public static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve(FOLDER).toAbsolutePath().normalize();
    }

    /** Écrit l'effet sous {@code <dossier>/<id>.json} après relecture complète. */
    public static Result export(String id, FxEffect effect) {
        String name = FxEffectLimits.sanitizeId(id);
        if (name.isEmpty()) {
            return new Result(false, "fx_bad_name");
        }
        byte[] json = FxEffectWriter.bytes(effect);
        String problem = FxEffectJson.check(json);
        if (!problem.isEmpty()) {
            return new Result(false, problem);
        }
        try {
            Path dir = folder();
            Files.createDirectories(dir);
            AtelierIo.write(dir.resolve(name + ".json"), json);
            return new Result(true, name);
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("atelier fx event=export_failed id={} : {}", name, e.getMessage());
            return new Result(false, "fx_io");
        }
    }

    /** Noms (sans extension, assainis) des fichiers d'effet du dossier, triés, {@value #MAX_LISTED} au plus. */
    public static List<String> list() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder())) {
            files.filter(f -> Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)).forEach(f -> {
                String file = f.getFileName().toString();
                if (file.endsWith(".json")) {
                    String id = FxEffectLimits.sanitizeId(file.substring(0, file.length() - 5));
                    if (id.equals(file.substring(0, file.length() - 5)) && !out.contains(id)) {
                        out.add(id);
                    }
                }
            });
        } catch (IOException e) {
            // Dossier absent : rien à importer.
        }
        out.sort(null);
        return out.size() > MAX_LISTED ? List.copyOf(out.subList(0, MAX_LISTED)) : out;
    }

    /**
     * Relit {@code <dossier>/<name>.json} ({@code name} assaini, aucun chemin), valide tout et l'ouvre en brouillon
     * sous un nom libre ({@code name}, sinon {@code name_2}, {@code name_3}…).
     */
    public static Result importFile(String name) {
        String id = FxEffectLimits.sanitizeId(name);
        if (id.isEmpty() || !id.equals(name)) {
            return new Result(false, "fx_bad_name");
        }
        Path dir = folder();
        Path file = dir.resolve(id + ".json").normalize();
        FxEffect effect;
        try {
            if (!file.getParent().equals(dir) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                return new Result(false, "fx_import_missing");
            }
            if (Files.size(file) > FxEffectLimits.MAX_JSON_BYTES) {
                return new Result(false, "fx_too_big");
            }
            byte[] json = Files.readAllBytes(file);
            String problem = FxEffectJson.check(json);
            if (!problem.isEmpty()) {
                return new Result(false, problem);
            }
            effect = FxEffectJson.parse(json);
        } catch (IOException | DataException e) {
            return new Result(false, e instanceof DataException d ? d.getMessage() : "fx_io");
        }
        String free = id;
        List<String> taken = AtelierFxSession.ids();
        for (int k = 2; taken.contains(free); k++) {
            String suffix = "_" + k;
            free = id.substring(0, Math.min(id.length(), FxEffectLimits.MAX_ID - suffix.length())) + suffix;
        }
        String problem = AtelierFxCompose.composition(free, effect);
        if (!problem.isEmpty()) {
            return new Result(false, problem);
        }
        AtelierFxSession.create(free, effect);
        return new Result(true, free);
    }
}
