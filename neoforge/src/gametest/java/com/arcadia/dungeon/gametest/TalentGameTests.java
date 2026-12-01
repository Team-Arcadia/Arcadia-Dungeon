package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillEffect;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.talent.TalentAnswer;
import com.arcadia.dungeon.core.talent.TalentBuild;
import com.arcadia.dungeon.core.talent.TalentEffect;
import com.arcadia.dungeon.core.talent.TalentTree;
import com.arcadia.dungeon.net.NetServer;
import com.arcadia.dungeon.net.NetServer.NetAnswer;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.net.TalentAction;
import com.arcadia.dungeon.net.TalentState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.skill.GearEffects;
import com.arcadia.dungeon.skill.SkillService;
import com.arcadia.dungeon.skill.SkillState;
import com.arcadia.dungeon.talent.TalentService;
import com.arcadia.dungeon.talent.TalentStore;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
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
import java.util.concurrent.atomic.AtomicReference;

/**
 * Talents : arbres livrés jouables, achats acceptés et refusés (points, liens, niveau, rang maximal, en partie),
 * réinitialisation, emplacements actifs, effets appliqués en donjon seulement (vie, dégâts, compétence modifiée,
 * compétence débloquée), règles serveur des trois nouvelles compétences, persistance et réseau validé.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TalentGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 240 * InstanceSlots.SPACING);
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String ENGINEER = "arcadia_dungeon:engineer";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------- données

    /** Les trois arbres livrés sont chargés et vont avec leur classe ; niveau maximal 20, un point par niveau. */
    @GameTest(template = "empty", batch = "talents")
    public static void bundledTreesAreLoaded(GameTestHelper helper) {
        for (String id : List.of(GUARDIAN, MAGE, ENGINEER)) {
            ClassDefinition definition = ArcadiaDungeon.classes().get(id).orElseThrow();
            TalentTree tree = talents().tree(definition);
            helper.assertTrue(tree != null, "arbre absent ou écarté : " + id);
            helper.assertTrue(tree.nodes().size() >= 10 && tree.skills().size() == 1, "arbre incomplet : " + id);
            helper.assertTrue(tree.nodes().stream().anyMatch(n -> n.effect() == TalentEffect.UNLOCK_SKILL),
                    "aucune compétence à débloquer : " + id);
        }
        helper.assertTrue(Levels.MAX_LEVEL == 20, "niveau maximal : " + Levels.MAX_LEVEL);
        helper.succeed();
    }

    // ---------------------------------------------------------------- achats

    /** Achat valide puis refus : liens, points, niveau, rang maximal, nœud inconnu, sans classe. */
    @GameTest(template = "empty", batch = "talents")
    public static void buyingIsCheckedByTheServer(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE, 3);
        TalentService service = talents();
        helper.assertTrue(service.act(player, buy("mending")) == TalentAnswer.LOCKED, "lien ignoré");
        helper.assertTrue(service.act(player, buy("insight")).ok(), "achat valide refusé");
        helper.assertTrue(service.act(player, buy("insight")).ok(), "deuxième rang refusé");
        helper.assertTrue(service.act(player, buy("starfall")) == TalentAnswer.LEVEL, "niveau ignoré");
        helper.assertTrue(service.act(player, buy("insight")).ok(), "troisième rang refusé");
        helper.assertTrue(service.act(player, buy("mending")) == TalentAnswer.NO_POINTS, "point de trop");
        helper.assertTrue(service.act(player, buy("nowhere")) == TalentAnswer.UNKNOWN, "nœud inconnu");
        addLevels(player, MAGE, 10);
        helper.assertTrue(service.act(player, buy("insight")) == TalentAnswer.MAXED, "rang maximal dépassé");
        helper.assertTrue(service.act(player, buy("cataclysm")) == TalentAnswer.LOCKED, "nœud profond sans lien");
        helper.assertTrue(service.act(player, buy("comet_rain")) == TalentAnswer.LEVEL, "niveau 12 ignoré");
        TalentBuild build = store(player).build(player.getUUID(), MAGE);
        helper.assertTrue(build.rank("insight") == 3 && build.spent() == 3, "rangs enregistrés : " + build);
        TalentState state = service.state(player);
        helper.assertTrue(state.points() == 7 && state.level() == 10 && state.editable(), "état : " + state.points());
        ServerPlayer nobody = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(),
                "ad_t" + NAMES.incrementAndGet()));
        helper.assertTrue(service.act(nobody, buy("insight")) == TalentAnswer.NO_CLASS, "achat sans classe");
        helper.assertTrue(service.state(nobody).equals(TalentState.NONE), "arbre sans classe");
        helper.succeed();
    }

    /** Réseau : demande mal formée ignorée, fréquence limitée, état renvoyé après chaque demande. */
    @GameTest(template = "empty", batch = "talents")
    public static void talentRequestsAreValidatedAndLimited(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, GUARDIAN, 2);
        NetServer net = ArcadiaDungeon.net();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(net.onTalentAction(player, new TalentAction(42, "", 0)) == NetAnswer.INVALID,
                            "action inconnue acceptée");
                    helper.assertTrue(net.onTalentAction(player, buy("vigor")) == NetAnswer.RATE_LIMITED,
                            "fréquence non limitée");
                })
                .thenIdle(NetServer.TALENT_ACTION_INTERVAL + 1)
                .thenExecute(() -> {
                    helper.assertTrue(net.onTalentAction(player, buy("vigor")) == NetAnswer.ACCEPTED, "achat refusé");
                    TalentState sent = last(player, TalentState.class);
                    helper.assertTrue(sent != null && sent.rank(sent.indexOf("vigor")) == 1 && sent.points() == 1,
                            "état non renvoyé");
                })
                .thenIdle(NetServer.TALENT_ACTION_INTERVAL + 1)
                .thenExecute(() -> helper.assertTrue(net.onTalentAction(player,
                        new TalentAction(TalentAction.ASSIGN, "slam", 5)) == NetAnswer.REFUSED, "emplacement 5 accepté"))
                .thenSucceed();
    }

    /** Réinitialisation : tout rendu, emplacements de la classe ; refusée en partie comme les achats. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "talents")
    public static void resetRefundsAndNothingChangesInRun(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, GUARDIAN, 8);
        TalentService service = talents();
        for (String node : List.of("vigor", "might", "steadfast", "tremor")) {
            helper.assertTrue(service.act(player, buy(node)).ok(), "achat refusé : " + node);
        }
        helper.assertTrue(service.act(player, new TalentAction(TalentAction.ASSIGN, "slam", 0)).ok(), "slam refusé");
        helper.assertTrue(service.state(player).slots().equals(List.of("slam", "ward")), "emplacements");
        helper.assertTrue(service.act(player, TalentAction.of(TalentAction.RESET)).ok(), "réinitialisation refusée");
        TalentState reset = service.state(player);
        helper.assertTrue(reset.points() == 8 && reset.slots().equals(List.of("charge", "ward")),
                "réinitialisation incomplète : " + reset.points() + " " + reset.slots());
        helper.assertTrue(service.act(player, buy("vigor")).ok(), "achat après réinitialisation");
        helper.assertTrue(runs.create(player, DUNGEON, 3).ok(), "création refusée");
        helper.assertTrue(service.act(player, buy("vigor")) == TalentAnswer.IN_RUN, "achat dans le salon");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    helper.assertTrue(service.act(player, TalentAction.of(TalentAction.RESET)) == TalentAnswer.IN_RUN,
                            "réinitialisation en donjon");
                    helper.assertTrue(store(player).build(player.getUUID(), GUARDIAN).rank("vigor") == 1,
                            "talents changés en donjon");
                    helper.assertTrue(!service.state(player).editable(), "talents modifiables en donjon");
                    runs.leave(player, LeaveReason.QUIT);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- effets

    /**
     * En donjon : vie et dégâts des talents, charge renforcée, Fracture débloquée et placée en emplacement 1 qui
     * blesse et ralentit ; tout disparaît à la sortie.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "talents")
    public static void talentsApplyInDungeonOnly(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, GUARDIAN, 12);
        TalentService service = talents();
        for (String node : List.of("vigor", "vigor", "vigor", "might", "might", "might", "ram", "ram", "steadfast",
                "tremor")) {
            helper.assertTrue(service.act(player, buy(node)).ok(), "achat refusé : " + node);
        }
        helper.assertTrue(service.act(player, new TalentAction(TalentAction.ASSIGN, "slam", 1)).ok(), "slam refusé");
        helper.assertTrue(runs.create(player, DUNGEON, 5).ok() && runs.start(player).ok(), "lancement refusé");
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ClassDefinition guardian = ArcadiaDungeon.classes().get(GUARDIAN).orElseThrow();
                    SkillState state = ArcadiaDungeon.skills().state(player.getUUID()).orElseThrow();
                    helper.assertTrue(Math.abs(player.getMaxHealth() - (guardian.stats().healthAt(12) + 9)) < 1e-3,
                            "vie des talents : " + player.getMaxHealth());
                    helper.assertTrue(Math.abs(state.skill(0).param("damage") - guardian.skill(0).param("damage") * 1.5)
                            < 1e-6, "charge non renforcée : " + state.skill(0).param("damage"));
                    helper.assertTrue(state.skill(1).effect() == SkillEffect.SLAM, "emplacement 1 : " + state.skill(1));
                    Zombie target = zombie(helper, player);
                    zombie.set(target);
                    DamageSource source = player.damageSources().playerAttack(player);
                    float hit = GearEffects.outgoing(ArcadiaDungeon.skills(), target, source, 10, 99);
                    helper.assertTrue(Math.abs(hit - 11.5f) < 1e-4, "dégâts des talents : " + hit);
                    helper.assertTrue(ArcadiaDungeon.skills().use(player, 1).ok(), "Fracture refusée");
                    helper.assertTrue(target.getHealth() < target.getMaxHealth()
                            && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Fracture sans effet");
                    SkillFx cast = last(player, SkillFx.class);
                    helper.assertTrue(cast != null && cast.effectId().equals("arcadia_dungeon:slam"),
                            "effet visuel absent : " + cast);
                    helper.assertTrue(runs.leave(player, LeaveReason.QUIT).ok(), "départ refusé");
                    helper.assertTrue(!SkillService.hasStats(player), "modificateurs gardés hors donjon");
                    helper.assertTrue(player.getMaxHealth() == 20, "vie hors donjon : " + player.getMaxHealth());
                    helper.assertTrue(GearEffects.outgoing(ArcadiaDungeon.skills(), target, source, 10, 99) == 10,
                            "dégâts des talents hors donjon");
                    target.discard();
                })
                .thenSucceed();
    }

    /** Chute d'astre : l'impact tombe après le délai fixe, au point visé, et blesse ; rien avant. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "talents")
    public static void meteorLandsAfterItsFall(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE, 6);
        unlock(helper, player, List.of("insight", "mending", "potency", "starfall"), "meteor");
        helper.assertTrue(runs.create(player, DUNGEON, 6).ok() && runs.start(player).ok(), "lancement refusé");
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    zombie.set(zombie(helper, player));
                    zombie.get().getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
                    zombie.get().setHealth(200);
                    helper.assertTrue(ArcadiaDungeon.skills().use(player, 0).ok(), "astre refusé");
                    helper.assertTrue(zombie.get().getHealth() == 200, "astre tombé tout de suite");
                })
                .thenIdle(SkillTimelines.METEOR_FALL + 2)
                .thenExecute(() -> {
                    helper.assertTrue(zombie.get().getHealth() < 200, "astre sans impact : " + zombie.get().getHealth());
                    SkillFx blast = last(player, SkillFx.class);
                    helper.assertTrue(blast != null && blast.phase() == SkillFx.END
                            && blast.effectId().equals("arcadia_dungeon:meteor"), "éclat non envoyé : " + blast);
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    /** Surcadençage : vitesse, recharges qui avancent deux fois plus vite pendant la durée, puis normales. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "talents")
    public static void overclockSpeedsUpCooldowns(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, ENGINEER, 6);
        unlock(helper, player, List.of("plating", "capacitor", "calibration", "overdrive"), "overclock");
        helper.assertTrue(runs.create(player, DUNGEON, 8).ok() && runs.start(player).ok(), "lancement refusé");
        AtomicInteger before = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    SkillState state = ArcadiaDungeon.skills().state(player.getUUID()).orElseThrow();
                    helper.assertTrue(ArcadiaDungeon.skills().use(player, 1).ok(), "bombe refusée");
                    helper.assertTrue(ArcadiaDungeon.skills().use(player, 0).ok(), "surcadençage refusé");
                    helper.assertTrue(state.overclocked() && player.hasEffect(MobEffects.MOVEMENT_SPEED),
                            "surcadençage sans effet");
                    before.set(state.cooldown(1));
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    SkillState state = ArcadiaDungeon.skills().state(player.getUUID()).orElseThrow();
                    int gone = before.get() - state.cooldown(1);
                    helper.assertTrue(gone >= 19 && gone <= 22, "recharge pendant le surcadençage : " + gone);
                    runs.leave(player, LeaveReason.QUIT);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- persistance et réseau

    /** Talents gardés à la déconnexion et à la sauvegarde du monde ; un choix abîmé est remis d'aplomb. */
    @GameTest(template = "empty", batch = "talents")
    public static void talentsPersist(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE, 4);
        TalentService service = talents();
        helper.assertTrue(service.act(player, buy("insight")).ok() && service.act(player, buy("potency")).ok(),
                "achats refusés");
        TalentBuild kept = store(player).build(player.getUUID(), MAGE);
        runs.onLogout(player);
        runs.onLogin(player);
        helper.assertTrue(store(player).build(player.getUUID(), MAGE).equals(kept), "talents perdus à la reconnexion");
        CompoundTag saved = store(player).save(new CompoundTag(), helper.getLevel().registryAccess());
        TalentStore loaded = TalentStore.load(saved, helper.getLevel().registryAccess());
        helper.assertTrue(loaded.build(player.getUUID(), MAGE).equals(kept), "talents perdus à la sauvegarde");
        // Données abîmées (rang impossible, nœud disparu) : remises d'aplomb à la lecture.
        store(player).put(player.getUUID(), MAGE, new TalentBuild(Map.of("insight", 99, "gone", 1), List.of("x", "y")));
        TalentState state = service.state(player);
        helper.assertTrue(state.rank(state.indexOf("insight")) == 3 && state.points() == 1
                && state.slots().equals(List.of("bolt", "healing_circle")), "données abîmées gardées");
        helper.succeed();
    }

    /** Arbre sur le réseau : aller-retour exact, rang hors bornes refusé au décodage. */
    @GameTest(template = "empty", batch = "talents")
    public static void talentPayloadsRoundTrip(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, ENGINEER, 3);
        helper.assertTrue(talents().act(player, buy("plating")).ok(), "achat refusé");
        TalentState state = talents().state(player);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        TalentState.CODEC.encode(buf, state);
        helper.assertTrue(TalentState.CODEC.decode(buf).equals(state), "aller-retour de TalentState");
        TalentAction action = new TalentAction(TalentAction.ASSIGN, "overclock", 1);
        FriendlyByteBuf actionBuf = new FriendlyByteBuf(Unpooled.buffer());
        TalentAction.CODEC.encode(actionBuf, action);
        helper.assertTrue(TalentAction.CODEC.decode(actionBuf).equals(action), "aller-retour de TalentAction");
        List<Integer> ranks = new java.util.ArrayList<>(state.ranks());
        ranks.set(0, 9);
        TalentState broken = new TalentState(state.classId(), state.level(), state.points(), true, state.nodes(), ranks,
                state.skills(), state.slots());
        FriendlyByteBuf bad = new FriendlyByteBuf(Unpooled.buffer());
        TalentState.CODEC.encode(bad, broken);
        boolean refused;
        try {
            TalentState.CODEC.decode(bad);
            refused = false;
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "rang hors bornes accepté");
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static TalentService talents() {
        return ArcadiaDungeon.talents();
    }

    private static TalentStore store(ServerPlayer player) {
        return TalentStore.get(player.server);
    }

    private static TalentAction buy(String node) {
        return new TalentAction(TalentAction.BUY, node, 0);
    }

    private static void unlock(GameTestHelper helper, ServerPlayer player, List<String> nodes, String skill) {
        for (String node : nodes) {
            helper.assertTrue(talents().act(player, buy(node)).ok(), "achat refusé : " + node);
        }
        helper.assertTrue(talents().act(player, new TalentAction(TalentAction.ASSIGN, skill, 0)).ok(),
                skill + " refusé");
    }

    private static void addLevels(ServerPlayer player, String classId, int level) {
        ProfileStore.get(player.server).update(player.getUUID(), progress -> progress.addXp(classId,
                Math.max(0, Levels.threshold(level) - progress.xp(classId))));
    }

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        return runs;
    }

    /** Joueur neuf de la classe, au niveau donné. */
    private static ServerPlayer player(GameTestHelper helper, RunManager runs, String classId, int level) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_t" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, classId).ok(), "classe refusée");
        addLevels(player, classId, level);
        return player;
    }

    private static Zombie zombie(GameTestHelper helper, ServerPlayer player) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(zombie != null, "zombie non créé");
        zombie.moveTo(player.getX(), player.getY(), player.getZ(), 0, 0);
        zombie.setNoAi(true);
        // Sinon disparaît dès qu'un joueur factice d'un autre test est le plus proche (à plus de 128 blocs).
        zombie.setPersistenceRequired();
        zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 600));
        helper.assertTrue(helper.getLevel().addFreshEntity(zombie), "zombie refusé");
        return zombie;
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
