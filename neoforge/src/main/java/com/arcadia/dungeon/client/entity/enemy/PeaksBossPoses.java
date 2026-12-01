package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import net.minecraft.util.Mth;

import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.a;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.dying;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.k;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.look;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.phase;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.tremble;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.walk;

/**
 * Animations du champion des cimes : un colosse, donc des gestes lents à venir et violents à tomber. Épée tenue à
 * deux mains, couronne de monolithes qui tourne lentement, cape lourde. La lueur monte avec les phases (ambre, puis
 * presque blanche quand l'arène s'effondre) et s'éteint à sa mort, où il tombe à genoux avant de se disloquer.
 */
final class PeaksBossPoses {

    private PeaksBossPoses() {}

    static void champion(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                         float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        int stage = e instanceof PeaksChampionEntity champion ? champion.phase() : 1;
        walk(m, swing, amount, 0.6F, 1.0F);
        float breath = Mth.sin(age * 0.05F);
        m.move(m.body, 0, breath * 0.4F, 0);
        look(m, headYaw * 0.5F, headPitch * 0.5F);
        m.rot(m.halo, 0, age * 0.01F * stage, 0);
        m.move(m.halo, 0, -0.6F + breath * 0.5F - 1.5F * a, 0);
        m.rot(m.cape, 0.1F + 0.45F * amount + breath * 0.03F, 0, 0);
        m.rot(m.plateR, 0, 0, 0.03F * breath);
        m.rot(m.plateL, 0, 0, -0.03F * breath);
        // Garde : épée colossale tenue basse devant lui, à deux mains.
        m.rot(m.armR, -0.45F, -0.25F, 0.05F);
        m.rot(m.armL, -0.6F, 0.55F, 0);
        m.rot(m.weapon, 0.5F, 0, 0);
        if (move == PeaksChampionEntity.CLEAVE) {
            // Par-dessus la tête, puis fendue jusqu'au sol.
            m.rot(m.armR, -2.5F * a - 0.5F * k + tremble, 0.25F * a, 0);
            m.rot(m.armL, -2.2F * a - 0.3F * k + tremble, -0.3F * a, 0);
            m.rot(m.weapon, 0.6F * a + 0.4F * k, 0, 0);
            m.rot(m.body, -0.25F * a + 0.55F * k, 0, 0);
            m.rot(m.head, -0.2F * a + 0.2F * k, 0, 0);
            m.move(m.body, 0, 2.5F * k, 0);
            m.rot(m.legL, -0.4F * k, 0, 0);
            m.rot(m.legR, 0.35F * k, 0, 0);
        } else if (move == PeaksChampionEntity.SWEEP) {
            // Épée ramenée derrière lui à plat, puis un tour complet du buste.
            m.rot(m.armR, -1.5F * (a + k), 1.3F * a - 1.3F * k, 0.3F * a);
            m.rot(m.armL, -1.2F * (a + k), 0.6F * a - 1.0F * k, 0);
            m.rot(m.weapon, -0.3F * (a + k), 0, 0);
            m.rot(m.body, 0.1F * k, 1.2F * a - 2.4F * k + tremble, 0);
            m.move(m.body, 0, 2.0F * a, 0);
            m.rot(m.cape, 0.6F * k, 0, 0);
        } else if (move == PeaksChampionEntity.LUNGE) {
            // Épée pointée comme une lance, tout le corps derrière.
            m.rot(m.armR, -1.2F * (a + k) + tremble, 0.25F, 0);
            m.rot(m.armL, -1.0F * (a + k), -0.2F, 0);
            m.rot(m.weapon, -0.45F, 0, 0);
            m.rot(m.body, 0.2F * a + 0.5F * k, 0, 0);
            m.rot(m.head, -0.25F * (a + k), 0, 0);
            m.rot(m.cape, 1.0F * k, 0, 0);
            m.move(m.body, 0, 2.0F * a, 0);
        } else if (move == PeaksChampionEntity.PILLARS) {
            // Le poing gauche se lève, paume ouverte vers le ciel, puis s'abat : la roche lui obéit.
            m.rot(m.armL, -2.9F * a - 0.4F * k - tremble, 0, 0.5F * a);
            m.rot(m.armR, 0.2F * a, 0, 0);
            m.rot(m.body, -0.2F * a + 0.4F * k, 0.2F * a, 0);
            m.rot(m.head, -0.3F * a + 0.3F * k, 0, 0);
            m.move(m.body, 0, 3.0F * k, 0);
        } else if (move == PeaksChampionEntity.SHOCKWAVE) {
            // Épée brandie à la verticale, longuement, puis fichée dans la roche : l'onde part de là.
            m.rot(m.armR, -2.9F * a - 1.0F * k + tremble, 0.2F * a, 0);
            m.rot(m.armL, -2.7F * a - 0.9F * k + tremble, -0.25F * a, 0);
            m.rot(m.weapon, 0.3F * a + 1.3F * k, 0, 0);
            m.rot(m.body, -0.3F * a + 0.5F * k, 0, 0);
            m.rot(m.head, -0.4F * a + 0.4F * k, 0, 0);
            m.move(m.body, 0, 4.0F * k, 0);
            m.rot(m.legR, -0.5F * k, 0, 0);
        } else if (move == PeaksChampionEntity.PLUNGE) {
            // Lame retournée pointe en bas, levée, puis plantée : il reste un genou à terre, appuyé dessus.
            m.rot(m.armR, -1.9F * a - 0.9F * k + tremble, 0.2F, 0);
            m.rot(m.armL, -1.7F * a - 0.8F * k, -0.3F, 0);
            m.rot(m.weapon, 1.2F * a + 1.1F * k, 0, 0);
            m.move(m.weapon, 0, -6.0F * a, 0);
            m.rot(m.body, -0.1F * a + 0.45F * k, 0, 0);
            m.move(m.body, 0, 6.0F * k, 0);
            m.rot(m.legR, -1.2F * k, 0, 0);
            m.rot(m.legL, 0.5F * k, 0, 0);
            m.rot(m.head, 0.45F * k, 0, 0);
        }
        float d = dying(e, partial);
        if (d > 0) {
            fall(m, d, age);
            m.plain = true;
        }
        float level = 0.55F + 0.12F * stage + 0.1F * breath + 0.35F * a + 0.4F * k + tremble * 4;
        m.glowLevel = Mth.clamp(level * (1 - FxCurves.easeInCubic(d)), 0, 1);
        m.glowTint = stage >= 3 ? 0xFFF0D8 : 0xFFFFFF;
    }

    /** Mort en deux temps : à genoux, l'épée lui échappe ; puis épaulières, couronne et bras se détachent. */
    private static void fall(EnemyModel<?> m, float d, float age) {
        float kneel = FxCurves.easeOutCubic(Math.min(1, d / 0.4F));
        float crumble = FxCurves.easeInCubic(Mth.clamp((d - 0.4F) / 0.6F, 0, 1));
        float shake = (1 - crumble) * Mth.sin(age * 2.4F) * 0.03F;
        m.move(m.body, 0, 8.0F * kneel + 18.0F * crumble, 0);
        m.rot(m.body, 0.35F * kneel + 0.7F * crumble + shake, 0, 0.12F * crumble);
        m.rot(m.legR, -1.3F * kneel, 0, 0.3F * crumble);
        m.rot(m.legL, -1.1F * kneel, 0, -0.3F * crumble);
        m.move(m.legR, 0, 6.0F * crumble, 0);
        m.move(m.legL, 0, 6.0F * crumble, 0);
        m.rot(m.head, 0.5F * kneel + shake * 2, 0, 0.2F * crumble);
        m.rot(m.armR, 0.5F * kneel, 0, 0.3F * kneel + 0.8F * crumble);
        m.rot(m.armL, 0.7F * kneel, 0, -0.3F * kneel - 0.8F * crumble);
        m.rot(m.weapon, 1.3F * kneel, 0, 0.6F * crumble);
        m.move(m.armR, 4.0F * crumble, 14.0F * crumble, 0);
        m.move(m.armL, -4.0F * crumble, 14.0F * crumble, 0);
        m.move(m.plateR, 5.0F * crumble, 10.0F * crumble, 2.0F * crumble);
        m.move(m.plateL, -5.0F * crumble, 10.0F * crumble, -2.0F * crumble);
        m.rot(m.plateR, 0, 0, 1.0F * crumble);
        m.rot(m.plateL, 0, 0, -1.0F * crumble);
        m.move(m.halo, 0, 16.0F * crumble, -6.0F * crumble);
        m.rot(m.halo, 0.9F * crumble, 0, 0.4F * crumble);
        m.rot(m.cape, 0.8F * kneel, 0, 0);
    }
}
