package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.core.gear.GearBag;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearSpecial;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.LootSource;
import com.arcadia.dungeon.core.gear.LootTable;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.inventory.InventoryVault;
import com.arcadia.dungeon.net.GearAction;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.net.NetServer;
import com.arcadia.dungeon.net.NetServer.NetAnswer;
import com.arcadia.dungeon.net.RunResultPayload;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.skill.GearEffects;
import com.arcadia.dungeon.skill.SkillService;
import com.arcadia.dungeon.skill.SkillState;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Équipement et butin de donjon : tirage déterministe par seed, butin personnel des coffres et des ennemis, bonus
 * appliqués en donjon seulement, butin gardé après déconnexion et sauvegarde, rien perdu quand la restauration échoue,
 * demandes réseau validées et limitées.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GearGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 200 * InstanceSlots.SPACING);
    static final String DUNGEON = "arcadia_dungeon:test";
    static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String PENDING = ArcadiaDungeon.MOD_ID + ":pending_snapshot";
    static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------- données et tirage

    /** Les modèles et les tables livrés sont chargés ; un tirage ne dépend que de sa graine. */
    @GameTest(template = "empty", batch = "gear")
    public static void lootRollIsDeterministicBySeed(GameTestHelper helper) {
        helper.assertTrue(ArcadiaDungeon.loot().bases().ids().size() == 4, "modèles de pièces : "
                + ArcadiaDungeon.loot().bases().ids());
        for (String dungeon : List.of(DUNGEON, "arcadia_dungeon:sanctum")) {
            DungeonLoot loot = ArcadiaDungeon.loot().tables().get(dungeon).orElseThrow();
            for (LootSource source : LootSource.values()) {
                helper.assertTrue(loot.table(source).isPresent(), dungeon + " sans table " + source);
            }
        }
        LootTable boss = table(LootSource.BOSS);
        UUID player = UUID.randomUUID();
        long seed = GearRoller.seed(42, LootSource.BOSS, 0, player);
        List<GearPiece> first = roll(boss, seed, GUARDIAN);
        helper.assertTrue(first.size() == 2, "deux pièces de boss attendues : " + first);
        helper.assertTrue(first.equals(roll(boss, seed, GUARDIAN)), "même graine, autre butin");
        helper.assertTrue(seed == GearRoller.seed(42, LootSource.BOSS, 0, player), "graine instable");
        helper.assertTrue(seed != GearRoller.seed(42, LootSource.BOSS, 0, UUID.randomUUID()), "butin partagé");
        for (GearPiece piece : first) {
            helper.assertTrue(piece.rarity().ordinal() >= Rarity.RARE.ordinal() && piece.special() != null,
                    "pièce de boss sans rareté ni effet : " + piece);
        }
        helper.succeed();
    }

    /** Ennemi de la partie vaincu par le joueur : son butin est celui que donne la graine, déjà dans son sac. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "gear")
    public static void enemyLootFollowsTheRunSeed(GameTestHelper helper) {
        Fixture f = start(helper, null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    ServerLevel level = run.level().orElseThrow();
                    BlockPos at = run.playerSpawn().offset(2, 0, 0);
                    helper.assertTrue(ArcadiaDungeon.combat().spawnWave(run, "minecraft:zombie", List.of(at), 1) == 1,
                            "mob non apparu");
                    // Le mob suivi par la partie : une requête de zone peut le manquer tant que la section
                    // d'entités de l'instance n'est pas encore accessible (instable sinon).
                    Zombie zombie = (Zombie) ArcadiaDungeon.combat().mobs(run).stream()
                            .filter(mob -> mob instanceof Zombie && MobSpawner.tokenOf(mob) != null
                                    && mob.blockPosition().closerThan(at, 3))
                            .findFirst().orElse(null);
                    helper.assertTrue(zombie != null, "mob apparu introuvable");
                    zombie.hurt(f.player.damageSources().playerAttack(f.player), 1000);
                    helper.assertTrue(zombie.isDeadOrDying(), "mob toujours vivant");
                    List<GearPiece> expected = roll(table(LootSource.ENEMY),
                            GearRoller.seed(run.run().seed(), LootSource.ENEMY, 0, f.player.getUUID()), GUARDIAN);
                    assertSame(helper, expected, bag(f.player).pieces(), "butin d'ennemi");
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    /** Coffre marqué : un butin personnel tiré à la première ouverture, rien à la seconde ; pris : état envoyé. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "gear")
    public static void chestGivesPersonalLootOnce(GameTestHelper helper) {
        Fixture f = start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    BlockPos chest = f.chest();
                    ChestGameTests.reach(f.player, chest);
                    click(f.player, chest);
                    click(f.player, chest);
                    ChestGameTests.takeAll(f.player, chest);
                    List<GearPiece> expected = roll(table(LootSource.CHEST), GearRoller.seed(f.run().run().seed(),
                            LootSource.CHEST, chest.asLong(), f.player.getUUID()), GUARDIAN);
                    helper.assertTrue(expected.size() == 1, "le coffre donne une pièce");
                    assertSame(helper, expected, bag(f.player).pieces(), "butin du coffre");
                    GearState state = last(f.player, GearState.class);
                    helper.assertTrue(state != null && state.pieces().size() == 1 && !state.editable(),
                            "état d'équipement non envoyé ou modifiable en donjon");
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- bonus

    /** Les pièces portées comptent en donjon (vie, énergie, recharge, vitesse, dégâts, vol de vie) et pas dehors. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "gear")
    public static void gearStatsApplyOnlyInDungeon(GameTestHelper helper) {
        Fixture f = start(helper, null, player -> {
            wear(player, piece(GearSlot.WEAPON, GUARDIAN, Rarity.RARE, List.of(new StatRoll(GearStat.DAMAGE, 25)),
                    GearSpecial.LIFESTEAL, 3));
            wear(player, piece(GearSlot.ARMOR, "", Rarity.LEGENDARY, List.of(new StatRoll(GearStat.HEALTH, 10)),
                    GearSpecial.SWIFTNESS, 12));
            wear(player, piece(GearSlot.CHARM, "", Rarity.UNCOMMON, List.of(new StatRoll(GearStat.ENERGY, 20)), null, 0));
            wear(player, piece(GearSlot.RING, "", Rarity.COMMON, List.of(new StatRoll(GearStat.COOLDOWN, 20)), null, 0));
        });
        Zombie target = EntityType.ZOMBIE.create(helper.getLevel());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ServerPlayer player = f.player;
                    ClassDefinition guardian = ArcadiaDungeon.classes().get(GUARDIAN).orElseThrow();
                    SkillState state = ArcadiaDungeon.skills().state(player.getUUID()).orElseThrow();
                    int level = state.level();
                    helper.assertTrue(Math.abs(player.getMaxHealth() - (guardian.stats().healthAt(level) + 10)) < 1e-3,
                            "vie de l'équipement absente : " + player.getMaxHealth());
                    helper.assertTrue(Math.abs(state.maxEnergy() - (guardian.stats().energyAt(level) + 20)) < 1e-6,
                            "énergie de l'équipement absente : " + state.maxEnergy());
                    helper.assertTrue(state.cooldownMax(0) == Math.max(1, Math.round(guardian.cooldownTicks(0) * 0.8f)),
                            "recharge non réduite : " + state.cooldownMax(0));
                    AttributeModifier speed = player.getAttribute(Attributes.MOVEMENT_SPEED)
                            .getModifier(SkillService.GEAR_SPEED);
                    helper.assertTrue(speed != null && Math.abs(speed.amount() - 0.12) < 1e-6, "célérité absente");
                    DamageSource source = player.damageSources().playerAttack(player);
                    float hit = GearEffects.outgoing(ArcadiaDungeon.skills(), target, source, 10, 99);
                    helper.assertTrue(Math.abs(hit - 12.5f) < 1e-4, "dégâts de l'équipement : " + hit);
                    // La morsure d'un familier n'est pas un coup du joueur : ni dégâts, ni critique, ni vol de vie.
                    var pet = com.arcadia.dungeon.entity.ModEntities.FAMILIAR.get().create(helper.getLevel());
                    helper.assertTrue(pet != null, "familier non créé");
                    DamageSource bite = com.arcadia.dungeon.skill.Familiars.biteSource(pet, player);
                    helper.assertTrue(bite.getEntity() == player && bite.getDirectEntity() == pet, "source de la morsure");
                    helper.assertTrue(GearEffects.outgoing(ArcadiaDungeon.skills(), target, bite, 10, 0) == 10,
                            "équipement du maître sur la morsure");
                    player.setHealth(4);
                    GearEffects.outgoing(ArcadiaDungeon.skills(), target, source, 10, 99);
                    helper.assertTrue(player.getHealth() > 4.3f, "vol de vie absent : " + player.getHealth());
                    helper.assertTrue(f.runs.leave(player, LeaveReason.QUIT).ok(), "départ refusé");
                    helper.assertTrue(!SkillService.hasStats(player), "modificateurs gardés hors donjon");
                    helper.assertTrue(player.getMaxHealth() == 20, "vie maximale hors donjon : " + player.getMaxHealth());
                    helper.assertTrue(player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(SkillService.GEAR_SPEED)
                            == null, "célérité gardée hors donjon");
                    helper.assertTrue(GearEffects.outgoing(ArcadiaDungeon.skills(), target, source, 10, 0) == 10,
                            "dégâts de l'équipement hors donjon");
                    helper.assertTrue(bag(player).wornPieces().size() == 4, "équipement perdu à la sortie");
                    target.discard();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- conservation

    /** Butin trouvé puis déconnexion : il reste dans l'équipement, et survit à une sauvegarde du monde. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "gear")
    public static void lootIsKeptAfterDisconnect(GameTestHelper helper) {
        Fixture f = start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ChestGameTests.reach(f.player, f.chest());
                    click(f.player, f.chest());
                    ChestGameTests.takeAll(f.player, f.chest());
                    List<GearPiece> found = bag(f.player).pieces();
                    helper.assertTrue(found.size() == 1, "aucun butin avant la déconnexion");
                    f.runs.onLogout(f.player);
                    helper.assertTrue(bag(f.player).pieces().equals(found), "butin perdu à la déconnexion");
                    GearStore store = GearStore.get(f.player.server);
                    CompoundTag saved = store.save(new CompoundTag(), helper.getLevel().registryAccess());
                    GearStore loaded = GearStore.load(saved, helper.getLevel().registryAccess());
                    helper.assertTrue(loaded.bag(f.player.getUUID()).pieces().equals(found), "butin perdu à la sauvegarde");
                    f.runs.onLogin(f.player);
                    helper.assertTrue(bag(f.player).pieces().equals(found), "butin perdu à la reconnexion");
                })
                .thenSucceed();
    }

    /** Victoire avec une restauration ratée : l'enregistrement est gardé et le butin du boss est quand même acquis. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "gear")
    public static void victoryLootKeptWhenRestoreFails(GameTestHelper helper) {
        Fixture f = start(helper, null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ServerPlayer player = f.player;
                    CompoundTag data = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
                    helper.assertTrue(data.contains(PENDING), "instantané absent");
                    // Instantané illisible : la restauration échoue et garde l'enregistrement.
                    data.getCompound(PENDING).remove("inventory");
                    long seed = f.run().run().seed();
                    helper.assertTrue(f.runs.forceVictory(player.getUUID()), "victoire refusée");
                    helper.assertTrue(InventoryVault.get(player.server).has(player.getUUID())
                            || player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(PENDING),
                            "enregistrement effacé sans restauration");
                    List<GearPiece> expected = roll(table(LootSource.BOSS),
                            GearRoller.seed(seed, LootSource.BOSS, 0, player.getUUID()), GUARDIAN);
                    assertSame(helper, expected, bag(player).pieces(), "butin du boss");
                    RunResultPayload result = last(player, RunResultPayload.class);
                    helper.assertTrue(result != null && result.loot().size() == expected.size(),
                            "butin absent de l'écran de résultat");
                    // Nettoyage : l'instantané d'origine reste au coffre.
                    player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(PENDING);
                    f.runs.onLogin(player);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- réseau

    /** Demandes d'équipement : validées, limitées en fréquence, refusées en donjon ; une pièce portée ne se jette pas. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "gear")
    public static void gearRequestsAreValidated(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        NetServer net = ArcadiaDungeon.net();
        GearPiece ring = GearStore.get(player.server).change(player.getUUID(), bag -> bag.add(piece(GearSlot.RING, "",
                Rarity.RARE, List.of(new StatRoll(GearStat.CRIT, 5)), GearSpecial.SWIFTNESS, 5))).orElseThrow();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(net.onGearAction(player, new GearAction(GearAction.EQUIP, ring.id(), 0))
                            == NetAnswer.ACCEPTED, "port refusé");
                    helper.assertTrue(net.onGearAction(player, GearAction.of(GearAction.REQUEST))
                            == NetAnswer.RATE_LIMITED, "limite ignorée");
                    helper.assertTrue(bag(player).worn(GearSlot.RING).isPresent(), "anneau non porté");
                })
                .thenIdle(NetServer.GEAR_ACTION_INTERVAL + 1)
                .thenExecute(() -> helper.assertTrue(net.onGearAction(player,
                        new GearAction(GearAction.DISCARD, ring.id(), 0)) == NetAnswer.REFUSED, "pièce portée jetée"))
                .thenIdle(NetServer.GEAR_ACTION_INTERVAL + 1)
                .thenExecute(() -> helper.assertTrue(net.onGearAction(player, new GearAction(99, 0, 0))
                        == NetAnswer.INVALID, "action inconnue acceptée"))
                .thenIdle(NetServer.GEAR_ACTION_INTERVAL + 1)
                .thenExecute(() -> helper.assertTrue(net.onGearAction(player, new GearAction(GearAction.UNEQUIP, 0, 9))
                        == NetAnswer.INVALID, "emplacement inconnu accepté"))
                .thenIdle(NetServer.GEAR_ACTION_INTERVAL + 1)
                .thenExecute(() -> {
                    helper.assertTrue(net.onGearAction(player, new GearAction(GearAction.EQUIP, 12345, 0))
                            == NetAnswer.REFUSED, "pièce inconnue portée");
                    helper.assertTrue(runs.create(player, DUNGEON, 7).ok() && runs.start(player).ok(), "lancement refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenIdle(NetServer.GEAR_ACTION_INTERVAL + 1)
                .thenExecute(() -> {
                    helper.assertTrue(net.onGearAction(player, new GearAction(GearAction.UNEQUIP, 0,
                            GearSlot.RING.ordinal())) == NetAnswer.REFUSED, "équipement changé en donjon");
                    helper.assertTrue(bag(player).worn(GearSlot.RING).isPresent(), "anneau retiré en donjon");
                    runs.stop(player.getUUID());
                })
                .thenSucceed();
    }

    /** Pièces sur le réseau : aller-retour exact, valeurs hors bornes refusées au décodage. */
    @GameTest(template = "empty", batch = "gear")
    public static void gearPayloadsRoundTrip(GameTestHelper helper) {
        GearBag bag = new GearBag();
        GearPiece weapon = bag.add(piece(GearSlot.WEAPON, MAGE, Rarity.LEGENDARY, List.of(
                new StatRoll(GearStat.DAMAGE, 20), new StatRoll(GearStat.CRIT, 9), new StatRoll(GearStat.ENERGY, 15),
                new StatRoll(GearStat.HEALTH, 6)), GearSpecial.ENERGY_ON_KILL, 10)).orElseThrow();
        bag.equip(weapon.id());
        bag.add(piece(GearSlot.CHARM, "", Rarity.COMMON, List.of(new StatRoll(GearStat.ENERGY, 4)), null, 0));
        GearState state = GearState.of(bag, MAGE, true);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        GearState.CODEC.encode(buf, state);
        helper.assertTrue(GearState.CODEC.decode(buf).equals(state), "aller-retour de GearState");
        RunResultPayload result = new RunResultPayload(DUNGEON, "n", "1", 0, 100, 1, 2, "c", 10, 1, 1, -1, false,
                List.of(), bag.pieces());
        FriendlyByteBuf resultBuf = new FriendlyByteBuf(Unpooled.buffer());
        RunResultPayload.CODEC.encode(resultBuf, result);
        helper.assertTrue(RunResultPayload.CODEC.decode(resultBuf).equals(result), "aller-retour du résultat");
        FriendlyByteBuf bad = new FriendlyByteBuf(Unpooled.buffer());
        GearState.CODEC.encode(bad, state);
        // Rareté du premier élément remplacée par une valeur hors bornes.
        int rarityAt = rarityOffset(state);
        bad.setByte(rarityAt, 42);
        helper.assertTrue(throwsOnDecode(() -> GearState.CODEC.decode(bad)), "rareté hors bornes acceptée");
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    record Fixture(RunManager runs, ServerPlayer player, AtomicReference<RunInstance> instance) {

        boolean inside() {
            return runs.isInside(player) && runs.runOf(player.getUUID()).isPresent();
        }

        RunInstance run() {
            if (instance.get() == null) {
                instance.set(runs.runOf(player.getUUID()).orElseThrow());
            }
            return instance.get();
        }

        BlockPos chest() {
            return run().markers().all().stream().filter(p -> p.type() == MarkerType.CHEST)
                    .map(InstanceMarkers.Placed::min).findFirst().orElseThrow();
        }
    }

    static Fixture start(GameTestHelper helper, String piece) {
        return start(helper, piece, player -> {});
    }

    /** Partie lancée (sur une seed dont le plan contient la pièce voulue, si donnée), équipement préparé avant. */
    static Fixture start(GameTestHelper helper, String piece,
                                 java.util.function.Consumer<ServerPlayer> prepare) {
        long seed = 1;
        if (piece != null) {
            Kit kit = ArcadiaDungeon.kits().get(ArcadiaDungeon.id("test")).orElseThrow();
            while (DungeonAssembler.assemble(kit, seed).pieces().stream()
                    .noneMatch(p -> p.definition().id().equals(piece))) {
                seed++;
            }
        }
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        prepare.accept(player);
        helper.assertTrue(runs.create(player, DUNGEON, seed).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        return new Fixture(runs, player, new AtomicReference<>());
    }

    static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        return runs;
    }

    static ServerPlayer player(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_g" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
        return player;
    }

    static GearBag bag(ServerPlayer player) {
        return GearStore.get(player.server).bag(player.getUUID());
    }

    private static void wear(ServerPlayer player, GearPiece piece) {
        GearStore.get(player.server).change(player.getUUID(), bag -> bag.equip(bag.add(piece).orElseThrow().id()));
    }

    static GearPiece piece(GearSlot slot, String classId, Rarity rarity, List<StatRoll> stats, GearSpecial special,
                           int value) {
        return new GearPiece(0, "arcadia_dungeon:test_piece", "arcadia_dungeon.gear.focus_ring", slot, classId,
                rarity, 5, stats, special, value, false);
    }

    static LootTable table(LootSource source) {
        return ArcadiaDungeon.loot().tables().get(DUNGEON).orElseThrow().table(source).orElseThrow();
    }

    /** Tirage au niveau 1 de la classe (profils neufs des tests). */
    static List<GearPiece> roll(LootTable table, long seed, String classId) {
        return GearRoller.roll(table, ArcadiaDungeon.loot().bases()::get, seed, classId, 1);
    }

    /** Mêmes pièces, numéros du sac mis à part. */
    static void assertSame(GameTestHelper helper, List<GearPiece> expected, List<GearPiece> actual, String what) {
        List<GearPiece> renumbered = new ArrayList<>();
        for (GearPiece piece : actual) {
            renumbered.add(piece.withId(0));
        }
        helper.assertTrue(renumbered.equals(expected), what + " : attendu " + expected + ", reçu " + actual);
    }

    static void click(ServerPlayer player, BlockPos pos) {
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false)));
    }

    /** Messages envoyés au joueur depuis le début de sa partie de test. */
    static List<CustomPacketPayload> sent(ServerPlayer player) {
        return SENT.getOrDefault(player.getUUID(), List.of());
    }

    private static <T> T last(ServerPlayer player, Class<T> type) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (type.isInstance(sent.get(i))) {
                return type.cast(sent.get(i));
            }
        }
        return null;
    }

    /** Position de l'octet de rareté de la première pièce dans un {@link GearState} encodé. */
    private static int rarityOffset(GearState state) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(state.pieces().size());
        GearPiece first = state.pieces().getFirst();
        buf.writeVarInt(first.id());
        buf.writeUtf(first.baseId(), 128);
        buf.writeUtf(first.nameKey(), 128);
        buf.writeByte(first.slot().ordinal());
        buf.writeUtf(first.classId(), 128);
        return buf.writerIndex();
    }

    private static boolean throwsOnDecode(Runnable decode) {
        try {
            decode.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }
}
