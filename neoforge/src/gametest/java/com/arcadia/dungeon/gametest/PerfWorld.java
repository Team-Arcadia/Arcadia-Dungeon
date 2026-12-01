package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Joueurs factices du banc et comptes du monde (entités, chunks, niveaux, tables internes du mod). */
final class PerfWorld {

    private static final AtomicInteger NAMES = new AtomicInteger();

    private PerfWorld() {}

    /**
     * Joueur factice ajouté au niveau (les ennemis le voient et le visent) : il prend les coups, événements compris,
     * mais ne meurt jamais (FakePlayer ignore la mort, le banc remet sa vie au maximum à chaque tick). Il ne tique
     * pas : ni déplacement, ni attaque de sa part.
     */
    static final class BenchPlayer extends FakePlayer {
        BenchPlayer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "ad_b" + NAMES.incrementAndGet()));
        }

        @Override
        public boolean isInvulnerableTo(DamageSource source) {
            return false;
        }
    }

    static BenchPlayer join(ServerLevel level, BlockPos at) {
        BenchPlayer player = new BenchPlayer(level);
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addNewPlayer(player);
        ArcadiaDungeon.runs().trackPlayer(player);
        return player;
    }

    static void leave(ServerPlayer player) {
        if (player.level() instanceof ServerLevel level) {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
    }

    /** Recale le joueur dans la carte des chunks après un déplacement (un vrai joueur le fait à son tick). */
    static void track(ServerPlayer player) {
        player.setHealth(player.getMaxHealth());
        if (player.level() instanceof ServerLevel level && !player.isRemoved()) {
            level.getChunkSource().move(player);
        }
    }

    /** Comptes du monde à un instant. */
    record Counts(int entities, int modEntities, int loadedChunks, int forcedChunks, int levels, int slots) {
        @Override
        public String toString() {
            return "entités " + entities + " (mod " + modEntities + "), chunks chargés " + loadedChunks
                    + ", chunks forcés ou tenus " + forcedChunks + ", niveaux " + levels + ", emplacements " + slots;
        }
    }

    static Counts counts(ServerLevel level) {
        int entities = 0;
        int mod = 0;
        for (Entity entity : level.getAllEntities()) {
            entities++;
            if (BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals(ArcadiaDungeon.MOD_ID)) {
                mod++;
            }
        }
        int levels = 0;
        for (ServerLevel ignored : level.getServer().getAllLevels()) {
            levels++;
        }
        return new Counts(entities, mod, level.getChunkSource().getLoadedChunksCount(),
                // Chunks forcés du jeu et chunks tenus par ticket du mod (construction, partie, nettoyage).
                level.getForcedChunks().size() + com.arcadia.dungeon.world.InstanceChunks.heldChunks(),
                levels, InstanceSlots.occupied(level).size());
    }

    // ---------------------------------------------------------------- tables internes

    /**
     * Taille de chaque table (Map, Collection) des services du mod, trouvées par réflexion depuis les champs
     * statiques d'{@link ArcadiaDungeon} et de quelques classes à état statique, sur deux niveaux d'objets du mod.
     */
    static Map<String, Integer> tables() {
        Map<String, Integer> sizes = new TreeMap<>();
        Set<Object> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (Class<?> owner : new Class<?>[]{ArcadiaDungeon.class, com.arcadia.dungeon.mist.MistTravel.class,
                com.arcadia.dungeon.marker.TrapPreviews.class, com.arcadia.dungeon.marker.SpawnPreviews.class,
                com.arcadia.dungeon.fxlab.SpellLab.class}) {
            for (Field field : owner.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    walk(owner.getSimpleName() + "." + field.getName(), read(field, null), sizes, seen, 0);
                }
            }
        }
        return sizes;
    }

    private static void walk(String path, Object value, Map<String, Integer> sizes, Set<Object> seen, int depth) {
        if (value == null || !seen.add(value)) {
            return;
        }
        if (value instanceof Map<?, ?> map) {
            sizes.put(path, map.size());
            return;
        }
        if (value instanceof Collection<?> collection) {
            sizes.put(path, collection.size());
            return;
        }
        if (depth >= 3 || !value.getClass().getName().startsWith("com.arcadia.dungeon")
                || value.getClass().getName().contains("DataRegistry") || value instanceof Enum<?>) {
            return;
        }
        for (Class<?> type = value.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
                    walk(path + "." + field.getName(), read(field, value), sizes, seen, depth + 1);
                }
            }
        }
    }

    private static Object read(Field field, Object owner) {
        try {
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
