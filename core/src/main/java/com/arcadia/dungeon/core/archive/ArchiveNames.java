package com.arcadia.dungeon.core.archive;

import com.arcadia.dungeon.core.model.Problem;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Noms sûrs pour l'export en datapack : nom du pack (dossier et archive), espace de noms, chemins lus dans une
 * archive. Tout nom refusé l'est entier : rien n'est « réparé » en silence, sauf la casse.
 */
public final class ArchiveNames {

    public static final int MAX_NAME = 48;
    public static final int MAX_NAMESPACE = 32;
    public static final int MAX_ENTRY = 256;

    private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9_-]{0," + (MAX_NAME - 1) + "}");
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_][a-z0-9_.-]{0," + (MAX_NAMESPACE - 1) + "}");
    private static final Pattern ENTRY = Pattern.compile("[a-z0-9_./-]{1," + MAX_ENTRY + "}");
    /** Noms réservés : datapack de l'éditeur, packs du jeu, noms de périphériques de Windows. */
    private static final Set<String> RESERVED = Set.of("arcadia_dungeon_kits", "vanilla", "mod_resources", "file",
            "con", "prn", "aux", "nul", "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9", "lpt1",
            "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9");

    private ArchiveNames() {}

    /** Nom de pack accepté (en minuscules), ou {@code null} : lettres, chiffres, {@code _} et {@code -}, 48 au plus. */
    public static String packName(String raw) {
        if (raw == null) {
            return null;
        }
        String name = raw.strip().toLowerCase(Locale.ROOT);
        return NAME.matcher(name).matches() && !RESERVED.contains(name) ? name : null;
    }

    /** Espace de noms accepté, ou {@code null} ; {@code minecraft} est refusé. */
    public static String namespace(String raw) {
        if (raw == null) {
            return null;
        }
        String ns = raw.strip().toLowerCase(Locale.ROOT);
        if (!NAMESPACE.matcher(ns).matches() || ns.contains("..") || ns.equals("minecraft")) {
            return null;
        }
        return ns;
    }

    /**
     * Chemin d'un fichier dans un datapack lu (archive, dossier) : relatif, sans {@code ..}, sans racine, en
     * minuscules ASCII. Vrai s'il peut être lu.
     */
    public static boolean safeEntry(String path) {
        if (path == null || !ENTRY.matcher(path).matches() || path.startsWith("/") || path.contains("//")) {
            return false;
        }
        for (String part : path.split("/")) {
            if (part.equals("..") || part.equals(".")) {
                return false;
            }
        }
        return true;
    }

    /** {@code base/child}, refusé s'il sortirait de {@code base}. */
    public static Path inside(Path base, String child) {
        Path root = base.toAbsolutePath().normalize();
        Path resolved = root.resolve(child).normalize();
        if (!resolved.startsWith(root) || resolved.equals(root)) {
            throw new IllegalArgumentException(Problem.of("archive_path_outside", child));
        }
        return resolved;
    }
}
