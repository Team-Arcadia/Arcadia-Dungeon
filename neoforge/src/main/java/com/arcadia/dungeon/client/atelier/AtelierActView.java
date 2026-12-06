package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierActSession.Draft;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import com.arcadia.dungeon.model.Problems;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

/**
 * Vue 3D du compositeur : effets et annonces joués à leur temps (au pied du lanceur, ou au centre du coup lié avec
 * son rayon ou sa portée en contexte, comme le serveur les place), forme de chaque coup au sol (cercle, cône, ligne,
 * couloir du projectile et sa balle en vol), rouge au moment où il frappe, et pour le coup choisi des poignées à tirer
 * à la souris (portée, avance, largeur, ouverture). La cible d'aperçu dit si elle serait touchée. Le lanceur regarde
 * vers +z (cap 0), comme le mannequin.
 */
final class AtelierActView {

    /** Poignées d'un coup : champ réglé par chacune. */
    static final List<String> HANDLES = List.of("range", "offset", "width", "angle");
    private static final int PICK = 7;
    private final AtelierAct act;
    private final AtelierScreen s;
    private final Vector3f origin = new Vector3f();
    private final Vector3f dir = new Vector3f();
    /** Poignées de la dernière image (écran), par rang de {@link #HANDLES} ; {@code null} : absente. */
    private final float[][] handles = new float[HANDLES.size()][];

    AtelierActView(AtelierAct act) {
        this.act = act;
        this.s = act.s;
    }

    // ---------------------------------------------------------------- effets

    /** Centre d'un effet ou d'une annonce (blocs) : le coup lié s'il est en cercle et visé, sinon le lanceur. */
    static float cueZ(FxAction a, FxAction.Cue c) {
        FxAction.Hit hit = c.hit() >= 0 && c.hit() < a.hits().size() ? a.hits().get(c.hit()) : null;
        return hit != null && c.at().equals(FxAction.AT_HIT) && hit.form() == FxAction.Form.CIRCLE ? hit.offset() : 0;
    }

    /**
     * Place l'aperçu sur une entrée ; rend l'effet compilé s'il est vivant à l'âge {@code age}, sinon null. Une
     * annonce liée à un coup dure jusqu'à lui, comme en jeu : sa ligne de temps s'étire sur cette durée.
     */
    private static FxLibrary.Compiled place(FxAction a, FxAction.Cue c, float age, boolean announce) {
        if (age < 0) {
            return null;
        }
        FxLibrary.Compiled compiled = AtelierFxSession.preview(c.fx());
        FxAction.Hit hit = c.hit() >= 0 && c.hit() < a.hits().size() ? a.hits().get(c.hit()) : null;
        int duration = announce && hit != null ? Math.max(0, hit.t() - c.t()) : 0;
        if (compiled == null || age >= Math.ceil(compiled.effect.life() * compiled.effect.stretch(duration))) {
            return null;
        }
        FxPreview.at(0, 0, cueZ(a, c));
        FxPreview.context(hit == null ? 0 : hit.contextRadius(), hit == null ? 0 : hit.contextRange(), duration);
        return compiled;
    }

    /** Un tick de lecture : particules, éclairs et sons des effets vivants à ce tick. */
    void tick(FxAction a, int t) {
        try {
            for (int pass = 0; pass < 2; pass++) {
                for (FxAction.Cue c : pass == 0 ? a.announces() : a.effects()) {
                    FxLibrary.Compiled compiled = place(a, c, t - c.t(), pass == 0);
                    if (compiled != null) {
                        FxPreview.tick(compiled, AtelierFx.classCode, t - c.t());
                    }
                }
            }
        } finally {
            FxPreview.at(0, 0, 0);
            FxPreview.context(0, 0);
        }
    }

    void render(GuiGraphics g, PoseStack pose, float partial) {
        g.flush();
        FxAction a = act.draft().action();
        float age = age(partial);
        boolean particles = AtelierFx.particles;
        FxPreview.captureDistortion(true);
        try {
            for (int pass = 0; pass < 2; pass++) {
                for (FxAction.Cue c : pass == 0 ? a.announces() : a.effects()) {
                    FxLibrary.Compiled compiled = place(a, c, age - c.t(), pass == 0);
                    if (compiled != null) {
                        FxPreview.render(compiled, AtelierFx.classCode, age - c.t(), s.camera.view, s.camera.proj,
                                partial, particles);
                        particles = false;
                    }
                }
            }
        } finally {
            FxPreview.captureDistortion(false);
            FxPreview.at(0, 0, 0);
            FxPreview.context(0, 0);
        }
    }

    // ---------------------------------------------------------------- lanceur et cadrage

    /** Âge lu à cette image (lecture en cours : entre deux ticks). */
    private float age(float partial) {
        return AtelierAct.playing ? Math.min(AtelierAct.time + partial * AtelierFx.SPEEDS[AtelierFx.speed],
                act.span()) : AtelierAct.time;
    }

    /**
     * Lanceur de l'aperçu (lot FX4) : l'entité du modèle ouvert tournée vers +z comme le serveur la tourne, qui joue
     * l'état de la piste d'animation à son temps (geste codé {@code attackN} d'un ennemi, sinon clip de l'état) ;
     * sans entité, le modèle immobile, tourné de même. Faux si rien n'est dessiné (vue en fil de fer).
     */
    boolean caster(GuiGraphics g, PoseStack pose, float partial) {
        if (framing != 0) {
            // Cadrage demandé : posé ici, à la taille de la vue de cette image (la disposition vient de changer).
            boolean now = framing > 1;
            framing = 0;
            fit(now);
        }
        if (s.wire) {
            return false;
        }
        if (!(s.preview.entity() instanceof LivingEntity living)) {
            if (s.mesh == null) {
                return false;
            }
            PoseStack body = new PoseStack();
            body.mulPose(pose.last().pose());
            body.mulPose(Axis.YP.rotationDegrees(180));
            body.scale(1 / 16f, 1 / 16f, 1 / 16f);
            s.mesh.draw(body.last(), g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(AtelierView.TEXTURE)),
                    q -> 0xFFB8BCC4);
            return true;
        }
        FxAction a = act.draft().action();
        float age = age(partial);
        String state = "";
        int from = 0;
        for (FxAction.Anim an : a.anims()) {
            if (an.t() <= age) {
                state = an.state();
                from = an.t();
            }
        }
        float yaw = living.getYRot(), body = living.yBodyRot, head = living.yHeadRot;
        turn(living, 0, 0, 0);
        living.tickCount = (int) age;
        living.deathTime = 0;
        living.walkAnimation.setSpeed(0);
        try {
            if (living instanceof EnemyEntity enemy) {
                // attack_2 vaut attack2 (action composée) ; attack_slam est l'état nommé de l'attaque slam.
                String numbered = state.replace("attack_", "attack");
                int move = Math.min(AtelierPreview.attackMove(AtelierPreview.attackMove(numbered) > 0 ? numbered : state,
                        enemy), enemy.moveCount());
                if (move > 0) {
                    enemy.playState("");
                    enemy.previewMove(move, (int) (age - from));
                } else {
                    enemy.previewMove(0);
                    enemy.playState(state);
                }
            } else {
                ClipLibrary.force(s.preview.id, state);
            }
            s.preview.render(g, pose, AtelierAct.playing ? partial : 0);
        } finally {
            turn(living, yaw, body, head);
        }
        return true;
    }

    private static void turn(LivingEntity living, float yaw, float body, float head) {
        living.setYRot(yaw);
        living.yRotO = yaw;
        living.yBodyRot = living.yBodyRotO = body;
        living.yHeadRot = living.yHeadRotO = head;
    }

    /** Cadrage en attente : 0 aucun, 1 en douceur, 2 tout de suite (posé à la prochaine image). */
    private int framing;

    /** Recadre la vue sur le lanceur et tous ses coups, de trois quarts : les coups partent vers la droite. */
    void frame(boolean now) {
        framing = Math.max(framing, now ? 2 : 1);
    }

    private void fit(boolean now) {
        double x0 = -0.8, x1 = 0.8, z0 = -0.8, z1 = 0.8;
        for (FxAction.Hit h : act.draft().action().hits()) {
            double r = h.range();
            switch (h.form()) {
                case CIRCLE -> {
                    x0 = Math.min(x0, -r);
                    x1 = Math.max(x1, r);
                    z0 = Math.min(z0, h.offset() - r);
                    z1 = Math.max(z1, h.offset() + r);
                }
                case CONE -> {
                    double half = Math.toRadians(Math.min(180, h.angle() / 2));
                    double side = half >= Math.PI / 2 ? r : Math.sin(half) * r;
                    x0 = Math.min(x0, -side);
                    x1 = Math.max(x1, side);
                    z0 = Math.min(z0, half > Math.PI / 2 ? Math.cos(half) * r : 0);
                    z1 = Math.max(z1, r);
                }
                default -> {
                    x0 = Math.min(x0, -h.width() / 2);
                    x1 = Math.max(x1, h.width() / 2);
                    z1 = Math.max(z1, r);
                }
            }
        }
        // Boîte (lanceur compris, 2,2 de haut) vue sous l'angle choisi : demi-largeur et demi-hauteur à l'écran.
        float yaw = 112, pitch = 28;
        double cy = 1.0, sy = Math.sin(Math.toRadians(yaw)), cyw = Math.cos(Math.toRadians(yaw));
        double sp = Math.sin(Math.toRadians(pitch)), cp = Math.cos(Math.toRadians(pitch));
        double cx = (x0 + x1) / 2, cz = (z0 + z1) / 2, hw = 0, hh = 0;
        for (int i = 0; i < 8; i++) {
            double x = ((i & 1) == 0 ? x0 : x1) - cx, y = ((i & 2) == 0 ? 0 : 2.2) - cy;
            double z = ((i & 4) == 0 ? z0 : z1) - cz;
            double vx = x * cyw + z * sy, vz = -x * sy + z * cyw;
            hw = Math.max(hw, Math.abs(vx));
            hh = Math.max(hh, Math.abs(y * cp - vz * sp));
        }
        double aspect = s.vw > 0 && s.vh > 0 ? (double) s.vw / s.vh : 1;
        // frameOn met une sphère de ce rayon dans la hauteur ; la largeur, plus grande, compte selon le rapport.
        double radius = Math.max(1.6, Math.max(hh, hw / aspect) * 1.3);
        s.view.frameOn(cx, cy, cz, radius / 1.05, yaw, pitch, now);
    }

    /** Bouton et raccourci « Cadrer » : l'action dans le compositeur, sinon le modèle. */
    static void frameView(AtelierScreen s) {
        if (s.tab == AtelierFx.TAB && s.fx.act.on()) {
            s.fx.act.view.frame(false);
        } else {
            s.view.frame();
        }
    }

    // ---------------------------------------------------------------- formes

    private float[] project(double bx, double by, double bz) {
        return s.camera.project((float) bx * 16, (float) by * 16, (float) bz * 16);
    }

    /** Rotation (degrés) appliquée aux traits au sol pendant le dessin d'un coup tourné ; 0 sinon. */
    private double turn;

    private void seg(GuiGraphics g, double x0, double z0, double x1, double z1, float width, int color) {
        if (turn != 0) {
            double sn = Math.sin(Math.toRadians(turn)), cs = Math.cos(Math.toRadians(turn));
            double ax = x0 * cs - z0 * sn, az = x0 * sn + z0 * cs, bx = x1 * cs - z1 * sn, bz = x1 * sn + z1 * cs;
            x0 = ax;
            z0 = az;
            x1 = bx;
            z1 = bz;
        }
        float[] p = project(x0, 0.03, z0), q = project(x1, 0.03, z1);
        if (p != null && q != null) {
            AtelierFxUi.line(g, p[0], p[1], q[0], q[1], width, color);
        }
    }

    private void arc(GuiGraphics g, double cx, double cz, double r, double from, double to, float width, int color) {
        int n = Math.max(6, (int) (Math.abs(to - from) / 9));
        for (int k = 0; k < n; k++) {
            double a0 = Math.toRadians(from + (to - from) * k / n), a1 = Math.toRadians(from + (to - from) * (k + 1) / n);
            seg(g, cx + Math.sin(a0) * r, cz + Math.cos(a0) * r, cx + Math.sin(a1) * r, cz + Math.cos(a1) * r, width,
                    color);
        }
    }

    /** Contour au sol d'un coup ; {@code inner} : second trait plus pâle (lisibilité sur fond clair). */
    private void shape(GuiGraphics g, FxAction.Hit h, float width, int color) {
        turn = h.yaw();
        try {
            outline(g, h, width, color);
        } finally {
            turn = 0;
        }
    }

    private void outline(GuiGraphics g, FxAction.Hit h, float width, int color) {
        int pale = AtelierTheme.alpha(color, 0.35f);
        switch (h.form()) {
            case CIRCLE -> {
                arc(g, 0, h.offset(), h.range(), 0, 360, width, color);
                arc(g, 0, h.offset(), h.range() * 0.5, 0, 360, 1, pale);
            }
            case CONE -> {
                float half = h.angle() / 2;
                if (h.angle() >= FxAction.MAX_ANGLE) {
                    arc(g, 0, 0, h.range(), 0, 360, width, color);
                } else {
                    double r = Math.toRadians(half);
                    seg(g, 0, 0, Math.sin(r) * h.range(), Math.cos(r) * h.range(), width, color);
                    seg(g, 0, 0, -Math.sin(r) * h.range(), Math.cos(r) * h.range(), width, color);
                    arc(g, 0, 0, h.range(), -half, half, width, color);
                }
                arc(g, 0, 0, h.range() * 0.5, -Math.min(180, half), Math.min(180, half), 1, pale);
            }
            default -> {
                double w = h.width() / 2, from = h.form() == FxAction.Form.LINE ? h.bothWays() ? -h.range() : -0.5 : 0;
                boolean dashed = h.form() == FxAction.Form.PROJECTILE;
                for (int k = 0; k < (dashed ? 12 : 1); k++) {
                    double a = from + (h.range() - from) * k / (dashed ? 12 : 1);
                    double b = from + (h.range() - from) * (k + (dashed ? 0.6 : 1)) / (dashed ? 12 : 1);
                    seg(g, -w, a, -w, b, width, color);
                    seg(g, w, a, w, b, width, color);
                }
                seg(g, -w, from, w, from, width, color);
                seg(g, -w, h.range(), w, h.range(), width, color);
                seg(g, 0, from, 0, h.range(), 1, pale);
            }
        }
    }

    /** Vrai si la cible d'aperçu (demi-largeur 0,3) serait touchée par ce coup. */
    static boolean touches(FxAction.Hit h, double tx, double tz) {
        if (h.form() == FxAction.Form.PROJECTILE) {
            return tz >= 0 && tz <= h.range() + 0.3 && Math.abs(tx) <= h.width() / 2 + 0.3;
        }
        return FxAction.inside(h, tx, 0, tz, 0, 0.3);
    }

    /** Point de chaque poignée du coup (blocs, x et z) ; {@code null} : sans objet pour cette forme. */
    static double[] handlePoint(FxAction.Hit h, String field) {
        return switch (field) {
            case "range" -> new double[] {0, (h.form() == FxAction.Form.CIRCLE ? h.offset() : 0) + h.range()};
            case "offset" -> h.form() == FxAction.Form.CIRCLE ? new double[] {0, h.offset()} : null;
            case "width" -> h.form() == FxAction.Form.LINE || h.form() == FxAction.Form.PROJECTILE
                    ? new double[] {h.width() / 2, h.range() / 2} : null;
            case "angle" -> h.form() == FxAction.Form.CONE && h.angle() < FxAction.MAX_ANGLE ? new double[] {
                    Math.sin(Math.toRadians(h.angle() / 2)) * h.range(),
                    Math.cos(Math.toRadians(h.angle() / 2)) * h.range()} : null;
            default -> null;
        };
    }

    void overlay(GuiGraphics g) {
        int flash = FxPreview.flash();
        if ((flash >>> 24) > 2) {
            g.fill(s.vx, s.vy, s.vx + s.vw, s.vy + s.vh, flash);
        }
        Draft d = act.draft();
        FxAction a = d.action();
        float t = AtelierAct.time;
        FxAction.Hit chosen = d.hit();
        for (FxAction.Hit h : a.hits()) {
            boolean firing = t >= h.t() && t < h.t() + Math.max(3, h.flight());
            int color = firing ? AtelierTheme.DANGER : h == chosen ? AtelierTheme.AMBER
                    : AtelierTheme.alpha(AtelierTheme.ARCANE, 0.7f);
            shape(g, h, h == chosen || firing ? 2.2f : 1.3f, color);
            if (h.form() == FxAction.Form.PROJECTILE && t >= h.t() && t < h.t() + h.flight()) {
                float[] p = project(0, 1.2, Math.min(h.range(), (t - h.t()) * h.speed()));
                if (p != null) {
                    g.fill(Math.round(p[0]) - 3, Math.round(p[1]) - 3, Math.round(p[0]) + 3, Math.round(p[1]) + 3,
                            AtelierTheme.DANGER);
                }
            }
        }
        for (int i = 0; i < HANDLES.size(); i++) {
            double[] at = chosen == null ? null : handlePoint(chosen, HANDLES.get(i));
            handles[i] = at == null ? null : project(at[0], 0.03, at[1]);
            if (handles[i] != null) {
                int x = Math.round(handles[i][0]), y = Math.round(handles[i][1]);
                boolean hot = Math.abs(s.mouseX() - x) <= PICK && Math.abs(s.mouseY() - y) <= PICK;
                g.fill(x - 4, y - 4, x + 4, y + 4, AtelierTheme.INK_LOW);
                g.fill(x - 3, y - 3, x + 3, y + 3, hot ? AtelierTheme.TEXT : AtelierTheme.AMBER);
            }
        }
        act.fx.stage.overlay(g);
        if (chosen != null && FxPreview.hasTarget()) {
            boolean in = touches(chosen, FxPreview.targetX(), FxPreview.targetZ());
            float[] p = project(FxPreview.targetX(), 0, FxPreview.targetZ());
            if (p != null) {
                String text = s.t(in ? "act.target.hit" : "act.target.miss");
                g.drawString(s.font(), text, Math.round(p[0]) + 8, Math.round(p[1]) + 2,
                        in ? AtelierTheme.SUCCESS : AtelierTheme.TEXT_DIM, true);
            }
        }
        String anim = "";
        for (FxAction.Anim an : a.anims()) {
            if (an.t() <= t) {
                anim = an.state();
            }
        }
        String head = d.name + "   " + AtelierBars.trim(t) + " / " + a.span() + (anim.isEmpty() ? "" : "   "
                + s.t("act.track.anims") + " : " + anim);
        g.drawString(s.font(), AtelierUi.fit(s.font(), head, s.vw - 12), s.vx + 6, s.vy + 6, AtelierTheme.TEXT_DIM,
                false);
        if (!d.problem.isEmpty()) {
            String text = AtelierUi.fit(s.font(), Problems.text(d.problem), s.vw - 30);
            AtelierUi.floating(g, s.vx + 4, s.vy + s.vh - 18, s.font().width(text) + 24, 14);
            AtelierIcons.draw(g, AtelierIcons.WARNING, s.vx + 7, s.vy + s.vh - 16, 10, AtelierTheme.WARNING);
            g.drawString(s.font(), text, s.vx + 20, s.vy + s.vh - 15, AtelierTheme.WARNING, false);
        }
    }

    // ---------------------------------------------------------------- poignées

    /** Position à l'écran d'une poignée du coup choisi (dernière image), {@code null} si absente (auto-test). */
    int[] handle(String field) {
        int i = HANDLES.indexOf(field);
        return i < 0 || handles[i] == null ? null : new int[] {Math.round(handles[i][0]), Math.round(handles[i][1])};
    }

    /** Clic gauche dans la vue : prend une poignée du coup choisi et la tire au sol ; faux sinon. */
    boolean press(double mx, double my) {
        Draft d = act.draft();
        if (d.hit() == null) {
            return false;
        }
        for (int i = 0; i < HANDLES.size(); i++) {
            float[] p = handles[i];
            if (p != null && Math.abs(p[0] - mx) <= PICK && Math.abs(p[1] - my) <= PICK) {
                String field = HANDLES.get(i);
                int index = d.index;
                act.fx.begin((x, y) -> drag(d, index, field, x, y));
                return true;
            }
        }
        return false;
    }

    private void drag(Draft d, int index, String field, double mx, double my) {
        s.camera.ray(mx, my, origin, dir);
        if (Math.abs(dir.y) < 1e-5f || index >= d.action().hits().size()) {
            return;
        }
        float k = -origin.y / dir.y;
        if (k < 0) {
            return;
        }
        double gx = (origin.x + dir.x * k) / 16, gz = (origin.z + dir.z * k) / 16;
        FxAction.Hit h = d.action().hits().get(index);
        double v = switch (field) {
            case "range" -> h.form() == FxAction.Form.CIRCLE ? Math.hypot(gx, gz - h.offset())
                    : h.form() == FxAction.Form.CONE ? Math.hypot(gx, gz) : gz;
            case "offset" -> gz;
            case "width" -> 2 * Math.abs(gx);
            default -> 2 * Math.toDegrees(Math.atan2(Math.abs(gx), gz));
        };
        double step = field.equals("angle") ? 5 : 0.25;
        String value = String.format(Locale.ROOT, "%.2f", Math.round(v / step) * step);
        act.say(d.change("handle:" + index + ":" + field, x -> FxActionEdit.set(x, FxActionEdit.HITS, index, field,
                value)));
    }
}
