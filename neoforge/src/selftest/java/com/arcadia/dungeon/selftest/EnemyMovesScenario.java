package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.entity.enemy.ArcanistEntity;
import com.arcadia.dungeon.entity.enemy.ColossusEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.MarksmanEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.entity.enemy.RegentMoves;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static com.arcadia.dungeon.selftest.EnemyScenario.at;
import static com.arcadia.dungeon.selftest.EnemyScenario.z;

/**
 * Patterns d'attaque des ennemis en captures : pour chaque geste ajouté (enchaînement, charge au bouclier, parade,
 * salve, recul et piège, orbe guidé, saut de phase, onde, saisie, bond et croix du régent), une image pendant
 * l'anticipation (pose et alerte au sol) et une au coup. Un ennemi à la fois au centre de la scène des ennemis, vu de
 * trois quarts ; le geste vise un point fixe vers la caméra. Filtre : {@code -Pselftest=enemymoves}.
 */
final class EnemyMovesScenario {

    /** Ennemi posé au centre ; il vise vers la caméra, un peu à sa gauche. */
    private static final double CX = 14;
    private static final double CZ = 15;
    private static UUID current;
    private static double fovBefore;

    private EnemyMovesScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("enemymoves");
        s.act("difficulté normale, spectateur, interface masquée, scène posée", () -> {
            var o = Scenarios.mc().options;
            fovBefore = o.fov().get();
            o.fov().set(70);
            o.hideGui = true;
            EnemyScenario.server(level -> {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                EnemyScenario.stage(level);
                EnemyScenario.clear(level);
                return null;
            });
            EnemyScenario.onPlayer(p -> p.setGameMode(GameType.SPECTATOR));
        });
        enemy(s, ModEnemies.SOLDIER.get(), 5.5, 1.2);
        move(s, "soldat-enchainement", SoldierEntity.COMBO, 6, 8, 2 * SoldierEntity.COMBO_STEP + 2);
        move(s, "soldat-bouclier", SoldierEntity.BASH, 8, 11, 5);
        move(s, "soldat-parade", SoldierEntity.PARRY, 6, 16, 2);
        enemy(s, ModEnemies.MARKSMAN.get(), 6.5, 1.6);
        move(s, "tireur-salve", MarksmanEntity.FAN, 3, 18, 3);
        move(s, "tireur-recul", MarksmanEntity.RETREAT, 12, 7, 4);
        enemy(s, ModEnemies.ARCANIST.get(), 6.5, 1.6);
        move(s, "arcaniste-orbe", ArcanistEntity.SEEKER, 4, 14, 8);
        move(s, "arcaniste-saut", ArcanistEntity.BLINK, 12, 10, 3);
        enemy(s, ModEnemies.COLOSSUS.get(), 7.5, 2.2);
        move(s, "colosse-onde", ColossusEntity.WAVE, 3, 17, 7);
        move(s, "colosse-saisie", ColossusEntity.GRAB, 12, 13, 6);
        s.act("régent en phase 2", () -> {
            spawn(ModEnemies.REGENT.get());
            current(e -> ((RegentEntity) e).enterPhaseTwo());
        });
        EnemyScenario.camera(s, CX - 7.5, 3.0, CZ - 9.5, CX, 2.4, CZ - 1);
        s.waitTicks(30);
        move(s, "regent-croix", RegentEntity.CROSS, 8, 14, 3);
        move(s, "regent-bond", RegentEntity.LEAP, 7, 16, RegentMoves.LEAP_AIR + 1);
        s.act("retour : scène vidée, paisible, créatif, interface", () -> {
            var o = Scenarios.mc().options;
            o.hideGui = false;
            o.fov().set((int) Math.round(fovBefore));
            EnemyScenario.server(level -> {
                EnemyScenario.clear(level);
                level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
                return null;
            });
            EnemyScenario.onPlayer(p -> {
                p.setGameMode(GameType.CREATIVE);
                BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
            });
        }).always();
        return s;
    }

    /** Pose l'ennemi au centre (scène vidée) et place la caméra de trois quarts, à {@code distance} blocs devant lui. */
    private static void enemy(Scenario s, EntityType<? extends EnemyEntity> type, double distance, double height) {
        s.act("ennemi posé : " + EntityType.getKey(type).getPath(), () -> spawn(type));
        EnemyScenario.camera(s, CX - distance * 0.6, height, CZ - distance * 0.8, CX, height + 0.2, CZ - 0.5);
        s.check("ennemi présent côté client", () -> {
            for (var e : Scenarios.mc().level.entitiesForRendering()) {
                if (e.getUUID().equals(current)) {
                    return null;
                }
            }
            return "ennemi absent du client";
        });
    }

    /**
     * Lance le geste vers le point (x, z) de la scène, capture l'anticipation aux deux tiers, puis le coup
     * {@code after} ticks après la fin de l'anticipation ; laisse ensuite la reprise finir.
     */
    private static void move(Scenario s, String name, int slot, double x, double z, int after) {
        s.act("retour au centre", EnemyMovesScenario::recenter)
                .waitTicks(12)
                .act(name + " : lancé", () -> current(e -> e.beginAt(slot, null, at(x), EnemyScenario.floorY + 1, z(z))))
                .waitTicks(1);
        // Les attentes sont figées à la construction : on lit l'anticipation des valeurs par défaut de la classe.
        int w = windupOf(slot, name);
        s.waitTicks(Math.max(2, w * 2 / 3 - 1))
                .check(name + " : alerte au sol", () -> count() > 0 ? null : "aucune alerte")
                .shot(name + "-anticipation")
                .then(part -> Angles.around(part, name, () -> new Vec3(at(x) + 0.5, EnemyScenario.floorY + 1.3,
                        z(z) + 0.5), 0.3, 8))
                .waitTicks(Math.max(1, w - w * 2 / 3 + after - Angles.TICKS))
                .shot(name + "-coup")
                .waitTicks(50);
    }

    private static int windupOf(int slot, String name) {
        String id = switch (name) {
            case "soldat-enchainement" -> "combo";
            case "soldat-bouclier" -> "bash";
            case "soldat-parade" -> "parry";
            case "tireur-salve" -> "fan";
            case "tireur-recul" -> "retreat";
            case "arcaniste-orbe" -> "seeker";
            case "arcaniste-saut" -> "blink";
            case "colosse-onde" -> "wave";
            case "colosse-saisie" -> "grab";
            case "regent-croix" -> "cross";
            default -> "leap";
        };
        var defaults = name.startsWith("soldat") ? SoldierEntity.DEFAULTS : name.startsWith("tireur")
                ? MarksmanEntity.DEFAULTS : name.startsWith("arcaniste") ? ArcanistEntity.DEFAULTS
                : name.startsWith("colosse") ? ColossusEntity.DEFAULTS : RegentEntity.DEFAULTS;
        return defaults.attack(id).orElseThrow().windupTicks();
    }

    private static void spawn(EntityType<? extends EnemyEntity> type) {
        EnemyScenario.server(level -> {
            EnemyScenario.clear(level);
            current = EnemyScenario.spawn(level, type, CX, CZ).getUUID();
            return null;
        });
    }

    /** L'ennemi revient au centre, face à la caméra (après une charge, un bond, un saut de phase). */
    private static void recenter() {
        current(e -> {
            e.moveTo(at(CX) + 0.5, EnemyScenario.floorY + 1, z(CZ) + 0.5, 180, 0);
            e.setYHeadRot(180);
            e.yBodyRot = 180;
            e.setDeltaMovement(0, 0, 0);
        });
    }

    private static int count() {
        return EnemyScenario.server(level -> level.getEntitiesOfClass(HazardEntity.class, EnemyScenario.area()).size());
    }

    private static void current(java.util.function.Consumer<EnemyEntity> action) {
        EnemyScenario.server((ServerLevel level) -> {
            if (current != null && level.getEntity(current) instanceof EnemyEntity e && e.isAlive()) {
                action.accept(e);
            }
            return null;
        });
    }
}
