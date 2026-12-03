package com.arcadia.dungeon.core.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Jeton d'accès du serveur de pilotage : tiré au hasard, gardé dans son fichier d'une activation à l'autre (l'assistant
 * n'a pas à être rebranché à chaque relance), remplacé seulement sur demande, comparé en temps constant.
 */
public final class McpToken {

    /** Octets d'aléa d'un jeton (64 caractères hexadécimaux). */
    public static final int BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private McpToken() {}

    public static String generate() {
        byte[] raw = new byte[BYTES];
        RANDOM.nextBytes(raw);
        StringBuilder out = new StringBuilder(BYTES * 2);
        for (byte b : raw) {
            out.append(HEX[b >> 4 & 15]).append(HEX[b & 15]);
        }
        return out.toString();
    }

    /** Vrai pour un jeton au format attendu : 64 chiffres hexadécimaux en minuscules. */
    public static boolean valid(String token) {
        if (token == null || token.length() != BYTES * 2) {
            return false;
        }
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if ((c < '0' || c > '9') && (c < 'a' || c > 'f')) {
                return false;
            }
        }
        return true;
    }

    /** Jeton du fichier s'il est valide ; sinon un jeton neuf, écrit dans le fichier. */
    public static String loadOrCreate(Path file) throws IOException {
        if (Files.isRegularFile(file) && Files.size(file) <= 256) {
            // Octets lus tels quels : un BOM ou un octet non ASCII (fichier retouché à la main) donne un jeton
            // invalide, donc un jeton neuf, jamais une exception qui empêcherait le serveur de démarrer.
            String saved = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1).trim();
            if (valid(saved)) {
                tighten(file);
                return saved;
            }
        }
        return regenerate(file);
    }

    /** Tire un jeton neuf et l'écrit dans le fichier : l'ancien ne vaut plus rien. */
    public static String regenerate(Path file) throws IOException {
        String token = generate();
        write(file, token);
        return token;
    }

    /** Écriture atomique ; sous les systèmes qui le permettent, le fichier n'est lisible que par son propriétaire. */
    private static void write(Path file, String token) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.deleteIfExists(temp);
        try {
            // Créé d'emblée lisible par son seul propriétaire : jamais de fenêtre avec les droits par défaut.
            Files.createFile(temp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } catch (UnsupportedOperationException e) {
            // Windows : les droits du dossier du profil s'appliquent.
        }
        Files.writeString(temp, token, StandardCharsets.US_ASCII);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Resserre les droits d'un fichier de jeton déjà en place (créé par une version plus ancienne, ou copié). */
    private static void tighten(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException e) {
            // Windows, ou fichier d'un autre propriétaire : le jeton reste utilisable tel quel.
        }
    }

    /**
     * Vrai si l'en-tête {@code Authorization} porte exactement {@code Bearer <jeton>}. Les deux valeurs sont
     * hachées avant d'être comparées : la durée ne dépend ni de la longueur ni du contenu de ce qui est présenté.
     */
    public static boolean matches(String expected, String authorization) {
        if (expected == null || expected.isEmpty() || authorization == null) {
            return false;
        }
        String given = authorization.regionMatches(true, 0, "Bearer ", 0, 7) ? authorization.substring(7).trim() : "\0";
        return MessageDigest.isEqual(digest(expected), digest(given));
    }

    private static byte[] digest(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
