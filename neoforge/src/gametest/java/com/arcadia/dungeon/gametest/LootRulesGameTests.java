package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.gear.LootSource;
import com.arcadia.dungeon.gametest.GearGameTests.Fixture;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Règles anti-ferme du butin : les renforts qu'un boss invoque ne donnent rien, et la graine du butin est salée par
 * le numéro de tirage du joueur (rejouer la même seed ne redonne pas les mêmes pièces), compteur sauvegardé.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LootRulesGameTests {

    /** Renfort invoqué par un mob de la partie : suivi, mais sans butin ; un ennemi ordinaire en donne toujours. */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "gear")
    public static void summonedAddsGiveNoLoot(GameTestHelper helper) {
        Fixture f = GearGameTests.start(helper, null);
        AtomicReference<Long> draw = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    UUID id = f.player().getUUID();
                    // Tirage choisi pour que le premier ennemi vaincu donne une pièce : le test ne dépend pas du hasard.
                    long d = 0;
                    while (expected(run, d, id).isEmpty()) {
                        d++;
                    }
                    draw.set(d);
                    GearStore.get(f.player().server).setDraws(id, d);
                    BlockPos callerAt = run.playerSpawn().offset(2, 0, 0);
                    BlockPos addAt = run.playerSpawn().offset(-2, 0, 0);
                    helper.assertTrue(ArcadiaDungeon.combat().spawnWave(run, "minecraft:zombie", List.of(callerAt), 1)
                            == 1, "mob non apparu");
                    Mob caller = zombieNear(run, callerAt);
                    helper.assertTrue(caller != null && !MobSpawner.isLootless(caller), "appelant introuvable");
                    helper.assertTrue(ArcadiaDungeon.combat().summon(caller, "minecraft:zombie", List.of(addAt), 1) == 1,
                            "renfort non invoqué");
                    Mob add = zombieNear(run, addAt);
                    helper.assertTrue(add != null && MobSpawner.isLootless(add), "renfort invoqué sans marque");
                    add.hurt(f.player().damageSources().playerAttack(f.player()), 1000);
                    helper.assertTrue(add.isDeadOrDying(), "renfort toujours vivant");
                    helper.assertTrue(GearGameTests.bag(f.player()).pieces().isEmpty(), "butin donné par un renfort");
                    helper.assertTrue(ArcadiaDungeon.loot().drawOf(run, id).isEmpty(), "tirage pris pour un renfort");
                    caller.hurt(f.player().damageSources().playerAttack(f.player()), 1000);
                    GearGameTests.assertSame(helper, expected(run, draw.get(), id),
                            GearGameTests.bag(f.player()).pieces(), "butin du premier ennemi");
                    f.runs().stop(id);
                })
                .thenSucceed();
    }

    /** Coffre : la graine suit le numéro de tirage du joueur, le compteur avance une fois par partie et se sauvegarde. */
    @GameTest(template = "empty", timeoutTicks = GearGameTests.TIMEOUT, batch = "gear")
    public static void lootSeedIsSaltedByDraws(GameTestHelper helper) {
        Fixture f = GearGameTests.start(helper, "treasure");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    ServerPlayer player = f.player();
                    UUID id = player.getUUID();
                    GearStore store = GearStore.get(player.server);
                    store.setDraws(id, 5);
                    BlockPos chest = f.chest();
                    ChestGameTests.reach(player, chest);
                    GearGameTests.click(player, chest);
                    ChestGameTests.takeAll(player, chest);
                    long runSeed = f.run().run().seed();
                    List<GearPiece> salted = GearGameTests.roll(GearGameTests.table(LootSource.CHEST),
                            GearRoller.seed(runSeed, 5, LootSource.CHEST, chest.asLong(), id), GearGameTests.GUARDIAN);
                    GearGameTests.assertSame(helper, salted, GearGameTests.bag(player).pieces(), "butin salé");
                    helper.assertTrue(ArcadiaDungeon.loot().drawOf(f.run(), id).equals(Optional.of(5L)),
                            "tirage de la partie : " + ArcadiaDungeon.loot().drawOf(f.run(), id));
                    helper.assertTrue(store.draws(id) == 6, "compteur non avancé : " + store.draws(id));
                    helper.assertTrue(GearRoller.seed(runSeed, 5, LootSource.CHEST, chest.asLong(), id)
                            != GearRoller.seed(runSeed, 6, LootSource.CHEST, chest.asLong(), id), "sel sans effet");
                    CompoundTag saved = store.save(new CompoundTag(), player.server.registryAccess());
                    GearStore loaded = GearStore.load(saved, player.server.registryAccess());
                    helper.assertTrue(loaded.draws(id) == 6, "compteur perdu à la sauvegarde");
                    helper.assertTrue(loaded.bag(id).pieces().size() == 1, "sac perdu à la sauvegarde");
                    f.runs().stop(id);
                })
                .thenSucceed();
    }

    private static List<GearPiece> expected(RunInstance run, long draw, UUID player) {
        return GearGameTests.roll(GearGameTests.table(LootSource.ENEMY),
                GearRoller.seed(run.run().seed(), draw, LootSource.ENEMY, 0, player), GearGameTests.GUARDIAN);
    }

    private static Mob zombieNear(RunInstance run, BlockPos at) {
        return ArcadiaDungeon.combat().mobs(run).stream()
                .filter(mob -> mob instanceof Zombie && !mob.isDeadOrDying() && mob.blockPosition().closerThan(at, 2))
                .findFirst().orElse(null);
    }
}
