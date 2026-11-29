package com.arcadia.dungeon.core;

import com.arcadia.dungeon.core.clazz.PassiveEffect;
import com.arcadia.dungeon.core.clazz.SkillEffect;
import com.arcadia.dungeon.core.run.Outcome;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les deux fichiers de langue ont les mêmes clés, et chaque clé utilisée existe : littéraux du code
 * du mod, clés construites ({@code message("x")}, réponses, issues), clés des données livrées.
 */
class TranslationsTest {

    /** Une clé complète écrite en littéral (pas un préfixe terminé par un point). */
    private static final Pattern LITERAL = Pattern.compile("\"((?:arcadia_dungeon|key)\\.[a-z0-9_.]*[a-z0-9_])\"");
    private static final Pattern MESSAGE = Pattern.compile("\\bmessage\\(\"([a-z0-9_.]+)\"[,)]");
    private static final Pattern ENUM_CONSTANT = Pattern.compile("(?m)^ {4}([A-Z][A-Z_]*)[,;(]");
    private static final Pattern DATA_KEY = Pattern.compile("\"(arcadia_dungeon\\.[a-z0-9_.]*[a-z0-9_])\"");

    @Test
    void bothLanguagesHaveTheSameKeys() throws IOException {
        Set<String> english = lang("en_us").keySet();
        Set<String> french = lang("fr_fr").keySet();
        Set<String> onlyEnglish = new TreeSet<>(english);
        onlyEnglish.removeAll(french);
        Set<String> onlyFrench = new TreeSet<>(french);
        onlyFrench.removeAll(english);
        assertTrue(onlyEnglish.isEmpty(), "absentes en français : " + onlyEnglish);
        assertTrue(onlyFrench.isEmpty(), "absentes en anglais : " + onlyFrench);
    }

    @Test
    void sameArgumentsAndNoEmptyText() throws IOException {
        JsonObject english = lang("en_us");
        JsonObject french = lang("fr_fr");
        for (String key : english.keySet()) {
            String en = english.get(key).getAsString();
            assertTrue(!en.isBlank(), "texte vide : " + key);
            if (french.has(key)) {
                assertEquals(count(en), count(french.get(key).getAsString()), "arguments différents : " + key);
            }
        }
    }

    @Test
    void everyUsedKeyExists() throws IOException {
        Set<String> english = lang("en_us").keySet();
        Set<String> used = usedKeys();
        assertTrue(used.size() > 50, "trop peu de clés trouvées : " + used.size());
        Set<String> missing = new TreeSet<>(used);
        missing.removeAll(english);
        assertTrue(missing.isEmpty(), "clés utilisées sans traduction : " + missing);
    }

    private static Set<String> usedKeys() throws IOException {
        Set<String> keys = new TreeSet<>();
        Path sources = Path.of(System.getProperty("arcadia.testSources"));
        for (Path file : files(sources, ".java")) {
            String text = Files.readString(file);
            collect(LITERAL, text, "", keys);
            String name = file.getFileName().toString();
            if (name.equals("RunManager.java")) {
                collect(MESSAGE, text, "arcadia_dungeon.run.", keys);
            } else if (name.equals("DungeonCommand.java")) {
                collect(MESSAGE, text, "arcadia_dungeon.command.", keys);
            } else if (name.equals("RunAnswer.java")) {
                constants(text, "arcadia_dungeon.run.answer.", keys);
            } else if (name.equals("SkillAnswer.java")) {
                constants(text, "arcadia_dungeon.skill.answer.", keys);
            }
        }
        for (Outcome outcome : Outcome.values()) {
            keys.add("arcadia_dungeon.run.result." + outcome.name().toLowerCase(Locale.ROOT));
        }
        for (SkillEffect effect : SkillEffect.values()) {
            String id = effect.name().toLowerCase(Locale.ROOT);
            keys.add("arcadia_dungeon.skill." + id + ".name");
            keys.add("arcadia_dungeon.skill." + id + ".description");
        }
        for (PassiveEffect effect : PassiveEffect.values()) {
            keys.add("arcadia_dungeon.skill." + effect.id() + ".name");
            keys.add("arcadia_dungeon.skill." + effect.id() + ".description");
        }
        Path data = Path.of(System.getProperty("arcadia.testData"));
        for (Path file : files(data, ".json")) {
            collect(DATA_KEY, Files.readString(file), "", keys);
        }
        return keys;
    }

    private static void collect(Pattern pattern, String text, String prefix, Set<String> keys) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            keys.add(prefix + matcher.group(1));
        }
    }

    private static void constants(String text, String prefix, Set<String> keys) {
        Matcher matcher = ENUM_CONSTANT.matcher(text);
        while (matcher.find()) {
            keys.add(prefix + matcher.group(1).toLowerCase(Locale.ROOT));
        }
    }

    private static List<Path> files(Path root, String extension) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return new ArrayList<>(walk.filter(path -> path.toString().endsWith(extension)).toList());
        }
    }

    private static JsonObject lang(String name) throws IOException {
        Path file = Path.of(System.getProperty("arcadia.testLang"), name + ".json");
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static int count(String text) {
        int count = 0;
        for (int i = text.indexOf('%'); i >= 0; i = text.indexOf('%', i + 1)) {
            count++;
        }
        return count;
    }
}
