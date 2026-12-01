package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.item.HunterBowItem;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.net.FamiliarCommand;
import com.arcadia.dungeon.net.NetServer.NetAnswer;
import com.arcadia.dungeon.net.TalentAction;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.skill.Familiars;
import com.arcadia.dungeon.skill.SkillAnswer;
import com.arcadia.dungeon.skill.SkillService;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Chasseur : familier posé à l'entrée, qui suit, chasse la cible de son maître, obéit (attaque, rappel), revient
 * après sa chute et disparaît en fin de partie comme à la déconnexion ; pluie de flèches, bond, marque, flèches de
 * l'arc ; talents du familier.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HunterGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 520 * InstanceSlots.SPACING);
    private static final String HUNTER = "arcadia_dungeon:hunter";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();

    /** Entrée : un familier près du maître ; distancé, il le rejoint ; à la victoire, plus aucune entité. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void familiarSpawnsFollowsAndIsRemovedAtEnd(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        start(helper, runs, player);
        AtomicReference<FamiliarEntity> pet = new AtomicReference<>();
        AtomicReference<RunInstance> run = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    run.set(runs.runOf(player.getUUID()).orElseThrow());
                    pet.set(familiars().of(player.getUUID()));
                    helper.assertTrue(pet.get() != null && pet.get().isAlive(), "familier absent");
                    helper.assertTrue(pet.get().getType() == ModEntities.FAMILIAR.get(), "mauvais type");
                    helper.assertTrue(pet.get().distanceTo(player) < 4, "familier loin : " + pet.get().distanceTo(player));
                    helper.assertTrue(Math.abs(pet.get().getMaxHealth() - 24) < 1e-3, "PV : " + pet.get().getMaxHealth());
                    helper.assertTrue(familiars().count(run.get()) == 1, "familiers : " + familiars().count(run.get()));
                    helper.assertTrue(player.getInventory().getItem(0).is(ModItems.HUNTER_BOW.get()), "arc absent");
                    player.teleportTo(player.getX() + 24, player.getY(), player.getZ());
                })
                .thenWaitUntil(() -> helper.assertTrue(pet.get().distanceTo(player) < 4,
                        "familier distancé : " + pet.get().distanceTo(player)))
                .thenExecute(() -> {
                    helper.assertTrue(runs.forceVictory(player.getUUID()), "victoire refusée");
                    helper.assertTrue(pet.get().isRemoved(), "familier resté dans le monde");
                    helper.assertTrue(familiars().of(player.getUUID()) == null && !familiars().has(player.getUUID()),
                            "familier suivi après la fin");
                    helper.assertTrue(helper.getLevel().getEntities(ModEntities.FAMILIAR.get(),
                            e -> true).stream().noneMatch(e -> e.isAlive() && !e.isRemoved()
                            && e.distanceTo(player) < 64), "entité de familier restée");
                })
                .thenSucceed();
    }

    /** Le maître frappe un mob : le familier s'y met et le mord (dégâts attribués au maître). */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void familiarAttacksTheStruckTarget(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        AtomicReference<Float> afterHit = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    zombie.set(zombie(helper, player, 3));
                    zombie.get().hurt(player.damageSources().playerAttack(player), 1);
                    afterHit.set(zombie.get().getHealth());
                    helper.assertTrue(familiars().target(player.getUUID()) == null
                            || familiars().target(player.getUUID()) == zombie.get(), "autre cible");
                })
                .thenWaitUntil(() -> helper.assertTrue(zombie.get().getHealth() < afterHit.get(),
                        "le familier n'a pas mordu : " + zombie.get().getHealth()))
                .thenExecute(() -> {
                    helper.assertTrue(familiars().target(player.getUUID()) == zombie.get(), "cible du familier");
                    helper.assertTrue(zombie.get().getLastHurtByMob() == player, "morsure non attribuée au maître");
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    /**
     * Morsure : source propre au familier (maître en cause), jamais bloquée par l'invulnérabilité laissée par un coup
     * du maître, et sans en déclencher une nouvelle.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void biteIgnoresAndLeavesNoInvulnerability(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        AtomicReference<Float> health = new AtomicReference<>();
        AtomicReference<Integer> afterBite = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    zombie.set(zombie(helper, player, 3));
                    tough(zombie.get());
                    // Gros coup du maître : 20 ticks d'invulnérabilité, à battre de plus de 50 points.
                    zombie.get().hurt(player.damageSources().playerAttack(player), 50);
                    health.set(zombie.get().getHealth());
                })
                // Le maître frappe sans cesse : l'invulnérabilité reste pleine, la morsure passe quand même.
                .thenWaitUntil(() -> {
                    if (zombie.get().getHealth() >= health.get()) {
                        zombie.get().invulnerableTime = 20;
                        throw new net.minecraft.gametest.framework.GameTestAssertException("pas encore mordu");
                    }
                    health.set(zombie.get().getHealth());
                })
                // Sans coup du maître : la morsure ne laisse aucune invulnérabilité derrière elle.
                .thenWaitUntil(() -> {
                    if (zombie.get().getHealth() >= health.get()) {
                        zombie.get().invulnerableTime = 0;
                        throw new net.minecraft.gametest.framework.GameTestAssertException("pas encore mordu");
                    }
                    afterBite.set(zombie.get().invulnerableTime);
                })
                .thenExecute(() -> {
                    helper.assertTrue(afterBite.get() == 0, "invulnérabilité après la morsure : " + afterBite.get());
                    helper.assertTrue(zombie.get().getLastDamageSource() != null
                            && Familiars.isBite(zombie.get().getLastDamageSource()), "source de la morsure");
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    /** Ordres : hors partie refusé ; rappel ; attaque du mob visé ; rien de visé ; payload validé et limité. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void familiarObeysCommands(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        helper.assertTrue(skills().commandFamiliar(player, false) == Familiars.Answer.NOT_ACTIVE, "ordre hors partie");
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    helper.assertTrue(skills().commandFamiliar(player, false) == Familiars.Answer.NO_TARGET,
                            "attaque sans cible");
                    helper.assertTrue(skills().commandFamiliar(player, true) == Familiars.Answer.OK, "rappel refusé");
                    helper.assertTrue(familiars().of(player.getUUID()).isRecalled(), "rappel non signalé");
                    zombie.set(zombie(helper, player, 4));
                    player.lookAt(EntityAnchorArgument.Anchor.EYES, zombie.get().getEyePosition());
                    helper.assertTrue(skills().commandFamiliar(player, false) == Familiars.Answer.OK, "attaque refusée");
                    helper.assertTrue(!familiars().of(player.getUUID()).isRecalled(), "toujours rappelé");
                    helper.assertTrue(ArcadiaDungeon.net().onFamiliarCommand(player, new FamiliarCommand(7))
                            == NetAnswer.INVALID, "ordre inconnu accepté");
                    helper.assertTrue(ArcadiaDungeon.net().onFamiliarCommand(player,
                            new FamiliarCommand(FamiliarCommand.ATTACK)) == NetAnswer.RATE_LIMITED, "pas de limite");
                })
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(familiars().target(player.getUUID()) == zombie.get(),
                        "cible ordonnée ignorée"))
                .thenExecute(() -> {
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    /** Tombé : le bond est refusé, puis le familier revient après le délai du passif, neuf et plein de vie. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void familiarComesBackAfterFalling(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        start(helper, runs, player);
        AtomicReference<FamiliarEntity> first = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    first.set(familiars().of(player.getUUID()));
                    first.get().hurt(helper.getLevel().damageSources().generic(), 1000);
                    helper.assertTrue(!first.get().isAlive(), "familier toujours vivant");
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    helper.assertTrue(familiars().of(player.getUUID()) == null, "familier tombé encore suivi");
                    int left = familiars().respawnLeft(player.getUUID());
                    helper.assertTrue(left > 380 && left <= 400, "délai de retour : " + left);
                    helper.assertTrue(skills().use(player, 1) == SkillAnswer.NO_FAMILIAR, "bond sans familier");
                })
                .thenWaitUntil(() -> helper.assertTrue(familiars().of(player.getUUID()) != null, "pas revenu"))
                .thenExecute(() -> {
                    FamiliarEntity again = familiars().of(player.getUUID());
                    helper.assertTrue(again != first.get() && again.getHealth() == again.getMaxHealth(), "retour");
                    helper.assertTrue(first.get().isRemoved() || !first.get().isAlive(), "ancien corps vivant");
                    runs.leave(player, LeaveReason.QUIT);
                    helper.assertTrue(again.isRemoved(), "familier resté après le départ");
                })
                .thenSucceed();
    }

    /** Déconnexion du maître : son familier part avec lui. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void familiarRemovedOnDisconnect(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        start(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    FamiliarEntity pet = familiars().of(player.getUUID());
                    helper.assertTrue(pet != null, "familier absent");
                    runs.onLogout(player);
                    helper.assertTrue(pet.isRemoved(), "familier resté après la déconnexion");
                    helper.assertTrue(!familiars().has(player.getUUID()), "familier encore suivi");
                })
                .thenSucceed();
    }

    /** Pluie de flèches : dégâts au joueur et ralentissement ; bond : morsure, entrave, cible du familier. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void volleyAndPounceHitAndHobble(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    zombie.set(zombie(helper, player, 0));
                    tough(zombie.get());
                    float before = zombie.get().getHealth();
                    helper.assertTrue(skills().use(player, 0).ok(), "pluie refusée");
                    helper.assertTrue(zombie.get().getHealth() < before, "pluie sans dégâts");
                    helper.assertTrue(zombie.get().getLastHurtByMob() == player, "dégâts non attribués");
                    helper.assertTrue(zombie.get().hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "pas d'entrave");
                    zombie.get().removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    zombie.get().invulnerableTime = 0;
                    before = zombie.get().getHealth();
                    helper.assertTrue(skills().use(player, 1).ok(), "bond refusé");
                    helper.assertTrue(zombie.get().getHealth() < before, "bond sans morsure");
                    helper.assertTrue(zombie.get().hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "bond sans entrave");
                    helper.assertTrue(familiars().of(player.getUUID()).distanceTo(zombie.get()) < 2.5,
                            "familier resté loin");
                    zombie.get().discard();
                    helper.assertTrue(skills().use(player, 1) == SkillAnswer.COOLDOWN, "bond sans recharge");
                    runs.leave(player, LeaveReason.QUIT);
                })
                .thenSucceed();
    }

    /** Flèche de l'arc : dégâts du joueur ; le familier prend la cible touchée. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void bowArrowHitsAndCallsTheFamiliar(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 1);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    zombie.set(zombie(helper, player, 4));
                    tough(zombie.get());
                    player.lookAt(EntityAnchorArgument.Anchor.EYES, zombie.get().getEyePosition());
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.HUNTER_BOW.get()));
                    HunterBowItem bow = ModItems.HUNTER_BOW.get();
                    helper.assertTrue(bow.release(player, 25).ok(), "tir chargé refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(zombie.get().getLastHurtByMob() == player, "flèche perdue"))
                .thenExecute(() -> {
                    helper.assertTrue(familiars().target(player.getUUID()) == zombie.get(), "familier pas appelé");
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    /**
     * Talents : la marque se débloque et amplifie les dégâts du groupe sur la cible ; cœur lié et crocs affûtés
     * renforcent le familier, remontage rapide raccourcit son retour.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "hunter")
    public static void talentsMarkAndFamiliarUpgrades(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, 8);
        for (String node : List.of("keen_eye", "bonded_core", "bonded_core", "swift_rebuild", "fletching",
                "hunters_mark")) {
            helper.assertTrue(ArcadiaDungeon.talents().act(player, new TalentAction(TalentAction.BUY, node, 0)).ok(),
                    "achat refusé : " + node);
        }
        helper.assertTrue(ArcadiaDungeon.talents().act(player, new TalentAction(TalentAction.ASSIGN, "mark", 0)).ok(),
                "marque non placée");
        start(helper, runs, player);
        AtomicReference<Zombie> marked = new AtomicReference<>();
        AtomicReference<Zombie> plain = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    FamiliarEntity pet = familiars().of(player.getUUID());
                    helper.assertTrue(Math.abs(pet.getMaxHealth() - 24 * 1.3) < 1e-3, "PV du familier : "
                            + pet.getMaxHealth());
                    helper.assertTrue(familiars().respawnTotal(player.getUUID()) == Math.round(400 * 0.85),
                            "retour : " + familiars().respawnTotal(player.getUUID()));
                    helper.assertTrue(skills().use(player, 0) == SkillAnswer.NO_TARGET, "marque sans cible");
                    marked.set(zombie(helper, player, 0));
                    plain.set(zombie(helper, player, 6));
                    tough(marked.get());
                    tough(plain.get());
                    helper.assertTrue(skills().use(player, 0).ok(), "marque refusée");
                    helper.assertTrue(marked.get().hasEffect(MobEffects.GLOWING), "cible non marquée");
                    helper.assertTrue(familiars().target(player.getUUID()) == null
                            || familiars().target(player.getUUID()) == marked.get(), "familier ailleurs");
                    // Plus petit de plusieurs coups : le critique d'Œil perçant (tirage aléatoire) ne fausse rien.
                    float onMarked = smallestHit(marked.get(), player);
                    float onPlain = smallestHit(plain.get(), player);
                    helper.assertTrue(onMarked > onPlain * 1.2f, "marque sans effet : " + onMarked + " / " + onPlain);
                    runs.leave(player, LeaveReason.QUIT);
                    marked.get().discard();
                    plain.get().discard();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private static Familiars familiars() {
        return skills().familiars();
    }

    private static SkillService skills() {
        return ArcadiaDungeon.skills();
    }

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs, int level) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "hu_" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, HUNTER).ok(), "classe refusée");
        ProfileStore.get(player.server).update(player.getUUID(), progress -> progress.addXp(HUNTER,
                Math.max(0, Levels.threshold(level) - progress.xp(HUNTER))));
        return player;
    }

    private static void start(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
    }

    private static void inside(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.isInside(player), "pas encore dans le donjon");
    }

    /** Zombie immobile, {@code ahead} blocs devant le joueur (regard vers +z). */
    private static Zombie zombie(GameTestHelper helper, ServerPlayer player, double ahead) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(zombie != null, "zombie non créé");
        zombie.moveTo(player.getX(), player.getY(), player.getZ() + ahead, 180, 0);
        zombie.setNoAi(true);
        zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 600));
        helper.assertTrue(helper.getLevel().addFreshEntity(zombie), "zombie refusé");
        return zombie;
    }

    private static float smallestHit(Zombie zombie, ServerPlayer player) {
        float smallest = Float.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            zombie.invulnerableTime = 0;
            float before = zombie.getHealth();
            zombie.hurt(player.damageSources().playerAttack(player), 10);
            smallest = Math.min(smallest, before - zombie.getHealth());
        }
        zombie.invulnerableTime = 0;
        return smallest;
    }

    private static void tough(Zombie zombie) {
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        zombie.setHealth(200);
    }
}
