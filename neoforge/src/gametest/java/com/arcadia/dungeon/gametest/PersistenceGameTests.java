package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.inventory.InventoryIsolation;
import com.arcadia.dungeon.inventory.InventoryVault;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Constats de l'audit : objets hors de l'inventaire (grille, curseur), crash après une déconnexion,
 * joueur mort à l'entrée, aller-retour NBT des données sauvegardées.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PersistenceGameTests {

    /** Loin des autres tests : les instances s'alignent en x depuis ce point. */
    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 40 * InstanceSlots.SPACING);
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();

    /** Grille 2×2 et curseur : rien n'est perdu à l'entrée, rien du donjon ne sort à la fin. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "persistence")
    public static void looseItemsNeitherLostNorDuplicated(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        player.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.DIAMOND, 2));
        player.inventoryMenu.setCarried(new ItemStack(Items.GOLD_INGOT, 3));
        create(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    helper.assertTrue(count(player, Items.DIAMOND) == 0 && count(player, Items.GOLD_INGOT) == 0,
                            "grille ou curseur gardés en donjon");
                    helper.assertTrue(player.inventoryMenu.getCraftSlots().isEmpty()
                            && player.inventoryMenu.getCarried().isEmpty(), "grille ou curseur non vidés");
                    // Objets du donjon laissés hors de l'inventaire.
                    player.inventoryMenu.getCraftSlots().setItem(1, new ItemStack(Items.NETHER_STAR));
                    player.inventoryMenu.setCarried(new ItemStack(Items.EMERALD, 5));
                    helper.assertTrue(runs.leave(player, LeaveReason.QUIT).ok(), "départ refusé");
                    assertRestored(helper, player, start);
                    helper.assertTrue(count(player, Items.DIAMOND) == 2, "diamants de la grille perdus");
                    helper.assertTrue(count(player, Items.GOLD_INGOT) == 3, "or du curseur perdu");
                    // Fermeture de l'écran après la restauration : rien ne doit revenir.
                    player.inventoryMenu.removed(player);
                    helper.assertTrue(count(player, Items.NETHER_STAR) == 0 && count(player, Items.EMERALD) == 0,
                            "objet du donjon sorti");
                })
                .thenSucceed();
    }

    /**
     * Crash après une déconnexion : le coffre n'a pas été sauvegardé, player.dat si. Un nouvel objet
     * joueur relu depuis ce player.dat récupère tout à la connexion.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "persistence")
    public static void crashAfterLogoutRestoresFromPlayerData(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        create(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    runs.onLogout(player);
                    CompoundTag playerDat = player.saveWithoutId(new CompoundTag());
                    // Le crash perd le coffre.
                    InventoryVault.get(player.server).remove(player.getUUID());
                    FakePlayer reloaded = new FakePlayer(helper.getLevel(), player.getGameProfile());
                    reloaded.load(playerDat);
                    helper.assertTrue(InventoryIsolation.hasPending(reloaded), "instantané absent de player.dat");
                    runs.onLogin(reloaded);
                    assertRestored(helper, reloaded, start);
                })
                .thenSucceed();
    }

    /** Coffre non sauvegardé après une restauration réussie : l'instantané n'est jamais rendu deux fois. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "persistence")
    public static void staleVaultEntryIsNotRestoredTwice(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        create(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    InventoryVault vault = InventoryVault.get(player.server);
                    CompoundTag stale = vault.get(player.getUUID()).orElseThrow();
                    helper.assertTrue(runs.leave(player, LeaveReason.QUIT).ok(), "départ refusé");
                    assertRestored(helper, player, start);
                    // Le joueur range son épée ; le crash remet l'ancien coffre.
                    player.getInventory().setItem(0, ItemStack.EMPTY);
                    vault.store(player.getUUID(), stale);
                    helper.assertTrue(!InventoryIsolation.hasPending(player), "ancien instantané encore en attente");
                    helper.assertTrue(!vault.has(player.getUUID()), "ancien instantané gardé");
                    runs.onLogin(player);
                    helper.assertTrue(count(player, Items.DIAMOND_SWORD) == 0, "épée rendue deux fois");
                })
                .thenSucceed();
    }

    /** Hôte mort : lancement refusé. Membre mort à l'entrée : il quitte la partie, rien n'est isolé. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "persistence")
    public static void deadPlayerDoesNotEnter(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        equip(player);
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        player.setHealth(0);
        helper.assertTrue(runs.start(player) == RunAnswer.DEAD, "lancement accepté par un mort");
        player.setHealth(player.getMaxHealth());
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        // Mort pendant la construction, avant l'entrée.
        player.setHealth(0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.runOf(player.getUUID()).isEmpty(), "toujours dans la partie"))
                .thenExecute(() -> {
                    helper.assertTrue(!runs.isInside(player), "mort entré dans le donjon");
                    helper.assertTrue(!InventoryIsolation.hasPending(player), "mort isolé");
                    helper.assertTrue(count(player, Items.DIAMOND_SWORD) == 1, "inventaire du mort touché");
                    player.setHealth(player.getMaxHealth());
                })
                .thenSucceed();
    }

    /** Coffre, emplacements et profils : sauvegarde puis lecture donnent les mêmes données. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "persistence")
    public static void savedDataRoundTrip(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        UUID id = UUID.randomUUID();
        CompoundTag state = new CompoundTag();
        state.putString("marker", "ok");

        InventoryVault vault = InventoryVault.get(helper.getLevel().getServer());
        vault.store(id, state);
        CompoundTag vaultTag = vault.save(new CompoundTag(), registries);
        InventoryVault vaultCopy = InventoryVault.load(vaultTag, registries);
        helper.assertTrue(vaultCopy.get(id).map(tag -> tag.getString("marker")).orElse("").equals("ok"),
                "coffre mal relu");
        helper.assertTrue(vaultCopy.save(new CompoundTag(), registries).equals(vaultTag), "coffre différent");
        vault.remove(id);

        ProfileStore profiles = ProfileStore.get(helper.getLevel().getServer());
        profiles.update(id, progress -> progress.select(GUARDIAN));
        CompoundTag profileTag = profiles.save(new CompoundTag(), registries);
        ProfileStore profileCopy = ProfileStore.load(profileTag, registries);
        helper.assertTrue(profileCopy.get(id).selected().orElse("").equals(GUARDIAN), "profil mal relu");
        helper.assertTrue(profileCopy.save(new CompoundTag(), registries).equals(profileTag), "profils différents");

        InstanceSlots.Slot slot = InstanceSlots.claim(helper.getLevel(), BASE.offset(0, 0, InstanceSlots.SPACING),
                origin -> new net.minecraft.world.level.levelgen.structure.BoundingBox(origin));
        CompoundTag slotTag = InstanceSlots.of(helper.getLevel()).save(new CompoundTag(), registries);
        InstanceSlots slotCopy = InstanceSlots.load(slotTag, registries);
        helper.assertTrue(slotCopy.save(new CompoundTag(), registries).equals(slotTag), "emplacements différents");
        helper.assertTrue(!slotTag.getList("occupied", 10).isEmpty(), "aucun emplacement sauvegardé");
        InstanceSlots.release(helper.getLevel(), slot.index());
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "adp_" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
        return player;
    }

    private static void create(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
    }

    private static void equip(ServerPlayer player) {
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        player.getInventory().setItem(39, new ItemStack(Items.GOLDEN_HELMET));
        player.experienceLevel = 7;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 600));
    }

    private static void assertRestored(GameTestHelper helper, ServerPlayer player, BlockPos start) {
        helper.assertTrue(player.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "épée non rendue");
        helper.assertTrue(player.getInventory().getItem(39).is(Items.GOLDEN_HELMET), "armure non rendue");
        helper.assertTrue(player.experienceLevel == 7, "expérience non rendue");
        helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SPEED), "effets non rendus");
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "mode non rendu");
        helper.assertTrue(player.blockPosition().closerThan(start, 1.5), "position non rendue");
        helper.assertTrue(!InventoryIsolation.hasPending(player), "enregistrement non effacé");
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }
}
