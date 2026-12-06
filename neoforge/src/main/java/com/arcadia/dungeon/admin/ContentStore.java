package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Fichier {@code serverconfig/arcadia_dungeon-content.json} du monde : ennemis et donjons réglés au menu
 * d'administration ({@link ContentOverrides}), relu au démarrage, réécrit à chaque changement (fichier temporaire puis
 * remplacement). Fournit les surcouches appliquées aux définitions du datapack.
 */
public final class ContentStore {

    public static final String FILE = "arcadia_dungeon-content.json";

    private volatile ContentOverrides current = new ContentOverrides();

    public ContentOverrides current() {
        return current;
    }

    ContentOverrides copy() {
        return current.copy();
    }

    public static Path path(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("serverconfig").resolve(FILE);
    }

    /**
     * Relit le fichier (absent : rien de réglé). Illisible : rien de réglé, et le fichier est d'abord copié à côté
     * ({@code .illisible-<date>}) pour que la réécriture suivante ne perde rien.
     */
    List<String> load(MinecraftServer server) {
        // Une écriture différée encore en attente passe avant la relecture.
        com.arcadia.dungeon.archive.DeferredFiles.flush();
        Path file = path(server);
        List<String> problems = new ArrayList<>();
        if (!Files.isRegularFile(file)) {
            current = new ContentOverrides();
            return problems;
        }
        try {
            ContentOverrides.Loaded loaded = ContentOverrides.parse(Files.readString(file, StandardCharsets.UTF_8));
            problems.addAll(loaded.problems());
            current = loaded.overrides();
        } catch (IOException | DataException e) {
            problems.add(FILE + " : " + e.getMessage());
            problems.add(FILE + " : " + setAside(file));
            current = new ContentOverrides();
        }
        return problems;
    }

    private static String setAside(Path file) {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path copy = file.resolveSibling(FILE + ".illisible-" + stamp);
        for (int i = 2; Files.exists(copy) && i < 100; i++) {
            copy = file.resolveSibling(FILE + ".illisible-" + stamp + "-" + i);
        }
        try {
            Files.copy(file, copy);
            ArcadiaDungeon.LOGGER.warn("admin event=set_aside_file file={} copy={}", file, copy);
            return Problem.of("set_aside_copied", copy.getFileName());
        } catch (IOException e) {
            return Problem.of("set_aside_failed", e.getMessage());
        }
    }

    /** Écrit {@code next} puis le met en vigueur ; en cas d'échec, rien ne change. */
    void save(MinecraftServer server, ContentOverrides next) throws IOException {
        // Écriture différée, hors du thread serveur (fichier temporaire puis renommage) ; vidée à l'arrêt.
        com.arcadia.dungeon.archive.DeferredFiles.write(path(server), next::write);
        current = next;
    }

    void clear() {
        current = new ContentOverrides();
    }

    // ---------------------------------------------------------------- surcouches

    /** Ennemis réglés à la place de ceux du datapack (seulement ceux que le datapack connaît). */
    Map<ResourceLocation, EnemyDefinition> enemies(Map<ResourceLocation, EnemyDefinition> pack) {
        current.enemies().forEach((id, enemy) -> replace(pack, id, enemy));
        return pack;
    }

    /** Donjons réglés à la place de ceux du datapack (seulement ceux que le datapack connaît). */
    Map<ResourceLocation, DungeonDefinition> dungeons(Map<ResourceLocation, DungeonDefinition> pack) {
        current.dungeons().forEach((id, dungeon) -> replace(pack, id, dungeon));
        return pack;
    }

    /**
     * Ennemis génériques du monde, en couche sur le registre {@code dungeon_custom_enemy} : remplacent un id du datapack
     * ou en créent un neuf.
     */
    Map<ResourceLocation, com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition> customEnemies(
            Map<ResourceLocation, com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition> pack) {
        current.customEnemies().forEach((id, enemy) -> {
            ResourceLocation location = ResourceLocation.tryParse(id);
            if (location != null) {
                pack.put(location, enemy);
            }
        });
        return pack;
    }

    private static <T> void replace(Map<ResourceLocation, T> pack, String id, T value) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location != null && pack.containsKey(location)) {
            pack.put(location, value);
        }
    }
}
