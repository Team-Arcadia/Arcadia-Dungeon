package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dialogue.DialogueVoice;
import com.arcadia.dungeon.core.dialogue.Expression;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.dialogue.DialogueService;
import com.arcadia.dungeon.dialogue.DialogueService.Answer;
import com.arcadia.dungeon.dialogue.DialogueStore;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.net.DialogueReply;
import com.arcadia.dungeon.net.DialogueState;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.ShopState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.core.quest.QuestEvent;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.quest.QuestService;
import com.arcadia.dungeon.quest.QuestStore;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sanctuary.SanctuaryService;
import com.arcadia.dungeon.sound.ModSounds;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dialogues : un clic sur un personnage ouvre son dialogue (première visite, puis menu), les choix ouvrent les écrans
 * par le serveur, les conditions (première visite, classe, niveau, quête) choisissent l'entrée et les choix montrés,
 * les actions de quête sont jugées par le serveur, toute réponse invalide (session périmée, rang hors liste, condition
 * plus tenue, trop loin, trop rapprochée) est refusée, « aller droit au but » et le clic baissé ouvrent l'écran
 * directement, l'intro du boss du sanctuaire part en scène et prolonge la grâce, la mémoire se garde avec le monde.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DialogueGameTests {

    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String QUEST = "arcadia_dungeon:first_descent";
    private static final int WAIT = DialogueService.REPLY_INTERVAL + 1;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    /** Premier clic : l'intro du maître des donjons, puis le menu, puis le choix « portes » ouvre l'onglet Donjons. */
    @GameTest(template = "empty", batch = "dialogue")
    public static void npcOpensDialogueThenScreen(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SanctuaryNpc master = npc(helper, NpcRole.DUNGEON_MASTER);
        helper.startSequence()
                .thenExecute(() -> {
                    player.interactOn(master, InteractionHand.MAIN_HAND);
                    DialogueState state = last(player, DialogueState.class);
                    helper.assertTrue(state != null && state.mode() == DialogueState.TALK, "pas de dialogue au clic");
                    helper.assertTrue(state.speaker().equals("dungeon_master") && state.lines().size() == 3
                            && state.choices().isEmpty() && state.more(), "intro attendue : " + state);
                    helper.assertTrue(state.lines().get(0).expression() == Expression.HAPPY.ordinal(),
                            "expression de l'intro");
                    helper.assertTrue(last(player, HubState.class) == null, "écran ouvert sans passer par le dialogue");
                    helper.assertTrue(reply(player, DialogueReply.NEXT, 0) == Answer.OK, "suite refusée");
                    DialogueState menu = last(player, DialogueState.class);
                    helper.assertTrue(menu.choices().size() == 4 && !menu.more(), "menu : " + menu.choices().size());
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.OK, "choix refusé");
                    helper.assertTrue(last(player, DialogueState.class).mode() == DialogueState.CLOSE,
                            "dialogue non fermé");
                    HubState hub = last(player, HubState.class);
                    helper.assertTrue(hub != null && hub.open() == HubState.OPEN_DUNGEONS, "onglet Donjons non ouvert");
                    helper.assertFalse(ArcadiaDungeon.dialogues().talking(player.getUUID()), "session restée ouverte");
                    helper.assertTrue(DialogueStore.get(player.server).visited(player.getUUID(),
                            "arcadia_dungeon:dungeon_master"), "première visite non retenue");
                })
                .thenIdle(SanctuaryService.INTERACT_INTERVAL + 1)
                .thenExecute(() -> {
                    player.interactOn(master, InteractionHand.MAIN_HAND);
                    DialogueState again = last(player, DialogueState.class);
                    helper.assertTrue(again.mode() == DialogueState.TALK && again.lines().size() == 1,
                            "le revenant revoit l'intro");
                })
                .thenSucceed();
    }

    /** Session périmée, rang hors liste, sans session, réponses trop rapprochées, trop loin : refusés. */
    @GameTest(template = "empty", batch = "dialogue")
    public static void invalidRepliesAreRefused(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SanctuaryNpc merchant = npc(helper, NpcRole.MERCHANT);
        DialogueService dialogues = ArcadiaDungeon.dialogues();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(dialogues.onReply(player, new DialogueReply(DialogueReply.NEXT, 0, 0))
                            == Answer.NO_SESSION, "réponse sans dialogue acceptée");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    player.interactOn(merchant, InteractionHand.MAIN_HAND);
                    int session = last(player, DialogueState.class).session();
                    helper.assertTrue(dialogues.onReply(player, new DialogueReply(DialogueReply.NEXT, 0, session + 7))
                            == Answer.STALE, "session périmée acceptée");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.INVALID,
                            "choix accepté sur un nœud sans choix");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.NEXT, 0) == Answer.OK, "suite refusée");
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 1) == Answer.LIMITED,
                            "réponses non limitées");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    for (int bad : new int[] {-1, 3, 99}) {
                        helper.assertTrue(dialogues.onReply(player, new DialogueReply(DialogueReply.CHOOSE, bad,
                                last(player, DialogueState.class).session())) != Answer.OK, "rang " + bad + " accepté");
                    }
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(dialogues.onReply(player, new DialogueReply(9, 0,
                            last(player, DialogueState.class).session())) == Answer.INVALID, "action inconnue acceptée");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    player.setPos(player.getX() + 20, player.getY(), player.getZ());
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.TOO_FAR, "trop loin accepté");
                    helper.assertTrue(last(player, DialogueState.class).mode() == DialogueState.CLOSE,
                            "dialogue non fermé de loin");
                    helper.assertTrue(last(player, ShopState.class) == null, "boutique ouverte de loin");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(dialogues.onReply(player, new DialogueReply(DialogueReply.DIRECT, 5, 0))
                            == Answer.INVALID, "préférence hors bornes acceptée");
                    helper.assertTrue(throwsOnDecode(() -> {
                        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                        buf.writeVarInt(1);
                        buf.writeByte(1);
                        buf.writeUtf("x");
                        buf.writeUtf("y");
                        buf.writeUtf("sage");
                        buf.writeFloat(1f);
                        buf.writeVarInt(50);
                        DialogueState.CODEC.decode(buf);
                    }), "trop de répliques décodées");
                })
                .thenSucceed();
    }

    /** Entrées et choix selon la classe, le niveau, la première visite. */
    @GameTest(template = "empty", batch = "dialogue")
    public static void conditionsChooseEntryAndChoices(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SanctuaryNpc mentor = npc(helper, NpcRole.CLASS_MASTER);
        SanctuaryNpc master = npc(helper, NpcRole.DUNGEON_MASTER);
        DialogueService dialogues = ArcadiaDungeon.dialogues();
        helper.startSequence()
                .thenExecute(() -> {
                    DialogueStore.get(player.server).visit(player.getUUID(), "arcadia_dungeon:class_master");
                    DialogueStore.get(player.server).visit(player.getUUID(), "arcadia_dungeon:dungeon_master");
                    helper.assertTrue(dialogues.open(player, ArcadiaDungeon.id("class_master"), mentor), "refusé");
                    DialogueState noClass = last(player, DialogueState.class);
                    helper.assertTrue(noClass.lines().get(0).text().endsWith("no_class.0"),
                            "sans classe : " + noClass.lines().get(0).text());
                    helper.assertTrue(reply(player, DialogueReply.NEXT, 0) == Answer.OK, "suite refusée");
                    helper.assertTrue(last(player, DialogueState.class).choices().size() == 3,
                            "talents montrés sans classe");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CLOSE, 0) == Answer.OK, "fermeture refusée");
                    ProfileStore.get(player.server).update(player.getUUID(),
                            p -> p.select(GUARDIAN).addXp(GUARDIAN, 10_000_000));
                    helper.assertTrue(dialogues.open(player, ArcadiaDungeon.id("class_master"), mentor), "refusé");
                    helper.assertTrue(last(player, DialogueState.class).lines().get(0).text().endsWith("hello.0"),
                            "avec classe : accueil attendu");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.NEXT, 0) == Answer.OK, "suite refusée");
                    helper.assertTrue(last(player, DialogueState.class).choices().size() == 4,
                            "talents cachés avec classe");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 1) == Answer.OK, "talents refusés");
                    HubState hub = last(player, HubState.class);
                    helper.assertTrue(hub != null && hub.open() == HubState.OPEN_TALENTS, "onglet Talents non ouvert");
                    helper.assertTrue(dialogues.open(player, ArcadiaDungeon.id("dungeon_master"), master), "refusé");
                    helper.assertTrue(last(player, DialogueState.class).lines().get(0).text().endsWith("veteran.0"),
                            "niveau 10 : accueil du vétéran attendu");
                    dialogues.close(player);
                    helper.assertFalse(dialogues.open(player, ArcadiaDungeon.id("nobody"), master),
                            "dialogue inconnu ouvert");
                })
                .thenSucceed();
    }

    /**
     * Quête du registre donnée par le dialogue, réclamée seulement une fois son objectif atteint (système de quêtes
     * branché) ; choix dont la condition ne tient plus refusé.
     */
    @GameTest(template = "empty", batch = "dialogue")
    public static void questActionsAreJudgedByTheServer(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SanctuaryNpc master = npc(helper, NpcRole.DUNGEON_MASTER);
        DialogueService dialogues = ArcadiaDungeon.dialogues();
        QuestService quests = ArcadiaDungeon.quests();
        QuestEvent sanctum = new QuestEvent.DungeonEnd("arcadia_dungeon:sanctum", true, 6000, false, 1);
        helper.startSequence()
                .thenExecute(() -> {
                    DialogueStore.get(player.server).visit(player.getUUID(), "arcadia_dungeon:dungeon_master");
                    ProfileStore.get(player.server).update(player.getUUID(), p -> p.select(GUARDIAN));
                    dialogues.open(player, ArcadiaDungeon.id("dungeon_master"), master);
                    helper.assertTrue(reply(player, DialogueReply.NEXT, 0) == Answer.OK, "menu refusé");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 2) == Answer.OK, "travail refusé");
                    helper.assertTrue(last(player, DialogueState.class).choices().size() == 4, "choix du travail");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 1) == Answer.OK, "registre refusé");
                    DialogueState register = last(player, DialogueState.class);
                    helper.assertTrue(register.choices().size() == 2
                            && register.choices().get(0).text().endsWith("work.choice.0"),
                            "offre de quête absente : " + register.choices());
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.OK, "quête refusée");
                    helper.assertTrue(quests.active(player, QUEST), "quête non donnée");
                    helper.assertFalse(quests.complete(player, QUEST), "quête réclamée sans objectif atteint");
                    helper.assertTrue(reply(player, DialogueReply.NEXT, 0) == Answer.LIMITED, "non limité");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> helper.assertTrue(reply(player, DialogueReply.NEXT, 0) == Answer.OK,
                        "retour au travail refusé"))
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 1) == Answer.OK, "registre refusé");
                    helper.assertTrue(last(player, DialogueState.class).choices().size() == 1,
                            "rapport montré avant l'objectif");
                    quests.record(player.server, player.getUUID(), sanctum);
                    helper.assertTrue(quests.ready(player, QUEST), "objectif non compté");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.OK,
                        "retour refusé"))
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 1) == Answer.OK, "registre refusé");
                    DialogueState register = last(player, DialogueState.class);
                    helper.assertTrue(register.choices().size() == 2
                            && register.choices().get(0).text().endsWith("work.choice.1"),
                            "rapport de quête absent : " + register.choices());
                    // La quête disparaît entre l'envoi et la réponse : le choix n'est plus valable.
                    QuestStore.get(player.server).reset(player.getUUID());
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.INVALID,
                            "choix accepté alors que sa condition ne tient plus");
                    helper.assertFalse(quests.done(player, QUEST), "quête validée sans être active");
                    helper.assertTrue(quests.give(player, QUEST), "quête non redonnée");
                    helper.assertFalse(quests.give(player, QUEST), "quête donnée deux fois");
                })
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.INVALID,
                            "offre acceptée alors que la quête est déjà active");
                    quests.record(player.server, player.getUUID(), sanctum);
                })
                .thenIdle(WAIT)
                .thenExecute(() -> helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.OK,
                        "retour refusé"))
                .thenIdle(WAIT)
                .thenExecute(() -> helper.assertTrue(reply(player, DialogueReply.CHOOSE, 1) == Answer.OK,
                        "registre refusé"))
                .thenIdle(WAIT)
                .thenExecute(() -> {
                    int coins = WalletStore.get(player.server).wallet(player.getUUID()).balance();
                    helper.assertTrue(reply(player, DialogueReply.CHOOSE, 0) == Answer.OK, "rapport refusé");
                    helper.assertTrue(quests.done(player, QUEST) && !quests.active(player, QUEST),
                            "quête non validée");
                    helper.assertTrue(WalletStore.get(player.server).wallet(player.getUUID()).balance() == coins + 100,
                            "récompense en rouages absente");
                    helper.assertTrue(DialogueStore.get(player.server).flag(player.getUUID(), "registered"),
                            "drapeau non posé");
                    helper.assertFalse(quests.complete(player, QUEST), "quête validée deux fois");
                })
                .thenSucceed();
    }

    /** « Aller droit au but » d'un habitué et clic baissé : l'écran du rôle s'ouvre sans dialogue. */
    @GameTest(template = "empty", batch = "dialogue")
    public static void regularsGoStraightToTheScreen(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SanctuaryNpc merchant = npc(helper, NpcRole.MERCHANT);
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(ArcadiaDungeon.dialogues().onReply(player,
                            new DialogueReply(DialogueReply.DIRECT, 1, 0)) == Answer.OK, "préférence refusée");
                    // Première visite : le dialogue d'abord, même avec la préférence.
                    player.interactOn(merchant, InteractionHand.MAIN_HAND);
                    helper.assertTrue(last(player, DialogueState.class) != null && last(player, ShopState.class) == null,
                            "nouveau venu envoyé droit à la boutique");
                    helper.assertTrue(last(player, DialogueState.class).direct(), "préférence non renvoyée");
                    ArcadiaDungeon.dialogues().close(player);
                })
                .thenIdle(SanctuaryService.INTERACT_INTERVAL + 1)
                .thenExecute(() -> {
                    SENT.remove(player.getUUID());
                    player.interactOn(merchant, InteractionHand.MAIN_HAND);
                    helper.assertTrue(last(player, ShopState.class) != null && last(player, DialogueState.class) == null,
                            "l'habitué passe encore par le dialogue");
                    DialogueStore.get(player.server).direct(player.getUUID(), false);
                })
                .thenIdle(SanctuaryService.INTERACT_INTERVAL + 1)
                .thenExecute(() -> {
                    SENT.remove(player.getUUID());
                    player.setShiftKeyDown(true);
                    player.interactOn(merchant, InteractionHand.MAIN_HAND);
                    player.setShiftKeyDown(false);
                    helper.assertTrue(last(player, ShopState.class) != null && last(player, DialogueState.class) == null,
                            "clic baissé : boutique attendue");
                })
                .thenSucceed();
    }

    /** Intro du boss du sanctuaire : scène longue la première fois, courte ensuite ; grâce prolongée d'autant. */
    @GameTest(template = "empty", batch = "dialogue")
    public static void bossIntroPlaysAScene(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DialogueService dialogues = ArcadiaDungeon.dialogues();
        int first = dialogues.bossIntro("arcadia_dungeon:sanctum", List.of(player));
        DialogueState scene = last(player, DialogueState.class);
        helper.assertTrue(scene != null && scene.mode() == DialogueState.SCENE && scene.speaker().equals("regent")
                && scene.lines().size() == 3 && scene.choices().isEmpty(), "scène d'intro absente : " + scene);
        helper.assertTrue(first == 3 * DialogueState.SCENE_LINE_TICKS, "grâce : " + first);
        helper.assertTrue(scene.voice().equals(new DialogueVoice("boss", 0.85f)), "voix du boss : " + scene.voice());
        helper.assertTrue(scene.lines().get(2).expression() == Expression.ANGRY.ordinal(), "colère finale absente");
        int second = dialogues.bossIntro("arcadia_dungeon:sanctum", List.of(player));
        helper.assertTrue(second == 2 * DialogueState.SCENE_LINE_TICKS
                && last(player, DialogueState.class).lines().size() == 2, "seconde visite : " + second);
        helper.assertTrue(dialogues.bossIntro("arcadia_dungeon:test", List.of(player)) == 0, "donjon sans scène");
        helper.assertTrue(dialogues.bossIntro("pas un id", List.of(player)) == 0, "identifiant invalide");
        helper.assertTrue(second <= DialogueService.MAX_SCENE_TICKS, "grâce non bornée");
        helper.succeed();
    }

    /**
     * Voix : chaque personnage envoie la sienne (champ {@code voice} de son JSON), elle existe parmi les sons du mod, et
     * elle passe le réseau ; une voix hors bornes est refusée au décodage.
     */
    @GameTest(template = "empty", batch = "dialogue")
    public static void eachCharacterSpeaksWithItsVoice(GameTestHelper helper) {
        Map<NpcRole, String> expected = Map.of(NpcRole.DUNGEON_MASTER, "sage", NpcRole.CLASS_MASTER, "mentor",
                NpcRole.MERCHANT, "merchant");
        for (NpcRole role : NpcRole.values()) {
            ServerPlayer player = player(helper); // un joueur par personnage : un dialogue à la fois
            player.interactOn(npc(helper, role), InteractionHand.MAIN_HAND);
            DialogueState state = last(player, DialogueState.class);
            helper.assertTrue(state != null && state.mode() == DialogueState.TALK, "pas de dialogue : " + role);
            helper.assertTrue(state.voice().sound().equals(expected.get(role)), role + " : voix " + state.voice());
            helper.assertTrue(ModSounds.VOICES.containsKey(state.voice().sound()), "voix sans son : " + state.voice());
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            DialogueState.CODEC.encode(buf, state);
            helper.assertTrue(DialogueState.CODEC.decode(buf).voice().equals(state.voice()), "voix perdue en route");
        }
        helper.assertTrue(throwsOnDecode(() -> {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeVarInt(1);
            buf.writeByte(1);
            buf.writeUtf("x");
            buf.writeUtf("y");
            buf.writeUtf("sage");
            buf.writeFloat(9f);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            buf.writeBoolean(false);
            buf.writeBoolean(false);
            DialogueState.CODEC.decode(buf);
        }), "hauteur de voix hors bornes décodée");
        helper.assertTrue(throwsOnDecode(() -> {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeVarInt(1);
            buf.writeByte(1);
            buf.writeUtf("x");
            buf.writeUtf("y");
            buf.writeUtf("../Bad");
            buf.writeFloat(1f);
            DialogueState.CODEC.decode(buf);
        }), "son de voix invalide décodé");
        helper.succeed();
    }

    /** Mémoire des dialogues gardée avec le monde. */
    @GameTest(template = "empty", batch = "dialogue")
    public static void memoryIsSavedWithTheWorld(GameTestHelper helper) {
        UUID id = UUID.randomUUID();
        DialogueStore store = DialogueStore.get(helper.getLevel().getServer());
        store.visit(id, "arcadia_dungeon:merchant");
        store.flag(id, "registered", true);
        store.giveQuest(id, QUEST);
        store.giveQuest(id, "arcadia_dungeon:other");
        store.completeQuest(id, "arcadia_dungeon:other");
        store.direct(id, true);
        CompoundTag tag = store.save(new CompoundTag(), helper.getLevel().registryAccess());
        DialogueStore loaded = DialogueStore.load(tag, helper.getLevel().registryAccess());
        helper.assertTrue(loaded.visited(id, "arcadia_dungeon:merchant") && loaded.flag(id, "registered")
                && loaded.questActive(id, QUEST) && loaded.questDone(id, "arcadia_dungeon:other")
                && loaded.direct(id), "mémoire perdue");
        store.reset(id);
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static ServerPlayer player(GameTestHelper helper) {
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_d" + NAMES.incrementAndGet()));
        ArcadiaDungeon.runs().trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static SanctuaryNpc npc(GameTestHelper helper, NpcRole role) {
        SanctuaryNpc npc = ModEntities.npc(role).create(helper.getLevel());
        BlockPos at = helper.absolutePos(new BlockPos(2 + role.ordinal(), 1, 2));
        npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        helper.assertTrue(helper.getLevel().addFreshEntity(npc), "personnage refusé par le monde");
        return npc;
    }

    /** Réponse au dernier nœud reçu. */
    private static Answer reply(ServerPlayer player, int action, int index) {
        DialogueState state = last(player, DialogueState.class);
        return ArcadiaDungeon.dialogues().onReply(player,
                new DialogueReply(action, index, state == null ? 0 : state.session()));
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

    private static boolean throwsOnDecode(Runnable decode) {
        try {
            decode.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }
}
