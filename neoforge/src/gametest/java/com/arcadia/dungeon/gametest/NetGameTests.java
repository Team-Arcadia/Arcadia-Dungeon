package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.net.HubAction;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.NetServer;
import com.arcadia.dungeon.net.NetServer.NetAnswer;
import com.arcadia.dungeon.net.RunHud;
import com.arcadia.dungeon.net.RunResultPayload;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.net.UseSkill;
import com.arcadia.dungeon.net.Wire;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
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

/** Validation et limitation côté serveur de chaque message entrant ; contenu des messages sortants. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NetGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 96 * InstanceSlots.SPACING);
    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------- HubRequest

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "net")
    public static void hubRequestIsRateLimitedAndAnswered(GameTestHelper helper) {
        ServerPlayer player = player(helper, runs(helper));
        helper.assertTrue(net().onHubRequest(player) == NetAnswer.ACCEPTED, "demande refusée");
        HubState state = last(player, HubState.class);
        helper.assertTrue(state != null, "aucun état envoyé");
        helper.assertTrue(state.classes().size() == 4, "classes : " + state.classes().size());
        helper.assertTrue(state.dungeons().stream().anyMatch(d -> d.id().equals(DUNGEON)), "donjon test absent");
        helper.assertTrue(state.selectedClass().equals(MAGE), "classe choisie : " + state.selectedClass());
        helper.assertTrue(state.current() == -1, "hors lobby attendu");
        HubState.ClassEntry mage = state.classes().stream().filter(c -> c.id().equals(MAGE)).findFirst().orElseThrow();
        helper.assertTrue(mage.skills().size() == 2 && mage.level() == 1, "fiche du mage");
        helper.assertTrue(net().onHubRequest(player) == NetAnswer.RATE_LIMITED, "limite ignorée");
        helper.startSequence()
                .thenIdle(NetServer.HUB_REQUEST_INTERVAL)
                .thenExecute(() -> helper.assertTrue(net().onHubRequest(player) == NetAnswer.ACCEPTED,
                        "refus après l'intervalle"))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- HubAction

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "net")
    public static void hubActionsAreValidated(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer host = player(helper, runs);
        ServerPlayer guest = player(helper, runs);
        int wait = NetServer.HUB_ACTION_INTERVAL;
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(host, new HubAction(99, "", "")) == NetAnswer.INVALID,
                            "action inconnue acceptée");
                    helper.assertTrue(net().onHubAction(host, HubAction.of(HubAction.START))
                            == NetAnswer.RATE_LIMITED, "limite ignorée");
                })
                .thenIdle(wait)
                .thenExecute(() -> helper.assertTrue(net().onHubAction(host,
                        new HubAction(HubAction.SELECT_CLASS, "Pas Un Id!", "")) == NetAnswer.INVALID, "id mal formé"))
                .thenIdle(wait)
                .thenExecute(() -> helper.assertTrue(net().onHubAction(host,
                        new HubAction(HubAction.SELECT_CLASS, "arcadia_dungeon:nope", "")) == NetAnswer.REFUSED,
                        "classe inconnue"))
                .thenIdle(wait)
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(host,
                            new HubAction(HubAction.SELECT_CLASS, "arcadia_dungeon:guardian", "")) == NetAnswer.ACCEPTED,
                            "classe refusée");
                    helper.assertTrue(ProfileStore.get(host.server).get(host.getUUID()).selected()
                            .orElse("").equals("arcadia_dungeon:guardian"), "classe non enregistrée");
                    helper.assertTrue(net().onHubAction(guest,
                            new HubAction(HubAction.JOIN, "pas-un-uuid", "")) == NetAnswer.INVALID, "uuid mal formé");
                })
                .thenIdle(wait)
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(guest,
                            new HubAction(HubAction.JOIN, host.getUUID().toString(), "")) == NetAnswer.REFUSED,
                            "rejoindre sans lobby");
                    helper.assertTrue(net().onHubAction(host,
                            new HubAction(HubAction.CREATE, DUNGEON, "graine")) == NetAnswer.ACCEPTED, "création");
                    HubState state = last(host, HubState.class);
                    helper.assertTrue(state.current() >= 0, "lobby absent de l'état");
                    helper.assertTrue(state.currentLobby().seed().equals(Long.toString(
                            com.arcadia.dungeon.core.generation.Seeds.parse("graine"))), "seed saisie ignorée");
                })
                .thenIdle(wait)
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(guest,
                            new HubAction(HubAction.JOIN, host.getUUID().toString(), "")) == NetAnswer.ACCEPTED,
                            "rejoindre refusé");
                    HubState hostView = last(host, HubState.class);
                    helper.assertTrue(hostView.currentLobby().members().size() == 2, "l'hôte ne voit pas l'invité");
                })
                .thenIdle(wait)
                .thenExecute(() -> helper.assertTrue(net().onHubAction(guest, HubAction.of(HubAction.START))
                        == NetAnswer.REFUSED, "lancement par un invité"))
                .thenIdle(wait)
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(guest, HubAction.of(HubAction.LEAVE)) == NetAnswer.ACCEPTED,
                            "départ de l'invité");
                    helper.assertTrue(net().onHubAction(host, HubAction.of(HubAction.LEAVE)) == NetAnswer.ACCEPTED,
                            "départ de l'hôte");
                    helper.assertTrue(runs.runOf(host.getUUID()).isEmpty(), "partie restée");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "net")
    public static void readyGatesStart(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer host = player(helper, runs);
        ServerPlayer guest = player(helper, runs);
        int wait = NetServer.HUB_ACTION_INTERVAL;
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(guest, HubAction.of(HubAction.READY)) == NetAnswer.REFUSED,
                            "prêt hors lobby");
                    helper.assertTrue(runs.create(host, DUNGEON, 3).ok(), "création refusée");
                    helper.assertTrue(runs.join(guest, host.getUUID()).ok(), "rejoindre refusé");
                })
                .thenIdle(wait)
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(host, HubAction.of(HubAction.START)) == NetAnswer.REFUSED,
                            "lancement sans invité prêt");
                    helper.assertTrue(runs.runOf(host.getUUID()).orElseThrow().phase() == RunPhase.LOBBY,
                            "partie lancée malgré l'invité");
                    helper.assertTrue(net().onHubAction(guest, HubAction.of(HubAction.READY)) == NetAnswer.ACCEPTED,
                            "prêt refusé");
                    HubState view = last(host, HubState.class);
                    helper.assertTrue(view.currentLobby().members().stream().allMatch(HubState.Member::ready),
                            "l'hôte ne voit pas l'invité prêt");
                    helper.assertTrue(runs.everyoneReady(host), "tous prêts attendu");
                })
                .thenIdle(wait)
                .thenExecute(() -> {
                    helper.assertTrue(net().onHubAction(guest, HubAction.of(HubAction.READY)) == NetAnswer.ACCEPTED,
                            "bascule refusée");
                    helper.assertTrue(!runs.everyoneReady(host), "l'invité devrait ne plus être prêt");
                    helper.assertTrue(runs.leave(guest, LeaveReason.QUIT).ok(), "départ de l'invité");
                    helper.assertTrue(runs.everyoneReady(host), "hôte seul : prêt");
                    helper.assertTrue(runs.leave(host, LeaveReason.QUIT).ok(), "départ de l'hôte");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- UseSkill et AbandonRun

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "net")
    public static void useSkillIsValidated(GameTestHelper helper) {
        ServerPlayer player = player(helper, runs(helper));
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(net().onUseSkill(player, new UseSkill(5)) == NetAnswer.INVALID, "emplacement 5");
                    helper.assertTrue(net().onUseSkill(player, new UseSkill(0)) == NetAnswer.RATE_LIMITED,
                            "limite ignorée");
                })
                .thenIdle(NetServer.USE_SKILL_INTERVAL)
                .thenExecute(() -> helper.assertTrue(net().onUseSkill(player, new UseSkill(-1)) == NetAnswer.INVALID,
                        "emplacement négatif"))
                .thenIdle(NetServer.USE_SKILL_INTERVAL)
                .thenExecute(() -> helper.assertTrue(net().onUseSkill(player, new UseSkill(0)) == NetAnswer.REFUSED,
                        "compétence hors partie"))
                .thenSucceed();
    }

    /** Abandon refusé hors partie ; en partie : HUD reçu, compétence acceptée, abandon, résultat envoyé. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "net")
    public static void abandonEndsRunAndSendsResult(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        helper.assertTrue(net().onAbandon(player) == NetAnswer.REFUSED, "abandon hors partie");
        helper.assertTrue(runs.create(player, DUNGEON, 7).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenWaitUntil(() -> helper.assertTrue(last(player, RunHud.class) != null, "aucun HUD"))
                .thenExecute(() -> {
                    RunHud hud = last(player, RunHud.class);
                    helper.assertTrue(hud.lives() == 3 && hud.maxLives() == 3, "vies : " + hud.lives());
                    helper.assertTrue(hud.party().size() == 1 && hud.skillKeys().size() == 2, "groupe ou compétences");
                    helper.assertTrue(hud.maxEnergy() > 0 && !hud.hasBoss(), "énergie ou boss");
                    helper.assertTrue(net().onUseSkill(player, new UseSkill(0)) == NetAnswer.ACCEPTED, "bolt refusé");
                    SkillFx impact = last(player, SkillFx.class);
                    helper.assertTrue(impact != null && impact.phase() == SkillFx.IMPACT
                            && impact.effectId().equals("arcadia_dungeon:bolt")
                            && impact.startTick() == player.level().getGameTime(), "impact du trait : " + impact);
                    SkillFx fx = null;
                    for (Object sent : SENT.getOrDefault(player.getUUID(), List.of())) {
                        if (sent instanceof SkillFx skillFx && skillFx.phase() == SkillFx.CAST) {
                            fx = skillFx;
                        }
                    }
                    helper.assertTrue(fx != null, "aucun effet envoyé pour la compétence");
                    helper.assertTrue(fx.effectId().equals("arcadia_dungeon:bolt") && fx.phase() == SkillFx.CAST
                            && fx.casterId().equals(player.getUUID()), "effet : " + fx);
                    helper.assertTrue(Math.abs(fx.x() - player.getX()) < 1e-6
                            && fx.startTick() == player.level().getGameTime(), "position ou heure de l'effet");
                })
                .thenIdle(NetServer.ABANDON_INTERVAL)
                .thenExecute(() -> {
                    int before = SENT.getOrDefault(player.getUUID(), List.of()).size();
                    helper.assertTrue(net().onAbandon(player) == NetAnswer.ACCEPTED, "abandon refusé");
                    helper.assertTrue(runs.runOf(player.getUUID()).isEmpty(), "partie non quittée");
                    RunResultPayload result = last(player, RunResultPayload.class);
                    helper.assertTrue(result != null && result.outcome() == Outcome.ABANDON.ordinal(),
                            "résultat d'abandon absent");
                    helper.assertTrue(result.xp() == 0 && result.items().isEmpty(), "récompense à l'abandon");
                    helper.assertTrue(SENT.get(player.getUUID()).size() > before, "rien envoyé");
                })
                .thenSucceed();
    }

    /** Hors partie, une compétence refusée n'envoie aucun effet ; le payload d'effet est borné au décodage. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "net")
    public static void skillFxIsNotSentOutsideRun(GameTestHelper helper) {
        ServerPlayer player = player(helper, runs(helper));
        helper.assertTrue(ArcadiaDungeon.skills().use(player, 0) != com.arcadia.dungeon.skill.SkillAnswer.OK,
                "compétence acceptée hors partie");
        helper.assertTrue(net().onUseSkill(player, new UseSkill(1)) == NetAnswer.REFUSED, "compétence hors partie");
        helper.assertTrue(last(player, SkillFx.class) == null, "effet envoyé hors partie");
        // Aller-retour et bornes.
        SkillFx fx = new SkillFx("arcadia_dungeon:bolt", SkillFx.IMPACT, 1.5, 64, -3, 90f, 42L, UUID.randomUUID(), 1234L);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SkillFx.CODEC.encode(buf, fx);
        helper.assertTrue(SkillFx.CODEC.decode(buf).equals(fx), "aller-retour de SkillFx");
        FriendlyByteBuf badPhase = new FriendlyByteBuf(Unpooled.buffer());
        SkillFx.CODEC.encode(badPhase, new SkillFx("a:b", 200, 0, 0, 0, 0, 0, UUID.randomUUID(), 0));
        helper.assertTrue(throwsOnDecode(() -> SkillFx.CODEC.decode(badPhase)), "phase hors bornes acceptée");
        FriendlyByteBuf badPos = new FriendlyByteBuf(Unpooled.buffer());
        SkillFx.CODEC.encode(badPos, new SkillFx("a:b", 0, Double.NaN, 0, 0, 0, 0, UUID.randomUUID(), 0));
        helper.assertTrue(throwsOnDecode(() -> SkillFx.CODEC.decode(badPos)), "position NaN acceptée");
        helper.succeed();
    }

    // ---------------------------------------------------------------- décodage borné

    @GameTest(template = "empty", batch = "net")
    public static void codecsAreBounded(GameTestHelper helper) {
        // Aller-retour.
        HubState state = new HubState("a:b", List.of(), List.of(new HubState.DungeonEntry("a:d", "k", "d", 1, 4, -1)),
                List.of(new HubState.LobbyEntry(UUID.randomUUID(), "k", "42", 0, 4,
                        List.of(new HubState.Member("x", "c")))), 0, true);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        HubState.CODEC.encode(buf, state);
        helper.assertTrue(HubState.CODEC.decode(buf).equals(state), "aller-retour de HubState");
        // Texte trop long.
        FriendlyByteBuf longText = new FriendlyByteBuf(Unpooled.buffer());
        longText.writeVarInt(HubAction.CREATE);
        longText.writeUtf("a".repeat(Wire.MAX_TEXT + 50));
        longText.writeUtf("");
        helper.assertTrue(throwsOnDecode(() -> HubAction.CODEC.decode(longText)), "texte trop long accepté");
        // Seed trop longue.
        FriendlyByteBuf longSeed = new FriendlyByteBuf(Unpooled.buffer());
        longSeed.writeVarInt(HubAction.CREATE);
        longSeed.writeUtf(DUNGEON);
        longSeed.writeUtf("9".repeat(Wire.MAX_SEED + 1));
        helper.assertTrue(throwsOnDecode(() -> HubAction.CODEC.decode(longSeed)), "seed trop longue acceptée");
        // Liste trop longue.
        FriendlyByteBuf longList = new FriendlyByteBuf(Unpooled.buffer());
        longList.writeUtf("");
        longList.writeVarInt(Wire.MAX_LIST + 1);
        helper.assertTrue(throwsOnDecode(() -> HubState.CODEC.decode(longList)), "liste trop longue acceptée");
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static boolean throwsOnDecode(Runnable decode) {
        try {
            decode.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static NetServer net() {
        return ArcadiaDungeon.net();
    }

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        return runs;
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "net_" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, MAGE).ok(), "classe refusée");
        return player;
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
}
