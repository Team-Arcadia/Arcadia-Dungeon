package com.arcadia.dungeon.core.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ce que l'éditeur d'effets propose : réglages fixes et propriétés animables utiles à chaque sorte de calque (avec
 * leurs bornes, celles du format), calque de départ de chaque sorte, et modèles de départ d'un effet.
 */
public final class FxPresets {

    /** Réglage fixe d'un calque : nom JSON, bornes, entier ou non. Les choix (mode, sorte, son) sont à part. */
    public record Param(String name, float min, float max, boolean integer) {}

    /** Modèles de départ faits ici (les effets livrés servent aussi de modèles, côté client). */
    public static final List<String> TEMPLATES = List.of("empty", "circle", "burst", "aura", "fire", "ice",
            "lightning", "heal", "impact", "projectile", "slash", "smoke", "zone_circle", "zone_cone", "zone_line");

    private static final int GOLD = 0xFFFFD27A;
    private static final int PALE = 0xFFFFF1C8;

    private FxPresets() {}

    /** Réglages fixes utiles à une sorte de calque. */
    public static List<Param> params(FxLayerType type) {
        return switch (type) {
            case RING -> List.of(new Param("segments", 3, 128, true), new Param("dash", 0, 0.95f, false));
            case RUNES -> List.of(new Param("count", 1, 48, true));
            case POLYGON -> List.of(new Param("sides", 3, 24, true), new Param("step", 1, 11, true));
            case MOTIF -> List.of(new Param("motif", 0, FxEffectLimits.MAX_MOTIFS - 1, true));
            case ARC -> List.of(new Param("segments", 3, 32, true), new Param("sweep", 1, 360, false));
            case LIGHTNING -> List.of(new Param("segments", 3, 32, true));
            case PARTICLES -> List.of(new Param("rate", 0, 16, true), new Param("life", 1, 80, true),
                    new Param("speed", 0, 2, false), new Param("gravity", -0.2f, 0.2f, false));
            case FLASH -> List.of(new Param("ticks", 1, 40, true));
            case SOUND -> List.of(new Param("volume", 0, 2, false), new Param("pitch", 0.5f, 2, false));
            default -> List.of();
        };
    }

    /** Propriétés animables lues par une sorte de calque (la couleur est à part, voir {@link #colored}). */
    public static List<FxProp> props(FxLayerType type) {
        List<FxProp> out = new ArrayList<>();
        switch (type.kind) {
            case SCREEN, AUDIO -> {
                out.add(FxProp.INTENSITY);
                return out;
            }
            default -> {
            }
        }
        if (type == FxLayerType.EFFECT) {
            // L'effet lancé garde ses propres couleurs et tailles : seul le point de lancement compte.
            out.addAll(List.of(FxProp.X, FxProp.Y, FxProp.Z));
            return out;
        }
        out.add(FxProp.OPACITY);
        switch (type) {
            case RING, RUNES, POLYGON, GLYPHS, ARC -> out.addAll(List.of(FxProp.SIZE, FxProp.WIDTH, FxProp.ROTATION,
                    FxProp.PROGRESS));
            case MOTIF, IMAGE -> out.addAll(List.of(FxProp.SIZE, FxProp.ROTATION));
            case WAVE -> out.add(FxProp.SIZE);
            case BEAM, COLUMN -> out.addAll(List.of(FxProp.HEIGHT, FxProp.WIDTH));
            case SPHERE -> out.addAll(List.of(FxProp.SIZE, FxProp.PROGRESS));
            case LIGHTNING -> out.addAll(List.of(FxProp.HEIGHT, FxProp.WIDTH));
            case PARTICLES -> out.addAll(List.of(FxProp.SIZE, FxProp.HEIGHT, FxProp.WIDTH, FxProp.INTENSITY));
            case LIGHT -> out.addAll(List.of(FxProp.SIZE, FxProp.INTENSITY));
            case TRAIL -> out.add(FxProp.WIDTH);
            case SHAPE -> out.addAll(List.of(FxProp.SIZE, FxProp.HEIGHT, FxProp.WIDTH, FxProp.ROTATION));
            case MODEL -> out.addAll(List.of(FxProp.SIZE, FxProp.ROTATION));
            case ZONE -> out.addAll(List.of(FxProp.SIZE, FxProp.WIDTH, FxProp.PROGRESS, FxProp.ROTATION));
            case DISTORT -> out.addAll(List.of(FxProp.SIZE, FxProp.WIDTH, FxProp.PROGRESS, FxProp.INTENSITY));
            default -> {
            }
        }
        out.addAll(List.of(FxProp.X, FxProp.Y, FxProp.Z));
        return out;
    }

    /** Vrai si la couleur compte pour cette sorte (pas la secousse ni le son). */
    public static boolean colored(FxLayerType type) {
        return type != FxLayerType.SHAKE && type != FxLayerType.SOUND && type != FxLayerType.EFFECT
                && type != FxLayerType.DISTORT;
    }

    /** Vrai si le plan (sol, mur, caméra) compte pour cette sorte : formes plates du cercle. */
    public static boolean planar(FxLayerType type) {
        return type.kind == FxLayerType.Kind.CIRCLE || type == FxLayerType.ARC || type == FxLayerType.IMAGE;
    }

    /** Valeur d'un réglage fixe par son nom JSON. */
    public static float param(FxParams p, String name) {
        return switch (name) {
            case "segments" -> p.segments();
            case "sides" -> p.sides();
            case "step" -> p.step();
            case "count" -> p.count();
            case "motif" -> p.motif();
            case "volume" -> p.volume();
            case "pitch" -> p.pitch();
            case "rate" -> p.rate();
            case "life" -> p.life();
            case "speed" -> p.speed();
            case "gravity" -> p.gravity();
            case "dash" -> p.dash();
            case "sweep" -> p.sweep();
            case "ticks" -> p.ticks();
            default -> throw new IllegalArgumentException(name);
        };
    }

    /**
     * Réglage fixe changé, borné ; une étoile garde un pas au plus égal à la moitié des côtés. Les choix passent
     * par {@link #choice}.
     */
    public static FxParams param(FxParams p, FxLayerType type, String name, float value) {
        Param spec = params(type).stream().filter(s -> s.name.equals(name)).findFirst().orElse(null);
        float v = spec == null ? value : FxEdit.clamp(value, spec.min, spec.max);
        int i = Math.round(v);
        int sides = name.equals("sides") ? i : p.sides();
        int step = name.equals("step") ? i : p.step();
        if (type == FxLayerType.POLYGON && step * 2 > sides) {
            step = Math.max(1, sides / 2);
        }
        return new FxParams(name.equals("segments") ? i : p.segments(), sides, step,
                name.equals("count") ? i : p.count(), p.text(), name.equals("motif") ? i : p.motif(), p.mode(),
                p.kind(), p.sound(), name.equals("volume") ? v : p.volume(), name.equals("pitch") ? v : p.pitch(),
                name.equals("rate") ? i : p.rate(), name.equals("life") ? i : p.life(),
                name.equals("speed") ? v : p.speed(), name.equals("gravity") ? v : p.gravity(),
                name.equals("dash") ? v : p.dash(), name.equals("sweep") ? v : p.sweep(),
                name.equals("ticks") ? i : p.ticks());
    }

    /** Choix changé : {@code mode}, {@code kind}, {@code sound} ou {@code text} (texte des glyphes, nettoyé). */
    public static FxParams choice(FxParams p, String name, String value) {
        String v = value == null ? "" : value;
        if (name.equals("text")) {
            StringBuilder clean = new StringBuilder();
            for (char c : v.toCharArray()) {
                if ((c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == ' ' || c == '.'
                        || c == '-') && clean.length() < FxEffectLimits.MAX_TEXT) {
                    clean.append(c);
                }
            }
            v = clean.toString();
        }
        return new FxParams(p.segments(), p.sides(), p.step(), p.count(), name.equals("text") ? v : p.text(),
                p.motif(), name.equals("mode") ? v : p.mode(), name.equals("kind") ? v : p.kind(),
                name.equals("sound") ? v : p.sound(), p.volume(), p.pitch(), p.rate(), p.life(), p.speed(),
                p.gravity(), p.dash(), p.sweep(), p.ticks());
    }

    // ---------------------------------------------------------------- calques de départ

    /**
     * Calque de départ d'une sorte, sur toute la ligne de temps ({@code length} ticks). {@code sound} : son permis
     * pour un calque de son (ignoré sinon).
     */
    public static FxLayer layer(FxLayerType type, int length, String sound) {
        FxParams d = FxParams.DEFAULT;
        FxParams p = switch (type) {
            case RING -> withSegments(d, 64);
            case POLYGON -> new FxParams(48, 6, 2, 12, "", 0, "", "spark", "", 1, 1, 2, 20, 0.1f, 0, 0, 360, 6);
            case GLYPHS -> choice(d, "text", "ABCDEFGHIJKL");
            case SPHERE -> choice(d, "mode", "shield");
            case COLUMN -> choice(d, "mode", "flame");
            case DISTORT -> choice(d, "mode", "shock");
            case ARC -> new FxParams(16, 5, 1, 12, "", 0, "", "spark", "", 1, 1, 2, 20, 0.1f, 0, 0, 180, 6);
            case LIGHTNING -> withSegments(d, 12);
            case SOUND -> choice(d, "sound", sound);
            default -> d;
        };
        FxTrack[] tracks = new FxTrack[FxProp.COUNT];
        float end = length;
        switch (type) {
            case RING -> put(tracks, FxProp.SIZE, 1.5f, FxProp.WIDTH, 0.08f);
            case RUNES -> {
                put(tracks, FxProp.SIZE, 1.25f, FxProp.WIDTH, 0.22f);
                tracks[FxProp.ROTATION.ordinal()] = ramp(0, end, 0, 90);
            }
            case POLYGON -> {
                put(tracks, FxProp.SIZE, 1.4f, FxProp.WIDTH, 0.06f);
                tracks[FxProp.PROGRESS.ordinal()] = ramp(0, Math.min(end, 12), 0, 1);
            }
            case GLYPHS -> {
                put(tracks, FxProp.SIZE, 1.75f, FxProp.WIDTH, 0.18f);
                tracks[FxProp.ROTATION.ordinal()] = ramp(0, end, 0, -60);
            }
            case MOTIF -> put(tracks, FxProp.SIZE, 1.6f, FxProp.ROTATION, 0);
            case WAVE -> tracks[FxProp.SIZE.ordinal()] = ramp(0, Math.min(end, 16), 0.3f, 4);
            case BEAM -> put(tracks, FxProp.HEIGHT, 6, FxProp.WIDTH, 0.3f);
            case SPHERE -> put(tracks, FxProp.SIZE, 1.3f, FxProp.Y, 0);
            case COLUMN -> put(tracks, FxProp.HEIGHT, 3.5f, FxProp.WIDTH, 0.6f);
            case ARC -> {
                put(tracks, FxProp.SIZE, 1.6f, FxProp.WIDTH, 0.12f);
                tracks[FxProp.ROTATION.ordinal()] = ramp(0, end, 0, 360);
            }
            case LIGHTNING -> put(tracks, FxProp.HEIGHT, 5, FxProp.WIDTH, 0.08f);
            case PARTICLES -> put(tracks, FxProp.SIZE, 1.2f, FxProp.WIDTH, 0.08f);
            case IMAGE -> put(tracks, FxProp.SIZE, 1, FxProp.Y, 1);
            case TRAIL -> put(tracks, FxProp.WIDTH, 0.35f, FxProp.WIDTH, 0.35f);
            case SHAPE -> {
                put(tracks, FxProp.SIZE, 0.6f, FxProp.Y, 1.4f);
                tracks[FxProp.ROTATION.ordinal()] = ramp(0, end, 0, 180);
            }
            case MODEL -> {
                put(tracks, FxProp.SIZE, 1, FxProp.Y, 0.2f);
                tracks[FxProp.ROTATION.ordinal()] = ramp(0, end, 0, 360);
            }
            case LIGHT -> put(tracks, FxProp.SIZE, 2.2f, FxProp.Y, 0.4f);
            case ZONE -> {
                put(tracks, FxProp.SIZE, 3, FxProp.WIDTH, 2);
                tracks[FxProp.PROGRESS.ordinal()] = new FxTrack(new float[] {0, end}, new float[] {0, 1},
                        new FxEase[] {FxEase.LINEAR, FxEase.LINEAR});
            }
            case DISTORT -> {
                // Onde qui part du lanceur et s'efface en s'élargissant.
                put(tracks, FxProp.SIZE, 4, FxProp.WIDTH, 1.2f);
                put(tracks, FxProp.INTENSITY, 0.6f, FxProp.Y, 0.5f);
                tracks[FxProp.PROGRESS.ordinal()] = ramp(0, Math.min(end, 16), 0, 1);
                tracks[FxProp.OPACITY.ordinal()] = ramp(0, Math.min(end, 16), 1, 0);
            }
            case SHAKE -> put(tracks, FxProp.INTENSITY, 0.5f, FxProp.INTENSITY, 0.5f);
            case FLASH -> put(tracks, FxProp.INTENSITY, 0.4f, FxProp.INTENSITY, 0.4f);
            default -> {
            }
        }
        if (type == FxLayerType.LIGHT) {
            tracks[FxProp.OPACITY.ordinal()] = FxTrack.constant(0.6f);
        }
        FxColorTrack color = type == FxLayerType.MODEL ? null : type == FxLayerType.ZONE
                ? FxColorTrack.constant(0xFFFF3A24) : colored(type) ? FxColorTrack.constant(
                type.kind == FxLayerType.Kind.CIRCLE ? GOLD : PALE) : null;
        FxLayer.Plane plane = type == FxLayerType.IMAGE ? FxLayer.Plane.CAMERA : FxLayer.Plane.GROUND;
        // Particules neuves : émetteur libre (disque, jet vers le haut, point doux qui grossit puis s'efface).
        FxEmitter emitter = type == FxLayerType.PARTICLES ? FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 20).with("size_end", 1.6f) : null;
        FxImage image = type == FxLayerType.PARTICLES ? FxImage.DEFAULT
                : type == FxLayerType.IMAGE ? FxImage.DEFAULT.with("sprite", "flare") : null;
        // Traînée neuve : elle suit une orbite autour du lanceur, pour se voir tout de suite.
        FxPath path = type == FxLayerType.TRAIL ? FxPath.preset("orbit") : null;
        // Forme neuve : un cristal qui jaillit ; modèle neuf : le familier du chasseur (connu de tout client).
        FxShape shape = type == FxLayerType.SHAPE ? FxShape.DEFAULT.with("form", "crystal").with("sides", 6)
                .with("grow", 0.2f) : type == FxLayerType.MODEL ? FxShape.DEFAULT_MODEL_SHAPE.with("grow", 0.2f) : null;
        return new FxLayer(type, "", 0, Math.max(1, length), 1, 0, 0, plane, FxLayer.Tint.INHERIT, p, tracks, color,
                emitter, image, path, null, shape);
    }

    /** Calque de particules au jet d'origine (anneau qui monte), celui des modèles de départ d'avant les émetteurs. */
    private static FxLayer classicParticles(int length) {
        return FxEdit.image(FxEdit.emitter(layer(FxLayerType.PARTICLES, length, ""), null), null);
    }

    // ---------------------------------------------------------------- modèles de départ

    /** Effet de départ ({@link #TEMPLATES}, « empty » si le nom est inconnu) ; {@code sound} : son de l'explosion. */
    public static FxEffect template(String name, String sound) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "circle" -> circle();
            case "burst" -> burst(sound);
            case "aura" -> aura();
            case "fire", "ice", "lightning", "heal", "impact", "projectile", "slash", "smoke" ->
                    FxStarters.of(name.toLowerCase(Locale.ROOT), sound);
            case "zone_circle", "zone_cone", "zone_line" -> FxAnnounces.of(name.toLowerCase(Locale.ROOT));
            default -> new FxEffect("", 40, false, 40, 0, false, List.of(),
                    List.of(layer(FxLayerType.RING, 40, sound)));
        };
    }

    private static FxEffect circle() {
        int n = 80;
        FxLayer outer = layer(FxLayerType.RING, n, "");
        outer = FxEdit.track(outer, FxProp.SIZE, track(0, 1.9f, 10, 1.9f));
        outer = FxEdit.track(outer, FxProp.PROGRESS, ramp(0, 14, 0, 1));
        FxLayer inner = FxEdit.track(layer(FxLayerType.RING, n, ""), FxProp.SIZE, FxTrack.constant(1.15f));
        inner = FxEdit.params(inner, param(inner.params, FxLayerType.RING, "dash", 0.5f));
        inner = FxEdit.track(inner, FxProp.ROTATION, ramp(0, n, 0, -120));
        FxLayer star = layer(FxLayerType.POLYGON, n, "");
        star = FxEdit.params(star, param(param(star.params, FxLayerType.POLYGON, "sides", 5), FxLayerType.POLYGON,
                "step", 2));
        star = FxEdit.track(star, FxProp.ROTATION, ramp(0, n, 0, 72));
        FxLayer runes = layer(FxLayerType.RUNES, n, "");
        runes = FxEdit.track(runes, FxProp.SIZE, FxTrack.constant(1.6f));
        FxLayer light = layer(FxLayerType.LIGHT, n, "");
        List<FxLayer> layers = new ArrayList<>(List.of(outer, inner, star, runes, light));
        for (int i = 0; i < layers.size(); i++) {
            layers.set(i, FxEdit.track(layers.get(i), FxProp.OPACITY, fade(n, i == 4 ? 0.6f : 1)));
        }
        return new FxEffect("", n, false, n, 0, true, List.of(), layers);
    }

    private static FxEffect burst(String sound) {
        int n = 30;
        FxLayer wave = layer(FxLayerType.WAVE, n, "");
        wave = FxEdit.track(wave, FxProp.OPACITY, ramp(0, 16, 1, 0));
        FxLayer sparks = FxEdit.timing(classicParticles(n), n, 0, 6, 1, 0);
        sparks = FxEdit.params(sparks, param(param(sparks.params, FxLayerType.PARTICLES, "rate", 8),
                FxLayerType.PARTICLES, "speed", 0.25f));
        FxLayer flash = FxEdit.timing(layer(FxLayerType.FLASH, n, ""), n, 0, 1, 1, 0);
        FxLayer light = FxEdit.track(layer(FxLayerType.LIGHT, n, ""), FxProp.OPACITY, ramp(0, 20, 0.8f, 0));
        List<FxLayer> layers = new ArrayList<>(List.of(wave, sparks, flash, light));
        if (FxEffectLimits.sound(sound)) {
            layers.add(FxEdit.timing(layer(FxLayerType.SOUND, n, sound), n, 0, 1, 1, 0));
        }
        return new FxEffect("", n, false, n, 0, true, List.of(), layers);
    }

    private static FxEffect aura() {
        int n = 40;
        FxLayer sphere = layer(FxLayerType.SPHERE, n, "");
        sphere = FxEdit.track(sphere, FxProp.OPACITY, FxTrack.constant(0.5f));
        FxLayer motes = classicParticles(n);
        motes = FxEdit.params(motes, FxPresets.param(FxPresets.param(choice(motes.params, "kind", "ember"),
                FxLayerType.PARTICLES, "gravity", -0.02f), FxLayerType.PARTICLES, "rate", 1));
        FxLayer ring = FxEdit.track(layer(FxLayerType.RING, n, ""), FxProp.SIZE, FxTrack.constant(1.3f));
        return new FxEffect("", n, true, 200, 0, true, List.of(), List.of(sphere, motes, ring));
    }

    private static FxParams withSegments(FxParams d, int segments) {
        return new FxParams(segments, d.sides(), d.step(), d.count(), d.text(), d.motif(), d.mode(), d.kind(),
                d.sound(), d.volume(), d.pitch(), d.rate(), d.life(), d.speed(), d.gravity(), d.dash(), d.sweep(),
                d.ticks());
    }

    private static void put(FxTrack[] tracks, FxProp a, float va, FxProp b, float vb) {
        tracks[a.ordinal()] = FxTrack.constant(va);
        tracks[b.ordinal()] = FxTrack.constant(vb);
    }

    /** Deux clés : {@code v0} à {@code t0}, {@code v1} à {@code t1} (arrivée douce). */
    static FxTrack ramp(float t0, float t1, float v0, float v1) {
        if (t1 <= t0) {
            return FxTrack.constant(v1);
        }
        return new FxTrack(new float[] {t0, t1}, new float[] {v0, v1}, new FxEase[] {FxEase.OUT, FxEase.LINEAR});
    }

    private static FxTrack track(float t0, float v0, float t1, float v1) {
        return new FxTrack(new float[] {t0, t1}, new float[] {v0, v1}, new FxEase[] {FxEase.BACK, FxEase.LINEAR});
    }

    /** Apparition en 6 ticks, tenue, disparition sur les 12 derniers. */
    private static FxTrack fade(int n, float peak) {
        return new FxTrack(new float[] {0, 6, n - 12, n}, new float[] {0, peak, peak, 0},
                new FxEase[] {FxEase.OUT, FxEase.LINEAR, FxEase.IN, FxEase.LINEAR});
    }
}
