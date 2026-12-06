package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxProp;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/**
 * Lecteur générique des effets en données ({@code fx:<id>}) : un seul {@link FxHandler} pour tous. Le dessin est
 * pur selon l'âge (ligne de temps, boucle, exemplaires répétés, pistes) et passe par {@link DataFxDraw} ; les
 * à-côtés (particules, secousse, éclair d'écran, sons) sont joués par tick, au début de chaque exemplaire. La phase
 * du message porte la classe du lanceur (code de {@link FxEffectLimits#casterCode}) pour la teinte. Niveau de
 * détail selon la distance à la caméra. Rien n'est alloué par image.
 */
public final class DataFx implements FxHandler {

    public static final DataFx HANDLER = new DataFx();
    /** Vrai pendant un tick de l'aperçu de l'Atelier ({@link FxPreview}) : effets d'écran et son détournés. */
    static boolean preview;

    private static final int[] CLASS_COLORS = {FxColors.WHITE, FxColors.GUARDIAN, FxColors.MAGE, FxColors.ENGINEER,
            FxColors.HUNTER};

    private DataFx() {}

    /** Effet lu de cette instance, résolu une fois ; {@code null} si l'effet est inconnu de ce client. */
    static FxLibrary.Compiled compiled(FxInstance fx) {
        if (fx.data instanceof FxLibrary.Compiled compiled && compiled.alive()) {
            return compiled;
        }
        // Première lecture, ou effet republié pendant qu'il joue : la version en vigueur prend le relais.
        String id = FxEffectLimits.fromEffectId(fx.effectId);
        FxLibrary.Compiled compiled = id == null ? null : FxLibrary.get(id);
        fx.data = compiled;
        return compiled;
    }

    @Override
    public int durationTicks(FxInstance fx) {
        FxLibrary.Compiled compiled = compiled(fx);
        if (compiled == null) {
            return 0;
        }
        // Étirée sur la durée de l'action, prolongée jusqu'à la fin des effets lancés.
        return (int) Math.ceil(FxSpawns.extent(compiled.effect, compiled.effect.stretch(fx.ctxDuration), 0));
    }

    @Override
    public void start(FxInstance fx, float distanceToCamera) {
        compiled(fx);
        fx.color = casterColor(fx.phase);
        fx.lod = distanceToCamera < 24 ? 1 : distanceToCamera < 48 ? 0.6f : 0.35f;
        float yaw = (float) Math.toRadians(fx.yaw);
        fx.dx = (float) -Math.sin(yaw);
        fx.dy = 0;
        fx.dz = (float) Math.cos(yaw);
    }

    /** Couleur de la classe codée dans la phase ; blanc si aucune. */
    static int casterColor(int code) {
        return code > 0 && code < CLASS_COLORS.length ? CLASS_COLORS[code] : FxColors.WHITE;
    }

    @Override
    public void tick(FxInstance fx, int age) {
        FxLibrary.Compiled compiled = compiled(fx);
        if (compiled == null) {
            return;
        }
        FxEffect effect = compiled.effect;
        FxSpawns.enter(compiled);
        // Ligne de temps étirée sur la durée de l'action : ticks de la ligne franchis depuis le tick d'avant.
        float stretch = effect.stretch(fx.ctxDuration);
        int scaled = stretch == 1 ? age : (int) (age / stretch);
        int prevScaled = age == 0 ? -1 : stretch == 1 ? age - 1 : (int) ((age - 1) / stretch);
        int length = effect.length();
        int t = effect.loop() ? scaled % length : scaled;
        int prevT = age == 0 ? -1 : effect.loop() ? prevScaled % length : prevScaled;
        boolean wrapped = effect.loop() && age > 0 && t < prevT;
        for (int l = 0; l < effect.layers().size(); l++) {
            FxLayer layer = effect.layers().get(l);
            FxLayerType type = layer.type;
            if (type == FxLayerType.EFFECT) {
                FxSpawns.tick(fx, effect, layer, age, stretch);
                continue;
            }
            if (type == FxLayerType.TRAIL && !preview && !FxSpawns.nested()) {
                // Traînée d'os : un relevé par tick, une seule fois par effet (la première traînée d'os).
                if (layer.trail.followsBone() && firstBoneTrail(effect, l)) {
                    FxTrails.record(fx, layer);
                }
                continue;
            }
            if (type.kind == FxLayerType.Kind.CIRCLE || type.kind == FxLayerType.Kind.WORLD
                    && type != FxLayerType.PARTICLES) {
                continue;
            }
            for (int k = 0; k < layer.repeat; k++) {
                int start = layer.startOf(k);
                int span = layer.span();
                // Début de l'exemplaire franchi depuis le tick d'avant : un calque court n'est jamais sauté.
                boolean begun = crossed(prevT, t, wrapped, length, start, span);
                int local = t - start;
                if (!begun && (local < 0 || local >= span)) {
                    continue;
                }
                int ticks = covered(prevT, t, wrapped, length, start, span);
                local = Math.max(0, Math.min(span - 1, local));
                if (type == FxLayerType.PARTICLES) {
                    particles(fx, compiled, layer, k, local, age, begun, ticks);
                } else if (begun) {
                    once(fx, effect, layer);
                }
            }
        }
    }

    /** Début franchi entre deux ticks de la ligne de temps ; avec retour de boucle, la fin puis le début de cycle. */
    private static boolean crossed(int prevT, int t, boolean wrapped, int length, int start, int span) {
        return wrapped ? FxEffect.crossed(prevT, length, start, span) || FxEffect.crossed(-1, t, start, span)
                : FxEffect.crossed(prevT, t, start, span);
    }

    /** Ticks de la ligne de temps franchis dans l'exemplaire depuis le tick d'avant (au moins 1). */
    private static int covered(int prevT, int t, boolean wrapped, int length, int start, int span) {
        int n = wrapped ? overlap(prevT, length - 1, start, span) + overlap(-1, t, start, span)
                : overlap(prevT, t, start, span);
        return Math.max(1, n);
    }

    /** Ticks de ]prev, t] dans [start, start + span[. */
    private static int overlap(int prev, int t, int start, int span) {
        return Math.max(0, Math.min(t, start + span - 1) - Math.max(prev + 1, start) + 1);
    }

    private static boolean firstBoneTrail(FxEffect effect, int index) {
        for (int i = 0; i < index; i++) {
            FxLayer before = effect.layers().get(i);
            if (before.type == FxLayerType.TRAIL && before.trail.followsBone()) {
                return false;
            }
        }
        return true;
    }

    private static void once(FxInstance fx, FxEffect effect, FxLayer layer) {
        DataFxDraw.place(fx, layer, 0);
        double x = DataFxDraw.px;
        double y = DataFxDraw.py;
        double z = DataFxDraw.pz;
        float intensity = layer.prop(FxProp.INTENSITY, 0);
        if (preview) {
            // Aperçu de l'Atelier : éclair et secousse dans la vue, son sans position.
            FxPreview.once(layer, tint(fx, effect, layer, 0), intensity);
            return;
        }
        switch (layer.type) {
            case SHAKE -> ScreenFx.shake(Math.min(FxEffectLimits.MAX_SHAKE, intensity), distance(x, y, z));
            case FLASH -> ScreenFx.flash(tint(fx, effect, layer, 0) & 0xFFFFFF,
                    Math.min(FxEffectLimits.MAX_FLASH, intensity), layer.params.ticks());
            case SOUND -> {
                ResourceLocation id = ResourceLocation.tryParse(layer.params.sound());
                SoundEvent sound = id == null ? null : BuiltInRegistries.SOUND_EVENT.get(id);
                if (sound != null) {
                    FxSounds.play(x, y, z, sound, layer.params.volume() * Math.min(1, intensity),
                            layer.params.pitch());
                }
            }
            default -> { }
        }
    }

    private static float distance(double x, double y, double z) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return (float) Math.sqrt(camera.distanceToSqr(x, y, z));
    }

    /** Particules d'un exemplaire pour ce tick : nombre réduit au loin, directions tirées de la graine. */
    private static void particles(FxInstance fx, FxLibrary.Compiled compiled, FxLayer layer, int copy, int local,
                                  int age, boolean begun, int ticks) {
        FxEffect effect = compiled.effect;
        // Débit multiplié par les ticks de ligne franchis (ligne comprimée sur une action courte).
        float rate = layer.params.rate() * fx.lod * layer.prop(FxProp.INTENSITY, local) * ticks;
        if (begun) {
            // Rafale au début de l'exemplaire (tout calque de particules), réduite au loin comme le débit.
            rate += layer.emitterOrDefault().burst() * fx.lod;
        }
        int count = (int) rate + (FxDraw.unit(fx.seed, age * 7 + copy) < rate - (int) rate ? 1 : 0);
        if (count <= 0) {
            return;
        }
        DataFxDraw.place(fx, layer, local);
        int argb = tint(fx, effect, layer, local);
        if (layer.free()) {
            FxEmitters.emit(fx, compiled, layer, count, local, argb, fx.seed ^ (long) effect.seed() * 31 ^ layer.seed,
                    age * 977 + copy * 131);
            return;
        }
        float radius = layer.prop(FxProp.SIZE, local) * DataFxDraw.fit;
        float size = Math.max(0.03f, layer.prop(FxProp.WIDTH, local));
        float speed = layer.params.speed();
        int kind = Math.max(0, FxLayerType.PARTICLE_KINDS.indexOf(layer.params.kind()));
        long seed = fx.seed ^ (long) effect.seed() * 31 ^ layer.seed;
        for (int i = 0; i < count; i++) {
            int n = (age * 16 + i) * 5 + copy * 977;
            double angle = FxDraw.unit(seed, n) * Math.PI * 2;
            float reach = (float) Math.sqrt(FxDraw.unit(seed, n + 1)) * radius;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            float up = 0.35f + 0.65f * FxDraw.unit(seed, n + 2);
            float out = FxDraw.unit(seed, n + 3);
            FxParticles.spawn(kind, DataFxDraw.px + cos * reach, DataFxDraw.py + 0.05, DataFxDraw.pz + sin * reach,
                    (float) cos * speed * out, speed * up, (float) sin * speed * out,
                    layer.params.life() * (0.7f + 0.3f * FxDraw.unit(seed, n + 4)), size, argb, 0.92f,
                    layer.params.gravity(), Double.NaN);
        }
    }

    @Override
    public void render(FxInstance fx, float age, FxDraw draw) {
        FxLibrary.Compiled compiled = compiled(fx);
        if (compiled == null) {
            return;
        }
        FxEffect effect = compiled.effect;
        FxSpawns.enter(compiled);
        float stretch = effect.stretch(fx.ctxDuration);
        float t = effect.timeAt(age / stretch);
        FxTrails.partial = age - (float) Math.floor(age);
        DataFxDraw.lightLeft = FxEffectLimits.MAX_LIGHT_ALPHA;
        for (int l = 0; l < effect.layers().size(); l++) {
            FxLayer layer = effect.layers().get(l);
            if (layer.type == FxLayerType.EFFECT) {
                FxSpawns.render(fx, effect, layer, age, stretch, draw);
                continue;
            }
            FxLayerType.Kind kind = layer.type.kind;
            if (kind == FxLayerType.Kind.SCREEN || kind == FxLayerType.Kind.AUDIO
                    || layer.type == FxLayerType.PARTICLES) {
                continue;
            }
            for (int k = 0; k < layer.repeat; k++) {
                float local = t - layer.startOf(k);
                if (local >= 0 && local < layer.span()) {
                    DataFxDraw.layer(fx, compiled, layer, k, local, tint(fx, effect, layer, local), draw);
                }
            }
        }
    }

    /** Couleur du calque à cet instant : piste, teinte du lanceur, opacité. */
    static int tint(FxInstance fx, FxEffect effect, FxLayer layer, float local) {
        int argb = layer.color(local);
        if (layer.casterTint(effect.caster())) {
            int c = fx.color;
            int r = (argb >> 16 & 0xFF) * (c >> 16 & 0xFF) / 255;
            int g = (argb >> 8 & 0xFF) * (c >> 8 & 0xFF) / 255;
            int b = (argb & 0xFF) * (c & 0xFF) / 255;
            argb = argb & 0xFF000000 | r << 16 | g << 8 | b;
        }
        return FxColors.withAlpha(argb, layer.prop(FxProp.OPACITY, local));
    }
}
