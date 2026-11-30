package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Essais de pièges hors partie (éditeur de donjon, {@code /arcadia_dungeon traptest}) : un petit
 * {@link MarkerRuntime} des seuls pièges, en mode aperçu (personne n'est blessé ni poussé), qui tourne au tick du
 * serveur jusqu'à la fin du coup puis retire ses noyaux. Un essai par joueur, {@value #MAX} au plus.
 */
public final class TrapPreviews {

    static final int MAX = 8;
    /** Durée maximale d'un essai (ticks), au cas où un piège ne finirait pas. */
    static final int LIMIT = 600;
    /** Fin d'un essai après la fin du coup : le temps de voir la retombée. */
    static final int LINGER = 30;

    private static final class Preview {
        final MarkerRuntime runtime;
        final List<ArcaneTrap> traps;
        int age;
        int done = -1;

        Preview(MarkerRuntime runtime) {
            this.runtime = runtime;
            this.traps = runtime.traps();
        }
    }

    private static final Map<UUID, Preview> PREVIEWS = new HashMap<>();

    private TrapPreviews() {}

    /**
     * Lance l'essai du piège {@code id} parmi {@code markers} (marqueurs du monde ; seuls les pièges {@code trap}
     * sont gardés, liens entre eux compris).
     *
     * @return faux si le piège n'existe pas ou si trop d'essais tournent
     */
    public static boolean start(ServerPlayer player, ServerLevel level, List<InstanceMarkers.Placed> markers, String id) {
        stop(player.getUUID());
        if (PREVIEWS.size() >= MAX) {
            return false;
        }
        List<InstanceMarkers.Placed> traps = new ArrayList<>();
        InstanceMarkers.Placed chosen = null;
        for (InstanceMarkers.Placed placed : markers) {
            if (placed.type() == MarkerType.TRAP) {
                traps.add(placed);
                if (placed.id().equals(id)) {
                    chosen = placed;
                }
            }
        }
        if (chosen == null) {
            return false;
        }
        List<ServerPlayer> viewers = new ArrayList<>(1);
        viewers.add(player);
        MarkerContext context = new MarkerContext(level, viewers, 0, MarkerContext.WaveSink.NONE,
                MarkerContext.Rooms.NONE, true);
        MarkerRuntime runtime = new MarkerRuntime(context, traps);
        runtime.start();
        runtime.force(chosen.room(), chosen.id());
        PREVIEWS.put(player.getUUID(), new Preview(runtime));
        return true;
    }

    /**
     * Pose un piège d'essai devant le joueur (commande {@code traptest}) : zone de 3 x 3 ou ligne de 5 blocs dans
     * la direction du regard.
     */
    public static boolean spawn(ServerPlayer player, TrapKind kind) {
        Facing facing = switch (player.getDirection()) {
            case EAST -> Facing.EAST;
            case SOUTH -> Facing.SOUTH;
            case WEST -> Facing.WEST;
            default -> Facing.NORTH;
        };
        BlockPos feet = player.blockPosition();
        return spawnAt(player, kind, feet.offset(facing.dx() * 3, 0, facing.dz() * 3), facing, 8);
    }

    /** Piège d'essai {@code kind} posé en {@code at} (niveau des pieds), tourné vers {@code facing}. */
    public static boolean spawnAt(ServerPlayer player, TrapKind kind, BlockPos at, Facing facing, int radius) {
        String shape;
        if (kind.shape() == TrapKind.Shape.ZONE) {
            shape = "\"box\": { \"min\": [" + (at.getX() - 1) + ", " + at.getY() + ", " + (at.getZ() - 1)
                    + "], \"max\": [" + (at.getX() + 1) + ", " + at.getY() + ", " + (at.getZ() + 1) + "] }";
        } else {
            shape = "\"pos\": [" + at.getX() + ", " + at.getY() + ", " + at.getZ() + "]";
        }
        String json = "[{ \"id\": \"essai\", \"type\": \"trap\", " + shape + ", \"facing\": \"" + facing.id()
                + "\", \"params\": { \"kind\": \"" + kind.id() + "\", \"trigger\": \"linked\", \"length\": 5,"
                + " \"radius\": " + radius + ", \"once\": true } }]";
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString(json), "traptest");
        List<InstanceMarkers.Placed> placed = new ArrayList<>();
        for (Marker marker : markers) {
            placed.add(InstanceMarkers.Placed.of(0, marker));
        }
        return start(player, player.serverLevel(), placed, "essai");
    }

    /** Essais en cours (tests). */
    public static int active() {
        return PREVIEWS.size();
    }

    /** Pièges de l'essai en cours d'un joueur (tests). */
    public static List<ArcaneTrap> traps(UUID player) {
        Preview preview = PREVIEWS.get(player);
        return preview == null ? List.of() : preview.traps;
    }

    public static void tick() {
        if (PREVIEWS.isEmpty()) {
            return;
        }
        Iterator<Preview> it = PREVIEWS.values().iterator();
        while (it.hasNext()) {
            Preview preview = it.next();
            preview.runtime.tick();
            preview.age++;
            if (preview.done < 0 && allFinished(preview)) {
                preview.done = preview.age;
            }
            if (preview.age > LIMIT || preview.done >= 0 && preview.age - preview.done > LINGER) {
                preview.runtime.close();
                it.remove();
            }
        }
    }

    private static boolean allFinished(Preview preview) {
        for (ArcaneTrap trap : preview.traps) {
            if (trap.fired() > 0 && !trap.finished() || trap.state() == TrapCoreEntity.TELEGRAPH) {
                return false;
            }
        }
        return true;
    }

    public static void stop(UUID player) {
        Preview preview = PREVIEWS.remove(player);
        if (preview != null) {
            preview.runtime.close();
        }
    }

    /** Arrêt du serveur : noyaux retirés. */
    public static void clear() {
        for (Preview preview : PREVIEWS.values()) {
            try {
                preview.runtime.close();
            } catch (RuntimeException e) {
                ArcadiaDungeon.LOGGER.warn("Essai de piège mal fermé", e);
            }
        }
        PREVIEWS.clear();
    }
}
