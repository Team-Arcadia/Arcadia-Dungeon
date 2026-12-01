package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.block.DungeonChestBlockEntity;
import com.arcadia.dungeon.client.chest.DungeonChestRenderer;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapTrigger;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.item.ModItems;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Vitrine des modèles du mod : chaque modèle seul sur un fond neutre, vu de trois quarts avant et de trois quarts dos,
 * une capture par modèle (ennemis, personnages du lieu central, familier, tourelle, mécanismes des pièges, armes de
 * classe, sceptre, pièces d'équipement, coffres de donjon fermés et un coffre légendaire ouvert). Rendu direct dans un
 * écran, sans monde ni IA : les poses sont celles du repos.
 * Filtre : {@code -Pselftest=vitrine}.
 */
final class VitrineScenario {

    /** Un modèle exposé : entité (créée côté client, jamais ajoutée au monde) ou objet ; taille en blocs pour le cadrage. */
    private record Entry(String id, String label, Supplier<Entity> entity, Supplier<Item> item, float extent, float lift,
                         ChestStyle chest, float chestAge) {

        Entry(String id, String label, Supplier<Entity> entity, Supplier<Item> item, float extent, float lift) {
            this(id, label, entity, item, extent, lift, null, -1);
        }
    }

    private VitrineScenario() {}

    /** Âge d'une entrée dessinée par le rendu du bloc coffre de donjon. */
    private static final float BLOCK = -2;

    static Scenario build() {
        Scenario s = new Scenario("vitrine");
        Vitrine screen = new Vitrine();
        s.act("écran de vitrine", () -> Scenarios.mc().setScreen(screen)).waitTicks(10);
        for (Entry e : entries()) {
            s.act("vitrine : " + e.id(), () -> screen.show(e)).waitTicks(4).shot(e.id());
        }
        s.act("fermer", () -> Scenarios.mc().setScreen(null)).always();
        return s;
    }

    private static List<Entry> entries() {
        List<Entry> list = new ArrayList<>();
        mob(list, "sanctum_soldier", "Soldat", () -> ModEnemies.SOLDIER.get(), 2.1F);
        mob(list, "sanctum_marksman", "Arbalétrier", () -> ModEnemies.MARKSMAN.get(), 2.0F);
        mob(list, "sanctum_arcanist", "Arcaniste", () -> ModEnemies.ARCANIST.get(), 2.1F);
        mob(list, "sanctum_colossus", "Colosse", () -> ModEnemies.COLOSSUS.get(), 2.7F);
        mob(list, "sanctum_regent", "Gardien des rouages", () -> ModEnemies.REGENT.get(), 3.7F);
        mob(list, "peaks_squire", "Écuyer de roche", () -> ModEnemies.PEAKS_SQUIRE.get(), 2.3F);
        mob(list, "peaks_bulwark", "Porte-pavois", () -> ModEnemies.PEAKS_BULWARK.get(), 2.4F);
        mob(list, "peaks_pikeman", "Piquier", () -> ModEnemies.PEAKS_PIKEMAN.get(), 3.2F);
        mob(list, "peaks_hound", "Molosse de pierre", () -> ModEnemies.PEAKS_HOUND.get(), 1.6F);
        mob(list, "peaks_golem", "Golem de minerai", () -> ModEnemies.PEAKS_GOLEM.get(), 3.4F);
        mob(list, "peaks_captain", "Capitaine à la bannière", () -> ModEnemies.PEAKS_CAPTAIN.get(), 3.6F);
        mob(list, "peaks_banner", "Bannière des cimes", () -> ModEnemies.PEAKS_BANNER.get(), 3.6F);
        mob(list, "peaks_champion", "Champion des cimes", () -> ModEnemies.PEAKS_CHAMPION.get(), 5.0F);
        mob(list, "dungeon_master", "Maître des donjons", () -> ModEntities.DUNGEON_MASTER.get(), 2.2F);
        mob(list, "class_master", "Maître des classes", () -> ModEntities.CLASS_MASTER.get(), 2.2F);
        mob(list, "merchant", "Marchand", () -> ModEntities.MERCHANT.get(), 2.1F);
        mob(list, "hunter_familiar", "Familier du chasseur", () -> ModEntities.FAMILIAR.get(), 1.7F);
        list.add(new Entry("turret", "Tourelle de l'ingénieur", () -> ModEntities.TURRET.get().create(Scenarios.mc().level),
                null, 1.45F, 0.2F));
        for (TrapKind kind : TrapKind.values()) {
            float extent = switch (kind) {
                case PENDULUM -> 3.6F;
                case PISTON_WALL, TESLA_COILS, SAW_RAIL -> 2.0F;
                default -> 1.6F;
            };
            list.add(new Entry("trap_" + kind.id(), "Piège : " + kind.id(), () -> trap(kind), null, extent,
                    kind == TrapKind.PENDULUM ? 0F : extent * 0.5F - 0.35F));
        }
        item(list, "guardian_hammer", "Marteau du Gardien", () -> ModItems.GUARDIAN_HAMMER.get(), 1.6F);
        item(list, "guardian_bulwark", "Rempart du Gardien", () -> ModItems.GUARDIAN_BULWARK.get(), 1.3F);
        item(list, "mage_staff", "Bâton du Mage", () -> ModItems.MAGE_STAFF.get(), 1.8F);
        item(list, "engineer_wrench", "Clé de l'Ingénieur", () -> ModItems.ENGINEER_WRENCH.get(), 1.4F);
        item(list, "hunter_bow", "Arc du Chasseur", () -> ModItems.HUNTER_BOW.get(), 1.6F);
        item(list, "mist_scepter", "Sceptre de la brume", () -> ModItems.MIST_SCEPTER.get(), 1.8F);
        item(list, "mist_scepter_lantern", "Sceptre de la brume : lanterne du palais (A)",
                () -> ModItems.MIST_SCEPTER.get(), 2.0F);
        item(list, "mist_scepter_key", "Sceptre de la brume : clé de la porte (B)",
                () -> ModItems.MIST_SCEPTER.get(), 2.0F);
        item(list, "gear_coat", "Équipement : armure", () -> ModItems.GEAR_COAT.get(), 1.2F);
        item(list, "gear_talisman", "Équipement : talisman", () -> ModItems.GEAR_TALISMAN.get(), 1.2F);
        item(list, "gear_ring", "Équipement : anneau", () -> ModItems.GEAR_RING.get(), 1.2F);
        for (ChestStyle style : ChestStyle.values()) {
            float extent = style == ChestStyle.BOSS ? 3.0F : style == ChestStyle.LEGENDARY ? 2.2F : 2.0F;
            list.add(new Entry("chest_" + style.id(), "Coffre : " + style.id(), null, null, extent, extent * 0.3F,
                    style, -1));
        }
        list.add(new Entry("chest_legendary_open", "Coffre légendaire ouvert", null, null, 2.6F, 0.75F,
                ChestStyle.LEGENDARY, 90));
        // Le bloc lui-même (arcadia_dungeon:dungeon_chest), dessiné par son rendu de bloc : âge -2.
        list.add(new Entry("dungeon_chest_block", "Bloc coffre de donjon (rendu du bloc)", null, null, 2.2F, 0.66F,
                ChestStyle.EPIC, BLOCK));
        return list;
    }

    private static void mob(List<Entry> list, String id, String label, Supplier<EntityType<?>> type, float extent) {
        list.add(new Entry(id, label, () -> type.get().create(Scenarios.mc().level), null, extent, 0F));
    }

    private static void item(List<Entry> list, String id, String label, Supplier<Item> item, float extent) {
        list.add(new Entry(id, label, null, item, extent, 0F));
    }

    private static Entity trap(TrapKind kind) {
        TrapCoreEntity core = ModEntities.TRAP_CORE.get().create(Scenarios.mc().level);
        if (core != null) {
            core.setup(kind, TrapTrigger.PROXIMITY, 2, 4, 3, 3, 3F, null);
        }
        return core;
    }

    /** Écran plein : fond neutre, deux vues du modèle courant, son nom. */
    private static final class Vitrine extends Screen {

        private Entry entry;
        private Entity entity;
        private ItemStack stack = ItemStack.EMPTY;

        Vitrine() {
            super(Component.literal("Vitrine"));
        }

        void show(Entry e) {
            this.entry = e;
            this.entity = e.entity() != null ? e.entity().get() : null;
            this.stack = e.item() != null ? new ItemStack(e.item().get()) : ItemStack.EMPTY;
            // Allures du sceptre de brume : suffixe de l'identifiant de l'entrée.
            com.arcadia.dungeon.item.ScepterStyle style = e.id().startsWith("mist_scepter_")
                    ? com.arcadia.dungeon.item.ScepterStyle.byId(e.id().substring("mist_scepter_".length())) : null;
            if (style != null) {
                this.stack = com.arcadia.dungeon.item.ScepterStyle.stack(style);
            }
            if (this.entity != null) {
                this.entity.setYRot(180F);
                this.entity.yRotO = 180F;
                this.entity.setXRot(0F);
                if (this.entity instanceof LivingEntity living) {
                    living.yBodyRot = living.yBodyRotO = 180F;
                    living.yHeadRot = living.yHeadRotO = 180F;
                }
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            g.fillGradient(0, 0, this.width, this.height, 0xFF6B7078, 0xFF3A3E45);
            int floor = (int) (this.height * 0.86F);
            g.fill(0, floor, this.width, this.height, 0x22000000);
            g.fill(this.width / 2, 24, this.width / 2 + 1, this.height - 12, 0x33FFFFFF);
            if (this.entry == null) {
                return;
            }
            g.drawCenteredString(this.font, this.entry.label() + "  (" + this.entry.id() + ")", this.width / 2, 8,
                    0xFFF2E6C8);
            g.drawCenteredString(this.font, "3/4 avant", this.width / 4, this.height - 14, 0xFFD0D4DA);
            g.drawCenteredString(this.font, "3/4 dos", this.width * 3 / 4, this.height - 14, 0xFFD0D4DA);
            float scale = this.height * 0.74F / this.entry.extent();
            view(g, this.width / 4F, this.height * 0.53F, scale, 35F);
            view(g, this.width * 3 / 4F, this.height * 0.53F, scale, 180F + 35F);
        }

        private void view(GuiGraphics g, float x, float y, float scale, float yaw) {
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(x, y, 200);
            pose.mulPose(new Matrix4f().scaling(scale, scale, -scale));
            pose.mulPose(Axis.ZP.rotationDegrees(180F));
            pose.mulPose(Axis.XP.rotationDegrees(-14F));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            Lighting.setupForEntityInInventory();
            if (this.entity != null) {
                pose.translate(0, -this.entry.extent() * 0.5F + this.entry.lift(), 0);
                EntityRenderDispatcher d = Scenarios.mc().getEntityRenderDispatcher();
                d.setRenderShadow(false);
                RenderSystem.runAsFancy(() -> d.render(this.entity, 0, 0, 0, 180F, 1F, pose, g.bufferSource(),
                        LightTexture.FULL_BRIGHT));
                g.flush();
                d.setRenderShadow(true);
            } else if (this.entry.chest() != null && this.entry.chestAge() == BLOCK) {
                pose.translate(-0.5F, -this.entry.extent() * 0.5F + this.entry.lift(), -0.5F);
                DungeonChestBlockEntity chest = new DungeonChestBlockEntity(BlockPos.ZERO,
                        DungeonChestBlock.state(Direction.SOUTH, this.entry.chest()));
                chest.setLevel(Scenarios.mc().level);
                RenderSystem.runAsFancy(() -> Scenarios.mc().getBlockEntityRenderDispatcher().renderItem(chest, pose,
                        g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY));
                g.flush();
            } else if (this.entry.chest() != null) {
                pose.translate(-0.5F, -this.entry.extent() * 0.5F + this.entry.lift(), -0.5F);
                float time = Scenarios.mc().level == null ? 0 : Scenarios.mc().level.getGameTime();
                RenderSystem.runAsFancy(() -> DungeonChestRenderer.preview(this.entry.chest(), time,
                        this.entry.chestAge(), pose, g.bufferSource()));
                g.flush();
            } else if (!this.stack.isEmpty()) {
                pose.mulPose(Axis.YP.rotationDegrees(90F));
                Scenarios.mc().getItemRenderer().renderStatic(this.stack, ItemDisplayContext.NONE,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, g.bufferSource(), Scenarios.mc().level, 0);
                g.flush();
            }
            pose.popPose();
            Lighting.setupFor3DItems();
        }
    }
}
