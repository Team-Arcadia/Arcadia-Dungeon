package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Chunks tenus chargés pour une instance, l'atelier ou une pose : tickets de région (chargement asynchrone par le
 * jeu, jamais de chargement bloquant), seulement les chunks demandés, libérés à la fin. Les tickets ne survivent pas
 * à un arrêt ; les anciens chunks forcés des versions précédentes sont purgés au démarrage.
 */
public final class InstanceChunks {

    /** Clé du ticket : un numéro par prise, pour que deux prises d'un même chunk ne se confondent pas. */
    private static final TicketType<Long> TICKET = TicketType.create("arcadia_dungeon_instance", Long::compare);
    /** Niveau 31 comme un chunk forcé : entités actives ; tickets « qui font tourner » (forceTicks) de NeoForge. */
    private static final int DISTANCE = 2;

    private static final Set<Hold> HOLDS = new LinkedHashSet<>();
    private static final Map<Key, Hold> BY_BOX = new HashMap<>();
    private static long nextId = 1;
    /** Tests et atelier : chargement bloquant permis (voir {@link WorldWork#finishNowForTest()}, {@link #force}). */
    static boolean syncForTest;
    private static int heldChunks;

    private record Key(ResourceKey<Level> dimension, BoundingBox box) {}

    /** Une prise de chunks ; {@link #release()} est sans effet la seconde fois. */
    public static final class Hold {
        private final ServerLevel level;
        private final long[] chunks;
        private final long id;
        private int readyCursor;
        private long[] watched;
        private boolean released;

        private Hold(ServerLevel level, long[] chunks, long id) {
            this.level = level;
            this.chunks = chunks;
            this.id = id;
        }

        public ServerLevel level() {
            return level;
        }

        public int size() {
            return chunks.length;
        }

        public boolean released() {
            return released;
        }

        /**
         * Vrai quand tous les chunks et leurs voisins directs sont chargés et prêts (sans jamais en charger un) : une
         * pose qui lit un voisin de l'autre côté d'un bord ne déclenche pas de chargement bloquant. Les voisins sont
         * chargés par le même ticket (niveau 32 et 33).
         */
        public boolean ready() {
            if (watched == null) {
                LongLinkedOpenHashSet around = new LongLinkedOpenHashSet();
                for (long chunk : chunks) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            around.add(ChunkPos.asLong(ChunkPos.getX(chunk) + dx, ChunkPos.getZ(chunk) + dz));
                        }
                    }
                }
                watched = around.toLongArray();
            }
            while (readyCursor < watched.length) {
                long chunk = watched[readyCursor];
                if (syncForTest && !released) {
                    level.getChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
                }
                if (released || level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) == null) {
                    return false;
                }
                readyCursor++;
            }
            return !released;
        }

        boolean holds(int chunkX, int chunkZ) {
            long wanted = ChunkPos.asLong(chunkX, chunkZ);
            for (long chunk : chunks) {
                if (chunk == wanted) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Rend les chunks, progressivement (file commune, quelques tickets par tick) pour que le jeu ne décharge pas
         * tout d'un coup. Sans effet la seconde fois.
         */
        public void release() {
            if (released) {
                return;
            }
            released = true;
            HOLDS.remove(this);
            BY_BOX.values().remove(this);
            WorldWork.submit(new Releaser(this));
        }
    }

    /** Retrait des tickets d'une prise rendue, au plus {@link #RELEASE_PER_TICK} par tick. */
    private static final int RELEASE_PER_TICK = 16;

    private static final class Releaser implements WorldWork.Task {
        private final Hold hold;
        private int next;

        private Releaser(Hold hold) {
            this.hold = hold;
        }

        @Override
        public boolean step(WorldWork.Budget budget) {
            int end = Math.min(hold.chunks.length, next + RELEASE_PER_TICK);
            while (next < end && budget.more()) {
                removeTicket(hold, hold.chunks[next++]);
            }
            return next >= hold.chunks.length;
        }

        @Override
        public void failed(RuntimeException error) {
            dropped();
        }

        @Override
        public void dropped() {
            while (next < hold.chunks.length) {
                try {
                    removeTicket(hold, hold.chunks[next++]);
                } catch (RuntimeException e) {
                    ArcadiaDungeon.LOGGER.error("Libération d'un chunk impossible", e);
                }
            }
        }

        @Override
        public String toString() {
            return "libération de " + hold.chunks.length + " chunks";
        }
    }

    private static void removeTicket(Hold hold, long chunk) {
        heldChunks--;
        hold.level.getChunkSource().removeRegionTicket(TICKET, new ChunkPos(chunk), DISTANCE, hold.id, true);
    }

    private InstanceChunks() {}

    /** Prend ces chunks (positions {@link ChunkPos#toLong()}) ; ils se chargent sur les ticks suivants. */
    public static Hold hold(ServerLevel level, long[] chunks) {
        Hold hold = new Hold(level, chunks.clone(), nextId++);
        for (long chunk : hold.chunks) {
            level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(chunk), DISTANCE, hold.id, true);
        }
        HOLDS.add(hold);
        heldChunks += hold.chunks.length;
        return hold;
    }

    /** Chunks d'une boîte. */
    public static long[] chunksOf(BoundingBox box) {
        return chunksOf(List.of(box));
    }

    /** Chunks touchés par ces boîtes, sans doublon. */
    public static long[] chunksOf(Collection<BoundingBox> boxes) {
        LongLinkedOpenHashSet chunks = new LongLinkedOpenHashSet();
        for (BoundingBox box : boxes) {
            for (int x = SectionPos.blockToSectionCoord(box.minX()); x <= SectionPos.blockToSectionCoord(box.maxX()); x++) {
                for (int z = SectionPos.blockToSectionCoord(box.minZ()); z <= SectionPos.blockToSectionCoord(box.maxZ()); z++) {
                    chunks.add(ChunkPos.asLong(x, z));
                }
            }
        }
        return new LongArrayList(chunks).toLongArray();
    }

    /**
     * Chaque tick : un niveau qui tient des chunks reste éveillé comme avec des chunks forcés (sinon, sans joueur, le
     * jeu cesse d'animer ses entités et d'en charger au bout de 300 ticks).
     */
    public static void keepAwake() {
        ServerLevel last = null;
        for (Hold hold : HOLDS) {
            if (hold.level != last) {
                last = hold.level;
                last.resetEmptyTime();
            }
        }
    }

    /** Chunks tenus en ce moment, toutes prises confondues (diagnostic). */
    public static int heldChunks() {
        return heldChunks;
    }

    /** Prises en cours (diagnostic). */
    public static int holds() {
        return HOLDS.size();
    }

    // ---------------------------------------------------------------- prise par boîte (atelier, bancs d'essai)

    /**
     * Prise par boîte, chargée tout de suite (chargement bloquant) : réservée à l'atelier de l'éditeur (une pièce,
     * quelques chunks, opérateurs seulement) et aux bancs d'essai, qui posent dans le même appel.
     */
    public static void force(ServerLevel level, BoundingBox box) {
        Key key = new Key(level.dimension(), box);
        if (!BY_BOX.containsKey(key)) {
            // Sans ticket du mod : les chunks forcés du jeu suffisent (et réveillent le niveau).
            Hold hold = new Hold(level, chunksOf(box), 0);
            hold.released = false;
            BY_BOX.put(key, hold);
            // Chunks forcés du jeu (chargement immédiat, entités animées tout de suite) ; rendus par release, ou
            // purgés au prochain démarrage.
            for (long chunk : hold.chunks) {
                level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), true);
            }
        }
    }

    public static void release(ServerLevel level, BoundingBox box) {
        Hold hold = BY_BOX.remove(new Key(level.dimension(), box));
        if (hold != null) {
            for (long chunk : hold.chunks) {
                level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false);
            }
            hold.released = true;
        }
    }

    /** Vrai si une prise en cours tient un chunk de cette boîte. */
    public static boolean isForced(ServerLevel level, BoundingBox box) {
        List<Hold> all = new ArrayList<>(HOLDS);
        all.addAll(BY_BOX.values());
        for (Hold hold : all) {
            if (hold.level != level) {
                continue;
            }
            for (int x = SectionPos.blockToSectionCoord(box.minX()); x <= SectionPos.blockToSectionCoord(box.maxX()); x++) {
                for (int z = SectionPos.blockToSectionCoord(box.minZ()); z <= SectionPos.blockToSectionCoord(box.maxZ()); z++) {
                    if (hold.holds(x, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- démarrage et arrêt

    /** Démarrage : les chunks forcés laissés par les versions précédentes (chunks forcés enregistrés) sont rendus. */
    public static void purgeLegacy(ServerLevel level) {
        if (level == null) {
            return;
        }
        long[] forced = level.getForcedChunks().toLongArray();
        for (long chunk : forced) {
            level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false);
        }
        if (forced.length > 0) {
            ArcadiaDungeon.LOGGER.info("Chunks forcés d'une ancienne version rendus : {} ({})", forced.length,
                    level.dimension().location());
        }
    }

    /** Toutes les prises d'un niveau (ou de tous si {@code null}) sont rendues. */
    public static void releaseAll(ServerLevel level) {
        for (Hold hold : new ArrayList<>(HOLDS)) {
            if (level == null || Objects.equals(hold.level, level)) {
                hold.release();
            }
        }
    }

    /** Arrêt du serveur : les tickets disparaissent avec lui ; seule la comptabilité est remise à zéro. */
    public static void forgetAll() {
        for (Hold hold : HOLDS) {
            hold.released = true;
        }
        HOLDS.clear();
        BY_BOX.clear();
        heldChunks = 0;
    }
}
