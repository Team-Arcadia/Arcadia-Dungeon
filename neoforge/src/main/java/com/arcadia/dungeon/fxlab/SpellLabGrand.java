package com.arcadia.dungeon.fxlab;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Effets serveur des sorts d'essai « grand format » (porte des chaînes, cœur de machine, arche d'engrenages, flèche
 * de cristal, marteau-pilon céleste) : mêmes outils que {@link SpellLab} (coups programmés, poussées,
 * immobilisations), rien qui touche au terrain (les blocs soulevés ne sont que dessinés chez les clients).
 */
final class SpellLabGrand {

    private SpellLabGrand() {}

    static void cast(ServerLevel level, ServerPlayer caster, LabSpell spell, Vec3 point, long seed) {
        switch (spell) {
            case CHAIN_GATE -> SpellLab.later(level, spell.hitTick, () -> {
                for (LivingEntity e : SpellLab.around(level, point, LabSpell.GATE_RADIUS, caster)) {
                    SpellLab.hurt(level, caster, e, 4);
                    SpellLab.hold(level, e, LabSpell.GATE_HOLD);
                }
            });
            case ENGINE_HEART -> heart(level, caster, spell, point);
            case GEAR_ARCH -> {
                for (int t = spell.hitTick; t <= spell.at(LabSpell.ARCH_LAST); t += LabSpell.ARCH_HIT_STEP) {
                    SpellLab.later(level, t, () -> {
                        for (LivingEntity e : SpellLab.around(level, point, LabSpell.ARCH_RADIUS, caster)) {
                            SpellLab.hurt(level, caster, e, 1.5f);
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1));
                        }
                    });
                }
            }
            case CRYSTAL_SPIRE -> spire(level, caster, spell, point, seed);
            case SKY_HAMMER -> SpellLab.later(level, spell.hitTick, () -> {
                for (LivingEntity e : SpellLab.around(level, point, LabSpell.HAMMER_RADIUS, caster)) {
                    Vec3 out = e.position().subtract(point).multiply(1, 0, 1);
                    double len = out.length();
                    double k = len > 0.2 ? 0.7 / len : 0;
                    SpellLab.push(e, out.x * k, 0.9, out.z * k);
                    SpellLab.hurt(level, caster, e, len < 2 ? 12 : 7);
                }
            });
            default -> { }
        }
    }

    /** Aspiration vers le cœur de la relâche au coup, puis explosion qui repousse. */
    private static void heart(ServerLevel level, ServerPlayer caster, LabSpell spell, Vec3 point) {
        Vec3 core = point.add(0, LabSpell.HEART_HEIGHT, 0);
        for (int t = spell.at(0); t < spell.hitTick; t += 2) {
            SpellLab.later(level, t, () -> {
                for (LivingEntity e : SpellLab.around(level, point, LabSpell.HEART_PULL, caster)) {
                    Vec3 in = core.subtract(e.position());
                    double len = in.length();
                    if (len > 1.2) {
                        double k = Math.min(0.32, len * 0.06) / len;
                        SpellLab.push(e, in.x * k, Math.max(0.04, in.y * k), in.z * k);
                    }
                }
            });
        }
        SpellLab.later(level, spell.hitTick, () -> {
            for (LivingEntity e : SpellLab.around(level, point, LabSpell.HEART_BLAST, caster)) {
                Vec3 out = e.position().subtract(point).multiply(1, 0, 1);
                double len = out.length();
                double k = len > 0.2 ? 1.3 / len : 0;
                SpellLab.push(e, out.x * k, 0.6, out.z * k);
                SpellLab.hurt(level, caster, e, len < 2.5 ? 10 : 6);
            }
        });
    }

    /**
     * Tirs de la flèche de cristal : à chaque tir, la créature la plus proche pas encore visée (sinon la plus proche),
     * 3 dégâts ; un effet de phase {@code tir + 1} part vers elle (les clients tracent le rayon depuis la flèche).
     */
    private static void spire(ServerLevel level, ServerPlayer caster, LabSpell spell, Vec3 point, long seed) {
        Set<UUID> shot = new HashSet<>();
        for (int k = 0; k < LabSpell.SPIRE_SHOTS; k++) {
            int phase = k + 1;
            SpellLab.later(level, spell.hitTick + k * LabSpell.SPIRE_STEP, () -> {
                List<LivingEntity> near = SpellLab.around(level, point, LabSpell.SPIRE_RANGE, caster);
                LivingEntity best = null;
                double bestD = Double.MAX_VALUE;
                boolean bestFresh = false;
                for (LivingEntity e : near) {
                    boolean fresh = !shot.contains(e.getUUID());
                    double d = e.position().distanceToSqr(point);
                    if (best == null || (fresh && !bestFresh) || (fresh == bestFresh && d < bestD)) {
                        best = e;
                        bestD = d;
                        bestFresh = fresh;
                    }
                }
                if (best == null) {
                    return;
                }
                if (!bestFresh) {
                    shot.clear();
                }
                shot.add(best.getUUID());
                SpellLab.send(level, caster, spell, phase, best.getX(), best.getY() + best.getBbHeight() * 0.6,
                        best.getZ(), 0, seed);
                SpellLab.hurt(level, caster, best, 3);
            });
        }
    }
}
