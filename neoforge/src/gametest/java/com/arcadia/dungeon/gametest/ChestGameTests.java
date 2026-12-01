package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.marker.ChestReveal;
import com.arcadia.dungeon.net.ChestLootAction;
import com.arcadia.dungeon.net.ChestLootState;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Coffres de donjon du mod : bloc posé à la place des coffres marqués (anciens coffres vanilla convertis), allure et
 * état ouvert par joueur, butin tiré à l'ouverture et gardé au coffre, prise unique (double clic, deux joueurs,
 * déconnexion), inventaire et sac pleins, distance, rangement d'office à la fin. Espace {@code chests}
 * ({@code -Pgametests=chests}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_chests")
@PrefixGameTestTemplate(false)
public final class ChestGameTests {

    private ChestGameTests() {}

    // ---------------------------------------------------------------- outils (aussi pour les autres tests)

    /** Place le joueur juste au-dessus du coffre (à portée de clic). */
    static void reach(ServerPlayer player, BlockPos chest) {
        player.moveTo(chest.getX() + 0.5, chest.getY() + 1, chest.getZ() + 0.5, 0, 60);
    }

    /** « Tout prendre », hors de la limite de fréquence (une demande par test). */
    static boolean takeAll(ServerPlayer player, BlockPos chest) {
        return act(player, chest, ChestLootAction.TAKE_ALL, 0);
    }

    static boolean act(ServerPlayer player, BlockPos chest, int action, int entry) {
        ArcadiaDungeon.chestLoot().forget(player.getUUID());
        return ArcadiaDungeon.chestLoot().onAction(player, new ChestLootAction(chest.asLong(), action, entry));
    }

    private static List<SkillFx> chestMessages(ServerPlayer player, BlockPos pos) {
        return GearGameTests.sent(player).stream().filter(p -> p instanceof SkillFx).map(p -> (SkillFx) p)
                .filter(fx -> fx.effectId().equals(ChestReveal.FX) && fx.seed() == pos.asLong()).toList();
    }

    private static List<ChestLootState> lootStates(ServerPlayer player) {
        return GearGameTests.sent(player).stream().filter(p -> p instanceof ChestLootState)
                .map(p -> (ChestLootState) p).toList();
    }

    private static ChestLootState lastLoot(ServerPlayer player) {
        List<ChestLootState> states = lootStates(player);
        return states.isEmpty() ? null : states.getLast();
    }

    private static int gearIn(ChestLootState state) {
        return (int) state.entries().stream().filter(ChestLootState.Entry::gear).count();
    }

    private static int remaining(GearGameTests.Fixture f) {
        return ArcadiaDungeon.chestLoot().remaining(f.run(), f.player().getUUID(), f.chest());
    }

    /** Ouvre le coffre de la partie à portée ; @return le premier état reçu (ouverture). */
    private static ChestLootState open(GameTestHelper helper, GearGameTests.Fixture f) {
        reach(f.player(), f.chest());
        GearGameTests.click(f.player(), f.chest());
        ChestLootState first = lootStates(f.player()).stream().filter(ChestLootState::opening).findFirst().orElse(null);
        helper.assertTrue(first != null, "aucun écran de butin envoyé");
        return first;
    }

    /** Deux joueurs dans la même partie (seed qui contient la pièce « treasure »). */
    private static List<GearGameTests.Fixture> party(GameTestHelper helper) {
        long seed = 1;
        Kit kit = ArcadiaDungeon.kits().get(ArcadiaDungeon.id("test")).orElseThrow();
        while (DungeonAssembler.assemble(kit, seed).pieces().stream()
                .noneMatch(p -> p.definition().id().equals("treasure"))) {
            seed++;
        }
        RunManager runs = GearGameTests.runs(helper);
        ServerPlayer a = GearGameTests.player(helper, runs);
        ServerPlayer b = GearGameTests.player(helper, runs);
        helper.assertTrue(runs.create(a, GearGameTests.DUNGEON, seed).ok(), "création refusée");
        helper.assertTrue(runs.join(b, a.getUUID()).ok(), "jonction refusée");
        helper.assertTrue(runs.start(a).ok(), "lancement refusé");
        return List.of(new GearGameTests.Fixture(runs, a, new AtomicReference<>()),
                new GearGameTests.Fixture(runs, b, new AtomicReference<>()));
    }

    // ---------------------------------------------------------------- tests

    /** À l'entrée : le coffre vanilla du kit est devenu le bloc du mod, à l'allure annoncée, fermé. */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chests_enter")
    public static void enteringConvertsAndSendsClosedChests(GameTestHelper helper) {
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenWaitUntil(() -> helper.assertFalse(chestMessages(f.player(), f.chest()).isEmpty(),
                        "coffre non annoncé"))
                .thenExecute(() -> {
                    BlockPos chest = f.chest();
                    BlockState block = f.run().level().orElseThrow().getBlockState(chest);
                    ChestStyle style = ArcadiaDungeon.chests().styleAt(f.run(), chest);
                    helper.assertTrue(block.getBlock() instanceof DungeonChestBlock, "coffre non converti : " + block);
                    helper.assertTrue(DungeonChestBlock.style(block) == style, "allure du bloc " + block);
                    SkillFx fx = chestMessages(f.player(), chest).getFirst();
                    helper.assertTrue(style != null && fx.phase() == style.ordinal(), "allure annoncée " + fx.phase());
                    helper.assertTrue(fx.yaw() == block.getValue(DungeonChestBlock.FACING).toYRot(), "orientation");
                    f.runs().stop(f.player().getUUID());
                })
                .thenSucceed();
    }

    /**
     * Ouverture : animation annoncée une fois à l'ouvreur, butin tiré et gardé au coffre (rien dans le sac avant la
     * prise), écran rouvert au second clic ; une prise par objet, double demande sans effet, limite de fréquence.
     */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chests_open")
    public static void openingKeepsLootInChestAndTakeIsSingle(GameTestHelper helper) {
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ChestLootState first = open(helper, f);
                    GearGameTests.click(f.player(), f.chest());
                    long announced = chestMessages(f.player(), f.chest()).stream()
                            .filter(fx -> fx.phase() >= ChestReveal.OPENED).count();
                    helper.assertTrue(announced == 1, "ouvertures annoncées : " + announced);
                    helper.assertTrue(lootStates(f.player()).size() == 2 && !lastLoot(f.player()).opening(),
                            "second clic : écran rouvert sans animation");
                    int gear = gearIn(first);
                    helper.assertTrue(gear == 1 && first.entries().size() > 1, "butin : " + first.entries());
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().isEmpty(), "pièce rangée avant la prise");
                    ChestLootState.Entry piece = first.entries().stream().filter(ChestLootState.Entry::gear)
                            .findFirst().orElseThrow();
                    helper.assertTrue(act(f.player(), f.chest(), ChestLootAction.TAKE, piece.id()), "prise refusée");
                    helper.assertFalse(ArcadiaDungeon.chestLoot().onAction(f.player(), new ChestLootAction(
                            f.chest().asLong(), ChestLootAction.TAKE_ALL, 0)), "limite de fréquence absente");
                    act(f.player(), f.chest(), ChestLootAction.TAKE, piece.id());
                    act(f.player(), f.chest(), ChestLootAction.TAKE, piece.id());
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().size() == 1, "pièce dupliquée");
                    helper.assertTrue(remaining(f) == first.entries().size() - 1, "objets restants " + remaining(f));
                    helper.assertTrue(takeAll(f.player(), f.chest()) && remaining(f) == 0, "tout prendre");
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().size() == 1, "pièce dupliquée (tout)");
                    helper.assertTrue(lastLoot(f.player()).entries().isEmpty(), "état vide non envoyé");
                    f.runs().stop(f.player().getUUID());
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().size() == 1, "pièce rendue deux fois");
                })
                .thenSucceed();
    }

    /** Deux joueurs : chacun son butin et son état ouvert ; ce que l'un prend ne touche pas l'autre. */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chests_party")
    public static void twoPlayersEachTakeTheirOwnOnce(GameTestHelper helper) {
        List<GearGameTests.Fixture> party = party(helper);
        GearGameTests.Fixture a = party.get(0);
        GearGameTests.Fixture b = party.get(1);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(a.inside() && b.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    open(helper, a);
                    helper.assertTrue(chestMessages(b.player(), a.chest()).stream()
                            .noneMatch(fx -> fx.phase() >= ChestReveal.OPENED), "ouverture montrée à l'autre joueur");
                    ChestLootState mine = open(helper, b);
                    helper.assertTrue(takeAll(a.player(), a.chest()), "prise refusée");
                    takeAll(a.player(), a.chest());
                    helper.assertTrue(remaining(b) == mine.entries().size(), "butin de l'autre touché");
                    helper.assertTrue(GearGameTests.bag(b.player()).pieces().isEmpty(), "sac de l'autre rempli");
                    helper.assertFalse(act(b.player(), b.chest(), ChestLootAction.TAKE, 99_999),
                            "numéro inconnu accepté");
                    takeAll(b.player(), b.chest());
                    helper.assertTrue(GearGameTests.bag(a.player()).pieces().size() == 1
                            && GearGameTests.bag(b.player()).pieces().size() == 1, "une pièce chacun");
                    a.runs().stop(a.player().getUUID());
                    a.runs().stop(b.player().getUUID());
                    helper.assertTrue(GearGameTests.bag(a.player()).pieces().size() == 1
                            && GearGameTests.bag(b.player()).pieces().size() == 1, "pièce rendue à la fin");
                })
                .thenSucceed();
    }

    /** Déconnexion sans rien prendre : la pièce est rangée d'office, une seule fois, et rien n'est repris après. */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chests_logout")
    public static void disconnectBanksGearOnce(GameTestHelper helper) {
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    BlockPos chest = f.chest();
                    var run = f.run();
                    open(helper, f);
                    f.runs().onLogout(f.player());
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().size() == 1, "pièce perdue au départ");
                    f.runs().onLogin(f.player());
                    reach(f.player(), chest);
                    takeAll(f.player(), chest);
                    GearGameTests.click(f.player(), chest);
                    takeAll(f.player(), chest);
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().size() == 1, "pièce dupliquée : "
                            + GearGameTests.bag(f.player()).pieces().size());
                    helper.assertTrue(ArcadiaDungeon.chestLoot().remaining(run, f.player().getUUID(), chest) <= 0,
                            "butin encore au coffre après le départ");
                    f.runs().stop(f.player().getUUID());
                })
                .thenSucceed();
    }

    /** Inventaire et sac pleins : rien ne se perd, tout reste au coffre ; une fois de la place faite, la prise passe. */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chests_full")
    public static void fullInventoryAndBagKeepLootInChest(GameTestHelper helper) {
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ServerPlayer player = f.player();
                    ChestLootState first = open(helper, f);
                    var items = player.getInventory().items;
                    for (int i = 0; i < items.size(); i++) {
                        items.set(i, new ItemStack(Items.BEDROCK, 64));
                    }
                    GearStore.get(player.server).change(player.getUUID(), bag -> {
                        while (bag.add(GearGameTests.piece(GearSlot.RING, "", Rarity.COMMON,
                                List.of(new StatRoll(GearStat.values()[0], 1)), null, 0)).isPresent()) {
                            // remplit le sac
                        }
                        return null;
                    });
                    int bagSize = GearGameTests.bag(player).pieces().size();
                    helper.assertFalse(takeAll(player, f.chest()), "prise acceptée sans place");
                    helper.assertTrue(remaining(f) == first.entries().size(), "objet perdu : " + remaining(f));
                    helper.assertTrue(GearGameTests.bag(player).pieces().size() == bagSize, "sac dépassé");
                    int notice = lastLoot(player).notice();
                    helper.assertTrue(notice == ChestLootState.BAG_FULL || notice == ChestLootState.INVENTORY_FULL,
                            "avertissement absent : " + notice);
                    for (int i = 0; i < items.size(); i++) {
                        items.set(i, ItemStack.EMPTY);
                    }
                    int spare = GearGameTests.bag(player).pieces().getFirst().id();
                    GearStore.get(player.server).change(player.getUUID(), bag -> bag.discard(spare));
                    helper.assertTrue(takeAll(player, f.chest()) && remaining(f) == 0, "prise après place faite");
                    helper.assertTrue(GearGameTests.bag(player).pieces().size() == bagSize, "pièce du coffre rangée");
                    f.runs().stop(player.getUUID());
                })
                .thenSucceed();
    }

    /** Trop loin : ni ouverture ni prise ; à portée, la prise passe. */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chests_far")
    public static void farPlayersCannotOpenOrTake(GameTestHelper helper) {
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ServerPlayer player = f.player();
                    BlockPos chest = f.chest();
                    player.moveTo(chest.getX() + 12.5, chest.getY(), chest.getZ() + 0.5, 0, 0);
                    GearGameTests.click(player, chest);
                    helper.assertTrue(remaining(f) == -1, "coffre ouvert de loin");
                    open(helper, f);
                    player.moveTo(chest.getX() + 12.5, chest.getY(), chest.getZ() + 0.5, 0, 0);
                    int before = remaining(f);
                    helper.assertFalse(takeAll(player, chest), "prise de loin acceptée");
                    helper.assertTrue(remaining(f) == before && lastLoot(player).notice() == ChestLootState.TOO_FAR,
                            "prise de loin");
                    reach(player, chest);
                    helper.assertTrue(takeAll(player, chest) && remaining(f) == 0, "prise à portée");
                    f.runs().stop(player.getUUID());
                })
                .thenSucceed();
    }

    /**
     * Ancien coffre vanilla d'une instance déjà posée : converti au premier clic (aucun écran vanilla), butin géré ;
     * une pièce non prise est rangée d'office à la fin de la partie.
     */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "chests_legacy")
    public static void legacyVanillaChestIsConvertedAndBanked(GameTestHelper helper) {
        GearGameTests.Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    BlockPos chest = f.chest();
                    var level = f.run().level().orElseThrow();
                    level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST), 2);
                    ChestLootState first = open(helper, f);
                    BlockState block = level.getBlockState(chest);
                    helper.assertTrue(block.getBlock() instanceof DungeonChestBlock
                            && block.getValue(DungeonChestBlock.FACING) == Direction.WEST, "non converti : " + block);
                    helper.assertTrue(f.player().containerMenu == f.player().inventoryMenu, "écran vanilla ouvert");
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().isEmpty(), "pièce rangée trop tôt");
                    f.runs().stop(f.player().getUUID());
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().size() == gearIn(first),
                            "pièce non rangée à la fin : " + GearGameTests.bag(f.player()).pieces().size());
                })
                .thenSucceed();
    }
}
