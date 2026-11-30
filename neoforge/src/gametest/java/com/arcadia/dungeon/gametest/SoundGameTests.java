package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.sound.ModSounds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Sons du mod : chacun est enregistré, décrit dans sounds.json, et chaque fichier qu'il cite existe. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SoundGameTests {

    private static final String ROOT = "/assets/" + ArcadiaDungeon.MOD_ID + "/";

    private SoundGameTests() {}

    @GameTest(template = "empty")
    public static void soundsRegisteredAndFilesPresent(GameTestHelper helper) throws Exception {
        JsonObject sounds;
        try (InputStream in = SoundGameTests.class.getResourceAsStream(ROOT + "sounds.json")) {
            if (in == null) {
                helper.fail("sounds.json absent");
                return;
            }
            sounds = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        Set<String> declared = new HashSet<>();
        for (DeferredHolder<SoundEvent, SoundEvent> holder : ModSounds.ALL) {
            ResourceLocation id = holder.getId();
            if (!BuiltInRegistries.SOUND_EVENT.containsKey(id) || !holder.isBound()) {
                helper.fail("son non enregistré : " + id);
                return;
            }
            declared.add(id.getPath());
            if (!sounds.has(id.getPath())) {
                helper.fail("son absent de sounds.json : " + id);
                return;
            }
        }
        if (declared.size() < 28) {
            helper.fail("sons attendus : 28, trouvés " + declared.size());
            return;
        }
        for (Map.Entry<String, JsonElement> entry : sounds.entrySet()) {
            if (!declared.contains(entry.getKey())) {
                helper.fail("sounds.json décrit un son non enregistré : " + entry.getKey());
                return;
            }
            for (JsonElement element : entry.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                String name = element.isJsonObject() ? element.getAsJsonObject().get("name").getAsString()
                        : element.getAsString();
                ResourceLocation file = ResourceLocation.parse(name);
                String path = "/assets/" + file.getNamespace() + "/sounds/" + file.getPath() + ".ogg";
                if (SoundGameTests.class.getResource(path) == null) {
                    helper.fail("fichier son absent : " + path);
                    return;
                }
            }
        }
        helper.succeed();
    }

    /** Voix de baragouin des dialogues : quatre sons enregistrés, quatre syllabes chacun, fichiers présents. */
    @GameTest(template = "empty")
    public static void npcVoicesRegisteredAndFilesPresent(GameTestHelper helper) throws Exception {
        JsonObject sounds;
        try (InputStream in = SoundGameTests.class.getResourceAsStream(ROOT + "sounds.json")) {
            helper.assertTrue(in != null, "sounds.json absent");
            sounds = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (String voice : new String[] {"sage", "mentor", "merchant", "boss"}) {
            DeferredHolder<SoundEvent, SoundEvent> holder = ModSounds.VOICES.get(voice);
            helper.assertTrue(holder != null && holder.isBound()
                    && BuiltInRegistries.SOUND_EVENT.containsKey(holder.getId()), "voix non enregistrée : " + voice);
            helper.assertTrue(holder.getId().getPath().equals("voice." + voice), "nom de son : " + holder.getId());
            JsonObject entry = sounds.getAsJsonObject("voice." + voice);
            helper.assertTrue(entry != null && entry.getAsJsonArray("sounds").size() == 4,
                    "quatre syllabes attendues : " + voice);
            for (int i = 1; i <= 4; i++) {
                String path = ROOT + "sounds/voice/" + voice + "_" + i + ".ogg";
                helper.assertTrue(SoundGameTests.class.getResource(path) != null, "syllabe absente : " + path);
                helper.assertTrue(entry.toString().contains("arcadia_dungeon:voice/" + voice + "_" + i),
                        "syllabe non citée : " + voice + "_" + i);
            }
        }
        helper.assertTrue(ModSounds.VOICES.size() == 4, "voix : " + ModSounds.VOICES.keySet());
        helper.succeed();
    }
}
