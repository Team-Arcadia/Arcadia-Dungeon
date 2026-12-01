package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.admin.AdminService.Answer;
import com.arcadia.dungeon.admin.AdminStore;
import com.arcadia.dungeon.core.admin.WorldOverrides;
import com.arcadia.dungeon.core.dialogue.DialogueLine;
import com.arcadia.dungeon.core.dialogue.DialogueNode;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.quest.QuestConfig;
import com.arcadia.dungeon.quest.QuestService;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Menu d'administration des quêtes et dialogues : non-opérateur refusé sans rien recevoir, quête écrite appliquée tout
 * de suite et gardée dans la configuration du monde (relue au démarrage), quête du datapack remplacée, retirée puis
 * rendue, données fausses refusées sans rien changer, fréquence limitée, réglages et renouvellement forcé, journal
 * d'un joueur oublié, réplique réécrite, paquets bornés.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AdminGameTests {

    private static final String LEGEND = "arcadia_dungeon:legend_hunter";
    /** Quête permanente que les autres tests du lot ne touchent pas. */
    private static final String MASTERY = "arcadia_dungeon:skill_mastery";
    private static final String MERCHANT = "arcadia_dungeon:merchant";
    private static final int WAIT = AdminService.ACTION_INTERVAL + 1;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Set<UUID> OPERATORS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    private static String quest(int count) {
        return "{\"schema_version\":1,\"kind\":\"permanent\",\"title\":\"Épreuve de l'admin\","
                + "\"description\":\"Vaincre %s soldats\",\"objective\":{\"type\":\"kill\","
                + "\"target\":\"arcadia_dungeon:sanctum_soldier\",\"count\":" + count + "},"
                + "\"reward\":{\"coins\":15,\"items\":[{\"item\":\"minecraft:bread\",\"count\":2}]}}";
    }

    /** Sans permission : demande refusée, rien d'écrit, aucun état envoyé, ni le menu ouvert. */
    @GameTest(template = "empty", batch = "admin")
    public static void nonOperatorIsRefused(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer player = player(helper, false);
        String id = "arcadia_dungeon:admin_denied_" + NAMES.incrementAndGet();
        helper.assertTrue(admin.onAction(player, new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(3)))
                == Answer.DENIED, "non-opérateur accepté");
        // Limiteur d'abord : la demande suivante dans le même tick est limitée, sans réponse ni log.
        helper.assertTrue(admin.onAction(player, AdminAction.of(AdminAction.RENEW)) == Answer.LIMITED, "limiteur");
        admin.forget(player.getUUID());
        helper.assertTrue(admin.onAction(player, AdminAction.of(AdminAction.RENEW)) == Answer.DENIED, "renouvellement");
        admin.forget(player.getUUID());
        helper.assertTrue(admin.onAction(player, AdminAction.of(AdminAction.REQUEST)) == Answer.DENIED, "état");
        helper.assertTrue(!admin.open(player), "menu ouvert");
        helper.assertTrue(ArcadiaDungeon.quests().definition(id).isEmpty(), "quête écrite");
        helper.assertTrue(!admin.store().current().quests().containsKey(id), "réglage gardé");
        helper.assertTrue(SENT.getOrDefault(player.getUUID(), List.of()).stream()
                .noneMatch(payload -> payload instanceof AdminState), "état envoyé à un non-opérateur");
        helper.succeed();
    }

    /** Écrite par un opérateur : appliquée sans recharger, gardée dans le fichier du monde, relue, puis supprimée. */
    @GameTest(template = "empty", batch = "admin", timeoutTicks = 200)
    public static void validQuestIsAppliedAndSaved(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer op = player(helper, true);
        MinecraftServer server = op.server;
        String id = "arcadia_dungeon:admin_test_" + NAMES.incrementAndGet();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(admin.onAction(op, new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(4)))
                            == Answer.OK, "quête refusée");
                    helper.assertTrue(quests.definition(id).map(q -> q.objective().count() == 4).orElse(false),
                            "quête non appliquée");
                    helper.assertTrue(quests.definition(id).get().titleKey().equals("Épreuve de l'admin"), "titre");
                    AdminState state = last(op);
                    helper.assertTrue(state != null && state.answer() == AdminState.SAVED, "réponse");
                    helper.assertTrue(state.quests().stream().anyMatch(q -> q.id().equals(id)
                            && q.source() == AdminState.WORLD), "quête absente de l'état");
                    WorldOverrides saved = read(helper, server);
                    helper.assertTrue(saved.quests().containsKey(id), "quête absente du fichier");
                    // Relu au démarrage : toujours là.
                    admin.start(server);
                    helper.assertTrue(quests.definition(id).isPresent(), "quête perdue à la relecture");
                    // Donnée à un joueur par le dialogue, elle avance avec les vrais événements.
                    helper.assertTrue(quests.give(op, id), "quête du monde non donnée");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, new AdminAction(
                        AdminAction.SAVE_QUEST, id, "", 0, quest(9))) == Answer.OK, "modification refusée"))
                .thenExecute(() -> {
                    helper.assertTrue(quests.definition(id).map(q -> q.objective().count() == 9).orElse(false),
                            "modification non appliquée");
                    helper.assertTrue(read(helper, server).quests().get(id).objective().count() == 9,
                            "modification non gardée");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, AdminAction.on(
                        AdminAction.DELETE_QUEST, id)) == Answer.OK, "suppression refusée"))
                .thenExecute(() -> {
                    helper.assertTrue(quests.definition(id).isEmpty(), "quête encore là");
                    WorldOverrides saved = read(helper, server);
                    helper.assertTrue(!saved.quests().containsKey(id) && !saved.removed().contains(id),
                            "quête du monde gardée ou retirée");
                    ArcadiaDungeon.quests().resetLog(server, op.getUUID());
                })
                .thenSucceed();
    }

    /** Quête du datapack : remplacée (prioritaire), retirée pour ce monde, puis rendue telle quelle. */
    @GameTest(template = "empty", batch = "admin", timeoutTicks = 200)
    public static void datapackQuestIsOverriddenRemovedAndRestored(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer op = player(helper, true);
        int original = quests.definition(LEGEND).orElseThrow().objective().count();
        String edited = "{\"schema_version\":1,\"kind\":\"permanent\",\"title\":\"arcadia_dungeon.quest.legend_hunter"
                + ".title\",\"description\":\"arcadia_dungeon.quest.legend_hunter.description\",\"objective\":{"
                + "\"type\":\"loot\",\"rarity\":\"epic\",\"count\":" + (original + 2) + "},\"reward\":{\"coins\":5}}";
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(admin.onAction(op, new AdminAction(AdminAction.SAVE_QUEST, LEGEND, "", 0, edited))
                            == Answer.OK, "remplacement refusé");
                    helper.assertTrue(quests.definition(LEGEND).orElseThrow().objective().count() == original + 2,
                            "le datapack passe devant");
                    helper.assertTrue(last(op).quests().stream().anyMatch(q -> q.id().equals(LEGEND)
                            && q.source() == AdminState.OVERRIDDEN), "source");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, AdminAction.on(
                        AdminAction.DELETE_QUEST, LEGEND)) == Answer.OK, "retrait refusé"))
                .thenExecute(() -> {
                    helper.assertTrue(quests.definition(LEGEND).isEmpty(), "quête du datapack encore là");
                    helper.assertTrue(read(helper, op.server).removed().contains(LEGEND), "retrait non gardé");
                    helper.assertTrue(last(op).quests().stream().anyMatch(q -> q.id().equals(LEGEND)
                            && q.source() == AdminState.REMOVED), "retrait absent de l'état");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, AdminAction.on(
                        AdminAction.RESTORE_QUEST, LEGEND)) == Answer.OK, "restauration refusée"))
                .thenExecute(() -> {
                    helper.assertTrue(quests.definition(LEGEND).orElseThrow().objective().count() == original,
                            "datapack non rendu");
                    WorldOverrides saved = read(helper, op.server);
                    helper.assertTrue(!saved.quests().containsKey(LEGEND) && !saved.removed().contains(LEGEND),
                            "fichier non rendu");
                })
                .thenSucceed();
    }

    /** Données fausses : refusées avec leur raison, rien d'appliqué ni d'écrit (lot à part : les autres tests écrivent). */
    @GameTest(template = "empty", batch = "admin_invalid", timeoutTicks = 300)
    public static void invalidDataIsRefused(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        String id = "arcadia_dungeon:admin_bad_" + NAMES.incrementAndGet();
        List<AdminAction> bad = List.of(
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(4).replace("\"count\":4", "\"count\":\"abc\"")),
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(0)),
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(4).replace("minecraft:bread", "minecraft:nope")),
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(4).replace("arcadia_dungeon:sanctum_soldier",
                        "minecraft:stone")),
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(4).replace("\"reward\"", "\"extra\":1,\"reward\"")),
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, quest(4).replace("Épreuve de l'admin", "§cRouge")),
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, "{\"schema_version\":1,\"kind\":\"daily\","
                        + "\"title\":\"t\",\"description\":\"d\",\"objective\":{\"type\":\"dungeon\","
                        + "\"target\":\"arcadia_dungeon:nowhere\"},\"reward\":{\"coins\":1}}"),
                new AdminAction(AdminAction.SAVE_QUEST, "Pas un id", "", 0, quest(4)),
                new AdminAction(AdminAction.SAVE_QUEST, id, "", 0, "pas du json"),
                AdminAction.number(AdminAction.RESET_HOUR, 24),
                AdminAction.number(AdminAction.DAILY_COUNT, 9),
                AdminAction.on(AdminAction.DELETE_QUEST, "arcadia_dungeon:unknown_quest"),
                AdminAction.on(AdminAction.RESET_PLAYER, "pas-un-uuid"),
                new AdminAction(AdminAction.SET_LINE, MERCHANT, "no_such_node", 0, "Bonjour"),
                new AdminAction(AdminAction.SET_LINE, MERCHANT, firstNode(MERCHANT), 0, "§kcaché"),
                new AdminAction(99, "", "", 0, ""));
        String before = admin.store().current().write();
        int hour = QuestConfig.resetHour();
        var sequence = helper.startSequence();
        for (int i = 0; i < bad.size(); i++) {
            AdminAction action = bad.get(i);
            int index = i;
            sequence = sequence.thenExecuteAfter(WAIT, () -> {
                helper.assertTrue(admin.onAction(op, action) == Answer.INVALID, "accepté : n°" + index);
                AdminState state = last(op);
                helper.assertTrue(state != null && state.answer() == AdminState.REFUSED
                        && !state.message().isEmpty(), "refus sans raison : n°" + index);
            });
        }
        sequence.thenExecute(() -> {
            helper.assertTrue(ArcadiaDungeon.quests().definition(id).isEmpty(), "quête fausse appliquée");
            helper.assertTrue(admin.store().current().write().equals(before), "réglages changés");
            helper.assertTrue(QuestConfig.resetHour() == hour, "heure changée");
        }).thenSucceed();
    }

    /**
     * Fichier écrit à la main illisible : copié à côté avant toute réécriture ; quête refusée au démarrage : non
     * appliquée mais gardée dans le fichier (lot à part : on remplace le fichier du monde).
     */
    @GameTest(template = "empty", batch = "admin_broken", timeoutTicks = 100)
    public static void brokenFileAndRefusedQuestsAreKept(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        MinecraftServer server = helper.getLevel().getServer();
        java.nio.file.Path file = AdminStore.path(server);
        String bad = "arcadia_dungeon:admin_kept_" + NAMES.incrementAndGet();
        try {
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            String original = Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
            Files.createDirectories(file.getParent());
            try {
                String broken = "{ \"schema_version\": 1, \"quests\": { oups";
                Files.writeString(file, broken, StandardCharsets.UTF_8);
                List<String> problems = admin.start(server);
                helper.assertTrue(problems.stream().anyMatch(p -> p.contains("copie gardée")), "copie non signalée");
                helper.assertTrue(admin.resetHour(server, -1, "test").ok(), "écriture refusée");
                helper.assertTrue(copies(file).stream().anyMatch(copy -> broken.equals(text(copy))),
                        "fichier illisible perdu");
                // Quête lisible mais refusée par le serveur (donjon inconnu) : écartée, pas effacée.
                Files.writeString(file, "{\"schema_version\":1,\"quests\":{\"" + bad + "\":" + quest(4).replace(
                        "\"type\":\"kill\"", "\"type\":\"dungeon\"").replace("arcadia_dungeon:sanctum_soldier",
                        "arcadia_dungeon:nowhere") + "}}", StandardCharsets.UTF_8);
                helper.assertTrue(admin.start(server).stream().anyMatch(p -> p.startsWith(bad)), "refus non signalé");
                helper.assertTrue(ArcadiaDungeon.quests().definition(bad).isEmpty(), "quête refusée appliquée");
                helper.assertTrue(admin.store().current().setAside().contains(bad), "quête non gardée de côté");
                helper.assertTrue(admin.resetHour(server, -1, "test").ok(), "écriture refusée");
                helper.assertTrue(text(file).contains(bad), "quête refusée effacée du fichier");
            } finally {
                for (java.nio.file.Path copy : copies(file)) {
                    Files.deleteIfExists(copy);
                }
                if (original == null) {
                    Files.deleteIfExists(file);
                } else {
                    Files.writeString(file, original, StandardCharsets.UTF_8);
                }
                admin.start(server);
            }
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        helper.succeed();
    }

    private static List<java.nio.file.Path> copies(java.nio.file.Path file) throws java.io.IOException {
        try (var stream = Files.list(file.getParent())) {
            return stream.filter(path -> path.getFileName().toString().startsWith(AdminStore.FILE + ".illisible-"))
                    .toList();
        }
    }

    private static String text(java.nio.file.Path file) {
        try {
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Deux demandes dans le même tick : la seconde est limitée. */
    @GameTest(template = "empty", batch = "admin")
    public static void actionsAreRateLimited(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        helper.assertTrue(admin.onAction(op, AdminAction.of(AdminAction.REQUEST)) == Answer.OK, "première demande");
        helper.assertTrue(admin.onAction(op, AdminAction.of(AdminAction.REQUEST)) == Answer.LIMITED, "pas limitée");
        helper.assertTrue(last(op).answer() == AdminState.NONE, "une demande limitée ne renvoie rien");
        helper.succeed();
    }

    /** Heure de renouvellement prioritaire, renouvellement forcé (nouvelle génération), journal oublié. */
    @GameTest(template = "empty", batch = "admin", timeoutTicks = 200)
    public static void settingsRenewalAndPlayerReset(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer op = player(helper, true);
        ServerPlayer other = player(helper, false);
        int generation = admin.store().current().generation();
        int fileHour = QuestConfig.fileResetHour();
        int chosen = (fileHour + 5) % 24;
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(quests.give(other, QuestLog.DAILY), "contrats non acceptés");
                    helper.assertTrue(quests.give(other, MASTERY), "quête permanente");
                    helper.assertTrue(admin.onAction(op, AdminAction.number(AdminAction.RESET_HOUR, chosen))
                            == Answer.OK, "heure refusée");
                    helper.assertTrue(QuestConfig.resetHour() == chosen, "heure non appliquée");
                    helper.assertTrue(read(helper, op.server).resetHour() == chosen, "heure non gardée");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, AdminAction.number(
                        AdminAction.RESET_HOUR, -1)) == Answer.OK, "heure du fichier"))
                .thenExecute(() -> helper.assertTrue(QuestConfig.resetHour() == fileHour, "heure non rendue"))
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, AdminAction.of(AdminAction.RENEW))
                        == Answer.OK, "renouvellement refusé"))
                .thenExecute(() -> {
                    helper.assertTrue(admin.store().current().generation() == generation + 1, "génération");
                    QuestLog log = quests.log(other.server, other.getUUID());
                    helper.assertTrue(!log.accepted() && log.dailies().size() == QuestConfig.dailyCount(),
                            "contrats non renouvelés");
                    helper.assertTrue(log.dailies().stream().map(QuestLog.Entry::id).toList()
                            .equals(quests.draw(quests.today(), other.getUUID())), "tirage non reproductible");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, AdminAction.on(
                        AdminAction.VIEW_PLAYER, other.getStringUUID())) == Answer.OK, "vue refusée"))
                .thenExecute(() -> {
                    AdminState.PlayerView view = last(op).player();
                    helper.assertTrue(view.id().equals(other.getStringUUID()) && view.quests().stream()
                            .anyMatch(q -> q.quest().equals(MASTERY)), "journal non montré");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, AdminAction.on(
                        AdminAction.RESET_PLAYER, other.getStringUUID())) == Answer.OK, "réinitialisation refusée"))
                .thenExecute(() -> helper.assertTrue(quests.log(other.server, other.getUUID()).entry(MASTERY).isEmpty(),
                        "journal non oublié"))
                .thenSucceed();
    }

    /** Réplique réécrite : dialogue servi avec le nouveau texte, gardée, puis rendue. */
    @GameTest(template = "empty", batch = "admin", timeoutTicks = 200)
    public static void dialogueLineIsRewritten(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        String node = firstNode(MERCHANT);
        String key = tree().node(node).lines().get(0).text();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(admin.onAction(op, new AdminAction(AdminAction.SET_LINE, MERCHANT, node, 0,
                            "Bienvenue, voyageur !")) == Answer.OK, "réplique refusée");
                    DialogueLine line = tree().node(node).lines().get(0);
                    helper.assertTrue(line.text().equals(AdminStore.EDITED_LINE)
                            && line.fallback().equals("Bienvenue, voyageur !"), "réplique non appliquée");
                    helper.assertTrue(read(helper, op.server).lines().containsValue("Bienvenue, voyageur !"),
                            "réplique non gardée");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, new AdminAction(
                        AdminAction.VIEW_DIALOGUE, MERCHANT, node, 0, "")) == Answer.OK, "vue refusée"))
                .thenExecute(() -> {
                    AdminState.DialogueView view = last(op).dialogue();
                    helper.assertTrue(view.tree().equals(MERCHANT) && view.node().equals(node)
                            && view.lines().get(0).key().equals(key)
                            && view.lines().get(0).override().equals("Bienvenue, voyageur !"), "vue du dialogue");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onAction(op, new AdminAction(
                        AdminAction.SET_LINE, MERCHANT, node, 0, "")) == Answer.OK, "restauration refusée"))
                .thenExecute(() -> helper.assertTrue(tree().node(node).lines().get(0).text().equals(key),
                        "réplique non rendue"))
                .thenSucceed();
    }

    /** L'état passe par le codec, et une liste trop longue est refusée au décodage. */
    @GameTest(template = "empty", batch = "admin")
    public static void adminPacketsAreBounded(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        admin.onAction(op, AdminAction.of(AdminAction.REQUEST));
        AdminState state = last(op);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        AdminState.CODEC.encode(buf, state);
        AdminState decoded = AdminState.CODEC.decode(buf);
        helper.assertTrue(decoded.equals(state), "aller-retour du codec");
        FriendlyByteBuf forged = new FriendlyByteBuf(Unpooled.buffer());
        forged.writeByte(0);
        forged.writeUtf("");
        forged.writeByte(6);
        forged.writeBoolean(false);
        forged.writeByte(3);
        forged.writeBoolean(false);
        forged.writeVarInt(0);
        forged.writeVarLong(10);
        forged.writeVarInt(AdminState.MAX_QUESTS + 1);
        boolean refused = false;
        try {
            AdminState.CODEC.decode(forged);
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "liste trop longue acceptée");
        FriendlyByteBuf action = new FriendlyByteBuf(Unpooled.buffer());
        action.writeVarInt(AdminAction.SAVE_QUEST);
        action.writeUtf("a:b");
        action.writeUtf("");
        action.writeVarInt(0);
        action.writeUtf("x".repeat(AdminAction.MAX_VALUE + 1), AdminAction.MAX_VALUE + 1);
        refused = false;
        try {
            AdminAction.CODEC.decode(action);
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "demande trop longue acceptée");
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static ServerPlayer player(GameTestHelper helper, boolean operator) {
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        ArcadiaDungeon.admin().mayAdmin(player -> OPERATORS.contains(player.getUUID())
                || player.hasPermissions(AdminService.PERMISSION));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_a" + NAMES.incrementAndGet()));
        ArcadiaDungeon.runs().trackPlayer(player);
        if (operator) {
            OPERATORS.add(player.getUUID());
        }
        return player;
    }

    private static AdminState last(ServerPlayer player) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (sent.get(i) instanceof AdminState state) {
                return state;
            }
        }
        return null;
    }

    private static WorldOverrides read(GameTestHelper helper, MinecraftServer server) {
        try {
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            WorldOverrides.Loaded loaded = WorldOverrides.parse(Files.readString(AdminStore.path(server),
                    StandardCharsets.UTF_8));
            helper.assertTrue(loaded.problems().isEmpty(), "fichier : " + loaded.problems());
            return loaded.overrides();
        } catch (java.io.IOException e) {
            throw new AssertionError("fichier du monde illisible : " + e.getMessage(), e);
        }
    }

    private static DialogueTree tree() {
        return ArcadiaDungeon.dialogues().trees().get(MERCHANT).orElseThrow();
    }

    private static String firstNode(String tree) {
        DialogueTree found = ArcadiaDungeon.dialogues().trees().base(tree).orElseThrow();
        for (String id : new TreeSet<>(found.nodes().keySet())) {
            DialogueNode node = found.nodes().get(id);
            if (!node.lines().isEmpty()) {
                return id;
            }
        }
        throw new AssertionError("aucun nœud à répliques");
    }
}
