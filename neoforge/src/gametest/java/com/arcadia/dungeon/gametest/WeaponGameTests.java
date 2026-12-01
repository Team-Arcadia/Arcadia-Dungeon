package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.item.StaffItem;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.net.FxSender;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.skill.Combos;
import com.arcadia.dungeon.skill.SkillAnswer;
import com.arcadia.dungeon.skill.SkillService;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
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

/** Armes de classe : missile du bâton (dégâts, refus), enchaînements (bonus du dernier coup, annonce aux proches). */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WeaponGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 128 * InstanceSlots.SPACING);
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String ENGINEER = "arcadia_dungeon:engineer";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final String MISSILE = "arcadia_dungeon:arcane_missile";
    private static final String CHARGED = "arcadia_dungeon:charged_missile";
    private static final String HAMMER = "arcadia_dungeon:combo_hammer";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    /** Le missile part de la pointe, touche le mob au nom du joueur, et les deux messages (lancer, impact) partent. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "weapons")
    public static void staffMissileHurtsAMob(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    player.setXRot(0);
                    Vec3 front = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(0.5));
                    zombie.set(zombie(helper, front));
                    float before = zombie.get().getHealth();
                    helper.assertTrue(skills().castMissile(player, false) == SkillAnswer.OK, "missile refusé");
                    helper.assertTrue(zombie.get().getHealth() < before, "aucun dégât du missile");
                    helper.assertTrue(zombie.get().getLastHurtByMob() == player, "dégâts non attribués au joueur");
                    helper.assertTrue(count(player, MISSILE, SkillFx.CAST) == 1, "lancer non envoyé");
                    helper.assertTrue(count(player, MISSILE, SkillFx.IMPACT) == 1, "impact non envoyé");
                    // Recharge : un second sort immédiat est refusé.
                    helper.assertTrue(skills().castMissile(player, false) == SkillAnswer.COOLDOWN, "recharge ignorée");
                    double energy = skills().state(player.getUUID()).orElseThrow().energy();
                    helper.assertTrue(energy < skills().state(player.getUUID()).orElseThrow().maxEnergy(),
                            "énergie non dépensée");
                })
                .thenIdle(14)
                .thenExecute(() -> {
                    skills().state(player.getUUID()).orElseThrow().setEnergy(0);
                    helper.assertTrue(skills().castMissile(player, false) == SkillAnswer.NO_ENERGY, "énergie ignorée");
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    /**
     * Tir chargé : le bâton se maintient (utilisation d'objet), un relâchement après la durée de charge comptée par
     * le serveur lance le missile chargé (plus de dégâts, éclat qui touche le mob voisin, coût plus élevé) ; un
     * relâchement court reste un tir simple ; sans assez d'énergie pour la charge, refus sans repli.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "weapons")
    public static void staffChargedShotSplashesAndCostsMore(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE);
        start(helper, runs, player);
        StaffItem staff = (StaffItem) ModItems.MAGE_STAFF.get();
        AtomicReference<Zombie> front = new AtomicReference<>();
        AtomicReference<Zombie> side = new AtomicReference<>();
        float[] chargedLoss = new float[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    player.setXRot(0);
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(staff));
                    helper.assertTrue(staff.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult()
                            .consumesAction() && player.isUsingItem(), "le bâton ne se charge pas en partie");
                    player.stopUsingItem();
                    Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
                    Vec3 at = player.position().add(look.scale(0.5));
                    front.set(zombie(helper, at));
                    side.set(zombie(helper, at.add(look.z * 1.5, 0, -look.x * 1.5)));
                    var state = skills().state(player.getUUID()).orElseThrow();
                    double energy = state.energy();
                    float before = front.get().getHealth();
                    float sideBefore = side.get().getHealth();
                    helper.assertTrue(staff.release(player, SkillTimelines.MISSILE_CHARGE) == SkillAnswer.OK,
                            "tir chargé refusé");
                    chargedLoss[0] = before - front.get().getHealth();
                    helper.assertTrue(chargedLoss[0] > 0, "aucun dégât du tir chargé");
                    helper.assertTrue(side.get().getHealth() < sideBefore, "l'éclat n'a pas touché le mob voisin");
                    helper.assertTrue(side.get().getLastHurtByMob() == player, "éclat non attribué au joueur");
                    helper.assertTrue(Math.abs(energy - state.energy() - 20) < 1e-6, "coût du tir chargé faux");
                    helper.assertTrue(count(player, CHARGED, SkillFx.CAST) == 1
                            && count(player, CHARGED, SkillFx.IMPACT) == 1, "messages du tir chargé absents");
                    helper.assertTrue(count(player, MISSILE, SkillFx.CAST) == 0, "tir chargé annoncé comme simple");
                    helper.assertTrue(player.getCooldowns().isOnCooldown(staff), "recharge de l'objet absente");
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    // Un FakePlayer ne tick pas : la recharge de l'objet ne s'écoule pas seule.
                    player.getCooldowns().removeCooldown(staff);
                    front.get().setHealth(front.get().getMaxHealth());
                    side.get().setHealth(side.get().getMaxHealth());
                    var state = skills().state(player.getUUID()).orElseThrow();
                    state.setEnergy(state.maxEnergy());
                    double energy = state.energy();
                    helper.assertTrue(staff.release(player, SkillTimelines.MISSILE_CHARGE - 1) == SkillAnswer.OK,
                            "tir simple refusé");
                    float loss = front.get().getMaxHealth() - front.get().getHealth();
                    helper.assertTrue(loss > 0 && loss < chargedLoss[0], "le tir simple n'est pas plus faible");
                    helper.assertTrue(side.get().getHealth() == side.get().getMaxHealth(), "éclat sur un tir simple");
                    helper.assertTrue(Math.abs(energy - state.energy() - 5) < 1e-6, "coût du tir simple faux");
                    helper.assertTrue(count(player, MISSILE, SkillFx.CAST) == 1, "tir simple non annoncé");
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    player.getCooldowns().removeCooldown(staff);
                    skills().state(player.getUUID()).orElseThrow().setEnergy(10);
                    helper.assertTrue(staff.release(player, SkillTimelines.MISSILE_CHARGE + 30)
                            == SkillAnswer.NO_ENERGY, "tir chargé sans énergie accepté");
                    helper.assertTrue(count(player, CHARGED, SkillFx.CAST) == 1, "tir chargé lancé sans énergie");
                    runs.leave(player, LeaveReason.QUIT);
                    front.get().discard();
                    side.get().discard();
                })
                .thenSucceed();
    }

    /** Hors donjon, ou tenu par une autre classe : refus propre, aucun missile ni message. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "weapons")
    public static void staffRefusedOutsideDungeonAndForOtherClasses(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer mage = player(helper, runs, MAGE);
        helper.assertTrue(skills().castMissile(mage, false) == SkillAnswer.NOT_ACTIVE, "missile hors donjon");
        mage.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MAGE_STAFF.get()));
        helper.assertTrue(!ModItems.MAGE_STAFF.get().use(helper.getLevel(), mage, InteractionHand.MAIN_HAND)
                .getResult().consumesAction(), "bâton accepté hors donjon");
        helper.assertTrue(count(mage, MISSILE, SkillFx.CAST) == 0, "message envoyé hors donjon");
        ServerPlayer guardian = player(helper, runs, GUARDIAN);
        start(helper, runs, guardian);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(guardian), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    helper.assertTrue(skills().castMissile(guardian, false) == SkillAnswer.WRONG_CLASS,
                            "missile d'un Gardien");
                    guardian.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MAGE_STAFF.get()));
                    helper.assertTrue(!ModItems.MAGE_STAFF.get().use(helper.getLevel(), guardian,
                            InteractionHand.MAIN_HAND).getResult().consumesAction(), "bâton accepté pour un Gardien");
                    helper.assertTrue(count(guardian, MISSILE, SkillFx.CAST) == 0, "message envoyé au Gardien");
                    runs.leave(guardian, LeaveReason.QUIT);
                })
                .thenSucceed();
    }

    /**
     * Coups du marteau : chaque coup part aux joueurs proches de la partie (pas aux autres, pas au-delà de la
     * portée), limité en fréquence ; le 3e coup plein ajoute le bonus de la classe, validé par le serveur.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "weapons")
    public static void comboAnimationReachesNearbyPlayers(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer host = player(helper, runs, GUARDIAN);
        ServerPlayer ally = player(helper, runs, ENGINEER);
        ServerPlayer outsider = player(helper, runs, MAGE);
        helper.assertTrue(runs.create(host, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.join(ally, host.getUUID()).ok(), "rejoindre refusé");
        helper.assertTrue(runs.start(host).ok(), "lancement refusé");
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(host) && runs.isInside(ally), "pas entrés"))
                .thenExecute(() -> {
                    ally.moveTo(host.getX() + 1, host.getY(), host.getZ());
                    outsider.moveTo(host.getX() - 1, host.getY(), host.getZ());
                    zombie.set(zombie(helper, host.position()));
                    helper.assertTrue(host.getMainHandItem().is(ModItems.GUARDIAN_HAMMER.get()), "marteau non tenu");
                    helper.assertTrue(skills().meleeHit(host, zombie.get(), 1f) == 0, "premier coup");
                    helper.assertTrue(skills().meleeHit(host, zombie.get(), 1f) == 1, "deuxième coup");
                    helper.assertTrue(count(ally, HAMMER, 0) == 1, "coup non annoncé à l'allié");
                    helper.assertTrue(count(host, HAMMER, 0) == 1, "coup non annoncé au lanceur");
                    helper.assertTrue(count(outsider, HAMMER, -1) == 0, "coup annoncé hors partie");
                    // Même tick : la limite de fréquence retient le second message.
                    helper.assertTrue(count(ally, HAMMER, -1) == 1, "limite de fréquence ignorée");
                    helper.assertTrue(skills().takeComboBonus(host, zombie.get()) == 0, "bonus avant le 3e coup");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    ally.moveTo(host.getX() + FxSender.RANGE + 8, host.getY(), host.getZ());
                    helper.assertTrue(skills().meleeHit(host, zombie.get(), 1f) == 2, "troisième coup");
                    helper.assertTrue(count(host, HAMMER, 2 | Combos.FINISHER) == 1, "coup final non marqué");
                    helper.assertTrue(count(ally, HAMMER, -1) == 1, "coup annoncé hors de portée");
                    float before = zombie.get().getHealth();
                    zombie.get().hurt(host.damageSources().playerAttack(host), 1f);
                    float dealt = before - zombie.get().getHealth();
                    helper.assertTrue(dealt > 3, "bonus du coup final absent : " + dealt);
                    // Coup trop faible : la série recommence, sans bonus.
                    helper.assertTrue(skills().meleeHit(host, zombie.get(), 0.3f) == 0, "coup faible compté");
                    runs.leave(ally, LeaveReason.QUIT);
                    runs.leave(host, LeaveReason.QUIT);
                    helper.assertTrue(skills().meleeHit(host, zombie.get(), 1f) == -1, "coup compté hors partie");
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    /** Messages {@code effect} reçus par le joueur, de cette phase ({@code -1} : toutes). */
    private static int count(ServerPlayer player, String effect, int phase) {
        int count = 0;
        for (CustomPacketPayload sent : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (sent instanceof SkillFx fx && fx.effectId().equals(effect) && (phase < 0 || fx.phase() == phase)) {
                count++;
            }
        }
        return count;
    }

    private static Zombie zombie(GameTestHelper helper, Vec3 at) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(zombie != null, "zombie non créé");
        zombie.moveTo(at.x, at.y, at.z, 0, 0);
        zombie.setNoAi(true);
        // Sinon disparaît dès qu'un joueur factice d'un autre test est le plus proche (à plus de 128 blocs).
        zombie.setPersistenceRequired();
        zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 600));
        helper.assertTrue(helper.getLevel().addFreshEntity(zombie), "zombie refusé");
        return zombie;
    }

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        return runs;
    }

    private static SkillService skills() {
        return ArcadiaDungeon.skills();
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs, String classId) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "wp_" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, classId).ok(), "classe refusée");
        return player;
    }

    private static void start(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
    }
}
