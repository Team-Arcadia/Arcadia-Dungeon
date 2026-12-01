package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import net.minecraft.util.Mth;

/**
 * Dessin d'une zone annoncée. Disque : cercle qui se trace, voile qui se remplit du centre jusqu'au bord à l'instant
 * exact du coup, pouls qui accélère. Bande : voile qui avance de la base vers la pointe, bords nets, chevrons. Ligne de
 * visée : trait fin qui s'allume. Zone qui brûle : craquelures et flammes basses jusqu'à la fin. Sans allocation.
 */
final class HazardFx {

    private HazardFx() {}

    static void render(HazardEntity hazard, float partial, FxDraw draw) {
        float age = hazard.tickCount + partial;
        if (PeaksFx.handles(hazard.style()) && hazard.shape() == HazardEntity.CIRCLE) {
            PeaksFx.hazard(hazard, age, draw);
            return;
        }
        int warn = hazard.warn();
        int color = EnemyFx.color(hazard.style());
        double x = hazard.getX();
        double y = hazard.getY() + 0.02;
        double z = hazard.getZ();
        if (hazard.shape() == HazardEntity.LINE) {
            line(hazard, age, warn, color, x, y, z, draw);
            return;
        }
        float r = hazard.radius();
        if (age < warn) {
            float fill = FxCurves.window(age, 0, warn);
            float urgency = FxCurves.pulse(age, 9 - 6 * fill, 0.35F);
            int style = switch (hazard.style()) {
                case HazardEntity.SUMMON -> FxDraw.CIRCLE_ENGINEER;
                case HazardEntity.FLAME, HazardEntity.DANGER -> FxDraw.CIRCLE_GUARDIAN;
                default -> FxDraw.CIRCLE_MAGE;
            };
            draw.groundCircle(x, y, z, r, age * 0.04F, style, hazard.getId() & 3, Math.min(1, fill * 1.8F),
                    FxColors.withAlpha(color, 0.9F));
            draw.ground(x, y + 0.01, z, r * FxCurves.easeInCubic(fill) + 0.05F, 0, FxAtlas.HALO,
                    FxColors.withAlpha(color, 0.35F + 0.35F * urgency));
            draw.shockRing(x, y, z, r * 1.02F, FxColors.withAlpha(color, 0.35F + 0.3F * urgency), hazard.getId());
            if (hazard.style() == HazardEntity.SUMMON) {
                draw.ground(x, y + 0.03, z, r * 0.7F, -age * 0.08F, FxAtlas.GEAR, FxColors.withAlpha(color, 0.7F * fill));
            }
            if (hazard.style() == HazardEntity.MEND) {
                draw.column(x, y, z, r * 0.8F, 1.6F * fill, FxDraw.BEAM, hazard.getId(), FxColors.withAlpha(color, 0.4F));
            }
            return;
        }
        if (!hazard.burning()) {
            return;
        }
        float left = hazard.life() - age;
        float fade = Mth.clamp(left / 10F, 0, 1) * Mth.clamp((age - warn) / 4F, 0, 1);
        float flicker = 0.75F + 0.25F * Mth.sin(age * 0.9F + hazard.getId());
        draw.groundCore(x, y + 0.01, z, r * 1.05F, hazard.getId() * 0.7F, FxAtlas.CRACKS,
                FxColors.withAlpha(color, 0.85F * fade), 0.6F);
        draw.ground(x, y + 0.02, z, r * 1.2F, 0, FxAtlas.HALO, FxColors.withAlpha(color, 0.35F * fade * flicker));
        for (int i = 0; i < 4; i++) {
            float a = i * 1.5708F + hazard.getId() * 0.37F;
            float d = r * (0.35F + 0.25F * (i & 1));
            draw.column(x + Mth.cos(a) * d, y, z + Mth.sin(a) * d, r * 0.45F,
                    (1.0F + 0.8F * FxDraw.unit(hazard.getId(), i)) * flicker * fade, FxDraw.FLAME, hazard.getId() + i,
                    FxColors.withAlpha(color, 0.7F * fade));
        }
    }

    private static void line(HazardEntity hazard, float age, int warn, int color, double x, double y, double z,
                             FxDraw draw) {
        float yaw = hazard.getYRot() * Mth.DEG_TO_RAD;
        float fx = -Mth.sin(yaw);
        float fz = Mth.cos(yaw);
        float length = hazard.length();
        float half = hazard.radius();
        if (age >= warn + 4 || length <= 0) {
            return;
        }
        if (hazard.style() == HazardEntity.AIM) {
            // Visée : trait qui s'allume et se resserre, à hauteur de poitrine.
            float fill = FxCurves.window(age, 0, warn);
            float on = age < warn ? 0.25F + 0.75F * fill * fill : 1 - (age - warn) / 4F;
            double h = y + 1.1;
            draw.beam(x + fx * 0.6, h, z + fz * 0.6, x + fx * length, h, z + fz * length, 0.06F + 0.1F * (1 - fill),
                    FxColors.withAlpha(color, 0.8F * on));
            draw.halo(x + fx * length, h, z + fz * length, 0.35F, FxColors.withAlpha(color, on));
            return;
        }
        float fill = age < warn ? FxCurves.window(age, 0, warn) : 1;
        float urgency = FxCurves.pulse(age, 9 - 6 * fill, 0.35F);
        float flash = age < warn ? 0 : 1 - (age - warn) / 4F;
        float step = Math.max(0.5F, half);
        int count = Math.min(FxDraw.MAX_SEGMENTS, Math.max(1, Mth.ceil(length / step)));
        float reach = length * FxCurves.easeInCubic(fill);
        for (int i = 0; i < count; i++) {
            float d = (i + 0.5F) * length / count;
            double px = x + fx * d;
            double pz = z + fz * d;
            float inside = d <= reach ? 1 : 0.25F;
            draw.ground(px, y, pz, half * 1.25F, yaw, FxAtlas.HALO,
                    FxColors.withAlpha(color, (0.25F + 0.35F * urgency) * inside + 0.6F * flash));
            // Bords : traits fins le long de la bande.
            double sx = fz * half;
            double sz = -fx * half;
            draw.streak(px + sx - fx * step * 0.5, y + 0.02, pz + sz - fz * step * 0.5, px + sx + fx * step * 0.5,
                    y + 0.02, pz + sz + fz * step * 0.5, 0.08F, FxColors.withAlpha(color, 0.7F), 0.3F);
            draw.streak(px - sx - fx * step * 0.5, y + 0.02, pz - sz - fz * step * 0.5, px - sx + fx * step * 0.5,
                    y + 0.02, pz - sz + fz * step * 0.5, 0.08F, FxColors.withAlpha(color, 0.7F), 0.3F);
        }
        // Pointe : chevron qui avance avec le remplissage.
        double tx = x + fx * Math.max(0.5F, reach);
        double tz = z + fz * Math.max(0.5F, reach);
        draw.ground(tx, y + 0.03, tz, half * 1.4F, yaw, FxAtlas.RAYS, FxColors.withAlpha(color, 0.5F + 0.5F * urgency));
    }
}
