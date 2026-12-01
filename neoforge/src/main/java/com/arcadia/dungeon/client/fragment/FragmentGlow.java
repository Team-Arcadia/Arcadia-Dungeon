package com.arcadia.dungeon.client.fragment;

import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.block.FragmentSteleBlockEntity;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxColors;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * Indice d'une stèle pas encore lue par ce joueur : lueur ambrée qui respire sur le filon (halo tourné vers la caméra),
 * halo au sol et quelques braises ambrées qui montent. Une stèle lue se tait. Rien au-delà de {@value #RANGE} blocs.
 */
final class FragmentGlow implements FxEngine.Ambient {

    static final double RANGE = 28;
    private static final double PARTICLE_RANGE = 18;
    static final int AMBER = 0xFFFFB347;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    @Override
    public boolean active() {
        return !FragmentSteleBlockEntity.CLIENT.isEmpty();
    }

    /** État de la stèle à cette position si le joueur ne l'a pas lue (et qu'elle est allumée), {@code null} sinon. */
    private BlockState unread(ClientLevel level, long pos, String fragment) {
        if (fragment.isEmpty() || FragmentClient.discovered(fragment)) {
            return null;
        }
        at.set(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos));
        BlockState state = level.getBlockState(at);
        return state.getBlock() instanceof FragmentSteleBlock && state.getValue(FragmentSteleBlock.LIT) ? state : null;
    }

    /** Hauteur du filon : milieu de la face de la stèle, plateau du pupitre. */
    private static double height(BlockState state) {
        return state.getValue(FragmentSteleBlock.STYLE) == FragmentSteleBlock.Style.LECTERN ? 0.95 : 0.62;
    }

    @Override
    public void tick(long gameTime) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        Vec3 cam = minecraft.gameRenderer.getMainCamera().getPosition();
        for (Map.Entry<Long, String> entry : FragmentSteleBlockEntity.CLIENT.entrySet()) {
            long pos = entry.getKey();
            if ((gameTime + (pos & 31)) % 9 != 0) {
                continue;
            }
            double x = BlockPos.getX(pos) + 0.5;
            double z = BlockPos.getZ(pos) + 0.5;
            double y = BlockPos.getY(pos);
            if (cam.distanceToSqr(x, y, z) > PARTICLE_RANGE * PARTICLE_RANGE) {
                continue;
            }
            BlockState state = unread(level, pos, entry.getValue());
            if (state == null) {
                continue;
            }
            float a = Mth.frac((gameTime * 0.618F) + (pos & 15) * 0.1F) * Mth.TWO_PI;
            float r = 0.32F;
            FxParticles.spawn(FxParticles.EMBER, x + Mth.cos(a) * r, y + 0.15 + height(state) * 0.5,
                    z + Mth.sin(a) * r, 0, 0.022F, 0, 46, 0.045F, FxColors.withAlpha(AMBER, 0.85F), 0.99F, 0,
                    Double.NaN);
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
        for (Map.Entry<Long, String> entry : FragmentSteleBlockEntity.CLIENT.entrySet()) {
            long pos = entry.getKey();
            double x = BlockPos.getX(pos) + 0.5;
            double y = BlockPos.getY(pos);
            double z = BlockPos.getZ(pos) + 0.5;
            if (draw.cameraDistanceSqr(x, y, z) > RANGE * RANGE) {
                continue;
            }
            BlockState state = unread(level, pos, entry.getValue());
            if (state == null) {
                continue;
            }
            float pulse = 0.5F + 0.5F * Mth.sin(time * 0.07F + (pos & 31));
            double vy = y + height(state);
            // Devant la face gravée (la stèle cacherait un halo posé en son centre).
            boolean stele = state.getValue(FragmentSteleBlock.STYLE) == FragmentSteleBlock.Style.STELE;
            net.minecraft.core.Direction facing = state.getValue(FragmentSteleBlock.FACING);
            double front = stele ? 0.42 : 0.05;
            double hx = x + facing.getStepX() * front;
            double hz = z + facing.getStepZ() * front;
            draw.halo(hx, vy, hz, 0.55F + 0.15F * pulse, FxColors.withAlpha(AMBER, 0.14F + 0.12F * pulse));
            draw.halo(hx, vy, hz, 0.22F + 0.05F * pulse, FxColors.withAlpha(0xFFFFE2B0, 0.22F + 0.12F * pulse));
            draw.ground(x, y + 0.02, z, 0.85F, time * 0.003F, FxAtlas.HALO,
                    FxColors.withAlpha(AMBER, 0.07F + 0.05F * pulse));
        }
    }
}
