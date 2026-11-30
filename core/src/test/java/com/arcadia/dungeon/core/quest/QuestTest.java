package com.arcadia.dungeon.core.quest;

import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    private static String daily(String objective) {
        return "{\"schema_version\":1,\"kind\":\"daily\",\"weight\":5,\"title\":\"k.t\",\"description\":\"k.d\","
                + "\"objective\":" + objective + ",\"reward\":{\"coins\":10,\"xp\":20}}";
    }

    @Test
    void parsesEveryObjective() {
        QuestDefinition kill = QuestParser.parse("a:kill", daily(
                "{\"type\":\"kill\",\"target\":\"a:soldier\",\"count\":3}"));
        assertTrue(kill.objective().matches(new QuestEvent.Kill("a:soldier")));
        assertFalse(kill.objective().matches(new QuestEvent.Kill("a:other")));
        QuestDefinition run = QuestParser.parse("a:run", daily(
                "{\"type\":\"dungeon\",\"no_death\":true,\"max_minutes\":10,\"min_players\":2}"));
        assertTrue(run.objective().matches(new QuestEvent.DungeonEnd("a:x", true, 11_999, false, 2)));
        assertFalse(run.objective().matches(new QuestEvent.DungeonEnd("a:x", true, 12_001, false, 2)), "trop lent");
        assertFalse(run.objective().matches(new QuestEvent.DungeonEnd("a:x", true, 100, true, 2)), "mort");
        assertFalse(run.objective().matches(new QuestEvent.DungeonEnd("a:x", true, 100, false, 1)), "seul");
        assertFalse(run.objective().matches(new QuestEvent.DungeonEnd("a:x", false, 100, false, 2)), "défaite");
        QuestDefinition loot = QuestParser.parse("a:loot", daily("{\"type\":\"loot\",\"rarity\":\"rare\"}"));
        assertTrue(loot.objective().matches(new QuestEvent.Loot(Rarity.EPIC)));
        assertFalse(loot.objective().matches(new QuestEvent.Loot(Rarity.UNCOMMON)));
        QuestDefinition skill = QuestParser.parse("a:skill", daily("{\"type\":\"skill\",\"count\":5}"));
        assertTrue(skill.objective().matches(new QuestEvent.Skill("bolt")));
        assertFalse(skill.objective().matches(new QuestEvent.Kill("bolt")));
    }

    @Test
    void refusesBadFiles() {
        assertThrows(DataException.class, () -> QuestParser.parse("a:x", daily("{\"type\":\"fly\"}")));
        assertThrows(DataException.class, () -> QuestParser.parse("a:x", daily("{\"type\":\"kill\",\"count\":0}")));
        assertThrows(DataException.class, () -> QuestParser.parse("a:x", daily("{\"type\":\"loot\"}")));
        assertThrows(DataException.class, () -> QuestParser.parse("a:x", daily(
                "{\"type\":\"kill\",\"target\":\"soldier\"}")));
        assertThrows(DataException.class, () -> QuestParser.parse("a:x", daily("{\"type\":\"kill\",\"colour\":1}")));
        assertThrows(DataException.class, () -> QuestParser.parse("daily", daily("{\"type\":\"kill\"}")));
        assertThrows(DataException.class, () -> QuestParser.parse("a:x", "{\"schema_version\":1,\"kind\":\"daily\","
                + "\"title\":\"k\",\"description\":\"k\",\"objective\":{\"type\":\"kill\"},\"reward\":{}}"));
        assertThrows(DataException.class, () -> QuestParser.parse("a:x", "{\"schema_version\":1,"
                + "\"kind\":\"permanent\",\"weight\":3,\"title\":\"k\",\"description\":\"k\","
                + "\"objective\":{\"type\":\"kill\"},\"reward\":{\"coins\":1}}"));
    }

    @Test
    void dayChangesAtTheResetHour() {
        long before = ZonedDateTime.of(2026, 11, 29, 5, 59, 0, 0, UTC).toInstant().toEpochMilli();
        long after = ZonedDateTime.of(2026, 11, 29, 6, 0, 0, 0, UTC).toInstant().toEpochMilli();
        assertEquals(QuestBoard.day(before, UTC, 6) + 1, QuestBoard.day(after, UTC, 6));
        assertEquals(after, QuestBoard.nextReset(before, UTC, 6));
        assertEquals(after + 86_400_000L, QuestBoard.nextReset(after, UTC, 6));
    }

    @Test
    void drawIsDeterministicAndDistinct() {
        List<QuestDefinition> pool = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            pool.add(QuestParser.parse("a:q" + i, daily("{\"type\":\"kill\"}")));
        }
        UUID player = new UUID(1, 2);
        List<String> first = QuestBoard.draw(pool, 100, player, 3);
        assertEquals(3, first.size());
        assertEquals(3, new HashSet<>(first).size(), "tirage avec doublon");
        assertEquals(first, QuestBoard.draw(pool.reversed(), 100, player, 3), "dépend de l'ordre du pool");
        boolean changes = false;
        for (int day = 101; day < 110 && !changes; day++) {
            changes = !QuestBoard.draw(pool, day, player, 3).equals(first);
        }
        assertTrue(changes, "même tirage dix jours de suite");
        assertEquals(8, QuestBoard.draw(pool, 1, player, 99).size() + 2, "plafond du tirage");
    }

    @Test
    void journalAdvancesOnlyAcceptedQuestsAndClaimsOnce() {
        Map<String, QuestDefinition> defs = new TreeMap<>();
        defs.put("a:k", QuestParser.parse("a:k", daily("{\"type\":\"kill\",\"count\":2}")));
        defs.put("a:p", QuestParser.parse("a:p", "{\"schema_version\":1,\"kind\":\"permanent\",\"title\":\"k\","
                + "\"description\":\"k\",\"objective\":{\"type\":\"skill\"},\"reward\":{\"title\":\"k.title\"}}"));
        Function<String, Optional<QuestDefinition>> lookup = id -> Optional.ofNullable(defs.get(id));
        QuestLog log = new QuestLog();
        assertTrue(log.renew(5, () -> List.of("a:k")));
        assertFalse(log.renew(5, () -> List.of("a:x")), "même jour retiré");
        assertTrue(log.record(new QuestEvent.Kill("a:z"), lookup).isEmpty(), "quête non acceptée qui avance");
        assertTrue(log.acceptDailies());
        assertFalse(log.acceptDailies());
        log.record(new QuestEvent.Kill("a:z"), lookup);
        assertTrue(log.claim("a:k", lookup).isEmpty(), "réclamée avant la fin");
        log.record(new QuestEvent.Kill("a:z"), lookup);
        assertTrue(log.record(new QuestEvent.Kill("a:z"), lookup).isEmpty(), "dépasse le but");
        assertTrue(log.claim("a:k", lookup).isPresent());
        assertTrue(log.claim("a:k", lookup).isEmpty(), "réclamée deux fois");
        assertTrue(log.give("a:p"));
        assertFalse(log.give("a:p"));
        log.record(new QuestEvent.Skill("bolt"), lookup);
        assertTrue(log.claim("a:p", lookup).isPresent());
        assertEquals("k.title", log.activeTitle());
        assertFalse(log.wear("k.other"));
        assertTrue(log.renew(6, () -> List.of("a:k")));
        assertFalse(log.accepted(), "le nouveau jour garde l'acceptation");
        assertEquals(0, log.dailies().get(0).progress());
        assertFalse(log.give("a:p"), "quête permanente redonnée");
    }

    @Test
    void dayGoingBackKeepsClaimsAndDoesNotRedraw() {
        Map<String, QuestDefinition> defs = new TreeMap<>();
        defs.put("a:k", QuestParser.parse("a:k", daily("{\"type\":\"kill\",\"count\":1}")));
        Function<String, Optional<QuestDefinition>> lookup = id -> Optional.ofNullable(defs.get(id));
        QuestLog log = new QuestLog();
        assertTrue(log.renew(10, () -> List.of("a:k")));
        assertTrue(log.acceptDailies());
        log.record(new QuestEvent.Kill("a:z"), lookup);
        assertTrue(log.claim("a:k", lookup).isPresent());
        assertFalse(log.renew(9, () -> List.of("a:k")), "jour qui recule : nouveau tirage");
        assertEquals(10, log.day());
        assertTrue(log.dailies().get(0).claimed(), "réclamation effacée");
        assertTrue(log.claim("a:k", lookup).isEmpty(), "récompense touchée deux fois");
        assertTrue(log.renew(11, () -> List.of("a:k")), "le jour suivant renouvelle");
        log.redraw(11, () -> List.of("a:k"));
        assertEquals(11, log.day(), "tirage forcé");
    }

    @Test
    void shippedQuestsParse() throws Exception {
        Path data = Path.of(System.getProperty("arcadia.testData"), "dungeon_quest");
        try (Stream<Path> files = Files.walk(data)) {
            List<Path> list = files.filter(p -> p.toString().endsWith(".json")).toList();
            long dailies = 0;
            for (Path file : list) {
                String name = file.getFileName().toString();
                QuestDefinition quest = QuestParser.parse("arcadia_dungeon:" + name.substring(0, name.length() - 5),
                        Files.readString(file));
                dailies += quest.daily() ? 1 : 0;
            }
            assertTrue(dailies >= 6, "pool quotidien trop petit : " + dailies);
            assertNotEquals(dailies, list.size(), "aucune quête permanente");
        }
    }
}
