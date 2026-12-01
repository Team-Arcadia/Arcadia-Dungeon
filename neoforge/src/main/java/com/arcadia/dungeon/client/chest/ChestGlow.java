package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxColors;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxParticles;
import com.arcadia.dungeon.core.gear.ChestStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;

/**
 * Lueur des coffres de donjon connus, dans le lot additif du moteur d'effets. Fermé : lueur neutre qui pulse sur la
 * gemme et le trou de serrure, halo au sol et une poussière de lumière de temps en temps (le butin est tiré à
 * l'ouverture, par joueur : sa rareté n'est pas connue d'avance, la lueur ne la trahit donc pas). Ouvert : le fond
 * reste éclairé à la couleur de l'allure, quelques braises montent. Rien au-delà de {@value #RANGE} blocs ; aucune
 * allocation.
 */
final class ChestGlow implements FxEngine.Ambient {

    static final double RANGE = 32;
    private static final double PARTICLE_RANGE = 20;
    /** Lueur neutre des coffres fermés (blanc chaud). */
    static final int NEUTRAL = 0xFFFFE2B0;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    @Override
    public boolean active() {
        return ChestClient.count() > 0;
    }

    private boolean chestAt(ClientLevel level, int slot) {
        long pos = ChestClient.POS[slot];
        at.set(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos));
        return level.getBlockState(at).getBlock() instanceof ChestBlock;
    }

    @Override
    public void tick(long gameTime) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        Vec3 cam = minecraft.gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < ChestClient.count; i++) {
            long pos = ChestClient.POS[i];
            double x = BlockPos.getX(pos) + 0.5;
            double y = BlockPos.getY(pos);
            double z = BlockPos.getZ(pos) + 0.5;
            if (cam.distanceToSqr(x, y, z) > PARTICLE_RANGE * PARTICLE_RANGE || !chestAt(level, i)) {
                continue;
            }
            int rank = ChestClient.STYLE[i];
            float age = ChestClient.openAge(i, gameTime, 0);
            long phase = gameTime + (pos & 63);
            if (age < 0) {
                if (phase % 26 == 0) {
                    float a = DungeonChestRenderer.hash((int) (gameTime / 26), (int) pos) * Mth.TWO_PI;
                    float r = 0.35F + 0.08F * rank;
                    FxParticles.spawn(FxParticles.EMBER, x + Mth.cos(a) * r, y + 0.2, z + Mth.sin(a) * r, 0, 0.018F, 0,
                            40, 0.05F, FxColors.withAlpha(NEUTRAL, 0.8F), 0.99F, 0, Double.NaN);
                }
            } else if (age > ChestFx.DURATION - 30 && phase % (rank >= 3 ? 6 : 12) == 0) {
                float a = DungeonChestRenderer.hash((int) gameTime, (int) pos) * Mth.TWO_PI;
                ChestStyle style = ChestClient.style(i);
                FxParticles.spawn(FxParticles.EMBER, x + Mth.cos(a) * 0.2F, y + ChestFx.TOP[rank], z + Mth.sin(a) * 0.2F,
                        0, 0.025F, 0, 34, 0.05F, FxColors.withAlpha(style.color(), 0.8F), 0.99F, 0, Double.NaN);
            }
        }
    }

    @Override
    public void render(long gameTime, float partial, FxDraw draw) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        float time = (gameTime % 72000L) + partial;
        for (int i = 0; i < ChestClient.count; i++) {
            long pos = ChestClient.POS[i];
            double x = BlockPos.getX(pos) + 0.5;
            double y = BlockPos.getY(pos);
            double z = BlockPos.getZ(pos) + 0.5;
            if (draw.cameraDistanceSqr(x, y, z) > RANGE * RANGE || !chestAt(level, i)) {
                continue;
            }
            int rank = ChestClient.STYLE[i];
            float age = ChestClient.openAge(i, gameTime, partial);
            float yaw = ChestClient.YAW[i] * Mth.DEG_TO_RAD;
            float fx = -Mth.sin(yaw);
            float fz = Mth.cos(yaw);
            float pulse = 0.5F + 0.5F * Mth.sin(time * 0.11F + (pos & 31));
            if (age < 0) {
                double gx = x + fx * (ChestFx.FRONT[rank] + 0.08);
                double gy = y + ChestFx.TOP[rank] + 0.1;
                double gz = z + fz * (ChestFx.FRONT[rank] + 0.08);
                draw.halo(gx, gy, gz, 0.35F + 0.12F * pulse + 0.05F * rank, FxColors.withAlpha(NEUTRAL, 0.16F + 0.14F * pulse));
                draw.ground(x, y + 0.02, z, 0.8F + 0.1F * rank, time * 0.004F, FxAtlas.HALO,
                        FxColors.withAlpha(NEUTRAL, 0.10F + 0.06F * pulse));
            } else if (age > ChestModel.LID) {
                ChestStyle style = ChestClient.style(i);
                float on = Mth.clamp((age - ChestModel.LID) / 10F, 0, 1);
                double iy = y + ChestFx.TOP[rank];
                draw.halo(x, iy + 0.12, z, 0.7F + 0.2F * rank, FxColors.withAlpha(style.color(), (0.18F + 0.06F * pulse) * on));
                draw.column(x, iy, z, 0.35F + 0.1F * rank, 0.5F + 0.15F * rank, FxDraw.BEAM, pos,
                        FxColors.withAlpha(style.color(), 0.12F * on));
            }
        }
    }
}
