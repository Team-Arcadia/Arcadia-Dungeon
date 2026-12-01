package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.archive.ArchiveSetup;
import com.arcadia.dungeon.archive.ChangeLog;
import com.arcadia.dungeon.archive.DatapackImport;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.archive.HistoryLog;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ArchiveAction;
import com.arcadia.dungeon.net.CheatAction;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.arcadia.dungeon.net.LootAdminAction;
import com.arcadia.dungeon.net.LootAdminState;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.net.StatePart;
import com.arcadia.dungeon.net.Wire;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Budget réseau et disque du serveur public : un non-opérateur qui inonde les écrans d'administration ne coûte presque
 * rien (aucune réponse, un avertissement au plus par minute), aucun paquet d'état ne dépasse 64 Kio même avec des tables
 * pleines, un import n'écrit qu'une fois chaque surcouche et garde une seule entrée d'historique, les écritures
 * différées sont vidées à l'arrêt. Espace {@code -Pgametests=configurator}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_configurator")
@PrefixGameTestTemplate(false)
public final class NetBudgetGameTests {

    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final int SAFE = 64 * 1024;

    private NetBudgetGameTests() {}

    /** 6 000 paquets d'un non-opérateur : rien d'envoyé, rien d'écrit, quelques avertissements au plus, peu de temps. */
    @GameTest(template = "empty", batch = "net_budget")
    public static void nonOperatorSpamIsCheap(GameTestHelper helper) {
        List<CustomPacketPayload> sent = new CopyOnWriteArrayList<>();
        ArcadiaDungeon.net().useSink((player, payload) -> sent.add(payload));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "nb_" + NAMES.incrementAndGet()));
        AdminService admin = ArcadiaDungeon.admin();
        String big = "x".repeat(AdminAction.MAX_JSON);
        int warnings = PacketGuard.warnings();
        long start = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            admin.onAction(player, new AdminAction(AdminAction.SAVE_QUEST, "a:b" + i, "", 0, big));
            admin.onCheat(player, CheatAction.of(CheatAction.COINS_SET, player.getUUID().toString(), 5));
            ArcadiaDungeon.content().onAction(player, new ContentAction(ContentAction.SAVE_ENEMY, "a:b", big));
            ArcadiaDungeon.lootAdmin().onAction(player, LootAdminAction.of(LootAdminAction.REQUEST));
            ArchiveSetup.service().onAction(player, ArchiveAction.of(ArchiveAction.STATE));
            ArchiveSetup.service().onAction(player, ArchiveAction.of(ArchiveAction.IMPORT));
        }
        long micros = (System.nanoTime() - start) / 1000;
        helper.assertTrue(sent.isEmpty(), "réponse envoyée à un non-opérateur : " + sent.size());
        int written = PacketGuard.warnings() - warnings;
        helper.assertTrue(written <= 4, "avertissements par paquet : " + written);
        helper.assertTrue(micros < 200_000, "6 000 paquets refusés en " + micros + " µs");
        // Refus étalés sur une minute : un seul avertissement agrégé, puis un à la minute suivante.
        PacketGuard guard = new PacketGuard("gt_budget", 1);
        int before = PacketGuard.warnings();
        for (int tick = 0; tick < PacketGuard.WINDOW; tick += 4) {
            guard.denied(player, tick);
        }
        helper.assertTrue(PacketGuard.warnings() - before == 1, "un avertissement par minute");
        guard.denied(player, PacketGuard.WINDOW + 10);
        helper.assertTrue(PacketGuard.warnings() - before == 2, "minute suivante");
        admin.forget(player.getUUID());
        ArcadiaDungeon.lootAdmin().forget(player.getUUID());
        ArchiveSetup.service().forget(player.getUUID());
        helper.succeed();
    }

    /** Tables pleines, texte sur 3 octets : chaque morceau d'état reste sous 64 Kio et l'état se recolle à l'identique. */
    @GameTest(template = "empty", batch = "net_budget")
    public static void statePacketsStayBounded(GameTestHelper helper) {
        String wide = "é€".repeat(3000);
        List<LootAdminState.TableRef> tables = new ArrayList<>();
        List<ContentState.Entry> entries = new ArrayList<>();
        List<AdminState.Quest> quests = new ArrayList<>();
        for (int i = 0; i < Wire.MAX_LIST; i++) {
            tables.add(new LootAdminState.TableRef("gt:table_" + i, LootAdminState.WORLD,
                    wide.substring(0, ChestTableJson.MAX_JSON)));
            entries.add(new ContentState.Entry("gt:entry_" + i, ContentState.DATAPACK,
                    wide.substring(0, ContentAction.MAX_JSON)));
        }
        for (int i = 0; i < AdminState.MAX_QUESTS; i++) {
            quests.add(new AdminState.Quest("gt:quest_" + i, AdminState.WORLD, wide.substring(0, AdminAction.MAX_JSON)));
        }
        LootAdminState loot = new LootAdminState(LootAdminState.NONE, "", tables, List.of(), List.of(), null);
        ContentState content = new ContentState(AdminState.NONE, "", entries, entries, List.of(), List.of(), 0);
        AdminState admin = new AdminState(AdminState.NONE, "", new AdminState.Settings(6, false, 3, false, 0, 0),
                quests, List.of(), AdminState.PlayerView.EMPTY, AdminState.DialogueView.EMPTY,
                AdminState.CheatView.EMPTY);
        for (CustomPacketPayload state : List.<CustomPacketPayload>of(loot, content, admin)) {
            List<StatePart> parts = StatePart.split(state);
            helper.assertTrue(parts.size() > 1, "état plein non découpé");
            byte[][] data = new byte[parts.size()][];
            for (int i = 0; i < parts.size(); i++) {
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                StatePart.CODEC.encode(buf, parts.get(i));
                helper.assertTrue(buf.readableBytes() < SAFE, "paquet de " + buf.readableBytes() + " octets");
                StatePart back = StatePart.CODEC.decode(buf);
                data[i] = back.data();
                buf.release();
            }
            helper.assertTrue(StatePart.decode(parts.get(0).kind(), data).equals(state), "état recollé différent");
        }
        helper.succeed();
    }

    /** Import de 40 tables : une seule écriture de la surcouche de butin et une seule entrée d'historique. */
    @GameTest(template = "empty", batch = "net_budget")
    public static void importIsGrouped(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        HistoryLog log = ArchiveSetup.service().history();
        helper.assertTrue(log != null, "historique absent");
        DeferredFiles.flush();
        int writes = DeferredFiles.writes();
        int entries = log.size();
        Map<String, String> files = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>();
        String tag = "gt_grouped_" + NAMES.incrementAndGet();
        for (int i = 0; i < 40; i++) {
            String id = ArcadiaDungeon.MOD_ID + ":" + tag + "_" + i;
            ids.add(id);
            files.put("data/" + ArcadiaDungeon.MOD_ID + "/dungeon_chest_loot/" + tag + "_" + i + ".json",
                    ChestTableJson.compact(ChestTable.legacy(id)));
        }
        try {
            DatapackImport.Result result = DatapackImport.apply(server, files, "gt_grouped", tag);
            helper.assertTrue(result.applied() == 40 && result.refused() == 0, "import : " + result.summary());
            helper.assertTrue(DeferredFiles.writes() == writes, "écrit pendant le lot");
            DeferredFiles.flush();
            helper.assertTrue(DeferredFiles.writes() - writes == 1, "écritures : " + (DeferredFiles.writes() - writes));
            helper.assertTrue(log.size() - entries == 1, "entrées d'historique : " + (log.size() - entries));
            helper.assertTrue(log.all().get(log.size() - 1).kind().equals(ChangeLog.IMPORT), "entrée groupée");
            for (String id : ids) {
                helper.assertTrue(ArcadiaDungeon.lootAdmin().tables().registry().get(id).isPresent(), "absente : " + id);
            }
        } finally {
            for (String id : ids) {
                ArcadiaDungeon.lootAdmin().setTable(server, id, null, false, "gt_grouped");
            }
            DeferredFiles.flush();
        }
        helper.succeed();
    }

    /** Écriture différée : rien sur disque tout de suite (thread serveur libre), tout écrit à l'arrêt du service. */
    @GameTest(template = "empty", batch = "net_budget_stop")
    public static void deferredWritesAreFlushedOnStop(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Path file = server.getWorldPath(LevelResource.ROOT).resolve("arcadia_dungeon_gt")
                .resolve("deferred_" + NAMES.incrementAndGet() + ".json");
        try {
            DeferredFiles.write(file, () -> "{\"ok\":true}");
            helper.assertTrue(!Files.exists(file), "écrit sur le thread serveur");
            helper.assertTrue(DeferredFiles.pending(), "rien en attente");
            ArchiveSetup.service().stop();
            ArchiveSetup.service().start(server);
            helper.assertTrue(Files.isRegularFile(file), "non vidé à l'arrêt");
            helper.assertTrue(Files.readString(file, StandardCharsets.UTF_8).equals("{\"ok\":true}"), "contenu");
            helper.assertTrue(!Files.exists(file.resolveSibling(file.getFileName() + ".tmp")), "temporaire laissé");
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        helper.succeed();
    }
}
