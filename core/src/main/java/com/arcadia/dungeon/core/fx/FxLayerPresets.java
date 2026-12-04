package com.arcadia.dungeon.core.fx;

import java.util.List;

/**
 * Préréglages par calque (lot FX3) : un calque tout fait, inséré dans n'importe quel effet (braises, fumée lourde,
 * étincelles d'impact...), étalé sur la ligne de temps de l'effet qui le reçoit. Les préréglages personnels du
 * joueur sont des effets d'un calque gardés côté client ({@link #insert} les recoud de la même façon). Fonctions
 * pures.
 */
public final class FxLayerPresets {

    /** Préréglages livrés, dans l'ordre du menu. */
    public static final List<String> NAMES = List.of("embers", "heavy_smoke", "impact_sparks", "flames",
            "magic_dust", "frost_mist", "shockwave", "ground_cracks", "falling_shards", "soft_glow", "screen_shock",
            "heat_haze");

    private FxLayerPresets() {}

    /** Calque du préréglage {@code name} pour une ligne de temps de {@code length} ticks ({@code null} : inconnu). */
    public static FxLayer of(String name, int length) {
        int n = Math.max(1, length);
        FxLayer l = switch (name) {
            case "embers" -> embers(n);
            case "heavy_smoke" -> heavySmoke(n);
            case "impact_sparks" -> impactSparks(n);
            case "flames" -> flames(n);
            case "magic_dust" -> magicDust(n);
            case "frost_mist" -> frostMist(n);
            case "shockwave" -> shockwave(n);
            case "ground_cracks" -> groundCracks(n);
            case "falling_shards" -> fallingShards(n);
            case "soft_glow" -> softGlow(n);
            case "screen_shock" -> screenShock(n);
            case "heat_haze" -> heatHaze(n);
            default -> null;
        };
        return l == null ? null : FxEdit.name(l, name.replace('_', ' '));
    }

    /**
     * Insère le calque {@code layer} (venu d'un préréglage personnel, avec les motifs de son effet) après le rang
     * {@code at} : ses motifs sont ajoutés à ceux de l'effet et ses renvois renumérotés, sa durée ramenée dans la
     * ligne de temps. Rend l'effet changé, ou {@code null} s'il n'y a plus de place (calques ou motifs).
     */
    public static FxEffect insert(FxEffect e, int at, FxLayer layer, List<byte[]> motifs) {
        if (e.layers().size() >= FxEffectLimits.MAX_LAYERS) {
            return null;
        }
        FxLayer l = layer;
        FxEffect out = e;
        int used = usedMotif(l);
        if (used >= 0) {
            if (used >= motifs.size() || e.motifs().size() >= FxEffectLimits.MAX_MOTIFS) {
                return null;
            }
            int slot = e.motifs().size();
            out = FxEdit.motif(out, slot, motifs.get(used));
            if (l.type == FxLayerType.MOTIF) {
                l = FxEdit.params(l, FxPresets.param(l.params, l.type, "motif", slot));
            }
            if (l.image != null && l.image.motif() >= 0) {
                l = FxEdit.image(l, l.image.with("motif", (float) slot));
            }
        }
        int span = Math.min(l.span(), out.length());
        l = FxEdit.timing(l, out.length(), 0, span, l.repeat, l.every);
        return FxEdit.addLayer(out, Math.max(0, Math.min(at, out.layers().size())), l);
    }

    /** Motif peint dont le calque se sert (motif, image peinte), ou -1. */
    public static int usedMotif(FxLayer l) {
        if (l.type == FxLayerType.MOTIF) {
            return l.params.motif();
        }
        return l.image != null ? l.image.motif() : -1;
    }

    // ---------------------------------------------------------------- calques

    /** Apparition et disparition douces, ou opacité fixe sur une ligne de temps trop courte. */
    private static FxTrack fade(int n, float peak) {
        return n >= 20 ? FxStarters.fade(n, peak) : FxTrack.constant(peak);
    }

    private static FxLayer embers(int n) {
        FxLayer l = FxStarters.particles(n, 3, 34, 0.08f, -0.006f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 30).with("speed_var", 0.7f).with("life_var", 0.4f).with("size_end", 0.2f)
                .with("color_end", "#00FF6A1A"), FxStarters.sprite("dot", true));
        return FxStarters.color(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 0.9f), FxProp.WIDTH, 0.09f),
                0xFFFFC15A);
    }

    private static FxLayer heavySmoke(int n) {
        FxLayer l = FxStarters.particles(n, 2, 50, 0.04f, -0.003f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 14).with("drag", 0.04f).with("size_end", 3.2f).with("fade_in", 0.25f)
                .with("spin", 2).with("spin_var", 1).with("size_var", 0.4f), FxStarters.sprite("smoke", false));
        l = FxStarters.set(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 0.6f), FxProp.WIDTH, 0.8f), FxProp.Y, 0.4f);
        return FxStarters.set(FxStarters.color(l, 0xCC2C2826), FxProp.OPACITY, 0.75f);
    }

    private static FxLayer impactSparks(int n) {
        FxLayer l = FxStarters.particles(n, 0, 14, 0.42f, 0.03f, FxEmitter.DEFAULT.with("shape", "sphere")
                .with("outward", 1).with("burst", 40).with("speed_var", 0.6f).with("drag", 0.06f)
                .with("facing", "velocity").with("stretch", 3).with("color_end", "#00FF7020"),
                FxStarters.sprite("streak", true));
        l = FxStarters.at(l, n, 0, Math.min(n, 3));
        return FxStarters.color(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 0.2f), FxProp.WIDTH, 0.07f),
                0xFFFFE6A0);
    }

    private static FxLayer flames(int n) {
        FxLayer l = FxStarters.particles(n, 10, 22, 0.08f, -0.01f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 12).with("size_end", 0.25f).with("fade_in", 0.1f).with("fade_out", 0.6f)
                .with("spin", 4).with("spin_var", 1).with("color_end", "#FFC0281A"), FxStarters.sprite("flare", true));
        return FxStarters.color(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 0.7f), FxProp.WIDTH, 0.9f),
                0xFFFFC24A);
    }

    private static FxLayer magicDust(int n) {
        FxLayer l = FxStarters.particles(n, 3, 36, 0.03f, -0.004f, FxEmitter.DEFAULT.with("shape", "sphere")
                .with("spread", 180).with("spin", 6).with("spin_var", 1).with("size_end", 0.1f)
                .with("fade_in", 0.3f).with("color_end", "#00B080FF"), FxStarters.sprite("star", true));
        l = FxStarters.set(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 1.4f), FxProp.WIDTH, 0.14f), FxProp.Y, 1);
        return FxStarters.color(l, 0xFFE0D0FF);
    }

    private static FxLayer frostMist(int n) {
        FxLayer l = FxStarters.particles(n, 2, 40, 0.03f, 0.001f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("pitch", 5).with("spread", 20).with("outward", 1).with("drag", 0.05f).with("size_end", 2.4f)
                .with("fade_in", 0.3f), FxStarters.sprite("smoke", false));
        l = FxStarters.set(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 1.2f), FxProp.WIDTH, 0.7f), FxProp.Y, 0.1f);
        return FxStarters.set(FxStarters.color(l, 0xCCBFE8FF), FxProp.OPACITY, 0.6f);
    }

    private static FxLayer shockwave(int n) {
        int end = Math.min(n, 14);
        FxLayer l = FxStarters.at(FxStarters.base(FxLayerType.WAVE, n), n, 0, end);
        l = FxStarters.ramp(FxStarters.color(FxStarters.ramp(l, FxProp.SIZE, 0, end, 0.3f, 4.5f), 0xFFFFE0A8),
                FxProp.OPACITY, 0, end, 1, 0);
        return l;
    }

    private static FxLayer groundCracks(int n) {
        FxLayer l = FxEdit.image(FxEdit.plane(FxStarters.base(FxLayerType.IMAGE, n), FxLayer.Plane.GROUND),
                FxStarters.sprite("cracks", true));
        l = FxStarters.color(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 2.6f), FxProp.Y, 0.03f), 0xFFFF9A48);
        return FxEdit.track(l, FxProp.OPACITY, fade(n, 0.85f));
    }

    private static FxLayer fallingShards(int n) {
        FxLayer l = FxStarters.particles(n, 2, 26, 0.06f, 0.035f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("pitch", -90).with("spread", 10).with("spin", 12).with("spin_var", 1).with("size_var", 0.5f),
                FxStarters.sprite("shard", true));
        l = FxStarters.set(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 1.6f), FxProp.WIDTH, 0.16f), FxProp.Y, 3);
        return FxStarters.color(l, 0xFFBFEFFF);
    }

    /** Déformation : onde de choc qui balaie l'image sur 5 blocs en 16 ticks au plus. */
    private static FxLayer screenShock(int n) {
        int end = Math.min(n, 16);
        FxLayer l = FxStarters.at(FxStarters.base(FxLayerType.DISTORT, n), n, 0, end);
        l = FxStarters.set(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 5), FxProp.WIDTH, 1.4f), FxProp.INTENSITY,
                0.7f);
        return FxStarters.ramp(FxStarters.ramp(l, FxProp.PROGRESS, 0, end, 0, 1), FxProp.OPACITY, 0, end, 1, 0);
    }

    /** Déformation : air qui tremble au-dessus du point, toute la durée. */
    private static FxLayer heatHaze(int n) {
        FxLayer l = FxStarters.base(FxLayerType.DISTORT, n);
        l = FxEdit.params(l, FxPresets.choice(l.params, "mode", "heat"));
        l = FxStarters.set(FxStarters.set(FxStarters.set(l, FxProp.SIZE, 1.6f), FxProp.Y, 1.3f), FxProp.INTENSITY,
                0.6f);
        return FxEdit.track(l, FxProp.OPACITY, fade(n, 1));
    }

    private static FxLayer softGlow(int n) {
        FxLayer l = FxStarters.set(FxStarters.set(FxStarters.base(FxLayerType.LIGHT, n), FxProp.SIZE, 2.4f),
                FxProp.Y, 0.6f);
        return FxEdit.track(FxStarters.color(l, 0xFFFFD890), FxProp.OPACITY, fade(n, 0.6f));
    }
}
