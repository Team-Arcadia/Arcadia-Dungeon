package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.marker.SpawnPreviews;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.server.CommandPolicy;
import com.arcadia.dungeon.server.DimensionGuard;
import com.arcadia.dungeon.server.EntityMarks;
import com.arcadia.dungeon.server.ModPermissions;
import com.arcadia.dungeon.server.ServerSettings;
import com.arcadia.dungeon.skill.Turrets;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.server.permission.PermissionAPI;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Serveur public : écouteurs sans effet sur les entités des autres mods, protection des dimensions du mod, filtre des
 * commandes en liste blanche, nœuds de permission, plafond de parties et file d'attente. Espace à part
 * ({@code arcadia_dungeon_server}) : {@code -Pgametests=server}. Les réglages globaux changés par un test sont remis
 * dans le même tick (aucun autre test ne les voit).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_server")
@PrefixGameTestTemplate(false)
public final class ServerGuardGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 600 * InstanceSlots.SPACING);
    private static final AtomicInteger NAMES = new AtomicInteger();

    private ServerGuardGameTests() {}

    // ---------------------------------------------------------------- écouteurs

    /** Un zombie vanilla traverse tous nos écouteurs fréquents : aucune table créée, rien d'annulé, rien d'alloué. */
    @GameTest(template = "empty", batch = "server_guard")
    public static void foreignEntitiesStayUntouched(GameTestHelper helper) throws ReflectiveOperationException {
        ServerLevel level = helper.getLevel();
        Zombie zombie = EntityType.ZOMBIE.create(level);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        zombie.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        ServerPlayer player = fake(helper);
        EntityJoinLevelEvent join = new EntityJoinLevelEvent(zombie, level, true);
        helper.assertFalse(NeoForge.EVENT_BUS.post(join).isCanceled(), "arrivée annulée");
        helper.assertFalse(NeoForge.EVENT_BUS.post(new LivingChangeTargetEvent(zombie, player,
                LivingChangeTargetEvent.LivingTargetType.MOB_TARGET)).isCanceled(), "cible refusée");
        EntityMobGriefingEvent grief = new EntityMobGriefingEvent(level, zombie);
        NeoForge.EVENT_BUS.post(grief);
        helper.assertTrue(grief.canGrief() == level.getGameRules().getBoolean(
                net.minecraft.world.level.GameRules.RULE_MOBGRIEFING), "griefing changé hors de nos dimensions");
        helper.assertFalse(NeoForge.EVENT_BUS.post(new LivingDropsEvent(zombie, level.damageSources().generic(),
                new ArrayList<>(), false)).isCanceled(), "butin refusé");
        helper.assertFalse(NeoForge.EVENT_BUS.post(new LivingExperienceDropEvent(zombie, null, 5)).isCanceled(),
                "expérience refusée");
        helper.assertTrue(persistentData(zombie) == null, "données persistantes créées sur une entité étrangère");
        helper.assertFalse(zombie.hasAttachments(), "pièce jointe posée sur une entité étrangère");

        // Compteur d'allocation du thread serveur : 20 000 passages par les tests de tête des écouteurs.
        long allocated = allocatedBytes(() -> {
            for (int i = 0; i < 20_000; i++) {
                if (MobSpawner.tokenOf(zombie) != null || SpawnPreviews.marked(zombie) || MobSpawner.isLootless(zombie)
                        || Turrets.isTurret(zombie) || DimensionGuard.isOurs(level)) {
                    throw new IllegalStateException("entité étrangère reconnue comme du mod");
                }
            }
        });
        helper.assertTrue(allocated < 4_096, "écouteurs qui allouent : " + allocated + " octets pour 20 000 passages");
        helper.assertTrue(persistentData(zombie) == null, "données persistantes créées par les tests de tête");
        zombie.discard();

        // Nos marques passent par les pièces jointes, sans données persistantes.
        Zombie ours = EntityType.ZOMBIE.create(level);
        UUID token = UUID.randomUUID();
        EntityMarks.markRun(ours, token);
        helper.assertTrue(token.equals(MobSpawner.tokenOf(ours)) && persistentData(ours) == null, "marque mal posée");
        ours.discard();
        helper.succeed();
    }

    // ---------------------------------------------------------------- dimensions

    /** Explosion, fluide, piston, casse, pose, outil et bloc à inventaire étrangers : refusés dans nos dimensions. */
    @GameTest(template = "empty", batch = "server_guard")
    public static void dimensionProtection(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos stone = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos chest = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ServerPlayer stranger = fake(helper);
        try {
            DimensionGuard.testLevel(level);
            level.explode(null, stone.getX() + 0.5, stone.getY() + 1.5, stone.getZ() + 0.5, 3, Level.ExplosionInteraction.TNT);
            helper.assertTrue(level.getBlockState(stone).is(Blocks.STONE), "bloc détruit par une explosion");
            helper.assertTrue(level.getBlockState(chest).is(Blocks.CHEST), "coffre détruit par une explosion");
            helper.assertTrue(NeoForge.EVENT_BUS.post(new BlockEvent.FluidPlaceBlockEvent(level, stone.above(), stone,
                    Blocks.FIRE.defaultBlockState())).isCanceled(), "feu de lave permis");
            helper.assertTrue(NeoForge.EVENT_BUS.post(new PistonEvent.Pre(level, stone, Direction.UP,
                    PistonEvent.PistonMoveType.EXTEND)).isCanceled(), "piston permis");
            helper.assertTrue(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, stone, level.getBlockState(stone),
                    stranger)).isCanceled(), "casse par un faux joueur permise");
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false);
            helper.assertTrue(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(stranger,
                    InteractionHand.MAIN_HAND, chest, hit)).isCanceled(), "inventaire étranger ouvert");
            EntityMobGriefingEvent grief = new EntityMobGriefingEvent(level, EntityType.CREEPER.create(level));
            NeoForge.EVENT_BUS.post(grief);
            helper.assertFalse(grief.canGrief(), "griefing permis");
            // Qui a le droit de construire (créatif + nœud, ou atelier) passe.
            DimensionGuard.testBuilder(player -> true);
            helper.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, stone, level.getBlockState(stone),
                    stranger)).isCanceled(), "constructeur refusé");
            helper.assertFalse(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(stranger,
                    InteractionHand.MAIN_HAND, chest, hit)).isCanceled(), "constructeur refusé au coffre");
        } finally {
            DimensionGuard.testBuilder(null);
            DimensionGuard.testLevel(null);
        }
        // Hors de nos dimensions : rien n'est touché.
        helper.assertFalse(NeoForge.EVENT_BUS.post(new PistonEvent.Pre(level, stone, Direction.UP,
                PistonEvent.PistonMoveType.EXTEND)).isCanceled(), "piston refusé hors de nos dimensions");
        helper.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, stone, level.getBlockState(stone),
                stranger)).isCanceled(), "casse refusée hors de nos dimensions");
        helper.succeed();
    }

    /** Arrivée dans nos dimensions : refusée à la téléportation d'un autre mod, permise au mod lui-même. */
    @GameTest(template = "empty", batch = "server_guard", timeoutTicks = 200)
    public static void foreignTeleportRefused(GameTestHelper helper) {
        ServerPlayer player = fake(helper);
        helper.assertTrue(NeoForge.EVENT_BUS.post(new EntityTravelToDimensionEvent(player, DungeonDimension.KEY))
                .isCanceled(), "arrivée d'un autre mod permise");
        helper.assertFalse(NeoForge.EVENT_BUS.post(new EntityTravelToDimensionEvent(player, Level.NETHER)).isCanceled(),
                "voyage hors de nos dimensions refusé");
        ServerLevel dungeon = helper.getLevel().getServer().getLevel(DungeonDimension.KEY);
        if (dungeon == null) {
            helper.succeed();
            return;
        }
        ServerPlayer traveller = helper.makeMockServerPlayerInLevel();
        traveller.setGameMode(GameType.SURVIVAL);
        ArcadiaDungeon.runs().teleport(traveller, dungeon, 0.5, 200, 0.5, 0, 0);
        helper.assertTrue(traveller.level() == dungeon, "déplacement du mod refusé");
        BlockPos home = helper.absolutePos(new BlockPos(1, 1, 1));
        ArcadiaDungeon.runs().teleport(traveller, helper.getLevel(), home.getX() + 0.5, home.getY(), home.getZ() + 0.5,
                0, 0);
        MistGameTests.leave(traveller);
        helper.succeed();
    }

    // ---------------------------------------------------------------- commandes et permissions

    /** Liste blanche : seules les racines permises passent ; les commandes du mod restent aux opérateurs. */
    @GameTest(template = "empty", batch = "server_guard")
    public static void commandAllowlist(GameTestHelper helper) {
        DungeonDefinition dungeon = ArcadiaDungeon.dungeons().get("arcadia_dungeon:test").orElseThrow();
        ServerPlayer player = fake(helper);
        CommandSourceStack source = player.createCommandSourceStack();
        // Liste noire (défaut) : tp refusé par le donjon, une commande d'un autre mod passe.
        helper.assertTrue(CommandPolicy.refused(dungeon, "/minecraft:tp ~ ~ ~", source), "tp permis");
        helper.assertFalse(CommandPolicy.refused(dungeon, "warpx foo", source), "liste noire trop large");
        try {
            ServerSettings.testCommandMode(ServerSettings.CommandMode.ALLOWLIST, Set.of("msg", "help"));
            helper.assertTrue(CommandPolicy.refused(dungeon, "warpx foo", source), "commande d'un autre mod permise");
            helper.assertTrue(CommandPolicy.refused(dungeon, "/ec", source), "coffre de l'Ender permis");
            helper.assertFalse(CommandPolicy.refused(dungeon, "/msg ami salut", source), "msg refusé");
            helper.assertTrue(CommandPolicy.refused(dungeon, "arcadia_dungeon leave", source),
                    "commande du mod permise à un non-opérateur hors liste");
            helper.assertTrue(CommandPolicy.refused(dungeon, "tp ~ ~ ~", source), "liste noire du donjon ignorée");
            op(player);
            try {
                helper.assertFalse(CommandPolicy.refused(dungeon, "arcadia_dungeon leave", source),
                        "commande du mod refusée à un opérateur");
            } finally {
                player.server.getPlayerList().getOps().remove(player.getGameProfile());
            }
        } finally {
            ServerSettings.testCommandMode(ServerSettings.CommandMode.DENYLIST, null);
        }
        helper.succeed();
    }

    /** Nœuds déclarés à la PermissionAPI ; défauts : opérateur, sauf {@code sanctuary.go} ouvert à tous. */
    @GameTest(template = "empty", batch = "server_guard")
    public static void permissionNodes(GameTestHelper helper) {
        helper.assertTrue(PermissionAPI.getRegisteredNodes().containsAll(ModPermissions.ALL), "nœuds non déclarés");
        ServerPlayer player = fake(helper);
        CommandSourceStack source = player.createCommandSourceStack();
        helper.assertFalse(ModPermissions.has(player, ModPermissions.GENERATE), "generate ouvert à tous");
        helper.assertTrue(ModPermissions.has(player, ModPermissions.SANCTUARY_GO), "sanctuary go fermé");
        CommandNode<CommandSourceStack> root = player.server.getCommands().getDispatcher().getRoot()
                .getChild(ArcadiaDungeon.MOD_ID);
        helper.assertFalse(root.getChild("generate").canUse(source), "commande generate visible");
        helper.assertFalse(root.getChild("admin").canUse(source), "commande admin visible");
        helper.assertTrue(root.getChild("sanctuary").getChild("go").canUse(source), "sanctuary go caché");
        op(player);
        try {
            helper.assertTrue(ModPermissions.has(player, ModPermissions.GENERATE), "opérateur refusé");
            helper.assertTrue(root.getChild("generate").canUse(player.createCommandSourceStack()), "generate caché");
        } finally {
            player.server.getPlayerList().getOps().remove(player.getGameProfile());
        }
        // Console : niveau vanilla.
        helper.assertTrue(root.getChild("generate").canUse(player.server.createCommandSourceStack()), "console refusée");
        helper.succeed();
    }

    // ---------------------------------------------------------------- parties simultanées

    /** Plafond atteint : le second lobby attend, puis part seul quand la première partie se termine. */
    @GameTest(template = "empty", batch = "server_guard", timeoutTicks = 2400)
    public static void runCapQueuesThenStarts(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        long busy = runs.runs().stream().filter(r -> r.phase() != RunPhase.LOBBY && r.phase() != RunPhase.ENDED).count();
        ServerSettings.testMaxConcurrentRuns((int) busy + 1);
        ServerPlayer first = runner(helper, runs);
        ServerPlayer second = runner(helper, runs);
        AtomicReference<RunInstance> waiting = new AtomicReference<>();
        try {
            helper.assertTrue(runs.create(first, "arcadia_dungeon:test", 42).ok(), "création refusée");
            helper.assertTrue(runs.start(first).ok(), "premier lancement refusé");
            helper.assertTrue(runs.create(second, "arcadia_dungeon:test", 43).ok(), "seconde création refusée");
            helper.assertTrue(runs.start(second) == RunAnswer.QUEUED, "second lobby non mis en file");
            waiting.set(runs.runOf(second.getUUID()).orElseThrow());
            helper.assertTrue(waiting.get().phase() == RunPhase.LOBBY, "lobby parti malgré le plafond");
        } catch (RuntimeException | AssertionError e) {
            ServerSettings.testMaxConcurrentRuns(-1);
            throw e;
        }
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(waiting.get().phase() == RunPhase.LOBBY, "file ignorée"))
                .thenExecute(() -> runs.stop(first.getUUID()))
                .thenWaitUntil(() -> helper.assertTrue(waiting.get().phase() != RunPhase.LOBBY, "lobby resté en file"))
                .thenExecute(() -> {
                    ServerSettings.testMaxConcurrentRuns(-1);
                    runs.stop(second.getUUID());
                })
                .thenWaitUntil(() -> helper.assertTrue(runs.runOf(second.getUUID()).isEmpty(), "partie non finie"))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private static ServerPlayer fake(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "sg_" + NAMES.incrementAndGet()));
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static ServerPlayer runner(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = fake(helper);
        runs.trackPlayer(player);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, "arcadia_dungeon:guardian").ok(), "classe refusée");
        return player;
    }

    /** Opérateur de niveau 4 (le serveur de GameTests donne le niveau 0 par op). */
    private static void op(ServerPlayer player) {
        player.server.getPlayerList().getOps().add(
                new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(), 4, false));
    }

    /** Table des données persistantes sans la créer (champ privé de NeoForge). */
    private static Object persistentData(Entity entity) throws ReflectiveOperationException {
        java.lang.reflect.Field field = Entity.class.getDeclaredField("persistentData");
        field.setAccessible(true);
        return field.get(entity);
    }

    /** Octets alloués par le thread pendant {@code work}, ou 0 si la JVM ne sait pas les compter. */
    private static long allocatedBytes(Runnable work) {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemorySupported()) {
            work.run();
            return 0;
        }
        bean.setThreadAllocatedMemoryEnabled(true);
        long id = Thread.currentThread().threadId();
        work.run();
        long before = bean.getThreadAllocatedBytes(id);
        work.run();
        return bean.getThreadAllocatedBytes(id) - before;
    }
}
