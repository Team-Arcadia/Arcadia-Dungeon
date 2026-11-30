package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.fx.FxCurves;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Caméra d'intro du boss : la vue se tourne vers lui et zoome, {@value BossTimelines#INTRO_TICKS} ticks au
 * plus. Interface masquée (sauf le bandeau d'intro), déplacements, clics et compétences gelés. Échap la passe ;
 * elle s'arrête seule à la mort du joueur, au changement de niveau, à la déconnexion ou si un autre écran
 * s'ouvre. La caméra reste sur le joueur : seule l'orientation est modifiée, la rotation réelle est rendue
 * intacte à la fin.
 */
public final class BossIntro {

    public static final ResourceLocation LAYER = ArcadiaDungeon.id("boss_intro");
    private static final ResourceLocation SCREEN_FX = ArcadiaDungeon.id("screen_fx");
    private static final int BLEND_IN = 12;
    private static final int BLEND_OUT = 10;
    private static final float ZOOM = 0.22f;

    private static boolean active;
    private static int age;
    private static UUID bossId;
    private static double tx;
    private static double ty;
    private static double tz;
    private static float savedYaw;
    private static float savedPitch;
    private static Level level;
    private static Supplier<Component> name = Component::empty;
    /** Durée de l'intro en cours : prolongée par une scène de dialogue du boss. */
    private static int duration = BossTimelines.INTRO_TICKS;
    private static int extra;

    private BossIntro() {}

    public static boolean active() {
        return active;
    }

    static void register(Supplier<Component> bossName) {
        name = bossName;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, BossIntro::angles);
        NeoForge.EVENT_BUS.addListener(BossIntro::fov);
        NeoForge.EVENT_BUS.addListener(BossIntro::input);
        NeoForge.EVENT_BUS.addListener(BossIntro::interaction);
        NeoForge.EVENT_BUS.addListener(BossIntro::layer);
        NeoForge.EVENT_BUS.addListener(BossIntro::screen);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    /** Démarre l'intro vers le boss {@code id} (repli : la position donnée). Sans effet si désactivée. */
    static void start(UUID id, double x, double y, double z) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!FxConfig.bossIntro() || active || player == null || minecraft.level == null || !player.isAlive()) {
            return;
        }
        active = true;
        age = 0;
        duration = BossTimelines.INTRO_TICKS + extra;
        extra = 0;
        bossId = id;
        tx = x;
        ty = y + 2;
        tz = z;
        savedYaw = player.getYRot();
        savedPitch = player.getXRot();
        level = minecraft.level;
    }

    /**
     * Prolonge l'intro de {@code ticks} (scène de dialogue du boss) : l'intro en cours, ou la prochaine si la scène
     * arrive avant elle.
     */
    public static void extend(int ticks) {
        int value = Math.max(0, Math.min(ticks, 20 * 30));
        if (active) {
            duration = Math.max(duration, BossTimelines.INTRO_TICKS + value);
        } else if (FxConfig.bossIntro()) {
            extra = value;
        }
    }

    /** Fin de l'intro (Échap, fin du temps, déconnexion...). Idempotent. */
    public static void stop() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (active && player != null) {
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
        }
        active = false;
        bossId = null;
        level = null;
    }

    private static void tick() {
        if (!active) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || minecraft.level != level || !player.isAlive()
                || ++age >= duration) {
            stop();
            return;
        }
        // La souris ne tourne pas le joueur pendant l'intro.
        player.setYRot(savedYaw);
        player.setXRot(savedPitch);
        player.yRotO = savedYaw;
        player.xRotO = savedPitch;
        Entity boss = null;
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity.getUUID().equals(bossId)) {
                boss = entity;
                break;
            }
        }
        if (boss != null) {
            tx = boss.getX();
            ty = boss.getY() + boss.getBbHeight() * 0.75;
            tz = boss.getZ();
        }
    }

    /** 0 → 1 à l'entrée, 1 → 0 à la sortie, courbes douces. */
    private static float blend(float t) {
        float in = FxCurves.easeOutCubic(FxCurves.clamp(t / BLEND_IN));
        float out = FxCurves.easeOutCubic(FxCurves.clamp((duration - t) / BLEND_OUT));
        return Math.min(in, out);
    }

    private static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (!active) {
            return;
        }
        var cam = event.getCamera().getPosition();
        double dx = tx - cam.x;
        double dy = ty - cam.y;
        double dz = tz - cam.z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1e-3 && Math.abs(dy) < 1e-3) {
            return;
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, flat));
        float k = blend(age + (float) event.getPartialTick());
        float from = event.getYaw();
        float delta = ((yaw - from) % 360 + 540) % 360 - 180;
        event.setYaw(from + delta * k);
        event.setPitch(event.getPitch() + (pitch - event.getPitch()) * k);
    }

    private static void fov(ViewportEvent.ComputeFov event) {
        if (active) {
            float k = blend(age + (float) event.getPartialTick());
            event.setFOV(event.getFOV() * (1 - ZOOM * k));
        }
    }

    private static void input(MovementInputUpdateEvent event) {
        if (active) {
            var in = event.getInput();
            in.forwardImpulse = 0;
            in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = false;
            in.jumping = false;
            in.shiftKeyDown = false;
        }
    }

    private static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        if (active) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    private static void layer(RenderGuiLayerEvent.Pre event) {
        if (active && !event.getName().equals(LAYER) && !event.getName().equals(SCREEN_FX)
                && !event.getName().equals(com.arcadia.dungeon.client.dialogue.DialogueOverlay.LAYER)) {
            event.setCanceled(true);
        }
    }

    private static void screen(ScreenEvent.Opening event) {
        if (!active) {
            return;
        }
        if (event.getNewScreen() instanceof PauseScreen) {
            // Échap passe l'intro sans ouvrir le menu.
            event.setCanceled(true);
        }
        stop();
    }

    /** Bandeau d'intro : bandes noires de cinéma et nom du boss, en fondu. */
    static void render(GuiGraphics graphics, DeltaTracker delta) {
        if (!active) {
            return;
        }
        float k = blend(age + delta.getGameTimeDeltaPartialTick(false));
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        int bar = Math.round(h * 0.11f * k);
        if (bar > 0) {
            graphics.fill(0, 0, w, bar, 0xFF05070B);
            graphics.fill(0, h - bar, w, h, 0xFF05070B);
            graphics.fill(0, bar, w, bar + 1, FxColors.withAlpha(0xFFB87333, 0.6f * k));
            graphics.fill(0, h - bar - 1, w, h - bar, FxColors.withAlpha(0xFFB87333, 0.6f * k));
        }
        // Avec une scène de dialogue, le nom est dans le cartouche de la boîte.
        float textK = com.arcadia.dungeon.client.dialogue.DialogueOverlay.active() ? 0
                : FxCurves.clamp((age - 8) / 8f) * k;
        if (textK > 0.05f) {
            Minecraft minecraft = Minecraft.getInstance();
            int alpha = Math.max(5, Math.round(textK * 255)) << 24;
            graphics.pose().pushPose();
            graphics.pose().translate(w / 2f, h * 0.70f, 0);
            graphics.pose().scale(2, 2, 1);
            Component title = name.get();
            graphics.drawString(minecraft.font, title, -minecraft.font.width(title) / 2, 0, alpha | 0xF2B544, true);
            graphics.pose().popPose();
            Component skip = Component.translatable("arcadia_dungeon.boss.intro_skip");
            graphics.drawString(minecraft.font, skip, w - minecraft.font.width(skip) - 8, h - Math.max(bar, 12) + 2,
                    alpha | 0x9AA3B5, false);
        }
    }
}
