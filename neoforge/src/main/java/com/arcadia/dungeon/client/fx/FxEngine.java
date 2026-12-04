package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.net.SkillFx;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Moteur des effets du monde : reçoit {@link SkillFx}, garde au plus {@value #MAX_ACTIVE} effets actifs
 * (cases réutilisées, le plus ancien est remplacé) et {@value FxParticles#MAX} particules, les dessine en fin de
 * rendu du niveau en un seul lot additif (shader {@code fx}), puis lance les post-effets si quelque chose les
 * exige. Sortie immédiate quand rien n'est actif.
 */
public final class FxEngine {

    public static final int MAX_ACTIVE = 64;
    /** Un effet n'est jamais gardé plus longtemps, quoi que dise son dessin. */
    public static final int MAX_DURATION = 600;
    /** Effets reçus trop tard (latence, horloge décalée) : ignorés au-delà de cet âge. */
    private static final int STALE_TICKS = 40;

    private static final Map<String, FxHandler> HANDLERS = new HashMap<>();
    private static final FxInstance[] SLOTS = new FxInstance[MAX_ACTIVE];
    private static final FxDraw DRAW = new FxDraw();
    private static final FxInstance PROBE = new FxInstance();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static VertexBuffer vbo;
    private static int active;
    private static int next;
    /** Niveau des effets en cours : un autre niveau (changement de dimension, reconnexion) les vide. */
    private static ClientLevel level;

    static {
        for (int i = 0; i < SLOTS.length; i++) {
            SLOTS[i] = new FxInstance();
        }
    }

    private FxEngine() {}

    /** Associe un dessin à un identifiant d'effet ({@code arcadia_dungeon:bolt}…). */
    public static void register(String effectId, FxHandler handler) {
        HANDLERS.put(effectId, handler);
    }

    /** Dessin permanent et discret (signes des passifs, aura du boss) ; {@code active()} faux : rien à faire. */
    public interface Ambient {
        boolean active();

        /** Un tick client (moments des passifs). */
        default void tick(long gameTime) {}

        void render(long gameTime, float partial, FxDraw draw);
    }

    private static final Ambient[] AMBIENTS = new Ambient[16];
    private static int ambients;

    public static void ambient(Ambient value) {
        if (ambients < AMBIENTS.length) {
            AMBIENTS[ambients++] = value;
        }
    }

    public static int activeCount() {
        return active;
    }

    /** Particules vivantes des émetteurs libres (jeu et aperçu de l'Atelier). */
    public static int emitterParticles() {
        return FxEmitters.count();
    }

    /** Effets codés connus de ce client, triés (crochets proposés par l'Atelier). */
    public static java.util.List<String> ids() {
        return new java.util.TreeSet<>(HANDLERS.keySet()).stream().toList();
    }

    /**
     * Message reçu du serveur (thread client). Effet inconnu : ignoré. Les effets liés à un effet codé
     * ({@link FxBinds}) partent avec lui ; une liaison « remplacer » prend sa place. Rend la case prise, ou
     * {@code null}.
     */
    public static FxInstance receive(SkillFx fx) {
        if (FxBinds.onEffect(fx)) {
            return null;
        }
        return start(fx);
    }

    /** Joue un effet sans regarder les liaisons (effets liés eux-mêmes). */
    static FxInstance start(SkillFx fx) {
        FxHandler handler = HANDLERS.get(fx.effectId());
        if (handler == null && fx.effectId().startsWith(com.arcadia.dungeon.core.fx.FxEffectLimits.EFFECT_PREFIX)) {
            // Effet en données (fx:<id>) : un seul lecteur pour tous.
            handler = DataFx.HANDLER;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (handler == null || minecraft.level == null) {
            return null;
        }
        checkLevel(minecraft.level);
        long age = minecraft.level.getGameTime() - fx.startTick();
        PROBE.set(fx, handler);
        int duration = Math.min(handler.durationTicks(PROBE), MAX_DURATION);
        PROBE.release();
        if (age > STALE_TICKS && age > duration) {
            return null;
        }
        FxInstance slot = SLOTS[next];
        if (!slot.active()) {
            active++;
        }
        next = (next + 1) % SLOTS.length;
        slot.set(fx, handler);
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        float distance = (float) Math.sqrt(camera.distanceToSqr(fx.x(), fx.y(), fx.z()));
        handler.start(slot, distance);
        return slot;
    }

    /** Premier effet actif de cet identifiant (diagnostic, auto-test), {@code null} s'il n'y en a pas. */
    public static FxInstance active(String effectId) {
        for (FxInstance fx : SLOTS) {
            if (fx.active() && effectId.equals(fx.effectId)) {
                return fx;
            }
        }
        return null;
    }

    /** Effet actif de cet identifiant, cette graine et cette phase (appelé à l'arrivée d'un message). */
    static FxInstance find(String effectId, long seed, int phase) {
        for (FxInstance fx : SLOTS) {
            if (fx.active() && fx.seed == seed && fx.phase == phase && effectId.equals(fx.effectId)) {
                return fx;
            }
        }
        return null;
    }

    /** Effet purement local (moments des passifs) : jamais envoyé par le serveur. */
    static void spawnLocal(String effectId, double x, double y, double z, float yaw, long seed, UUID caster) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            receive(new SkillFx(effectId, SkillFx.CAST, x, y, z, yaw, seed, caster, minecraft.level.getGameTime()));
        }
    }

    private static void checkLevel(ClientLevel current) {
        if (current != level) {
            if (level != null) {
                FxClient.clear();
            }
            level = current;
        }
    }

    /** Tick client : paliers des effets, particules, retrait des effets finis. */
    static void tick(long gameTime) {
        ClientLevel current = Minecraft.getInstance().level;
        checkLevel(current);
        for (int i = 0; i < ambients; i++) {
            if (AMBIENTS[i].active()) {
                AMBIENTS[i].tick(gameTime);
            }
        }
        FxParticles.tick(ScreenFx.timeScale());
        FxEmitters.tick(ScreenFx.timeScale());
        if (active == 0) {
            return;
        }
        for (FxInstance fx : SLOTS) {
            if (fx.active()) {
                long age = gameTime - fx.startTick;
                int duration = Math.min(fx.handler.durationTicks(fx), MAX_DURATION);
                if (age > duration || age < -STALE_TICKS) {
                    fx.release();
                    active--;
                } else if (age >= 0) {
                    fx.track(1);
                    fx.handler.tick(fx, (int) age);
                }
            }
        }
    }

    static void clear() {
        for (FxInstance fx : SLOTS) {
            fx.release();
        }
        active = 0;
        next = 0;
        FxParticles.clear();
        FxEmitters.clear();
        FxMotifPass.clear();
        FxModelPass.clear();
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        boolean ambientOn = false;
        for (int i = 0; i < ambients; i++) {
            ambientOn |= AMBIENTS[i].active();
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long gameTime = minecraft.level.getGameTime();
        boolean world = active > 0 || FxParticles.count() > 0 || FxEmitters.count() > 0;
        boolean post = FxPost.needed(world, gameTime, partial);
        if (!world && !ambientOn && !post) {
            return;
        }
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        VIEW.set(event.getModelViewMatrix());
        PROJECTION.set(event.getProjectionMatrix());
        boolean bloomed = false;
        // Déformations d'écran posées par les calques de cette image (aucune si la passe ne tournera pas).
        FxDistort.begin();
        FxDistort.capturing = post && FxPost.distortionOn();
        try {
            if (world || ambientOn) {
                bloomed = drawWorld(minecraft, camera, cam, gameTime, partial, world && post);
            }
        } finally {
            FxDistort.end();
        }
        if (post) {
            FxPost.process(bloomed, VIEW, PROJECTION, camera.getLeftVector(), cam.x, cam.y, cam.z, gameTime, partial);
        }
    }

    /** Construit le lot, le dessine dans la scène, puis (bloom) dans la cible de lumière. Vrai si bloom fait. */
    private static boolean drawWorld(Minecraft minecraft, Camera camera, Vec3 cam, long gameTime, float partial,
                                     boolean bloom) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        DRAW.begin(buffer, FxShaders.available(), cam.x, cam.y, cam.z, camera.getLeftVector(), camera.getUpVector());
        for (FxInstance fx : SLOTS) {
            if (fx.active()) {
                float age = (gameTime - fx.startTick) + partial;
                if (age >= 0 && age <= Math.min(fx.handler.durationTicks(fx), MAX_DURATION)) {
                    fx.track(partial);
                    fx.handler.render(fx, age, DRAW);
                }
            }
        }
        for (int i = 0; i < ambients; i++) {
            if (AMBIENTS[i].active()) {
                AMBIENTS[i].render(gameTime, partial, DRAW);
            }
        }
        FxParticles.render(DRAW, partial, ScreenFx.timeScale());
        FxEmitters.render(DRAW, partial, ScreenFx.timeScale());
        DRAW.end();
        MeshData mesh = buffer.build();
        // Modèles d'abord (opaques, ils écrivent la profondeur), la lumière additive ensuite.
        FxModelPass.flush(VIEW, PROJECTION);
        if (mesh == null) {
            FxMotifPass.flush(VIEW, PROJECTION);
            return false;
        }
        if (vbo == null) {
            vbo = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        }
        FxAtlas.ensureFilter();
        float seconds = (float) ((gameTime % 72000L) + partial) / 20f;
        ShaderInstance shader = FxShaders.bind(seconds);
        minecraft.getMainRenderTarget().bindWrite(false);
        RenderSystem.setShaderTexture(0, FxAtlas.TEXTURE);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        boolean biased = FxCompat.beginDepthBias();
        vbo.bind();
        vbo.upload(mesh);
        // Vue seule (sans translation) : les sommets sont déjà relatifs à la caméra.
        vbo.drawWithShader(VIEW, PROJECTION, shader);
        FxCompat.endDepthBias(biased);
        boolean bloomed = false;
        if (bloom && FxPost.beginBloomTarget()) {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            vbo.bind();
            vbo.drawWithShader(VIEW, PROJECTION, shader);
            FxPost.endBloomTarget();
            bloomed = true;
        }
        FxMotifPass.flush(VIEW, PROJECTION);
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        return bloomed;
    }
}
