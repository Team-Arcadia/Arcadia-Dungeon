package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Fichier {@code serverconfig/arcadia_dungeon-creator.json} du monde : donjons enregistrés par le Créateur. Relu au
 * démarrage, réécrit à chaque changement (fichier temporaire puis remplacement). Absent : aucun donjon créé, rien ne
 * change pour un monde d'avant le Créateur.
 */
public final class CreatorStore {

    public static final String FILE = "arcadia_dungeon-creator.json";
    static final int SCHEMA = 1;
    /** Donjons créés au plus par monde. */
    public static final int MAX_DUNGEONS = 48;

    private volatile Map<String, CreatedDungeon> dungeons = Map.of();

    public static Path path(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("serverconfig").resolve(FILE);
    }

    /** Par identifiant. */
    public Map<String, CreatedDungeon> all() {
        return dungeons;
    }

    void clear() {
        dungeons = Map.of();
    }

    /** Relit le fichier ; un donjon illisible est écarté avec sa raison dans le journal. */
    void load(MinecraftServer server) {
        Map<String, CreatedDungeon> read = new TreeMap<>();
        Path file = path(server);
        if (Files.isRegularFile(file)) {
            try {
                JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonArray list = root.has("dungeons") ? root.getAsJsonArray("dungeons") : new JsonArray();
                for (JsonElement element : list) {
                    try {
                        CreatedDungeon dungeon = CreatedDungeon.fromJson(element.getAsJsonObject());
                        if (dungeon.id().startsWith(CreatedDungeon.PREFIX) && read.size() < MAX_DUNGEONS) {
                            read.put(dungeon.id(), dungeon);
                        }
                    } catch (RuntimeException e) {
                        ArcadiaDungeon.LOGGER.error("Créateur : donjon illisible écarté ({})", e.getMessage());
                    }
                }
            } catch (IOException | RuntimeException e) {
                ArcadiaDungeon.LOGGER.error("Créateur : {} illisible, aucun donjon créé chargé", file, e);
            }
        }
        dungeons = Map.copyOf(read);
        ArcadiaDungeon.LOGGER.info("Créateur : {} donjon(s) créé(s) : {}", read.size(), read.keySet());
    }

    /** Ajoute ou remplace, puis écrit. Faux si l'écriture échoue (rien n'est changé). */
    boolean put(MinecraftServer server, CreatedDungeon dungeon) {
        Map<String, CreatedDungeon> next = new TreeMap<>(dungeons);
        next.put(dungeon.id(), dungeon);
        return write(server, next);
    }

    boolean remove(MinecraftServer server, String id) {
        Map<String, CreatedDungeon> next = new TreeMap<>(dungeons);
        return next.remove(id) != null && write(server, next);
    }

    private boolean write(MinecraftServer server, Map<String, CreatedDungeon> next) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA);
        JsonArray list = new JsonArray();
        next.values().forEach(d -> list.add(d.toJson()));
        root.add("dungeons", list);
        Path file = path(server);
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(FILE + ".tmp");
            Files.writeString(temp, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("Créateur : écriture de {} impossible", file, e);
            return false;
        }
        dungeons = Map.copyOf(next);
        return true;
    }

    List<CreatedDungeon> list() {
        return List.copyOf(new TreeMap<>(dungeons).values());
    }
}
