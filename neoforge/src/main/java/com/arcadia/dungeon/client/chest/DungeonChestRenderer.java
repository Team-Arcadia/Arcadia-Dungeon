package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Quaternionf;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Rendu des coffres : un coffre simple marqué d'une partie (ou tout coffre simple de la dimension des donjons) prend
 * le modèle de son allure (généré par tools/models/generate_chest_models.py) ; les autres coffres gardent le rendu
 * vanilla. Passe opaque éclairée par le monde, passes émissives (cristaux, gemme, trou de serrure ; fond lumineux
 * quand le couvercle s'ouvre), pièces d'or et engrenages qui jaillissent à l'ouverture des coffres légendaire et de
 * boss. Géométrie cuite une fois ; aucune allocation à l'image. Client seulement.
 */
public final class DungeonChestRenderer implements BlockEntityRenderer<ChestBlockEntity> {

    private record Spec(String[] names, boolean[] glow, Supplier<LayerDefinition> layer,
                        Function<ModelPart, ModelPart[]> parts) {}

    private static final Spec[] SPECS = {
            new Spec(CommonChestGeometry.NAMES, CommonChestGeometry.GLOW, CommonChestGeometry::createBodyLayer,
                    CommonChestGeometry::parts),
            new Spec(RareChestGeometry.NAMES, RareChestGeometry.GLOW, RareChestGeometry::createBodyLayer,
                    RareChestGeometry::parts),
            new Spec(EpicChestGeometry.NAMES, EpicChestGeometry.GLOW, EpicChestGeometry::createBodyLayer,
                    EpicChestGeometry::parts),
            new Spec(LegendaryChestGeometry.NAMES, LegendaryChestGeometry.GLOW, LegendaryChestGeometry::createBodyLayer,
                    LegendaryChestGeometry::parts),
            new Spec(BossChestGeometry.NAMES, BossChestGeometry.GLOW, BossChestGeometry::createBodyLayer,
                    BossChestGeometry::parts),
    };
    private static final ModelLayerLocation[] LAYERS = new ModelLayerLocation[SPECS.length];
    /** Pièces volantes à l'ouverture : légendaire, boss. */
    static final int[] COINS = {0, 0, 0, 9, 14};
    static final int[] COGS = {0, 0, 0, 4, 6};
    /** Durée du vol d'une pièce (ticks) et départ du premier. */
    static final float FLIGHT = 20F;
    static final float LAUNCH = ChestModel.LID + 3F;

    static {
        for (ChestStyle style : ChestStyle.values()) {
            LAYERS[style.ordinal()] = new ModelLayerLocation(ArcadiaDungeon.id("chest_" + style.id()), "main");
        }
    }

    private final ChestRenderer<ChestBlockEntity> vanilla;
    private final ChestModel[] models = new ChestModel[SPECS.length];
    private final RenderType[] body = new RenderType[SPECS.length];
    private final RenderType[] glow = new RenderType[SPECS.length];
    /** Compteur de chaque modèle vu à sa dernière cuisson. */
    private final int[] seen = new int[SPECS.length];
    /** Identifiants de modèle, par allure. */
    private static final String[] IDS = new String[SPECS.length];
    private final Quaternionf turn = new Quaternionf();
    /** Dernier rendu construit (rechargement des ressources), pour la vitrine. */
    private static DungeonChestRenderer current;

    DungeonChestRenderer(BlockEntityRendererProvider.Context context) {
        this.vanilla = new ChestRenderer<>(context);
        for (int i = 0; i < SPECS.length; i++) {
            IDS[i] = "chest_" + ChestStyle.values()[i].id();
            seen[i] = ModelLibrary.generation(IDS[i]);
            bake(i);
        }
        current = this;
    }

    private void bake(int i) {
        ModelLibrary.Baked baked = ModelLibrary.bake(IDS[i]);
        models[i] = new ChestModel(IDS[i], baked.root(), baked.names(), baked.glow(), baked.parts());
        ResourceLocation texture = baked.texture();
        body[i] = RenderType.entityCutoutNoCull(texture);
        glow[i] = RenderType.eyes(texture);
    }

    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int i = 0; i < SPECS.length; i++) {
            event.registerLayerDefinition(LAYERS[i], SPECS[i].layer());
        }
    }

    @Override
    public void render(ChestBlockEntity chest, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        Level level = chest.getLevel();
        BlockState state = chest.getBlockState();
        if (level == null || !(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            vanilla.render(chest, partial, pose, buffers, light, overlay);
            return;
        }
        int slot = ChestClient.slot(chest.getBlockPos());
        if (slot < 0 && !ChestClient.dungeon(level)) {
            vanilla.render(chest, partial, pose, buffers, light, overlay);
            return;
        }
        ChestStyle style = slot >= 0 ? ChestClient.style(slot) : ChestStyle.COMMON;
        long time = level.getGameTime();
        float age = slot >= 0 ? ChestClient.openAge(slot, time, partial) : -1;
        float yaw = 180F - state.getValue(ChestBlock.FACING).toYRot();
        // Coffre lisible dans un donjon sombre : au moins une lumière de bloc de 10 (laiton et cristaux qui luisent).
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), 10), LightTexture.sky(light));
        draw(style, (time % 72000L) + partial, age, chest.getOpenNess(partial), yaw, pose, buffers, lit, overlay);
        net.minecraft.core.BlockPos at = chest.getBlockPos();
        events(style, chest, level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    /** Dessine un coffre de cette allure à l'origine du repère (bas du bloc), aussi utilisé par la vitrine. */
    void draw(ChestStyle style, float time, float age, float vanilla, float yaw, PoseStack pose,
              MultiBufferSource buffers, int light, int overlay) {
        draw(style, time, age, vanilla, yaw, "", pose, buffers, light, overlay);
    }

    /** Clé de suivi des événements joués par l'aperçu de l'Atelier. */
    private static final Object PREVIEW_OWNER = new Object();

    /** Événements du clip que le dernier {@link #draw} de cette allure a joué. */
    void events(ChestStyle style, Object owner, Level level, double x, double y, double z) {
        models[style.ordinal()].events(owner, level, x, y, z);
    }

    /**
     * Mannequin de coffre (entité {@code model_dummy}) : même dessin, centré sur le repère courant, avec l'état forcé
     * de l'entité ; faux si les rendus ne sont pas encore construits.
     */
    static boolean dummy(ChestStyle style, float time, float age, float yaw, String forced, Object owner, Level level,
                         double x, double y, double z, PoseStack pose, MultiBufferSource buffers, int light) {
        DungeonChestRenderer renderer = current;
        if (renderer == null) {
            return false;
        }
        pose.pushPose();
        pose.translate(-0.5F, 0F, -0.5F);
        renderer.draw(style, time, age, 0, yaw, forced, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        renderer.events(style, owner, level, x, y, z);
        return true;
    }

    /** @param forced état forcé synchronisé du porteur ; vide : aucun */
    void draw(ChestStyle style, float time, float age, float vanilla, float yaw, String forced, PoseStack pose,
              MultiBufferSource buffers, int light, int overlay) {
        int k = style.ordinal();
        int now = ModelLibrary.generation(IDS[k]);
        if (now != seen[k]) {
            // Modèle publié, retiré ou en aperçu depuis la dernière image : ce seul modèle est recuit.
            seen[k] = now;
            bake(k);
        }
        ChestModel model = models[k];
        model.pose(time, age, vanilla, forced);
        pose.pushPose();
        pose.translate(0.5F, 0F, 0.5F);
        if (age >= 0 && COINS[k] > 0) {
            flyers(model, k, age, yaw, pose, buffers.getBuffer(body[k]), overlay);
        }
        pose.mulPose(turn.rotationY(yaw * Mth.DEG_TO_RAD));
        pose.scale(-1F, -1F, 1F);
        pose.translate(0F, -1.501F, 0F);
        model.render(pose, buffers.getBuffer(body[k]), light, overlay, ChestModel.BODY, 0xFFFFFFFF);
        int g = Math.round(Mth.clamp(model.glowLevel, 0, 1) * 255);
        if (g > 0) {
            model.render(pose, buffers.getBuffer(glow[k]), LightTexture.FULL_BRIGHT, overlay, ChestModel.GLOW,
                    0xFF000000 | g << 16 | g << 8 | g);
        }
        int in = Math.round(Mth.clamp(model.innerLevel, 0, 1) * 255);
        if (in > 0) {
            model.render(pose, buffers.getBuffer(glow[k]), LightTexture.FULL_BRIGHT, overlay, ChestModel.INNER,
                    0xFF000000 | in << 16 | in << 8 | in);
        }
        pose.popPose();
    }

    /**
     * Pièces d'or et engrenages qui jaillissent du coffre en arc et retombent devant lui, puis s'effacent (repère
     * monde centré sur le bloc, avant la rotation du coffre).
     */
    private void flyers(ChestModel model, int k, float age, float yaw, PoseStack pose, VertexConsumer buffer,
                        int overlay) {
        int total = COINS[k] + COGS[k];
        float front = (180F - yaw) * Mth.DEG_TO_RAD;
        float fx = -Mth.sin(front);
        float fz = Mth.cos(front);
        float top = k == ChestStyle.BOSS.ordinal() ? 1.0F : 0.75F;
        for (int i = 0; i < total; i++) {
            float t = (age - LAUNCH - i * 1.6F) / FLIGHT;
            if (t < 0 || t > 1.8F) {
                continue;
            }
            float f = Math.min(t, 1F);
            float spread = (hash(i, 1) - 0.5F) * 2.4F;
            float dist = 0.8F + 1.1F * hash(i, 2);
            float dx = fx * Mth.cos(spread) - fz * Mth.sin(spread);
            float dz = fz * Mth.cos(spread) + fx * Mth.sin(spread);
            float peak = 0.45F + 0.5F * hash(i, 3);
            float y = top + (4F * peak * f * (1 - f)) - top * f * f + 0.04F;
            float size = i < COINS[k] ? 1.1F : 1.0F;
            float scale = size * (t <= 1F ? 1F : 1F - (t - 1F) / 0.8F);
            pose.pushPose();
            float out = 1 - (1 - f) * (1 - f);
            pose.translate(dx * dist * out, y, dz * dist * out);
            float spin = t <= 1F ? age * (0.5F + hash(i, 4)) : 0;
            pose.mulPose(turn.rotationYXZ(spread + front, t <= 1F ? spin : Mth.HALF_PI, 0));
            pose.scale(scale, scale, scale * (i < COINS[k] ? 0.45F : 0.7F));
            ChestModel.renderFlyer(i < COINS[k] ? model.coin : model.flyGear, pose, buffer, LightTexture.FULL_BRIGHT,
                    overlay);
            pose.popPose();
        }
    }

    /** Nombre de 0 à 1 stable par pièce. */
    static float hash(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535F;
    }

    @Override
    public AABB getRenderBoundingBox(ChestBlockEntity chest) {
        return ChestClient.box(chest.getBlockPos());
    }

    /**
     * Rendu direct d'un coffre (vitrine de l'auto-test), serrure vers -z du repère ; faux si les rendus ne sont pas
     * encore construits.
     */
    public static boolean preview(ChestStyle style, float time, float age, PoseStack pose, MultiBufferSource buffers) {
        DungeonChestRenderer renderer = current;
        if (renderer == null) {
            return false;
        }
        renderer.draw(style, time, age, 0, 0, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        // Aperçu de l'Atelier : les événements du clip se jouent là où se tient le joueur, pour qu'il les perçoive.
        net.minecraft.world.entity.player.Player viewer = net.minecraft.client.Minecraft.getInstance().player;
        if (viewer != null) {
            renderer.events(style, PREVIEW_OWNER, viewer.level(), viewer.getX(), viewer.getY(), viewer.getZ());
        }
        return true;
    }
}
