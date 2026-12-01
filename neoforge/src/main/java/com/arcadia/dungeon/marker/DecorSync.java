package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.core.dungeon.Atmosphere;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.net.ActZones;
import com.arcadia.dungeon.net.DecorState;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Décors en volume (marqueurs {@code decor}) et atmosphère d'une partie : envoyés aux joueurs à l'entrée dans
 * l'instance, effacés à leur sortie. Aucune entité, aucun tick : la liste est calculée une fois par partie (marqueurs
 * déjà tournés avec leur pièce par {@link InstanceMarkers}).
 */
public final class DecorSync implements RunListener {

    /** Liste calculée au premier envoi d'une partie. */
    private final Map<RunInstance, List<DecorState.Decor>> lists = new WeakHashMap<>();
    private final Map<RunInstance, ActZones> zones = new WeakHashMap<>();

    @Override
    public void playerEntered(RunInstance run, ServerPlayer player) {
        List<DecorState.Decor> decors = lists.computeIfAbsent(run, r -> decors(r.markers()));
        long key = run.origin().map(BlockPos::asLong).orElse(0L);
        send(player, key, run.definition().atmosphere(), decors);
        PacketDistributor.sendToPlayer(player, zones.computeIfAbsent(run, DecorSync::zones));
    }

    /** Zones des actes d'une partie (vide pour un kit sans acte) : une boîte par pièce. */
    public static ActZones zones(RunInstance run) {
        var dungeon = run.dungeon().orElse(null);
        BlockPos origin = run.origin().orElse(null);
        if (dungeon == null || origin == null || dungeon.layout().acts().isEmpty()) {
            return ActZones.none();
        }
        List<ActZones.Zone> out = new ArrayList<>();
        var pieces = dungeon.layout().pieces();
        for (int i = 0; i < pieces.size() && out.size() < ActZones.MAX; i++) {
            var info = pieces.get(i).definition().act();
            if (info == null || info.act().isEmpty()) {
                continue;
            }
            var box = dungeon.pieceBounds(origin, i);
            out.add(new ActZones.Zone(info.act(), box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                    box.maxZ()));
        }
        return new ActZones(run.definition().kit(), out);
    }

    @Override
    public void playerRespawned(RunInstance run, ServerPlayer player) {
        playerEntered(run, player);
    }

    @Override
    public void playerLeaving(RunInstance run, ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, DecorState.reset());
        PacketDistributor.sendToPlayer(player, ActZones.none());
    }

    @Override
    public void ended(RunInstance run, com.arcadia.dungeon.core.run.RunResult result) {
        lists.remove(run);
        zones.remove(run);
    }

    /** Parties dont la liste est gardée (tests). */
    public int tracked() {
        return lists.size();
    }

    /** Décors d'un donjon posé par {@code /arcadia_dungeon generate} (sans définition : aucune atmosphère). */
    public static void sendGenerated(ServerPlayer player, BlockPos origin, InstanceMarkers markers) {
        send(player, origin.asLong(), Atmosphere.NONE, decors(markers));
    }

    /** Envoie la liste par morceaux bornés ; le premier porte l'atmosphère et remplace ce que le client avait. */
    public static void send(ServerPlayer player, long key, Atmosphere atmosphere, List<DecorState.Decor> decors) {
        int total = Math.min(decors.size(), DecorState.MAX_TOTAL);
        int from = 0;
        do {
            int to = Math.min(total, from + DecorState.MAX_PART);
            PacketDistributor.sendToPlayer(player, new DecorState(from == 0 ? DecorState.BEGIN : DecorState.PART, key,
                    from == 0 ? atmosphere : Atmosphere.NONE, decors.subList(from, to)));
            from = to;
        } while (from < total);
    }

    /** Décors des marqueurs d'une instance, en coordonnées du monde, bornés à {@link DecorState#MAX_TOTAL}. */
    public static List<DecorState.Decor> decors(InstanceMarkers markers) {
        return decors(markers.all());
    }

    /** Morceaux envoyés pour {@code count} décors (au moins un : il porte l'atmosphère). */
    public static int parts(int count) {
        int total = Math.min(count, DecorState.MAX_TOTAL);
        return Math.max(1, (total + DecorState.MAX_PART - 1) / DecorState.MAX_PART);
    }

    /** Décors d'une liste de marqueurs posés (coordonnées du monde). */
    public static List<DecorState.Decor> decors(List<InstanceMarkers.Placed> markers) {
        List<DecorState.Decor> out = new ArrayList<>();
        for (InstanceMarkers.Placed placed : markers) {
            if (placed.type() != MarkerType.DECOR || out.size() >= DecorState.MAX_TOTAL) {
                continue;
            }
            Marker m = placed.marker();
            int kind = Arrays.asList(DecorState.KINDS).indexOf(m.params().text("kind"));
            if (kind < 0) {
                continue;
            }
            out.add(new DecorState.Decor(kind, facing(m.facing()), m.params().integer("length"),
                    (float) m.params().number("scale"), m.params().integer("variant"),
                    m.min().x(), m.min().y(), m.min().z(), m.max().x(), m.max().y(), m.max().z()));
        }
        return List.copyOf(out);
    }

    private static int facing(Facing facing) {
        if (facing == null) {
            return 2;
        }
        return switch (facing) {
            case NORTH -> 0;
            case EAST -> 1;
            case WEST -> 3;
            default -> 2;
        };
    }
}
