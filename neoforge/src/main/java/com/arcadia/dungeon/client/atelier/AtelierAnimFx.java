package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.client.fx.FxTrails;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.fx.FxBindings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Événements du clip montrés dans la vue du mode Animer. Les effets en données ({@code fx:<id>[@<attache>]},
 * publiés, livrés ou brouillons locaux) sont dessinés par le lecteur de l'aperçu d'effets ({@link FxPreview}),
 * posés sur le mannequin à leur attache ; leur dessin ne dépend que de l'âge (tête de lecture moins tick de
 * l'événement) : juste à l'arrêt et au glissé, repris à chaque boucle, sans rien retenir. Particules et sons sont
 * joués quand la tête de lecture franchit l'événement (lecture ou glissé court en avant). Effets codés et
 * secousses : un repère dans la vue (éclair voilé, cadre qui tremble, étiquette).
 */
public final class AtelierAnimFx {

    /** Durée (ticks) du repère d'un événement sans dessin propre. */
    static final int HINT = 12;
    /** Saut en avant au-delà duquel la tête de lecture ne joue plus les sons (clic loin sur la règle). */
    private static final float STEP = 5;
    static final String[] WEAPON_BONES = {"weapon", "right_item", "right_hand", "hand_right", "right_arm",
            "arm_right", "rightArm"};

    private final AtelierAnimClip ed;
    private final AtelierAnimPose poses;
    /** Bascule de la barre d'outils : événements montrés (vrai au départ, gardé le temps de la session). */
    static boolean on = true;
    private float last = Float.NaN;
    private AnimClip lastClip;
    /** Haut du mannequin (pixels), relevé au dernier dessin. */
    private float top = 32;
    /** Effets en données dessinés à la dernière image (auto-test). */
    static int drawn;
    /** Effet survolé dans la bibliothèque de la ligne de temps, joué en boucle sur le modèle, et tick de départ. */
    private static String hovered;
    private static int hoveredFrom;

    /** Os posés aux instants passés pour les traînées d'os, gardés tant que la tête de lecture ne bouge pas. */
    private static final int CACHE = 96;
    private final float[] cacheAgo = new float[CACHE];
    private final double[] cachePts = new double[CACHE * 3];
    private final boolean[] cacheOk = new boolean[CACHE];
    private final double[] point = new double[3];
    private int cacheN;
    private float cacheAt = Float.NaN;
    private long cacheStamp;
    private String cacheBone = "";
    private final FxTrails.BoneSampler sampler = this::sample;

    AtelierAnimFx(AtelierAnimClip ed, AtelierAnimPose poses) {
        this.ed = ed;
        this.poses = poses;
    }

    /** Événements montrés dans la vue du mode Animer (auto-test, barre d'outils). */
    public static boolean shown() {
        return on;
    }

    public static void show(boolean value) {
        on = value;
    }

    /** Effets en données dessinés à la dernière image de la vue (auto-test). */
    public static int drawnEffects() {
        return drawn;
    }

    /** Aperçu d'un effet survolé dans la bibliothèque ({@code null} : aucun), rejoué depuis le tick {@code from}. */
    static void preview(String event, int from) {
        hovered = event;
        hoveredFrom = from;
    }

    // ---------------------------------------------------------------- tick

    /** Un tick client : sons et particules des événements franchis depuis le tick précédent. */
    void tick() {
        float now = ed.playhead;
        float from = last;
        boolean same = lastClip == ed.clip;
        last = now;
        lastClip = ed.clip;
        if (!on || ed.screen.tab != 2 || !same || Float.isNaN(from) || now == from) {
            return;
        }
        if (now < from) {
            if (!ed.playing && !ed.loop) {
                return;
            }
            // Retour de boucle : la lecture reprend au début de la boucle.
            from = ed.clip.loopFrom - 0.001f;
            if (now < from) {
                return;
            }
        } else if (now - from > STEP && !ed.playing) {
            return;
        }
        for (AnimClip.Event e : ed.clip.events) {
            if (AnimEvents.problem(e.type(), e.id()) != null) {
                continue;
            }
            boolean crossed = e.at() > from && e.at() <= now;
            if (AnimEvents.SOUND.equals(e.type()) && crossed) {
                sound(e.id());
            } else if (AnimEvents.FX.equals(e.type()) && AnimEvents.dataFx(e.id())) {
                particles(e, from, now);
            }
        }
    }

    private static void sound(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        SoundEvent sound = rl == null ? null : BuiltInRegistries.SOUND_EVENT.get(rl);
        if (sound != null) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1, 0.8f));
        }
    }

    /** Ticks entiers d'un effet en données franchis entre {@code from} et {@code now} : particules, éclair, son. */
    private void particles(AnimClip.Event e, float from, float now) {
        FxLibrary.Compiled compiled = compiled(e.id());
        if (compiled == null) {
            return;
        }
        int life = compiled.effect.life();
        int first = Math.max(0, (int) Math.floor(from - e.at()) + 1);
        int end = Math.min(life - 1, (int) Math.floor(now - e.at()));
        if (end < first) {
            return;
        }
        place(anchor(e.id()));
        try {
            for (int age = first; age <= end; age++) {
                FxPreview.tick(compiled, 0, age);
            }
        } finally {
            FxPreview.at(0, 0, 0);
        }
    }

    // ---------------------------------------------------------------- dessin

    /** Passe 3D, après le mannequin posé : chaque effet en données vivant à la tête de lecture. */
    void render(GuiGraphics g, AtelierMesh posed) {
        drawn = 0;
        if (posed != null) {
            float y = 8;
            for (AtelierMesh.Quad q : posed.quads) {
                float[] p = q.p();
                for (int i = 1; i < 12; i += 3) {
                    y = Math.max(y, p[i]);
                }
            }
            top = y;
        }
        boolean particles = true;
        if (hovered != null && ed.drag == 0) {
            FxLibrary.Compiled compiled = compiled(hovered);
            if (compiled != null) {
                g.flush();
                place(anchor(hovered));
                try {
                    float age = (ed.screen.ticks - hoveredFrom) % Math.max(1, compiled.effect.life() + 10);
                    FxPreview.bones(sampler);
                    FxPreview.render(compiled, 0, age, ed.screen.camera.view, ed.screen.camera.proj, 0, false);
                } finally {
                    FxPreview.bones(null);
                    FxPreview.at(0, 0, 0);
                }
            }
        }
        if (!on || ed.clip.events.isEmpty()) {
            return;
        }
        for (AnimClip.Event e : ed.clip.events) {
            if (!AnimEvents.FX.equals(e.type()) || !AnimEvents.dataFx(e.id())) {
                continue;
            }
            FxLibrary.Compiled compiled = compiled(e.id());
            float age = ed.playhead - e.at();
            if (compiled == null || age < 0 || age >= compiled.effect.life()) {
                continue;
            }
            if (drawn == 0) {
                g.flush();
            }
            place(anchor(e.id()));
            try {
                FxPreview.bones(sampler);
                FxPreview.render(compiled, 0, age, ed.screen.camera.view, ed.screen.camera.proj, 0, particles);
            } finally {
                FxPreview.bones(null);
                FxPreview.at(0, 0, 0);
            }
            particles = false;
            drawn++;
        }
    }

    /** Par-dessus la vue : éclair et secousse (de l'aperçu ou des événements), étiquettes des repères. */
    void overlay(GuiGraphics g) {
        if (!on) {
            return;
        }
        AtelierScreen s = ed.screen;
        float flash = 0, shake = FxPreview.shake();
        int flashArgb = FxPreview.flash();
        List<String> labels = new ArrayList<>();
        for (AnimClip.Event e : ed.clip.events) {
            float age = ed.playhead - e.at();
            if (age < 0 || age >= HINT || AnimEvents.problem(e.type(), e.id()) != null
                    || AnimEvents.FX.equals(e.type()) && AnimEvents.dataFx(e.id())) {
                continue;
            }
            float fade = 1 - age / HINT;
            if (AnimEvents.SHAKE.equals(e.type())) {
                shake = Math.max(shake, AnimEvents.shake(e.id()) * fade);
            } else if (AnimEvents.FLASH.equals(e.id())) {
                flash = Math.max(flash, fade);
            }
            labels.add(text(e));
        }
        if ((flashArgb >>> 24) > 2) {
            g.fill(s.vx, s.vy, s.vx + s.vw, s.vy + s.vh, flashArgb);
        }
        if (flash > 0.02f) {
            g.fill(s.vx, s.vy, s.vx + s.vw, s.vy + s.vh, Math.round(flash * 90) << 24 | 0xFFFFFF);
        }
        if (shake > 0.05f) {
            // Secousse : cadre ambré qui tremble autour de la vue.
            int k = 1 + Math.round(Math.min(1, shake) * 3) + (s.ticks & 1);
            g.renderOutline(s.vx + k, s.vy + k, s.vw - 2 * k, s.vh - 2 * k, AtelierTheme.AMBER);
        }
        int y = s.vy + 22;
        for (String label : labels) {
            int w = s.font().width(label) + 20;
            AtelierUi.floating(g, s.vx + 4, y, w, 14);
            AtelierIcons.draw(g, AtelierIcons.PARTICLES, s.vx + 7, y + 2, 10, AtelierTheme.AMBER);
            g.drawString(s.font(), label, s.vx + 20, y + 3, AtelierTheme.TEXT, false);
            y += 16;
        }
    }

    /** Pivot de l'os il y a {@code ago} ticks de clip (blocs, origine au pied) pour les traînées d'os. */
    private boolean sample(String bone, float ago, double[] out) {
        long stamp = ((long) ed.stamp << 20) ^ ed.doc.modelVersion;
        if (cacheAt != ed.playhead || cacheStamp != stamp || !cacheBone.equals(bone)) {
            cacheN = 0;
            cacheAt = ed.playhead;
            cacheStamp = stamp;
            cacheBone = bone;
        }
        for (int i = 0; i < cacheN; i++) {
            if (cacheAgo[i] == ago) {
                System.arraycopy(cachePts, i * 3, out, 0, 3);
                return cacheOk[i];
            }
        }
        boolean ok = poses.bonePointAt(bone, ed.playhead - ago, point);
        for (int c = 0; c < 3; c++) {
            out[c] = point[c] / 16.0;
        }
        if (cacheN < CACHE) {
            cacheAgo[cacheN] = ago;
            cacheOk[cacheN] = ok;
            System.arraycopy(out, 0, cachePts, cacheN * 3, 3);
            cacheN++;
        }
        return ok;
    }

    // ---------------------------------------------------------------- textes, attaches

    /** Un événement en clair : type, nom, attache d'un effet en données. */
    String text(AnimClip.Event e) {
        String type = ed.tr("anim.event.type." + e.type()).getString();
        if (!AnimEvents.FX.equals(e.type()) || !AnimEvents.dataFx(e.id())) {
            return type + " " + e.id();
        }
        return type + " " + effect(e.id()) + " (" + anchorName(anchor(e.id())) + ")";
    }

    String anchorName(String anchor) {
        if (anchor.startsWith(FxBindings.BONE)) {
            return ed.tr("anim.anchor.bone").getString() + " " + anchor.substring(FxBindings.BONE.length());
        }
        return ed.tr("anim.anchor." + anchor).getString();
    }

    /** Attaches proposées, libellé vers valeur : pied, tête, arme, cible, puis chaque os du modèle. */
    Map<String, String> anchors() {
        Map<String, String> out = new LinkedHashMap<>();
        for (String a : List.of(FxBindings.FEET, FxBindings.HEAD, FxBindings.WEAPON, FxBindings.TARGET)) {
            out.put(anchorName(a), a);
        }
        List<String> bones = new ArrayList<>();
        ed.doc.model().bones().forEach(b -> bones.add(b.name()));
        if (!ed.bone.isEmpty()) {
            bones.remove(ed.bone);
            bones.add(0, ed.bone);
        }
        for (String b : bones) {
            if (FxBindings.bone(b)) {
                out.put(anchorName(FxBindings.BONE + b), FxBindings.BONE + b);
            }
        }
        return out;
    }

    static String effect(String event) {
        String body = event.substring(AnimEvents.DATA_FX.length());
        int at = body.indexOf('@');
        return at < 0 ? body : body.substring(0, at);
    }

    static String anchor(String event) {
        int at = event.indexOf('@');
        return at < 0 ? FxBindings.FEET : event.substring(at + 1);
    }

    private static FxLibrary.Compiled compiled(String event) {
        return AtelierFxSession.preview(effect(event));
    }

    /** Place l'aperçu à l'attache, sur le mannequin posé à la tête de lecture (blocs, origine au pied). */
    private void place(String at) {
        double[] p = null;
        double h = top / 16.0;
        switch (at) {
            case FxBindings.FEET, FxBindings.TARGET -> { }
            case FxBindings.HEAD -> {
                // Tête : pivot de l'os « head » relevé de quatre pixels, sinon hauteur des yeux.
                p = poses.bonePoint("head");
                if (p != null) {
                    p[1] += 4;
                } else {
                    p = new double[] {0, top * 0.85, 0};
                }
            }
            case FxBindings.WEAPON -> {
                for (String b : WEAPON_BONES) {
                    p = poses.bonePoint(b);
                    if (p != null) {
                        break;
                    }
                }
                if (p == null) {
                    // Devant la main droite, à hauteur de hanche haute (comme en jeu).
                    FxPreview.at(-0.35, h * 0.6, 0.45);
                    return;
                }
            }
            default -> p = at.startsWith(FxBindings.BONE) ? bone(at.substring(FxBindings.BONE.length()), h * 0.5)
                    : null;
        }
        if (p == null) {
            FxPreview.at(0, 0, 0);
        } else {
            FxPreview.at(p[0] / 16.0, p[1] / 16.0, p[2] / 16.0);
        }
    }

    /** Pivot de l'os posé ; s'il manque, l'axe du mannequin à la hauteur {@code fallback} (blocs). */
    private double[] bone(String name, double fallback) {
        double[] p = poses.bonePoint(name);
        return p != null ? p : new double[] {0, fallback * 16, 0};
    }
}
