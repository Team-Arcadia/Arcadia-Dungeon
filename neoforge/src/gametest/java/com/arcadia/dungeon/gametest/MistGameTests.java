package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.mist.MistTravel;
import com.arcadia.dungeon.mist.OrbTint;
import com.arcadia.dungeon.net.MistScene;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Sceptre de brume : refus des non-opérateurs, aller-retour qui rend position et dimension, déconnexion pendant le
 * voyage ou dans la salle (retour au point d'origine à la reconnexion), nettoyage des sièges. Le serveur de GameTest
 * ne charge pas la dimension de la salle : le Nether en tient lieu (sans construction). Espace de tests à part
 * ({@code arcadia_dungeon_mist}) : {@code -Pgametests=mist} les joue seuls.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_mist")
@PrefixGameTestTemplate(false)
public final class MistGameTests {

    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();
    private static final java.util.Set<UUID> OPS = ConcurrentHashMap.newKeySet();
    private static final int TRAVEL = MistTravel.COVER_TICKS + 3;

    private MistGameTests() {}

    private static ServerLevel hall(GameTestHelper helper) {
        // Le Nether s'il existe (aller-retour entre dimensions), sinon le niveau du test (loin de la zone du test).
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "pas de Nether sur le serveur de test");
        MistTravel.INSTANCE.useTestTarget(nether);
        MistTravel.INSTANCE.useOperators(player -> OPS.contains(player.getUUID()));
        MistTravel.INSTANCE.useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        return nether;
    }

    private static ServerPlayer player(GameTestHelper helper, boolean op) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 37, 12);
        if (op) {
            OPS.add(player.getUUID());
        }
        return player;
    }

    private static void done(GameTestHelper helper, ServerPlayer player) {
        OPS.remove(player.getUUID());
        SENT.remove(player.getUUID());
        leave(player);
    }

    /**
     * Le joueur factice de GameTest reste sinon dans le monde jusqu'à l'arrêt : joueur le plus proche de tous les
     * mobs, il fait disparaître sur-le-champ (trop loin de lui) ceux posés par les tests suivants.
     */
    static void leave(ServerPlayer player) {
        if (player.server.getPlayerList().getPlayer(player.getUUID()) == player) {
            player.server.getPlayerList().remove(player);
        }
    }

    private static int last(ServerPlayer player) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (sent.get(i) instanceof MistScene scene) {
                return scene.kind();
            }
        }
        return -1;
    }

    private static void departs(GameTestHelper helper, ServerPlayer player, int charge) {
        helper.assertTrue(MistTravel.INSTANCE.mayUse(player), "opérateur non reconnu");
        helper.assertTrue(MistTravel.INSTANCE.release(player, charge), "départ refusé (en vie : " + player.isAlive()
                + ", en route : " + MistTravel.INSTANCE.travelling(player.getUUID()) + ")");
    }

    private static void assertHome(GameTestHelper helper, ServerPlayer player, double x, double y, double z) {
        helper.assertTrue(player.level() == helper.getLevel(), "dimension non rendue : " + player.level().dimension());
        helper.assertTrue(player.distanceToSqr(x, y, z) < 1e-4, "position non rendue : " + player.position());
        helper.assertTrue(Math.abs(player.getYRot() - 37) < 0.01f && Math.abs(player.getXRot() - 12) < 0.01f,
                "regard non rendu");
        helper.assertTrue(player.getVehicle() == null, "joueur resté assis");
        helper.assertFalse(player.hasData(com.arcadia.dungeon.player.PlayerAttachments.MIST_ORIGIN), "point d'origine gardé");
    }

    @GameTest(template = "empty", batch = "mist_refuse")
    public static void nonOperatorIsRefused(GameTestHelper helper) {
        hall(helper);
        ServerPlayer player = player(helper, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MIST_SCEPTER.get()));
        helper.assertFalse(ModItems.MIST_SCEPTER.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND)
                .getResult().consumesAction(), "le sceptre se charge pour un non-opérateur");
        helper.assertFalse(MistTravel.INSTANCE.release(player, 200), "voyage accordé à un non-opérateur");
        helper.assertFalse(MistTravel.INSTANCE.travelling(player.getUUID()), "voyage en cours");
        helper.assertFalse(player.hasData(com.arcadia.dungeon.player.PlayerAttachments.MIST_ORIGIN), "origine notée");
        helper.assertTrue(last(player) == -1, "cinématique envoyée à un non-opérateur");
        OPS.add(player.getUUID());
        helper.assertFalse(MistTravel.INSTANCE.release(player, MistTravel.CHARGE_TICKS - 1), "charge trop courte acceptée");
        done(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "mist_trip", timeoutTicks = 200)
    public static void roundTripRestoresPositionAndDimension(GameTestHelper helper) {
        ServerLevel hall = hall(helper);
        ServerPlayer player = player(helper, true);
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        departs(helper, player, MistTravel.CHARGE_TICKS);
        helper.assertTrue(last(player) == MistScene.DEPART, "cinématique de départ absente");
        helper.assertTrue(player.level() == helper.getLevel(), "téléporté avant que la brume couvre l'écran");
        helper.startSequence()
                .thenIdle(TRAVEL)
                .thenExecute(() -> {
                    helper.assertTrue(player.level() == hall && player.distanceToSqr(-18.5, 124, 0.5) < 4,
                            "pas arrivé au siège : " + player.position());
                    helper.assertTrue(last(player) == MistScene.ARRIVE, "arrivée non annoncée");
                    helper.assertTrue(player.getVehicle() instanceof Display.ItemDisplay, "joueur non assis");
                    MistTravel.INSTANCE.setTint(player.server, OrbTint.RED);
                    helper.assertTrue(MistTravel.INSTANCE.tint(player.server) == OrbTint.RED, "teinte non gardée");
                    MistTravel.INSTANCE.setTint(player.server, OrbTint.BLUE);
                    helper.assertTrue(MistTravel.INSTANCE.leave(player), "retour refusé");
                    helper.assertTrue(last(player) == MistScene.LEAVE, "cinématique de retour absente");
                })
                .thenIdle(TRAVEL)
                .thenExecute(() -> {
                    assertHome(helper, player, x, y, z);
                    helper.assertTrue(last(player) == MistScene.BACK, "retour non annoncé");
                    helper.assertFalse(MistTravel.INSTANCE.travelling(player.getUUID()), "voyage non fini");
                    done(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "mist_disconnect", timeoutTicks = 200)
    public static void disconnectDuringTravelReturnsHome(GameTestHelper helper) {
        hall(helper);
        ServerPlayer player = player(helper, true);
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        Entity[] seat = new Entity[1];
        departs(helper, player, MistTravel.CHARGE_TICKS + 5);
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    // Déconnexion pendant la montée de brume, avant la téléportation.
                    MistTravel.INSTANCE.simulateReconnect(player);
                    helper.assertFalse(MistTravel.INSTANCE.travelling(player.getUUID()), "voyage gardé");
                    assertHome(helper, player, x, y, z);
                    departs(helper, player, MistTravel.CHARGE_TICKS);
                })
                .thenIdle(TRAVEL)
                .thenExecute(() -> {
                    seat[0] = player.getVehicle();
                    helper.assertTrue(seat[0] != null, "pas assis dans la salle");
                    // Déconnexion assis dans la salle.
                    MistTravel.INSTANCE.simulateReconnect(player);
                    assertHome(helper, player, x, y, z);
                    helper.assertTrue(seat[0] != null && !seat[0].isAlive(), "siège laissé");
                    done(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "mist_cleanup", timeoutTicks = 200)
    public static void emptySeatsAreRemoved(GameTestHelper helper) {
        ServerLevel hall = hall(helper);
        ServerPlayer player = player(helper, true);
        Entity[] seat = new Entity[1];
        departs(helper, player, MistTravel.CHARGE_TICKS);
        helper.startSequence()
                .thenIdle(TRAVEL)
                .thenExecute(() -> {
                    seat[0] = player.getVehicle();
                    helper.assertTrue(seat[0] instanceof Display.ItemDisplay
                            && seat[0].getTags().contains("arcadia_dungeon_mist_seat"), "pas assis");
                    player.stopRiding();
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertFalse(seat[0].isAlive(), "siège vide gardé");
                    helper.assertTrue(MistTravel.INSTANCE.leave(player), "retour refusé");
                })
                .thenIdle(TRAVEL)
                .thenExecute(() -> {
                    helper.assertTrue(player.level() == helper.getLevel(), "pas revenu");
                    helper.assertFalse(MistTravel.INSTANCE.travelling(player.getUUID()), "voyage resté");
                    done(helper, player);
                })
                .thenSucceed();
    }
}
