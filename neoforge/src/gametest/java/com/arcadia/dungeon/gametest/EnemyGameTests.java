package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.entity.enemy.ArcanistEntity;
import com.arcadia.dungeon.entity.enemy.BoltEntity;
import com.arcadia.dungeon.entity.enemy.ColossusEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.MarksmanEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import com.arcadia.dungeon.world.InstanceChunks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Ennemis du sanctuaire hors partie : apparition avec les données du datapack, alerte au sol avant chaque coup, coups
 * qui blessent dans la zone annoncée et pas ailleurs, esquive possible, soutien de l'arcaniste, charge du colosse,
 * attaques et phase 2 du boss (arène qui change), et une zone ne survit jamais à sa durée.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_enemies")
@PrefixGameTestTemplate(false)
public final class EnemyGameTests {

    private static final BlockPos BASE = new BlockPos(4_000_000, 100, 4_000_000);
    private static final AtomicInteger BENCHES = new AtomicInteger();
    /** Bordure de sol autour d'un banc (demi-côté de l'arène du régent hors partie). */
    private static final int MARGIN = 12;

    /** Chaque ennemi apparaît, avec la vie de son fichier de données ; zones et traits ne sont pas sauvegardés. */
    @GameTest(template = "empty", batch = "enemies")
    public static void enemiesSpawnWithTheirData(GameTestHelper helper) {
        Bench b = new Bench(helper);
        b.ready().thenExecute(() -> {
            for (EntityType<? extends EnemyEntity> type : ModEnemies.enemies()) {
                String id = EntityType.getKey(type).toString();
                EnemyDefinition data = ArcadiaDungeon.enemies().get(id).orElse(null);
                helper.assertTrue(data != null, "données absentes : " + id);
                EnemyEntity enemy = b.spawn(type, 8, 8);
                helper.assertTrue(Math.abs(enemy.getMaxHealth() - data.health()) < 0.01, "vie de " + id);
                helper.assertTrue(enemy.isAlive() && !enemy.busy(), "état de départ de " + id);
                enemy.discard();
            }
            helper.assertTrue(!ModEnemies.HAZARD.get().canSerialize() && !ModEnemies.BOLT.get().canSerialize(),
                    "zones ou traits sauvegardés");
        }).thenExecute(b::close).thenSucceed();
    }

    /** Estoc : alerte d'abord (aucun dégât), puis le joueur devant est touché ; celui de derrière, jamais. */
    @GameTest(template = "empty", batch = "enemies")
    public static void soldierTelegraphsThenHitsAhead(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<SoldierEntity> soldier = new Ref<>();
        Ref<MarkerGameTests.Victim> front = new Ref<>();
        Ref<MarkerGameTests.Victim> back = new Ref<>();
        int windup = SoldierEntity.DEFAULTS.attack("strike").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    soldier.set(b.spawn(ModEnemies.SOLDIER.get(), 8, 8));
                    front.set(b.victim(8, 10));
                    back.set(b.victim(8, 5));
                    soldier.get().begin(SoldierEntity.STRIKE, front.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(front.get().taken == 0, "coup avant la fin de l'alerte");
                    helper.assertTrue(b.hazards().stream().anyMatch(h -> h.shape() == HazardEntity.LINE),
                            "aucune alerte au sol");
                    helper.assertTrue(soldier.get().move() == SoldierEntity.STRIKE, "attaque non portée au client");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(front.get().taken > 0, "le joueur devant n'est pas touché");
                    helper.assertTrue(back.get().taken == 0, "le joueur derrière est touché");
                })
                .thenWaitUntil(() -> helper.assertTrue(!soldier.get().busy() && soldier.get().move() == 0,
                        "attaque sans fin"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Glyphe de l'arcaniste : qui reste dedans est touché à l'éclat ; qui en sort à temps ne l'est pas. */
    @GameTest(template = "empty", batch = "enemies")
    public static void arcanistGlyphCanBeDodged(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<MarkerGameTests.Victim> stays = new Ref<>();
        Ref<MarkerGameTests.Victim> dodges = new Ref<>();
        int windup = ArcanistEntity.DEFAULTS.attack("glyph").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    stays.set(b.victim(4, 12));
                    dodges.set(b.victim(12, 12));
                    b.spawn(ModEnemies.ARCANIST.get(), 2, 2).begin(ArcanistEntity.GLYPH, stays.get());
                    b.spawn(ModEnemies.ARCANIST.get(), 14, 2).begin(ArcanistEntity.GLYPH, dodges.get());
                })
                .thenIdle(windup)
                .thenExecute(() -> {
                    helper.assertTrue(stays.get().taken == 0 && dodges.get().taken == 0, "éclat avant l'alerte complète");
                    BlockPos away = b.at(12, 1, 21);
                    dodges.get().moveTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
                })
                .thenWaitUntil(() -> helper.assertTrue(stays.get().taken > 0, "le glyphe n'a pas éclaté"))
                .thenExecute(() -> helper.assertTrue(dodges.get().taken == 0, "esquive impossible"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Soutien : l'arcaniste soigne un allié blessé, qui gagne aussi une garde. */
    @GameTest(template = "empty", batch = "enemies")
    public static void arcanistMendsWoundedAlly(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<SoldierEntity> soldier = new Ref<>();
        float[] before = new float[1];
        b.ready()
                .thenExecute(() -> {
                    ArcanistEntity arcanist = b.spawn(ModEnemies.ARCANIST.get(), 4, 4);
                    soldier.set(b.spawn(ModEnemies.SOLDIER.get(), 8, 6));
                    soldier.get().setHealth(soldier.get().getMaxHealth() * 0.3F);
                    before[0] = soldier.get().getHealth();
                    helper.assertTrue(arcanist.mend(soldier.get()), "soin refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(soldier.get().getHealth() > before[0], "allié non soigné"))
                .thenExecute(() -> helper.assertTrue(soldier.get().hasEffect(MobEffects.DAMAGE_RESISTANCE),
                        "garde absente"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Tireur : la visée annonce le trajet, le carreau touche le joueur resté sur la ligne. */
    @GameTest(template = "empty", batch = "enemies")
    public static void marksmanBoltHits(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<MarkerGameTests.Victim> target = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    target.set(b.victim(8, 13));
                    b.spawn(ModEnemies.MARKSMAN.get(), 8, 3).begin(MarksmanEntity.SHOT, target.get());
                })
                .thenExecute(() -> helper.assertTrue(b.hazards().stream().anyMatch(h -> h.style() == HazardEntity.AIM),
                        "ligne de visée absente"))
                .thenWaitUntil(() -> helper.assertTrue(target.get().taken > 0, "carreau sans effet"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Colosse : coup au sol autour de lui, et charge droite qui renverse le joueur sur sa ligne. */
    @GameTest(template = "empty", batch = "enemies")
    public static void colossusStompsAndCharges(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<ColossusEntity> charger = new Ref<>();
        Ref<MarkerGameTests.Victim> near = new Ref<>();
        Ref<MarkerGameTests.Victim> far = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    near.set(b.victim(5, 6));
                    far.set(b.victim(16, 12));
                    b.spawn(ModEnemies.COLOSSUS.get(), 4, 4).begin(ColossusEntity.STOMP, near.get());
                    charger.set(b.spawn(ModEnemies.COLOSSUS.get(), 16, 2));
                    charger.get().begin(ColossusEntity.CHARGE, far.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(near.get().taken > 0, "coup au sol sans effet"))
                .thenWaitUntil(() -> helper.assertTrue(far.get().taken > 0, "charge sans effet"))
                .thenExecute(() -> helper.assertTrue(charger.get().getZ() > b.at(0, 0, 5).getZ(),
                        "le colosse n'a pas chargé"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Boss hors partie : salve en éventail, appel de renforts, et phase 2 à mi-vie qui embrase l'arène. */
    @GameTest(template = "empty", timeoutTicks = 600, batch = "enemies")
    public static void regentAttacksAndPhaseTwo(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<RegentEntity> regent = new Ref<>();
        Ref<MarkerGameTests.Victim> target = new Ref<>();
        int volley = RegentEntity.DEFAULTS.attack("volley").orElseThrow().windupTicks();
        int summon = RegentEntity.DEFAULTS.attack("summon").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    regent.set(b.spawn(ModEnemies.REGENT.get(), 12, 4));
                    target.set(b.victim(12, 16));
                    regent.get().begin(RegentEntity.VOLLEY, target.get());
                })
                .thenIdle(volley + 1)
                .thenExecute(() -> {
                    int bolts = b.level.getEntitiesOfClass(BoltEntity.class, b.area()).size();
                    helper.assertTrue(bolts == 5, "salve de " + bolts + " au lieu de 5");
                })
                .thenWaitUntil(() -> helper.assertTrue(target.get().taken > 0, "la salve ne touche pas"))
                .thenWaitUntil(() -> helper.assertTrue(!regent.get().busy(), "salve sans fin"))
                .thenExecute(() -> regent.get().begin(RegentEntity.SUMMON, target.get()))
                .thenIdle(summon + 1)
                .thenExecute(() -> helper.assertTrue(!b.level.getEntitiesOfClass(SoldierEntity.class, b.area()).isEmpty(),
                        "aucun renfort appelé"))
                .thenWaitUntil(() -> helper.assertTrue(!regent.get().busy(), "appel sans fin"))
                .thenExecute(() -> {
                    helper.assertTrue(!regent.get().inPhaseTwo(), "phase 2 trop tôt");
                    regent.get().setHealth(regent.get().getMaxHealth() * 0.4F);
                })
                .thenWaitUntil(() -> helper.assertTrue(regent.get().inPhaseTwo(), "phase 2 non déclenchée"))
                .thenExecute(() -> regent.get().eruptNow())
                .thenExecute(() -> helper.assertTrue(b.hazards().stream()
                                .filter(h -> h.burning() && h.style() == HazardEntity.FLAME && h.harmful()).count() >= 2,
                        "l'arène ne change pas en phase 2"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Une zone se retire seule au bout de sa vie, même quand son lanceur a disparu. */
    @GameTest(template = "empty", batch = "enemies")
    public static void hazardsExpire(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<List<HazardEntity>> made = new Ref<>();
        b.ready()
                .thenExecute(() -> b.spawn(ModEnemies.REGENT.get(), 8, 8).begin(RegentEntity.SLAM, null))
                .thenExecute(() -> {
                    made.set(b.hazards());
                    helper.assertTrue(!made.get().isEmpty(), "aucune zone");
                    b.level.getEntitiesOfClass(RegentEntity.class, b.area()).forEach(Entity::discard);
                })
                .thenWaitUntil(() -> helper.assertTrue(made.get().stream().allMatch(Entity::isRemoved), "zone restée"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    // ---------------------------------------------------------------- banc d'essai

    static final class Ref<T> extends AtomicReference<T> {}

    /** Un carré de 24 x 24 loin de tout : sol de pierre, air au-dessus, chunks forcés. */
    static final class Bench {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos origin;
        final BoundingBox box;
        /** Le banc et sa bordure de sol : l'arène du régent hors partie (12 blocs autour de lui) y tient toujours. */
        final BoundingBox floor;
        final List<Entity> spawned = new ArrayList<>();

        Bench(GameTestHelper helper) {
            this.helper = helper;
            this.level = helper.getLevel();
            this.origin = BASE.offset(96 * BENCHES.getAndIncrement(), 0, 0);
            this.box = BoundingBox.fromCorners(origin, origin.offset(23, 10, 23));
            this.floor = BoundingBox.fromCorners(origin.offset(-MARGIN, 0, -MARGIN),
                    origin.offset(23 + MARGIN, 10, 23 + MARGIN));
            InstanceChunks.force(level, floor);
            GameTestHarness.awaitEntities(level, floor);
            for (BlockPos pos : BlockPos.betweenClosed(floor.minX(), floor.minY(), floor.minZ(),
                    floor.maxX(), floor.maxY(), floor.maxZ())) {
                level.setBlock(pos, pos.getY() == origin.getY() ? Blocks.STONE.defaultBlockState()
                        : Blocks.AIR.defaultBlockState(), 2);
            }
        }

        BlockPos at(int x, int y, int z) {
            return origin.offset(x, y, z);
        }

        /**
         * Attend que les chunks du banc soient chargés et animés (chargement asynchrone) : un ennemi posé dans un
         * chunk pas encore animé ne bougerait ni ne frapperait au rythme attendu.
         */
        GameTestSequence ready() {
            return helper.startSequence().thenWaitUntil(() -> {
                // Les confirmations de chargement du jeu n'avancent que s'il lui reste du temps entre deux ticks :
                // un serveur de test chargé les repousse, on les exécute donc ici (2 ms au plus par tick).
                long until = System.nanoTime() + 2_000_000L;
                while (System.nanoTime() < until && level.getChunkSource().pollTask()) {
                    // tâches de chunks en attente
                }
                for (int x = floor.minX() >> 4; x <= floor.maxX() >> 4; x++) {
                    for (int z = floor.minZ() >> 4; z <= floor.maxZ() >> 4; z++) {
                        helper.assertTrue(level.areEntitiesLoaded(ChunkPos.asLong(x, z))
                                && level.isPositionEntityTicking(new BlockPos(x << 4, origin.getY(), z << 4)),
                                "chunks du banc en chargement");
                    }
                }
            }).thenExecute(this::clearLeftovers);
        }

        /**
         * Le monde de test est gardé d'un lancement à l'autre et les bancs reprennent les mêmes places : les entités
         * laissées par un lancement précédent (test interrompu) sont retirées avant l'essai.
         */
        private void clearLeftovers() {
            for (Entity entity : level.getEntitiesOfClass(Entity.class, AABB.of(floor).inflate(8))) {
                if (!(entity instanceof net.minecraft.world.entity.player.Player)) {
                    entity.discard();
                }
            }
        }

        AABB area() {
            return AABB.of(box).inflate(8);
        }

        <T extends EnemyEntity> T spawn(EntityType<T> type, int x, int z) {
            T enemy = type.create(level);
            helper.assertTrue(enemy != null, "type non créé");
            BlockPos at = at(x, 1, z);
            enemy.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            enemy.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            enemy.setPersistenceRequired();
            helper.assertTrue(level.addFreshEntity(enemy), "apparition refusée");
            spawned.add(enemy);
            return enemy;
        }

        MarkerGameTests.Victim victim(int x, int z) {
            MarkerGameTests.Victim victim = new MarkerGameTests.Victim(level);
            victim.setGameMode(GameType.SURVIVAL);
            BlockPos at = at(x, 1, z);
            victim.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            helper.assertTrue(level.addFreshEntity(victim), "joueur de test refusé");
            spawned.add(victim);
            return victim;
        }

        List<HazardEntity> hazards() {
            return level.getEntitiesOfClass(HazardEntity.class, area());
        }

        void close() {
            for (Entity entity : level.getEntitiesOfClass(Entity.class, area())) {
                if (!(entity instanceof net.minecraft.world.entity.player.Player)) {
                    entity.discard();
                }
            }
            for (Entity entity : spawned) {
                if (!entity.isRemoved()) {
                    entity.discard();
                }
            }
        }
    }
}
