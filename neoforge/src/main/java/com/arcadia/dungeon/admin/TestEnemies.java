package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.entity.enemy.EnemyBook;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ennemis d'essai du menu d'administration : posés près de l'opérateur avec les réglages en vigueur, retirés seuls
 * après {@value #LIFE} ticks, à sa demande, à sa déconnexion et à l'arrêt du serveur. Un ennemi d'essai resté dans le
 * monde (serveur arrêté brutalement) se retire de lui-même au chargement ({@link EnemyBook#TEST_TAG}).
 */
final class TestEnemies {

    /** Durée de vie d'un ennemi d'essai : une minute. */
    static final int LIFE = 1200;
    static final int MAX_PER_OPERATOR = 4;
    private static final int CHECK = 20;

    private record Test(UUID entity, ResourceKey<Level> level, long expires) {}

    private final Map<UUID, List<Test>> byOperator = new ConcurrentHashMap<>();
    private final Set<UUID> alive = ConcurrentHashMap.newKeySet();

    TestEnemies() {
        EnemyBook.useTests(alive::contains);
    }

    /** @return message de refus, vide si posé */
    String spawn(ServerPlayer op, EntityType<?> type) {
        return spawn(op, type::create);
    }

    /** Même chose avec une fabrique (ennemi générique : clé {@code custom:<id>}). */
    String spawn(ServerPlayer op, java.util.function.Function<ServerLevel, Entity> factory) {
        if (ArcadiaDungeon.runs().runOf(op.getUUID()).isPresent()) {
            return Problem.of("test_enemy_in_run");
        }
        List<Test> tests = byOperator.computeIfAbsent(op.getUUID(), key -> new ArrayList<>());
        if (count(op.getUUID()) >= MAX_PER_OPERATOR) {
            return Problem.of("test_enemy_limit", MAX_PER_OPERATOR);
        }
        ServerLevel level = op.serverLevel();
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            return Problem.of("test_enemy_peaceful");
        }
        Entity entity = factory.apply(level);
        if (!(entity instanceof Mob mob)) {
            if (entity != null) {
                entity.discard();
            }
            return Problem.of("test_enemy_unplaceable");
        }
        Vec3 look = Vec3.directionFromRotation(0, op.getYRot()).scale(4);
        Vec3 at = op.position().add(look);
        mob.moveTo(at.x, op.getY(), at.z, op.getYRot() + 180, 0);
        mob.getPersistentData().putBoolean(EnemyBook.TEST_TAG, true);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(BlockPos.containing(at)),
                MobSpawnType.COMMAND, null);
        alive.add(mob.getUUID());
        if (!level.addFreshEntity(mob)) {
            alive.remove(mob.getUUID());
            mob.discard();
            return Problem.of("test_enemy_refused");
        }
        tests.add(new Test(mob.getUUID(), level.dimension(), level.getGameTime() + LIFE));
        return "";
    }

    /** Ennemis d'essai de l'opérateur encore suivis. */
    int count(UUID op) {
        List<Test> tests = byOperator.get(op);
        return tests == null ? 0 : tests.size();
    }

    boolean isTest(UUID entity) {
        return alive.contains(entity);
    }

    /** Retire ceux de l'opérateur. */
    void clear(MinecraftServer server, UUID op) {
        List<Test> tests = byOperator.remove(op);
        if (tests != null) {
            tests.forEach(test -> discard(server, test));
        }
    }

    void clearAll(MinecraftServer server) {
        for (UUID op : List.copyOf(byOperator.keySet())) {
            clear(server, op);
        }
        alive.clear();
    }

    /** Retire les ennemis d'essai morts, disparus ou trop vieux. */
    void tick(MinecraftServer server) {
        if (byOperator.isEmpty() || server.getTickCount() % CHECK != 0) {
            return;
        }
        byOperator.forEach((op, tests) -> tests.removeIf(test -> {
            ServerLevel level = server.getLevel(test.level());
            Entity entity = level == null ? null : level.getEntity(test.entity());
            if (entity != null && entity.isAlive() && level.getGameTime() < test.expires()) {
                return false;
            }
            discard(server, test);
            return true;
        }));
        byOperator.values().removeIf(List::isEmpty);
    }

    private void discard(MinecraftServer server, Test test) {
        alive.remove(test.entity());
        ServerLevel level = server == null ? null : server.getLevel(test.level());
        Entity entity = level == null ? null : level.getEntity(test.entity());
        if (entity != null) {
            entity.discard();
        }
    }
}
