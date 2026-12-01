package com.arcadia.dungeon.client.hub;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Aperçu d'un ennemi qui tourne sur lui-même, dans une case de l'écran : une entité cliente jamais ajoutée au monde,
 * gardée par type tant que le monde client ne change pas.
 */
final class EntityPreview {

    private static final Map<String, LivingEntity> CACHE = new HashMap<>();
    private static ClientLevel cachedLevel;

    private EntityPreview() {}

    /** Dessine l'entité {@code id} centrée dans la case ; rien si elle est inconnue. */
    static void render(GuiGraphics g, String id, int x, int y, int w, int h) {
        LivingEntity entity = entity(id);
        if (entity == null) {
            return;
        }
        float angle = (System.currentTimeMillis() % 9000L) / 9000f * 360f;
        entity.yBodyRot = angle;
        entity.yBodyRotO = angle;
        entity.yHeadRot = angle;
        entity.yHeadRotO = angle;
        entity.setYRot(angle);
        entity.setXRot(0);
        float size = Math.max(entity.getBbHeight(), entity.getBbWidth() * 1.2f);
        float scale = Math.min(w * 0.75f, h * 0.8f) / Math.max(0.5f, size);
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-8));
        g.enableScissor(x, y, x + w, y + h);
        InventoryScreen.renderEntityInInventory(g, x + w / 2f, y + h * 0.55f, scale,
                new Vector3f(0, entity.getBbHeight() / 2f, 0), pose, null, entity);
        g.disableScissor();
    }

    private static LivingEntity entity(String id) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        if (level != cachedLevel) {
            CACHE.clear();
            cachedLevel = level;
        }
        return CACHE.computeIfAbsent(id, key -> {
            ResourceLocation location = ResourceLocation.tryParse(key);
            EntityType<?> type = location == null ? null : EntityType.byString(key).orElse(null);
            Entity entity = type == null ? null : type.create(level);
            return entity instanceof LivingEntity living ? living : null;
        });
    }
}
