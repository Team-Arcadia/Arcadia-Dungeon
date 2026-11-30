package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestEvent;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.core.quest.QuestObjective;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.net.QuestAction;
import com.arcadia.dungeon.net.QuestState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.quest.QuestConfig;
import com.arcadia.dungeon.quest.QuestService;
import com.arcadia.dungeon.quest.QuestService.Answer;
import com.arcadia.dungeon.quest.QuestStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Quêtes : tirage du jour déterministe (jour, joueur), avancée des seules quêtes acceptées, réclamation unique avec
 * sa récompense, renouvellement à l'heure fixe, journal gardé avec le monde, quêtes à plusieurs dans une vraie partie
 * (ennemi compté pour le groupe, « sans mourir » jugé par joueur, difficulté de groupe), paquets bornés.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class QuestGameTests {

    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String REGENT = "arcadia_dungeon:sanctum_regent";
    private static final String REGENT_BANE = "arcadia_dungeon:regent_bane";
    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 440 * InstanceSlots.SPACING);
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    /** Même jour, même joueur : mêmes quêtes ; trois différentes, toutes quotidiennes ; autres joueurs, autre tirage. */
    @GameTest(template = "empty", batch = "quest")
    public static void dailyDrawIsDeterministic(GameTestHelper helper) {
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer player = player(helper);
        long today = quests.today();
        List<String> drawn = quests.log(player.server, player.getUUID()).dailies().stream().map(QuestLog.Entry::id)
                .toList();
        helper.assertTrue(drawn.size() == QuestConfig.dailyCount(), "quêtes du jour : " + drawn);
        helper.assertTrue(new HashSet<>(drawn).size() == drawn.size(), "doublon : " + drawn);
        helper.assertTrue(drawn.equals(quests.draw(today, player.getUUID())), "tirage non reproductible");
        for (String id : drawn) {
            helper.assertTrue(quests.definition(id).map(QuestDefinition::daily).orElse(false), "pas quotidienne : " + id);
        }
        QuestStore.get(player.server).reset(player.getUUID());
        helper.assertTrue(quests.log(player.server, player.getUUID()).dailies().stream().map(QuestLog.Entry::id)
                .toList().equals(drawn), "journal refait : autre tirage");
        boolean differs = false;
        for (int i = 0; i < 8 && !differs; i++) {
            differs = !quests.draw(today, UUID.randomUUID()).equals(drawn);
        }
        helper.assertTrue(differs, "tous les joueurs ont le même tirage");
        helper.succeed();
    }

    /** Proposées, elles n'avancent pas ; acceptées une seule fois, elles avancent jusqu'au but, pas au-delà. */
    @GameTest(template = "empty", batch = "quest")
    public static void onlyAcceptedQuestsAdvance(GameTestHelper helper) {
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer player = player(helper);
        QuestLog log = quests.log(player.server, player.getUUID());
        satisfyAll(quests, player);
        helper.assertTrue(log.dailies().stream().allMatch(entry -> entry.progress() == 0), "quête proposée avancée");
        helper.assertTrue(quests.give(player, QuestLog.DAILY), "quêtes du jour refusées");
        helper.assertFalse(quests.give(player, QuestLog.DAILY), "quêtes du jour acceptées deux fois");
        helper.assertTrue(last(player).toast() == QuestState.ACCEPTED, "pas de notification d'acceptation");
        helper.assertTrue(quests.active(player, QuestLog.DAILY) && !quests.ready(player, QuestLog.DAILY), "état faux");
        satisfyAll(quests, player);
        satisfyAll(quests, player);
        for (QuestLog.Entry entry : log.dailies()) {
            int goal = quests.definition(entry.id()).orElseThrow().objective().count();
            helper.assertTrue(entry.progress() == goal, entry.id() + " : " + entry.progress() + "/" + goal);
        }
        helper.assertTrue(quests.ready(player, QuestLog.DAILY), "objectifs atteints non vus");
        helper.assertTrue(SENT.get(player.getUUID()).stream().anyMatch(p -> p instanceof QuestState state
                && state.toast() == QuestState.COMPLETE), "pas de notification d'objectif atteint");
        // Quête permanente : une fois, avancée par le bon ennemi seulement.
        helper.assertTrue(quests.give(player, REGENT_BANE), "quête permanente refusée");
        helper.assertFalse(quests.give(player, REGENT_BANE), "quête permanente donnée deux fois");
        helper.assertFalse(quests.give(player, log.dailies().get(0).id()), "quête du jour donnée comme permanente");
        quests.record(player.server, player.getUUID(), new QuestEvent.Kill("arcadia_dungeon:sanctum_soldier"));
        quests.record(player.server, player.getUUID(), new QuestEvent.Kill(REGENT));
        helper.assertTrue(log.entry(REGENT_BANE).orElseThrow().progress() == 1, "mauvais ennemi compté");
        helper.succeed();
    }

    /** Réclamation : refusée avant le but, sans classe pour l'expérience, en double ; récompense exacte une fois. */
    @GameTest(template = "empty", batch = "quest")
    public static void rewardsAreClaimedOnce(GameTestHelper helper) {
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer player = player(helper);
        QuestLog log = quests.log(player.server, player.getUUID());
        quests.give(player, QuestLog.DAILY);
        String first = log.dailies().get(0).id();
        QuestDefinition definition = quests.definition(first).orElseThrow();
        helper.assertTrue(quests.claim(player, first) == Answer.INVALID, "réclamée avant le but");
        for (int i = 0; i < definition.objective().count(); i++) {
            quests.record(player.server, player.getUUID(), event(definition.objective()));
        }
        if (definition.reward().xp() > 0) {
            helper.assertTrue(quests.claim(player, first) == Answer.NO_CLASS, "expérience sans classe");
        }
        ProfileStore.get(player.server).update(player.getUUID(), p -> p.select(GUARDIAN));
        int coins = WalletStore.get(player.server).wallet(player.getUUID()).balance();
        int xp = ProfileStore.get(player.server).get(player.getUUID()).xp(GUARDIAN);
        helper.assertTrue(quests.claim(player, first) == Answer.OK, "réclamation refusée");
        helper.assertTrue(quests.claim(player, first) == Answer.INVALID, "réclamée deux fois");
        helper.assertTrue(quests.onAction(player, new QuestAction(QuestAction.CLAIM, first)) == Answer.INVALID,
                "réclamée deux fois par le réseau");
        helper.assertTrue(WalletStore.get(player.server).wallet(player.getUUID()).balance()
                == coins + definition.reward().coins(), "rouages faux");
        helper.assertTrue(ProfileStore.get(player.server).get(player.getUUID()).xp(GUARDIAN)
                == xp + definition.reward().xp(), "expérience fausse");
        helper.assertTrue(last(player).toast() == QuestState.CLAIMED, "pas de notification de réclamation");
        helper.assertTrue(quests.onAction(player, new QuestAction(QuestAction.TITLE, "pas un titre")) == Answer.LIMITED,
                "demandes non limitées");
        helper.succeed();
    }

    /** À l'heure du renouvellement : nouveau tirage, à accepter de nouveau, avancée remise à zéro ; pas avant. */
    @GameTest(template = "empty", batch = "quest")
    public static void dailiesRenewAtTheResetHour(GameTestHelper helper) {
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer player = player(helper);
        int hour = QuestConfig.resetHour();
        long before = ZonedDateTime.of(2026, 11, 29, hour, 0, 0, 0, QuestConfig.zone()).minusMinutes(1).toInstant()
                .toEpochMilli();
        long after = before + 2 * 60_000L;
        try {
            quests.useClock(() -> before);
            long day = quests.today();
            QuestLog log = quests.log(player.server, player.getUUID());
            List<String> yesterday = log.dailies().stream().map(QuestLog.Entry::id).toList();
            quests.give(player, QuestLog.DAILY);
            satisfyAll(quests, player);
            helper.assertTrue(quests.secondsToReset() <= 60, "renouvellement : " + quests.secondsToReset() + " s");
            quests.useClock(() -> before + 30_000L);
            quests.log(player.server, player.getUUID());
            helper.assertTrue(log.accepted() && log.day() == day, "renouvelé avant l'heure");
            quests.useClock(() -> after);
            quests.log(player.server, player.getUUID());
            helper.assertTrue(log.day() == day + 1 && !log.accepted(), "pas de nouveau jour à l'heure dite");
            helper.assertTrue(log.dailies().stream().allMatch(entry -> entry.progress() == 0 && !entry.claimed()),
                    "avancée gardée d'un jour à l'autre");
            List<String> today = log.dailies().stream().map(QuestLog.Entry::id).toList();
            helper.assertTrue(today.equals(quests.draw(day + 1, player.getUUID())), "tirage du jour faux");
            helper.assertTrue(yesterday.equals(quests.draw(day, player.getUUID())), "tirage de la veille faux");
        } finally {
            quests.useClock(null);
        }
        helper.succeed();
    }

    /** Journal enregistré puis relu : jour, acceptation, avancées, réclamations, titres. */
    @GameTest(template = "empty", batch = "quest")
    public static void journalIsSavedWithTheWorld(GameTestHelper helper) {
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer player = player(helper);
        ProfileStore.get(player.server).update(player.getUUID(), p -> p.select(GUARDIAN));
        QuestLog log = quests.log(player.server, player.getUUID());
        quests.give(player, QuestLog.DAILY);
        quests.give(player, REGENT_BANE);
        for (int i = 0; i < 3; i++) {
            quests.record(player.server, player.getUUID(), new QuestEvent.Kill(REGENT));
        }
        helper.assertTrue(quests.claim(player, REGENT_BANE) == Answer.OK, "réclamation refusée");
        QuestStore store = QuestStore.get(player.server);
        CompoundTag tag = store.save(new CompoundTag(), helper.getLevel().registryAccess());
        QuestLog loaded = QuestStore.load(tag, helper.getLevel().registryAccess()).log(player.getUUID());
        helper.assertTrue(loaded.day() == log.day() && loaded.accepted(), "jour ou acceptation perdus");
        helper.assertTrue(loaded.dailies().stream().map(QuestLog.Entry::id).toList()
                .equals(log.dailies().stream().map(QuestLog.Entry::id).toList()), "quêtes du jour perdues");
        helper.assertTrue(loaded.entry(REGENT_BANE).map(e -> e.claimed() && e.progress() == 3).orElse(false),
                "quête permanente perdue");
        helper.assertTrue(loaded.titles().contains("arcadia_dungeon.title.cog_breaker")
                && loaded.activeTitle().equals("arcadia_dungeon.title.cog_breaker"), "titre perdu");
        helper.succeed();
    }

    /** Journal envoyé au client : aller-retour du paquet, refus des valeurs hors bornes. */
    @GameTest(template = "empty", batch = "quest")
    public static void journalPacketIsBounded(GameTestHelper helper) {
        QuestService quests = ArcadiaDungeon.quests();
        ServerPlayer player = player(helper);
        quests.give(player, REGENT_BANE);
        quests.send(player, QuestState.NONE, -1);
        QuestState state = last(player);
        helper.assertTrue(state.quests().size() == QuestConfig.dailyCount() + 1, "journal : " + state.quests().size());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        QuestState.CODEC.encode(buf, state);
        helper.assertTrue(QuestState.CODEC.decode(buf).equals(state), "aller-retour faux");
        QuestState.Entry entry = state.quests().get(0);
        QuestState bad = new QuestState(List.of(new QuestState.Entry(entry.id(), entry.titleKey(),
                entry.descriptionKey(), true, 1, entry.goal() + 1, entry.goal(), 0, 0, List.of(), "")), List.of(), "",
                10, QuestState.NONE, -1);
        FriendlyByteBuf badBuf = new FriendlyByteBuf(Unpooled.buffer());
        QuestState.CODEC.encode(badBuf, bad);
        boolean refused;
        try {
            QuestState.CODEC.decode(badBuf);
            refused = false;
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "avancée au-delà du but acceptée");
        helper.succeed();
    }

    /**
     * Vraie partie à deux : un ennemi vaincu compte pour les deux, celui qui tombe perd « sans mourir », la victoire
     * à deux remplit la quête de groupe des deux ; les journaux restent séparés.
     */
    @GameTest(template = "empty", timeoutTicks = 2400, batch = "quest_multi")
    public static void partyQuestsCountPerPlayer(GameTestHelper helper) {
        QuestService quests = ArcadiaDungeon.quests();
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ServerPlayer host = player(helper);
        ServerPlayer friend = player(helper);
        List<String> picked = List.of("arcadia_dungeon:clean_sweep", "arcadia_dungeon:flawless",
                "arcadia_dungeon:party_run");
        for (ServerPlayer player : List.of(host, friend)) {
            helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
            QuestLog log = quests.log(player.server, player.getUUID());
            log.restore(quests.today(), true, picked.stream().map(id -> new QuestLog.Entry(id, 0, false)).toList(),
                    List.of(), List.of(), "");
        }
        helper.assertTrue(runs.create(host, "arcadia_dungeon:test", 7).ok(), "création refusée");
        helper.assertTrue(runs.join(friend, host.getUUID()).ok(), "jonction refusée");
        helper.assertTrue(runs.start(host).ok(), "lancement refusé");
        AtomicReference<RunInstance> run = new AtomicReference<>();
        AtomicInteger room = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(host) && runs.isInside(friend), "pas entrés"))
                .thenExecute(() -> {
                    run.set(runs.runOf(host.getUUID()).orElseThrow());
                    room.set(ArcadiaDungeon.combat().combatRooms(run.get()).getFirst());
                    BlockPos at = run.get().markers().spawnPoints(room.get()).getFirst().pos();
                    runs.teleport(host, run.get().level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
                            0, 0);
                    for (int i = 0; i < CombatTracker.INTERVAL; i++) {
                        ArcadiaDungeon.combat().tick(run.get());
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(!ArcadiaDungeon.combat().mobs(run.get()).isEmpty(), "pas de vague"))
                .thenExecute(() -> {
                    Mob mob = ArcadiaDungeon.combat().mobs(run.get()).getFirst();
                    NeoForge.EVENT_BUS.post(new LivingDeathEvent(mob, host.damageSources().playerAttack(host)));
                    for (ServerPlayer player : List.of(host, friend)) {
                        helper.assertTrue(progress(quests, player, picked.get(0)) == 1,
                                player.getGameProfile().getName() + " : ennemi du groupe non compté");
                    }
                    LivingDeathEvent death = NeoForge.EVENT_BUS.post(new LivingDeathEvent(friend,
                            friend.damageSources().generic()));
                    helper.assertTrue(death.isCanceled(), "mort non annulée en donjon");
                    helper.assertTrue(runs.forceVictory(host.getUUID()), "victoire refusée");
                    helper.assertTrue(progress(quests, host, picked.get(1)) == 1, "sans mourir non compté");
                    helper.assertTrue(progress(quests, friend, picked.get(1)) == 0, "sans mourir compté après une chute");
                    for (ServerPlayer player : List.of(host, friend)) {
                        helper.assertTrue(progress(quests, player, picked.get(2)) == 1,
                                player.getGameProfile().getName() + " : victoire de groupe non comptée");
                    }
                    helper.assertTrue(quests.claim(host, picked.get(2)) == Answer.OK, "réclamation refusée");
                    helper.assertTrue(quests.ready(friend, picked.get(2)), "réclamation partagée entre joueurs");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private static ServerPlayer player(GameTestHelper helper) {
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_q" + NAMES.incrementAndGet()));
        ArcadiaDungeon.runs().trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static QuestState last(ServerPlayer player) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (sent.get(i) instanceof QuestState state) {
                return state;
            }
        }
        return null;
    }

    private static int progress(QuestService quests, ServerPlayer player, String id) {
        return quests.log(player.server, player.getUUID()).entry(id).map(QuestLog.Entry::progress).orElse(-1);
    }

    /** Un événement qui remplit une fois chaque quête du jour du joueur. */
    private static void satisfyAll(QuestService quests, ServerPlayer player) {
        for (QuestLog.Entry entry : List.copyOf(quests.log(player.server, player.getUUID()).dailies())) {
            QuestObjective objective = quests.definition(entry.id()).orElseThrow().objective();
            for (int i = 0; i < objective.count(); i++) {
                quests.record(player.server, player.getUUID(), event(objective));
            }
        }
    }

    private static QuestEvent event(QuestObjective objective) {
        String target = QuestObjective.ANY.equals(objective.target()) ? "arcadia_dungeon:sanctum"
                : objective.target();
        return switch (objective.type()) {
            case KILL -> new QuestEvent.Kill(QuestObjective.ANY.equals(objective.target())
                    ? "arcadia_dungeon:sanctum_soldier" : objective.target());
            case DUNGEON -> new QuestEvent.DungeonEnd(target, true, 1200, false, QuestObjective.MAX_PLAYERS);
            case LOOT -> new QuestEvent.Loot(Rarity.LEGENDARY);
            case SKILL -> new QuestEvent.Skill(QuestObjective.ANY.equals(objective.target()) ? "bolt"
                    : objective.target());
        };
    }
}
