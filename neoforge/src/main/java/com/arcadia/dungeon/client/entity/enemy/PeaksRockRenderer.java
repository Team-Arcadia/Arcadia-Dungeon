package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.entity.enemy.PeaksRockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/**
 * Rocher en vol, en vrai volume : un amas de cinq éclats de roche (tuf, basalte, ardoise) imbriqués et tournés, qui
 * tourne sur lui-même le long de sa trajectoire (cloche pour un lancer, chute accélérée pour un éboulement), éclairé
 * par le monde à l'endroit où il se trouve. Après l'impact il s'enfonce et disparaît. Un rocher d'éboulement
 * ({@link PeaksRockEntity#shadow()}) attend d'abord {@link PeaksRockEntity#hold()} ticks : seule son ombre est dessinée,
 * un disque sombre légèrement bombé qui grandit et fonce jusqu'à l'impact. Client seulement.
 */
final class PeaksRockRenderer extends EntityRenderer<PeaksRockEntity> {

    private static final BlockState[] STONES = {Blocks.TUFF.defaultBlockState(),
            Blocks.SMOOTH_BASALT.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState()};

    /** Éclats : décalage x, y, z (en tailles de rocher), échelle, roulis, tangage, aplatissement. */
    private static final float[][] SHARDS = {
            {0F, 0F, 0F, 0.62F, 18F, 27F, 0.85F},
            {0.26F, 0.1F, -0.08F, 0.46F, 41F, 12F, 1.1F},
            {-0.24F, -0.06F, 0.12F, 0.5F, -33F, 52F, 0.8F},
            {0.04F, 0.24F, 0.18F, 0.38F, 60F, -24F, 1.2F},
            {-0.08F, -0.2F, -0.22F, 0.42F, -15F, 38F, 0.9F}};

    private static final RenderType SHADOW = RenderType.entityShadow(
            ResourceLocation.withDefaultNamespace("textures/misc/shadow.png"));
    /** Côtés de la grille de l'ombre (quads), et bombement au centre (blocs). */
    private static final int GRID = 6;
    private static final float DOME = 0.09F;

    private final BlockRenderDispatcher blocks;
    private final BlockPos.MutableBlockPos lightAt = new BlockPos.MutableBlockPos();

    PeaksRockRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blocks = context.getBlockRenderDispatcher();
        this.shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(PeaksRockEntity rock, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(PeaksRockEntity rock, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        float total = rock.tickCount + partial;
        int hold = rock.hold();
        int flight = rock.flight();
        if (rock.shadow()) {
            shadow(rock, total / Math.max(1, hold + flight), pose, buffers, light);
        }
        if (total < hold) {
            return;
        }
        float age = total - hold;
        float f = Mth.clamp(age / flight, 0, 1);
        Vector3f from = rock.from();
        float flat = Mth.sqrt(from.x * from.x + from.z * from.z);
        float size = rock.size();
        float x;
        float y;
        float z;
        if (flat < 0.5F) {
            // Éboulement : chute droite, accélérée.
            float g = 1 - f * f;
            x = from.x * g;
            y = from.y * g;
            z = from.z * g;
        } else {
            // Lancer : cloche au-dessus de la corde.
            float g = 1 - f;
            x = from.x * g;
            z = from.z * g;
            y = from.y * g + Mth.sin(Mth.PI * f) * (2.0F + flat * 0.18F);
        }
        float sink = age > flight ? (age - flight) / PeaksRockEntity.REST : 0;
        y += size * 0.5F - sink * size * 0.8F;
        this.lightAt.set(rock.getX() + x, rock.getY() + y, rock.getZ() + z);
        int lit = LevelRenderer.getLightColor(rock.level(), this.lightAt);
        float spin = age * 14F + rock.getId() * 37F;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(spin * 0.6F));
        pose.mulPose(Axis.XP.rotationDegrees(spin));
        float s = size * (1 - 0.3F * sink);
        for (int i = 0; i < SHARDS.length; i++) {
            float[] shard = SHARDS[i];
            pose.pushPose();
            // Cinq éclats imbriqués, décalés et tournés chacun sur deux axes : une silhouette de roc, pas un cube.
            pose.translate(shard[0] * s, shard[1] * s, shard[2] * s);
            pose.mulPose(Axis.ZP.rotationDegrees(shard[4]));
            pose.mulPose(Axis.XP.rotationDegrees(shard[5]));
            float part = s * shard[3];
            pose.scale(part, part * shard[6], part);
            pose.translate(-0.5F, -0.5F, -0.5F);
            this.blocks.renderSingleBlock(STONES[i % STONES.length], pose, buffers, lit, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
    }

    /**
     * Ombre d'un rocher qui va tomber : disque sombre en grille bombée (lisible de biais, jamais une tranche plate), qui
     * grandit de 35 % à 100 % de la taille du rocher et fonce jusqu'à l'impact, puis s'efface sous le rocher posé.
     */
    private static void shadow(PeaksRockEntity rock, float progress, PoseStack pose, MultiBufferSource buffers,
                               int light) {
        float p = Mth.clamp(progress, 0, 1.2F);
        float fade = p > 1 ? 1 - (p - 1) * 5 : 1;
        if (fade <= 0) {
            return;
        }
        float r = rock.size() * (0.55F + 0.75F * Math.min(1, p));
        float alpha = (0.4F + 0.55F * Math.min(1, p)) * fade;
        VertexConsumer out = buffers.getBuffer(SHADOW);
        PoseStack.Pose last = pose.last();
        float step = 2F / GRID;
        for (int i = 0; i < GRID; i++) {
            for (int j = 0; j < GRID; j++) {
                float u0 = -1 + i * step;
                float v0 = -1 + j * step;
                shadowVertex(out, last, u0, v0, r, alpha, light);
                shadowVertex(out, last, u0, v0 + step, r, alpha, light);
                shadowVertex(out, last, u0 + step, v0 + step, r, alpha, light);
                shadowVertex(out, last, u0 + step, v0, r, alpha, light);
            }
        }
    }

    private static void shadowVertex(VertexConsumer out, PoseStack.Pose last, float u, float v, float r, float alpha,
                                     int light) {
        float d = Math.min(1, u * u + v * v);
        float y = 0.03F + DOME * (1 - d) * Math.min(1.5F, r) ;
        out.addVertex(last, u * r, y, v * r).setColor(1F, 1F, 1F, alpha).setUv((u + 1) / 2, (v + 1) / 2)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(PeaksRockEntity rock) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
