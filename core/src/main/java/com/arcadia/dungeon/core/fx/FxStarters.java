package com.arcadia.dungeon.core.fx;

import java.util.ArrayList;
import java.util.List;

/**
 * Modèles de départ sans cercle magique (lot FX2) : feu, glace, foudre, soin, impact, projectile, coup d'épée,
 * fumée. Chacun montre les calques libres (émetteurs, images, trajectoires, traînées, formes 3D) et tient dans les
 * budgets. Fonctions pures.
 */
public final class FxStarters {

    /** Noms, dans l'ordre du menu « Nouvel effet ». */
    public static final List<String> NAMES = List.of("fire", "ice", "lightning", "heal", "impact", "projectile",
            "slash", "smoke");

    private FxStarters() {
    }

    /** Effet de départ ({@code null} si le nom n'est pas d'ici) ; {@code sound} : son permis, ou vide. */
    public static FxEffect of(String name, String sound) {
        return switch (name) {
            case "fire" -> fire();
            case "ice" -> ice(sound);
            case "lightning" -> lightning(sound);
            case "heal" -> heal();
            case "impact" -> impact(sound);
            case "projectile" -> projectile();
            case "slash" -> slash(sound);
            case "smoke" -> smoke();
            default -> null;
        };
    }

    // ---------------------------------------------------------------- outils

    static FxLayer base(FxLayerType type, int n) {
        return FxPresets.layer(type, n, "");
    }

    /** Particules : débit, vie, vitesse, gravité, sur un émetteur et une image donnés. */
    static FxLayer particles(int n, int rate, int life, float speed, float gravity, FxEmitter e, FxImage img) {
        FxLayer l = base(FxLayerType.PARTICLES, n);
        FxParams p = l.params;
        p = FxPresets.param(p, FxLayerType.PARTICLES, "rate", rate);
        p = FxPresets.param(p, FxLayerType.PARTICLES, "life", life);
        p = FxPresets.param(p, FxLayerType.PARTICLES, "speed", speed);
        p = FxPresets.param(p, FxLayerType.PARTICLES, "gravity", gravity);
        return FxEdit.image(FxEdit.emitter(FxEdit.params(l, p), e), img);
    }

    static FxImage sprite(String name, boolean additive) {
        return FxImage.DEFAULT.with("sprite", name).with("blend", additive ? "additive" : "normal");
    }

    static FxLayer set(FxLayer l, FxProp prop, float v) {
        return FxEdit.track(l, prop, FxTrack.constant(v));
    }

    static FxLayer ramp(FxLayer l, FxProp prop, float t0, float t1, float v0, float v1) {
        return FxEdit.track(l, prop, FxPresets.ramp(t0, t1, v0, v1));
    }

    static FxLayer color(FxLayer l, int argb) {
        return FxEdit.color(l, FxColorTrack.constant(argb));
    }

    static FxLayer color(FxLayer l, float t1, int from, int to) {
        return FxEdit.color(l, new FxColorTrack(new float[] {0, t1}, new int[] {from, to},
                new FxEase[] {FxEase.OUT, FxEase.LINEAR}));
    }

    static FxLayer at(FxLayer l, int n, int start, int end) {
        return FxEdit.timing(l, n, start, end, 1, 0);
    }

    private static FxLayer sound(List<FxLayer> layers, int n, String sound, int start) {
        return FxEffectLimits.sound(sound) ? at(FxPresets.layer(FxLayerType.SOUND, n, sound), n, start, start + 1)
                : null;
    }

    private static FxEffect effect(int n, boolean loop, List<FxLayer> layers) {
        layers.removeIf(l -> l == null);
        return new FxEffect("", n, loop, loop ? 200 : n, 0, false, List.of(), layers);
    }

    // ---------------------------------------------------------------- modèles

    /** Feu : flammes qui montent et rougissent, braises, fumée sombre, lueur orange. */
    private static FxEffect fire() {
        int n = 40;
        FxLayer flames = particles(n, 10, 22, 0.08f, -0.01f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 12).with("size_end", 0.25f).with("fade_in", 0.1f).with("fade_out", 0.6f)
                .with("spin", 4).with("spin_var", 1).with("color_end", "#FFC0281A"), sprite("flare", true));
        flames = color(set(set(flames, FxProp.SIZE, 0.7f), FxProp.WIDTH, 0.9f), 0xFFFFC24A);
        FxLayer embers = particles(n, 2, 30, 0.1f, -0.004f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 25).with("speed_var", 0.8f).with("size_end", 0.3f), sprite("dot", true));
        embers = color(set(set(embers, FxProp.SIZE, 0.5f), FxProp.WIDTH, 0.08f), 0xFFFFE07A);
        FxLayer smoke = particles(n, 2, 34, 0.05f, -0.004f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 10).with("size_end", 2.6f).with("fade_in", 0.3f).with("spin", 2).with("spin_var", 1),
                sprite("smoke", false));
        smoke = color(set(set(set(smoke, FxProp.SIZE, 0.3f), FxProp.WIDTH, 0.5f), FxProp.Y, 1.1f), 0x99302A28);
        smoke = set(smoke, FxProp.OPACITY, 0.55f);
        FxLayer glow = color(set(set(base(FxLayerType.LIGHT, n), FxProp.SIZE, 2.6f), FxProp.Y, 0.5f), 0xFFFF8A2A);
        return effect(n, true, new ArrayList<>(List.of(smoke, flames, embers, glow)));
    }

    /** Glace : couronne de cristaux qui jaillissent, éclats qui retombent, onde givrée. */
    private static FxEffect ice(String sound) {
        int n = 40;
        FxLayer crystals = base(FxLayerType.SHAPE, n);
        crystals = FxEdit.shape(crystals, FxShape.DEFAULT.with("form", "crystal").with("sides", 6)
                .with("grow", 0.25f).with("array", "circle").with("count", 7).with("spacing", 1.3f)
                .with("stagger", 0.4f).with("tilt_x", 18));
        crystals = set(set(set(crystals, FxProp.Y, 0.6f), FxProp.SIZE, 0.32f), FxProp.HEIGHT, 1.3f);
        crystals = FxEdit.track(color(crystals, 0xFFAEE8FF), FxProp.OPACITY, fade(n, 0.85f));
        crystals = set(crystals, FxProp.ROTATION, 0);
        FxLayer core = base(FxLayerType.SHAPE, n);
        core = FxEdit.shape(core, FxShape.DEFAULT.with("form", "crystal").with("sides", 5).with("grow", 0.3f)
                .with("spin_y", 2));
        core = set(set(set(core, FxProp.Y, 1.1f), FxProp.SIZE, 0.5f), FxProp.HEIGHT, 2.2f);
        core = FxEdit.track(color(core, 0xFFE4F8FF), FxProp.OPACITY, fade(n, 0.9f));
        FxLayer shards = at(particles(n, 0, 24, 0.22f, 0.03f, FxEmitter.DEFAULT.with("shape", "sphere")
                .with("spread", 60).with("burst", 40).with("spin", 12).with("spin_var", 1).with("size_end", 0.6f),
                sprite("shard", true)), n, 0, 2);
        shards = color(set(set(set(shards, FxProp.SIZE, 0.4f), FxProp.WIDTH, 0.18f), FxProp.Y, 0.8f), 0xFFCFF4FF);
        FxLayer wave = ramp(at(base(FxLayerType.WAVE, n), n, 0, 18), FxProp.SIZE, 0, 18, 0.4f, 3.5f);
        wave = ramp(color(wave, 0xFF8ED8FF), FxProp.OPACITY, 0, 18, 0.9f, 0);
        FxLayer frost = FxEdit.plane(base(FxLayerType.IMAGE, n), FxLayer.Plane.GROUND);
        frost = FxEdit.image(frost, sprite("cracks", true));
        frost = FxEdit.track(color(set(set(frost, FxProp.SIZE, 2.4f), FxProp.Y, 0.03f), 0xFF9FE0FF), FxProp.OPACITY,
                fade(n, 0.7f));
        FxLayer glow = color(set(set(base(FxLayerType.LIGHT, n), FxProp.SIZE, 2.4f), FxProp.Y, 0.6f), 0xFF7FCFFF);
        return effect(n, false, new ArrayList<>(java.util.Arrays.asList(frost, wave, crystals, core, shards, glow,
                sound(null, n, sound, 0))));
    }

    /** Foudre : trois éclairs qui frappent, fissure au sol, étincelles, éclair d'écran et secousse. */
    private static FxEffect lightning(String sound) {
        int n = 30;
        FxLayer bolt = FxEdit.timing(set(set(base(FxLayerType.LIGHTNING, n), FxProp.HEIGHT, 9), FxProp.WIDTH, 0.14f),
                n, 0, 4, 3, 5);
        bolt = color(bolt, 0xFFDDE8FF);
        FxLayer thin = FxEdit.timing(set(set(set(base(FxLayerType.LIGHTNING, n), FxProp.HEIGHT, 7), FxProp.WIDTH,
                0.06f), FxProp.X, 0.6f), n, 2, 5, 3, 5);
        thin = color(thin, 0xFFB09CFF);
        FxLayer scorch = FxEdit.image(FxEdit.plane(base(FxLayerType.IMAGE, n), FxLayer.Plane.GROUND),
                sprite("cracks", true));
        scorch = color(set(set(scorch, FxProp.SIZE, 2.2f), FxProp.Y, 0.03f), 0xFFA8B8FF);
        scorch = FxEdit.track(scorch, FxProp.OPACITY, fade(n, 0.9f));
        FxLayer rays = FxEdit.image(base(FxLayerType.IMAGE, n), sprite("rays", true));
        rays = at(color(ramp(set(rays, FxProp.Y, 0.6f), FxProp.SIZE, 0, 8, 0.6f, 2.6f), 0xFFE6ECFF), n, 0, 8);
        rays = ramp(rays, FxProp.OPACITY, 0, 8, 1, 0);
        FxLayer sparks = particles(n, 0, 14, 0.3f, 0.04f, FxEmitter.DEFAULT.with("shape", "point").with("spread", 70)
                .with("burst", 30).with("facing", "velocity").with("stretch", 4).with("drag", 0.08f),
                sprite("dot", true));
        sparks = FxEdit.timing(color(set(set(sparks, FxProp.WIDTH, 0.07f), FxProp.Y, 0.1f), 0xFFE0E8FF), n, 0, 2,
                3, 5);
        FxLayer flash = at(set(base(FxLayerType.FLASH, n), FxProp.INTENSITY, 0.5f), n, 0, 1);
        FxLayer shake = at(set(base(FxLayerType.SHAKE, n), FxProp.INTENSITY, 0.6f), n, 0, 6);
        FxLayer glow = ramp(color(set(base(FxLayerType.LIGHT, n), FxProp.SIZE, 3), 0xFF8FA0FF), FxProp.OPACITY, 0,
                20, 0.9f, 0);
        return effect(n, false, new ArrayList<>(java.util.Arrays.asList(scorch, bolt, thin, rays, sparks, flash,
                shake, glow, sound(null, n, sound, 0))));
    }

    /** Soin : rubans verts qui montent en hélice, étoiles qui s'élèvent, croix de lumière, lueur douce. */
    private static FxEffect heal() {
        int n = 50;
        FxLayer ribbon = FxEdit.path(base(FxLayerType.TRAIL, n), FxPath.preset("helix"));
        ribbon = FxEdit.trail(ribbon, FxTrail.DEFAULT.with("length", 12).with("width_end", 0)
                .with("color_end", "#00FFF6A0"));
        ribbon = color(set(ribbon, FxProp.WIDTH, 0.22f), 0xFF7CFF9A);
        ribbon = FxEdit.track(ribbon, FxProp.OPACITY, fade(n, 1));
        FxLayer ribbon2 = FxEdit.timing(ribbon, n, 8, n, 1, 0);
        ribbon2 = set(ribbon2, FxProp.ROTATION, 180);
        FxLayer motes = particles(n, 3, 30, 0.04f, -0.006f, FxEmitter.DEFAULT.with("shape", "circle")
                .with("spread", 6).with("size_end", 0.2f).with("spin", 3).with("color_end", "#FFFFF3A0"),
                sprite("star", true));
        motes = color(set(set(motes, FxProp.SIZE, 0.9f), FxProp.WIDTH, 0.2f), 0xFF8CFFA8);
        FxLayer cross = FxEdit.image(base(FxLayerType.IMAGE, n), sprite("star", true));
        cross = color(ramp(set(cross, FxProp.Y, 2.4f), FxProp.SIZE, 0, 12, 0, 0.9f), 0xFFC8FFD0);
        cross = FxEdit.track(ramp(cross, FxProp.ROTATION, 0, n, 0, 90), FxProp.OPACITY, fade(n, 0.9f));
        FxLayer glow = color(set(set(base(FxLayerType.LIGHT, n), FxProp.SIZE, 2.4f), FxProp.Y, 1), 0xFF66FF88);
        glow = FxEdit.track(glow, FxProp.OPACITY, fade(n, 0.6f));
        return effect(n, false, new ArrayList<>(List.of(ribbon, ribbon2, motes, cross, glow)));
    }

    /** Impact : onde au sol, choc qui gonfle, fissures, éclats projetés, poussière, secousse. */
    private static FxEffect impact(String sound) {
        int n = 30;
        FxLayer wave = ramp(at(base(FxLayerType.WAVE, n), n, 0, 14), FxProp.SIZE, 0, 14, 0.3f, 4.5f);
        wave = ramp(color(wave, 0xFFFFE0A8), FxProp.OPACITY, 0, 14, 1, 0);
        FxLayer shock = FxEdit.image(base(FxLayerType.IMAGE, n), sprite("shock", true));
        shock = at(color(ramp(set(shock, FxProp.Y, 0.7f), FxProp.SIZE, 0, 8, 0.4f, 3.2f), 0xFFFFF2D8), n, 0, 8);
        shock = ramp(shock, FxProp.OPACITY, 0, 8, 1, 0);
        FxLayer cracks = FxEdit.image(FxEdit.plane(base(FxLayerType.IMAGE, n), FxLayer.Plane.GROUND),
                sprite("cracks", false));
        cracks = FxEdit.image(cracks, sprite("cracks", true));
        cracks = color(set(set(cracks, FxProp.SIZE, 2.6f), FxProp.Y, 0.03f), 0xFFFF9A48);
        cracks = FxEdit.track(cracks, FxProp.OPACITY, fade(n, 0.85f));
        FxLayer debris = at(particles(n, 0, 22, 0.28f, 0.05f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("pitch", 60).with("spread", 35).with("outward", 0.8f).with("burst", 36).with("spin", 15)
                .with("spin_var", 1).with("size_var", 0.6f), sprite("shard", false)), n, 0, 3);
        debris = FxEdit.params(debris, FxPresets.param(debris.params, FxLayerType.PARTICLES, "rate", 6));
        debris = color(set(set(set(debris, FxProp.SIZE, 0.5f), FxProp.WIDTH, 0.16f), FxProp.Y, 0.2f), 0xFFC8A880);
        FxLayer dust = at(particles(n, 0, 26, 0.12f, -0.002f, FxEmitter.DEFAULT.with("shape", "circle")
                .with("pitch", 10).with("spread", 20).with("outward", 1).with("burst", 20).with("drag", 0.1f)
                .with("size_end", 3).with("fade_in", 0.1f), sprite("smoke", false)), n, 0, 2);
        dust = color(set(set(set(dust, FxProp.SIZE, 0.8f), FxProp.WIDTH, 0.6f), FxProp.Y, 0.2f), 0xCC8A7B68);
        FxLayer flash = at(set(base(FxLayerType.FLASH, n), FxProp.INTENSITY, 0.25f), n, 0, 1);
        FxLayer shake = at(set(base(FxLayerType.SHAKE, n), FxProp.INTENSITY, 0.8f), n, 0, 6);
        return effect(n, false, new ArrayList<>(java.util.Arrays.asList(cracks, wave, dust, debris, shock, flash,
                shake, sound(null, n, sound, 0))));
    }

    /** Projectile : boule d'énergie qui file vers la cible avec sa traînée et ses étincelles, éclat à l'arrivée. */
    private static FxEffect projectile() {
        int n = 30;
        int fly = 18;
        // Vise la cible quand le jeu en fournit une (6 blocs devant sinon) ; l'impact se pose au bout de la courbe.
        FxPath line = FxPath.preset("line");
        FxPath end = new FxPath(new float[] {0, 1, 6, 0, 1, 6}, false, false, false, true, 1);
        FxLayer orb = FxEdit.path(at(FxEdit.image(base(FxLayerType.IMAGE, n), sprite("flare", true)), n, 0, fly),
                line);
        orb = color(set(orb, FxProp.SIZE, 1.4f), 0xFF9FD8FF);
        FxLayer heart = FxEdit.path(at(FxEdit.image(base(FxLayerType.IMAGE, n), sprite("dot", true)), n, 0, fly),
                line);
        heart = color(set(heart, FxProp.SIZE, 0.6f), 0xFFFFFFFF);
        FxLayer tail = FxEdit.path(at(base(FxLayerType.TRAIL, n), n, 0, fly), line);
        tail = FxEdit.trail(tail, FxTrail.DEFAULT.with("length", 8).with("width_end", 0));
        tail = color(set(tail, FxProp.WIDTH, 0.8f), 0xFF6FB8FF);
        FxLayer sparks = FxEdit.path(at(particles(n, 4, 10, 0.03f, 0.005f, FxEmitter.DEFAULT.with("shape", "sphere")
                .with("spread", 180).with("size_end", 0.2f), sprite("dot", true)), n, 0, fly), line);
        sparks = color(set(set(sparks, FxProp.SIZE, 0.15f), FxProp.WIDTH, 0.08f), 0xFFBFE6FF);
        FxLayer hit = FxEdit.image(base(FxLayerType.IMAGE, n), sprite("shock", true));
        hit = at(ramp(color(hit, 0xFFCFEAFF), FxProp.SIZE, 0, 8, 0.4f, 2.6f), n, fly, fly + 8);
        hit = FxEdit.path(ramp(hit, FxProp.OPACITY, 0, 8, 1, 0), end);
        FxLayer burst = at(particles(n, 0, 14, 0.2f, 0.02f, FxEmitter.DEFAULT.with("shape", "point")
                .with("spread", 180).with("burst", 24).with("facing", "velocity").with("stretch", 3)
                .with("drag", 0.1f), sprite("dot", true)), n, fly, fly + 2);
        burst = FxEdit.path(color(set(burst, FxProp.WIDTH, 0.08f), 0xFFBFE6FF), end);
        return effect(n, false, new ArrayList<>(List.of(tail, orb, heart, sparks, hit, burst)));
    }

    /** Coup d'épée : large ruban en arc devant le lanceur, lame de lumière qui le suit, étincelles. */
    private static FxEffect slash(String sound) {
        int n = 20;
        int cut = 7;
        FxPath arc = new FxPath(new float[] {-2.2f, 1.6f, 0.6f, -1.2f, 1.3f, 2, 0, 1.1f, 2.5f, 1.2f, 0.9f, 2,
                2.2f, 0.7f, 0.6f}, true, false, true, false, 1);
        FxLayer swing = FxEdit.path(at(base(FxLayerType.TRAIL, n), n, 0, cut + 6), arc);
        swing = FxEdit.trail(swing, FxTrail.DEFAULT.with("length", 10).with("width_end", 0.1f)
                .with("color_end", "#008FC8FF"));
        swing = color(set(swing, FxProp.WIDTH, 1.3f), 0xFFFFFFFF);
        swing = FxEdit.track(swing, FxProp.OPACITY, new FxTrack(new float[] {0, cut, cut + 6}, new float[] {1, 1, 0},
                new FxEase[] {FxEase.LINEAR, FxEase.IN, FxEase.LINEAR}));
        FxLayer edge = FxEdit.path(at(base(FxLayerType.TRAIL, n), n, 0, cut + 4), arc);
        edge = FxEdit.trail(edge, FxTrail.DEFAULT.with("length", 6).with("width_end", 0));
        edge = color(set(set(edge, FxProp.WIDTH, 0.25f), FxProp.Y, 0.08f), 0xFFE8F4FF);
        FxLayer streak = FxEdit.path(at(FxEdit.image(base(FxLayerType.IMAGE, n), sprite("flare", true)), n, 0, cut),
                arc);
        streak = color(set(streak, FxProp.SIZE, 0.6f), 0xFFFFFFFF);
        FxLayer sparks = FxEdit.path(at(particles(n, 5, 10, 0.12f, 0.03f, FxEmitter.DEFAULT.with("shape", "point")
                .with("spread", 90).with("facing", "velocity").with("stretch", 3), sprite("dot", true)), n, 0, cut),
                arc);
        sparks = color(set(sparks, FxProp.WIDTH, 0.06f), 0xFFD8ECFF);
        return effect(n, false, new ArrayList<>(java.util.Arrays.asList(swing, edge, streak, sparks,
                sound(null, n, sound, 0))));
    }

    /** Fumée : volutes grises qui gonflent, tournent et montent, voile au sol. */
    private static FxEffect smoke() {
        int n = 40;
        FxLayer puffs = particles(n, 3, 40, 0.035f, -0.003f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 25).with("size_end", 3.2f).with("size_var", 0.5f).with("fade_in", 0.25f)
                .with("fade_out", 0.6f).with("spin", 2.5f).with("spin_var", 1).with("drag", 0.02f)
                .with("color_end", "#00504C4A"), sprite("smoke", false));
        puffs = color(set(set(puffs, FxProp.SIZE, 0.9f), FxProp.WIDTH, 0.7f), 0xCC8C8884);
        FxLayer dark = particles(n, 1, 46, 0.025f, -0.002f, FxEmitter.DEFAULT.with("shape", "disc")
                .with("spread", 15).with("size_end", 2.4f).with("fade_in", 0.3f).with("spin", -2).with("spin_var", 1),
                sprite("smoke", false));
        dark = color(set(set(set(dark, FxProp.SIZE, 0.6f), FxProp.WIDTH, 0.9f), FxProp.Y, 0.3f), 0xB0403C3A);
        FxLayer veil = particles(n, 1, 50, 0.02f, 0, FxEmitter.DEFAULT.with("shape", "disc").with("pitch", 0)
                .with("spread", 180).with("size_end", 2).with("facing", "ground").with("fade_in", 0.3f),
                sprite("smoke", false));
        veil = color(set(set(set(veil, FxProp.SIZE, 1.4f), FxProp.WIDTH, 1.2f), FxProp.Y, 0.05f), 0x80A09A94);
        return effect(n, true, new ArrayList<>(List.of(veil, dark, puffs)));
    }

    /** Apparition en 4 ticks, tenue, disparition sur le dernier tiers. */
    static FxTrack fade(int n, float peak) {
        int out = Math.max(5, n - n / 3);
        return new FxTrack(new float[] {0, 4, out, n}, new float[] {0, peak, peak, 0},
                new FxEase[] {FxEase.OUT, FxEase.LINEAR, FxEase.IN, FxEase.LINEAR});
    }
}
