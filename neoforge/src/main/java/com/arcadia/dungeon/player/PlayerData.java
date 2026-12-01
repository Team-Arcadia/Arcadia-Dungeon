package com.arcadia.dungeon.player;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Données des joueurs : un fichier par joueur ({@code <monde>/arcadia_dungeon/players/<uuid>.dat}), lu à la demande
 * (connexion, ou action d'administration sur un joueur hors ligne) et gardé en mémoire tant que le joueur est connecté.
 * Seuls les joueurs dont une donnée a vraiment changé sont écrits : l'instantané NBT est pris sur le thread serveur,
 * l'écriture (fichier temporaire puis déplacement atomique) se fait sur un thread à part, dans l'ordre. Une lecture
 * pendant une écriture en attente rend l'instantané en attente.
 *
 * <p>Libéré de la mémoire : à la déconnexion (après écriture), et un joueur hors ligne lu par l'administration après
 * {@value #IDLE_TICKS} ticks sans usage. Tout passe par le thread serveur, sauf l'écriture des fichiers.
 */
public final class PlayerData {

    public static final String FOLDER = "arcadia_dungeon/players";
    static final int VERSION = 1;
    /** Un joueur hors ligne (administration, tests) est libéré après ce délai sans usage. */
    public static final int IDLE_TICKS = 600;
    static final int SWEEP_TICKS = 100;
    /** Joueurs récents gardés pour la liste de l'administration (pas de liste de tous les joueurs jamais vus). */
    public static final int MAX_RECENT = 64;
    private static final String RECENT_FILE = "recent.dat";

    private static PlayerData current;

    private static final class Entry {
        /** Parties pas encore lues (ou illisibles), recopiées telles quelles à l'écriture. */
        final CompoundTag raw;
        final Map<PlayerSection<?>, Object> values = new IdentityHashMap<>();
        boolean dirty;
        long used;

        Entry(CompoundTag raw) {
            this.raw = raw;
        }
    }

    private final MinecraftServer server;
    /** {@code null} : données détachées en mémoire (tests d'aller-retour), jamais écrites. */
    private final Path dir;
    private final Map<UUID, Entry> loaded = new HashMap<>();
    private final Map<UUID, CompoundTag> pending = new ConcurrentHashMap<>();
    private final ExecutorService io;
    private final LinkedHashSet<UUID> recent = new LinkedHashSet<>();
    private boolean recentDirty;
    private long writes;

    private PlayerData(MinecraftServer server, Path dir) {
        this.server = server;
        this.dir = dir;
        this.io = dir == null ? null : Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "Arcadia Dungeon player data");
            thread.setDaemon(true);
            return thread;
        });
        if (dir != null) {
            readRecent();
        }
    }

    /** Données du serveur ; la première demande migre les anciens fichiers globaux (une seule fois). */
    public static PlayerData get(MinecraftServer server) {
        PlayerData data = current;
        if (data == null || data.server != server) {
            if (data != null) {
                data.close();
            }
            Path root = server.getWorldPath(LevelResource.ROOT);
            data = new PlayerData(server, root.resolve(FOLDER));
            current = data;
            LegacyMigration.run(root.resolve("data"), data.dir, data);
        }
        return data;
    }

    /** Données du serveur si elles sont ouvertes (diagnostic), sans les ouvrir. */
    public static PlayerData peek() {
        return current;
    }

    /** Tests : données à part dans {@code dir}, sans migration ni lien avec le serveur courant. */
    public static PlayerData open(MinecraftServer server, Path dir) {
        return new PlayerData(server, dir);
    }

    /** Données détachées en mémoire, remplies avec une partie à l'ancien format {uuid: partie} (tests). */
    public static <T> PlayerData detached(PlayerSection<T> section, CompoundTag legacy) {
        PlayerData data = new PlayerData(null, null);
        for (String key : legacy.getAllKeys()) {
            try {
                CompoundTag raw = new CompoundTag();
                raw.put(section.key(), legacy.getCompound(key).copy());
                data.loaded.put(UUID.fromString(key), new Entry(raw));
            } catch (IllegalArgumentException ignored) {
                // Clé illisible : personne à qui la rendre.
            }
        }
        return data;
    }

    // ---------------------------------------------------------------- lecture et écriture

    /** Partie du joueur, lue au besoin ; l'objet rendu est celui gardé (à signaler par {@link #changed} s'il change). */
    @SuppressWarnings("unchecked")
    public <T> T read(UUID player, PlayerSection<T> section) {
        Entry entry = entry(player);
        Object value = entry.values.get(section);
        if (value == null) {
            value = parse(player, entry, section);
            entry.values.put(section, value);
        }
        return (T) value;
    }

    /** Remplace une partie ; marquée à écrire seulement si elle change. @return vrai si elle a changé */
    public <T> boolean put(UUID player, PlayerSection<T> section, T value) {
        T before = read(player, section);
        if (java.util.Objects.equals(before, value)) {
            return false;
        }
        Entry entry = entry(player);
        entry.values.put(section, value);
        entry.dirty = true;
        return true;
    }

    /** Une partie lue par {@link #read} a été modifiée sur place. */
    public void changed(UUID player) {
        entry(player).dirty = true;
    }

    /** Écrit tout de suite (hors thread) les changements du joueur : coffre d'inventaire, administration. */
    public void saveNow(UUID player) {
        Entry entry = loaded.get(player);
        if (entry != null) {
            save(player, entry);
        }
    }

    /** Parties d'un même type des joueurs en mémoire, déjà lues (renouvellement forcé, tests). */
    @SuppressWarnings("unchecked")
    public <T> Map<UUID, T> loadedValues(PlayerSection<T> section) {
        Map<UUID, T> values = new LinkedHashMap<>();
        loaded.forEach((id, entry) -> {
            Object value = entry.values.get(section);
            if (value != null) {
                values.put(id, (T) value);
            }
        });
        return values;
    }

    /** Écrit une partie des joueurs en mémoire à l'ancien format {uuid: partie} (tests d'aller-retour). */
    public <T> CompoundTag export(PlayerSection<T> section, CompoundTag into) {
        for (Map.Entry<UUID, Entry> e : loaded.entrySet()) {
            Entry entry = e.getValue();
            CompoundTag tag;
            if (entry.values.containsKey(section)) {
                tag = write(section, entry.values.get(section));
            } else {
                tag = entry.raw.contains(section.key(), Tag.TAG_COMPOUND) ? entry.raw.getCompound(section.key()).copy()
                        : null;
            }
            if (tag != null && !tag.isEmpty()) {
                into.put(e.getKey().toString(), tag);
            }
        }
        return into;
    }

    public boolean anyDirty() {
        return loaded.values().stream().anyMatch(entry -> entry.dirty);
    }

    public boolean isLoaded(UUID player) {
        return loaded.containsKey(player);
    }

    // ---------------------------------------------------------------- cycle de vie

    /** Déconnexion : changements écrits, puis le joueur quitte la mémoire. */
    public void release(UUID player) {
        Entry entry = loaded.remove(player);
        if (entry != null) {
            save(player, entry);
        }
        if (dir != null) {
            recent.remove(player);
            recent.add(player);
            while (recent.size() > MAX_RECENT) {
                Iterator<UUID> oldest = recent.iterator();
                oldest.next();
                oldest.remove();
            }
            recentDirty = true;
        }
    }

    /** Sauvegarde du monde : tous les changements écrits (hors thread). */
    public void flush() {
        loaded.forEach(this::save);
        if (recentDirty && dir != null) {
            recentDirty = false;
            CompoundTag snapshot = recentTag();
            io.execute(() -> writeFile(dir.resolve(RECENT_FILE), snapshot));
        }
    }

    /** Joueurs hors ligne inutilisés depuis {@value #IDLE_TICKS} ticks : écrits puis libérés. */
    public void tick() {
        if (server == null) {
            return;
        }
        long now = server.getTickCount();
        if (now % SWEEP_TICKS != 0) {
            return;
        }
        Iterator<Map.Entry<UUID, Entry>> it = loaded.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Entry> e = it.next();
            if (now - e.getValue().used > IDLE_TICKS && server.getPlayerList().getPlayer(e.getKey()) == null) {
                save(e.getKey(), e.getValue());
                it.remove();
            }
        }
    }

    /** Arrêt : tout écrit, attente du thread d'écriture, puis nouvel essai direct des écritures ratées. */
    public void close() {
        if (current == this) {
            current = null;
        }
        if (dir == null) {
            loaded.clear();
            return;
        }
        recentDirty = true;
        flush();
        loaded.clear();
        io.shutdown();
        try {
            if (!io.awaitTermination(60, TimeUnit.SECONDS)) {
                ArcadiaDungeon.LOGGER.error("Données des joueurs : écritures encore en cours après 60 s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (Map.Entry<UUID, CompoundTag> left : List.copyOf(pending.entrySet())) {
            writeFile(file(left.getKey()), left.getValue());
            pending.remove(left.getKey(), left.getValue());
        }
    }

    /** Tests : attend la fin des écritures en cours. */
    public void awaitWrites() {
        if (io == null) {
            return;
        }
        try {
            io.submit(() -> { }).get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("écritures des joueurs non finies", e);
        }
    }

    // ---------------------------------------------------------------- diagnostic

    public int loadedCount() {
        return loaded.size();
    }

    public int pendingCount() {
        return pending.size();
    }

    public int recentCount() {
        return recent.size();
    }

    public long writes() {
        return writes;
    }

    /** Joueurs récents, du plus récent au plus ancien (liste de l'administration). */
    public List<UUID> recent() {
        List<UUID> list = new ArrayList<>(recent);
        java.util.Collections.reverse(list);
        return list;
    }

    Path dir() {
        return dir;
    }

    void addRecent(Set<UUID> players) {
        for (UUID id : players) {
            if (recent.size() >= MAX_RECENT) {
                break;
            }
            recent.add(id);
            recentDirty = true;
        }
    }

    // ---------------------------------------------------------------- interne

    private Entry entry(UUID player) {
        Entry entry = loaded.get(player);
        if (entry == null) {
            entry = new Entry(load(player));
            loaded.put(player, entry);
        }
        entry.used = server == null ? 0 : server.getTickCount();
        return entry;
    }

    private <T> T parse(UUID player, Entry entry, PlayerSection<T> section) {
        if (!entry.raw.contains(section.key(), Tag.TAG_COMPOUND)) {
            return section.empty().get();
        }
        try {
            T value = section.reader().apply(entry.raw.getCompound(section.key()));
            entry.raw.remove(section.key());
            return value;
        } catch (RuntimeException e) {
            // La partie illisible reste dans le fichier telle quelle : rien n'est écrasé.
            ArcadiaDungeon.LOGGER.error("Données {} du joueur {} illisibles, gardées telles quelles : {}",
                    section.key(), player, e.toString());
            return section.empty().get();
        }
    }

    private CompoundTag load(UUID player) {
        CompoundTag waiting = pending.get(player);
        if (waiting != null) {
            return waiting.copy();
        }
        if (dir == null) {
            return new CompoundTag();
        }
        Path file = file(player);
        if (!Files.exists(file)) {
            return new CompoundTag();
        }
        try {
            return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        } catch (IOException | RuntimeException e) {
            Path bad = file.resolveSibling(player + ".dat.corrupt-" + System.currentTimeMillis());
            try {
                Files.move(file, bad);
            } catch (IOException ignored) {
                // Le fichier reste en place : il sera écrasé seulement si le joueur change quelque chose.
            }
            ArcadiaDungeon.LOGGER.error("Données du joueur {} illisibles, mises de côté dans {} : {}", player,
                    bad.getFileName(), e.toString());
            return new CompoundTag();
        }
    }

    private void save(UUID player, Entry entry) {
        if (!entry.dirty || dir == null) {
            return;
        }
        entry.dirty = false;
        CompoundTag snapshot = entry.raw.copy();
        entry.values.forEach((section, value) -> {
            CompoundTag tag = write(section, value);
            if (tag == null || tag.isEmpty()) {
                snapshot.remove(section.key());
            } else {
                snapshot.put(section.key(), tag);
            }
        });
        snapshot.putInt("version", VERSION);
        pending.put(player, snapshot);
        writes++;
        Path file = file(player);
        io.execute(() -> {
            if (writeFile(file, snapshot)) {
                pending.remove(player, snapshot);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> CompoundTag write(PlayerSection<T> section, Object value) {
        return section.writer().apply((T) value);
    }

    private Path file(UUID player) {
        return dir.resolve(player + ".dat");
    }

    /** Écriture atomique (fichier temporaire puis déplacement) ; vrai si elle a réussi. */
    static boolean writeFile(Path file, CompoundTag tag) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            NbtIo.writeCompressed(tag, tmp);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.error("Écriture de {} ratée : {}", file.getFileName(), e.toString());
            return false;
        }
    }

    private CompoundTag recentTag() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        recent.forEach(id -> list.add(NbtUtils.createUUID(id)));
        tag.put("players", list);
        return tag;
    }

    private void readRecent() {
        Path file = dir.resolve(RECENT_FILE);
        if (!Files.exists(file)) {
            return;
        }
        try {
            ListTag list = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getList("players",
                    Tag.TAG_INT_ARRAY);
            Set<UUID> seen = new LinkedHashSet<>();
            for (int i = 0; i < list.size() && seen.size() < MAX_RECENT; i++) {
                seen.add(NbtUtils.loadUUID(list.get(i)));
            }
            recent.addAll(seen);
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("Liste des joueurs récents illisible, oubliée : {}", e.toString());
        }
    }
}
