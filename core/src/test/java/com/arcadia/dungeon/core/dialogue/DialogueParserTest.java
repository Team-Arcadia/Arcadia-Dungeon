package com.arcadia.dungeon.core.dialogue;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DialogueParserTest {

    private static final String TREE = """
            { "schema_version": 1, "speaker": "merchant", "name": "entity.arcadia_dungeon.merchant",
              "start": [ { "when": [ { "type": "first_visit" } ], "node": "intro" },
                         { "when": [ { "type": "level_min", "level": 5 } ], "node": "vet" },
                         { "node": "menu" } ],
              "nodes": [
                { "id": "intro", "lines": [ { "text": "a.b", "expression": "happy" } ], "next": "menu" },
                { "id": "vet", "lines": [ { "text": "a.v" } ], "next": "menu" },
                { "id": "menu", "lines": [ { "text": "a.c", "fallback": "Hello" } ], "choices": [
                    { "text": "a.d", "do": [ { "type": "open", "screen": "merchant" } ] },
                    { "text": "a.e", "when": [ { "type": "class", "class": "none", "not": true } ], "next": "intro" },
                    { "text": "a.f", "when": [ { "type": "quest_done", "quest": "x:q" } ],
                      "do": [ { "type": "set_flag", "flag": "seen" } ] } ] } ] }
            """;

    private record Facts(int level, String classId, boolean firstVisit, Set<String> done) implements DialogueFacts {
        @Override
        public boolean questActive(String quest) {
            return false;
        }

        @Override
        public boolean questDone(String quest) {
            return done.contains(quest);
        }

        @Override
        public boolean flag(String flag) {
            return false;
        }
    }

    @Test
    void entriesAndChoicesFollowConditions() {
        DialogueTree tree = DialogueParser.parse("x:merchant", TREE);
        assertEquals("intro", tree.begin(new Facts(0, null, true, Set.of())).orElseThrow().id());
        assertEquals("vet", tree.begin(new Facts(7, "x:mage", false, Set.of())).orElseThrow().id());
        assertEquals("menu", tree.begin(new Facts(2, null, false, Set.of())).orElseThrow().id());
        DialogueNode menu = tree.node("menu");
        assertEquals(List.of(0), DialogueTree.visibleChoices(menu, new Facts(1, null, false, Set.of())));
        assertEquals(List.of(0, 1, 2), DialogueTree.visibleChoices(menu, new Facts(1, "x:mage", false, Set.of("x:q"))));
        assertTrue(menu.choices().get(0).opensScreen());
        assertEquals(DialogueAction.Screen.MERCHANT, menu.choices().get(0).actions().get(0).screen());
        assertEquals(Expression.HAPPY, tree.node("intro").lines().get(0).expression());
        assertEquals("Hello", menu.lines().get(0).fallback());
    }

    @Test
    void sceneFollowsNodesWithoutChoices() {
        DialogueTree tree = DialogueParser.parse("x:merchant", TREE);
        List<DialogueLine> scene = tree.scene(new Facts(0, null, true, Set.of()));
        assertEquals(List.of("a.b", "a.c"), scene.stream().map(DialogueLine::text).toList());
    }

    @Test
    void invalidTreesAreRefused() {
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", TREE.replace("\"next\": \"intro\"",
                "\"next\": \"nowhere\"")));
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", TREE.replace("\"merchant\" } ]",
                "\"bank\" } ]")));
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", TREE.replace("first_visit", "moon")));
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", TREE.replace("\"happy\"", "\"sad\"")));
        // un choix qui ouvre un écran ne mène nulle part ensuite
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", TREE.replace(
                "\"screen\": \"merchant\" } ] }", "\"screen\": \"merchant\" } ], \"next\": \"menu\" }")));
        String five = TREE.replace("\"choices\": [", "\"choices\": [ { \"text\": \"z.1\" }, { \"text\": \"z.2\" },");
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", five));
    }

    @Test
    void voicesAreReadPerTreeAndNode() {
        assertTrue(DialogueParser.parse("x:t", TREE).voice().silent());
        String voiced = TREE.replace("\"name\": \"entity.arcadia_dungeon.merchant\",",
                        "\"name\": \"entity.arcadia_dungeon.merchant\", \"voice\": { \"sound\": \"merchant\", \"pitch\": 1.2 },")
                .replace("{ \"id\": \"vet\",", "{ \"id\": \"vet\", \"voice\": { \"sound\": \"none\" },");
        DialogueTree tree = DialogueParser.parse("x:t", voiced);
        assertEquals(new DialogueVoice("merchant", 1.2f), tree.voice());
        assertEquals(tree.voice(), tree.voiceOf(tree.node("menu")));
        assertTrue(tree.voiceOf(tree.node("vet")).silent());
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", voiced.replace("1.2", "3.5")));
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", voiced.replace("\"merchant\", \"pitch\"",
                "\"Bad-Voice\", \"pitch\"")));
        assertThrows(DataException.class, () -> DialogueParser.parse("x:t", voiced.replace("\"pitch\": 1.2",
                "\"pitch\": 1.2, \"speed\": 2")));
    }

    @Test
    void shippedDialoguesParse() throws Exception {
        Path data = Path.of(System.getProperty("arcadia.testData"), "dungeon_dialogue");
        try (Stream<Path> files = Files.walk(data)) {
            List<Path> list = files.filter(p -> p.toString().endsWith(".json")).toList();
            assertFalse(list.size() < 4, "dialogues livrés : " + list.size());
            for (Path file : list) {
                DialogueTree tree = DialogueParser.parse("arcadia_dungeon:" + file.getFileName(), Files.readString(file));
                assertFalse(tree.nodes().isEmpty());
                assertFalse(tree.voice().silent(), "voix manquante : " + file.getFileName());
            }
        }
    }
}
