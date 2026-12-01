package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.LootAdminService;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.ChestTableOverrides;
import com.arcadia.dungeon.core.gear.ChestTableRoller;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.gear.LootSource;
import com.arcadia.dungeon.gear.ChestTables;
import com.arcadia.dungeon.marker.ChestMarker;
import com.arcadia.dungeon.net.ChestLootState;
import com.arcadia.dungeon.net.LootAdminAction;
import com.arcadia.dungeon.net.LootAdminState;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tables de butin des coffres : la table par défaut donne le butin d'avant les tables (pièces du donjon, objets du
 * marqueur, rouages et XP par allure), une table écrite par un opérateur est gardée dans le monde, passe devant le
 * datapack et vaut pour le coffre suivant ; non-opérateur refusé, données fausses refusées sans rien écrire,
 * simulateur borné. Espace {@code chests} ({@code -Pgametests=chests}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_chests")
@PrefixGameTestTemplate(false)
public final class ChestTableGameTests {

    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Set<UUID> OPERATORS = ConcurrentHashMap.newKeySet();
    /** Ancien calcul (ChestLootService avant les tables). */
    private static final int[] OLD_MIN = {3, 6, 10, 16, 24};
    private static final int[] OLD_SPAN = {4, 5, 7, 10, 14};
    private static final int[] OLD_XP = {6, 10, 16, 24, 36};

    private ChestTableGameTests() {}

    private static long mix(long z) {
        z = (z ^ (z >>> 33)) * 0xff51afd7ed558ccdL;
        z = (z ^ (z >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return z ^ (z >>> 33);
    }

    private static ServerPlayer admin(GameTestHelper helper, boolean operator) {
        GearGameTests.runs(helper);
        ArcadiaDungeon.admin().mayAdmin(player -> OPERATORS.contains(player.getUUID())
                || player.hasPermissions(2));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_l" + NAMES.incrementAndGet()));
        if (operator) {
            OPERATORS.add(player.getUUID());
        }
        return player;
    }

    /** Une demande hors limite de fréquence. */
    private static LootAdminState ask(ServerPlayer player, LootAdminAction action) {
        ArcadiaDungeon.lootAdmin().forget(player.getUUID());
        return ArcadiaDungeon.lootAdmin().onAction(player, action);
    }

    private static ChestTableOverrides file(GameTestHelper helper, MinecraftServer server) {
        try {
            java.nio.file.Path path = ChestTables.path(server);
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            return Files.isRegularFile(path) ? ChestTableOverrides.parse(Files.readString(path,
                    StandardCharsets.UTF_8)).overrides() : new ChestTableOverrides();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static ChestLootState opening(ServerPlayer player) {
        return GearGameTests.sent(player).stream().filter(p -> p instanceof ChestLootState)
                .map(p -> (ChestLootState) p).filter(ChestLootState::opening).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- tests

    /**
     * Coffre sans paramètre {@code loot} : table par défaut, même butin qu'avant les tables (pièce du donjon tirée de
     * la même graine, objets vanilla du marqueur, rouages et XP de l'allure).
     */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chest_tables_default")
    public static void defaultTableGivesTheOldLoot(GameTestHelper helper) {
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    BlockPos chest = f.chest();
                    ServerPlayer player = f.player();
                    ChestMarker marker = ArcadiaDungeon.markers().runtime(f.run()).orElseThrow().chestAt(chest);
                    helper.assertTrue(marker.lootTable().isEmpty(), "le coffre du kit de test a une table");
                    ChestGameTests.reach(player, chest);
                    GearGameTests.click(player, chest);
                    ChestLootState state = opening(player);
                    helper.assertTrue(state != null, "aucun écran de butin");
                    long seed = f.run().run().seed();
                    UUID id = player.getUUID();
                    int k = state.style();
                    long h = mix(seed ^ chest.asLong() * 31 ^ id.getMostSignificantBits()
                            ^ id.getLeastSignificantBits());
                    helper.assertTrue(state.coins() == OLD_MIN[k] + (int) Math.floorMod(h, (long) OLD_SPAN[k] + 1),
                            "rouages " + state.coins());
                    helper.assertTrue(state.xp() == OLD_XP[k], "expérience " + state.xp());
                    List<GearPiece> expected = GearGameTests.roll(GearGameTests.table(LootSource.CHEST),
                            GearRoller.seed(seed, LootSource.CHEST, chest.asLong(), id), GearGameTests.GUARDIAN);
                    List<GearPiece> pieces = state.entries().stream().filter(ChestLootState.Entry::gear)
                            .map(e -> e.piece().withId(0)).toList();
                    helper.assertTrue(pieces.equals(expected), "pièces " + pieces + " au lieu de " + expected);
                    List<ItemStack> items = marker.rollItems(f.run().level().orElseThrow(), seed, player);
                    List<ChestLootState.Entry> stacks = state.entries().stream().filter(e -> !e.gear()).toList();
                    helper.assertTrue(stacks.size() == items.size(), "objets " + stacks.size() + "/" + items.size());
                    for (int i = 0; i < items.size(); i++) {
                        helper.assertTrue(ItemStack.matches(items.get(i), stacks.get(i).stack()), "objet " + i);
                    }
                    f.runs().stop(player.getUUID());
                })
                .thenSucceed();
    }

    /**
     * Table du monde écrite par un opérateur à la place de la table par défaut : gardée dans le fichier, relue,
     * appliquée au coffre ouvert ensuite (objets, rouages, XP de la table) ; rendue au datapack ensuite.
     */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chest_tables_world")
    public static void savedTableIsKeptAndApplied(GameTestHelper helper) {
        ServerPlayer op = admin(helper, true);
        MinecraftServer server = op.server;
        String json = """
                { "schema_version": 1, "dungeon_gear": false, "marker_items": false, "rolls": { "min": 1, "max": 1 },
                  "coins": { "common": { "min": 500, "max": 500 }, "rare": { "min": 500, "max": 500 },
                             "epic": { "min": 500, "max": 500 }, "legendary": { "min": 500, "max": 500 },
                             "boss": { "min": 500, "max": 500 } },
                  "xp": { "common": 77, "rare": 77, "epic": 77, "legendary": 77, "boss": 77 },
                  "entries": [ { "item": "minecraft:diamond", "weight": 1, "count": { "min": 3, "max": 3 } } ] }""";
        LootAdminState saved = ask(op, LootAdminAction.save("default", json));
        helper.assertTrue(saved != null && saved.answer() == LootAdminState.SAVED, "refusée : "
                + (saved == null ? "" : saved.message()));
        helper.assertTrue(file(helper, server).tables().containsKey(ChestTable.DEFAULT_ID), "non gardée au fichier");
        helper.assertTrue(saved.tables().stream().anyMatch(t -> t.id().equals(ChestTable.DEFAULT_ID)
                && t.source() == LootAdminState.MODIFIED), "source « modifiée » non envoyée");
        ArcadiaDungeon.lootAdmin().tables().load(server);
        helper.assertTrue(ArcadiaDungeon.lootAdmin().tables().table("").xp(com.arcadia.dungeon.core.gear.ChestStyle.EPIC)
                == 77, "non relue au démarrage");
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    BlockPos chest = f.chest();
                    ChestGameTests.reach(f.player(), chest);
                    GearGameTests.click(f.player(), chest);
                    ChestLootState state = opening(f.player());
                    try {
                        helper.assertTrue(state != null, "aucun écran de butin");
                        helper.assertTrue(state.coins() == 500 && state.xp() == 77, "rouages " + state.coins()
                                + ", XP " + state.xp());
                        helper.assertTrue(state.entries().size() == 1 && !state.entries().get(0).gear()
                                && state.entries().get(0).stack().is(Items.DIAMOND)
                                && state.entries().get(0).stack().getCount() == 3, "objets " + state.entries());
                    } finally {
                        f.runs().stop(f.player().getUUID());
                        LootAdminState back = ask(op, LootAdminAction.on(LootAdminAction.RESTORE, "default"));
                        helper.assertTrue(back != null && back.answer() == LootAdminState.SAVED, "rendu refusé");
                    }
                    helper.assertTrue(!file(helper, server).tables().containsKey(ChestTable.DEFAULT_ID),
                            "table du monde restée");
                    helper.assertTrue(ArcadiaDungeon.lootAdmin().tables().table("")
                            .equals(ChestTable.legacy(ChestTable.DEFAULT_ID)), "table du datapack non rendue");
                })
                .thenSucceed();
    }

    /** Sans permission : rien d'écrit, aucun état envoyé, même pour la simple demande d'état. */
    @GameTest(template = "empty", batch = "chest_tables_admin")
    public static void nonOperatorIsRefused(GameTestHelper helper) {
        ServerPlayer player = admin(helper, false);
        String id = "arcadia_dungeon:gt_denied_" + NAMES.incrementAndGet();
        String json = ChestTableJson.compact(ChestTable.legacy(id));
        helper.assertTrue(ask(player, LootAdminAction.save(id, json)) == null, "écriture acceptée");
        helper.assertTrue(ask(player, LootAdminAction.of(LootAdminAction.REQUEST)) == null, "état donné");
        helper.assertTrue(ask(player, LootAdminAction.on(LootAdminAction.DELETE, ChestTable.DEFAULT_ID)) == null,
                "suppression acceptée");
        helper.assertTrue(ArcadiaDungeon.lootAdmin().tables().registry().get(id).isEmpty(), "table écrite");
        helper.assertTrue(!file(helper, player.server).tables().containsKey(id), "table gardée");
        helper.assertTrue(GearGameTests.sent(player).stream().noneMatch(p -> p instanceof LootAdminState),
                "état envoyé à un non-opérateur");
        helper.succeed();
    }

    /** Données fausses : refusées avec leur raison, rien d'écrit ; message trop long refusé au décodage. */
    @GameTest(template = "empty", batch = "chest_tables_admin")
    public static void invalidDataIsRefused(GameTestHelper helper) {
        ServerPlayer op = admin(helper, true);
        String id = "gt_bad_" + NAMES.incrementAndGet();
        String[] bad = {
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"minecraft:nope\", \"weight\": 1 } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"gear\": \"arcadia_dungeon:nope\", \"weight\": 1 } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"minecraft:bread\", \"weight\": 0 } ] }",
                "{ \"schema_version\": 1, \"xp\": { \"rare\": -4 } }",
                "{ \"schema_version\": 1, \"rolls\": { \"min\": 0, \"max\": 99 } }",
                "{ \"schema_version\": 1, \"surprise\": true }",
                "pas du json"};
        for (String json : bad) {
            LootAdminState state = ask(op, LootAdminAction.save(id, json));
            helper.assertTrue(state != null && state.answer() == LootAdminState.REFUSED && !state.message().isEmpty(),
                    "acceptée : " + json);
        }
        String good = ChestTableJson.compact(ChestTable.legacy("x:y"));
        for (String badId : new String[]{"Pas Bon!", "a:" + "x".repeat(LootAdminService.MAX_ID), ""}) {
            LootAdminState state = ask(op, LootAdminAction.save(badId, good));
            helper.assertTrue(state != null && state.answer() == LootAdminState.REFUSED, "identifiant « " + badId
                    + " » accepté");
        }
        LootAdminState keep = ask(op, LootAdminAction.on(LootAdminAction.DELETE, ChestTable.DEFAULT_ID));
        helper.assertTrue(keep != null && keep.answer() == LootAdminState.REFUSED, "table par défaut supprimée");
        helper.assertTrue(ArcadiaDungeon.lootAdmin().tables().registry().get("arcadia_dungeon:" + id).isEmpty(),
                "table fausse écrite");
        helper.assertTrue(!file(helper, op.server).tables().containsKey("arcadia_dungeon:" + id), "table fausse gardée");
        // Réseau : aller-retour, puis JSON trop long refusé au décodage.
        LootAdminAction action = new LootAdminAction(LootAdminAction.SIMULATE, "a:b", good, "arcadia_dungeon:test",
                2, 3, 4, 100);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        LootAdminAction.CODEC.encode(buf, action);
        helper.assertTrue(LootAdminAction.CODEC.decode(buf).equals(action), "aller-retour");
        boolean refused = false;
        try {
            FriendlyByteBuf big = new FriendlyByteBuf(Unpooled.buffer());
            big.writeVarInt(LootAdminAction.SAVE);
            big.writeUtf("a:b");
            big.writeUtf("x".repeat(ChestTableJson.MAX_JSON + 10), ChestTableJson.MAX_JSON + 10);
            LootAdminAction.CODEC.decode(big);
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "JSON trop long accepté");
        helper.succeed();
    }

    /**
     * Simulateur : calcul hors du thread serveur, résultat rendu à la demande suivante depuis le cache (rien de
     * recalculé), N ouvertures bornées, demandes hors bornes refusées, une simulation à la fois et un limiteur strict.
     */
    @GameTest(template = "empty", batch = "chest_tables_admin", timeoutTicks = 200)
    public static void simulatorIsBounded(GameTestHelper helper) {
        ServerPlayer op = admin(helper, true);
        com.arcadia.dungeon.admin.LootSimulator simulator = ArcadiaDungeon.lootAdmin().simulator();
        LootAdminAction treasure = new LootAdminAction(LootAdminAction.SIMULATE, "arcadia_dungeon:treasure", "",
                "arcadia_dungeon:test", 2, 5, 2, 100);
        String draft = "{ \"schema_version\": 1, \"dungeon_gear\": false, \"rolls\": { \"min\": 1, \"max\": 1 },"
                + " \"entries\": [ { \"item\": \"minecraft:apple\", \"weight\": 1 } ] }";
        LootAdminAction drafted = new LootAdminAction(LootAdminAction.SIMULATE, "gt_draft", draft, "", 0, 0, 1, 50);
        int before = simulator.computed();
        // Lancée ailleurs : rien n'est rendu tout de suite ; une seconde simulation pendant le calcul est refusée.
        helper.assertTrue(ask(op, treasure) == null, "simulation calculée sur le thread serveur");
        LootAdminState busy = ask(op, drafted);
        helper.assertTrue(busy != null && busy.answer() == LootAdminState.LIMITED, "deux simulations à la fois");
        int[] step = {0};
        helper.succeedWhen(() -> {
            if (step[0] == 0) {
                helper.assertTrue(simulator.computed() > before, "simulation pas finie");
                LootAdminState state = ask(op, treasure);
                helper.assertTrue(state != null && state.answer() == LootAdminState.SIMULATED, "pas en cache : "
                        + (state == null ? "" : state.message()));
                helper.assertTrue(simulator.computed() == before + 1, "recalculée");
                LootAdminState.Simulation sim = state.simulation();
                helper.assertTrue(sim != null && sim.opened() == 100, "ouvertures");
                helper.assertTrue(sim.rarities().size() == 5 && sim.pieces() >= 100, "pièces du donjon " + sim.pieces());
                helper.assertTrue(sim.objects().size() <= ChestTableRoller.MAX_DISTINCT && !sim.objects().isEmpty(),
                        "objets");
                helper.assertTrue(sim.coinsMin() >= 18 && sim.coinsMax() <= 30, "rouages " + sim.coinsMin() + ".."
                        + sim.coinsMax());
                helper.assertTrue(sim.xpTotal() == 24L * 100, "expérience");
                // État : aller-retour du message (simulation comprise).
                LootAdminState full = ArcadiaDungeon.lootAdmin().state(LootAdminState.SIMULATED, "", sim);
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                LootAdminState.CODEC.encode(buf, full);
                helper.assertTrue(LootAdminState.CODEC.decode(buf).equals(full), "aller-retour de l'état");
                // Brouillon non enregistré : simulé tel quel, rien d'écrit.
                helper.assertTrue(ask(op, drafted) == null, "brouillon non lancé");
                step[0] = 1;
                throw new net.minecraft.gametest.framework.GameTestAssertException("brouillon en cours");
            }
            helper.assertTrue(simulator.computed() >= before + 2, "brouillon pas fini");
            LootAdminState done = ask(op, drafted);
            helper.assertTrue(done != null && done.simulation() != null && done.simulation().objects().size() == 1
                    && done.simulation().objects().get(0).count() == 50, "brouillon");
            helper.assertTrue(ArcadiaDungeon.lootAdmin().tables().registry().get("arcadia_dungeon:gt_draft").isEmpty(),
                    "brouillon enregistré");
            int[][] out = {{0, 0, 1, ChestTableRoller.MAX_SIMULATIONS + 1}, {0, 0, 1, 0}, {5, 0, 1, 10},
                    {0, 65, 1, 10}, {0, 0, 0, 10}, {0, 0, 17, 10}};
            for (int[] values : out) {
                LootAdminState refused = ask(op, new LootAdminAction(LootAdminAction.SIMULATE, ChestTable.DEFAULT_ID,
                        "", "", values[0], values[1], values[2], values[3]));
                helper.assertTrue(refused != null && refused.answer() == LootAdminState.REFUSED,
                        "hors bornes accepté : " + java.util.Arrays.toString(values));
            }
            // Limiteur propre au simulateur : une nouvelle simulation juste après une autre est limitée.
            ArcadiaDungeon.lootAdmin().forget(op.getUUID());
            LootAdminAction other = new LootAdminAction(LootAdminAction.SIMULATE, ChestTable.DEFAULT_ID, "", "", 0, 0,
                    1, 7);
            ArcadiaDungeon.lootAdmin().onAction(op, other);
            ArcadiaDungeon.lootAdmin().forget(op.getUUID());
            ArcadiaDungeon.lootAdmin().onAction(op, LootAdminAction.of(LootAdminAction.REQUEST));
            // Fréquence : la seconde demande immédiate est trop rapide, et rien n'est renvoyé.
            LootAdminState fast = ArcadiaDungeon.lootAdmin().onAction(op, LootAdminAction.of(LootAdminAction.REQUEST));
            helper.assertTrue(fast != null && fast.answer() == LootAdminState.LIMITED, "fréquence non limitée");
        });
    }
}
