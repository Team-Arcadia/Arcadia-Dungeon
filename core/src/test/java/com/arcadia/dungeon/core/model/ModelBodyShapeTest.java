package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyParser;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.sanctuary.NpcLook;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Échelle et boîte de collision : bornes, champs du fichier, réservées aux modèles personnalisés. */
class ModelBodyShapeTest {

    private static final String CUSTOM = "sf_body_test";
    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";

    private static EnemyDefinition enemy(String model, BodyShape body) {
        return new EnemyDefinition(SOLDIER, 26, 4, 2, 0.26, 0, 24, List.of(), 5, 1, model, body);
    }

    private static String json(EnemyDefinition enemy) {
        return EnemyWriter.write(enemy);
    }

    @Test
    void boundsAreChecked() {
        assertTrue(ModelLimits.custom(CUSTOM));
        assertNull(new BodyShape(1.5, 0.9, 2.4).problem());
        assertNull(BodyShape.NONE.problem());
        assertNotNull(new BodyShape(0.1, 0, 0).problem());
        assertNotNull(new BodyShape(9, 0, 0).problem());
        assertNotNull(new BodyShape(1, 0.05, 0).problem());
        assertNotNull(new BodyShape(1, 0, 40).problem());
        assertNotNull(new BodyShape(Double.NaN, 0, 0).problem());
    }

    @Test
    void anEnemyKeepsItsBodyThroughTheFile() {
        EnemyDefinition back = EnemyParser.parse(SOLDIER, json(enemy(CUSTOM, new BodyShape(1.5, 0.9, 2.4))));
        assertEquals(CUSTOM, back.model());
        assertEquals(new BodyShape(1.5, 0.9, 2.4), back.body());
        String plain = json(enemy("", null));
        assertFalse(plain.contains("scale") || plain.contains("box_"));
        assertTrue(EnemyParser.parse(SOLDIER, plain).body().isDefault());
    }

    @Test
    void aBodyNeedsACustomModel() {
        assertThrows(DataException.class, () -> EnemyParser.parse(SOLDIER, json(enemy("", new BodyShape(2, 0, 0)))));
        assertThrows(DataException.class, () -> EnemyParser.parse(SOLDIER,
                json(enemy("peaks_squire", new BodyShape(1, 1, 0)))));
        assertThrows(DataException.class, () -> EnemyParser.parse(SOLDIER,
                json(enemy(CUSTOM, new BodyShape(1, 1, 0))).replace("\"box_width\":1.0", "\"box_width\":99")));
        assertTrue(enemy(CUSTOM, new BodyShape(2, 0, 0)).withModel("").body().isDefault());
    }

    @Test
    void aCharacterLookIsStrict() {
        NpcLook look = NpcLook.parse("merchant", "{\"schema_version\":1,\"model\":\"" + CUSTOM
                + "\",\"scale\":1.25,\"box_width\":1,\"box_height\":2.5}");
        assertEquals(CUSTOM, look.model());
        assertEquals(new BodyShape(1.25, 1, 2.5), look.body());
        assertEquals(look, NpcLook.parse("merchant", new Gson().toJson(look.toJson())));
        assertEquals(look, NpcLook.parse("merchant", look.formJson()));
        assertTrue(NpcLook.parse("merchant", NpcLook.origin("merchant").formJson()).isDefault());
        assertThrows(DataException.class, () -> NpcLook.parse("blacksmith", "{\"schema_version\":1}"));
        assertThrows(DataException.class, () -> NpcLook.parse("merchant",
                "{\"schema_version\":1,\"model\":\"Bad Name\"}"));
        assertThrows(DataException.class, () -> NpcLook.parse("merchant",
                "{\"schema_version\":1,\"model\":\"\",\"scale\":2}"));
        assertThrows(DataException.class, () -> NpcLook.parse("merchant",
                "{\"schema_version\":1,\"model\":\"" + CUSTOM + "\",\"scale\":40}"));
        assertThrows(DataException.class, () -> NpcLook.parse("merchant", "x".repeat(600)));
    }
}
