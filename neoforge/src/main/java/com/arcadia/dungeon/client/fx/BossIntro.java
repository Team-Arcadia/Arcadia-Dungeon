package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.dialogue.DialogueOverlay;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.fx.FxCurves;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Caméra d'intro du boss. Deux formes :
 * <ul>
 *   <li>courte (apparition commune) : la vue se tourne vers lui et zoome, {@value BossTimelines#INTRO_TICKS} ticks au
 *   plus ; la caméra reste sur le joueur, seule l'orientation est modifiée ;</li>
 *   <li>mise en scène ({@link #startStaged}, boss qui a une entrée à jouer) : caméra libre sur un trajet par clés
 *   ({@link CameraPath}, le même calcul que le voyage dans la brume, posé par le même mixin) : elle part du sol
 *   devant lui, monte le long de lui, tourne pendant qu'il arrache son épée, le prend en contre-plongée quand il
 *   rugit (titre à l'écran), puis revient en douceur à la vue du joueur. Version courte pour les joueurs « droit au
 *   but ». Espace, Entrée ou clic gauche la passent (comme une réplique) ; le dialogue du boss ne commence qu'après
 *   elle.</li>
 * </ul>
 * Interface masquée (sauf le bandeau d'intro), déplacements, clics et compétences gelés. Échap passe tout ; l'intro
 * s'arrête seule à la mort du joueur, au changement de niveau, à la déconnexion ou si un autre écran s'ouvre. La
 * rotation réelle du joueur est rendue intacte à la fin.
 */
public final class BossIntro {

    public static final ResourceLocation LAYER = ArcadiaDungeon.id("boss_intro");
    private static final ResourceLocation SCREEN_FX = ArcadiaDungeon.id("screen_fx");
    private static final int BLEND_IN = 12;
    private static final int BLEND_OUT = 10;
    private static final float ZOOM = 0.22f;
    /** Retour de la caméra libre vers la vue du joueur, en ticks. */
    private static final int RETURN = 22;
    private static final int RETURN_BRIEF = 12;
    /** Au-delà, le joueur est trop loin de l'arène pour être emmené par la caméra. */
    private static final float STAGED_RANGE = 64;

    /**
     * Trajet de la mise en scène, en fraction de sa durée : angle autour du boss (degrés, 0 = face à lui), distance,
     * hauteur de la caméra et hauteur visée (en hauteurs de boss). Sol devant l'épée, montée le long de lui, tour
     * pendant l'arrachage, contre-plongée du rugissement.
     */
    private static final float[][] STAGED = {
            {0.00f, -40, 1.55f, 0.05f, 0.16f},
            {0.16f, -32, 1.40f, 0.12f, 0.30f},
            {0.33f, -16, 1.40f, 0.52f, 0.48f},
            {0.46f, 12, 1.50f, 0.72f, 0.52f},
            {0.58f, 44, 1.60f, 0.55f, 0.60f},
            {0.72f, 30, 1.60f, 0.22f, 0.66f},
            {0.90f, 16, 1.75f, 0.24f, 0.62f},
            {1.00f, 12, 1.85f, 0.26f, 0.60f},
    };
    private static final float[][] BRIEF = {
            {0.00f, 34, 1.75f, 0.20f, 0.58f},
            {0.60f, 22, 1.50f, 0.24f, 0.62f},
            {1.00f, 18, 1.45f, 0.26f, 0.62f},
    };
    private static final double[] KEY = new double[4];
    private static final double[] POSE = new double[6];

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
    /** Mise en scène : ticks de caméra libre (0 : intro courte), pieds et orientation du boss, sa hauteur. */
    private static int staged;
    private static boolean brief;
    private static double bx;
    private static double by;
    private static double bz;
    private static float bossYaw;
    private static float bossHeight = 4;
    /** Dernier tick client où un boss a été vu en pleine entrée (barre et musique de boss retenues). */
    private static long heldAt = Long.MIN_VALUE;

    private BossIntro() {}

    public static boolean active() {
        return active;
    }

    /** Vrai tant que la caméra libre de la mise en scène tourne : le dialogue du boss attend. */
    public static boolean staging() {
        return active && staged > 0 && age < staged;
    }

    /** Un boss joue son entrée (vu par le client ce tick ou le précédent) : ni barre de boss ni musique de boss. */
    public static boolean bossHeld() {
        Minecraft minecraft = Minecraft.getInstance();
        return active || minecraft.level != null && minecraft.level.getGameTime() - heldAt <= 2;
    }

    /** Signalé à chaque tick client par les effets d'un boss figé dans son entrée. */
    static void holdBoss(long gameTime) {
        heldAt = gameTime;
    }

    static void register(Supplier<Component> bossName) {
        name = bossName;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, BossIntro::angles);
        NeoForge.EVENT_BUS.addListener(BossIntro::fov);
        NeoForge.EVENT_BUS.addListener(BossIntro::input);
        NeoForge.EVENT_BUS.addListener(BossIntro::interaction);
        NeoForge.EVENT_BUS.addListener(BossIntro::layer);
        NeoForge.EVENT_BUS.addListener(BossIntro::screen);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderHandEvent event) -> {
            if (staging()) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    /** Démarre l'intro vers le boss {@code id} (repli : la position donnée). Sans effet si désactivée. */
    static void start(UUID id, double x, double y, double z) {
        if (begin(id, x, y, z)) {
            staged = 0;
            brief = false;
            duration = BossTimelines.INTRO_TICKS + extra;
            extra = 0;
            ty = y + 2;
        }
    }

    /**
     * Démarre la mise en scène autour du boss {@code id}, posé en (x, y, z) et tourné vers {@code yaw} ; {@code brief} :
     * version courte. Sans effet si l'intro est désactivée, déjà en cours, ou si le joueur est loin de l'arène.
     */
    static void startStaged(UUID id, double x, double y, double z, float yaw, float height, boolean brief) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.distanceToSqr(x, y, z) > STAGED_RANGE * STAGED_RANGE || !begin(id, x, y, z)) {
            return;
        }
        staged = brief ? BossTimelines.BRIEF_TICKS : BossTimelines.STAGED_TICKS;
        BossIntro.brief = brief;
        duration = staged + extra;
        extra = 0;
        bx = x;
        by = y;
        bz = z;
        bossYaw = yaw;
        bossHeight = Math.max(1.5f, height);
        ty = y + bossHeight * 0.75;
    }

    private static boolean begin(UUID id, double x, double y, double z) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!FxConfig.bossIntro() || active || player == null || minecraft.level == null || !player.isAlive()) {
            return false;
        }
        active = true;
        age = 0;
        bossId = id;
        tx = x;
        tz = z;
        savedYaw = player.getYRot();
        savedPitch = player.getXRot();
        level = minecraft.level;
        return true;
    }

    /**
     * Prolonge l'intro de {@code ticks} (scène de dialogue du boss) : l'intro en cours, ou la prochaine si la scène
     * arrive avant elle. Après une mise en scène, la scène suit la caméra libre.
     */
    public static void extend(int ticks) {
        int value = Math.max(0, Math.min(ticks, 20 * 30));
        if (active) {
            duration = Math.max(duration, (staged > 0 ? Math.max(age, staged) : BossTimelines.INTRO_TICKS) + value);
        } else if (FxConfig.bossIntro()) {
            extra = value;
        }
    }

    /** Passe la caméra libre (touche des dialogues) : retour à la vue du joueur, la scène de dialogue commence. */
    public static void skipStaged() {
        if (staging()) {
            duration -= staged - age;
            staged = age;
            if (duration <= age) {
                stop();
            }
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
        staged = 0;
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
            if (staged > 0) {
                bossHeight = Math.max(1.5f, boss.getBbHeight());
            }
        }
    }

    // ---------------------------------------------------------------- caméra libre

    /**
     * Pose de la caméra libre (x, y, z, yaw, pitch, détachée), ou {@code null} si elle ne pilote pas. Les arguments
     * sont la pose calculée par le jeu : le retour s'y raccorde, en première comme en troisième personne.
     */
    public static double[] cameraPose(float partial, double vx, double vy, double vz, float vyaw, float vpitch) {
        if (!staging()) {
            return null;
        }
        float t = age + partial;
        float u = Mth.clamp(t / staged, 0, 1);
        CameraPath.sample(brief ? BRIEF : STAGED, u, KEY, false);
        float angle = (bossYaw + (float) KEY[0]) * Mth.DEG_TO_RAD;
        double radius = Math.min(KEY[1] * bossHeight, 9.5);
        double x = bx - Mth.sin(angle) * radius;
        double z = bz + Mth.cos(angle) * radius;
        double y = by + Math.max(0.3, KEY[2] * bossHeight);
        double dx = bx - x;
        double dy = by + KEY[3] * bossHeight - y;
        double dz = bz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        float back = CameraPath.smooth((t - (staged - (brief ? RETURN_BRIEF : RETURN))) / (brief ? RETURN_BRIEF : RETURN));
        POSE[0] = Mth.lerp(back, x, vx);
        POSE[1] = Mth.lerp(back, y, vy);
        POSE[2] = Mth.lerp(back, z, vz);
        POSE[3] = yaw + Mth.wrapDegrees(vyaw - yaw) * back;
        POSE[4] = Mth.lerp(back, pitch, vpitch);
        POSE[5] = back < 0.92f ? 1 : 0;
        return POSE;
    }

    /** 0 → 1 à l'entrée (après la caméra libre s'il y en a une), 1 → 0 à la sortie, courbes douces. */
    private static float blend(float t) {
        float in = FxCurves.easeOutCubic(FxCurves.clamp((t - staged) / BLEND_IN));
        float out = FxCurves.easeOutCubic(FxCurves.clamp((duration - t) / BLEND_OUT));
        return Math.min(in, out);
    }

    /** Bandes de cinéma : présentes dès le début, caméra libre comprise. */
    private static float bands(float t) {
        float in = FxCurves.easeOutCubic(FxCurves.clamp(t / BLEND_IN));
        float out = FxCurves.easeOutCubic(FxCurves.clamp((duration - t) / BLEND_OUT));
        return Math.min(in, out);
    }

    private static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (!active || staging()) {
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
        if (active && !staging()) {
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
                && !event.getName().equals(DialogueOverlay.LAYER)) {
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
        float t = age + delta.getGameTimeDeltaPartialTick(false);
        float k = bands(t);
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        if (staged > 0 && t < 8) {
            // Coupe vers la caméra libre : l'image sort du noir.
            graphics.fill(0, 0, w, h, FxColors.withAlpha(0xFF05070B, 1 - CameraPath.smooth(t / 8f)));
        }
        int bar = Math.round(h * 0.11f * k);
        if (bar > 0) {
            graphics.fill(0, 0, w, bar, 0xFF05070B);
            graphics.fill(0, h - bar, w, h, 0xFF05070B);
            graphics.fill(0, bar, w, bar + 1, FxColors.withAlpha(0xFFB87333, 0.6f * k));
            graphics.fill(0, h - bar - 1, w, h - bar, FxColors.withAlpha(0xFFB87333, 0.6f * k));
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (staged > 0) {
            stagedTitle(graphics, minecraft, t, k, w, h, bar);
            return;
        }
        // Avec une scène de dialogue, le nom est dans le cartouche de la boîte.
        float textK = DialogueOverlay.active() ? 0 : FxCurves.clamp((age - 8) / 8f) * k;
        if (textK > 0.05f) {
            int alpha = Math.max(5, Math.round(textK * 255)) << 24;
            graphics.pose().pushPose();
            graphics.pose().translate(w / 2f, h * 0.70f, 0);
            graphics.pose().scale(2, 2, 1);
            Component title = name.get();
            graphics.drawString(minecraft.font, title, -minecraft.font.width(title) / 2, 0, alpha | 0xF2B544, true);
            graphics.pose().popPose();
            skipHint(graphics, minecraft, w, h, bar, alpha);
        }
    }

    /**
     * Titre de la mise en scène : le nom du boss s'inscrit en grand quand il rugit (dès le début dans la version
     * courte), souligné d'un filet qui s'étire, et s'efface au retour de la caméra.
     */
    private static void stagedTitle(GuiGraphics graphics, Minecraft minecraft, float t, float k, int w, int h, int bar) {
        if (t >= staged) {
            return;
        }
        float from = brief ? 4 : staged * 0.70f;
        float in = FxCurves.easeOutCubic(FxCurves.clamp((t - from) / 10f));
        float out = FxCurves.clamp((staged - t) / 8f);
        float textK = Math.min(in, out) * k;
        int hint = Math.max(5, Math.round(FxCurves.clamp(t / 10f) * Math.min(1, out) * k * 255)) << 24;
        skipHint(graphics, minecraft, w, h, bar, hint);
        if (textK <= 0.05f) {
            return;
        }
        int alpha = Math.max(5, Math.round(textK * 255)) << 24;
        Component title = name.get();
        float scale = 3 + 0.25f * (1 - in);
        int half = minecraft.font.width(title) / 2;
        graphics.pose().pushPose();
        graphics.pose().translate(w / 2f, h * 0.66f, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(minecraft.font, title, -half, 0, alpha | 0xFFB04A, true);
        graphics.pose().popPose();
        int line = Math.round((half * 3 + 14) * in);
        int y = Math.round(h * 0.66f) + 31;
        graphics.fill(w / 2 - line, y, w / 2 + line, y + 1, FxColors.withAlpha(0xFFFFB04A, 0.8f * textK));
        graphics.fill(w / 2 - line / 2, y + 2, w / 2 + line / 2, y + 3, FxColors.withAlpha(0xFFB87333, 0.6f * textK));
    }

    private static void skipHint(GuiGraphics graphics, Minecraft minecraft, int w, int h, int bar, int alpha) {
        Component skip = Component.translatable(staged > 0 ? "arcadia_dungeon.boss.intro_skip_staged"
                : "arcadia_dungeon.boss.intro_skip");
        graphics.drawString(minecraft.font, skip, w - minecraft.font.width(skip) - 8, h - Math.max(bar, 12) + 2,
                alpha | 0x9AA3B5, false);
    }

    // ---------------------------------------------------------------- auto-test

    /** Ticks écoulés de l'intro en cours (auto-test). */
    public static int age() {
        return active ? age : -1;
    }

    /** Ticks de caméra libre de l'intro en cours, 0 sans mise en scène (auto-test). */
    public static int stagedTicks() {
        return active ? staged : 0;
    }
}
