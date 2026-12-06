package com.arcadia.dungeon.core.fx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Effets livrés pour les attaques prêtes du compositeur (lot FX4) : secousse au sol, souffle en cône, trait d'énergie
 * et estoc en ligne. Écrits en JSON dans {@code assets/arcadia_dungeon/arcadia_fx/} (connus de tout serveur, comme
 * les annonces {@link FxAnnounces#SHIPPED}) ; le test {@code FxReadyEffectsTest} vérifie que les fichiers livrés sont
 * bien ceux d'ici. Trait et estoc suivent la portée du coup lié (calques liés à {@code range}). Fonctions pures.
 */
public final class FxReadyEffects {

    public static final List<String> NAMES = List.of("ready_quake", "ready_breath", "ready_bolt", "ready_thrust");

    private FxReadyEffects() {}

    /** Effet livré {@code name}, {@code null} s'il n'est pas d'ici. */
    public static FxEffect of(String name) {
        return switch (name) {
            case "ready_quake" -> quake();
            case "ready_breath" -> breath();
            case "ready_bolt" -> bolt();
            case "ready_thrust" -> thrust();
            default -> null;
        };
    }

    private static FxLayer base(FxLayerType type, int n) {
        return FxStarters.base(type, n);
    }

    private static FxLayer fit(FxLayer l, String fit) {
        return FxEdit.extras(l, fit, l.zone, l.spawn);
    }

    private static FxEffect effect(int n, List<FxLayer> layers) {
        return new FxEffect("", n, false, n, 0, false, List.of(), layers);
    }

    /** Secousse au sol : double onde, choc, fissures, éclats et poussière, lueur ambre, secousse et éclair. */
    private static FxEffect quake() {
        int n = 34;
        FxLayer wave = FxStarters.ramp(FxStarters.at(base(FxLayerType.WAVE, n), n, 0, 14), FxProp.SIZE, 0, 14, 0.3f,
                4.2f);
        wave = FxStarters.ramp(FxStarters.color(wave, 0xFFFFD9A0), FxProp.OPACITY, 0, 14, 1, 0);
        FxLayer wave2 = FxStarters.ramp(FxStarters.at(base(FxLayerType.WAVE, n), n, 4, 20), FxProp.SIZE, 0, 16, 0.2f,
                3.2f);
        wave2 = FxStarters.ramp(FxStarters.color(wave2, 0xFFFF9A48), FxProp.OPACITY, 0, 16, 0.8f, 0);
        FxLayer shock = FxEdit.image(base(FxLayerType.IMAGE, n), FxStarters.sprite("shock", true));
        shock = FxStarters.at(FxStarters.color(FxStarters.ramp(FxStarters.set(shock, FxProp.Y, 0.6f), FxProp.SIZE, 0,
                8, 0.5f, 3.6f), 0xFFFFF2D8), n, 0, 8);
        shock = FxStarters.ramp(shock, FxProp.OPACITY, 0, 8, 1, 0);
        FxLayer cracks = FxEdit.image(FxEdit.plane(base(FxLayerType.IMAGE, n), FxLayer.Plane.GROUND),
                FxStarters.sprite("cracks", true));
        cracks = FxStarters.color(FxStarters.set(FxStarters.set(cracks, FxProp.SIZE, 3.2f), FxProp.Y, 0.03f),
                0xFFFF8A3A);
        cracks = FxEdit.track(cracks, FxProp.OPACITY, FxStarters.fade(n, 0.9f));
        FxLayer debris = FxStarters.at(FxStarters.particles(n, 0, 24, 0.3f, 0.05f, FxEmitter.DEFAULT
                .with("shape", "disc").with("pitch", 62).with("spread", 30).with("outward", 0.8f).with("burst", 40)
                .with("spin", 15).with("spin_var", 1).with("size_var", 0.6f), FxStarters.sprite("shard", false)), n, 0,
                3);
        debris = FxStarters.color(FxStarters.set(FxStarters.set(FxStarters.set(debris, FxProp.SIZE, 0.55f),
                FxProp.WIDTH, 0.18f), FxProp.Y, 0.2f), 0xFFC8A880);
        FxLayer dust = FxStarters.at(FxStarters.particles(n, 0, 30, 0.14f, -0.002f, FxEmitter.DEFAULT
                .with("shape", "circle").with("pitch", 8).with("spread", 20).with("outward", 1).with("burst", 24)
                .with("drag", 0.1f).with("size_end", 3).with("fade_in", 0.1f), FxStarters.sprite("smoke", false)), n,
                0, 2);
        dust = FxStarters.color(FxStarters.set(FxStarters.set(FxStarters.set(dust, FxProp.SIZE, 0.9f), FxProp.WIDTH,
                0.7f), FxProp.Y, 0.2f), 0xCC8A7B68);
        FxLayer glow = FxStarters.ramp(FxStarters.color(FxStarters.set(base(FxLayerType.LIGHT, n), FxProp.SIZE, 3.4f),
                0xFFFFA040), FxProp.OPACITY, 0, 18, 0.9f, 0);
        FxLayer flash = FxStarters.at(FxStarters.set(base(FxLayerType.FLASH, n), FxProp.INTENSITY, 0.25f), n, 0, 1);
        FxLayer shake = FxStarters.at(FxStarters.set(base(FxLayerType.SHAKE, n), FxProp.INTENSITY, 0.9f), n, 0, 7);
        return effect(n, new ArrayList<>(List.of(cracks, wave, wave2, dust, debris, shock, glow, flash, shake)));
    }

    /** Souffle : flammes jetées vers l'avant en cône (60° environ, 6 blocs), braises, fumée, lueur qui avance. */
    private static FxEffect breath() {
        int n = 30;
        int blow = 18;
        FxLayer flames = FxStarters.at(FxStarters.particles(n, 9, 18, 0.34f, -0.004f, FxEmitter.DEFAULT
                .with("shape", "point").with("pitch", -4).with("spread", 24).with("speed_var", 0.4f)
                .with("drag", 0.02f).with("size_end", 3.2f).with("fade_in", 0.05f).with("fade_out", 0.5f)
                .with("spin", 6).with("spin_var", 1).with("color_end", "#FFC0281A"),
                FxStarters.sprite("flare", true)), n, 0, blow);
        flames = FxStarters.color(FxStarters.set(FxStarters.set(FxStarters.set(flames, FxProp.SIZE, 0.45f),
                FxProp.WIDTH, 0.25f), FxProp.Y, 1.3f), 0xFFFFC24A);
        FxLayer core = FxStarters.at(FxStarters.particles(n, 6, 12, 0.42f, 0, FxEmitter.DEFAULT
                .with("shape", "point").with("pitch", -4).with("spread", 10).with("size_end", 2.2f)
                .with("fade_out", 0.6f).with("color_end", "#FFFF8A2A"), FxStarters.sprite("dot", true)), n, 0, blow);
        core = FxStarters.color(FxStarters.set(FxStarters.set(FxStarters.set(core, FxProp.SIZE, 0.35f),
                FxProp.WIDTH, 0.15f), FxProp.Y, 1.3f), 0xFFFFF0C0);
        FxLayer embers = FxStarters.at(FxStarters.particles(n, 2, 22, 0.4f, 0.01f, FxEmitter.DEFAULT
                .with("shape", "point").with("pitch", 2).with("spread", 28).with("speed_var", 0.8f)
                .with("facing", "velocity").with("stretch", 3), FxStarters.sprite("dot", true)), n, 0, blow);
        embers = FxStarters.color(FxStarters.set(FxStarters.set(embers, FxProp.WIDTH, 0.06f), FxProp.Y, 1.3f),
                0xFFFFE07A);
        FxLayer smoke = FxStarters.at(FxStarters.particles(n, 1, 30, 0.2f, -0.006f, FxEmitter.DEFAULT
                .with("shape", "point").with("pitch", 6).with("spread", 26).with("size_end", 3).with("fade_in", 0.3f)
                .with("spin", 2).with("spin_var", 1), FxStarters.sprite("smoke", false)), n, 4, blow + 4);
        smoke = FxStarters.set(FxStarters.color(FxStarters.set(FxStarters.set(FxStarters.set(smoke, FxProp.SIZE, 0.5f),
                FxProp.WIDTH, 0.6f), FxProp.Y, 1.4f), 0x99302A28), FxProp.OPACITY, 0.5f);
        FxLayer glow = FxStarters.color(FxStarters.set(FxStarters.set(base(FxLayerType.LIGHT, n), FxProp.SIZE, 3.2f),
                FxProp.Y, 1), 0xFFFF8A2A);
        glow = FxStarters.ramp(glow, FxProp.Z, 0, blow, 1, 4);
        glow = FxEdit.track(glow, FxProp.OPACITY, FxStarters.fade(n, 0.8f));
        return effect(n, new ArrayList<>(List.of(smoke, flames, core, embers, glow)));
    }

    /** Trait d'énergie : orbe ambrée, cœur blanc, traînée et étincelles sur la portée du coup (10 ticks de vol). */
    private static FxEffect bolt() {
        int n = 14;
        int fly = 10;
        FxPath line = FxPath.preset("line").with("target", "false");
        FxLayer orb = FxEdit.path(FxStarters.at(FxEdit.image(base(FxLayerType.IMAGE, n), FxStarters.sprite("flare",
                true)), n, 0, fly), line);
        orb = fit(FxStarters.color(FxStarters.set(orb, FxProp.SIZE, 1.3f), 0xFFFFC86A), "range");
        FxLayer heart = FxEdit.path(FxStarters.at(FxEdit.image(base(FxLayerType.IMAGE, n), FxStarters.sprite("dot",
                true)), n, 0, fly), line);
        heart = fit(FxStarters.color(FxStarters.set(heart, FxProp.SIZE, 0.55f), 0xFFFFFFFF), "range");
        FxLayer tail = FxEdit.path(FxStarters.at(base(FxLayerType.TRAIL, n), n, 0, fly + 3), line);
        tail = FxEdit.trail(tail, FxTrail.DEFAULT.with("length", 7).with("width_end", 0)
                .with("color_end", "#00FF6A2A"));
        tail = fit(FxStarters.color(FxStarters.set(tail, FxProp.WIDTH, 0.6f), 0xFFFFB050), "range");
        FxLayer sparks = FxEdit.path(FxStarters.at(FxStarters.particles(n, 4, 9, 0.04f, 0.01f, FxEmitter.DEFAULT
                .with("shape", "sphere").with("spread", 180).with("size_end", 0.2f), FxStarters.sprite("dot", true)), n,
                0, fly), line);
        sparks = fit(FxStarters.color(FxStarters.set(FxStarters.set(sparks, FxProp.SIZE, 0.14f), FxProp.WIDTH, 0.08f),
                0xFFFFE0A0), "range");
        return effect(n, new ArrayList<>(List.of(tail, orb, heart, sparks)));
    }

    /** Estoc : lance de lumière qui file sur la portée du coup, liseré bleu, éclats et poussière au départ. */
    private static FxEffect thrust() {
        int n = 18;
        int dash = 6;
        FxPath line = new FxPath(new float[] {0, 1.1f, 0, 0, 1.1f, 6}, false, false, true, true, 1);
        FxLayer lance = FxEdit.path(FxStarters.at(base(FxLayerType.TRAIL, n), n, 0, dash + 6), line);
        lance = FxEdit.trail(lance, FxTrail.DEFAULT.with("length", 9).with("width_end", 0.1f)
                .with("color_end", "#008FC8FF"));
        lance = fit(FxStarters.color(FxStarters.set(lance, FxProp.WIDTH, 1.1f), 0xFFFFFFFF), "range");
        lance = FxEdit.track(lance, FxProp.OPACITY, new FxTrack(new float[] {0, dash, dash + 6},
                new float[] {1, 1, 0}, new FxEase[] {FxEase.LINEAR, FxEase.IN, FxEase.LINEAR}));
        FxLayer edge = FxEdit.path(FxStarters.at(base(FxLayerType.TRAIL, n), n, 0, dash + 4), line);
        edge = FxEdit.trail(edge, FxTrail.DEFAULT.with("length", 6).with("width_end", 0));
        edge = fit(FxStarters.color(FxStarters.set(edge, FxProp.WIDTH, 0.3f), 0xFF8FD0FF), "range");
        FxLayer tip = FxEdit.path(FxStarters.at(FxEdit.image(base(FxLayerType.IMAGE, n), FxStarters.sprite("flare",
                true)), n, 0, dash), line);
        tip = fit(FxStarters.color(FxStarters.set(tip, FxProp.SIZE, 0.9f), 0xFFE8F6FF), "range");
        FxLayer sparks = FxEdit.path(FxStarters.at(FxStarters.particles(n, 6, 10, 0.12f, 0.03f, FxEmitter.DEFAULT
                .with("shape", "point").with("spread", 80).with("facing", "velocity").with("stretch", 3),
                FxStarters.sprite("dot", true)), n, 0, dash), line);
        sparks = fit(FxStarters.color(FxStarters.set(sparks, FxProp.WIDTH, 0.06f), 0xFFD8ECFF), "range");
        FxLayer dust = FxStarters.at(FxStarters.particles(n, 0, 20, 0.1f, -0.002f, FxEmitter.DEFAULT
                .with("shape", "circle").with("pitch", 8).with("spread", 25).with("outward", 1).with("burst", 14)
                .with("drag", 0.1f).with("size_end", 2.5f), FxStarters.sprite("smoke", false)), n, 0, 2);
        dust = FxStarters.color(FxStarters.set(FxStarters.set(FxStarters.set(dust, FxProp.SIZE, 0.7f), FxProp.WIDTH,
                0.5f), FxProp.Y, 0.15f), 0xB08A7B68);
        return effect(n, new ArrayList<>(Arrays.asList(dust, lance, edge, tip, sparks)));
    }
}
