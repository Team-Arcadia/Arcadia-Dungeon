package com.arcadia.dungeon.sanctuary;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.sanctuary.NpcLook;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.model.ModelStore;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Allures des personnages du lieu central réglées sur ce monde (modèle de l'Atelier, échelle, boîte de collision).
 * Gardées en mémoire, écrites plus tard dans {@code <monde>/arcadia_dungeon/npcs.json} ; lues hors du thread serveur
 * au démarrage. Chaque personnage compare {@link #revision()} à son tick et se rhabille seul : aucun parcours du
 * monde à l'enregistrement.
 */
public final class NpcLooks {

    private static final long MAX_FILE = 16 * 1024;
    private static final Map<String, NpcLook> LOOKS = new ConcurrentHashMap<>();
    private static volatile int revision = 1;
    private static volatile Path file;
    private static int epoch;

    private NpcLooks() {}

    public static int revision() {
        return revision;
    }

    /** Allure en vigueur d'un rôle (celle d'origine si rien n'est réglé). */
    public static NpcLook get(NpcRole role) {
        NpcLook look = LOOKS.get(role.id());
        return look == null ? NpcLook.origin(role.id()) : look;
    }

    /** Allures réglées sur ce monde (copie), par rôle : export en datapack et historique. */
    public static Map<String, NpcLook> all() {
        return new java.util.TreeMap<>(LOOKS);
    }

    /** Dossier des allures dans un datapack exporté : {@code data/<espace>/dungeon_npc_look/<rôle>.json}. */
    public static final String FOLDER = "dungeon_npc_look";

    public static boolean overridden(NpcRole role) {
        return LOOKS.containsKey(role.id());
    }

    /** Rôles dont le personnage porte ce modèle (refus de suppression d'un modèle personnalisé). */
    public static List<String> users(String model) {
        List<String> out = new ArrayList<>();
        for (NpcLook look : LOOKS.values()) {
            if (look.model().equals(model)) {
                out.add(look.role());
            }
        }
        return out;
    }

    /** @return raison du refus, vide si l'allure est enregistrée (thread serveur) */
    public static String save(String role, String json, String by) {
        // Refus codés (traduits chez celui qui les lit) ; seul le détail d'un JSON invalide vient de l'analyseur.
        if (NpcRole.byId(role) == null) {
            return com.arcadia.dungeon.core.model.Problem.of("look_role_unknown", role);
        }
        if (json == null || json.length() > NpcLook.MAX_JSON) {
            return com.arcadia.dungeon.core.model.Problem.of("look_too_long", NpcLook.MAX_JSON);
        }
        NpcLook look;
        try {
            look = NpcLook.parse(role, json);
        } catch (DataException e) {
            return com.arcadia.dungeon.model.Problems.detailed(com.arcadia.dungeon.model.Problems.LOOK_INVALID,
                    e.getMessage());
        }
        if (ModelLimits.custom(look.model()) && ModelStore.get(look.model()) == null) {
            return com.arcadia.dungeon.core.model.Problem.of("look_model_missing", look.model());
        }
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(
                com.arcadia.dungeon.archive.ChangeLog.NPC, role);
        if (look.isDefault()) {
            LOOKS.remove(role);
        } else {
            LOOKS.put(role, look);
        }
        changed(role, by, "npc_save");
        pending.done(null, by, "save");
        return "";
    }

    /** Rend à un rôle son allure d'origine. */
    public static String restore(String role, String by) {
        if (NpcRole.byId(role) == null) {
            return com.arcadia.dungeon.core.model.Problem.of("look_role_unknown", role);
        }
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(
                com.arcadia.dungeon.archive.ChangeLog.NPC, role);
        if (LOOKS.remove(role) != null) {
            changed(role, by, "npc_restore");
            pending.done(null, by, "restore");
        }
        return "";
    }

    private static void changed(String role, String by, String what) {
        revision++;
        ArcadiaDungeon.LOGGER.info("sanctuary event={} role={} by={}", what, role, by);
        Path target = file;
        if (target != null) {
            JsonObject npcs = new JsonObject();
            LOOKS.forEach((id, look) -> npcs.add(id, look.toJson()));
            JsonObject root = new JsonObject();
            root.addProperty("schema_version", NpcLook.SCHEMA_VERSION);
            root.add("npcs", npcs);
            String text = new Gson().toJson(root);
            DeferredFiles.write(target, () -> text);
        }
    }

    /** Démarrage du serveur : le fichier est lu hors du thread serveur, puis appliqué dessus. */
    public static void start(MinecraftServer server) {
        Path target = server.getWorldPath(LevelResource.ROOT).resolve(ArcadiaDungeon.MOD_ID).resolve("npcs.json");
        file = target;
        LOOKS.clear();
        int started = ++epoch;
        Util.ioPool().execute(() -> {
            Map<String, NpcLook> read = read(target);
            server.execute(() -> {
                if (started == epoch && !read.isEmpty()) {
                    read.forEach(LOOKS::putIfAbsent);
                    revision++;
                }
            });
        });
    }

    static Map<String, NpcLook> read(Path target) {
        Map<String, NpcLook> out = new java.util.HashMap<>();
        try {
            if (!Files.isRegularFile(target) || Files.size(target) > MAX_FILE) {
                return out;
            }
            JsonObject root = JsonParser.parseString(Files.readString(target)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("npcs").entrySet()) {
                try {
                    out.put(e.getKey(), NpcLook.parse(e.getKey(), new Gson().toJson(e.getValue())));
                } catch (RuntimeException bad) {
                    ArcadiaDungeon.LOGGER.warn("sanctuary event=npc_look_refused role={} : {}", e.getKey(),
                            bad.getMessage());
                }
            }
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("sanctuary event=npc_looks_unreadable : {}", e.toString());
        }
        return out;
    }

    public static void stop() {
        epoch++;
        file = null;
        LOOKS.clear();
        revision++;
    }
}
