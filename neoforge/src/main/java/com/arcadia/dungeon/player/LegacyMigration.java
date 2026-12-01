package com.arcadia.dungeon.player;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Passage des anciens fichiers globaux ({@code data/arcadia_dungeon_*.dat}, un fichier pour tous les joueurs) au
 * fichier par joueur. Fait une seule fois, à l'ouverture des données, avant toute connexion : chaque entrée d'un
 * joueur devient une partie de son fichier, telle quelle. Une partie déjà présente dans le fichier d'un joueur n'est
 * jamais remplacée (pas de doublon d'objets ni de rouages si la migration repasse). Chaque ancien fichier lu en entier
 * est ensuite renommé en {@code .migrated} (gardé en sauvegarde, plus jamais relu) ; un fichier illisible reste en
 * place et sera repris au prochain démarrage.
 *
 * <p>Pourquoi pas à la connexion de chaque joueur : il faudrait relire tous les anciens fichiers (tous les joueurs
 * jamais vus) à chaque connexion, ou les garder en mémoire, ce que ce changement supprime.
 */
public final class LegacyMigration {

    /** Ancien nom de fichier, puis clé de la partie dans le fichier du joueur. */
    static final Map<String, String> FILES = new LinkedHashMap<>();

    static {
        FILES.put("arcadia_dungeon_profiles", "profile");
        FILES.put("arcadia_dungeon_wallets", "wallet");
        FILES.put("arcadia_dungeon_vault", "vault");
        FILES.put("arcadia_dungeon_gear", "gear");
        FILES.put("arcadia_dungeon_talents", "talents");
        FILES.put("arcadia_dungeon_quests", "quests");
        FILES.put("arcadia_dungeon_dialogues", "dialogue");
    }

    public static final String MIGRATED = ".migrated";

    private LegacyMigration() {}

    /** Résultat : joueurs dont le fichier a été écrit, parties ajoutées, parties gardées (déjà présentes). */
    public record Report(int players, int sections, int kept, List<String> files) {
    }

    static void run(Path dataDir, Path playersDir, PlayerData data) {
        Report report = migrate(dataDir, playersDir);
        if (!report.files().isEmpty()) {
            data.addRecent(recentFromQuests(dataDir));
        }
    }

    /** Migre les anciens fichiers de {@code dataDir} vers {@code playersDir} (public pour les tests). */
    public static Report migrate(Path dataDir, Path playersDir) {
        long t0 = System.nanoTime();
        Map<UUID, CompoundTag> found = new HashMap<>();
        List<Path> read = new ArrayList<>();
        for (Map.Entry<String, String> legacy : FILES.entrySet()) {
            Path file = dataDir.resolve(legacy.getKey() + ".dat");
            if (!Files.isRegularFile(file)) {
                continue;
            }
            CompoundTag entries;
            try {
                entries = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data");
            } catch (IOException | RuntimeException e) {
                ArcadiaDungeon.LOGGER.error("Ancien fichier {} illisible, laissé en place (repris au prochain"
                        + " démarrage) : {}", file.getFileName(), e.toString());
                continue;
            }
            for (String key : entries.getAllKeys()) {
                UUID id;
                try {
                    id = UUID.fromString(key);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                if (entries.contains(key, Tag.TAG_COMPOUND)) {
                    found.computeIfAbsent(id, k -> new CompoundTag()).put(legacy.getValue(), entries.getCompound(key));
                }
            }
            read.add(file);
        }
        if (read.isEmpty()) {
            return new Report(0, 0, 0, List.of());
        }
        int players = 0;
        int sections = 0;
        int kept = 0;
        boolean failed = false;
        for (Map.Entry<UUID, CompoundTag> player : found.entrySet()) {
            Path target = playersDir.resolve(player.getKey() + ".dat");
            CompoundTag existing;
            try {
                existing = Files.exists(target) ? NbtIo.readCompressed(target, NbtAccounter.unlimitedHeap())
                        : new CompoundTag();
            } catch (IOException | RuntimeException e) {
                ArcadiaDungeon.LOGGER.error("Fichier du joueur {} illisible, migration de ce joueur reportée : {}",
                        player.getKey(), e.toString());
                failed = true;
                continue;
            }
            int added = 0;
            for (String section : player.getValue().getAllKeys()) {
                if (existing.contains(section)) {
                    kept++;
                } else {
                    existing.put(section, player.getValue().getCompound(section));
                    added++;
                }
            }
            if (added == 0) {
                continue;
            }
            existing.putInt("version", PlayerData.VERSION);
            if (!PlayerData.writeFile(target, existing)) {
                failed = true;
                continue;
            }
            players++;
            sections += added;
        }
        List<String> names = new ArrayList<>();
        if (failed) {
            ArcadiaDungeon.LOGGER.error("Migration des données des joueurs incomplète : anciens fichiers laissés en"
                    + " place, reprise au prochain démarrage (les parties déjà migrées ne sont pas refaites)");
        } else {
            for (Path file : read) {
                Path backup = file.resolveSibling(file.getFileName() + MIGRATED);
                try {
                    if (Files.exists(backup)) {
                        backup = file.resolveSibling(file.getFileName() + MIGRATED + "-" + System.currentTimeMillis());
                    }
                    Files.move(file, backup, StandardCopyOption.ATOMIC_MOVE);
                    names.add(file.getFileName().toString());
                } catch (IOException e) {
                    ArcadiaDungeon.LOGGER.error("Ancien fichier {} non renommé : {}", file.getFileName(), e.toString());
                }
            }
        }
        ArcadiaDungeon.LOGGER.info("Données des joueurs migrées vers un fichier par joueur : {} joueurs, {} parties"
                        + " ajoutées, {} déjà présentes gardées, {} anciens fichiers renommés en {} ({} ms)", players,
                sections, kept, names.size(), MIGRATED, (System.nanoTime() - t0) / 1_000_000);
        return new Report(players, sections, kept, names);
    }

    /** Joueurs qui avaient un journal de quêtes (liste de l'administration), au plus {@link PlayerData#MAX_RECENT}. */
    private static Set<UUID> recentFromQuests(Path dataDir) {
        Set<UUID> ids = new LinkedHashSet<>();
        Path backup = dataDir.resolve("arcadia_dungeon_quests.dat" + MIGRATED);
        if (!Files.isRegularFile(backup)) {
            return ids;
        }
        try {
            for (String key : NbtIo.readCompressed(backup, NbtAccounter.unlimitedHeap()).getCompound("data")
                    .getAllKeys()) {
                if (ids.size() >= PlayerData.MAX_RECENT) {
                    break;
                }
                ids.add(UUID.fromString(key));
            }
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("Joueurs récents non repris de l'ancien journal : {}", e.toString());
        }
        return ids;
    }
}
