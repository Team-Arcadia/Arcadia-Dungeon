package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.admin.AdminService.Answer;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.CheatAction;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.talent.TalentStore;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Onglet Triche du menu d'administration : non-opérateur refusé sans rien changer, chaque triche appliquée (niveau,
 * expérience, rouages, points de talent et arbre, pièce d'une rareté choisie, quêtes, soin, classe), joueur visé
 * autre que soi, valeurs hors bornes et joueur absent refusés, fréquence limitée, paquets bornés.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CheatGameTests {

    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String COAT = "arcadia_dungeon:copper_coat";
    private static final int WAIT = AdminService.ACTION_INTERVAL + 1;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Set<UUID> OPERATORS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    private static CheatAction on(int kind, String classId, String arg, int amount) {
        return new CheatAction(kind, "", classId, arg, amount);
    }

    /** Sans permission : refusé, rien de changé, aucun état reçu. */
    @GameTest(template = "empty", batch = "cheat")
    public static void nonOperatorIsRefused(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer player = player(helper, false);
        UUID id = player.getUUID();
        helper.assertTrue(admin.onCheat(player, on(CheatAction.LEVEL_SET, MAGE, "", 15)) == Answer.DENIED, "niveau");
        admin.forget(id);
        helper.assertTrue(admin.onCheat(player, on(CheatAction.COINS_SET, "", "", 999)) == Answer.DENIED, "rouages");
        admin.forget(id);
        helper.assertTrue(admin.onCheat(player, on(CheatAction.GEAR, MAGE, COAT, 4)) == Answer.DENIED, "pièce");
        helper.assertTrue(ProfileStore.get(helper.getLevel().getServer()).get(id).level(MAGE) == 1, "niveau changé");
        helper.assertTrue(WalletStore.get(helper.getLevel().getServer()).wallet(id).balance() == 0, "rouages changés");
        helper.assertTrue(GearStore.get(helper.getLevel().getServer()).bag(id).size() == 0, "pièce donnée");
        helper.assertTrue(last(player) == null, "état envoyé à un non-opérateur");
        helper.succeed();
    }

    /** Classe, niveau, expérience, rouages : appliqués, état renvoyé avec la réponse « appliqué ». */
    @GameTest(template = "empty", batch = "cheat", timeoutTicks = 200)
    public static void progressionAndCoinsApply(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        UUID id = op.getUUID();
        var server = helper.getLevel().getServer();
        helper.startSequence()
                .thenExecute(() -> helper.assertTrue(admin.onCheat(op, on(CheatAction.CLASS, MAGE, "", 0)) == Answer.OK,
                        "classe"))
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(ProfileStore.get(server).get(id).selected().orElse("").equals(MAGE), "active");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.LEVEL_SET, "", "", 12)) == Answer.OK, "niveau");
                })
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(ProfileStore.get(server).get(id).level(MAGE) == 12, "niveau fixé");
                    helper.assertTrue(last(op).answer() == AdminState.APPLIED, "réponse");
                    helper.assertTrue(last(op).cheat().level() == 12, "état du joueur visé");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.XP_ADD, GUARDIAN, "", Levels.threshold(3)))
                            == Answer.OK, "xp");
                })
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(ProfileStore.get(server).get(id).level(GUARDIAN) == 3, "xp d'une autre classe");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.COINS_ADD, "", "", 300)) == Answer.OK, "ajout");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onCheat(op, on(CheatAction.COINS_TAKE, "", "",
                        120)) == Answer.OK, "retrait"))
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(WalletStore.get(server).wallet(id).balance() == 180, "solde");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.COINS_TAKE, "", "", 1000)) == Answer.OK, "trop");
                })
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(WalletStore.get(server).wallet(id).balance() == 0, "jamais négatif");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.COINS_SET, "", "", 777)) == Answer.OK, "fixer");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(WalletStore.get(server).wallet(id).balance() == 777,
                        "solde fixé"))
                .thenSucceed();
    }

    /** Points de talent ajoutés puis arbre réinitialisé ; pièce d'une rareté choisie dans le sac. */
    @GameTest(template = "empty", batch = "cheat", timeoutTicks = 200)
    public static void talentsAndGearApply(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        UUID id = op.getUUID();
        var server = helper.getLevel().getServer();
        helper.startSequence()
                .thenExecute(() -> helper.assertTrue(admin.onCheat(op, on(CheatAction.TALENT_POINTS, MAGE, "", 7))
                        == Answer.OK, "points"))
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(TalentStore.get(server).bonus(id, MAGE) == 7, "points donnés");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.TALENT_RESET, MAGE, "", 0)) == Answer.OK, "rà0");
                })
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(TalentStore.get(server).bonus(id, MAGE) == 0, "points rendus");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.GEAR, MAGE, COAT, Rarity.LEGENDARY.ordinal()))
                            == Answer.OK, "pièce");
                })
                .thenExecuteAfter(WAIT, () -> {
                    List<GearPiece> pieces = GearStore.get(server).bag(id).pieces();
                    helper.assertTrue(pieces.size() == 1 && pieces.get(0).rarity() == Rarity.LEGENDARY
                            && pieces.get(0).baseId().equals(COAT), "pièce reçue : " + pieces);
                })
                .thenSucceed();
    }

    /** Quêtes menées au but puis journal oublié ; soin complet. */
    @GameTest(template = "empty", batch = "cheat", timeoutTicks = 200)
    public static void questsAndHealApply(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        var server = helper.getLevel().getServer();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(!ArcadiaDungeon.quests().log(server, op.getUUID()).dailies().isEmpty(),
                            "aucune quête du jour");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.QUESTS_COMPLETE, "", "", 0)) == Answer.OK,
                            "finir");
                })
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(ArcadiaDungeon.quests().ready(op, QuestLog.DAILY), "quêtes au but");
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.QUESTS_RESET, "", "", 0)) == Answer.OK,
                            "oublier");
                })
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(!ArcadiaDungeon.quests().log(server, op.getUUID()).accepted(), "journal gardé");
                    op.setHealth(3);
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.HEAL, "", "", 0)) == Answer.OK, "soin");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(op.getHealth() >= op.getMaxHealth() - 0.01f,
                        "pas soigné : " + op.getHealth()))
                .thenSucceed();
    }

    /** Un autre joueur en ligne visé : la triche le touche, lui, et l'état montre ce joueur. */
    @GameTest(template = "empty", batch = "cheat", timeoutTicks = 100)
    public static void otherPlayerIsTargeted(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        ServerPlayer other = player(helper, false);
        var server = helper.getLevel().getServer();
        String target = other.getUUID().toString();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(admin.onCheat(op, CheatAction.of(CheatAction.TARGET, target, 0)) == Answer.OK,
                            "viser");
                    helper.assertTrue(last(op).cheat().id().equals(target), "état du joueur visé");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onCheat(op, new CheatAction(
                        CheatAction.COINS_ADD, target, "", "", 50)) == Answer.OK, "rouages"))
                .thenExecuteAfter(WAIT, () -> {
                    helper.assertTrue(WalletStore.get(server).wallet(other.getUUID()).balance() == 50, "visé payé");
                    helper.assertTrue(WalletStore.get(server).wallet(op.getUUID()).balance() == 0, "opérateur payé");
                })
                .thenSucceed();
    }

    /** Valeurs hors bornes, classe ou pièce inconnue, joueur absent : refusés, rien de changé. */
    @GameTest(template = "empty", batch = "cheat", timeoutTicks = 100)
    public static void outOfBoundsAreRefused(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        var server = helper.getLevel().getServer();
        String by = op.getGameProfile().getName();
        List<CheatAction> bad = List.of(
                on(CheatAction.LEVEL_SET, MAGE, "", 0),
                on(CheatAction.LEVEL_SET, MAGE, "", Levels.MAX_LEVEL + 1),
                on(CheatAction.LEVEL_SET, "arcadia_dungeon:nope", "", 5),
                on(CheatAction.LEVEL_SET, "", "", 5),
                on(CheatAction.XP_ADD, MAGE, "", 0),
                on(CheatAction.XP_ADD, MAGE, "", Levels.MAX_XP + 1),
                on(CheatAction.COINS_ADD, "", "", 0),
                on(CheatAction.COINS_ADD, "", "", Economy.MAX_BALANCE + 1),
                on(CheatAction.COINS_TAKE, "", "", -5),
                on(CheatAction.COINS_SET, "", "", -1),
                on(CheatAction.TALENT_POINTS, MAGE, "", 0),
                on(CheatAction.TALENT_POINTS, MAGE, "", TalentStore.MAX_BONUS + 1),
                on(CheatAction.TALENT_RESET, MAGE, "", 3),
                on(CheatAction.GEAR, MAGE, COAT, -1),
                on(CheatAction.GEAR, MAGE, COAT, Rarity.values().length),
                on(CheatAction.GEAR, MAGE, "arcadia_dungeon:nope", 1),
                on(CheatAction.QUESTS_COMPLETE, "", "", 1),
                on(CheatAction.HEAL, "", "", 2),
                on(CheatAction.CLASS, "arcadia_dungeon:nope", "", 0),
                on(CheatAction.MAX_KIND + 1, MAGE, "", 1),
                on(-1, MAGE, "", 1));
        for (int i = 0; i < bad.size(); i++) {
            helper.assertTrue(admin.cheat(server, by, op, bad.get(i)).answer() == Answer.INVALID, "accepté : n°" + i);
        }
        UUID id = op.getUUID();
        helper.assertTrue(ProfileStore.get(server).get(id).level(MAGE) == 1, "niveau changé");
        helper.assertTrue(WalletStore.get(server).wallet(id).balance() == 0, "rouages changés");
        helper.assertTrue(TalentStore.get(server).bonus(id, MAGE) == 0, "points changés");
        helper.assertTrue(GearStore.get(server).bag(id).size() == 0, "pièce donnée");
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(admin.onCheat(op, on(CheatAction.LEVEL_SET, MAGE, "", 99)) == Answer.INVALID,
                            "réseau : niveau 99");
                    helper.assertTrue(last(op).answer() == AdminState.REFUSED, "réponse refusée");
                })
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onCheat(op, new CheatAction(
                        CheatAction.COINS_ADD, UUID.randomUUID().toString(), "", "", 5)) == Answer.INVALID,
                        "joueur absent"))
                .thenExecuteAfter(WAIT, () -> helper.assertTrue(admin.onCheat(op, new CheatAction(
                        CheatAction.COINS_ADD, "pas-un-uuid", "", "", 5)) == Answer.INVALID, "identifiant faux"))
                .thenSucceed();
    }

    /** Deux triches d'affilée : la seconde est limitée. */
    @GameTest(template = "empty", batch = "cheat")
    public static void cheatsAreRateLimited(GameTestHelper helper) {
        AdminService admin = ArcadiaDungeon.admin();
        ServerPlayer op = player(helper, true);
        helper.assertTrue(admin.onCheat(op, on(CheatAction.COINS_ADD, "", "", 1)) == Answer.OK, "première");
        helper.assertTrue(admin.onCheat(op, on(CheatAction.COINS_ADD, "", "", 1)) == Answer.LIMITED, "pas limitée");
        helper.assertTrue(WalletStore.get(helper.getLevel().getServer()).wallet(op.getUUID()).balance() == 1, "deux");
        helper.succeed();
    }

    /** Paquets : aller-retour de la triche et de l'état du joueur visé ; texte trop long refusé au décodage. */
    @GameTest(template = "empty", batch = "cheat")
    public static void packetsAreBounded(GameTestHelper helper) {
        CheatAction sent = new CheatAction(CheatAction.GEAR, UUID.randomUUID().toString(), MAGE, COAT, 3);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        CheatAction.CODEC.encode(buf, sent);
        helper.assertTrue(CheatAction.CODEC.decode(buf).equals(sent), "aller-retour");
        FriendlyByteBuf longer = new FriendlyByteBuf(Unpooled.buffer());
        longer.writeVarInt(CheatAction.GEAR);
        longer.writeUtf("x".repeat(500));
        boolean refused = false;
        try {
            CheatAction.CODEC.decode(longer);
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "texte trop long accepté");
        ServerPlayer op = player(helper, true);
        helper.assertTrue(ArcadiaDungeon.admin().onCheat(op, CheatAction.of(CheatAction.TARGET, "", 0)) == Answer.OK,
                "viser soi");
        AdminState state = last(op);
        FriendlyByteBuf stateBuf = new FriendlyByteBuf(Unpooled.buffer());
        AdminState.CODEC.encode(stateBuf, state);
        AdminState read = AdminState.CODEC.decode(stateBuf);
        helper.assertTrue(read.cheat().equals(state.cheat()), "état visé : " + read.cheat());
        helper.assertTrue(read.cheat().id().equals(op.getUUID().toString()), "soi par défaut");
        helper.assertTrue(read.cheat().classes().size() >= 3 && !read.cheat().gear().isEmpty(), "listes vides");
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static ServerPlayer player(GameTestHelper helper, boolean operator) {
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        ArcadiaDungeon.admin().mayAdmin(player -> OPERATORS.contains(player.getUUID())
                || player.hasPermissions(AdminService.PERMISSION));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ch_a" + NAMES.incrementAndGet()));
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
}
