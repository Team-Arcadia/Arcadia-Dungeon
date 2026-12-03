package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.core.archive.ArchiveNames;

import com.arcadia.dungeon.core.model.Problem;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Écriture d'un plan d'export sur le disque : dossier du datapack et archive zip, posés d'un coup à leur place.
 */
public final class DatapackWriter {

    private DatapackWriter() {}

    // ---------------------------------------------------------------- écriture (hors du thread serveur)

    /**
     * Écrit le dossier du pack (à côté puis remplacé : jamais à moitié écrit) et l'archive. Un dossier existant qui
     * n'est pas un export du mod n'est jamais remplacé.
     */
    public static DatapackExport.Written write(DatapackExport.Plan plan, Path datapacks, Path exports, Path work) throws IOException {
        Path folder = ArchiveNames.inside(datapacks, plan.name());
        if (Files.exists(folder) && !Files.isRegularFile(folder.resolve(DatapackExport.MARKER))) {
            throw new IOException(Problem.of("export_folder_foreign", plan.name()));
        }
        Path temp = ArchiveNames.inside(work, plan.name());
        delete(temp);
        for (Map.Entry<String, byte[]> file : plan.files().entrySet()) {
            Path target = ArchiveNames.inside(temp, file.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, file.getValue());
        }
        for (Map.Entry<String, Path> copy : plan.copies().entrySet()) {
            Path target = ArchiveNames.inside(temp, copy.getKey());
            Files.createDirectories(target.getParent());
            Files.copy(copy.getValue(), target, StandardCopyOption.REPLACE_EXISTING);
        }
        Files.createDirectories(datapacks);
        delete(folder);
        move(temp, folder);
        Files.createDirectories(exports);
        Path zip = ArchiveNames.inside(exports, plan.name() + ".zip");
        Path zipTemp = ArchiveNames.inside(exports, plan.name() + ".zip.tmp");
        try (OutputStream out = Files.newOutputStream(zipTemp); ZipOutputStream zipOut = new ZipOutputStream(out)) {
            List<Path> all;
            try (Stream<Path> walk = Files.walk(folder)) {
                all = walk.filter(Files::isRegularFile).sorted().toList();
            }
            for (Path file : all) {
                zipOut.putNextEntry(new ZipEntry(folder.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, zipOut);
                zipOut.closeEntry();
            }
        }
        move(zipTemp, zip);
        return new DatapackExport.Written(folder, zip, plan.size());
    }

    static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Supprime un dossier préparé par l'export (liens non suivis). */
    static void delete(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        List<Path> all;
        try (Stream<Path> walk = Files.walk(folder)) {
            all = walk.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path path : all) {
            Files.delete(path);
        }
    }
}
