package com.arcadia.dungeon.core.fx;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

/**
 * Un calque d'effet : une sorte ({@link FxLayerType}) vivante de {@code start} à {@code end} (ticks de la ligne de
 * temps), répétée {@code repeat} fois tous les {@code every} ticks, avec ses paramètres fixes et ses pistes. Les
 * pistes se lisent en ticks depuis le début de chaque exemplaire. Immuable ; lecture sans allocation.
 */
public final class FxLayer {

    /** Plan des formes plates : au sol, debout face au regard du lanceur, ou tourné vers la caméra. */
    public enum Plane {
        GROUND, WALL, CAMERA;

        public String json() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Couleur du calque : celle de l'effet, la sienne, ou teintée par la classe du lanceur. */
    public enum Tint {
        INHERIT, FIXED, CASTER;

        public String json() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * Échelle liée au contexte fourni par le jeu ({@code none}, {@code radius}, {@code range}) : la taille et la
     * trajectoire du calque sont multipliées par le rayon ou la portée de l'action quand le jeu les connaît (repli 1).
     */
    public static final java.util.List<String> FITS = java.util.List.of("none", "radius", "range");

    /** Coût forfaitaire d'une copie d'un calque modèle, en quads. */
    public static final int MODEL_COST = 32;

    public final FxLayerType type;
    public final String name;
    public final int start;
    public final int end;
    public final int repeat;
    public final int every;
    public final int seed;
    public final Plane plane;
    public final Tint tint;
    public final FxParams params;
    /** Émetteur libre d'un calque de particules, {@code null} : jet d'origine (anneau qui monte). */
    public final FxEmitter emitter;
    /** Image d'un calque image ou des particules d'un émetteur libre, {@code null} : aucune (forme d'origine). */
    public final FxImage image;
    /** Trajectoire suivie par le calque ({@link FxPath}), {@code null} : il reste à son décalage. */
    public final FxPath path;
    /** Réglages d'un calque traînée ({@link FxTrail}), {@code null} pour les autres sortes. */
    public final FxTrail trail;
    /** Réglages d'un calque forme ou modèle ({@link FxShape}), {@code null} pour les autres sortes. */
    public final FxShape shape;
    /** Échelle liée au contexte ({@link #FITS}) ; {@code none} pour les effets d'écran et le son. */
    public final String fit;
    /** Réglages d'un calque zone ({@link FxZone}), {@code null} pour les autres sortes. */
    public final FxZone zone;
    /** Effet lancé par un calque effet ({@link FxSpawn}), {@code null} pour les autres sortes. */
    public final FxSpawn spawn;
    /**
     * Mesure posée du calque à laquelle le contexte du jeu est rapporté : portée horizontale de sa trajectoire s'il
     * en a une (le point le plus éloigné de l'origine), sinon sa taille au départ ; 0,25 au moins.
     */
    public final float fitReference;
    private final FxTrack[] tracks;
    private final FxColorTrack color;

    public FxLayer(FxLayerType type, String name, int start, int end, int repeat, int every, int seed, Plane plane,
                   Tint tint, FxParams params, FxTrack[] tracks, FxColorTrack color) {
        this(type, name, start, end, repeat, every, seed, plane, tint, params, tracks, color, null, null);
    }

    public FxLayer(FxLayerType type, String name, int start, int end, int repeat, int every, int seed, Plane plane,
                   Tint tint, FxParams params, FxTrack[] tracks, FxColorTrack color, FxEmitter emitter,
                   FxImage image) {
        this(type, name, start, end, repeat, every, seed, plane, tint, params, tracks, color, emitter, image, null,
                null);
    }

    public FxLayer(FxLayerType type, String name, int start, int end, int repeat, int every, int seed, Plane plane,
                   Tint tint, FxParams params, FxTrack[] tracks, FxColorTrack color, FxEmitter emitter,
                   FxImage image, FxPath path, FxTrail trail) {
        this(type, name, start, end, repeat, every, seed, plane, tint, params, tracks, color, emitter, image, path,
                trail, null);
    }

    public FxLayer(FxLayerType type, String name, int start, int end, int repeat, int every, int seed, Plane plane,
                   Tint tint, FxParams params, FxTrack[] tracks, FxColorTrack color, FxEmitter emitter,
                   FxImage image, FxPath path, FxTrail trail, FxShape shape) {
        this(type, name, start, end, repeat, every, seed, plane, tint, params, tracks, color, emitter, image, path,
                trail, shape, null, null, null);
    }

    public FxLayer(FxLayerType type, String name, int start, int end, int repeat, int every, int seed, Plane plane,
                   Tint tint, FxParams params, FxTrack[] tracks, FxColorTrack color, FxEmitter emitter,
                   FxImage image, FxPath path, FxTrail trail, FxShape shape, String fit, FxZone zone,
                   FxSpawn spawn) {
        this.type = Objects.requireNonNull(type);
        this.name = name == null ? "" : name;
        this.start = start;
        this.end = end;
        this.repeat = Math.max(1, repeat);
        this.every = every;
        this.seed = seed;
        this.plane = plane == null ? Plane.GROUND : plane;
        this.tint = tint == null ? Tint.INHERIT : tint;
        this.params = params == null ? FxParams.DEFAULT : params;
        this.tracks = tracks == null ? new FxTrack[FxProp.COUNT] : Arrays.copyOf(tracks, FxProp.COUNT);
        this.color = color;
        this.emitter = type == FxLayerType.PARTICLES ? emitter : null;
        this.image = type == FxLayerType.IMAGE ? image == null ? FxImage.DEFAULT : image
                : type == FxLayerType.PARTICLES || type == FxLayerType.SHAPE ? image : null;
        this.path = type.kind == FxLayerType.Kind.SCREEN ? null : path;
        this.trail = type == FxLayerType.TRAIL ? trail == null ? FxTrail.DEFAULT : trail : null;
        this.shape = type == FxLayerType.SHAPE ? shape == null || !shape.model.isEmpty() ? FxShape.DEFAULT : shape
                : type == FxLayerType.MODEL ? shape == null || shape.model.isEmpty() ? FxShape.DEFAULT_MODEL_SHAPE
                : shape : null;
        this.fit = type.kind == FxLayerType.Kind.SCREEN || type.kind == FxLayerType.Kind.AUDIO || fit == null
                || !FITS.contains(fit) ? "none" : fit;
        this.zone = type == FxLayerType.ZONE ? zone == null ? FxZone.DEFAULT : zone : null;
        this.spawn = type == FxLayerType.EFFECT ? spawn == null ? FxSpawn.DEFAULT : spawn : null;
        this.fitReference = reference();
    }

    private float reference() {
        float ref = 0;
        if (path != null) {
            for (int i = 0; i < path.count(); i++) {
                ref = Math.max(ref, (float) Math.sqrt(path.x(i) * path.x(i) + path.z(i) * path.z(i)));
            }
        } else {
            ref = prop(FxProp.SIZE, 0);
        }
        return Float.isFinite(ref) ? Math.max(MIN_FIT_REFERENCE, ref) : 1;
    }

    /** Plus petite mesure de référence et plus grand facteur du contexte. */
    public static final float MIN_FIT_REFERENCE = 0.25f;
    public static final float MAX_FIT_SCALE = 16;

    /**
     * Facteur du contexte : la mesure {@code context} (rayon ou portée donnés par le jeu, en blocs) rapportée à
     * {@link #fitReference}, pour que la zone ou la trajectoire mesure exactement ce que dit le jeu ; 1 sans
     * contexte ({@code context <= 0}) ou quand le calque n'est pas lié.
     */
    public float fitScale(float context) {
        if (fit.equals("none") || !(context > 0)) {
            return 1;
        }
        return Math.min(MAX_FIT_SCALE, context / fitReference);
    }

    /** Vrai si le calque dessine une image (calque image, particules libres, forme texturée). */
    public boolean imaged() {
        return free() || type == FxLayerType.IMAGE || type == FxLayerType.SHAPE;
    }

    /** Vrai pour des particules à émetteur libre (émetteur ou image posés). */
    public boolean free() {
        return type == FxLayerType.PARTICLES && (emitter != null || image != null);
    }

    /** Émetteur en vigueur (celui par défaut si seule l'image est posée). */
    public FxEmitter emitterOrDefault() {
        return emitter == null ? FxEmitter.DEFAULT : emitter;
    }

    /** Image en vigueur (point lumineux par défaut). */
    public FxImage imageOrDefault() {
        return image == null ? FxImage.DEFAULT : image;
    }

    /** Durée d'un exemplaire, en ticks. */
    public int span() {
        return end - start;
    }

    /** Début de l'exemplaire {@code copy} sur la ligne de temps. */
    public int startOf(int copy) {
        return start + copy * every;
    }

    /** Piste d'une propriété, {@code null} si elle garde sa valeur par défaut. */
    public FxTrack track(FxProp prop) {
        return tracks[prop.ordinal()];
    }

    /** Piste de couleur, {@code null} si blanche. */
    public FxColorTrack colorTrack() {
        return color;
    }

    /** Valeur d'une propriété à {@code t} ticks du début de l'exemplaire. */
    public float prop(FxProp prop, float t) {
        FxTrack track = tracks[prop.ordinal()];
        return track == null ? prop.fallback : track.sample(t);
    }

    /** Couleur ARGB à {@code t} ticks du début de l'exemplaire. */
    public int color(float t) {
        return color == null ? FxColorTrack.WHITE : color.sample(t);
    }

    /** Vrai si la couleur suit la classe du lanceur. */
    public boolean casterTint(boolean effectCaster) {
        return tint == Tint.CASTER || tint == Tint.INHERIT && effectCaster;
    }

    /** Plus grande valeur que prend une propriété (sa valeur par défaut sans piste). */
    public float peak(FxProp prop) {
        FxTrack track = tracks[prop.ordinal()];
        return track == null ? prop.fallback : track.peak();
    }

    /** Quads dessinés par image pour un exemplaire. */
    public int cost() {
        return switch (type) {
            case RING, ARC -> params.segments();
            case RUNES -> params.count();
            case POLYGON -> params.sides();
            case GLYPHS -> params.text().length();
            case LIGHTNING -> params.segments() * 2;
            case TRAIL -> trail.segments();
            case SHAPE -> shape.quads(image != null) * shape.count();
            // Un modèle n'est pas fait de quads de l'atlas : forfait par copie (son dessin est borné à part).
            case MODEL -> MODEL_COST * shape.count();
            case ZONE -> zone.cost();
            default -> type.baseCost;
        };
    }

    /** Particules vivantes au plus pour tous les exemplaires (0 hors particules). */
    public int particles() {
        if (type != FxLayerType.PARTICLES) {
            return 0;
        }
        int life = free() ? (int) Math.ceil(params.life() * (1 + emitterOrDefault().lifeVar())) : params.life();
        int burst = free() ? emitterOrDefault().burst() : 0;
        return (params.rate() * Math.min(life, span() + life) + burst) * repeat;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FxLayer other && type == other.type && name.equals(other.name) && start == other.start
                && end == other.end && repeat == other.repeat && every == other.every && seed == other.seed
                && plane == other.plane && tint == other.tint && params.equals(other.params)
                && Arrays.equals(tracks, other.tracks) && Objects.equals(color, other.color)
                && Objects.equals(emitter, other.emitter) && Objects.equals(image, other.image)
                && Objects.equals(path, other.path) && Objects.equals(trail, other.trail)
                && Objects.equals(shape, other.shape) && fit.equals(other.fit) && Objects.equals(zone, other.zone)
                && Objects.equals(spawn, other.spawn);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, name, start, end, repeat, seed, params);
    }
}
