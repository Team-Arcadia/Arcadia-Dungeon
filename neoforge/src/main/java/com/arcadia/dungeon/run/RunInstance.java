package com.arcadia.dungeon.run;

import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.run.Run;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Une partie et son instance dans le monde. Les actions de jeu passent par ici pour que leurs
 * conséquences soient appliquées aussitôt.
 */
public final class RunInstance {

    private final RunManager manager;
    private final Run run;
    private final Set<UUID> entered = new HashSet<>();
    /** Membres du lobby qui se disent prêts ; l'hôte l'est toujours. */
    private final Set<UUID> ready = new HashSet<>();
    private ServerLevel level;
    private PreparedDungeon dungeon;
    private InstanceSlots.Slot slot;
    private InstanceMarkers markers = InstanceMarkers.EMPTY;
    private boolean building;
    private boolean cleanupQueued;
    /** Fin forcée par une commande de débogage (sans l'option debugLoot) : victoire sans butin ni progression. */
    private volatile boolean debugForced;
    /** Chunks de l'instance tenus chargés, rendus par le nettoyage. */
    private com.arcadia.dungeon.world.InstanceChunks.Hold chunks;

    RunInstance(RunManager manager, Run run) {
        this.manager = manager;
        this.run = run;
    }

    public boolean debugForced() {
        return debugForced;
    }

    public void markDebugForced() {
        debugForced = true;
    }

    public void clearDebugForced() {
        debugForced = false;
    }

    /** Lecture seule : les appels qui changent la partie passent par les méthodes ci-dessous. */
    public Run run() {
        return run;
    }

    public DungeonDefinition definition() {
        return run.dungeon();
    }

    public RunPhase phase() {
        return run.phase();
    }

    /** Présent dès que le donjon est en construction. */
    public Optional<ServerLevel> level() {
        return Optional.ofNullable(level);
    }

    public Optional<PreparedDungeon> dungeon() {
        return Optional.ofNullable(dungeon);
    }

    /** Origine du donjon dans le niveau. */
    public Optional<BlockPos> origin() {
        return Optional.ofNullable(slot).map(InstanceSlots.Slot::origin);
    }

    /** Marqueurs de l'instance en coordonnées du monde ; vide avant la construction. */
    public InstanceMarkers markers() {
        return markers;
    }

    public Optional<BoundingBox> bounds() {
        return Optional.ofNullable(slot).map(InstanceSlots.Slot::bounds);
    }

    public BlockPos playerSpawn() {
        return dungeon.playerSpawn(slot.origin());
    }

    /** Joueurs entrés dans le donjon, dont l'état est à rendre. */
    public Set<UUID> entered() {
        return Set.copyOf(entered);
    }

    public boolean hasEntered(UUID player) {
        return entered.contains(player);
    }

    /** L'hôte est toujours prêt. */
    public boolean isReady(UUID player) {
        return player.equals(run.host()) || ready.contains(player);
    }

    /** Tous les membres actuels sont prêts. */
    public boolean everyoneReady() {
        return run.players().stream().allMatch(member -> isReady(member.id()));
    }

    // ---------------------------------------------------------------- actions (T3)

    public void enterRoom(UUID player, int room) {
        run.enterRoom(player, room);
        manager.flush(this);
    }

    public void clearRoom(int room) {
        run.clearRoom(room);
        manager.flush(this);
    }

    public void startBoss(UUID player) {
        run.startBoss(player);
        manager.flush(this);
    }

    public void startBossPhaseTwo() {
        run.startBossPhaseTwo();
        manager.flush(this);
    }

    public void defeatBoss() {
        run.defeatBoss();
        manager.flush(this);
    }

    /** La partie ne peut pas continuer : fin en abandon, sans récompense. */
    public void abort() {
        run.abort();
        manager.flush(this);
    }

    // ---------------------------------------------------------------- interne

    void setInstance(ServerLevel level, PreparedDungeon dungeon, InstanceSlots.Slot slot) {
        this.level = level;
        this.dungeon = dungeon;
        this.slot = slot;
        this.markers = dungeon.markers(slot.origin());
        this.building = true;
    }

    void holdChunks(com.arcadia.dungeon.world.InstanceChunks.Hold chunks) {
        this.chunks = chunks;
    }

    /** Prise des chunks de l'instance, passée au nettoyage (qui la rend), ou {@code null}. */
    com.arcadia.dungeon.world.InstanceChunks.Hold takeChunks() {
        com.arcadia.dungeon.world.InstanceChunks.Hold taken = chunks;
        chunks = null;
        return taken;
    }

    InstanceSlots.Slot slot() {
        return slot;
    }

    boolean building() {
        return building;
    }

    void buildFinished() {
        building = false;
    }

    /** @return vrai la première fois seulement */
    boolean queueCleanup() {
        if (cleanupQueued) {
            return false;
        }
        cleanupQueued = true;
        return true;
    }

    /** @return le nouvel état */
    boolean toggleReady(UUID player) {
        if (!ready.remove(player)) {
            ready.add(player);
            return true;
        }
        return false;
    }

    void unready(UUID player) {
        ready.remove(player);
    }

    void markEntered(UUID player) {
        entered.add(player);
    }

    boolean unmarkEntered(UUID player) {
        return entered.remove(player);
    }
}
