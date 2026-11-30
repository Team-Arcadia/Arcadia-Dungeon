package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.enemy.ArcanistEntity;
import com.arcadia.dungeon.entity.enemy.ColossusEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.MarksmanEntity;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import net.minecraft.util.Mth;

/**
 * Animations des ennemis, en code, lues depuis les données d'entité (attaque, âge, durées) : marche et respiration,
 * attaque en trois temps (anticipation : la pose monte et tremble à la fin ; coup : claquement en 3 ticks ; reprise :
 * retour amorti), effondrement à la mort. Une pose = repos + a × anticipation + k × coup.
 */
final class EnemyPoses {

    private EnemyPoses() {}

    @FunctionalInterface
    interface Poser {
        void pose(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial, float headYaw,
                  float headPitch);
    }

    /** Poids d'anticipation, de coup et tremblement de l'attaque en cours (champs réutilisés, fil de rendu). */
    private static float a;
    private static float k;
    private static float tremble;

    /** Claquement du coup, en ticks. */
    private static final float SNAP = 3F;

    private static int phase(EnemyEntity e, float partial, float age) {
        a = 0;
        k = 0;
        tremble = 0;
        int move = e.move();
        if (move == 0 || e.isDeadOrDying()) {
            return 0;
        }
        float t = e.moveAge(partial);
        float windup = Math.max(1, e.moveWindup());
        float length = Math.max(windup + SNAP + 1, e.moveLength());
        if (t < windup) {
            float w = t / windup;
            a = FxCurves.easeOutCubic(Math.min(1, w * 1.25F));
            tremble = w * w * w * Mth.sin(age * 2.7F) * 0.05F;
        } else if (t < windup + SNAP) {
            float s = (t - windup) / SNAP;
            a = 1 - s;
            k = FxCurves.easeOutExpo(s);
        } else {
            float r = Mth.clamp((t - windup - SNAP) / (length - windup - SNAP), 0, 1);
            k = 1 - FxCurves.easeInOutSine(r);
        }
        return move;
    }

    // ---------------------------------------------------------------- communs

    private static void walk(EnemyModel<?> m, float swing, float amount, float stride, float bob) {
        float c = Mth.cos(swing * 0.6662F);
        m.rot(m.legR, c * stride * amount, 0, 0);
        m.rot(m.legL, -c * stride * amount, 0, 0);
        m.rot(m.armR, -c * stride * 0.6F * amount, 0, 0);
        m.rot(m.armL, c * stride * 0.6F * amount, 0, 0);
        m.move(m.body, 0, Math.abs(Mth.sin(swing * 0.6662F)) * bob * amount, 0);
    }

    private static void idle(EnemyModel<?> m, float age, float breath) {
        float b = Mth.sin(age * 0.08F);
        m.move(m.body, 0, b * breath, 0);
        m.rot(m.armR, 0, 0, 0.04F + b * 0.03F);
        m.rot(m.armL, 0, 0, -0.04F - b * 0.03F);
    }

    private static void look(EnemyModel<?> m, float headYaw, float headPitch) {
        m.rot(m.head, headPitch * Mth.DEG_TO_RAD * 0.8F, headYaw * Mth.DEG_TO_RAD * 0.8F, 0);
    }

    /** Lueur : respiration lente, montée pendant l'anticipation, éclat au coup, extinction à la mort. */
    private static void glow(EnemyModel<?> m, EnemyEntity e, float age, float partial) {
        float level = 0.6F + 0.12F * Mth.sin(age * 0.12F) + 0.4F * a + 0.5F * k;
        level += tremble * 4;
        m.glowLevel = Mth.clamp(level * (1 - dying(e, partial)), 0, 1);
    }

    private static float dying(EnemyEntity e, float partial) {
        return e.deathTime <= 0 ? 0 : Mth.clamp((e.deathTime + partial) / e.deathLength(), 0, 1);
    }

    /** Effondrement mécanique : le buste plonge, les bras tombent, le corps s'affaisse. */
    private static void death(EnemyModel<?> m, EnemyEntity e, float partial, float sink) {
        float d = dying(e, partial);
        if (d <= 0) {
            return;
        }
        float f = FxCurves.easeInCubic(d);
        float jolt = d < 0.15F ? Mth.sin(d * 120) * 0.08F : 0;
        m.rot(m.body, 0.9F * f + jolt, 0, 0.15F * f);
        m.rot(m.head, 0.7F * f, 0.3F * f, 0);
        m.rot(m.armR, 0.6F * f, 0, 0.5F * f);
        m.rot(m.armL, 0.6F * f, 0, -0.5F * f);
        m.rot(m.legR, -0.8F * f, 0, 0.1F * f);
        m.rot(m.legL, -0.5F * f, 0, -0.1F * f);
        m.move(m.body, 0, sink * f, -sink * 0.3F * f);
        m.move(m.legR, 0, sink * 0.6F * f, 0);
        m.move(m.legL, 0, sink * 0.6F * f, 0);
    }

    // ---------------------------------------------------------------- rôles

    static void soldier(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                        float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 1.1F, 0.6F);
        idle(m, age, 0.25F);
        look(m, headYaw, headPitch);
        // Garde : bouclier levé, lame tenue devant.
        m.rot(m.armL, -0.55F, 0.35F, 0);
        m.rot(m.armR, -0.35F, 0, 0);
        m.rot(m.weapon, 0.2F, 0, 0);
        if (move == SoldierEntity.STRIKE) {
            m.rot(m.armR, -2.5F * a - 0.7F * k + tremble, 0, -0.15F * a);
            m.rot(m.weapon, 0.9F * a + 0.2F * k, 0, 0);
            m.rot(m.body, -0.12F * a + 0.3F * k, 0.4F * a - 0.45F * k, 0);
            m.rot(m.legR, 0.25F * k, 0, 0);
            m.rot(m.legL, -0.35F * k, 0, 0);
        } else if (move == SoldierEntity.SWEEP) {
            m.rot(m.armR, -1.3F * a - 1.3F * k, 1.0F * a - 0.9F * k, 0.3F * a);
            m.rot(m.body, 0.05F * k, 0.9F * a - 1.5F * k + tremble, 0);
            m.rot(m.armL, 0.3F * a, -0.4F * a, 0);
            m.move(m.body, 0, 1.2F * a, 0);
        }
        death(m, e, partial, 10);
        glow(m, e, age, partial);
    }

    static void marksman(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                         float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 1.0F, 0.5F);
        idle(m, age, 0.2F);
        look(m, headYaw, headPitch);
        // Arbalète à la hanche, canon devant.
        m.rot(m.armR, -0.45F, 0, 0);
        m.rot(m.weapon, 0.45F, 0, 0);
        if (move == MarksmanEntity.SHOT) {
            float aim = Math.max(a, k);
            m.rot(m.armR, -1.15F * aim - 0.35F * k + tremble * 0.5F, -0.1F * aim, 0);
            m.rot(m.weapon, 1.1F * aim + 0.3F * k, 0, 0);
            m.rot(m.armL, -1.45F * aim, 0.55F * aim, 0);
            m.rot(m.body, -0.05F * a - 0.18F * k, 0.15F * aim, 0);
            m.rot(m.head, 0, -0.15F * aim, 0);
        }
        death(m, e, partial, 10);
        glow(m, e, age, partial);
    }

    static void arcanist(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                         float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        idle(m, age, 0.3F);
        look(m, headYaw, headPitch);
        // Lévitation : flotte, la robe ondule et suit la marche.
        float hover = Mth.sin(age * 0.1F) * 0.8F;
        m.move(m.body, 0, hover - 1.5F, 0);
        m.move(m.robe, 0, hover - 1.5F, 0);
        m.rot(m.robe, 0.05F * Mth.sin(age * 0.13F) + 0.25F * amount, 0, 0.03F * Mth.cos(age * 0.11F));
        m.rot(m.armR, -0.3F, 0, 0);
        m.rot(m.weapon, 0.3F, 0, 0);
        float spin = 0.04F;
        if (move == ArcanistEntity.GLYPH) {
            m.rot(m.armR, -2.1F * a - 1.0F * k + tremble, 0, 0);
            m.rot(m.weapon, 2.1F * a + 0.4F * k, 0, 0);
            m.rot(m.armL, -0.8F * a - 1.2F * k, 0, -0.7F * a);
            m.rot(m.body, -0.15F * a + 0.2F * k, 0, 0);
            m.rot(m.head, -0.3F * a + 0.2F * k, 0, 0);
            spin += 0.35F * a + 0.2F * k;
        } else if (move == ArcanistEntity.MEND) {
            m.rot(m.armR, -1.2F * (a + k), 0, 0.3F * a);
            m.rot(m.weapon, 1.2F * (a + k), 0, 0);
            m.rot(m.armL, -1.3F * a - 1.7F * k, 0, -0.4F * a);
            spin += 0.25F * (a + k);
        }
        m.rot(m.halo, 0, 0, age * spin);
        death(m, e, partial, 6);
        glow(m, e, age, partial);
    }

    static void colossus(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                         float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 0.7F, 1.2F);
        idle(m, age, 0.5F);
        m.rot(m.head, headPitch * Mth.DEG_TO_RAD * 0.4F, headYaw * Mth.DEG_TO_RAD * 0.5F, 0);
        // Bras lourds qui pendent, légèrement en avant.
        m.rot(m.armR, -0.15F, 0, 0.08F);
        m.rot(m.armL, -0.15F, 0, -0.08F);
        if (move == ColossusEntity.CHARGE) {
            m.rot(m.body, 0.45F * a + 0.55F * k + tremble, 0, 0);
            m.rot(m.armR, 0.7F * a - 1.3F * k, 0, 0.2F * a);
            m.rot(m.armL, 0.7F * a - 1.3F * k, 0, -0.2F * a);
            m.rot(m.legR, -0.45F * a, 0, 0);
            m.rot(m.legL, 0.35F * a, 0, 0);
            m.rot(m.head, -0.35F * (a + k), 0, 0);
            m.move(m.body, 0, 1.5F * a, 0);
        } else if (move == ColossusEntity.STOMP) {
            m.rot(m.armR, -2.8F * a - 0.7F * k + tremble, 0, -0.15F * a);
            m.rot(m.armL, -2.8F * a - 0.7F * k - tremble, 0, 0.15F * a);
            m.rot(m.body, -0.25F * a + 0.5F * k, 0, 0);
            m.move(m.body, 0, -1F * a + 2F * k, 0);
        }
        death(m, e, partial, 14);
        glow(m, e, age, partial);
    }

    static void regent(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                       float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        boolean two = e instanceof RegentEntity r && r.inPhaseTwo();
        walk(m, swing, amount, 0.8F, 1.0F);
        idle(m, age, 0.5F);
        m.rot(m.head, headPitch * Mth.DEG_TO_RAD * 0.6F, headYaw * Mth.DEG_TO_RAD * 0.6F, 0);
        // Port royal : masse tenue basse, orbe présenté.
        m.rot(m.armR, -0.35F, 0, 0.05F);
        m.rot(m.weapon, 0.25F, 0, 0);
        m.rot(m.armL, -0.5F, 0.2F, -0.1F);
        switch (move) {
            case RegentEntity.SLAM -> {
                m.rot(m.armR, -2.9F * a - 0.4F * k + tremble, 0, -0.2F * a);
                m.rot(m.armL, -2.6F * a - 0.4F * k - tremble, 0, 0.2F * a);
                m.rot(m.body, -0.3F * a + 0.5F * k, 0, 0);
                m.move(m.body, 0, -1.5F * a + 3F * k, 0);
            }
            case RegentEntity.CHARGE -> {
                m.rot(m.body, 0.4F * a + 0.5F * k + tremble, 0, 0);
                m.rot(m.armR, 0.6F * a - 1.5F * k, 0, 0);
                m.rot(m.armL, -0.6F * a + 0.4F * k, 0, 0);
                m.rot(m.head, -0.3F * (a + k), 0, 0);
            }
            case RegentEntity.VOLLEY -> {
                m.rot(m.armL, -1.1F * a - 1.5F * k + tremble, 0.25F * (a + k), 0);
                m.rot(m.body, 0.05F * a - 0.12F * k, -0.25F * (a + k), 0);
            }
            case RegentEntity.SUMMON -> {
                float up = a + k;
                m.rot(m.armR, -2.0F * up + tremble, 0, 0.6F * up);
                m.rot(m.armL, -2.0F * up - tremble, 0, -0.6F * up);
                m.rot(m.head, -0.45F * up, 0, 0);
                m.rot(m.body, -0.12F * up, 0, 0);
            }
            default -> {
            }
        }
        // Phase 2 : plastrons ouverts sur le cœur, engrenage emballé.
        float open = two ? 1 : 0;
        m.rot(m.plateR, 0, 1.1F * open, 0);
        m.rot(m.plateL, 0, -1.1F * open, 0);
        m.rot(m.gear, 0, 0, age * (two ? 0.09F : 0.02F));
        death(m, e, partial, 18);
        glow(m, e, age, partial);
        if (two) {
            m.glowTint = 0xFF7050;
            m.glowLevel = Math.min(1, m.glowLevel + 0.2F * (1 - dying(e, partial)));
        }
    }
}
