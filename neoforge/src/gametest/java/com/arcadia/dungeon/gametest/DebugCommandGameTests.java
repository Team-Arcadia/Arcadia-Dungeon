package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.command.DebugCommand;
import com.arcadia.dungeon.command.DebugGod;
import com.arcadia.dungeon.core.run.EndReason;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.net.RunHud;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.server.ModPermissions;
import com.arcadia.dungeon.server.ServerSettings;
import com.arcadia.dungeon.world.InstanceSlots;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Commandes de débogage {@code /arcadia_dungeon debug} (docs/MCP.md), {@code -Pgametests=debug} : absentes tant que
 * l'option serveur est éteinte ou sans la permission, refusées hors d'une partie ; en partie, téléportation dans une
 * salle, apparition bornée à 8 ennemis suivis et retirés avec la partie, intro, phase et mort du boss par le chemin
 * normal (victoire et butin), ligne d'état exacte, acte porté par le HUD.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_debug")
@PrefixGameTestTemplate(false)
public final class DebugCommandGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 400 * InstanceSlots.SPACING);
    private static final BlockPos PEAKS_BASE = new BlockPos(-1_000_000, 64, 1_000_000 + 400 * InstanceSlots.SPACING);
    private static final String SANCTUM = "arcadia_dungeon:sanctum";
    private static final String PEAKS = "arcadia_dungeon:peaks";
    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final int TIMEOUT = 14400;
    private static final AtomicInteger NAMES = new AtomicInteger();

    @AfterBatch(batch = "debug_run")
    public static void afterRuns(ServerLevel level) {
        ServerSettings.testDebugCommands(false);
    }

    @AfterBatch(batch = "debug_peaks")
    public static void afterPeaks(ServerLevel level) {
        ServerSettings.testDebugCommands(false);
        ServerSettings.testDebugLoot(false);
    }

    // ---------------------------------------------------------------- verrous

    /** Option éteinte (défaut) : la branche n'existe pour personne, opérateur compris ; rien d'autre ne change. */
    @GameTest(template = "empty", batch = "debug_off")
    public static void optionOffHidesTheCommands(GameTestHelper helper) {
        ServerSettings.testDebugCommands(false);
        helper.assertFalse(ServerSettings.debugCommands(), "option allumée par défaut");
        ServerPlayer player = fake(helper);
        op(player);
        try {
            CommandSourceStack source = player.createCommandSourceStack();
            CommandNode<CommandSourceStack> root = root(player);
            helper.assertTrue(root.getChild("debug") != null, "branche debug non déclarée");
            helper.assertFalse(root.getChild("debug").canUse(source), "debug visible, option éteinte");
            helper.assertFalse(root.getChild("debug").canUse(player.server.createCommandSourceStack()),
                    "debug visible pour la console, option éteinte");
            helper.assertTrue(refused(player, "debug state"), "debug state accepté, option éteinte");
            helper.assertTrue(refused(player, "debug spawn " + SOLDIER + " 1"), "debug spawn accepté, option éteinte");
            helper.assertTrue(refused(player, "debug boss kill"), "debug boss kill accepté, option éteinte");
            // Le reste de la commande du mod ne change pas.
            helper.assertTrue(root.getChild("generate").canUse(source), "generate caché à un opérateur");
            helper.assertTrue(root.getChild("leave").canUse(source), "leave caché");
        } finally {
            deop(player);
        }
        helper.succeed();
    }

    /** Option allumée, sans la permission dédiée : refus ; avec (opérateur par défaut) : la branche apparaît. */
    @GameTest(template = "empty", batch = "debug_permission")
    public static void permissionIsRequired(GameTestHelper helper) {
        ServerSettings.testDebugCommands(true);
        try {
            helper.assertTrue(ModPermissions.ALL.contains(ModPermissions.DEBUG)
                    && ModPermissions.DEBUG.getNodeName().equals("arcadia_dungeon.debug"), "nœud arcadia_dungeon.debug");
            ServerPlayer player = fake(helper);
            CommandNode<CommandSourceStack> debug = root(player).getChild("debug");
            helper.assertFalse(ModPermissions.has(player, ModPermissions.DEBUG), "permission ouverte à tous");
            helper.assertFalse(debug.canUse(player.createCommandSourceStack()), "debug visible sans permission");
            helper.assertTrue(refused(player, "debug state"), "debug state accepté sans permission");
            helper.assertTrue(refused(player, "debug tp room 0"), "debug tp accepté sans permission");
            op(player);
            try {
                helper.assertTrue(debug.canUse(player.createCommandSourceStack()), "debug caché à qui a la permission");
            } finally {
                deop(player);
            }
        } finally {
            ServerSettings.testDebugCommands(false);
        }
        helper.succeed();
    }

    /** Option et permission, mais hors de toute partie : chaque commande refuse et ne fait rien. */
    @GameTest(template = "empty", batch = "debug_outside")
    public static void refusedOutsideARun(GameTestHelper helper) {
        ServerSettings.testDebugCommands(true);
        ServerPlayer player = fake(helper);
        op(player);
        try {
            Vec3 before = player.position();
            helper.assertTrue(run(player, "debug state") == 0, "state hors partie");
            helper.assertTrue(run(player, "debug tp room 0") == 0, "tp hors partie");
            helper.assertTrue(run(player, "debug tp room boss") == 0, "tp boss hors partie");
            helper.assertTrue(run(player, "debug spawn " + SOLDIER + " 2") == 0, "spawn hors partie");
            helper.assertTrue(run(player, "debug boss intro") == 0, "boss intro hors partie");
            helper.assertTrue(run(player, "debug boss phase 2") == 0, "boss phase hors partie");
            helper.assertTrue(run(player, "debug boss kill") == 0, "boss kill hors partie");
            helper.assertTrue(player.position().equals(before), "joueur déplacé hors partie");
        } finally {
            deop(player);
            ServerSettings.testDebugCommands(false);
        }
        helper.succeed();
    }

    /** Déconnexion en mode dieu (audit M-1) : le joueur redevient vulnérable avant sa sauvegarde. */
    @GameTest(template = "empty", batch = "debug_outside")
    public static void godModeDoesNotSurviveLogout(GameTestHelper helper) {
        ServerPlayer player = fake(helper);
        DebugGod.on(player, 0);
        helper.assertTrue(DebugGod.absorbs(player, player.damageSources().generic()), "mode dieu non posé");
        // Le joueur reste une cible : les ennemis doivent continuer à l'attaquer pendant l'essai.
        helper.assertFalse(player.isInvulnerable() || player.getAbilities().invulnerable,
                "mode dieu rend le joueur invulnérable (il ne serait plus une cible)");
        helper.assertFalse(DebugGod.absorbs(player, player.damageSources().fellOutOfWorld()), "le vide est absorbé");
        DebugGod.forget(player);
        helper.assertFalse(DebugGod.active(player.getUUID()), "mode dieu encore actif");
        helper.assertFalse(DebugGod.absorbs(player, player.damageSources().generic()),
                "dégâts encore absorbés après la déconnexion");
        helper.succeed();
    }

    // ---------------------------------------------------------------- en partie

    /** Téléportation par indice, par identifiant de pièce et vers le boss ; ligne d'état exacte. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "debug_run")
    public static void teleportIntoRoomsAndExactState(GameTestHelper helper) {
        Fixture f = start(helper, SANCTUM, BASE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    JsonObject state = state(f);
                    int here = DebugCommand.roomAt(run, f.player.blockPosition());
                    helper.assertTrue(here >= 0 && state.get("room").getAsInt() == here, "salle de départ : " + state);
                    helper.assertTrue(state.get("dungeon").getAsString().equals(SANCTUM)
                            && state.get("seed").getAsString().equals("42"), "donjon ou seed : " + state);
                    helper.assertTrue(state.getAsJsonObject("difficulty").get("health").getAsDouble()
                            == run.definition().difficulty().health(), "difficulté : " + state);
                    helper.assertTrue(state.get("rooms").getAsInt() == pieces(run) && state.get("enemies").getAsInt() == 0
                            && state.get("boss_phase").getAsInt() == 0, "début de partie : " + state);
                    helper.assertTrue(state.get("room_id").getAsString().equals(
                            run.dungeon().orElseThrow().layout().pieces().get(here).definition().id()), "pièce : " + state);
                    helper.assertTrue(run(f.player, "debug state") == 1, "commande state refusée");
                    // Par indice : une salle de combat.
                    int room = f.combat.combatRooms(run).getFirst();
                    helper.assertTrue(run(f.player, "debug tp room " + room) == 1, "tp par indice refusé");
                    helper.assertTrue(box(run, room).isInside(f.player.blockPosition()),
                            "joueur hors de la salle " + room + " : " + f.player.blockPosition());
                    helper.assertTrue(state(f).get("room").getAsInt() == room, "état après tp : " + state(f));
                    // Par identifiant de pièce.
                    String id = run.dungeon().orElseThrow().layout().pieces().get(room).definition().id();
                    int first = DebugCommand.roomIndex(run, f.combat, id);
                    helper.assertTrue(run(f.player, "debug tp room " + id) == 1, "tp par identifiant refusé");
                    helper.assertTrue(box(run, first).isInside(f.player.blockPosition()), "joueur hors de " + id);
                    // Salle inconnue : refus, joueur immobile.
                    Vec3 before = f.player.position();
                    helper.assertTrue(run(f.player, "debug tp room 9999") == 0, "indice hors plan accepté");
                    helper.assertTrue(run(f.player, "debug tp room nulle_part") == 0, "pièce inconnue acceptée");
                    helper.assertTrue(f.player.position().equals(before), "joueur déplacé par un refus");
                    // Vers le boss.
                    helper.assertTrue(run(f.player, "debug tp room boss") == 1, "tp boss refusé");
                    helper.assertTrue(f.combat.bossRoom(run).box().isInside(f.player.blockPosition()), "hors de l'arène");
                    helper.assertTrue(state(f).get("room").getAsInt() == state(f).get("boss_room").getAsInt(),
                            "salle du boss : " + state(f));
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    /** Apparition : ennemis du catalogue seulement, 8 au plus, suivis par la partie et retirés à sa fin. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "debug_run")
    public static void spawnIsBoundedTrackedAndCleaned(GameTestHelper helper) {
        Fixture f = start(helper, SANCTUM, BASE);
        AtomicReference<List<Mob>> spawned = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    helper.assertTrue(f.combat.mobs(run).isEmpty(), "ennemis avant la commande");
                    helper.assertTrue(run(f.player, "debug spawn minecraft:zombie 2") == 0, "ennemi hors catalogue accepté");
                    helper.assertTrue(run(f.player, "debug spawn " + SOLDIER + "_absent 1") == 0, "ennemi inconnu accepté");
                    helper.assertTrue(refused(f.player, "debug spawn " + SOLDIER + " 9"), "9 ennemis acceptés");
                    helper.assertTrue(refused(f.player, "debug spawn " + SOLDIER + " 0"), "0 ennemi accepté");
                    helper.assertTrue(f.combat.mobs(run).isEmpty(), "ennemis apparus par un refus");
                    helper.assertTrue(run(f.player, "debug spawn " + SOLDIER + " " + DebugCommand.MAX_SPAWN)
                            == DebugCommand.MAX_SPAWN, "8 ennemis refusés");
                    List<Mob> mobs = f.combat.mobs(run);
                    helper.assertTrue(mobs.size() == 8, "ennemis suivis : " + mobs.size());
                    for (Mob mob : mobs) {
                        helper.assertTrue(MobSpawner.tokenOf(mob) != null && f.combat.isActive(MobSpawner.tokenOf(mob)),
                                "ennemi sans la marque de la partie");
                        // Option debugLoot éteinte (défaut) : ni butin ni progression de quête.
                        helper.assertTrue(MobSpawner.isLootless(mob)
                                && com.arcadia.dungeon.server.EntityMarks.debugSpawned(mob), "ennemi de débogage avec butin");
                        helper.assertTrue(mob.distanceToSqr(f.player) < 16, "ennemi loin du joueur");
                    }
                    // Sans nombre : un seul.
                    helper.assertTrue(run(f.player, "debug spawn sanctum_soldier") == 1, "espace de noms par défaut");
                    helper.assertTrue(state(f).get("enemies").getAsInt() == 9, "ennemis de l'état : " + state(f));
                    spawned.set(f.combat.mobs(run));
                    f.runs.stop(f.player.getUUID());
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> {
                    helper.assertTrue(spawned.get().size() == 9, "ennemis gardés : " + spawned.get().size());
                    helper.assertTrue(spawned.get().stream().allMatch(Mob::isRemoved), "ennemis non retirés en fin de partie");
                })
                .thenSucceed();
    }

    /**
     * Boss : refus tant qu'il n'est pas là ; intro rejouée, phase forcée, mort par le chemin normal : victoire, mais
     * sans butin ni progression (option {@code debugLoot} éteinte, le défaut).
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "debug_run")
    public static void bossIntroPhaseAndKillGiveANormalVictory(GameTestHelper helper) {
        ServerSettings.testDebugLoot(false);
        Fixture f = start(helper, SANCTUM, BASE);
        AtomicInteger bag = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    bag.set(GearStore.get(f.player.server).bag(f.player.getUUID()).pieces().size());
                    helper.assertTrue(run(f.player, "debug boss kill") == 0, "boss tué avant d'être là");
                    helper.assertTrue(run(f.player, "debug boss intro") == 0, "intro sans boss");
                    helper.assertTrue(run(f.player, "debug boss phase 2") == 0, "phase sans boss");
                    helper.assertTrue(refused(f.player, "debug boss phase 4"), "phase 4 acceptée");
                    helper.assertTrue(f.run().run().result().isEmpty(), "partie finie par un refus");
                    helper.assertTrue(run(f.player, "debug tp room boss") == 1, "tp boss refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.introTicksLeft(f.run()) == 0, "première intro en cours"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    Mob boss = f.combat.boss(run).orElseThrow();
                    helper.assertTrue(boss instanceof RegentEntity, "boss : " + boss.getType());
                    helper.assertTrue(state(f).get("boss_phase").getAsInt() == 1
                            && state(f).get("boss_phases").getAsInt() == 2, "phase 1 sur 2 : " + state(f));
                    helper.assertTrue(run(f.player, "debug boss intro") == 1, "intro refusée");
                    helper.assertTrue(f.combat.introTicksLeft(run) > 0 && boss.isNoAi(), "intro non rejouée");
                    helper.assertTrue(run(f.player, "debug boss phase 3") == 0, "phase 3 d'un boss à deux phases");
                    helper.assertTrue(run(f.player, "debug boss phase 2") == 1, "phase 2 refusée");
                    helper.assertTrue(run.run().bossInPhaseTwo() && ((RegentEntity) boss).inPhaseTwo(),
                            "phase 2 non appliquée");
                    helper.assertTrue(state(f).get("boss_phase").getAsInt() == 2, "phase de l'état : " + state(f));
                    helper.assertTrue(run(f.player, "debug boss phase 1") == 0, "retour en phase 1 accepté");
                    helper.assertTrue(run.run().result().isEmpty(), "partie finie avant la mort du boss");
                    helper.assertTrue(run(f.player, "debug boss kill") == 1, "mort du boss refusée");
                    helper.assertTrue(boss.isDeadOrDying(), "boss encore en vie");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> {
                    RunResult result = f.instance.get().run().result().orElseThrow();
                    helper.assertTrue(result.outcome() == Outcome.VICTORY && result.reason() == EndReason.BOSS_KILLED,
                            "fin : " + result.outcome() + " " + result.reason());
                    helper.assertTrue(result.rewards().containsKey(f.player.getUUID()), "pas d'entrée de résultat");
                    helper.assertTrue(f.instance.get().debugForced(), "partie non marquée « fin forcée »");
                    int now = GearStore.get(f.player.server).bag(f.player.getUUID()).pieces().size();
                    helper.assertTrue(now == bag.get(), "butin donné par une mort forcée : " + bag.get() + " -> " + now);
                })
                .thenSucceed();
    }

    /**
     * Mode dieu et nettoyage (lot L11) : invulnérable après {@code god on}, plus après {@code god off} ni au départ
     * de la partie ; {@code clear} laisse le boss et retire les 3 soldats sans butin ; {@code tp room … safe} nettoie
     * et protège un temps.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "debug_run")
    public static void godModeAndClearKeepTheBoss(GameTestHelper helper) {
        Fixture f = start(helper, SANCTUM, BASE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    helper.assertFalse(DebugGod.active(f.player.getUUID()), "mode dieu avant god");
                    helper.assertTrue(run(f.player, "debug god on") == 1, "god on refusé");
                    float before = f.player.getHealth();
                    f.player.hurt(f.player.damageSources().generic(), 5.0F);
                    helper.assertTrue(DebugGod.active(f.player.getUUID()) && f.player.getHealth() == before,
                            "dégâts non annulés après god on");
                    helper.assertTrue(f.player.canBeSeenAsEnemy(), "le joueur n'est plus une cible en mode dieu");
                    helper.assertTrue(f.run().debugForced(), "partie non marquée faussée par god");
                    helper.assertTrue(run(f.player, "debug god off") == 1, "god off refusé");
                    helper.assertFalse(DebugGod.active(f.player.getUUID()), "encore en mode dieu après god off");
                    helper.assertTrue(run(f.player, "debug tp room boss") == 1, "tp boss refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    helper.assertTrue(run(f.player, "debug spawn " + SOLDIER + " 3") == 3, "3 soldats non apparus");
                    helper.assertTrue(f.combat.liveEnemies(f.run()) == 4, "ennemis : " + f.combat.liveEnemies(f.run()));
                    helper.assertTrue(run(f.player, "debug clear") == 1, "clear refusé");
                    helper.assertTrue(f.combat.liveEnemies(f.run()) == 1, "il reste : " + f.combat.liveEnemies(f.run()));
                    helper.assertFalse(f.combat.boss(f.run()).orElseThrow().isRemoved(), "boss retiré par clear");
                    // Option safe : renforts retirés et protection limitée dans le temps.
                    helper.assertTrue(run(f.player, "debug spawn " + SOLDIER + " 2") == 2, "2 soldats non apparus");
                    helper.assertTrue(run(f.player, "debug tp room 0 safe") == 1, "tp safe refusé");
                    helper.assertTrue(f.combat.liveEnemies(f.run()) == 1, "safe n'a pas nettoyé : "
                            + f.combat.liveEnemies(f.run()));
                    helper.assertTrue(DebugGod.active(f.player.getUUID()), "safe sans protection");
                    // Départ de la partie : le mode tombe.
                    helper.assertTrue(run(f.player, "debug god on") == 1, "god on refusé (2)");
                    f.runs.stop(f.player.getUUID());
                })
                .thenWaitUntil(() -> helper.assertFalse(DebugGod.active(f.player.getUUID()),
                        "mode dieu resté après la partie"))
                .thenExecute(() -> helper.assertFalse(DebugGod.absorbs(f.player, f.player.damageSources().generic()),
                        "dégâts encore absorbés après la partie"))
                .thenSucceed();
    }

    /** Cimes : acte de la salle dans l'état et dans le HUD, pièce par identifiant, troisième phase du champion. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "debug_peaks")
    public static void peaksActInHudAndThirdPhase(GameTestHelper helper) {
        // Option debugLoot allumée : la mort forcée donne le butin réel (essai du butin en développement).
        ServerSettings.testDebugLoot(true);
        Fixture f = start(helper, PEAKS, PEAKS_BASE);
        AtomicInteger bag = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    String start = state(f).get("act").getAsString();
                    helper.assertTrue(!start.isEmpty() && start.equals(DebugCommand.actOf(run,
                            DebugCommand.roomAt(run, f.player.blockPosition()))), "acte de départ : " + state(f));
                    helper.assertTrue(hud(f).act().equals(start), "acte du HUD : " + hud(f).act() + " / " + start);
                    helper.assertTrue(run(f.player, "debug tp room captain_hall") == 1, "tp captain_hall refusé");
                    JsonObject there = state(f);
                    helper.assertTrue(there.get("room_id").getAsString().equals("captain_hall"), "pièce : " + there);
                    String act = there.get("act").getAsString();
                    helper.assertTrue(!act.isEmpty() && !act.equals(start), "acte inchangé : " + act);
                    helper.assertTrue(hud(f).act().equals(act), "acte du HUD après tp : " + hud(f).act());
                    helper.assertTrue(run(f.player, "debug tp room boss") == 1, "tp boss refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    Mob boss = f.combat.boss(run).orElseThrow();
                    helper.assertTrue(boss instanceof PeaksChampionEntity, "boss : " + boss.getType());
                    PeaksChampionEntity champion = (PeaksChampionEntity) boss;
                    helper.assertTrue(state(f).get("boss_phases").getAsInt() == 3 && champion.phase() == 1,
                            "phases : " + state(f));
                    helper.assertTrue(run(f.player, "debug boss phase 3") == 1, "phase 3 refusée");
                    helper.assertTrue(champion.phase() == 3 && run.run().bossInPhaseTwo(), "phase " + champion.phase());
                    helper.assertTrue(state(f).get("boss_phase").getAsInt() == 3, "phase de l'état : " + state(f));
                    helper.assertTrue(run(f.player, "debug boss phase 2") == 0, "retour en phase 2 accepté");
                    helper.assertTrue(run(f.player, "debug boss intro") == 1, "intro refusée");
                    helper.assertTrue(f.combat.introTicksLeft(run) > 0, "intro non rejouée");
                    bag.set(GearStore.get(f.player.server).bag(f.player.getUUID()).pieces().size());
                    helper.assertTrue(run(f.player, "debug boss kill") == 1, "mort du boss refusée");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> {
                    RunResult result = f.instance.get().run().result().orElseThrow();
                    helper.assertTrue(result.outcome() == Outcome.VICTORY && result.reason() == EndReason.BOSS_KILLED,
                            "fin : " + result.outcome() + " " + result.reason());
                    helper.assertTrue(!f.instance.get().debugForced(), "fin forcée malgré debugLoot");
                    int now = GearStore.get(f.player.server).bag(f.player.getUUID()).pieces().size();
                    helper.assertTrue(now > bag.get(), "pas de butin du boss avec debugLoot : " + bag.get() + " -> " + now);
                    ServerSettings.testDebugLoot(false);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private record Fixture(RunManager runs, CombatTracker combat, ServerPlayer player,
                           AtomicReference<RunInstance> instance) {
        RunInstance run() {
            if (instance.get() == null) {
                instance.set(runs.runOf(player.getUUID()).orElseThrow());
            }
            return instance.get();
        }
    }

    private static Fixture start(GameTestHelper helper, String dungeon, BlockPos base) {
        ServerSettings.testDebugCommands(true);
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), base));
        runs.setCountdownTicks(0);
        ServerPlayer player = fake(helper);
        op(player);
        runs.trackPlayer(player);
        helper.assertTrue(runs.selectClass(player, "arcadia_dungeon:guardian").ok(), "classe refusée");
        helper.assertTrue(runs.create(player, dungeon, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        return new Fixture(runs, ArcadiaDungeon.combat(), player, new AtomicReference<>());
    }

    private static ServerPlayer fake(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_dbg" + NAMES.incrementAndGet()));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static CommandNode<CommandSourceStack> root(ServerPlayer player) {
        return player.server.getCommands().getDispatcher().getRoot().getChild(ArcadiaDungeon.MOD_ID);
    }

    /** Résultat de la commande du mod tapée par le joueur ; -1 si elle n'existe pas pour lui ou si un argument est faux. */
    private static int run(ServerPlayer player, String line) {
        try {
            return player.server.getCommands().getDispatcher().execute(ArcadiaDungeon.MOD_ID + " " + line,
                    player.createCommandSourceStack());
        } catch (CommandSyntaxException e) {
            return -1;
        }
    }

    private static boolean refused(ServerPlayer player, String line) {
        return run(player, line) == -1;
    }

    private static JsonObject state(Fixture f) {
        return JsonParser.parseString(DebugCommand.stateLine(f.run(), f.combat, f.player)).getAsJsonObject();
    }

    private static RunHud hud(Fixture f) {
        return ArcadiaDungeon.hud().build(f.run(), f.run().run().player(f.player.getUUID()).orElseThrow(), null);
    }

    private static int pieces(RunInstance run) {
        return run.dungeon().orElseThrow().layout().pieces().size();
    }

    private static BoundingBox box(RunInstance run, int room) {
        return run.dungeon().orElseThrow().pieceBounds(run.origin().orElseThrow(), room);
    }

    /** Opérateur de niveau 4 (le serveur de GameTests donne le niveau 0 par op). */
    private static void op(ServerPlayer player) {
        player.server.getPlayerList().getOps().add(
                new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(), 4, false));
    }

    private static void deop(ServerPlayer player) {
        player.server.getPlayerList().getOps().remove(player.getGameProfile());
    }
}
