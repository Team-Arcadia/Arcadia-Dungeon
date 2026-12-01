package com.arcadia.dungeon.mist;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.net.MistScene;
import com.arcadia.dungeon.world.DungeonDimension;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Voyage vers la salle au-dessus de la brume et retour, jugé par le serveur seul. Le départ (sceptre relâché par un
 * opérateur) annonce la cinématique au client, puis la téléportation a lieu {@link #COVER_TICKS} ticks plus tard,
 * quand la brume couvre tout l'écran. Le point d'origine (dimension, position, regard) est gardé dans les données du
 * joueur jusqu'au retour : un joueur déconnecté pendant le voyage ou dans la salle y est ramené à sa reconnexion.
 * Les joueurs en voyage ou dans la salle ne prennent aucun dégât ; la salle ne se casse pas.
 */
public final class MistTravel {

    /** Ticks entre l'annonce et la téléportation (la brume couvre l'écran à ce moment côté client). */
    public static final int COVER_TICKS = 40;
    /** Charge minimale du sceptre (ticks maintenus) pour partir ou revenir. */
    public static final int CHARGE_TICKS = 24;
    /** Écart minimal entre deux changements de teinte par un même joueur. */
    public static final int TINT_INTERVAL = 8;
    private static final BiConsumer<ServerPlayer, CustomPacketPayload> NETWORK = (player, payload) -> {
        if (!player.isFakePlayer()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    };
    /** Après {@link #NETWORK} : le constructeur s'en sert. */
    public static final MistTravel INSTANCE = new MistTravel();

    private MistTravel() {}

    private enum Leg { OUT, BACK }

    private static final class Trip {
        final ServerPlayer player;
        final Leg leg;
        final int seat;
        int ticks;

        Trip(ServerPlayer player, Leg leg, int seat) {
            this.player = player;
            this.leg = leg;
            this.seat = seat;
        }
    }

    private final Map<UUID, Trip> trips = new HashMap<>();
    private final Map<UUID, Long> lastTint = new HashMap<>();
    private final MistSeats seats = new MistSeats();
    private BiConsumer<ServerPlayer, CustomPacketPayload> sink = NETWORK;
    private java.util.function.Predicate<ServerPlayer> operator = player -> player.hasPermissions(2);
    /** Tests : niveau d'arrivée à la place de la dimension de la salle, sans construction. */
    private ServerLevel testTarget;
    /** Plan ou pose de la salle en cours. */
    private boolean hallBuilding;
    /** Numéro de la construction en cours : un plan rendu après un arrêt est ignoré. */
    private int hallEpoch;

    public void register(IEventBus bus) {
        bus.addListener(ServerTickEvent.Post.class, Probe.timed(Probe.Site.MIST_TICK, event -> tick(event.getServer())));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                onLogout(player);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                onLogin(player);
                if (testTarget == null) {
                    // Couleur du sceptre (teinte de la boule) connue dès la connexion, sans mise en scène.
                    sink.accept(player, new MistScene(MistScene.SYNC, tint(player.server).ordinal()));
                }
            }
        });
        bus.addListener(LivingIncomingDamageEvent.class, Probe.timed(Probe.Site.MIST_EVENT, event -> {
            if (event.getEntity() instanceof ServerPlayer player && protectedNow(player)
                    && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(BlockEvent.BreakEvent.class, Probe.timed(Probe.Site.MIST_EVENT, event -> {
            if (event.getLevel() instanceof ServerLevel level && isHall(level)
                    && !(event.getPlayer().isCreative() && event.getPlayer().hasPermissions(2))) {
                event.setCanceled(true);
            }
        }));
        bus.addListener((ServerStoppedEvent event) -> clear());
        // Salle bâtie dès le démarrage (dans le budget commun) : prête avant le premier sceptre.
        bus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) -> {
            ServerLevel hall = target(event.getServer());
            if (hall != null && testTarget == null) {
                ensureBuilt(hall);
            }
        });
    }

    // ---------------------------------------------------------------- entrées

    /**
     * Sceptre relâché après {@code charged} ticks. Hors de la salle : départ (avec les joueurs proches selon la
     * configuration) ; dans la salle : retour. Refus si non opérateur, charge trop courte, en donjon ou déjà en route.
     */
    public boolean release(ServerPlayer player, int charged) {
        if (!mayUse(player)) {
            player.displayClientMessage(Component.translatable("arcadia_dungeon.mist.refused"), true);
            return false;
        }
        if (charged < CHARGE_TICKS || trips.containsKey(player.getUUID()) || !player.isAlive()) {
            return false;
        }
        if (isHall(player.serverLevel())) {
            return leave(player);
        }
        if (player.level().dimension() == DungeonDimension.KEY) {
            player.displayClientMessage(Component.translatable("arcadia_dungeon.mist.not_here"), true);
            return false;
        }
        if (target(player.server) == null) {
            player.displayClientMessage(Component.translatable("arcadia_dungeon.mist.unavailable"), true);
            return false;
        }
        int seat = 0;
        start(player, seat++);
        int radius = MistConfig.companionRadius();
        if (radius > 0) {
            for (ServerPlayer other : player.serverLevel().players()) {
                if (other != player && other.isAlive() && !other.isSpectator() && !trips.containsKey(other.getUUID())
                        && other.distanceToSqr(player) <= (double) radius * radius) {
                    start(other, seat++);
                }
            }
        }
        return true;
    }

    /** Retour depuis la salle (porte de lumière, sceptre ou commande). */
    public boolean leave(ServerPlayer player) {
        if (trips.containsKey(player.getUUID()) || !isHall(player.serverLevel())) {
            return false;
        }
        trips.put(player.getUUID(), new Trip(player, Leg.BACK, 0));
        sink.accept(player, new MistScene(MistScene.LEAVE, tint(player.server).ordinal()));
        return true;
    }

    /** Clic du sceptre sur la boule : teinte suivante. Vrai si le joueur la visait. */
    public boolean touchOrb(ServerPlayer player) {
        if (!mayUse(player) || !isHall(player.serverLevel()) || trips.containsKey(player.getUUID())) {
            return false;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        if (!MistHall.looksAtOrb(eye.x, eye.y, eye.z, look.x, look.y, look.z, 0.4)) {
            return false;
        }
        long now = player.server.overworld().getGameTime();
        Long last = lastTint.get(player.getUUID());
        if (last == null || now - last >= TINT_INTERVAL) {
            lastTint.put(player.getUUID(), now);
            setTint(player.server, tint(player.server).next());
        }
        return true;
    }

    /** Change la teinte de la boule (gardée avec le monde) et l'annonce aux joueurs de la salle. */
    public void setTint(MinecraftServer server, OrbTint tint) {
        MistState.get(server).setTint(tint);
        ServerLevel hall = target(server);
        if (hall != null) {
            for (ServerPlayer p : hall.players()) {
                sink.accept(p, new MistScene(MistScene.TINT, tint.ordinal()));
            }
        }
        if (testTarget == null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (hall == null || p.serverLevel() != hall) {
                    sink.accept(p, new MistScene(MistScene.SYNC, tint.ordinal()));
                }
            }
        }
    }

    public OrbTint tint(MinecraftServer server) {
        return MistState.get(server).tint();
    }

    /** Opérateur (permission 2) : seul autorisé à lever le sceptre. */
    public boolean mayUse(ServerPlayer player) {
        return operator.test(player);
    }

    public boolean travelling(UUID player) {
        return trips.containsKey(player);
    }

    public int trips() {
        return trips.size();
    }

    public int seatsInUse() {
        return seats.count();
    }

    // ---------------------------------------------------------------- déroulé

    /** Ticket temporaire (expire seul) : la salle est chargée et prête avant l'arrivée. */
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> PRELOAD =
            net.minecraft.server.level.TicketType.create("arcadia_dungeon_mist", java.util.Comparator.comparingLong(
                    net.minecraft.world.level.ChunkPos::toLong), COVER_TICKS + 100);

    private void start(ServerPlayer player, int seat) {
        ServerLevel hall = target(player.server);
        if (hall != null && testTarget == null) {
            hall.getChunkSource().addRegionTicket(PRELOAD, new net.minecraft.world.level.ChunkPos(0, 0), 4,
                    new net.minecraft.world.level.ChunkPos(0, 0));
            ensureBuilt(hall);
        }
        MistOrigin.remember(player);
        trips.put(player.getUUID(), new Trip(player, Leg.OUT, seat));
        sink.accept(player, new MistScene(MistScene.DEPART, tint(player.server).ordinal()));
    }

    void tick(MinecraftServer server) {
        if (!trips.isEmpty()) {
            List<UUID> done = new ArrayList<>(2);
            for (Map.Entry<UUID, Trip> e : trips.entrySet()) {
                Trip trip = e.getValue();
                if (++trip.ticks < COVER_TICKS) {
                    continue;
                }
                ServerPlayer player = trip.player;
                if (trip.leg == Leg.OUT && testTarget == null && !player.hasDisconnected()
                        && trip.ticks < COVER_TICKS + com.arcadia.dungeon.world.BuildBudget.mistWaitTicks()) {
                    ServerLevel waitHall = target(server);
                    if (waitHall != null && !ensureBuilt(waitHall)) {
                        // La brume couvre encore l'écran : la salle finit de se poser avant l'arrivée.
                        continue;
                    }
                }
                done.add(e.getKey());
                if (player.hasDisconnected()) {
                    continue;
                }
                if (trip.leg == Leg.OUT) {
                    arrive(player, trip.seat);
                } else {
                    goHome(player);
                }
            }
            for (UUID id : done) {
                trips.remove(id);
            }
        }
        ServerLevel hall = target(server);
        if (hall != null && server.getTickCount() % 5 == 0 && (!hall.players().isEmpty() || seats.count() > 0)) {
            for (ServerPlayer p : hall.players()) {
                if (!trips.containsKey(p.getUUID()) && MistHall.inDoor(p.getX(), p.getY(), p.getZ())) {
                    leave(p);
                }
            }
            seats.sweep(hall);
        }
    }

    private void arrive(ServerPlayer player, int seat) {
        ServerLevel hall = target(player.server);
        if (hall == null || !player.isAlive()) {
            MistOrigin.restore(player);
            sink.accept(player, new MistScene(MistScene.ABORT, 0));
            return;
        }
        if (testTarget == null && !ensureBuilt(hall)) {
            ArcadiaDungeon.LOGGER.warn("Salle au-dessus de la brume pas encore prête : départ annulé pour {}",
                    player.getScoreboardName());
            MistOrigin.restore(player);
            sink.accept(player, new MistScene(MistScene.ABORT, 0));
            return;
        }
        Vec3 at = MistSeats.position(seat);
        player.stopRiding();
        player.teleportTo(hall, at.x, at.y + 0.6, at.z, MistSeats.yaw(seat), 0);
        player.fallDistance = 0;
        seats.seat(hall, player, seat);
        sink.accept(player, new MistScene(MistScene.ARRIVE, tint(player.server).ordinal()));
    }

    private void goHome(ServerPlayer player) {
        seats.release(player);
        player.stopRiding();
        MistOrigin.restore(player);
        player.fallDistance = 0;
        sink.accept(player, new MistScene(MistScene.BACK, 0));
    }

    /**
     * Salle à jour ? Sinon sa pose est lancée (une seule fois) dans la file commune, étalée dans le budget.
     *
     * @return vrai si la salle est prête
     */
    private boolean ensureBuilt(ServerLevel hall) {
        MistState state = MistState.get(hall.getServer());
        if (state.built() == MistHall.VERSION) {
            return true;
        }
        if (!hallBuilding) {
            hallBuilding = true;
            int epoch = ++hallEpoch;
            long t0 = System.nanoTime();
            MinecraftServer server = hall.getServer();
            // Plan (calcul pur) hors du thread serveur, pose dans le budget commun.
            com.arcadia.dungeon.world.Planner.compute(MistHallBuilder::plan, (plan, error) -> server.execute(() -> {
                if (epoch != hallEpoch) {
                    return;
                }
                if (plan == null) {
                    hallBuilding = false;
                    ArcadiaDungeon.LOGGER.error("Plan de la salle au-dessus de la brume impossible", error);
                    return;
                }
                com.arcadia.dungeon.world.WorldWork.submit(plan.task(hall, placed -> {
                    hallBuilding = false;
                    state.setBuilt(MistHall.VERSION);
                    ArcadiaDungeon.LOGGER.info("Salle au-dessus de la brume bâtie : {} blocs en {} ms", placed,
                            (System.nanoTime() - t0) / 1_000_000);
                }, () -> hallBuilding = false));
            }));
        }
        return false;
    }

    /** Diagnostic et tests : vrai pendant le plan et la pose de la salle. */
    public boolean hallBuilding() {
        return hallBuilding;
    }

    void onLogout(ServerPlayer player) {
        trips.remove(player.getUUID());
        lastTint.remove(player.getUUID());
        seats.release(player);
    }

    void onLogin(ServerPlayer player) {
        if (MistOrigin.has(player)) {
            player.stopRiding();
            MistOrigin.restore(player);
        } else if (isHall(player.serverLevel()) && testTarget == null) {
            MistOrigin.toSpawn(player);
        }
    }

    public void clear() {
        hallBuilding = false;
        hallEpoch++;
        trips.clear();
        lastTint.clear();
        seats.clear();
    }

    // ---------------------------------------------------------------- niveaux

    private boolean protectedNow(ServerPlayer player) {
        return trips.containsKey(player.getUUID()) || isHall(player.serverLevel());
    }

    private boolean isHall(ServerLevel level) {
        return testTarget != null ? level == testTarget : level.dimension() == MistHall.KEY;
    }

    private ServerLevel target(MinecraftServer server) {
        return testTarget != null ? testTarget : server.getLevel(MistHall.KEY);
    }

    // ---------------------------------------------------------------- tests

    public void useSink(BiConsumer<ServerPlayer, CustomPacketPayload> value) {
        sink = value == null ? NETWORK : value;
    }

    /** Tests : remplace le contrôle d'opérateur ({@code null} : permission 2). */
    public void useOperators(java.util.function.Predicate<ServerPlayer> value) {
        operator = value == null ? player -> player.hasPermissions(2) : value;
    }

    public void useTestTarget(ServerLevel level) {
        testTarget = level;
    }

    /** Tests : déconnexion puis reconnexion simulées. */
    public void simulateReconnect(ServerPlayer player) {
        onLogout(player);
        onLogin(player);
    }

    /** Tests : un tick serveur. */
    public void step(MinecraftServer server) {
        tick(server);
    }
}
