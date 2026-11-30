package com.arcadia.dungeon.core.admin;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestParser;
import com.arcadia.dungeon.core.quest.QuestWriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldOverridesTest {

    private static final String DUNGEON = "{\"schema_version\":1,\"kind\":\"daily\",\"weight\":7,"
            + "\"title\":\"Descente éclair\",\"description\":\"Finir %s fois le sanctuaire\","
            + "\"objective\":{\"type\":\"dungeon\",\"target\":\"a:sanctum\",\"count\":2,\"no_death\":true,"
            + "\"max_minutes\":12,\"min_players\":2},"
            + "\"reward\":{\"coins\":5,\"xp\":9,\"items\":[{\"item\":\"minecraft:bread\",\"count\":3}],\"title\":\"k.t\"}}";

    @Test
    void questsAreWrittenAsTheyAreRead() {
        QuestDefinition quest = QuestParser.parse("a:q", DUNGEON);
        assertEquals("Descente éclair", quest.titleKey());
        assertEquals(quest, QuestParser.parse("a:q", QuestWriter.write(quest)));
        QuestDefinition loot = QuestParser.parse("a:l", "{\"schema_version\":1,\"kind\":\"permanent\",\"title\":\"k\","
                + "\"description\":\"k.d\",\"objective\":{\"type\":\"loot\",\"rarity\":\"epic\"},\"reward\":{\"xp\":1}}");
        assertEquals(loot, QuestParser.parse("a:l", QuestWriter.write(loot)));
    }

    @Test
    void freeTextIsBounded() {
        assertThrows(DataException.class, () -> QuestParser.parse("a:q", DUNGEON.replace("Descente éclair", " x")));
        assertThrows(DataException.class, () -> QuestParser.parse("a:q", DUNGEON.replace("Descente éclair",
                (char) 0xA7 + "cRouge")));
        assertThrows(DataException.class, () -> QuestParser.parse("a:q", DUNGEON.replace("Descente éclair",
                "X".repeat(QuestParser.MAX_TITLE + 1))));
    }

    @Test
    void documentRoundTrip() {
        WorldOverrides overrides = new WorldOverrides();
        overrides.resetHour(4);
        overrides.dailyCount(2);
        overrides.nextGeneration();
        assertTrue(overrides.putQuest(QuestParser.parse("a:q", DUNGEON)));
        assertTrue(overrides.deleteQuest("a:old", true));
        assertTrue(overrides.putLine(new WorldOverrides.LineRef("a:merchant", "menu", 1), "Bonjour !"));
        WorldOverrides.Loaded loaded = WorldOverrides.parse(overrides.write());
        assertTrue(loaded.problems().isEmpty(), loaded.problems().toString());
        WorldOverrides read = loaded.overrides();
        assertEquals(4, read.resetHour());
        assertEquals(2, read.dailyCount());
        assertEquals(1, read.generation());
        assertEquals(overrides.quests(), read.quests());
        assertEquals(overrides.removed(), read.removed());
        assertEquals(overrides.lines(), read.lines());
        assertTrue(read.restoreQuest("a:old"));
        assertFalse(read.restoreQuest("a:old"));
        assertTrue(read.putLine(new WorldOverrides.LineRef("a:merchant", "menu", 1), ""));
    }

    @Test
    void strictDocument() {
        assertThrows(DataException.class, () -> WorldOverrides.parse("{\"schema_version\":1,\"extra\":1}"));
        assertThrows(DataException.class, () -> WorldOverrides.parse(
                "{\"schema_version\":1,\"settings\":{\"reset_hour\":24}}"));
        assertThrows(DataException.class, () -> WorldOverrides.parse(
                "{\"schema_version\":1,\"lines\":[{\"tree\":\"a:b\",\"node\":\"n\",\"line\":9,\"text\":\"x\"}]}"));
        WorldOverrides.Loaded loaded = WorldOverrides.parse(
                "{\"schema_version\":1,\"quests\":{\"a:bad\":{\"schema_version\":1,\"kind\":\"daily\"}}}");
        assertTrue(loaded.overrides().quests().isEmpty());
        assertEquals(1, loaded.problems().size());
    }
    @Test
    void setAsideQuestsStayInTheFile() {
        String bad = "{\"schema_version\":1,\"kind\":\"daily\"}";
        WorldOverrides.Loaded loaded = WorldOverrides.parse("{\"schema_version\":1,\"quests\":{\"a:bad\":" + bad
                + ",\"a:q\":" + DUNGEON + "}}");
        WorldOverrides overrides = loaded.overrides();
        assertEquals(1, loaded.problems().size());
        assertEquals(java.util.Set.of("a:bad"), overrides.setAside());
        // Refusée après lecture (cible inconnue du serveur) : écartée mais gardée.
        assertTrue(overrides.setAside("a:q"));
        assertTrue(overrides.quests().isEmpty(), "quête écartée appliquée");
        WorldOverrides copy = overrides.copy();
        assertTrue(copy.quests().isEmpty(), "la copie rend la quête écartée");
        copy.resetHour(4);
        WorldOverrides reread = WorldOverrides.parse(copy.write()).overrides();
        assertEquals(4, reread.resetHour());
        assertTrue(reread.quests().containsKey("a:q"), "quête écartée effacée du fichier");
        assertTrue(reread.setAside().contains("a:bad"), "quête illisible effacée du fichier");
        // Supprimée ou réécrite depuis le menu : elle n'est plus gardée de côté.
        assertTrue(copy.deleteQuest("a:bad", false));
        assertTrue(copy.putQuest(QuestParser.parse("a:q", DUNGEON)));
        assertTrue(copy.setAside().isEmpty());
        assertFalse(WorldOverrides.parse(copy.write()).overrides().quests().containsKey("a:bad"));
    }
}
