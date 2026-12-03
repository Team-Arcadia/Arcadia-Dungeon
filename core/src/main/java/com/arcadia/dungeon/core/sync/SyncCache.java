package com.arcadia.dungeon.core.sync;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Cache disque adressé par contenu : un fichier {@code <empreinte>.bin} par contenu, relu seulement si son SHA-256
 * est bien celui de son nom. Borné en octets et en nombre de fichiers ; {@link #clean()} retire les plus anciens
 * (date de dernier usage), les fichiers étrangers et les écritures interrompues. Toutes les méthodes font des accès
 * disque : à appeler hors des threads de jeu. Une erreur disque n'est jamais fatale (le contenu est alors redemandé).
 */
public final class SyncCache {

    private static final String SUFFIX = ".bin";
    private static final String TEMP = ".tmp";

    private final Path dir;
    private final long maxBytes;
    private final int maxFiles;

    public SyncCache(Path dir, long maxBytes, int maxFiles) {
        this.dir = dir;
        this.maxBytes = maxBytes;
        this.maxFiles = maxFiles;
    }

    private Path file(String sha) {
        return dir.resolve(sha + SUFFIX);
    }

    /**
     * Contenu d'empreinte {@code sha}, ou {@code null} : absent, plus gros que {@code maxSize}, ou abîmé (le fichier
     * est alors supprimé). Une lecture réussie rafraîchit la date de dernier usage.
     */
    public synchronized byte[] read(String sha, int maxSize) {
        if (!SyncPack.validHex(sha)) {
            return null;
        }
        Path file = file(sha);
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                return null;
            }
            if (Files.size(file) > maxSize) {
                Files.deleteIfExists(file);
                return null;
            }
            byte[] bytes = Files.readAllBytes(file);
            if (!SyncPack.hex(SyncPack.sha(bytes)).equals(sha)) {
                Files.deleteIfExists(file);
                return null;
            }
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
            return bytes;
        } catch (IOException e) {
            return null;
        }
    }

    /** Range un contenu sous son empreinte (écriture puis renommage) ; faux s'il est trop gros ou si le disque refuse. */
    public synchronized boolean write(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > maxBytes) {
            return false;
        }
        String sha = SyncPack.hex(SyncPack.sha(bytes));
        Path file = file(sha);
        try {
            Files.createDirectories(dir);
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) == bytes.length) {
                Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
                return true;
            }
            Path temp = dir.resolve(sha + TEMP);
            Files.write(temp, bytes);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Résultat d'un nettoyage. */
    public record Cleaned(int kept, long keptBytes, int removed) {}

    private record Kept(Path file, long size, long used) {}

    /**
     * Nettoie le dossier : tout fichier qui n'est pas un {@code <empreinte>.bin} part (jamais un sous-dossier), puis
     * les contenus les plus anciens tant que les bornes sont dépassées.
     */
    public synchronized Cleaned clean() {
        if (!Files.isDirectory(dir)) {
            return new Cleaned(0, 0, 0);
        }
        List<Kept> kept = new ArrayList<>();
        int removed = 0;
        try (Stream<Path> list = Files.list(dir)) {
            for (Path file : (Iterable<Path>) list::iterator) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                String name = file.getFileName().toString();
                boolean ours = name.endsWith(SUFFIX)
                        && SyncPack.validHex(name.substring(0, name.length() - SUFFIX.length()));
                if (!ours) {
                    if (delete(file)) {
                        removed++;
                    }
                    continue;
                }
                kept.add(new Kept(file, Files.size(file), Files.getLastModifiedTime(file).toMillis()));
            }
        } catch (IOException e) {
            return new Cleaned(kept.size(), 0, removed);
        }
        kept.sort(Comparator.comparingLong(Kept::used).thenComparing(k -> k.file().getFileName().toString()));
        long bytes = 0;
        for (Kept k : kept) {
            bytes += k.size();
        }
        int count = kept.size();
        for (Kept k : kept) {
            if (bytes <= maxBytes && count <= maxFiles) {
                break;
            }
            if (delete(k.file())) {
                removed++;
            }
            bytes -= k.size();
            count--;
        }
        return new Cleaned(count, bytes, removed);
    }

    private static boolean delete(Path file) {
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            return false;
        }
    }
}
