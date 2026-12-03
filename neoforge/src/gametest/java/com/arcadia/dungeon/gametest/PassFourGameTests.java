package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.ArchiveService;
import com.arcadia.dungeon.archive.ArchiveSetup;
import com.arcadia.dungeon.archive.ChangeLog;
import com.arcadia.dungeon.archive.DatapackExport;
import com.arcadia.dungeon.archive.DatapackImport;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.archive.HistoryEntry;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelTemplates;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.model.CustomModels;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.net.CommandReplies;
import com.arcadia.dungeon.net.CommandResult;
import com.arcadia.dungeon.net.GuardNotice;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.sanctuary.NpcLooks;
import com.arcadia.dungeon.server.CommandTreeSync;
import com.arcadia.dungeon.server.ServerSettings;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Passe 4 de l'Atelier, côté serveur : allures de personnages dans l'historique et l'export, arbre de commandes
 * renvoyé, réponse bornée aux messages ignorés, résultats de commande structurés, détachement d'un modèle.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class PassFourGameTests {

    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final AtomicInteger NAMES = new AtomicInteger();

    private PassFourGameTests() {}

    /** (a) Une allure réglée entre dans l'historique (auteur, annulable), s'exporte, se réimporte, se restaure. */
    @GameTest(template = "empty", batch = "models_v4_npc_archive", timeoutTicks = 200)
    public static void npcLooksAreExportedAndUndoable(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = ModelSetup.service();
        ArchiveService archive = ArchiveSetup.service();
        String id = "gt_v4_allure";
        String role = NpcRole.MERCHANT.id();
        NpcLooks.restore(role, "test");
        try {
            publish(helper, server, service, id);
            helper.assertTrue(NpcLooks.save(role, look(id), "gt_auteur").isEmpty(), "allure refusée");
            HistoryEntry saved = latest(archive, ChangeLog.NPC, role);
            helper.assertTrue(saved != null && saved.author().equals("gt_auteur") && saved.undoable()
                    && saved.before().isEmpty() && saved.after().contains(id), "historique : " + saved);

            DatapackExport.Plan plan = DatapackExport.collect(server, "gt_v4", "arcadia_dungeon",
                    DatapackExport.Category.MODELS, "test");
            String path = "data/arcadia_dungeon/" + NpcLooks.FOLDER + "/" + role + ".json";
            helper.assertTrue(plan.files().containsKey(path), "allure absente de l'export : " + plan.files().keySet());
            Map<String, String> files = new HashMap<>();
            plan.files().forEach((name, bytes) -> {
                if (name.contains("/" + NpcLooks.FOLDER + "/") || name.contains("/" + id + ".")) {
                    files.put(name, name.endsWith(".png") ? Base64.getEncoder().encodeToString(bytes)
                            : new String(bytes, StandardCharsets.UTF_8));
                }
            });

            // Annulation : le personnage retrouve son allure d'origine ; l'annulation est elle-même gardée.
            helper.assertTrue(archive.undo(server, "gt_annule", saved.id()) == null, "annulation refusée");
            helper.assertTrue(!NpcLooks.overridden(NpcRole.MERCHANT), "allure encore là après annulation");
            HistoryEntry undo = latest(archive, ChangeLog.NPC, role);
            helper.assertTrue(undo.undoOf() == saved.id() && undo.author().equals("gt_annule"), "annulation : " + undo);

            // Import du pack : l'allure revient, avec son modèle.
            DatapackImport.Result result = DatapackImport.apply(server, files, "gt_import");
            helper.assertTrue(result.refused() == 0, "import : " + result.summary());
            helper.assertTrue(NpcLooks.get(NpcRole.MERCHANT).model().equals(id), "allure pas réimportée");

            // Restauration d'une version : annuler l'annulation remet l'allure d'avant.
            NpcLooks.restore(role, "test");
            helper.assertTrue(archive.undo(server, "gt_restaure", latest(archive, ChangeLog.NPC, role).id()) == null,
                    "restauration refusée");
            helper.assertTrue(NpcLooks.get(NpcRole.MERCHANT).model().equals(id), "version pas restaurée");
        } finally {
            NpcLooks.restore(role, "test");
            service.reset(server, "test", id);
            DeferredFiles.flush();
        }
        helper.succeed();
    }

    /** (c) L'arbre de commandes repart quand l'option de débogage ou une permission change, et seulement alors. */
    @GameTest(template = "empty", batch = "models_v4_tree", timeoutTicks = 100)
    public static void commandTreeIsResentWhenRightsChange(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = fake(helper);
        ServerSettings.testDebugCommands(false);
        try {
            int before = CommandTreeSync.sent();
            helper.assertFalse(CommandTreeSync.check(server, player), "arbre renvoyé à la première vue");
            helper.assertFalse(CommandTreeSync.check(server, player), "arbre renvoyé sans changement");
            ServerSettings.testDebugCommands(true);
            helper.assertTrue(CommandTreeSync.check(server, player), "option changée : arbre pas renvoyé");
            helper.assertFalse(CommandTreeSync.check(server, player), "arbre renvoyé deux fois");
            op(player);
            helper.assertTrue(CommandTreeSync.check(server, player), "permission donnée : arbre pas renvoyé");
            deop(player);
            helper.assertTrue(CommandTreeSync.check(server, player), "permission retirée : arbre pas renvoyé");
            ServerSettings.testDebugCommands(false);
            helper.assertTrue(CommandTreeSync.check(server, player), "option éteinte : arbre pas renvoyé");
            helper.assertTrue(CommandTreeSync.sent() - before == 4, "envois : " + (CommandTreeSync.sent() - before));
        } finally {
            deop(player);
            ServerSettings.testDebugCommands(false);
        }
        helper.succeed();
    }

    /** (d) Un message ignoré reçoit une réponse bornée, et une seule par fenêtre même sous un flot de messages. */
    @GameTest(template = "empty", batch = "models_v4_guard", timeoutTicks = 100)
    public static void ignoredPacketsGetOneBoundedNotice(GameTestHelper helper) {
        ServerPlayer player = fake(helper);
        PacketGuard.forgetNotices(player.getUUID());
        PacketGuard guard = new PacketGuard("gt_garde_au_nom_bien_trop_long_pour_le_paquet", 100);
        int before = PacketGuard.notices();
        helper.assertTrue(guard.check(player, null) == PacketGuard.Verdict.PASS, "premier message refusé");
        helper.assertTrue(PacketGuard.notices() == before, "réponse à un message accepté");
        helper.assertTrue(guard.check(player, null) == PacketGuard.Verdict.LIMITED, "second message accepté");
        GuardNotice notice = PacketGuard.lastNotice();
        helper.assertTrue(PacketGuard.notices() == before + 1 && notice != null && notice.code().equals("too_soon")
                && notice.channel().length() == GuardNotice.MAX_CHANNEL, "réponse : " + notice);
        for (int i = 0; i < 200; i++) {
            guard.check(player, null);
            guard.check(player, p -> false);
            guard.notice(player, GuardNotice.TOO_BIG);
        }
        helper.assertTrue(PacketGuard.notices() == before + 1, "réponses sous un flot : "
                + (PacketGuard.notices() - before));
        // Aller-retour du paquet, raison hors bornes ramenée à « invalide ».
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        GuardNotice.CODEC.encode(buf, new GuardNotice("models", (byte) 99));
        GuardNotice read = GuardNotice.CODEC.decode(buf);
        helper.assertTrue(read.code().equals("invalid") && buf.writerIndex() < 16, "paquet : " + read);
        // Fenêtre passée : une nouvelle réponse est permise.
        helper.runAfterDelay(PacketGuard.NOTICE_GAP + 2, () -> {
            guard.notice(player, GuardNotice.TOO_BIG);
            helper.assertTrue(PacketGuard.notices() == before + 2
                    && PacketGuard.lastNotice().code().equals("too_big"), "réponse après la fenêtre");
            // Garde silencieuse : jamais de réponse.
            PacketGuard quiet = new PacketGuard("gt_muette", 100).quiet();
            quiet.check(player, null);
            helper.runAfterDelay(PacketGuard.NOTICE_GAP + 2, () -> {
                quiet.check(player, null);
                helper.assertTrue(PacketGuard.notices() == before + 2, "garde silencieuse bavarde");
                helper.succeed();
            });
        });
    }

    /** (e) Un refus de commande part en code et arguments, borné ; aucun texte français côté serveur. */
    @GameTest(template = "empty", batch = "models_v4_codes", timeoutTicks = 100)
    public static void commandRefusalsAreStructured(GameTestHelper helper) {
        ServerPlayer player = fake(helper);
        op(player);
        try {
            CommandReplies.forgetLast();
            helper.assertTrue(run(player, "model spawn gt_v4_inconnu") == 0, "mannequin d'un modèle inconnu posé");
            CommandResult refusal = CommandReplies.last();
            helper.assertTrue(refusal != null && !refusal.ok()
                    && refusal.code().equals("arcadia_dungeon.model.spawn.unknown_model")
                    && refusal.args().get(0).equals("gt_v4_inconnu"), "refus : " + refusal);
            helper.assertTrue(run(player, "model spawn sanctum_soldier - meuble") == 0, "type inconnu accepté");
            helper.assertTrue(CommandReplies.last().code().equals("arcadia_dungeon.model.spawn.bad_kind"),
                    "refus de type : " + CommandReplies.last());
            run(player, "model detach gt_v4_inconnu");
            helper.assertTrue(CommandReplies.last().code().equals("arcadia_dungeon.model.detach.none")
                    && !CommandReplies.last().ok(), "refus de détachement : " + CommandReplies.last());
            run(player, "model playat idle");
            helper.assertTrue(CommandReplies.last().code().equals("arcadia_dungeon.model.playat.none"),
                    "refus de playat : " + CommandReplies.last());
            run(player, "model despawn");
            helper.assertTrue(CommandReplies.last().ok()
                    && CommandReplies.last().code().equals("arcadia_dungeon.model.despawn.done"),
                    "succès : " + CommandReplies.last());
            // Bornes du paquet : 8 arguments de 96 caractères au plus, aller-retour exact.
            List<String> many = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                many.add("x".repeat(300));
            }
            CommandResult big = new CommandResult(false, "k".repeat(500), many);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            CommandResult.CODEC.encode(buf, big);
            helper.assertTrue(buf.writerIndex() <= 1 + 2 + CommandResult.MAX_CODE + 1
                    + CommandResult.MAX_ARGS * (2 + CommandResult.MAX_ARG), "paquet de " + buf.writerIndex() + " o");
            CommandResult read = CommandResult.CODEC.decode(buf);
            helper.assertTrue(read.equals(big) && read.args().size() == CommandResult.MAX_ARGS
                    && read.code().length() == CommandResult.MAX_CODE, "aller-retour : " + read);
        } finally {
            deop(player);
        }
        helper.succeed();
    }

    /** (f) Détacher un modèle partout : confirmation exigée, permission, porteurs rendus, annulable un par un. */
    @GameTest(template = "empty", batch = "models_v4_detach", timeoutTicks = 200)
    public static void detachEverywhereThenRestore(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = ModelSetup.service();
        ArchiveService archive = ArchiveSetup.service();
        String id = "gt_v4_detache";
        String role = NpcRole.CLASS_MASTER.id();
        ServerPlayer staff = fake(helper);
        ServerPlayer stranger = fake(helper);
        NpcLooks.restore(role, "test");
        try {
            publish(helper, server, service, id);
            helper.assertTrue(NpcLooks.save(role, look(id), "test").isEmpty(), "allure refusée");
            JsonObject enemy = EnemyWriter.json(ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow());
            enemy.addProperty("model", id);
            helper.assertTrue(ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy.toString(), "test").ok(),
                    "ennemi refusé");
            helper.assertTrue(CustomModels.users(id).size() == 2, "porteurs : " + CustomModels.users(id));

            helper.assertTrue(run(stranger, "model detach " + id + " confirm") == -1, "détaché sans permission");
            op(staff);
            // Suppression refusée tant qu'il est porté, avec le code structuré.
            helper.assertTrue(run(staff, "model reset " + id) == 0
                    && CommandReplies.last().code().equals("arcadia_dungeon.model.in_use"), "modèle porté supprimé");
            // Sans confirmation : rien ne change, la commande dit qui le porte.
            helper.assertTrue(run(staff, "model detach " + id) == 2 && CustomModels.users(id).size() == 2,
                    "détaché sans confirmation");
            helper.assertTrue(CommandReplies.last().code().equals("arcadia_dungeon.model.detach.confirm"),
                    "demande de confirmation : " + CommandReplies.last());
            helper.assertTrue(run(staff, "model detach " + id + " confirm") == 2, "détachement refusé");
            helper.assertTrue(CustomModels.users(id).isEmpty(), "encore porté : " + CustomModels.users(id));
            HistoryEntry note = latest(archive, ChangeLog.MODEL, id);
            helper.assertTrue(note != null && note.action().equals("detach")
                    && note.author().equals(staff.getGameProfile().getName()), "journal : " + note);

            // Restauration par l'historique : chaque porteur retrouve le modèle.
            HistoryEntry npc = latest(archive, ChangeLog.NPC, role);
            HistoryEntry foe = latest(archive, ChangeLog.ENEMY, SOLDIER);
            helper.assertTrue(npc.undoable() && foe.undoable(), "détachement non annulable");
            helper.assertTrue(archive.undo(server, "gt_annule", npc.id()) == null, "annulation du personnage");
            helper.assertTrue(archive.undo(server, "gt_annule", foe.id()) == null, "annulation de l'ennemi");
            helper.assertTrue(CustomModels.users(id).size() == 2, "pas restauré : " + CustomModels.users(id));
        } finally {
            deop(staff);
            NpcLooks.restore(role, "test");
            ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.ENEMY, SOLDIER, "test");
            service.reset(server, "test", id);
            DeferredFiles.flush();
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- aides

    private static void publish(GameTestHelper helper, MinecraftServer server, ModelService service, String id) {
        ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.HUMANOID, 64, 64);
        String problem = service.publish(server, "test", id, ModelJson.bytes(model),
                CustomModelGameTests.png(ModelTemplates.fill(model), 64, 64));
        helper.assertTrue(problem.isEmpty(), "publication : " + problem);
    }

    private static String look(String model) {
        JsonObject json = new JsonObject();
        json.addProperty("schema_version", 1);
        json.addProperty("model", model);
        return json.toString();
    }

    private static HistoryEntry latest(ArchiveService archive, String kind, String target) {
        List<HistoryEntry> all = archive.history().all();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).kind().equals(kind) && all.get(i).target().equals(target)) {
                return all.get(i);
            }
        }
        return null;
    }

    private static ServerPlayer fake(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_v4_" + NAMES.incrementAndGet()));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static int run(ServerPlayer player, String line) {
        try {
            return player.server.getCommands().getDispatcher().execute(ArcadiaDungeon.MOD_ID + " " + line,
                    player.createCommandSourceStack());
        } catch (CommandSyntaxException e) {
            return -1;
        }
    }

    private static void op(ServerPlayer player) {
        player.server.getPlayerList().getOps().add(
                new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(), 4, false));
    }

    private static void deop(ServerPlayer player) {
        player.server.getPlayerList().getOps().remove(player.getGameProfile());
    }
}
