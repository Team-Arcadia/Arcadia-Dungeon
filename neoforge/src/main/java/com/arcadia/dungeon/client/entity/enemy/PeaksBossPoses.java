package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.a;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.k;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.look;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.phase;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.tremble;
import static com.arcadia.dungeon.client.entity.enemy.EnemyPoses.walk;

/**
 * Animations du champion des cimes : un colosse, donc des gestes lents à venir et violents à tomber. Son épée est
 * plus haute que lui : au repos il la traîne derrière lui, pointe au sol, l'épaule droite basse ; dès la phase 2 il
 * la tient en garde à deux mains ; chaque coup lourd se porte à deux mains, buste de profil. La tenue (poignée dans
 * les poings, lame qui ne traverse rien) est résolue par {@link PeaksSwordGrip} : ici, chaque pose dit seulement où
 * est la main droite, où va la lame et si la main gauche tient. La lueur monte avec les phases et s'éteint par
 * vagues à sa mort, mise en scène sur 3,5 s ({@link #death}).
 */
final class PeaksBossPoses {

    private PeaksBossPoses() {}

    private static final PeaksSwordGrip GRIP = new PeaksSwordGrip();
    private static final int VEINS_ARM_R = bone("veins_arm_r");
    private static final int VEINS_ARM_L = bone("veins_arm_l");
    private static final int VEINS_LEG_R = bone("veins_leg_r");
    private static final int VEINS_LEG_L = bone("veins_leg_l");
    private static final int EYES = bone("eyes");
    private static final int HALO_GLOW = bone("halo_glow");
    private static final int BLADE_EDGE = bone("blade_edge");

    /** Temps de la mort, en ticks (les mêmes que les effets, {@code client.fx.PeaksFx}). */
    private static final float PLANT = PeaksChampionEntity.DEATH_PLANT;
    private static final float KNEES = PeaksChampionEntity.DEATH_KNEES;
    private static final float CRACK = PeaksChampionEntity.DEATH_CRACK;
    private static final float CRUMBLE = PeaksChampionEntity.DEATH_CRUMBLE;
    private static final float GONE = PeaksChampionEntity.DEATH_SCENE;

    // Poids du geste en cours : repos, anticipation, coup (somme 1).
    private static float w0;
    private static float wa;
    private static float wk;
    // Entrée : à genoux, effort, lever, rugissement.
    private static float kneel;
    private static float strain;
    private static float lift;
    private static float roar;

    private static int bone(String name) {
        for (int i = 0; i < PeaksChampionGeometry.NAMES.length; i++) {
            if (PeaksChampionGeometry.NAMES[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static float mix(float rest, float windup, float strike) {
        return w0 * rest + wa * windup + wk * strike;
    }

    static void champion(EnemyModel<?> m, EnemyEntity e, float swing, float amount, float age, float partial,
                         float headYaw, float headPitch) {
        int move = phase(e, partial, age);
        PeaksChampionEntity champion = e instanceof PeaksChampionEntity c ? c : null;
        int stage = champion != null ? champion.phase() : 1;
        float dead = e.deathTime > 0 ? e.deathTime + partial : 0;
        // La pose de vivant s'efface au début de la mort : la suite ne dépend plus de la phase.
        float alive = 1 - FxCurves.smoothstep(2F, 14F, dead);
        float guard = stage >= 2 ? 1 : 0;
        float heavy = stage >= 3 ? 1 : 0;
        float sum = Math.max(1, a + k);
        wa = a / sum;
        wk = k / sum;
        w0 = 1 - wa - wk;
        walk(m, swing, amount, 0.6F, 1.0F);
        float stride = Mth.cos(swing * 0.6662F) * amount;
        // Respiration : lente, plus courte et plus ample quand l'arène s'effondre.
        float breath = Mth.sin(age * (0.05F + 0.03F * heavy)) * alive;
        look(m, headYaw * 0.5F, headPitch * 0.5F);
        m.rot(m.halo, 0, age * 0.01F * stage, 0);
        m.move(m.halo, 0, -0.6F + breath * 0.5F - 1.5F * a, 0);
        m.rot(m.cape, 0.1F + 0.45F * amount + breath * 0.03F, 0, 0);
        m.rot(m.plateR, 0, 0, 0.03F * breath);
        m.rot(m.plateL, 0, 0, -0.03F * breath);
        // Buste au repos : penché, l'épaule droite basse sous le poids de l'épée traînée ; de trois quarts en garde.
        float restX = 0.10F - 0.04F * guard + 0.06F * heavy;
        float restY = -0.35F * guard;
        float restZ = -0.07F * (1 - guard);
        float bx = restX;
        float by = restY;
        float bz = restZ;
        float drop = 0;
        float headX = 0;
        if (move == PeaksChampionEntity.CLEAVE) {
            // Levée à deux mains devant le front, lame en arrière ; puis fendue jusqu'au sol, l'épaule droite devant.
            bx = mix(restX, -0.22F, 0.5F);
            by = mix(restY, -0.5F, -0.9F);
            drop = 2.5F * wk;
            headX = -0.2F * wa + 0.15F * wk;
            m.rot(m.legL, 0.4F * k, 0, 0);
            m.rot(m.legR, -0.35F * k, 0, 0);
        } else if (move == PeaksChampionEntity.SWEEP) {
            // Buste vrillé, lame à plat ramenée derrière lui ; puis un tour presque complet.
            bx = mix(restX, 0.1F, 0.2F);
            by = mix(restY, 1.2F, -2.4F);
            drop = 2.0F * wa;
            m.rot(m.cape, 0.6F * k, 0, 0);
        } else if (move == PeaksChampionEntity.LUNGE) {
            // De profil, l'épée ramenée contre lui à hauteur de poitrine ; puis tout le corps derrière la pointe.
            bx = mix(restX, 0.15F, 0.45F);
            by = mix(restY, -1.1F, -0.7F);
            drop = 2.0F * (wa + wk);
            m.rot(m.cape, 1.0F * k, 0, 0);
            m.rot(m.legR, -0.45F * k, 0, 0);
            m.rot(m.legL, 0.45F * k, 0, 0);
        } else if (move == PeaksChampionEntity.PILLARS) {
            // Le poing gauche se lève, paume ouverte vers le ciel, puis s'abat : la roche lui obéit.
            bx = mix(restX, -0.2F, 0.4F);
            by = mix(restY, 0.2F, 0);
            drop = 3.0F * wk;
            headX = -0.3F * wa + 0.3F * wk;
        } else if (move == PeaksChampionEntity.SHOCKWAVE) {
            // Épée brandie à la verticale devant lui, longuement, puis fichée dans la roche : l'onde part de là.
            bx = mix(restX, -0.25F, 0.5F);
            by = mix(restY, 0, 0);
            bz = mix(restZ, 0, 0);
            drop = 4.0F * wk;
            headX = -0.4F * wa + 0.2F * wk;
            m.rot(m.legR, -0.5F * k, 0, 0);
        } else if (move == PeaksChampionEntity.PLUNGE) {
            // Lame retournée pointe en bas, levée, puis plantée : il reste un genou à terre, appuyé dessus.
            bx = mix(restX, -0.1F, 0.45F);
            by = mix(restY, 0, 0);
            bz = mix(restZ, 0, 0);
            drop = 6.0F * wk;
            headX = 0.2F * wk;
            m.rot(m.legR, -1.2F * k, 0, 0);
            m.rot(m.legL, 0.5F * k, 0, 0);
        }
        bx *= alive;
        by *= alive;
        bz *= alive;
        float intro = champion != null ? champion.introProgress(partial) : -1;
        float lit = 1;
        kneel = 0;
        strain = 0;
        lift = 0;
        roar = 0;
        if (intro >= 0) {
            lit = FxCurves.smoothstep(0.22F, STRAIN + 0.4F, intro);
            // Figé : pas de regard qui suit le joueur.
            look(m, -headYaw * 0.5F, -headPitch * 0.5F);
            bx += entrance(m, intro, age);
            drop += (6.5F - 1.5F * strain) * kneel;
        }
        if (dead > 0) {
            bx += death(m, dead, age);
            // Même hauteur qu'à genoux dans l'entrée (un genou à terre), pas plus bas.
            drop += 1.5F * FxCurves.smoothstep(13F, PLANT, dead) + KNEEL_DROP * knees(dead);
            m.plain = true;
        }
        m.rot(m.body, bx + breath * 0.015F + tremble, by, bz);
        m.move(m.body, 0, drop + breath * 0.4F * (1 + 0.6F * heavy), 0);
        // La tête garde l'adversaire en vue quand le buste se met de profil.
        m.rot(m.head, headX, Mth.clamp(-by * 0.8F, -1.1F, 1.1F), 0);
        hold(m, move, guard, heavy, stride, dead);
        float level = 0.55F + 0.12F * stage + 0.1F * breath + 0.35F * a + 0.4F * k + tremble * 4;
        // Entrée : presque éteint à genoux, ses filons d'ambre s'allument quand il force, à blanc au rugissement.
        level = level * (0.12F + 0.88F * lit) + 0.5F * roar;
        m.glowLevel = Mth.clamp(level, 0, 1);
        m.glowTint = stage >= 3 ? 0xFFF0D8 : 0xFFFFFF;
        if (dead > 0) {
            fade(m, dead, age);
        }
    }

    /** Tenue de l'épée pour la pose en cours : clés du repos, du geste, de l'entrée et de la mort, puis résolution. */
    private static void hold(EnemyModel<?> m, int move, float guard, float heavy, float stride, float dead) {
        ModelPart body = m.part(m.body);
        PeaksSwordGrip g = GRIP;
        g.body(body.x, body.y, body.z, body.xRot, body.yRot, body.zRot);
        // Repos : traînée derrière lui, pointe au sol, d'une main ; le bras gauche pend et balance avec la marche.
        g.start(-17, 1, 5 + 2.5F * stride, -0.07F, 0.37F, 0.92F, 0);
        g.keyTip(1, -17, 1, 5 + 2.5F * stride, -21, 0, 54.5F + 2.5F * stride, 0);
        g.left(1, 0.12F, 1, -0.1F - 0.35F * stride);
        // Phases 2 et 3 : garde haute à deux mains, lame dressée en travers devant lui (plus basse, menaçante, en 3).
        g.key(guard, -2, -10, -13.5F, -0.73F - 0.07F * heavy, -0.63F + 0.2F * heavy, -0.26F - 0.1F * heavy, 1);
        float windup = w0 + wa > 0 ? wa / (w0 + wa) : 0;
        if (move == PeaksChampionEntity.CLEAVE) {
            g.keyDir(windup, -2, -30, -12, -0.1F, -0.85F, 0.5F, 1);
            g.keyTip(wk, -8, -2, -15, -4, 1, -62, 1);
        } else if (move == PeaksChampionEntity.SWEEP) {
            g.key(windup, 0, -8, -16, -0.88F, 0.3F, -0.36F, 1);
            g.key(wk, 0, -8, -16, -0.88F, 0.3F, -0.36F, 1);
            g.edge(Math.min(1, wa + wk), 0, 0, 1);
        } else if (move == PeaksChampionEntity.LUNGE) {
            g.keyTip(windup, -2, -9, -15, 0, -24, -50, 1);
            g.keyTip(wk, -10, -10, -16, 0, -14, -80, 1);
        } else if (move == PeaksChampionEntity.PILLARS) {
            g.keyTip(Math.min(1, wa + wk), -17, 1, 5, -21, 0, 54.5F, 0);
            g.left(windup, 0.25F, -1, -0.15F);
            g.left(wk, 0.1F, 0.5F, -0.85F);
        } else if (move == PeaksChampionEntity.SHOCKWAVE) {
            g.keyDir(windup, 0, -23, -17, 0, -0.95F, 0.3F, 1);
            g.keyTip(wk, 0, -20, -14, 0, 13, -26, 1);
            g.edge(wk, 1, 0, 0);
        } else if (move == PeaksChampionEntity.PLUNGE) {
            g.keyDir(windup, 0, -18, -15, 0, 0.75F, -0.66F, 1);
            g.keyTip(wk, 0, -20, -14, 0, 13, -24, 1);
            g.edge(Math.min(1, wa + wk), 1, 0, 0);
        }
        // Entrée : les deux mains sur l'épée fichée dans la roche, qui remonte quand il force ; arrachée, elle part
        // au-dessus de sa tête ; au rugissement, l'épée écartée d'un côté, le poing de l'autre.
        if (kneel > 0) {
            g.keyTip(kneel, 0, -24 - 4 * strain, -13 + 3 * strain, 0, 14, -19, 1);
            g.edge(kneel, 1, 0, 0);
        }
        g.keyDir(lift, -2, -30, -12, 0, -0.95F, 0.3F, 1);
        g.keyDir(roar, -30, -10, -4, -0.7F, 0.5F, 0.2F, 0);
        g.left(roar, 0.85F, 0.35F, 0.1F);
        float fallen = 0;
        if (dead > 0) {
            // Il vacille, l'épée basse devant lui, un bras écarté ; puis la plante à deux mains et s'y retient.
            float reel = FxCurves.smoothstep(0F, 8F, dead) * (1 - FxCurves.smoothstep(12F, 18F, dead));
            float plant = FxCurves.easeInCubic(Mth.clamp((dead - 12F) / (PLANT - 12F), 0, 1));
            g.keyDir(reel, -20, -2, -8, -0.3F, 0.5F, -0.8F, 0);
            g.left(reel, 0.7F, 0.6F, -0.3F);
            if (dead >= CRUMBLE) {
                // L'épée reste où elle était quand il s'effrite : relevée sur la pose à genoux, puis figée.
                g.body(0, -22 + 1.5F + KNEEL_DROP, 0, 0.4F, 0, 0);
                g.keyTip(1, HAND_X, HAND_Y, HAND_Z, 0, TIP_Y, TIP_Z, 1);
                g.edge(1, 1, 0, 0);
                g.solve();
                float hx = g.handX;
                float hy = g.handY;
                float hz = g.handZ;
                float dx = (g.tipX - hx) / PeaksSwordGrip.REACH;
                float dy = (g.tipY - hy) / PeaksSwordGrip.REACH;
                float dz = (g.tipZ - hz) / PeaksSwordGrip.REACH;
                g.body(body.x, body.y, body.z, body.xRot, body.yRot, body.zRot);
                fallen = FxCurves.easeInCubic(Mth.clamp((dead - 52F) / 8F, 0, 1));
                float open = Mth.clamp((dead - 50F) / 4F, 0, 1);
                g.key(open, 0, -20, -14, 0, 0.9F, -0.4F, 0);
                g.left(1, 0.2F, 1, 0.05F);
                g.release(open, -0.2F, 1, 0.1F);
                g.armDrop(16F * fallen);
                g.lock(1, hx, hy, hz, dx, dy, dz);
            } else {
                g.keyTip(plant, HAND_X, HAND_Y, HAND_Z, 0, TIP_Y, TIP_Z, 1);
                g.edge(plant, 1, 0, 0);
            }
        }
        g.solve();
        ModelPart armR = m.part(m.armR);
        ModelPart armL = m.part(m.armL);
        ModelPart weapon = m.part(m.weapon);
        armR.xRot = g.armRX;
        armR.yRot = g.armRY;
        armR.zRot = g.armRZ;
        armL.xRot = g.armLX;
        armL.yRot = g.armLY;
        armL.zRot = g.armLZ;
        armR.x += g.shoulderIn;
        armL.x -= g.shoulderIn;
        armR.z -= g.shoulderForward;
        armL.z -= g.shoulderForward;
        armR.y += 16F * fallen;
        armL.y += 16F * fallen;
        weapon.xRot = g.weaponX;
        weapon.yRot = g.weaponY;
        weapon.zRot = g.weaponZ;
        weapon.x += g.weaponMoveX;
        weapon.y += g.weaponMoveY;
        weapon.z += g.weaponMoveZ;
    }

    /** Fractions de l'entrée (les mêmes que les effets, {@code client.fx.BossIntroFx}) : il force, arrache, rugit. */
    private static final float STRAIN = 0.35F;
    private static final float FREE = 0.52F;
    private static final float ROAR = 0.72F;

    /** Mort : affaissement du buste à genoux (comme l'entrée) et épée tenue haut, pointe à peine fichée. */
    private static final float KNEEL_DROP = 5F;
    private static final float HAND_X = 0;
    private static final float HAND_Y = -31F;
    private static final float HAND_Z = -12F;
    private static final float TIP_Y = 14F;
    private static final float TIP_Z = -36F;

    /**
     * Entrée du champion ({@code u} de 0 à 1) : un genou à terre, tête basse contre l'épée plantée dans la roche,
     * les deux mains dessus ; il force (tout le corps tremble, la lame remonte) ; l'épée sort d'un coup et part
     * au-dessus de sa tête pendant qu'il se relève ; il rugit, cambré, bras écartés, cape et épaulières soulevées ;
     * puis reprend sa garde. Pose le corps et les poids de la tenue ; rend l'inclinaison ajoutée au buste.
     */
    private static float entrance(EnemyModel<?> m, float u, float age) {
        float pull = FxCurves.smoothstep(STRAIN, FREE, u);
        float up = FxCurves.easeOutCubic(Mth.clamp((u - FREE) / 0.12F, 0, 1));
        kneel = 1 - up;
        lift = up * (1 - FxCurves.smoothstep(ROAR - 0.06F, ROAR + 0.03F, u));
        roar = FxCurves.smoothstep(ROAR - 0.03F, ROAR + 0.04F, u) * (1 - FxCurves.smoothstep(0.9F, 1F, u));
        strain = pull * kneel;
        float shake = (strain * 0.045F + roar * 0.03F) * Mth.sin(age * 2.7F);
        m.rot(m.legR, -1.2F * kneel, 0, 0);
        m.rot(m.legL, 0.5F * kneel, 0, 0);
        // Tête basse, tournée à côté de la poignée qu'il serre devant son visage.
        m.rot(m.head, (0.3F - 0.2F * strain) * kneel + shake - 0.25F * lift - 0.55F * roar + shake * 2 * roar,
                0.35F * kneel, 0);
        m.rot(m.cape, 0.7F * kneel + 0.6F * roar, 0, 0);
        m.move(m.halo, 0, 1.5F * kneel - 2.5F * roar, 0);
        m.rot(m.halo, 0, age * 0.06F * roar, 0);
        m.rot(m.plateR, 0, 0, 0.28F * roar);
        m.rot(m.plateL, 0, 0, -0.28F * roar);
        m.rot(m.legR, -0.25F * roar, 0, 0.1F * roar);
        m.rot(m.legL, 0.2F * roar, 0, -0.1F * roar);
        return (0.45F - 0.12F * strain) * kneel + shake - 0.2F * lift - 0.32F * roar;
    }

    /** Chute à genoux : lente d'abord, puis il tombe d'un coup (les genoux touchent le sol au temps voulu). */
    private static float knees(float t) {
        return FxCurves.easeInCubic(Mth.clamp((t - 21F) / (KNEES - 21F), 0, 1));
    }

    private static float band(float t, float from, float length) {
        return Mth.clamp((t - from) / length, 0, 1);
    }

    /**
     * Mort mise en scène ({@code t} en ticks, calée sur le son de 3,5 s) : il vacille ; plante l'épée pour se
     * retenir ; tombe à genoux, appuyé dessus ; la roche se fissure ; puis il s'effrite de haut en bas (couronne et
     * tête, épaulières, cape, bras, buste, jambes) et l'épée reste seule, plantée. Pose le corps ; rend
     * l'inclinaison ajoutée au buste.
     */
    private static float death(EnemyModel<?> m, float t, float age) {
        float reel = FxCurves.smoothstep(0F, 8F, t) * (1 - FxCurves.smoothstep(12F, 18F, t));
        float plant = FxCurves.smoothstep(13F, PLANT, t);
        float down = knees(t);
        float shake = t < CRUMBLE ? Mth.sin(age * 2.4F) * 0.02F * FxCurves.smoothstep(KNEES, KNEES + 4F, t) : 0;
        float jolt = t >= CRACK && t < CRUMBLE ? (1 - (t - CRACK) / (CRUMBLE - CRACK)) * 0.06F : 0;
        m.rot(m.body, 0, 0, 0.12F * reel * Mth.sin(t * 0.55F));
        // Jambes : un pas en arrière quand il vacille, puis repliées sous lui, à genoux.
        // Un genou à terre comme dans l'entrée : jambe droite en avant, gauche repliée derrière.
        m.rot(m.legR, 0.25F * reel - 1.2F * down, 0, 0);
        m.rot(m.legL, -0.2F * reel + 0.5F * down, 0, 0);
        m.rot(m.head, -0.3F * reel + 0.3F * down + shake * 2, 0.3F * down, 0);
        m.rot(m.cape, 0.3F * reel + 0.25F * down, 0, 0);
        // Il s'effrite de haut en bas : chaque morceau glisse, bascule, puis disparaît dans ses gravats.
        float crown = band(t, CRUMBLE, 8F);
        float plates = band(t, CRUMBLE + 4F, 8F);
        float cloak = band(t, CRUMBLE + 6F, 8F);
        float arms = band(t, CRUMBLE + 8F, 8F);
        float chest = band(t, CRUMBLE + 12F, 8F);
        float legs = band(t, CRUMBLE + 16F, 8F);
        m.move(m.halo, 0, 12F * crown * crown, -5F * crown);
        m.rot(m.halo, 1.1F * crown, 0, 0.5F * crown);
        m.move(m.head, 0, 7F * crown * crown, -3F * crown);
        m.rot(m.head, 0.8F * crown, 0, 0.25F * crown);
        m.move(m.plateR, -5F * plates, 14F * plates * plates, 2F * plates);
        m.move(m.plateL, 5F * plates, 14F * plates * plates, -2F * plates);
        m.rot(m.plateR, 0, 0, -1.0F * plates);
        m.rot(m.plateL, 0, 0, 1.0F * plates);
        m.move(m.cape, 0, 22F * cloak * cloak, 0);
        m.rot(m.cape, 0.5F * cloak, 0, 0);
        m.move(m.body, 0, 9F * chest * chest, 0);
        m.move(m.legR, 0, 5F * legs * legs, 0);
        m.move(m.legL, 0, 5F * legs * legs, 0);
        if (crown >= 1) {
            m.hide(m.head);
        }
        if (plates >= 1) {
            m.hide(m.plateR);
            m.hide(m.plateL);
        }
        if (cloak >= 1) {
            m.hide(m.cape);
        }
        if (arms >= 1) {
            // Le bras droit disparaît, pas l'épée qu'il portait.
            m.hide(m.armL);
            m.ghost(m.armR);
            m.hide(VEINS_ARM_R);
        }
        if (chest >= 1) {
            m.ghost(m.body);
            m.hide(m.core);
        }
        if (legs >= 1) {
            m.hide(m.legR);
            m.hide(m.legL);
        }
        return -0.18F * reel + 0.25F * plant + 0.15F * down + shake + jolt + 0.3F * chest * chest;
    }

    private static float out(float t, float from, float to) {
        return 1 - FxCurves.smoothstep(from, to, t);
    }

    /**
     * Lueur de la mort : les filons d'ambre vacillent, puis s'éteignent par vagues du cœur vers les extrémités
     * (cœur, bras et jambes, yeux et couronne) ; le fil de la lame garde une dernière lueur une fois l'épée seule,
     * qui bat encore puis meurt.
     */
    private static void fade(EnemyModel<?> m, float t, float age) {
        m.split = true;
        float flicker = t < KNEES ? 0.8F + 0.2F * Mth.sin(t * 1.9F) : 1;
        m.glowLevel = Math.max(m.glowLevel, 0.85F) * flicker;
        float limbs = out(t, KNEES, KNEES + 8F);
        set(m, m.core, out(t, KNEES - 6F, KNEES + 2F));
        set(m, VEINS_ARM_R, limbs);
        set(m, VEINS_ARM_L, limbs);
        set(m, VEINS_LEG_R, limbs);
        set(m, VEINS_LEG_L, limbs);
        set(m, EYES, out(t, KNEES + 5F, CRACK - 1F));
        set(m, HALO_GLOW, out(t, KNEES + 7F, CRACK + 1F));
        float last = t < GONE ? 0.55F + 0.15F * Mth.sin(age * 0.3F)
                : (0.6F + 0.4F * Mth.sin((t - GONE) * 0.22F)) * out(t, GONE + 28F, GONE + 44F);
        set(m, BLADE_EDGE, last);
    }

    private static void set(EnemyModel<?> m, int index, float level) {
        if (index >= 0) {
            m.partGlow[index] = level;
        }
    }
}
