package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.inventory.InventoryVault;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Parties à plusieurs (2 à 4 FakePlayer) : lobby (jonction, plein, hôte, prêts, départ), entrée de chacun avec le kit
 * de sa classe, vies partagées par le groupe (morts passées par l'événement NeoForge, pas par un appel direct),
 * récompenses, butin et rouages par joueur, abandon et déconnexion en cours de partie.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MultiplayerGameTests {

    /** Loin des autres tests : les instances s'alignent en x depuis ce point. */
    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 320 * InstanceSlots.SPACING);
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String ENGINEER = "arcadia_dungeon:engineer";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();

    // ---------------------------------------------------------------- lobby

    /**
     * Quatre joueurs au plus ; un cinquième est refusé, comme un membre qui rejoint deux fois ou un joueur déjà dans
     * un autre lobby. Seul l'hôte lance ; un départ ou une déconnexion en lobby ne touche pas l'inventaire ; l'hôte
     * qui part passe la main. Au lancement, chacun entre avec le kit de sa classe ; tous quittent, tout est rendu.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "multi")
    public static void lobbyOfFourThenEveryoneEnters(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer host = player(helper, runs, GUARDIAN);
        ServerPlayer mage = player(helper, runs, MAGE);
        ServerPlayer engineer = player(helper, runs, ENGINEER);
        ServerPlayer fourth = player(helper, runs, GUARDIAN);
        ServerPlayer fifth = player(helper, runs, MAGE);
        List<ServerPlayer> all = List.of(host, mage, engineer, fourth, fifth);
        Map<UUID, BlockPos> starts = new HashMap<>();
        for (ServerPlayer player : all) {
            equip(player);
            starts.put(player.getUUID(), player.blockPosition());
        }
        helper.assertTrue(runs.create(host, DUNGEON, 11).ok(), "création refusée");
        RunInstance run = runs.runOf(host.getUUID()).orElseThrow();
        helper.assertTrue(runs.join(mage, host.getUUID()).ok(), "2e joueur refusé");
        helper.assertTrue(runs.join(engineer, mage.getUUID()).ok(), "3e joueur refusé (par un membre)");
        helper.assertTrue(runs.join(fourth, host.getUUID()).ok(), "4e joueur refusé");
        helper.assertTrue(runs.join(fifth, host.getUUID()) == RunAnswer.FULL, "5e joueur accepté");
        helper.assertTrue(runs.join(mage, host.getUUID()) == RunAnswer.ALREADY_IN_RUN, "double jonction");
        helper.assertTrue(run.run().playerCount() == 4, "lobby faux");
        // Seul l'hôte lance ; les prêts sont suivis par membre.
        helper.assertTrue(runs.start(mage) == RunAnswer.NOT_HOST, "un membre a lancé la partie");
        helper.assertTrue(!runs.everyoneReady(host), "lobby prêt sans personne");
        runs.toggleReady(mage);
        runs.toggleReady(engineer);
        helper.assertTrue(!runs.everyoneReady(host), "lobby prêt sans le 4e");
        runs.toggleReady(fourth);
        helper.assertTrue(runs.everyoneReady(host), "lobby non prêt");
        // Un autre lobby, puis tentative de rejoindre le premier.
        helper.assertTrue(runs.create(fifth, DUNGEON, 12).ok(), "second lobby refusé");
        helper.assertTrue(runs.join(fifth, host.getUUID()) == RunAnswer.ALREADY_IN_RUN, "joueur dans deux lobbies");
        RunInstance other = runs.runOf(fifth.getUUID()).orElseThrow();
        runs.leave(fifth, LeaveReason.QUIT);
        helper.assertTrue(other.phase() == RunPhase.ENDED, "lobby vide non fini");
        // Déconnexion en lobby : rien n'est mis de côté, le joueur sort du lobby.
        runs.onLogout(fourth);
        helper.assertTrue(runs.runOf(fourth.getUUID()).isEmpty() && run.run().playerCount() == 3,
                "déconnecté encore dans le lobby");
        helper.assertTrue(!InventoryVault.get(host.server).has(fourth.getUUID()), "état mis de côté en lobby");
        runs.trackPlayer(fourth);
        // L'hôte part : la main passe, son inventaire n'a jamais bougé.
        helper.assertTrue(runs.leave(host, LeaveReason.QUIT).ok(), "départ de l'hôte refusé");
        helper.assertTrue(host.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "inventaire touché en lobby");
        ServerPlayer newHost = runs.player(run.run().host());
        helper.assertTrue(newHost == mage || newHost == engineer, "hôte non transmis");
        helper.assertTrue(runs.join(fifth, newHost.getUUID()).ok(), "jonction après un départ refusée");
        helper.assertTrue(runs.join(host, newHost.getUUID()).ok(), "retour de l'ancien hôte refusé");
        List<ServerPlayer> party = List.of(mage, engineer, fifth, host);
        helper.assertTrue(runs.start(newHost).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> party.forEach(player -> assertInside(helper, runs, player)))
                .thenExecute(() -> {
                    helper.assertTrue(run.phase() == RunPhase.ACTIVE, "partie non active");
                    helper.assertTrue(holds(mage, ModItems.MAGE_STAFF.get()) && holds(fifth, ModItems.MAGE_STAFF.get())
                            && holds(engineer, ModItems.ENGINEER_WRENCH.get())
                            && holds(host, ModItems.GUARDIAN_HAMMER.get()), "kit de classe faux");
                    for (ServerPlayer player : party) {
                        helper.assertTrue(InventoryVault.get(player.server).has(player.getUUID()), "état non gardé");
                        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE,
                                "pas en aventure");
                    }
                    helper.assertTrue(!runs.isInside(fourth), "le déconnecté est entré");
                    for (ServerPlayer player : party) {
                        runs.leave(player, LeaveReason.QUIT);
                        assertRestored(helper, player, starts.get(player.getUUID()));
                    }
                    helper.assertTrue(run.phase() == RunPhase.ENDED, "partie vide non finie");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- morts et vies partagées

    /**
     * Les vies sont celles du groupe : chaque mort (événement NeoForge annulé) en retire une, quel que soit le joueur ;
     * un joueur à terre ne meurt pas une seconde fois ; à 0, défaite pour tous, chacun rendu (le joueur à terre
     * compris), récompenses de défaite égales pour chacun.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "multi")
    public static void livesAreSharedByTheParty(GameTestHelper helper) {
        RunManager runs = runs(helper);
        List<ServerPlayer> party = party(helper, runs, GUARDIAN, MAGE, ENGINEER);
        Map<UUID, BlockPos> starts = starts(party);
        Map<UUID, Integer> coins = coins(party);
        ServerPlayer a = party.get(0);
        ServerPlayer b = party.get(1);
        ServerPlayer c = party.get(2);
        AtomicReference<RunInstance> run = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> party.forEach(player -> assertInside(helper, runs, player)))
                .thenExecute(() -> {
                    run.set(runs.runOf(a.getUUID()).orElseThrow());
                    helper.assertTrue(run.get().run().livesLeft() == 3, "vies de départ fausses");
                    die(helper, a);
                    helper.assertTrue(run.get().run().livesLeft() == 2, "vie non retirée (1re mort)");
                    helper.assertTrue(a.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "A pas à terre");
                    helper.assertTrue(b.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "B touché par la mort de A");
                    die(helper, a);
                    helper.assertTrue(run.get().run().livesLeft() == 2, "un joueur à terre a perdu une vie");
                    die(helper, b);
                    helper.assertTrue(run.get().run().livesLeft() == 1, "vie non retirée (2e mort)");
                    helper.assertTrue(run.get().phase() == RunPhase.ACTIVE, "défaite trop tôt");
                    die(helper, c);
                    helper.assertTrue(run.get().phase() == RunPhase.ENDED, "pas de défaite à 0 vie");
                    int gain = -1;
                    for (ServerPlayer player : party) {
                        assertRestored(helper, player, starts.get(player.getUUID()));
                        helper.assertTrue(count(player, Items.EMERALD) == 0, "objets de victoire après une défaite");
                        int delta = coins(player) - coins.get(player.getUUID());
                        helper.assertTrue(gain < 0 || delta == gain, "rouages de défaite inégaux");
                        gain = delta;
                    }
                })
                .thenSucceed();
    }

    /**
     * Un joueur à terre (spectateur) envoyé hors de son instance (menu spectateur vers un joueur d'une autre partie)
     * revient au départ de la sienne ; il reste spectateur jusqu'à sa réapparition.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "multi")
    public static void downedSpectatorStaysInItsInstance(GameTestHelper helper) {
        RunManager runs = runs(helper);
        List<ServerPlayer> party = party(helper, runs, GUARDIAN, MAGE);
        Map<UUID, BlockPos> starts = starts(party);
        ServerPlayer downed = party.get(0);
        AtomicReference<RunInstance> run = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> party.forEach(player -> assertInside(helper, runs, player)))
                .thenExecute(() -> {
                    run.set(runs.runOf(downed.getUUID()).orElseThrow());
                    die(helper, downed);
                    BlockPos spawn = run.get().playerSpawn();
                    runs.teleport(downed, helper.getLevel(), spawn.getX() + 400.5, spawn.getY(), spawn.getZ() + 0.5,
                            0, 0);
                    helper.assertTrue(!downed.blockPosition().closerThan(spawn, 50), "téléportation de test ratée");
                })
                .thenWaitUntil(() -> helper.assertTrue(downed.blockPosition().closerThan(run.get().playerSpawn(), 3),
                        "spectateur resté hors de son instance"))
                .thenExecute(() -> {
                    helper.assertTrue(downed.gameMode.getGameModeForPlayer() == GameType.SPECTATOR,
                            "ramené mais plus à terre");
                    for (ServerPlayer player : party) {
                        runs.leave(player, LeaveReason.QUIT);
                        assertRestored(helper, player, starts.get(player.getUUID()));
                    }
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- récompenses par joueur

    /**
     * Victoire à quatre, dont un qui a quitté et un à terre : les trois restants sont rendus puis récompensés
     * chacun (objets, expérience de sa propre classe, record, rouages, butin du boss dans son propre équipement) ;
     * celui qui est parti ne reçoit rien.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "multi")
    public static void victoryRewardsEachPlayerOnce(GameTestHelper helper) {
        RunManager runs = runs(helper);
        List<ServerPlayer> party = party(helper, runs, GUARDIAN, MAGE, ENGINEER, GUARDIAN);
        Map<UUID, BlockPos> starts = starts(party);
        Map<UUID, Integer> coins = coins(party);
        Map<UUID, Integer> bags = new HashMap<>();
        party.forEach(player -> bags.put(player.getUUID(), GearStore.get(player.server).bag(player.getUUID()).size()));
        ServerPlayer quitter = party.get(3);
        ServerPlayer downed = party.get(2);
        String[] classes = {GUARDIAN, MAGE, ENGINEER};
        helper.startSequence()
                .thenWaitUntil(() -> party.forEach(player -> assertInside(helper, runs, player)))
                .thenExecute(() -> {
                    RunInstance run = runs.runOf(party.get(0).getUUID()).orElseThrow();
                    runs.leave(quitter, LeaveReason.QUIT);
                    assertRestored(helper, quitter, starts.get(quitter.getUUID()));
                    die(helper, downed);
                    helper.assertTrue(downed.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "pas à terre");
                    helper.assertTrue(runs.forceVictory(party.get(0).getUUID()), "victoire refusée");
                    helper.assertTrue(run.phase() == RunPhase.ENDED, "partie non finie");
                    int gain = -1;
                    for (int i = 0; i < 3; i++) {
                        ServerPlayer player = party.get(i);
                        String name = player.getGameProfile().getName() + " : ";
                        assertRestored(helper, player, starts.get(player.getUUID()));
                        helper.assertTrue(count(player, Items.EMERALD) == 4 && count(player, Items.DIAMOND) == 1,
                                name + "objets de victoire absents ou en double");
                        var progress = ProfileStore.get(player.server).get(player.getUUID());
                        helper.assertTrue(progress.xp(classes[i]) > 0, name + "aucune expérience pour sa classe");
                        for (String other : classes) {
                            helper.assertTrue(other.equals(classes[i]) || progress.xp(other) == 0,
                                    name + "expérience donnée à une autre classe");
                        }
                        helper.assertTrue(progress.record(DUNGEON).isPresent(), name + "record absent");
                        int delta = coins(player) - coins.get(player.getUUID());
                        helper.assertTrue(delta > 0 && (gain < 0 || delta == gain), name + "rouages faux");
                        gain = delta;
                        helper.assertTrue(GearStore.get(player.server).bag(player.getUUID()).size()
                                > bags.get(player.getUUID()), name + "butin du boss absent");
                    }
                    String name = quitter.getGameProfile().getName() + " : ";
                    helper.assertTrue(count(quitter, Items.EMERALD) == 0, name + "objets après un départ");
                    helper.assertTrue(ProfileStore.get(quitter.server).get(quitter.getUUID()).xp(GUARDIAN) == 0,
                            name + "expérience après un départ");
                    helper.assertTrue(coins(quitter) == coins.get(quitter.getUUID()), name + "rouages après un départ");
                    helper.assertTrue(GearStore.get(quitter.server).bag(quitter.getUUID()).size()
                            == bags.get(quitter.getUUID()), name + "butin du boss après un départ");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- déconnexions

    /**
     * Déconnexions en pleine partie : l'hôte qui se déconnecte passe la main, la partie continue pour les autres ;
     * un joueur à terre qui se déconnecte aussi. Seul le dernier présent est récompensé ; les déconnectés sont rendus
     * à la reconnexion (mode survie, même pour celui qui était spectateur), sans récompense.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "multi")
    public static void disconnectsDuringTheRun(GameTestHelper helper) {
        RunManager runs = runs(helper);
        List<ServerPlayer> party = party(helper, runs, GUARDIAN, MAGE, ENGINEER);
        Map<UUID, BlockPos> starts = starts(party);
        Map<UUID, Integer> coins = coins(party);
        ServerPlayer host = party.get(0);
        ServerPlayer stayer = party.get(1);
        ServerPlayer downed = party.get(2);
        helper.startSequence()
                .thenWaitUntil(() -> party.forEach(player -> assertInside(helper, runs, player)))
                .thenExecute(() -> {
                    RunInstance run = runs.runOf(host.getUUID()).orElseThrow();
                    runs.onLogout(host);
                    helper.assertTrue(run.phase() == RunPhase.ACTIVE, "la partie s'est arrêtée");
                    helper.assertTrue(!run.run().host().equals(host.getUUID()), "hôte non transmis");
                    helper.assertTrue(runs.runOf(host.getUUID()).isEmpty(), "déconnecté encore dans la partie");
                    helper.assertTrue(InventoryVault.get(host.server).has(host.getUUID()), "état perdu à la déconnexion");
                    die(helper, downed);
                    runs.onLogout(downed);
                    helper.assertTrue(run.phase() == RunPhase.ACTIVE && run.run().playerCount() == 1,
                            "partie finie avec un joueur restant");
                    helper.assertTrue(runs.isInside(stayer), "le restant n'est plus dedans");
                    helper.assertTrue(runs.forceVictory(stayer.getUUID()), "victoire refusée");
                    assertRestored(helper, stayer, starts.get(stayer.getUUID()));
                    helper.assertTrue(count(stayer, Items.EMERALD) == 4, "restant non récompensé");
                    // Reconnexion : tout rendu, rien gagné.
                    for (ServerPlayer player : List.of(host, downed)) {
                        String name = player.getGameProfile().getName() + " : ";
                        runs.trackPlayer(player);
                        runs.onLogin(player);
                        assertRestored(helper, player, starts.get(player.getUUID()));
                        helper.assertTrue(count(player, Items.EMERALD) == 0, name + "objets de victoire");
                        helper.assertTrue(coins(player) == coins.get(player.getUUID()), name + "rouages");
                        helper.assertTrue(!runs.isInside(player), name + "encore dans le donjon");
                    }
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs, String classId) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "mp_" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, classId).ok(), "classe refusée");
        return player;
    }

    /** Un groupe équipé, lancé par le premier ; le décompte est nul, la construction suit. */
    private static List<ServerPlayer> party(GameTestHelper helper, RunManager runs, String... classes) {
        List<ServerPlayer> party = new java.util.ArrayList<>();
        for (String classId : classes) {
            ServerPlayer player = player(helper, runs, classId);
            equip(player);
            party.add(player);
        }
        ServerPlayer host = party.get(0);
        helper.assertTrue(runs.create(host, DUNGEON, 21).ok(), "création refusée");
        for (int i = 1; i < party.size(); i++) {
            helper.assertTrue(runs.join(party.get(i), host.getUUID()).ok(), "jonction refusée");
        }
        helper.assertTrue(runs.start(host).ok(), "lancement refusé");
        return List.copyOf(party);
    }

    private static Map<UUID, BlockPos> starts(List<ServerPlayer> party) {
        Map<UUID, BlockPos> starts = new HashMap<>();
        party.forEach(player -> starts.put(player.getUUID(), player.blockPosition()));
        return starts;
    }

    private static Map<UUID, Integer> coins(List<ServerPlayer> party) {
        Map<UUID, Integer> coins = new HashMap<>();
        party.forEach(player -> coins.put(player.getUUID(), coins(player)));
        return coins;
    }

    private static int coins(ServerPlayer player) {
        return WalletStore.get(player.server).wallet(player.getUUID()).balance();
    }

    private static void equip(ServerPlayer player) {
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        player.getInventory().setItem(20, new ItemStack(Items.APPLE, 10));
        player.experienceLevel = 5;
    }

    private static void assertRestored(GameTestHelper helper, ServerPlayer player, BlockPos start) {
        String name = player.getGameProfile().getName() + " : ";
        helper.assertTrue(player.getInventory().getItem(0).is(Items.DIAMOND_SWORD), name + "épée non rendue");
        helper.assertTrue(player.getInventory().getItem(20).getCount() == 10, name + "pommes non rendues");
        helper.assertTrue(player.experienceLevel == 5, name + "expérience non rendue");
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, name + "mode non rendu");
        helper.assertTrue(player.blockPosition().closerThan(start, 1.5), name + "position non rendue");
        helper.assertTrue(!InventoryVault.get(player.server).has(player.getUUID()), name + "enregistrement non effacé");
        helper.assertTrue(player.getHealth() > 0, name + "rendu mort");
    }

    private static void assertInside(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.isInside(player), "pas encore dans le donjon");
    }

    /** Mort par l'événement NeoForge, comme {@code ServerPlayer.die} : en donjon actif, elle doit être annulée. */
    private static void die(GameTestHelper helper, ServerPlayer player) {
        LivingDeathEvent event = NeoForge.EVENT_BUS.post(new LivingDeathEvent(player,
                player.damageSources().generic()));
        helper.assertTrue(event.isCanceled(), "mort non annulée en donjon");
    }

    private static boolean holds(ServerPlayer player, Item item) {
        return player.getInventory().getItem(0).is(item);
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }
}
