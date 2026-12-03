package com.arcadia.dungeon.client.entity.trap;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.trap.TrapGeometry;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Quaternionf;

import java.util.function.Supplier;

/**
 * Rendu des noyaux de pièges : le mécanisme du piège (modèle généré par tools/models/generate_trap_models.py),
 * passe opaque éclairée par le monde puis passes émissives (cristal, voyant). Les bobines Tesla sont dessinées
 * deux fois (au noyau et au bout de la ligne). Les effets lumineux et les pièces multiples (chaînes, boulons,
 * dalles) sont dans {@code client.trap}. Client seulement.
 */
public final class TrapRenderer extends EntityRenderer<TrapCoreEntity> {

    private record Spec(String id, String[] names, boolean[] glow, Supplier<LayerDefinition> layer) {}

    private static final Spec[] SPECS = new Spec[TrapKind.values().length];
    private static final ModelLayerLocation[] LAYERS = new ModelLayerLocation[SPECS.length];

    static {
        spec(TrapKind.CHAIN_SNARE, ChainSnareGeometry.NAMES, ChainSnareGeometry.GLOW, ChainSnareGeometry::createBodyLayer);
        spec(TrapKind.PENDULUM, PendulumGeometry.NAMES, PendulumGeometry.GLOW, PendulumGeometry::createBodyLayer);
        spec(TrapKind.PISTON_WALL, PistonWallGeometry.NAMES, PistonWallGeometry.GLOW, PistonWallGeometry::createBodyLayer);
        spec(TrapKind.COLLAPSE_RIFT, CollapseRiftGeometry.NAMES, CollapseRiftGeometry.GLOW,
                CollapseRiftGeometry::createBodyLayer);
        spec(TrapKind.STEAM_VENTS, SteamVentsGeometry.NAMES, SteamVentsGeometry.GLOW, SteamVentsGeometry::createBodyLayer);
        spec(TrapKind.TESLA_COILS, TeslaCoilsGeometry.NAMES, TeslaCoilsGeometry.GLOW, TeslaCoilsGeometry::createBodyLayer);
        spec(TrapKind.GEAR_GRINDER, GearGrinderGeometry.NAMES, GearGrinderGeometry.GLOW,
                GearGrinderGeometry::createBodyLayer);
        spec(TrapKind.BOLT_RAIN, BoltRainGeometry.NAMES, BoltRainGeometry.GLOW, BoltRainGeometry::createBodyLayer);
        spec(TrapKind.CRYSTAL_TURRET, CrystalTurretGeometry.NAMES, CrystalTurretGeometry.GLOW,
                CrystalTurretGeometry::createBodyLayer);
        spec(TrapKind.SAW_RAIL, SawRailGeometry.NAMES, SawRailGeometry.GLOW, SawRailGeometry::createBodyLayer);
        spec(TrapKind.ROCKFALL, RockfallGeometry.NAMES, RockfallGeometry.GLOW, RockfallGeometry::createBodyLayer);
    }

    private static void spec(TrapKind kind, String[] names, boolean[] glow, Supplier<LayerDefinition> layer) {
        SPECS[kind.ordinal()] = new Spec(kind.id(), names, glow, layer);
        LAYERS[kind.ordinal()] = new ModelLayerLocation(ArcadiaDungeon.id("trap_" + kind.id()), "main");
    }

    private final TrapModel[] models = new TrapModel[SPECS.length];
    private final RenderType[] body = new RenderType[SPECS.length];
    private final RenderType[] glow = new RenderType[SPECS.length];
    private final ResourceLocation[] textures = new ResourceLocation[SPECS.length];
    /** Compteur de chaque modèle vu à sa dernière cuisson. */
    private final int[] seen = new int[SPECS.length];
    private final Quaternionf facing = new Quaternionf();

    private TrapRenderer(EntityRendererProvider.Context context) {
        super(context);
        for (int i = 0; i < SPECS.length; i++) {
            seen[i] = ModelLibrary.generation(IDS[i]);
            bake(i);
        }
        this.shadowRadius = 0F;
    }

    /** Identifiants de modèle, par rang de piège (calculés une fois : rien n'est alloué au rendu). */
    private static final String[] IDS = new String[SPECS.length];

    static {
        for (int i = 0; i < SPECS.length; i++) {
            IDS[i] = "trap_" + SPECS[i].id();
        }
    }

    private void bake(int i) {
        ModelLibrary.Baked baked = ModelLibrary.bake(IDS[i]);
        models[i] = new TrapModel(IDS[i], baked.root(), baked.names(), baked.glow());
        textures[i] = baked.texture();
        body[i] = RenderType.entityCutoutNoCull(textures[i]);
        glow[i] = RenderType.eyes(textures[i]);
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> {
            for (int i = 0; i < SPECS.length; i++) {
                event.registerLayerDefinition(LAYERS[i], SPECS[i].layer());
            }
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(ModEntities.TRAP_CORE.get(), TrapRenderer::new));
    }

    @Override
    public void render(TrapCoreEntity trap, float entityYaw, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        int k = trap.kind().ordinal();
        int now = ModelLibrary.generation(IDS[k]);
        if (now != seen[k]) {
            // Modèle publié, retiré ou en aperçu depuis la dernière image : ce seul modèle est recuit.
            seen[k] = now;
            bake(k);
        }
        TrapModel model = models[k];
        float age = trap.stateAge(partial);
        model.pose(trap, trap.tickCount + partial, trap.state(), age, trap.stateSpan());
        float yaw = trap.getYRot();
        draw(model, k, pose, buffers, light, yaw, 0, 0);
        if (trap.kind() == TrapKind.TESLA_COILS) {
            TrapGeometry g = trap.geometry();
            double s = g.coilB();
            draw(model, k, pose, buffers, light, yaw + 180F, (float) (g.fx * s), (float) (g.fz * s));
        }
        super.render(trap, entityYaw, partial, pose, buffers, light);
    }

    private void draw(TrapModel model, int k, PoseStack pose, MultiBufferSource buffers, int light, float yaw,
                      float ox, float oz) {
        pose.pushPose();
        pose.translate(ox, 0, oz);
        pose.mulPose(this.facing.rotationY((180F - yaw) * Mth.DEG_TO_RAD));
        pose.scale(-1F, -1F, 1F);
        pose.translate(0F, -1.501F, 0F);
        model.render(pose, buffers.getBuffer(body[k]), light, TrapModel.BODY, 0xFFFFFFFF);
        int g = Math.round(model.glowLevel * 255);
        if (g > 0) {
            model.render(pose, buffers.getBuffer(glow[k]), LightTexture.FULL_BRIGHT, TrapModel.GLOW,
                    0xFF000000 | g << 16 | g << 8 | g);
        }
        int l = Math.round(model.lampLevel * 255);
        if (l > 0) {
            model.render(pose, buffers.getBuffer(glow[k]), LightTexture.FULL_BRIGHT, TrapModel.LAMP,
                    0xFF000000 | l << 16 | (l * 3 / 4) << 8 | l / 3);
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(TrapCoreEntity trap) {
        return textures[trap.kind().ordinal()];
    }
}
