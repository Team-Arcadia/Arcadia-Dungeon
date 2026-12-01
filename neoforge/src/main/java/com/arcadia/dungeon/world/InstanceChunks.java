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
        private int activeCursor;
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
         * Vrai quand la prise est prête, sans jamais charger un chunk de façon bloquante : chaque chunk pris est
         * confirmé par le jeu comme animé (entités chargées et animées, comme un chunk forcé) et ses voisins directs
         * sont chargés (une pose qui lit de l'autre côté d'un bord ne déclenche pas de chargement).
         * <p>
         * Le jeu ne confirme un chunk chargé (passage au statut plein ou animé, chargement de ses entités) que par
         * des tâches du thread serveur, qu'il n'exécute que s'il lui reste du temps avant le tick suivant : un
         * serveur chargé les repousse indéfiniment, et un chunk dont le bloc est prêt ({@code getChunkNow}) peut
         * avoir encore ses entités cachées (un mob y apparaît sans exister pour le jeu, ne bouge pas, ne reçoit
         * aucun coup). Tant que la prise attend, ces tâches sont donc exécutées ici, dans le budget du tick.
         * Tests ({@link WorldWork#finishNowForTest()}) : chargement bloquant des blocs seulement, comme l'ancien forçage.
         */
        /** {@link #ready(WorldWork.Budget)} sans exécuter de tâche du jeu. */
        public boolean ready() {
            return ready(WorldWork.Budget.none());
        }

        public boolean ready(WorldWork.Budget budget) {
            if (released) {
                return false;
            }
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
            while (true) {
                if (readyCursor < watched.length) {
                    long chunk = watched[readyCursor];
                    if (syncForTest) {
                        level.getChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
                    }
                    if (level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) != null) {
                        readyCursor++;
                        continue;
                    }
                } else if (activeCursor < chunks.length && !syncForTest) {
                    long chunk = chunks[activeCursor];
                    if (level.areEntitiesLoaded(chunk) && level.isNaturalSpawningAllowed(new ChunkPos(chunk))) {
                        activeCursor++;
                        continue;
                    }
                } else {
                    return true;
                }
                // Pas encore : tâches de chunks en attente du jeu, tant que le budget le permet.
                if (!budget.moreNow() || !level.getChunkSource().pollTask()) {
                    return false;
                }
            }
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

    /**
     * Tickets rendus par tick, toutes prises confondues. Chaque ticket tient aussi une bordure de deux chunks : rendre
     * un ticket libère six chunks en moyenne (banc : 147 tickets, 939 chunks), que le jeu enregistre et décharge sur le
     * thread serveur (jusqu'à 200 par tick sans temps libre, 40 à 90 ms). À 4 tickets par tick, il en décharge une
     * vingtaine par tick ; cinq instances finies ensemble se rendent en 4 s environ.
     */
    private static final int RELEASE_PER_TICK = 4;
    private static int releaseTick = -1;
    private static int releasedThisTick;

    /** Encore un ticket à rendre dans ce tick ? */
    private static boolean releaseBudget(ServerLevel level) {
        int tick = level.getServer().getTickCount();
        if (tick != releaseTick) {
            releaseTick = tick;
            releasedThisTick = 0;
        }
        return releasedThisTick < RELEASE_PER_TICK;
    }

    private static final class Releaser implements WorldWork.Task {

        @Override
        public boolean cleaning() {
            return true;
        }
        private final Hold hold;
        private int next;

        private Releaser(Hold hold) {
            this.hold = hold;
        }

        @Override
        public boolean step(WorldWork.Budget budget) {
            while (next < hold.chunks.length && releaseBudget(hold.level) && budget.more()) {
                removeTicket(hold, hold.chunks[next++]);
                releasedThisTick++;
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
     * Prise par boîte, chargée tout de suite (chargement bloquant) : réservée aux ouvertures directes de l'éditeur
     * (GameTests, dans leur propre monde déjà chargé) et aux bancs d'essai, qui posent dans le même appel. L'atelier
     * des joueurs passe par {@link #holdBox}.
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

    /**
     * Prise par boîte sans chargement bloquant (atelier de l'éditeur) : tickets asynchrones, prête quand
     * {@link Hold#ready(WorldWork.Budget)} le dit ; rendue par {@link #release(ServerLevel, BoundingBox)}.
     */
    public static Hold holdBox(ServerLevel level, BoundingBox box) {
        Key key = new Key(level.dimension(), box);
        Hold held = BY_BOX.get(key);
        if (held != null) {
            return held;
        }
        Hold hold = hold(level, chunksOf(box));
        BY_BOX.put(key, hold);
        return hold;
    }

    public static void release(ServerLevel level, BoundingBox box) {
        Hold hold = BY_BOX.remove(new Key(level.dimension(), box));
        if (hold == null) {
            return;
        }
        if (hold.id != 0) {
            // Prise par tickets (holdBox) : rendue progressivement.
            hold.release();
            return;
        }
        for (long chunk : hold.chunks) {
            level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false);
        }
        hold.released = true;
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
