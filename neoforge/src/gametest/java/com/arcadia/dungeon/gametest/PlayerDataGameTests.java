package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.economy.Wallet;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.dialogue.DialogueStore;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.inventory.InventoryVault;
import com.arcadia.dungeon.net.QuestAction;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.player.Diagnostics;
import com.arcadia.dungeon.player.LegacyMigration;
import com.arcadia.dungeon.player.PlayerAttachments;
import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.quest.QuestStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.talent.TalentStore;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Données des joueurs dans un fichier par joueur : migration des anciens fichiers globaux, persistance à la
 * reconnexion et à la mort, tables internes vidées après les déconnexions et les fins de partie, administration d'un
 * joueur hors ligne. Chaque test a son lot (joué seul : les tailles comparées ne bougent pas avec d'autres tests).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_playerdata")
@PrefixGameTestTemplate(false)
public final class PlayerDataGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 600 * InstanceSlots.SPACING);
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final AtomicInteger NAMES = new AtomicInteger();

    // ---------------------------------------------------------------- migration

    /** Anciens fichiers globaux : tout passe dans le fichier de chaque joueur, une seule fois, sans doublon. */
    @GameTest(template = "empty", batch = "playerdata_migration")
    public static void legacyFilesMigrateOnceWithoutLoss(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        Path root = server.getWorldPath(LevelResource.ROOT).resolve("arcadia_dungeon_tests")
                .resolve("migration-" + UUID.randomUUID());
        Path dataDir = root.resolve("data");
        Path playersDir = root.resolve("players");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        // Ancien format : les vues détachées écrivent exactement les entrées des anciens SavedData.
        WalletStore wallets = WalletStore.load(new CompoundTag(), registries);
        wallets.put(a, new Wallet(250, 3));
        wallets.put(b, new Wallet(999, 0));
        GearStore gear = GearStore.load(new CompoundTag(), registries);
        gear.change(a, bag -> {
            bag.add(piece());
            bag.add(piece());
            return null;
        });
        gear.setDraws(a, 7);
        ProfileStore profiles = ProfileStore.load(new CompoundTag(), registries);
        profiles.update(a, progress -> progress.select(GUARDIAN).withXp(GUARDIAN, 120));
        TalentStore talents = TalentStore.load(new CompoundTag(), registries);
        talents.setBonus(a, GUARDIAN, 4);
        QuestStore quests = QuestStore.load(new CompoundTag(), registries);
        quests.log(a).restore(20_000L, true, List.of(new QuestLog.Entry("arcadia_dungeon:q", 2, false)), List.of(),
                List.of("arcadia_dungeon:title"), "arcadia_dungeon:title");
        quests.setDirty(a);
        DialogueStore dialogues = DialogueStore.load(new CompoundTag(), registries);
        dialogues.flag(a, "met", true);
        InventoryVault vault = InventoryVault.load(new CompoundTag(), registries);
        CompoundTag state = new CompoundTag();
        state.putString("inventory", "kept");
        vault.store(a, state);
        CompoundTag legacyWallets = wallets.save(new CompoundTag(), registries);
        legacy(dataDir, "arcadia_dungeon_wallets", legacyWallets);
        legacy(dataDir, "arcadia_dungeon_gear", gear.save(new CompoundTag(), registries));
        legacy(dataDir, "arcadia_dungeon_profiles", profiles.save(new CompoundTag(), registries));
        legacy(dataDir, "arcadia_dungeon_talents", talents.save(new CompoundTag(), registries));
        legacy(dataDir, "arcadia_dungeon_quests", quests.save(new CompoundTag(), registries));
        legacy(dataDir, "arcadia_dungeon_dialogues", dialogues.save(new CompoundTag(), registries));
        legacy(dataDir, "arcadia_dungeon_vault", vault.save(new CompoundTag(), registries));
        // B a déjà un fichier au nouveau format (bourse plus récente) : rien ne le remplace.
        CompoundTag bWallet = new CompoundTag();
        bWallet.putInt("balance", 10);
        bWallet.putInt("purchases", 0);
        CompoundTag bFile = new CompoundTag();
        bFile.put("wallet", bWallet);
        write(playersDir.resolve(b + ".dat"), bFile);

        LegacyMigration.Report first = LegacyMigration.migrate(dataDir, playersDir);
        helper.assertTrue(first.files().size() == 7, "anciens fichiers non tous migrés : " + first.files());
        helper.assertTrue(first.players() == 1 && first.kept() == 1, "migration inattendue : " + first);
        helper.assertFalse(Files.exists(dataDir.resolve("arcadia_dungeon_wallets.dat")), "ancien fichier relisible");
        helper.assertTrue(Files.exists(dataDir.resolve("arcadia_dungeon_wallets.dat" + LegacyMigration.MIGRATED)),
                "ancien fichier non gardé en sauvegarde");

        PlayerData data = PlayerData.open(server, playersDir);
        try {
            helper.assertTrue(WalletStore.of(data).wallet(a).equals(new Wallet(250, 3)), "bourse perdue");
            helper.assertTrue(WalletStore.of(data).wallet(b).equals(new Wallet(10, 0)), "bourse récente écrasée");
            helper.assertTrue(GearStore.of(data).bag(a).size() == 2 && GearStore.of(data).draws(a) == 7,
                    "équipement perdu");
            helper.assertTrue(ProfileStore.of(data).get(a).classXp().getOrDefault(GUARDIAN, 0) == 120
                    && ProfileStore.of(data).get(a).selected().isPresent(), "profil perdu");
            helper.assertTrue(TalentStore.of(data).bonus(a, GUARDIAN) == 4, "talents perdus");
            QuestLog log = QuestStore.of(data).log(a);
            helper.assertTrue(log.accepted() && log.dailies().size() == 1 && log.dailies().get(0).progress() == 2
                    && "arcadia_dungeon:title".equals(log.activeTitle()), "journal perdu");
            helper.assertTrue(DialogueStore.of(data).flag(a, "met"), "mémoire de dialogue perdue");
            helper.assertTrue(InventoryVault.of(data).get(a).map(tag -> tag.getString("inventory"))
                    .filter("kept"::equals).isPresent(), "coffre d'inventaire perdu");
        } finally {
            data.close();
        }

        // Un ancien fichier remis par erreur : rien de ce qui est déjà migré n'est rajouté (pas de doublon).
        legacy(dataDir, "arcadia_dungeon_wallets", legacyWallets);
        LegacyMigration.Report second = LegacyMigration.migrate(dataDir, playersDir);
        helper.assertTrue(second.players() == 0 && second.kept() == 2, "seconde migration inattendue : " + second);
        helper.assertTrue(LegacyMigration.migrate(dataDir, playersDir).files().isEmpty(), "ancien fichier relu");
        PlayerData again = PlayerData.open(server, playersDir);
        try {
            helper.assertTrue(WalletStore.of(again).wallet(a).equals(new Wallet(250, 3)), "rouages doublés");
            helper.assertTrue(GearStore.of(again).bag(a).size() == 2, "pièces doublées");
        } finally {
            again.close();
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- persistance

    /** Déconnexion (écrit puis libéré), reconnexion (relu du disque), mort (données et point de la brume gardés). */
    @GameTest(template = "empty", batch = "playerdata_persist")
    public static void dataSurvivesReconnectAndDeath(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        MinecraftServer server = player.server;
        UUID id = player.getUUID();
        WalletStore.get(server).credit(id, 77);
        GearStore.get(server).nextDraw(id);
        TalentStore.get(server).setBonus(id, GUARDIAN, 3);
        DialogueStore.get(server).flag(id, "met", true);
        int dailies = ArcadiaDungeon.quests().log(server, id).dailies().size();
        CompoundTag origin = new CompoundTag();
        origin.putString("dimension", "minecraft:overworld");
        origin.putDouble("x", 12.5);
        player.setData(PlayerAttachments.MIST_ORIGIN, origin);

        PlayerData data = PlayerData.get(server);
        data.release(id);
        helper.assertFalse(data.isLoaded(id), "joueur gardé en mémoire après la déconnexion");
        data.awaitWrites();
        helper.assertTrue(Files.exists(server.getWorldPath(LevelResource.ROOT).resolve(PlayerData.FOLDER)
                .resolve(id + ".dat")), "fichier du joueur non écrit");
        helper.assertTrue(data.pendingCount() == 0, "écriture restée en attente");

        // Reconnexion : tout est relu du fichier.
        helper.assertTrue(WalletStore.get(server).wallet(id).balance() == 77, "bourse perdue à la reconnexion");
        helper.assertTrue(GearStore.get(server).draws(id) == 1, "tirages perdus à la reconnexion");
        helper.assertTrue(TalentStore.get(server).bonus(id, GUARDIAN) == 3, "talents perdus à la reconnexion");
        helper.assertTrue(DialogueStore.get(server).flag(id, "met"), "dialogues perdus à la reconnexion");
        helper.assertTrue(QuestStore.get(server).log(id).dailies().size() == dailies, "journal perdu à la reconnexion");

        // Mort : le joueur réapparu garde le point de la brume ; les données par joueur ne bougent pas.
        player.kill();
        ServerPlayer respawned = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "pd_r" + NAMES.incrementAndGet()));
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, player, true));
        helper.assertTrue(respawned.hasData(PlayerAttachments.MIST_ORIGIN)
                && respawned.getData(PlayerAttachments.MIST_ORIGIN).equals(origin), "point de la brume perdu à la mort");
        helper.assertTrue(WalletStore.get(server).wallet(id).balance() == 77, "bourse perdue à la mort");
        respawned.removeData(PlayerAttachments.MIST_ORIGIN);
        player.removeData(PlayerAttachments.MIST_ORIGIN);
        logout(player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- fuites

    /** 20 joueurs touchent à leurs données, aux limiteurs et aux quêtes, puis se déconnectent : tout est rendu. */
    @GameTest(template = "empty", batch = "playerdata_logout", timeoutTicks = 200)
    public static void twentyLogoutsLeaveNoTables(GameTestHelper helper) {
        ArcadiaDungeon.net().useSink((player, payload) -> {});
        MinecraftServer server = helper.getLevel().getServer();
        PlayerData data = PlayerData.get(server);
        Map<String, Integer> before = Diagnostics.sizes();
        int limiters = RateLimiter.totalEntries();
        List<ServerPlayer> players = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ServerPlayer player = player(helper);
            players.add(player);
            WalletStore.get(server).credit(player.getUUID(), 5);
            DialogueStore.get(server).visit(player.getUUID(), "arcadia_dungeon:merchant");
            ArcadiaDungeon.quests().onAction(player, new QuestAction(QuestAction.REQUEST, ""));
        }
        helper.assertTrue(players.stream().allMatch(p -> data.isLoaded(p.getUUID())), "données non chargées");
        helper.assertTrue(RateLimiter.totalEntries() >= limiters + 20, "limiteurs non remplis");
        players.forEach(PlayerDataGameTests::logout);
        data.awaitWrites();
        Map<String, Integer> after = Diagnostics.sizes();
        helper.assertTrue(players.stream().noneMatch(p -> data.isLoaded(p.getUUID())), "joueur gardé en mémoire");
        helper.assertTrue(RateLimiter.totalEntries() <= limiters, "limiteurs non vidés : " + limiters + " -> "
                + RateLimiter.totalEntries());
        for (String table : List.of("players.loaded", "players.pending_writes", "dialogue.sessions", "quest.pending",
                "economy.last_gain", "loot.last_run")) {
            helper.assertTrue(after.get(table) <= before.get(table), table + " non vidé : " + before.get(table)
                    + " -> " + after.get(table));
        }
        UUID first = players.get(0).getUUID();
        helper.assertTrue(WalletStore.get(server).wallet(first).balance() == 5, "bourse perdue à la déconnexion");
        data.release(first);
        helper.succeed();
    }

    /** 10 parties jouées jusqu'à la victoire : aucune table par partie ne garde de trace, ni après les départs. */
    @GameTest(template = "empty", batch = "playerdata_runs", timeoutTicks = 4000)
    public static void tenRunsLeaveNoTables(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ArcadiaDungeon.net().useSink((player, payload) -> {});
        Map<String, Integer> before = Diagnostics.sizes();
        List<ServerPlayer> players = new ArrayList<>();
        List<RunInstance> played = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ServerPlayer player = player(helper);
            helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
            helper.assertTrue(runs.create(player, DUNGEON, 42 + i).ok(), "création refusée");
            helper.assertTrue(runs.start(player).ok(), "lancement refusé");
            players.add(player);
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(players.stream().allMatch(runs::isInside),
                        "pas encore tous dans le donjon"))
                .thenExecute(() -> {
                    players.forEach(p -> played.add(runs.runOf(p.getUUID()).orElseThrow()));
                    helper.assertTrue(Diagnostics.sizes().get("loot.runs") >= before.get("loot.runs") + 10,
                            "parties non suivies par le butin");
                    players.forEach(p -> helper.assertTrue(runs.forceVictory(p.getUUID()), "victoire refusée"));
                })
                .thenWaitUntil(() -> helper.assertTrue(played.stream().noneMatch(runs.runs()::contains),
                        "parties pas encore retirées"))
                .thenExecute(() -> {
                    Map<String, Integer> after = Diagnostics.sizes();
                    for (String table : List.of("runs.active", "loot.runs", "chest_loot.runs", "chest_reveal.runs",
                            "markers.runs", "quest.downed_runs")) {
                        helper.assertTrue(after.get(table) <= before.get(table), table + " non vidé : "
                                + before.get(table) + " -> " + after.get(table));
                    }
                    players.forEach(PlayerDataGameTests::logout);
                    Map<String, Integer> gone = Diagnostics.sizes();
                    for (String table : List.of("economy.last_gain", "loot.last_run", "dialogue.sessions")) {
                        helper.assertTrue(gone.get(table) <= before.get(table), table + " non vidé après les départs : "
                                + before.get(table) + " -> " + gone.get(table));
                    }
                    PlayerData data = PlayerData.get(helper.getLevel().getServer());
                    helper.assertTrue(players.stream().noneMatch(p -> data.isLoaded(p.getUUID())),
                            "joueur gardé en mémoire après la partie");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- administration

    /** Joueur hors ligne : journal oublié et points donnés par l'administration, écrits puis libérés seuls. */
    @GameTest(template = "empty", batch = "playerdata_admin", timeoutTicks = 1200)
    public static void adminWorksOnOfflinePlayer(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        PlayerData data = PlayerData.get(server);
        UUID id = UUID.randomUUID();
        helper.assertFalse(ArcadiaDungeon.quests().log(server, id).empty(), "aucun tirage du jour");
        TalentStore.get(server).setBonus(id, GUARDIAN, 2);
        data.release(id);
        data.awaitWrites();
        helper.assertTrue(QuestStore.get(server).known().contains(id), "joueur absent de la liste récente");
        helper.assertFalse(data.isLoaded(id), "joueur hors ligne gardé en mémoire");

        ArcadiaDungeon.quests().resetLog(server, id);
        TalentStore.get(server).setBonus(id, GUARDIAN, 5);
        helper.assertTrue(data.isLoaded(id), "fichier du joueur hors ligne non lu");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(data.isLoaded(id), "joueur hors ligne pas encore libéré"))
                .thenExecute(() -> {
                    data.awaitWrites();
                    helper.assertTrue(TalentStore.get(server).bonus(id, GUARDIAN) == 5, "points perdus");
                    helper.assertTrue(QuestStore.get(server).find(id).isEmpty(), "journal non oublié");
                    data.release(id);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "pd_" + NAMES.incrementAndGet()));
        ArcadiaDungeon.runs().trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    /** Déconnexion comme sur un vrai serveur : tous les écouteurs du mod la reçoivent. */
    private static void logout(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    private static GearPiece piece() {
        return new GearPiece(0, "arcadia_dungeon:test_piece", "arcadia_dungeon.gear.focus_ring", GearSlot.values()[0],
                GUARDIAN, Rarity.values()[0], 5, List.of(new StatRoll(GearStat.DAMAGE, 5)), null, 0, false);
    }

    /** Ancien fichier global au format des SavedData ({@code data} + version). */
    private static void legacy(Path dataDir, String name, CompoundTag entries) {
        CompoundTag root = new CompoundTag();
        root.put("data", entries);
        root.putInt("DataVersion", 3955);
        write(dataDir.resolve(name + ".dat"), root);
    }

    private static void write(Path file, CompoundTag tag) {
        try {
            Files.createDirectories(file.getParent());
            NbtIo.writeCompressed(tag, file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
