package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.block.DungeonChestBlockEntity;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Rendu du bloc coffre de donjon du mod : le modèle de son allure (état du bloc, ou allure annoncée par le serveur),
 * ouvert pour ce joueur seulement s'il l'a ouvert ({@link ChestClient}). Même dessin que {@link DungeonChestRenderer}
 * (modèles cuits une fois, aucune allocation à l'image). Client seulement.
 */
public final class DungeonChestBlockRenderer implements BlockEntityRenderer<DungeonChestBlockEntity> {

    private final DungeonChestRenderer models;

    DungeonChestBlockRenderer(BlockEntityRendererProvider.Context context) {
        this.models = new DungeonChestRenderer(context);
    }

    @Override
    public void render(DungeonChestBlockEntity chest, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Level level = chest.getLevel();
        if (level == null) {
            return;
        }
        BlockState state = chest.getBlockState();
        int slot = ChestClient.slot(chest.getBlockPos());
        ChestStyle style = slot >= 0 ? ChestClient.style(slot) : DungeonChestBlock.style(state);
        long time = level.getGameTime();
        float age = slot >= 0 ? ChestClient.openAge(slot, time, partial) : -1;
        float yaw = 180F - state.getValue(DungeonChestBlock.FACING).toYRot();
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), 10), LightTexture.sky(light));
        String forced = chest.clipState();
        models.draw(style, (time % 72000L) + partial, age, 0, yaw, forced, pose, buffers, lit, overlay);
        // Événements du clip joué (ouverture, repos ou état forcé) : sans clip, il n'y a rien à jouer.
        net.minecraft.core.BlockPos at = chest.getBlockPos();
        models.events(style, chest, level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        // Effets liés aux coffres de cette allure (aura tant que fermé, ouverture) : rien sans liaison.
        com.arcadia.dungeon.client.fx.FxBinds.chest(at, style, age >= 0, at.getX() + 0.5, at.getY(),
                at.getZ() + 0.5);
    }

    @Override
    public AABB getRenderBoundingBox(DungeonChestBlockEntity chest) {
        return ChestClient.box(chest.getBlockPos());
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
