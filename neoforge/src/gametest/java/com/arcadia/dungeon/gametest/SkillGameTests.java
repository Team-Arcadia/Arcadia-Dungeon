package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.TurretEntity;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.skill.SkillAnswer;
import com.arcadia.dungeon.skill.SkillEvents;
import com.arcadia.dungeon.skill.SkillService;
import com.arcadia.dungeon.skill.SkillState;
import com.arcadia.dungeon.skill.Turrets;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Compétences : kit et stats, énergie et recharges, les 6 effets actifs, les 3 passifs, nettoyage. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SkillGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 64 * InstanceSlots.SPACING);
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String ENGINEER = "arcadia_dungeon:engineer";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();

    // ---------------------------------------------------------------- kit, stats, conditions

    /** Entrée : kit de classe et PV du niveau ; sortie : aucun modificateur ne reste. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void kitAndStatsAppliedThenRemoved(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, GUARDIAN);
        // 100 XP : niveau 2, soit 26 + 2 PV.
        ProfileStore.get(player.server).update(player.getUUID(), progress -> progress.addXp(GUARDIAN, 100));
        start(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    helper.assertTrue(player.getInventory().getItem(0).is(ModItems.GUARDIAN_HAMMER.get()), "marteau du kit absent");
                    helper.assertTrue(player.getInventory().getItem(40).is(ModItems.GUARDIAN_BULWARK.get()), "rempart du kit absent");
                    helper.assertTrue(player.getInventory().getItem(39).is(Items.IRON_HELMET), "casque du kit absent");
                    helper.assertTrue(player.getInventory().getItem(8).getCount() == 16, "pain du kit absent");
                    helper.assertTrue(Math.abs(player.getMaxHealth() - 28) < 0.01, "PV de niveau : " + player.getMaxHealth());
                    helper.assertTrue(player.getHealth() == player.getMaxHealth(), "PV non remplis");
                    helper.assertTrue(state(player).level() == 2, "niveau de classe");
                    helper.assertTrue(state(player).maxEnergy() == 102, "énergie de niveau");
                    helper.assertTrue(runs.leave(player, LeaveReason.QUIT).ok(), "départ refusé");
                    helper.assertTrue(!SkillService.hasStats(player), "modificateur resté après la sortie");
                    helper.assertTrue(Math.abs(player.getMaxHealth() - 20) < 0.01, "PV max non rendus");
                    helper.assertTrue(skills().state(player.getUUID()).isEmpty(), "état de compétence resté");
                    helper.assertTrue(skills().use(player, 0) == SkillAnswer.NOT_ACTIVE, "compétence hors partie");
                })
                .thenSucceed();
    }

    /** Chaque classe reçoit son arme du mod en main, d'un seul exemplaire, et la perd à la sortie. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void eachClassKitGivesItsItem(GameTestHelper helper) {
        RunManager runs = runs(helper);
        var sequence = helper.startSequence();
        for (String[] pair : new String[][] {{GUARDIAN, "guardian_hammer"}, {MAGE, "mage_staff"},
                {ENGINEER, "engineer_wrench"}, {"arcadia_dungeon:hunter", "hunter_bow"}}) {
            AtomicReference<ServerPlayer> player = new AtomicReference<>();
            sequence = sequence
                    .thenExecute(() -> {
                        player.set(player(helper, runs, pair[0]));
                        start(helper, runs, player.get());
                    })
                    .thenWaitUntil(() -> inside(helper, runs, player.get()))
                    .thenExecute(() -> {
                        var stack = player.get().getInventory().getItem(0);
                        helper.assertTrue(stack.is(net.minecraft.core.registries.BuiltInRegistries.ITEM
                                .get(ArcadiaDungeon.id(pair[1]))), pair[0] + " : " + pair[1] + " absent, " + stack);
                        helper.assertTrue(stack.getCount() == 1 && stack.getMaxStackSize() == 1, "pile de l'arme");
                        helper.assertTrue(ModItems.ALL.stream().anyMatch(item -> stack.is(item.get())), "objet hors du mod");
                        if (pair[0].equals(GUARDIAN)) {
                            helper.assertTrue(player.get().getOffhandItem().is(ModItems.GUARDIAN_BULWARK.get()),
                                    "rempart absent en main secondaire");
                            helper.assertTrue(player.get().getOffhandItem().canPerformAction(
                                    net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK), "le rempart ne bloque pas");
                        }
                        helper.assertTrue(runs.leave(player.get(), LeaveReason.QUIT).ok(), "départ refusé");
                        for (var item : ModItems.ALL) {
                            helper.assertTrue(!player.get().getInventory().hasAnyMatching(s -> s.is(item.get())),
                                    "objet du mod resté après la sortie : " + item.getId());
                        }
                    });
        }
        sequence.thenSucceed();
    }

    /** Hors partie active : refus ; énergie dépensée, recharge, manque d'énergie, emplacement invalide. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void energyAndCooldowns(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, GUARDIAN);
        helper.assertTrue(skills().use(player, 1) == SkillAnswer.NOT_ACTIVE, "compétence hors partie");
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(skills().use(player, 1) == SkillAnswer.NOT_ACTIVE, "compétence au lobby");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    SkillState state = state(player);
                    helper.assertTrue(skills().use(player, 2) == SkillAnswer.BAD_SLOT, "emplacement 2 accepté");
                    helper.assertTrue(skills().use(player, 1).ok(), "ward refusé");
                    helper.assertTrue(Math.abs(state.energy() - 55) < 0.01, "coût non payé : " + state.energy());
                    helper.assertTrue(state.cooldown(1) == 400, "recharge : " + state.cooldown(1));
                    helper.assertTrue(skills().use(player, 1) == SkillAnswer.COOLDOWN, "recharge ignorée");
                    state.resetCooldowns();
                    state.setEnergy(10);
                    helper.assertTrue(skills().use(player, 1) == SkillAnswer.NO_ENERGY, "énergie ignorée");
                    runs.onDeath(player);
                    helper.assertTrue(skills().use(player, 0) == SkillAnswer.NOT_ACTIVE, "compétence à terre");
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "pas encore réapparu"))
                .thenExecute(() -> runs.leave(player, LeaveReason.QUIT))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- effets actifs

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void chargeDamagesAsPlayer(GameTestHelper helper) {
        hitsZombie(helper, GUARDIAN, 0, zombie -> true);
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void boltDamagesAsPlayer(GameTestHelper helper) {
        hitsZombie(helper, MAGE, 0, zombie -> true);
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void slowBombDamagesAndSlows(GameTestHelper helper) {
        hitsZombie(helper, ENGINEER, 1, zombie -> zombie.hasEffect(MobEffects.MOVEMENT_SLOWDOWN));
    }

    /** Ward : résistance au lanceur et à l'allié proche. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void wardProtectsAllies(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer host = player(helper, runs, GUARDIAN);
        ServerPlayer ally = player(helper, runs, MAGE);
        helper.assertTrue(runs.create(host, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.join(ally, host.getUUID()).ok(), "rejoindre refusé");
        helper.assertTrue(runs.start(host).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(host) && runs.isInside(ally), "pas entrés"))
                .thenExecute(() -> {
                    ally.moveTo(host.getX() + 1, host.getY(), host.getZ());
                    helper.assertTrue(skills().use(host, 1).ok(), "ward refusé");
                    helper.assertTrue(host.hasEffect(MobEffects.DAMAGE_RESISTANCE), "lanceur sans résistance");
                    helper.assertTrue(ally.hasEffect(MobEffects.DAMAGE_RESISTANCE), "allié sans résistance");
                    // Pas de dégâts entre alliés, même attribués au joueur.
                    helper.assertTrue(SkillEvents.isFriendlyFire(skills(), ally,
                            host.damageSources().playerAttack(host)), "dégâts entre alliés permis");
                    helper.assertTrue(!SkillEvents.isFriendlyFire(skills(), ally,
                            host.damageSources().generic()), "dégâts sans attaquant bloqués");
                    runs.leave(ally, LeaveReason.QUIT);
                    helper.assertTrue(!SkillEvents.isFriendlyFire(skills(), ally,
                            host.damageSources().playerAttack(host)), "hors partie, dégâts bloqués");
                    runs.leave(host, LeaveReason.QUIT);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void healingCircleHeals(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE);
        start(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    player.setHealth(4);
                    helper.assertTrue(skills().use(player, 1).ok(), "soin refusé");
                    helper.assertTrue(Math.abs(player.getHealth() - 12) < 0.01, "soin : " + player.getHealth());
                    runs.leave(player, LeaveReason.QUIT);
                })
                .thenSucceed();
    }

    /** Tourelle : posée, tire au nom du joueur, retirée en fin de partie. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void turretShootsThenIsRemoved(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, ENGINEER);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        AtomicReference<RunInstance> run = new AtomicReference<>();
        AtomicReference<List<Entity>> placed = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    run.set(runs.runOf(player.getUUID()).orElseThrow());
                    zombie.set(zombie(helper, player));
                    helper.assertTrue(skills().use(player, 0).ok(), "tourelle refusée");
                    placed.set(skills().turrets().of(run.get()));
                    helper.assertTrue(placed.get().size() == 1, "tourelle absente");
                    assertTurretEntity(helper, player, placed.get().get(0));
                    // Tinker : 25 s réduites de 20 %.
                    helper.assertTrue(state(player).cooldown(0) == 400, "tinker : " + state(player).cooldown(0));
                })
                .thenWaitUntil(() -> helper.assertTrue(zombie.get().getLastHurtByMob() == player, "tourelle muette"))
                .thenExecute(() -> {
                    helper.assertTrue(runs.forceVictory(player.getUUID()), "victoire refusée");
                    helper.assertTrue(skills().turrets().of(run.get()).isEmpty(), "tourelle suivie après la fin");
                    helper.assertTrue(placed.get().get(0).isRemoved(), "tourelle restée dans le monde");
                    helper.assertTrue(!SkillService.hasStats(player), "modificateur resté après la victoire");
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    /** Tourelle : elle ne vise qu'une cible en vue ; un mur plein entre le canon et le mob bloque le tir. */
    @GameTest(template = "empty", batch = "skills")
    public static void turretNeedsLineOfSight(GameTestHelper helper) {
        Zombie gun = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 0));
        Zombie target = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 5));
        gun.setNoAi(true);
        target.setNoAi(true);
        helper.assertTrue(Turrets.sees(gun, target), "cible en vue refusée");
        for (int x = 0; x <= 2; x++) {
            for (int y = 1; y <= 6; y++) {
                helper.setBlock(new BlockPos(x, y, 3), Blocks.STONE);
            }
        }
        helper.assertTrue(!Turrets.sees(gun, target), "tir à travers un mur");
        for (int x = 0; x <= 2; x++) {
            for (int y = 1; y <= 6; y++) {
                helper.setBlock(new BlockPos(x, y, 3), Blocks.AIR);
            }
        }
        gun.discard();
        target.discard();
        helper.succeed();
    }

    /** Tourelle : entité du mod, blesse un mob, puis se replie et disparaît seule à la fin de sa durée. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void turretExpiresAndDisappears(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, ENGINEER);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        AtomicReference<RunInstance> run = new AtomicReference<>();
        AtomicReference<Entity> placed = new AtomicReference<>();
        AtomicInteger age = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    run.set(runs.runOf(player.getUUID()).orElseThrow());
                    zombie.set(zombie(helper, player));
                    zombie.get().getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                    zombie.get().setHealth(1000);
                    helper.assertTrue(skills().use(player, 0).ok(), "tourelle refusée");
                    List<Entity> turrets = skills().turrets().of(run.get());
                    helper.assertTrue(turrets.size() == 1, "tourelle absente");
                    placed.set(turrets.get(0));
                    assertTurretEntity(helper, player, placed.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(zombie.get().getHealth() < 1000
                        && zombie.get().getLastHurtByMob() == player, "tourelle muette"))
                .thenExecute(() -> {
                    TurretEntity turret = (TurretEntity) placed.get();
                    helper.assertTrue(!turret.hurt(player.damageSources().playerAttack(player), 100),
                            "tourelle blessée par son poseur");
                    helper.assertTrue(!turret.shouldBeSaved(), "tourelle sauvegardée avec le monde");
                })
                .thenWaitUntil(() -> {
                    age.set(placed.get().tickCount);
                    helper.assertTrue(placed.get().isRemoved(), "tourelle toujours là");
                })
                .thenExecute(() -> {
                    // 15 s de tir, puis le repli : ni avant, ni bien après.
                    helper.assertTrue(age.get() >= 300 && age.get() <= 300 + TurretEntity.FOLD_TICKS + 5,
                            "durée de vie : " + age.get());
                    helper.assertTrue(skills().turrets().of(run.get()).isEmpty(), "tourelle suivie après sa fin");
                    helper.assertTrue(runs.runOf(player.getUUID()).isPresent(), "partie arrêtée");
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    private static void assertTurretEntity(GameTestHelper helper, ServerPlayer player, Entity turret) {
        helper.assertTrue(turret.getType() == ModEntities.TURRET.get(), "type : " + turret.getType());
        helper.assertTrue(turret.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(4)).isEmpty(),
                "porte-armure posé");
        helper.assertTrue(!turret.isPickable() && !turret.isPushable(), "tourelle gênante");
    }

    // ---------------------------------------------------------------- passifs

    /** Sturdy : armure et résistance au recul en plus, retirées à la sortie. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void sturdyAddsArmorAndKnockback(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, GUARDIAN);
        start(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    var armor = player.getAttribute(Attributes.ARMOR);
                    var knockback = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
                    helper.assertTrue(armor.hasModifier(SkillService.ARMOR)
                            && armor.getModifier(SkillService.ARMOR).amount() == 4, "armure de sturdy");
                    helper.assertTrue(Math.abs(knockback.getValue() - 0.4) < 0.01, "recul : " + knockback.getValue());
                    runs.leave(player, LeaveReason.QUIT);
                    helper.assertTrue(!armor.hasModifier(SkillService.ARMOR) && knockback.getValue() < 0.01,
                            "sturdy resté après la sortie");
                })
                .thenSucceed();
    }

    /** Focus : 6 énergie/s × 1,5 = 9 par seconde. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills")
    public static void focusRegeneratesFaster(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE);
        start(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> state(player).setEnergy(0))
                .thenIdle(20)
                .thenExecute(() -> {
                    double energy = state(player).energy();
                    helper.assertTrue(energy > 8 && energy < 10, "focus : " + energy);
                    runs.leave(player, LeaveReason.QUIT);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private interface Check {
        boolean test(Zombie zombie);
    }

    /** Une compétence qui touche un zombie collé au joueur : dégâts attribués au joueur. */
    /**
     * Action composée liée à une compétence en remplacement (lot FX3) : le soin codé ne joue plus, l'action frappe
     * l'ennemi de la partie au nom du joueur ; retirée, plus rien n'est lié.
     */
    // Lot à part : la liaison publiée est globale et remplacerait le soin des autres tests du lot « skills ».
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "skills_bound")
    public static void boundActionReplacesSkill(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, MAGE);
        start(helper, runs, player);
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AnimTestKit.service();
        String id = com.arcadia.dungeon.core.fx.FxEffectLimits.action("t4_heal_swap");
        byte[] json = ("{\"schema_version\": 1, \"length\": 6, \"hits\": [{\"t\": 1, \"form\": \"circle\","
                + " \"range\": 4, \"amount\": 3}], \"binds\": [{\"hook\": \"skill:healing_circle\","
                + " \"mode\": \"replace\"}]}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        com.arcadia.dungeon.model.FxService fx = com.arcadia.dungeon.model.ModelSetup.service().fx();
        helper.assertTrue(fx.publish(server, "test", id, json).isEmpty(), "action refusée");
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    zombie.set(zombie(helper, player));
                    player.setHealth(4);
                    helper.assertTrue(skills().use(player, 1).ok(), "soin refusé");
                    helper.assertTrue(Math.abs(player.getHealth() - 4) < 0.01, "le soin codé a joué");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(zombie.get().getHealth() < zombie.get().getMaxHealth(), "ennemi pas frappé");
                    helper.assertTrue(zombie.get().getLastHurtByMob() == player, "dégâts non attribués au joueur");
                    helper.assertTrue(fx.reset(server, "test", id), "retrait refusé");
                    helper.assertTrue(com.arcadia.dungeon.skill.Actions.get("t4_heal_swap") == null, "action restée");
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    private static void hitsZombie(GameTestHelper helper, String classId, int slot, Check extra) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, classId);
        start(helper, runs, player);
        AtomicReference<Zombie> zombie = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> inside(helper, runs, player))
                .thenExecute(() -> {
                    zombie.set(zombie(helper, player));
                    float before = zombie.get().getHealth();
                    helper.assertTrue(skills().use(player, slot).ok(), "compétence refusée");
                    helper.assertTrue(zombie.get().getHealth() < before, "aucun dégât");
                    helper.assertTrue(zombie.get().getLastHurtByMob() == player, "dégâts non attribués au joueur");
                    helper.assertTrue(extra.test(zombie.get()), "effet secondaire absent");
                    runs.leave(player, LeaveReason.QUIT);
                    zombie.get().discard();
                })
                .thenSucceed();
    }

    private static Zombie zombie(GameTestHelper helper, ServerPlayer player) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(zombie != null, "zombie non créé");
        zombie.moveTo(player.getX(), player.getY(), player.getZ(), 0, 0);
        zombie.setNoAi(true);
        zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 600));
        helper.assertTrue(helper.getLevel().addFreshEntity(zombie), "zombie refusé");
        return zombie;
    }

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    private static SkillService skills() {
        return ArcadiaDungeon.skills();
    }

    private static SkillState state(ServerPlayer player) {
        return skills().state(player.getUUID()).orElseThrow();
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs, String classId) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "sk_" + NAMES.incrementAndGet()));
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

    private static void inside(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.isInside(player), "pas encore dans le donjon");
    }
}
