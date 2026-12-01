package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.item.ScepterStyle;
import com.arcadia.dungeon.mist.OrbTint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Rendu des sceptres lanterne et clé (modèles {@code builtin/entity}) dans toutes les vues : en main (1re et 3e
 * personne, geste compris, les autres joueurs aussi), interface, sol, vitrine. Corps fixe tiré du modèle généré
 * ({@code mist_scepter_<allure>_body}), tête animée en maillage ({@link ScepterHeadLantern}, {@link ScepterHeadKey})
 * et chaînette à engrenage qui se balance avec le mouvement du porteur (ressort amorti par porteur, en repère du
 * monde, ramené dans le repère de l'objet). Teinte : celle de la boule de la salle ({@link MistCinematic#tint}).
 * Rien d'alloué par image.
 */
public final class ScepterItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final ModelResourceLocation[] BODY = {
            null, standalone("item/mist_scepter_lantern_body"), standalone("item/mist_scepter_key_body")};
    /** Modèles entiers (rendu par ce code), choisis par le geste en 3e personne. */
    static final ModelResourceLocation[] WHOLE = {
            null, standalone("item/mist_scepter_lantern"), standalone("item/mist_scepter_key")};
    private static final ResourceLocation[] TEXTURE = {
            null, ArcadiaDungeon.id("item/mist_scepter_lantern"), ArcadiaDungeon.id("item/mist_scepter_key")};

    /** Matériaux : cases de la texture générée (ordre de generate_item_models.MATERIALS). */
    static final int INK = 0;
    static final int COPPER = 4;
    static final int COPPER_LIGHT = 5;
    static final int COPPER_DARK = 6;
    static final int BRASS = 7;
    static final int ACCENT = 11;
    static final int RUNE = 14;

    // ---------------------------------------------------------------- état de l'image (lu par les têtes)

    /** Temps (ticks interpolés), phase du geste, charge 0..1, ticks au plein, âge de la relâche ou de l'annulation. */
    static float time;
    static int phase;
    static float charge;
    static float held;
    static float age;
    /** Décalage de retard (repère de l'objet, pixels) : la boule et la chaînette traînent derrière le mouvement. */
    static float lagX;
    static float lagY;
    static float lagZ;
    /** Bas du monde dans le repère de l'objet (unitaire). */
    static float downX;
    static float downY = -1;
    static float downZ;
    /** Teinte de la boule : flamme et liseré (RVB). */
    static int flame;
    static int rim;
    static boolean firstPerson;
    static FxSolids solids;

    private static final Matrix3f NORMAL = new Matrix3f();
    private static final Vector3f V = new Vector3f();
    private static final Vector3f SCALE = new Vector3f();
    private static final net.minecraft.util.RandomSource RANDOM = net.minecraft.util.RandomSource.create();
    private static final net.minecraft.core.Direction[] SIDES = net.minecraft.core.Direction.values();
    private static TextureAtlasSprite sprite;
    private static ScepterItemRenderer instance;

    private ScepterItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static ModelResourceLocation standalone(String path) {
        return ModelResourceLocation.standalone(ArcadiaDungeon.id(path));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional event) -> {
            for (int i = 1; i < BODY.length; i++) {
                event.register(BODY[i]);
                event.register(WHOLE[i]);
            }
        });
        modBus.addListener((RegisterClientExtensionsEvent event) -> event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (instance == null) {
                    instance = new ScepterItemRenderer();
                }
                return instance;
            }
        }, ModItems.MIST_SCEPTER.get()));
    }

    /** Modèle entier de l'allure (rendu par ce code), {@code null} pour l'ancien sceptre. */
    static BakedModel whole(ScepterStyle style) {
        return style == ScepterStyle.CLASSIC ? null
                : Minecraft.getInstance().getModelManager().getModel(WHOLE[style.ordinal()]);
    }

    // ---------------------------------------------------------------- rendu

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay) {
        ScepterStyle style = ScepterStyle.of(stack);
        if (style == ScepterStyle.CLASSIC) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float partial = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        firstPerson = context.firstPerson();
        Entity holder = null;
        if (firstPerson) {
            holder = minecraft.player;
        } else if ((context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) && minecraft.level != null
                && MistScepterRender.renderingId() >= 0) {
            holder = minecraft.level.getEntity(MistScepterRender.renderingId());
            partial = MistScepterRender.renderingPartial();
        }
        time = minecraft.level == null ? (net.minecraft.Util.getMillis() % 1_000_000L) / 50f
                : minecraft.level.getGameTime() + partial;
        gesture(holder, partial);
        OrbTint tint = MistCinematic.tint();
        flame = tint.flame & 0xFFFFFF;
        rim = tint.rim & 0xFFFFFF;

        pose.pushPose();
        if (style == ScepterStyle.KEY) {
            // La clé tourne dans la serrure : tout le sceptre pivote sur son manche.
            float turn = ScepterHeadKey.turn();
            if (turn != 0) {
                pose.rotateAround(Axis.YP.rotation(turn), 0.5f, 0, 0.5f);
            }
        }
        body(stack, style, pose, buffers, light, overlay);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        frame(holder, context, pose, partial);
        if (solids == null) {
            solids = new FxSolids();
        }
        sprite = minecraft.getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(TEXTURE[style.ordinal()]);
        solids.into(pose, buffers, light);
        ScepterGlow.begin(pose.last(), buffers);
        chain(light);
        if (style == ScepterStyle.LANTERN) {
            ScepterHeadLantern.render(pose, buffers, light);
        } else {
            ScepterHeadKey.render(pose, buffers, light);
        }
        solids.release();
        pose.popPose();
    }

    /** Geste du porteur (aucun : repos). */
    private static void gesture(Entity holder, float partial) {
        int slot = holder == null ? -1 : MistGesture.slotOf(holder.getId());
        if (slot < 0) {
            phase = MistGesture.NONE;
            charge = 0;
            held = 0;
            age = 0;
            return;
        }
        phase = MistGesture.phase(slot);
        charge = phase == MistGesture.RELEASE ? 1 : MistGesture.charge(slot, partial);
        held = phase == MistGesture.RELEASE ? 30 : MistGesture.held(slot, partial);
        age = MistGesture.age(slot, partial);
    }

    private static void body(ItemStack stack, ScepterStyle style, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(BODY[style.ordinal()]);
        var vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
        PoseStack.Pose last = pose.last();
        for (int i = 0; i <= SIDES.length; i++) {
            var quads = model.getQuads(null, i < SIDES.length ? SIDES[i] : null, RANDOM);
            for (int q = 0; q < quads.size(); q++) {
                vc.putBulkData(last, quads.get(q), 1, 1, 1, 1, light, overlay);
            }
        }
    }

    /** Axes de l'écran, bas du monde et retard ramenés dans le repère de l'objet (pixels). */
    private static void frame(Entity holder, ItemDisplayContext context, PoseStack pose, float partial) {
        NORMAL.set(pose.last().normal()).transpose();
        boolean flatView = firstPerson || context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE;
        ScepterGlow.ortho = context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (flatView) {
            V.set(-1, 0, 0);
        } else {
            V.set(camera.getLeftVector());
        }
        NORMAL.transform(V).normalize();
        ScepterGlow.lx = V.x;
        ScepterGlow.ly = V.y;
        ScepterGlow.lz = V.z;
        if (flatView) {
            V.set(0, 1, 0);
        } else {
            V.set(camera.getUpVector());
        }
        NORMAL.transform(V).normalize();
        ScepterGlow.ux = V.x;
        ScepterGlow.uy = V.y;
        ScepterGlow.uz = V.z;
        lagX = 0;
        lagY = 0;
        lagZ = 0;
        if (context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE) {
            downX = 0.12f;
            downY = -1;
            downZ = 0.08f;
            return;
        }
        toLocal(0, -1, 0, camera);
        float len = Mth.sqrt(V.x * V.x + V.y * V.y + V.z * V.z);
        downX = V.x / len;
        downY = V.y / len;
        downZ = V.z / len;
        if (holder instanceof LivingEntity living) {
            ScepterSway.update(living, partial);
            float scale = pose.last().pose().getScale(SCALE).x;
            toLocal(ScepterSway.x, ScepterSway.y, ScepterSway.z, camera);
            float k = 1 / Math.max(1e-4f, scale);
            lagX = V.x * k;
            lagY = V.y * k;
            lagZ = V.z * k;
        }
    }

    /** Vecteur du monde dans le repère de l'objet (dans {@link #V}). */
    private static void toLocal(float x, float y, float z, Camera camera) {
        V.set(x, y, z);
        if (firstPerson) {
            camera.rotation().conjugate(ScepterSway.Q).transform(V);
        }
        NORMAL.transform(V);
    }

    // ---------------------------------------------------------------- matériaux

    /** Dessins pleins suivants dans la case de matériau {@code index} de la texture de l'allure. */
    static void material(int index) {
        float u = (index % 4) / 4f;
        float v = (index / 4) / 4f;
        solids.paint(sprite, u + 0.01f, v + 0.01f, u + 0.24f, v + 0.24f);
    }

    // ---------------------------------------------------------------- chaînette

    /** Chaînette de quatre maillons pendue au collet, petit engrenage au bout ; suit le bas du monde et le retard. */
    private static void chain(int light) {
        material(BRASS);
        float ax = 9.4f;
        float ay = 14f;
        float az = 8;
        float sway = Mth.sin(time * 0.07f) * 0.12f;
        for (int i = 0; i < 4; i++) {
            float bend = 0.35f + 0.22f * i;
            float dx = downX + lagX * bend * 0.35f + sway * 0.3f * i;
            float dy = downY + lagY * bend * 0.35f;
            float dz = downZ + lagZ * bend * 0.35f + sway * 0.2f;
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            float bx = ax + dx / len * 1.05f;
            float by = ay + dy / len * 1.05f;
            float bz = az + dz / len * 1.05f;
            solids.link(ax, ay, az, bx, by, bz, 0.5f, i % 2 == 0 ? 0 : 90, FxSolids.BRASS, 0xFFFFFFFF, light);
            ax = bx;
            ay = by;
            az = bz;
            if (i == 3) {
                material(COPPER_LIGHT);
                solids.pushLocal(ax + dx / len * 0.8f, ay + dy / len * 0.8f, az + dz / len * 0.8f);
                solids.alignY(dx, dy, dz);
                solids.gear(0.75f, 0.28f, 8, time * 3 + lagX * 40, FxSolids.BRASS, 0xFFFFFFFF, light);
                solids.pop();
            }
        }
    }
}
