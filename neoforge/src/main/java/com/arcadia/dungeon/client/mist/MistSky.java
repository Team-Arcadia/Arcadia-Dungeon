package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.mist.MistHall;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

/**
 * Ciel et brouillard de la salle au-dessus de la brume : ciel gris-blanc nacré (couleur de brouillard, sans soleil,
 * lune, étoiles ni nuages vanilla), brouillard doux et lointain où se perdent la mer de nuages et l'horizon. Les
 * lueurs, rayons et engrenages du ciel sont dessinés par {@link MistWorldFx}.
 */
final class MistSky extends DimensionSpecialEffects {

    static final float FOG_R = 0.80f;
    static final float FOG_G = 0.81f;
    static final float FOG_B = 0.845f;

    private MistSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(MistHall.KEY.location(), new MistSky());
    }

    static boolean here() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.dimension() == MistHall.KEY;
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        return color;
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix, Camera camera,
                             Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        return true;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose,
                                double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick,
                                     net.minecraft.client.renderer.LightTexture light, double camX, double camY,
                                     double camZ) {
        return true;
    }

    static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (here()) {
            event.setRed(FOG_R);
            event.setGreen(FOG_G);
            event.setBlue(FOG_B);
        }
    }

    static void fog(ViewportEvent.RenderFog event) {
        if (here()) {
            event.setNearPlaneDistance(28);
            event.setFarPlaneDistance(Math.max(140, Math.min(300, event.getFarPlaneDistance() * 1.6f)));
            event.setCanceled(true);
        }
    }
}
