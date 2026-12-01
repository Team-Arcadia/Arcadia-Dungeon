package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.PeaksBulwarkEntity;
import com.arcadia.dungeon.entity.enemy.PeaksCaptainEntity;
import com.arcadia.dungeon.entity.enemy.PeaksGolemEntity;
import com.arcadia.dungeon.entity.enemy.PeaksHoundEntity;
import com.arcadia.dungeon.entity.enemy.PeaksPikemanEntity;
import com.arcadia.dungeon.entity.enemy.PeaksSquireEntity;
import net.minecraft.util.Mth;

import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.a;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.death;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.dying;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.glow;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.idle;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.k;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.look;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.phase;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.sinceStrike;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.tremble;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.walk;

/**
 * Animations des ennemis des Cimes, en code, sur le même principe que {@link EnemyPoses} (repos + a × anticipation +
 * k × coup, lues des données d'entité) : gestes lourds et anguleux de statues qui s'animent, poids dans les épaules.
 * Le boss est dans {@link PeaksBossPoses}.
 */
final class PeaksPoses {

    private PeaksPoses() {}

    static void squire(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                       float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 1.0F, 0.6F);
        idle(m, age, 0.2F);
        look(m, headYaw, headPitch);
        // Garde : targe levée, épée basse pointée devant.
        m.rot(m.armL, -0.7F, 0.4F, 0);
        m.rot(m.armR, -0.3F, 0, 0.05F);
        m.rot(m.weapon, 0.25F, 0, 0);
        if (move == PeaksSquireEntity.SLASH) {
            m.rot(m.armR, -2.4F * a - 0.8F * k + tremble, 0, -0.15F * a);
            m.rot(m.weapon, 0.8F * a + 0.2F * k, 0, 0);
            m.rot(m.body, -0.1F * a + 0.3F * k, 0.35F * a - 0.4F * k, 0);
            m.rot(m.legL, -0.3F * k, 0, 0);
        } else if (move == PeaksSquireEntity.CLEAVE) {
            // Épée ramenée loin sur le côté, puis grand arc à plat.
            m.rot(m.armR, -1.4F * a - 1.2F * k, 1.2F * a - 1.2F * k, 0.4F * a);
            m.rot(m.body, 0.1F * k, 1.0F * a - 1.6F * k + tremble, 0);
            m.rot(m.armL, 0.4F * a, -0.5F * a, 0);
            m.move(m.body, 0, 1.4F * a, 0);
        } else if (move == PeaksSquireEntity.LUNGE) {
            // Ramassé derrière la targe, pointe en avant, puis fente.
            m.rot(m.armR, -1.3F * (a + k) + tremble, 0, 0);
            m.rot(m.weapon, -0.2F * (a + k), 0, 0);
            m.rot(m.body, 0.25F * a + 0.5F * k, -0.3F * (a + k), 0);
            m.rot(m.head, -0.3F * (a + k), 0, 0);
            m.rot(m.legR, 0.5F * k, 0, 0);
            m.rot(m.legL, -0.5F * k, 0, 0);
            m.move(m.body, 0, 1.6F * a, 0);
        }
        death(m, e, partial, 10);
        glow(m, e, age, partial);
    }

    static void bulwark(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                        float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 0.7F, 0.9F);
        idle(m, age, 0.15F);
        look(m, headYaw * 0.5F, headPitch * 0.5F);
        // Derrière le pavois : jambes fléchies, masse sur l'épaule.
        m.rot(m.armR, -0.5F, 0, 0.1F);
        m.rot(m.weapon, -0.9F, 0, 0);
        m.rot(m.body, 0.08F, 0, 0);
        if (move == PeaksBulwarkEntity.SHOVE) {
            // Recul d'un demi-pas, puis tout le poids dans le pavois.
            m.rot(m.body, -0.2F * a + 0.45F * k, 0, 0);
            m.move(m.body, 0, 1.0F * a, 2.5F * a - 5.0F * k);
            m.rot(m.armL, 0.3F * a - 0.7F * k + tremble, 0, 0);
            m.rot(m.legR, 0.4F * k, 0, 0);
            m.rot(m.legL, -0.5F * k, 0, 0);
        } else if (move == PeaksBulwarkEntity.QUAKE) {
            // Masse levée à bout de bras, puis abattue au sol.
            m.rot(m.armR, -2.4F * a + 0.3F * k + tremble, 0, -0.2F * a);
            m.rot(m.weapon, 0.9F * (a + k), 0, 0);
            m.rot(m.body, -0.2F * a + 0.5F * k, 0, 0);
            m.move(m.body, 0, 2.5F * k, 0);
            m.rot(m.armL, 0.2F * a, -0.4F * a, 0);
        } else if (move == PeaksBulwarkEntity.WARD) {
            // Pavois planté au sol devant lui, genou fléchi, masse dressée : il tient la ligne.
            float hold = Math.max(a, k);
            m.move(m.body, 0, 3.0F * hold, 0);
            m.rot(m.legR, -0.7F * hold, 0, 0);
            m.rot(m.legL, 0.5F * hold, 0, 0);
            m.rot(m.armL, 0.25F * hold, 0, 0);
            m.rot(m.armR, -2.0F * hold + tremble, 0, 0.3F * hold);
            m.rot(m.head, 0.2F * hold, 0, 0);
        }
        death(m, e, partial, 9);
        glow(m, e, age, partial);
    }

    static void pikeman(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                        float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 1.0F, 0.5F);
        idle(m, age, 0.2F);
        look(m, headYaw, headPitch);
        // Pique tenue à deux mains, en biais, pointe haute. L'inclinaison de la hampe (aim, négatif : pointe haute)
        // est fixée d'abord, et l'os de l'arme compense le bras et le buste pour la tenir.
        float armX = -0.25F;
        float bodyX = 0;
        float aim = -0.9F;
        m.rot(m.armL, -0.9F, 0.6F, 0);
        if (move == PeaksPikemanEntity.THRUST) {
            // La pique s'abaisse à l'horizontale et recule, puis part droit.
            aim = -0.9F * (1 - Math.max(a, k));
            armX += 0.5F * a - 1.0F * k + tremble;
            bodyX = -0.1F * a + 0.35F * k;
            m.move(m.armR, 0, 0, 3.0F * a - 4.0F * k);
            m.rot(m.body, 0, 0.3F * a - 0.3F * k, 0);
            m.rot(m.legR, 0.4F * k, 0, 0);
            m.rot(m.legL, -0.5F * k, 0, 0);
        } else if (move == PeaksPikemanEntity.SWEEP) {
            // Pique à l'horizontale, bras tendu, grand tour du buste.
            float hold = Math.max(a, k);
            aim = -0.9F * (1 - hold) + 0.12F * hold;
            armX += -1.1F * hold;
            m.rot(m.armR, 0, 0.9F * a - 1.4F * k, 0);
            m.rot(m.body, 0, 1.3F * a - 2.6F * k + tremble, 0);
            m.move(m.body, 0, 1.0F * a, 0);
        } else if (move == PeaksPikemanEntity.BACKSTEP) {
            // Bond en arrière jambes repliées, pique déjà pointée à l'horizontale, puis riposte.
            float since = sinceStrike(e, partial);
            float out = since < 0 ? 0 : Mth.clamp((since - PeaksPikemanEntity.REPLY_WARN + 3) / 3F, 0, 1)
                    * (1 - Mth.clamp((since - PeaksPikemanEntity.REPLY_WARN - 3) / 8F, 0, 1));
            float hold = since < 0 ? a : 1 - Mth.clamp((since - PeaksPikemanEntity.REPLY_WARN - 6) / 6F, 0, 1);
            aim = -0.9F * (1 - hold);
            armX += 0.45F * hold * (1 - out) - 1.0F * out;
            bodyX = 0.15F * hold + 0.3F * out;
            m.move(m.armR, 0, 0, 3.0F * hold * (1 - out) - 4.0F * out);
            m.rot(m.legR, -0.6F * (since < 0 ? a : 0), 0, 0);
            m.rot(m.legL, 0.5F * (since < 0 ? a : 0) - 0.5F * out, 0, 0);
        }
        m.rot(m.armR, armX, 0, 0);
        m.rot(m.body, bodyX, 0, 0);
        m.rot(m.weapon, aim - armX - bodyX, 0, 0);
        death(m, e, partial, 10);
        glow(m, e, age, partial);
    }

    static void hound(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                      float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        // Galop : antérieurs et postérieurs opposés, échine qui ondule.
        float c = Mth.cos(swing * 0.9F);
        float s = Mth.sin(swing * 0.9F);
        m.rot(m.legR, c * 0.9F * amount, 0, 0);
        m.rot(m.legL, -c * 0.9F * amount, 0, 0);
        m.rot(m.hindR, -c * 0.9F * amount, 0, 0);
        m.rot(m.hindL, c * 0.9F * amount, 0, 0);
        m.rot(m.body, s * 0.06F * amount, 0, 0);
        m.move(m.body, 0, Math.abs(s) * 0.8F * amount + Mth.sin(age * 0.1F) * 0.2F, 0);
        m.rot(m.tail, -0.3F + Mth.sin(age * 0.2F) * 0.15F, Mth.sin(age * 0.13F) * 0.3F, 0);
        m.rot(m.head, headPitch * Mth.DEG_TO_RAD * 0.6F, headYaw * Mth.DEG_TO_RAD * 0.6F, 0);
        m.rot(m.jaw, 0.08F + 0.05F * Mth.sin(age * 0.3F), 0, 0);
        if (move == PeaksHoundEntity.BITE) {
            m.rot(m.head, -0.5F * a + 0.35F * k, 0, tremble * 2);
            m.rot(m.jaw, 0.9F * a - 0.1F * k, 0, 0);
            m.move(m.body, 0, 1.0F * a, 1.5F * a - 3.0F * k);
            m.rot(m.body, 0.1F * a - 0.1F * k, 0, 0);
        } else if (move == PeaksHoundEntity.POUNCE) {
            // Ramassé sur l'arrière-train, puis étiré en vol, gueule ouverte.
            float since = sinceStrike(e, partial);
            float air = since < 0 ? 0 : 1 - Mth.clamp((since - PeaksHoundEntity.POUNCE_AIR) / 4F, 0, 1);
            m.move(m.body, 0, 2.2F * a, 1.5F * a);
            m.rot(m.body, -0.25F * a - 0.35F * air, 0, tremble);
            m.rot(m.hindR, -0.6F * a + 1.0F * air, 0, 0);
            m.rot(m.hindL, -0.6F * a + 1.0F * air, 0, 0);
            m.rot(m.legR, 0.3F * a - 1.1F * air, 0, 0);
            m.rot(m.legL, 0.3F * a - 1.1F * air, 0, 0);
            m.rot(m.jaw, 0.4F * a + 0.9F * air, 0, 0);
            m.rot(m.head, 0.2F * a - 0.2F * air, 0, 0);
        } else if (move == PeaksHoundEntity.DART) {
            // Ventre à terre, tête basse.
            m.move(m.body, 0, 1.6F * (a + k), 0);
            m.rot(m.head, 0.35F * (a + k), 0, 0);
            m.rot(m.body, 0.12F * (a + k), 0, tremble);
            m.rot(m.jaw, 0.5F * k, 0, 0);
        }
        float d = dying(e, partial);
        if (d > 0) {
            float f = FxCurves.easeInCubic(d);
            m.rot(m.body, 0, 0, 1.4F * f);
            m.move(m.body, 0, 5.0F * f, 0);
            m.rot(m.legR, 0.8F * f, 0, 0);
            m.rot(m.legL, 0.6F * f, 0, 0);
            m.rot(m.hindR, -0.7F * f, 0, 0);
            m.rot(m.hindL, -0.5F * f, 0, 0);
            m.rot(m.head, 0.5F * f, 0, 0);
            m.rot(m.jaw, 0.6F * f, 0, 0);
        }
        glow(m, e, age, partial);
    }

    static void golem(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                      float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 0.6F, 1.2F);
        idle(m, age, 0.35F);
        look(m, headYaw * 0.4F, headPitch * 0.4F);
        // Balancement latéral des épaules à chaque pas : une masse qui roule.
        m.rot(m.body, 0, 0, Mth.sin(swing * 0.6662F) * 0.08F * amount);
        boolean holds = false;
        if (move == PeaksGolemEntity.HURL) {
            holds = sinceStrike(e, partial) < 0;
            // Le poing droit arrache un rocher et monte loin derrière la tête, puis fouette vers l'avant.
            m.rot(m.armR, -2.9F * a - 1.0F * k + tremble, 0, 0);
            m.rot(m.body, -0.15F * a + 0.4F * k, 0.2F * a - 0.3F * k, 0);
            m.rot(m.armL, 0.35F * a - 0.3F * k, 0, 0);
            m.rot(m.legR, 0.3F * k, 0, 0);
        } else if (move == PeaksGolemEntity.BARRAGE) {
            // Trois lancers : les poings alternent, un par rocher.
            float since = sinceStrike(e, partial);
            holds = since < PeaksGolemEntity.BARRAGE_STEP * (PeaksGolemEntity.BARRAGE_ROCKS - 1);
            float beat = since < 0 ? 0 : (since % PeaksGolemEntity.BARRAGE_STEP) / PeaksGolemEntity.BARRAGE_STEP;
            float throwing = since < 0 || !holds && since > PeaksGolemEntity.BARRAGE_STEP * PeaksGolemEntity.BARRAGE_ROCKS
                    ? 0 : 1 - beat;
            m.rot(m.armR, -2.8F * Math.max(a, 1 - throwing) * (since < 0 || holds ? 1 : k) - 1.2F * throwing
                    + tremble, 0, 0);
            m.rot(m.armL, -2.2F * a - 0.4F * k, 0, 0.3F * a);
            m.rot(m.body, -0.35F * a + 0.3F * throwing, 0, 0);
            m.move(m.body, 0, 1.5F * a, 0);
        } else if (move == PeaksGolemEntity.QUAKE) {
            // Les deux poings joints au-dessus de la tête, puis écrasés au sol.
            m.rot(m.armR, -2.9F * a - 0.9F * k + tremble, 0, 0.5F * a);
            m.rot(m.armL, -2.9F * a - 0.9F * k - tremble, 0, -0.5F * a);
            m.rot(m.body, -0.3F * a + 0.7F * k, 0, 0);
            m.move(m.body, 0, 3.0F * k, 0);
            m.rot(m.legR, -0.3F * k, 0, 0);
            m.rot(m.legL, -0.3F * k, 0, 0);
        }
        if (!holds) {
            m.hide(m.boulder);
        }
        float d = dying(e, partial);
        if (d > 0) {
            // Il se disloque : les bras tombent, le torse s'affaisse sur les jambes.
            m.plain = true;
            float f = FxCurves.easeInCubic(d);
            m.move(m.armR, 3 * f, 22 * f, 0);
            m.move(m.armL, -3 * f, 22 * f, 0);
            m.rot(m.armR, 0, 0, 0.9F * f);
            m.rot(m.armL, 0, 0, -0.9F * f);
            m.move(m.body, 0, 12 * f, 0);
            m.rot(m.body, 0.5F * f, 0, 0.1F * f);
            m.rot(m.head, 0.6F * f, 0, 0);
            m.rot(m.legR, 0, 0, 0.5F * f);
            m.rot(m.legL, 0, 0, -0.5F * f);
        }
        glow(m, e, age, partial);
    }

    static void captain(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                        float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        walk(m, swing, amount, 0.9F, 0.6F);
        idle(m, age, 0.25F);
        look(m, headYaw, headPitch);
        boolean planted = e instanceof PeaksCaptainEntity captain && captain.bannerUp();
        if (planted && move != PeaksCaptainEntity.PLANT) {
            m.hide(m.banner);
        }
        // Cape et bannière portée : elles traînent à la marche et respirent au repos.
        float sway = Mth.sin(age * 0.09F) * 0.05F;
        m.rot(m.cape, 0.12F + 0.5F * amount + sway, 0, 0);
        m.rot(m.banner, 0.1F * amount + sway * 0.5F, 0, sway);
        // Port altier : épée basse, main gauche sur la hanche.
        m.rot(m.armR, -0.2F, 0, 0.08F);
        m.rot(m.weapon, 0.35F, 0, 0);
        m.rot(m.armL, 0.1F, 0, -0.25F);
        if (move == PeaksCaptainEntity.CLEAVE) {
            // À deux mains par-dessus l'épaule, puis taille large.
            m.rot(m.armR, -2.6F * a - 0.7F * k + tremble, 0.3F * a - 0.5F * k, -0.2F * a);
            m.rot(m.armL, -1.6F * a - 0.9F * k, -0.8F * a, 0.25F);
            m.rot(m.weapon, 0.7F * a + 0.2F * k, 0, 0);
            m.rot(m.body, -0.15F * a + 0.4F * k, 0.4F * a - 0.6F * k, 0);
            m.rot(m.legL, -0.4F * k, 0, 0);
            m.rot(m.legR, 0.3F * k, 0, 0);
        } else if (move == PeaksCaptainEntity.CHARGE) {
            // Épée pointée, épaule en avant, cape à l'horizontale.
            m.rot(m.armR, -1.4F * (a + k) + tremble, 0, 0);
            m.rot(m.weapon, -0.15F, 0, 0);
            m.rot(m.body, 0.25F * a + 0.5F * k, -0.3F * (a + k), 0);
            m.rot(m.head, -0.3F * (a + k), 0, 0);
            m.rot(m.cape, 0.9F * k, 0, 0);
            m.move(m.body, 0, 1.5F * a, 0);
        } else if (move == PeaksCaptainEntity.RALLY) {
            // Épée dressée vers le ciel, tête rejetée en arrière : l'appel.
            float up = Math.max(a, k);
            m.rot(m.armR, -3.0F * up + tremble, 0, -0.1F * up);
            m.rot(m.weapon, 0.3F * up, 0, 0);
            m.rot(m.head, -0.4F * up, 0, 0);
            m.rot(m.body, -0.15F * up, 0, 0);
            m.rot(m.armL, 0, 0, -0.5F * up);
        } else if (move == PeaksCaptainEntity.PLANT) {
            // La main gauche saisit la hampe dans le dos, la lève, puis la fiche en terre devant lui.
            m.rot(m.armL, -2.6F * a - 1.1F * k + tremble, 0, 0.4F * a);
            m.rot(m.body, -0.1F * a + 0.45F * k, -0.3F * a, 0);
            m.move(m.body, 0, 2.0F * k, 0);
            if (planted) {
                m.hide(m.banner);
            } else {
                m.rot(m.banner, -0.5F * a, 0, 0);
                m.move(m.banner, 0, -3.0F * a, 0);
            }
        } else if (move == PeaksCaptainEntity.STAGGER) {
            // Un genou à terre, appuyé sur son épée, tête basse : la fenêtre.
            float down = Math.max(a, k);
            m.move(m.body, 0, 5.0F * down, 0);
            m.rot(m.legR, -1.3F * down, 0, 0);
            m.rot(m.legL, 0.6F * down, 0, 0);
            m.move(m.legL, 0, 0, 3.0F * down);
            m.rot(m.body, 0.4F * down, 0, 0);
            m.rot(m.head, 0.5F * down, 0, 0.1F * down);
            m.rot(m.armR, -0.9F * down, 0, 0);
            m.rot(m.weapon, 1.2F * down, 0, 0);
            m.rot(m.armL, 0.3F * down, 0, 0);
        }
        death(m, e, partial, 12);
        glow(m, e, age, partial);
    }

    /** Bannière plantée : l'étoffe ondule en trois pans, bat plus fort à chaque battement, la hampe s'abat à la fin. */
    static void banner(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                       float headYaw, float headPitch) {
        phase(e, partial, age);
        float hit = e.hurtTime > 0 ? (e.hurtTime - partial) / 10F : 0;
        float wind = 0.1F + 0.25F * hit;
        m.rot(m.cloth1, Mth.sin(age * 0.11F) * wind, 0, Mth.sin(age * 0.07F) * wind * 0.4F);
        m.rot(m.cloth2, Mth.sin(age * 0.11F - 0.9F) * wind * 1.4F, 0, 0);
        m.rot(m.cloth3, Mth.sin(age * 0.11F - 1.8F) * wind * 1.8F, 0, 0);
        m.rot(m.body, 0, 0, Mth.sin(age * 0.05F) * 0.015F + hit * 0.08F * Mth.sin(age * 2.2F));
        float d = dying(e, partial);
        if (d > 0) {
            float f = FxCurves.easeInCubic(d);
            m.rot(m.body, 1.45F * f, 0, 0.2F * f);
            m.plain = true;
            m.rot(m.cloth1, -0.8F * f, 0, 0);
            m.rot(m.cloth2, -0.4F * f, 0, 0);
        }
        // Le cristal du fleuron bat comme un cœur : c'est lui qui galvanise.
        float beat = FxCurves.pulse(age, 40, 0.3F);
        m.glowLevel = Mth.clamp((0.55F + 0.45F * beat) * (1 - d), 0, 1);
    }
}
