package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.BossFxSink;
import com.arcadia.dungeon.combat.CombatLog;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonParser;
import com.arcadia.dungeon.core.dungeon.MobGroup;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.kit.Markers;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.inventory.InventoryVault;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Salles, vagues, boss, et chaque règle de « Fiabilité » de docs/MVP.md ; plus une partie complète. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CombatGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 64 * InstanceSlots.SPACING);
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final int TIMEOUT = 2400;
    private static final AtomicInteger NAMES = new AtomicInteger();

    /** Refuse l'arrivée des mobs de partie pendant le test qui le demande. */
    private static final AtomicBoolean REFUSE_SPAWNS = new AtomicBoolean();
    /** Commandes passées pendant la partie complète. */
    private static final AtomicInteger COMMANDS = new AtomicInteger();
    private static final AtomicBoolean HOOKED = new AtomicBoolean();

    // ---------------------------------------------------------------- F5 : salles et vagues

    /** La vague apparaît à la première entrée, aux marqueurs, en nombre attendu, une seule fois. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void waveSpawnsOnFirstEntry(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicInteger room = new AtomicInteger();
        AtomicInteger first = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> {
                    room.set(f.combat.combatRooms(f.run()).getFirst());
                    enter(f, room.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().isRoomDiscovered(room.get()), "salle non découverte"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    PlacedPiece piece = piece(run, room.get());
                    MobGroup group = run.definition().mobGroup(run.run().seed(), room.get());
                    int expected = run.definition().mobCount(group.count(), 1, piece.depth());
                    List<Mob> mobs = f.combat.mobs(run);
                    helper.assertTrue(mobs.size() == expected, "vague de " + mobs.size() + " au lieu de " + expected);
                    BoundingBox box = run.dungeon().orElseThrow().pieceBounds(run.origin().orElseThrow(), room.get());
                    for (Mob mob : mobs) {
                        helper.assertTrue(EntityType.getKey(mob.getType()).toString().equals(group.entity()), "mauvais type");
                        helper.assertTrue(box.isInside(mob.blockPosition()), "mob hors de la salle");
                    }
                    first.set(mobs.size());
                    leaveAndEnter(f, room.get());
                })
                .thenIdle(CombatTracker.INTERVAL * 2)
                .thenExecute(() -> helper.assertTrue(f.combat.mobs(f.run()).size() == first.get(),
                        "seconde vague à la seconde entrée"))
                .thenExecute(() -> f.runs.stop(f.player.getUUID()))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- F6 : boss

    /** Le boss apparaît au marqueur, avec ses PV, sa taille, son nom et sa barre ; phase 2 ; victoire à sa mort. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void bossHasTwoPhasesAndBar(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicReference<Mob> boss = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    Mob mob = f.combat.boss(run).orElseThrow();
                    boss.set(mob);
                    helper.assertTrue(Math.abs(mob.getMaxHealth() - run.definition().bossHealth(1)) < 0.01, "PV du boss");
                    helper.assertTrue(Math.abs(mob.getAttributeValue(Attributes.SCALE) - run.definition().boss().scale()) < 0.01,
                            "taille du boss");
                    helper.assertTrue(mob.getCustomName() != null, "boss sans nom");
                    helper.assertTrue(mob.blockPosition().closerThan(f.combat.bossRoom(run).spawn(), 2), "boss hors du marqueur");
                    BossEvent bar = f.combat.bossBar(run).orElseThrow();
                    helper.assertTrue(f.combat.bossBar(run).orElseThrow().getPlayers().contains(f.player), "barre non montrée");
                    helper.assertTrue(bar.getColor() == BossEvent.BossBarColor.RED, "couleur de phase 1");
                    helper.assertTrue(bossFx(run).equals(List.of(BossTimelines.SPAWN))
                            || bossFx(run).equals(List.of(BossTimelines.SPAWN, BossTimelines.TELEGRAPH)),
                            "apparition du boss non annoncée : " + bossFx(run));
                    helper.assertTrue(mob.isNoAi(), "boss actif pendant la grâce d'intro");
                    mob.setHealth(mob.getMaxHealth() * 0.4f);
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().bossInPhaseTwo(), "phase 2 non atteinte"))
                .thenWaitUntil(() -> helper.assertTrue(!boss.get().isNoAi(), "boss resté figé après la grâce"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    Mob mob = boss.get();
                    helper.assertTrue(mob.hasEffect(MobEffects.MOVEMENT_SPEED) && mob.hasEffect(MobEffects.DAMAGE_BOOST),
                            "effets de phase 2 absents");
                    helper.assertTrue(f.combat.bossBar(run).orElseThrow().getColor() == BossEvent.BossBarColor.PURPLE,
                            "barre inchangée en phase 2");
                    helper.assertTrue(Math.abs(f.combat.bossBar(run).orElseThrow().getProgress() - 0.4f) < 0.01,
                            "barre de vie fausse");
                    helper.assertTrue(f.combat.mobs(run).size() == run.definition().mobCount(2, 1, 0), "renforts absents");
                    helper.assertTrue(bossFx(run).stream().filter(BossTimelines.PHASE_TWO::equals).count() == 1,
                            "phase 2 non annoncée une fois : " + bossFx(run));
                    helper.assertTrue(!bossFx(run).contains(BossTimelines.DEATH), "mort annoncée trop tôt");
                    mob.kill();
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> {
                    helper.assertTrue(f.instance.get().run().result().orElseThrow().outcome() == Outcome.VICTORY,
                            "pas de victoire à la mort du boss");
                    helper.assertTrue(f.combat.bossBar(f.instance.get()).isEmpty(), "barre restée");
                    List<String> fx = bossFx(f.instance.get());
                    helper.assertTrue(fx.get(fx.size() - 1).equals(BossTimelines.DEATH)
                            && fx.stream().filter(BossTimelines.SPAWN::equals).count() == 1,
                            "mort du boss non annoncée : " + fx);
                })
                .thenSucceed();
    }

    /** Alerte au sol avant un coup lourd : la cible est à portée ; jamais avant l'entrée dans la salle du boss. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void bossTelegraphsHeavyHits(GameTestHelper helper) {
        Fixture f = start(helper);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> helper.assertTrue(bossFx(f.run()).isEmpty(), "effet de boss avant le boss"))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    Mob mob = f.combat.boss(f.run()).orElseThrow();
                    f.runs.teleport(f.player, f.run().level().orElseThrow(), mob.getX() + 1, mob.getY(), mob.getZ(), 0, 0);
                    mob.setTarget(f.player);
                })
                .thenWaitUntil(() -> {
                    f.combat.boss(f.run()).ifPresent(mob -> mob.setTarget(f.player));
                    helper.assertTrue(bossFx(f.run()).contains(BossTimelines.TELEGRAPH), "aucune alerte de coup lourd");
                })
                .thenExecute(() -> f.runs.stop(f.player.getUUID()))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- mobs ne visant que la partie

    /** Un mob de partie ne vise ni un joueur étranger, ni un joueur à terre ; il vise un membre. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void mobsTargetOnlyTheirRun(GameTestHelper helper) {
        Fixture f = start(helper);
        ServerPlayer outsider = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_out_" + NAMES.incrementAndGet()));
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enter(f, f.combat.combatRooms(f.run()).getFirst()))
                .thenWaitUntil(() -> helper.assertTrue(!f.combat.mobs(f.run()).isEmpty(), "aucun mob"))
                .thenExecute(() -> {
                    Mob mob = f.combat.mobs(f.run()).getFirst();
                    mob.setTarget(outsider);
                    helper.assertTrue(mob.getTarget() == null, "cible hors de la partie acceptée");
                    mob.setTarget(f.player);
                    helper.assertTrue(mob.getTarget() == f.player, "membre refusé comme cible");
                    mob.setTarget(null);
                    f.player.setGameMode(GameType.SPECTATOR);
                    mob.setTarget(f.player);
                    helper.assertTrue(mob.getTarget() == null, "joueur à terre visé");
                    f.player.setGameMode(GameType.ADVENTURE);
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- Fiabilité

    /** Règle 1 : mobs suivis par UUID, chunks de l'instance chargés pendant la partie. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void mobsTrackedByUuidInForcedChunks(GameTestHelper helper) {
        Fixture f = start(helper);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enter(f, f.combat.combatRooms(f.run()).getFirst()))
                .thenWaitUntil(() -> helper.assertTrue(!f.combat.mobIds(f.run()).isEmpty(), "aucun mob"))
                .thenExecute(() -> {
                    ServerLevel level = helper.getLevel();
                    for (UUID id : f.combat.mobIds(f.run())) {
                        helper.assertTrue(level.getEntity(id) instanceof Mob, "UUID suivi introuvable");
                        BlockPos at = level.getEntity(id).blockPosition();
                        helper.assertTrue(InstanceChunks.isForced(level, BoundingBox.fromCorners(at, at)), "chunk du mob non forcé");
                    }
                    helper.assertTrue(InstanceChunks.isForced(level, f.run().bounds().orElseThrow()), "instance non forcée");
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    /** Règle 2 : des mobs retirés sans mourir vident la salle ; un boss retiré revient avec sa vie. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void removedWithoutDyingNeverBlocks(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicInteger room = new AtomicInteger();
        AtomicReference<UUID> firstBoss = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> {
                    room.set(f.combat.combatRooms(f.run()).getFirst());
                    enter(f, room.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(!f.combat.mobs(f.run()).isEmpty(), "aucun mob"))
                .thenExecute(() -> f.combat.mobs(f.run()).forEach(Mob::discard))
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().isRoomCleared(room.get()), "salle bloquée"))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    Mob boss = f.combat.boss(f.run()).orElseThrow();
                    firstBoss.set(boss.getUUID());
                    boss.setHealth(boss.getMaxHealth() * 0.8f);
                })
                .thenIdle(CombatTracker.INTERVAL * 2)
                .thenExecute(() -> {
                    Mob boss = f.combat.boss(f.run()).orElseThrow();
                    boss.discard();
                    helper.assertTrue(!boss.isAlive() && boss.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.DISCARDED,
                            "isAlive faux sans mort");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run())
                        .filter(boss -> !boss.getUUID().equals(firstBoss.get()) && !boss.isRemoved()).isPresent(),
                        "boss non remplacé"))
                .thenExecute(() -> {
                    Mob boss = f.combat.boss(f.run()).orElseThrow();
                    helper.assertTrue(f.run().phase() == RunPhase.ACTIVE, "partie finie par un retrait");
                    helper.assertTrue(Math.abs(boss.getHealth() / boss.getMaxHealth() - 0.8f) < 0.02, "vie du boss perdue");
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    /** Règle 3 : un ajout refusé par le monde n'est pas suivi et la salle ne bloque pas. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat_refuse")
    public static void refusedSpawnIsNotTracked(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicInteger room = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> {
                    room.set(f.combat.combatRooms(f.run()).getFirst());
                    REFUSE_SPAWNS.set(true);
                    try {
                        enter(f, room.get());
                        helper.assertTrue(f.combat.mobs(f.run()).isEmpty(), "mob refusé mais suivi");
                        helper.assertTrue(f.run().run().isRoomCleared(room.get()), "salle sans mob bloquée");
                    } finally {
                        REFUSE_SPAWNS.set(false);
                    }
                    helper.assertTrue(CombatLog.recent().stream().anyMatch(line ->
                            line.contains("event=spawn_failed") && line.contains("reason=refused_by_level")), "refus non journalisé");
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    /** Règle 4 : l'arrivée d'un reste chargé depuis le disque n'est pas annulée ; il est retiré ensuite. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "combat")
    public static void diskLoadedLeftoverIsNotCancelled(GameTestHelper helper) {
        hook();
        ServerLevel level = helper.getLevel();
        Zombie leftover = EntityType.ZOMBIE.create(level);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        leftover.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        leftover.getPersistentData().putUUID(MobSpawner.TAG, UUID.randomUUID());
        EntityJoinLevelEvent event = new EntityJoinLevelEvent(leftover, level, true);
        NeoForge.EVENT_BUS.post(event);
        helper.assertTrue(!event.isCanceled(), "arrivée depuis le disque annulée");
        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(leftover.isRemoved(), "reste non retiré"))
                .thenSucceed();
    }

    /** Règle 5 : persistants, sans conversion ni portail ; un reste d'ancienne partie frais est refusé. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void mobsPersistentNoConversionNoPortal(GameTestHelper helper) {
        Fixture f = start(helper);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enter(f, f.combat.combatRooms(f.run()).getFirst()))
                .thenWaitUntil(() -> helper.assertTrue(!f.combat.mobs(f.run()).isEmpty(), "aucun mob"))
                .thenExecute(() -> {
                    Mob mob = f.combat.mobs(f.run()).getFirst();
                    helper.assertTrue(mob.isPersistenceRequired(), "mob non persistant");
                    LivingConversionEvent.Pre conversion = new LivingConversionEvent.Pre(mob, EntityType.DROWNED, ticks -> {});
                    NeoForge.EVENT_BUS.post(conversion);
                    helper.assertTrue(conversion.isCanceled(), "conversion permise");
                    EntityTravelToDimensionEvent portal = new EntityTravelToDimensionEvent(mob, Level.NETHER);
                    NeoForge.EVENT_BUS.post(portal);
                    helper.assertTrue(portal.isCanceled(), "portail permis");

                    Zombie stale = EntityType.ZOMBIE.create(helper.getLevel());
                    BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
                    stale.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                    stale.getPersistentData().putUUID(MobSpawner.TAG, UUID.randomUUID());
                    helper.assertTrue(!helper.getLevel().addFreshEntity(stale), "reste d'ancienne partie accepté");
                    f.runs.stop(f.player.getUUID());
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non arrêtée"))
                .thenExecute(() -> helper.assertTrue(f.combat.mobs(f.instance.get()).isEmpty(), "mobs restés après la fin"))
                .thenSucceed();
    }

    /** Règle 6 : aucune commande tirée d'un fichier de données ; un champ de commande est refusé. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "combat")
    public static void dataCommandsAreRefused(GameTestHelper helper) {
        JsonObject json = JsonParser.parseString(testDungeonJson()).getAsJsonObject();
        DungeonDefinition plain = DungeonParser.parse(DUNGEON, json.toString());
        helper.assertTrue(plain.boss() != null, "lecture du donjon livré");
        json.getAsJsonObject("rewards").addProperty("command", "give @a minecraft:diamond 64");
        try {
            DungeonParser.parse(DUNGEON, json.toString());
            helper.fail("champ de commande accepté");
        } catch (DataException expected) {
            helper.succeed();
        }
    }

    /** Règle 7 : le tick du combat n'alloue presque rien et ne fait son examen que tous les INTERVAL ticks. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void combatTickDoesNotAllocate(GameTestHelper helper) {
        Fixture f = start(helper);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enter(f, f.combat.combatRooms(f.run()).getFirst()))
                .thenWaitUntil(() -> helper.assertTrue(!f.combat.mobs(f.run()).isEmpty(), "aucun mob"))
                .thenExecute(() -> {
                    com.sun.management.ThreadMXBean bean =
                            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
                    RunInstance run = f.run();
                    for (int i = 0; i < 200; i++) {
                        f.combat.tick(run); // chauffe
                    }
                    long thread = Thread.currentThread().threadId();
                    long before = bean.getThreadAllocatedBytes(thread);
                    for (int i = 0; i < 1000; i++) {
                        f.combat.tick(run);
                    }
                    long allocated = bean.getThreadAllocatedBytes(thread) - before;
                    helper.assertTrue(allocated < 64 * 1024, "le tick du combat a alloué " + allocated + " octets");
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- partie complète

    /**
     * Du lobby au résultat : toutes les salles vidées en tuant leurs mobs, boss en deux phases, victoire,
     * inventaire rendu, récompenses, record ; aucune commande passée, journaux de début et de fin.
     */
    @GameTest(template = "empty", timeoutTicks = 6000, batch = "combat_full")
    public static void fullRunFromLobbyToResult(GameTestHelper helper) {
        hook();
        RunManager runs = runs(helper);
        CombatTracker combat = ArcadiaDungeon.combat();
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        player.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(Items.DIAMOND_SWORD));
        AtomicReference<RunInstance> instance = new AtomicReference<>();
        AtomicInteger next = new AtomicInteger();
        COMMANDS.set(0);
        helper.assertTrue(runs.create(player, DUNGEON, 7).ok(), "création refusée");
        helper.assertTrue(runs.runOf(player.getUUID()).orElseThrow().phase() == RunPhase.LOBBY, "pas de lobby");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> instance.set(runs.runOf(player.getUUID()).orElseThrow()))
                .thenWaitUntil(() -> {
                    // Une salle à la fois : y entrer, tuer ce qui y vit, attendre qu'elle soit vidée.
                    RunInstance run = instance.get();
                    List<Integer> rooms = combat.combatRooms(run);
                    while (next.get() < rooms.size() && run.run().isRoomCleared(rooms.get(next.get()))) {
                        next.incrementAndGet();
                    }
                    if (next.get() < rooms.size()) {
                        int room = rooms.get(next.get());
                        if (!run.run().isRoomDiscovered(room)) {
                            enter(runs, player, run, room);
                        }
                        combat.mobs(run).forEach(Mob::kill);
                        helper.fail("salle " + room + " pas encore vidée");
                    }
                })
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    helper.assertTrue(run.run().roomsCleared() == run.run().roomsTotal(), "salles restantes");
                    BlockPos boss = combat.bossRoom(run).spawn();
                    runs.teleport(player, helper.getLevel(), boss.getX() + 0.5, boss.getY(), boss.getZ() + 0.5, 0, 0);
                })
                .thenWaitUntil(() -> helper.assertTrue(combat.boss(instance.get()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    Mob boss = combat.boss(instance.get()).orElseThrow();
                    boss.hurt(helper.getLevel().damageSources().playerAttack(player), boss.getMaxHealth() * 0.6f);
                })
                .thenWaitUntil(() -> helper.assertTrue(instance.get().run().bossInPhaseTwo(), "phase 2 non atteinte"))
                .thenExecute(() -> combat.boss(instance.get()).orElseThrow().kill())
                .thenWaitUntil(() -> helper.assertTrue(instance.get().phase() == RunPhase.ENDED, "partie non finie"))
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    helper.assertTrue(run.run().result().orElseThrow().outcome() == Outcome.VICTORY, "pas de victoire");
                    helper.assertTrue(player.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "épée non rendue");
                    helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "mode non rendu");
                    helper.assertTrue(player.blockPosition().closerThan(start, 1.5), "position non rendue");
                    helper.assertTrue(!InventoryVault.get(player.server).has(player.getUUID()), "état non effacé");
                    helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 4, "objets de victoire absents");
                    var rewards = run.definition().rewards();
                    int expected = run.run().roomsTotal() * rewards.xpPerRoom() + rewards.xpBoss() + rewards.xpVictory();
                    int xp = ProfileStore.get(player.server).get(player.getUUID()).xp(GUARDIAN);
                    helper.assertTrue(xp >= expected, "expérience " + xp + " au lieu d'au moins " + expected);
                    helper.assertTrue(ProfileStore.get(player.server).get(player.getUUID()).record(DUNGEON).isPresent(), "record absent");
                    helper.assertTrue(combat.mobs(run).isEmpty() && combat.boss(run).isEmpty(), "mobs restés");
                    helper.assertTrue(COMMANDS.get() == 0, COMMANDS.get() + " commandes passées pendant la partie");
                    List<String> logs = CombatLog.recent();
                    String seed = "seed=" + run.run().seed();
                    helper.assertTrue(logs.stream().anyMatch(l -> l.startsWith("combat event=started dungeon=" + DUNGEON) && l.contains(seed)),
                            "début non journalisé");
                    helper.assertTrue(logs.stream().anyMatch(l -> l.startsWith("combat event=ended") && l.contains("outcome=VICTORY")
                            && l.contains(seed)), "fin non journalisée");
                })
                .thenSucceed();
    }

    /** Un boss sans cesse retiré arrête la partie, sans victoire ni récompense. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void bossRemovedTooOftenGivesNoVictory(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicInteger removals = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> {
                    if (f.run().run().result().isEmpty()) {
                        f.combat.boss(f.run()).filter(boss -> !boss.isRemoved()).ifPresent(boss -> {
                            removals.incrementAndGet();
                            boss.discard();
                        });
                    }
                    helper.assertTrue(f.run().run().result().isPresent(), "la partie tourne encore");
                })
                .thenExecute(() -> {
                    helper.assertTrue(f.run().run().result().orElseThrow().outcome() == Outcome.ABANDON,
                            "un boss retiré ne doit pas donner la victoire");
                    helper.assertTrue(removals.get() >= 4, "arrêt trop tôt : " + removals.get());
                })
                .thenSucceed();
    }

    /** En pacifique, la partie en cours s'arrête et aucune autre ne se lance. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat_peaceful")
    public static void peacefulStopsAndRefusesRuns(GameTestHelper helper) {
        Fixture f = start(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Difficulty before = helper.getLevel().getDifficulty();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> server.setDifficulty(Difficulty.PEACEFUL, true))
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().result().isPresent(), "la partie tourne encore"))
                .thenExecute(() -> {
                    Outcome outcome = f.run().run().result().orElseThrow().outcome();
                    ServerPlayer other = player(helper, f.runs);
                    boolean created = f.runs.create(other, DUNGEON, 43).ok();
                    RunAnswer answer = f.runs.start(other);
                    f.runs.stop(other.getUUID());
                    server.setDifficulty(before, true);
                    helper.assertTrue(outcome == Outcome.ABANDON, "fin inattendue : " + outcome);
                    helper.assertTrue(created && answer == RunAnswer.PEACEFUL, "lancement accepté : " + answer);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private record Fixture(RunManager runs, CombatTracker combat, ServerPlayer player,
                           AtomicReference<RunInstance> instance) {
        RunInstance run() {
            if (instance.get() == null) {
                instance.set(runs.runOf(player.getUUID()).orElseThrow());
            }
            return instance.get();
        }
    }

    private static Fixture start(GameTestHelper helper) {
        hook();
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        return new Fixture(runs, ArcadiaDungeon.combat(), player, new AtomicReference<>());
    }

    private static void assertInside(GameTestHelper helper, Fixture f) {
        helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon");
        f.run();
    }

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_c" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
        return player;
    }

    private static PlacedPiece piece(RunInstance run, int room) {
        return run.dungeon().orElseThrow().layout().pieces().get(room);
    }

    /** Place le joueur sur le premier marqueur de vague de la salle, puis fait l'examen. */
    private static void enter(Fixture f, int room) {
        enter(f.runs, f.player, f.run(), room);
        for (int i = 0; i < CombatTracker.INTERVAL; i++) {
            f.combat.tick(f.run());
        }
    }

    private static void enter(RunManager runs, ServerPlayer player, RunInstance run, int room) {
        BlockPos at = PreparedDungeon.at(run.origin().orElseThrow(), piece(run, room).markers(Markers.WAVE_SPAWNS).getFirst());
        runs.teleport(player, run.level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }

    private static void leaveAndEnter(Fixture f, int room) {
        BlockPos spawn = f.run().playerSpawn();
        f.runs.teleport(f.player, f.run().level().orElseThrow(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
        for (int i = 0; i < CombatTracker.INTERVAL; i++) {
            f.combat.tick(f.run());
        }
        enter(f, room);
    }

    private static void enterBoss(Fixture f) {
        BlockPos at = f.combat.bossRoom(f.run()).spawn();
        f.runs.teleport(f.player, f.run().level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }

    private static String testDungeonJson() {
        try (InputStream in = CombatGameTests.class.getResourceAsStream("/data/arcadia_dungeon/dungeon/test.json")) {
            if (in == null) {
                throw new IllegalStateException("test.json introuvable");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Écouteurs propres aux tests, posés une seule fois. */
    private static void hook() {
        if (!HOOKED.compareAndSet(false, true)) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (EntityJoinLevelEvent event) -> {
            if (REFUSE_SPAWNS.get() && !event.loadedFromDisk() && MobSpawner.tokenOf(event.getEntity()) != null) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((CommandEvent event) -> COMMANDS.incrementAndGet());
        CombatTracker combat = ArcadiaDungeon.combat();
        BossFxSink real = combat.fx();
        combat.useFx((run, viewers, event, x, y, z, yaw, bossId) -> {
            BOSS_FX.computeIfAbsent(run, r -> new CopyOnWriteArrayList<>()).add(event);
            real.bossFx(run, viewers, event, x, y, z, yaw, bossId);
        });
    }

    /** Moments visuels du boss émis par partie, dans l'ordre. */
    private static final Map<RunInstance, List<String>> BOSS_FX = new ConcurrentHashMap<>();

    private static List<String> bossFx(RunInstance run) {
        return BOSS_FX.getOrDefault(run, List.of());
    }
}
