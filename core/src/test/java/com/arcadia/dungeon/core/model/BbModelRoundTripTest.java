package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Aller-retour avec tous les {@code art/blockbench/*.bbmodel} du dépôt, et modèles par défaut livrés. */
class BbModelRoundTripTest {

    private static final Path ART = Path.of(System.getProperty("arcadia.testArt"));
    private static final Path MODELS = Path.of(System.getProperty("arcadia.testModels"));

    private static List<Path> files() throws IOException {
        try (Stream<Path> stream = Files.list(ART)) {
            return stream.filter(p -> p.getFileName().toString().endsWith(".bbmodel")).sorted().toList();
        }
    }

    @Test
    void everyRepositoryFileRoundTrips() throws IOException {
        List<Path> files = files();
        assertTrue(files.size() >= 43, "fichiers trouvés : " + files.size());
        int cubes = 0;
        for (Path file : files) {
            String name = file.getFileName().toString();
            BbModel.Imported first = BbModel.read(Files.readAllBytes(file));
            assertTrue(ModelValidator.valid(first.model()), name + " : " + ModelValidator.problems(first.model()));
            assertTrue(first.model().cubeCount() > 0, name + " : aucun cube lu");
            cubes += first.model().cubeCount();
            // bbmodel -> modèle -> bbmodel -> modèle : rien ne bouge, texture comprise.
            String written = BbModel.write(first.name(), first.model(), first.texture());
            BbModel.Imported second = BbModel.read(written);
            assertEquals(first.model(), second.model(), name);
            assertEquals(first.name(), second.name(), name);
            assertArrayEquals(first.texture(), second.texture(), name);
            assertEquals(written, BbModel.write(second.name(), second.model(), second.texture()), name);
            // modèle -> JSON du mod -> modèle.
            assertEquals(first.model(), ModelJson.parse(ModelJson.write(first.model())), name);
            if (first.texture() != null) {
                int[] size = ModelLimits.pngSize(first.texture());
                assertNotNull(size, name + " : texture embarquée illisible");
                assertEquals(first.model().textureWidth(), size[0], name);
            }
        }
        assertTrue(cubes > 2000, "cubes lus : " + cubes);
    }

    @Test
    void shippedDefaultsMatchTheirSource() throws IOException {
        for (String id : ModelLimits.IDS) {
            Path data = MODELS.resolve(id + ".json");
            assertTrue(Files.exists(data), "modèle par défaut absent : " + id
                    + " (python tools/models/export_model_json.py)");
            ModelDefinition shipped = ModelJson.parse(Files.readAllBytes(data));
            ModelDefinition source = BbModel.read(Files.readAllBytes(ART.resolve(id + ".bbmodel"))).model();
            assertEquals(source, shipped, id + " : donnée et source du modélisateur diffèrent");
        }
        try (Stream<Path> stream = Files.list(MODELS)) {
            assertEquals(ModelLimits.IDS.size(), stream.count(), "un fichier par modèle remplaçable, pas plus");
        }
    }

    @Test
    void hostileFilesAreRefused() {
        assertThrows(DataException.class, () -> BbModel.read("pas du json"));
        assertThrows(DataException.class, () -> BbModel.read("[1, 2]"));
        assertThrows(DataException.class, () -> BbModel.read(new byte[BbModel.MAX_FILE_BYTES + 1]));
        assertThrows(DataException.class, () -> BbModel.read("{\"elements\": 3, \"outliner\": [{\"name\": 4, "
                + "\"children\": [{\"origin\": \"x\", \"children\": {}}], \"origin\": [\"a\", 1, 2]}]}"));
        // Groupes imbriqués sans fin : refus, pas de débordement.
        String deep = "{\"outliner\": [" + "{\"name\": \"a\", \"children\": [".repeat(500) + "]}".repeat(500) + "]}";
        assertThrows(DataException.class, () -> BbModel.read(deep));
        // Fichier vide de sens mais bien formé : modèle sans os, refusé ensuite par le validateur.
        assertTrue(!ModelValidator.valid(BbModel.read("{}").model()));
    }
}
