package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.creator.CreatorAssembly;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le kit à actes « peaks » dans les outils : la réécriture des marqueurs par l'éditeur ({@link KitManifest#withMarkers})
 * garde actes, raccords interdits et champs d'acte des pièces (l'export en datapack copie ce fichier tel quel) ; le
 * Créateur en mode seed rend le plan du vrai assembleur à actes, et refuse proprement le mode manuel.
 */
class PeaksToolingTest {

    private static String text() throws IOException {
        return Files.readString(Path.of(System.getProperty("arcadia.testData"), "dungeon_kit", "peaks.json"));
    }

    @Test
    void editorRewriteKeepsActs() throws IOException {
        JsonObject manifest = JsonParser.parseString(text()).getAsJsonObject();
        Kit before = KitParser.parse(text());
        PieceDefinition shaft = before.piece("great_shaft");
        JsonObject after = KitManifest.withMarkers(manifest, "great_shaft", shaft.markers());
        assertEquals(manifest.get("acts"), after.get("acts"));
        assertEquals(manifest.get("forbidden_links"), after.get("forbidden_links"));
        for (int i = 0; i < manifest.getAsJsonArray("pieces").size(); i++) {
            JsonObject a = manifest.getAsJsonArray("pieces").get(i).getAsJsonObject();
            JsonObject b = after.getAsJsonArray("pieces").get(i).getAsJsonObject();
            for (String field : List.of("id", "act", "slot", "style", "group", "directed")) {
                JsonElement x = a.get(field);
                assertEquals(x, b.get(field), a.get("id") + " : " + field);
            }
        }
        Kit reread = KitParser.parse(KitManifest.format(after));
        assertEquals(before.acts(), reread.acts());
        assertEquals(DungeonAssembler.assemble(before, 7).describe(), DungeonAssembler.assemble(reread, 7).describe());
    }

    @Test
    void creatorSeedModeUsesActs() throws IOException {
        Kit kit = KitParser.parse(text());
        for (long seed : new long[] {1, 2, 3}) {
            CreatorSpec spec = new CreatorSpec("arcadia_dungeon:peaks", CreatorSpec.Mode.SEED, seed, 0, 0, 0, "", "",
                    List.of());
            assertTrue(spec.problems(kit).isEmpty(), spec.problems(kit).toString());
            Layout layout = CreatorAssembly.layout(kit, spec, 0);
            assertEquals(DungeonAssembler.assemble(kit, seed).describe(), layout.describe());
            assertFalse(layout.acts().isEmpty(), "actes du plan");
            assertEquals(4, layout.actOf(layout.pieces().indexOf(layout.boss())), "le boss est au dernier acte");
        }
    }

    @Test
    void creatorManualModeIsRefusedWithActs() throws IOException {
        Kit kit = KitParser.parse(text());
        CreatorSpec spec = new CreatorSpec("arcadia_dungeon:peaks", CreatorSpec.Mode.MANUAL, 1, 0, 0, 0, "", "",
                List.of());
        assertTrue(spec.problems(kit).stream().anyMatch(p -> p.contains("cr_manual_acts")), spec.problems(kit).toString());
        GenerationException e = assertThrows(GenerationException.class, () -> CreatorAssembly.layout(kit, spec, 0));
        assertTrue(e.getMessage().contains("cr_manual_acts"));
    }
}
