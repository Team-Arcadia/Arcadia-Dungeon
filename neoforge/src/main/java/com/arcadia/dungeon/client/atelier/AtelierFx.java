package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.client.fx.FxPost;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxEffectWriter;
import com.arcadia.dungeon.model.Problems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Set;

/**
 * Mode Effets de l'Atelier (onglet 3) : création d'effets en données ({@code core/fx}) avec bibliothèque, calques,
 * propriétés, assembleur de cercle, ligne de temps et aperçu 3D en direct autour du modèle ouvert (le mannequin).
 * Cette classe tient la lecture (temps, boucle, vitesse), l'aiguillage des entrées et des panneaux, la publication
 * et l'essai en jeu ; le dessin est dans {@link AtelierFxPanels}, {@link AtelierFxProps}, {@link AtelierFxTimeline}
 * et {@link AtelierFxCircle} ; l'effet en cours et l'annulation dans {@link AtelierFxSession}.
 */
public final class AtelierFx {

    public static final int TAB = 3;
    /** Code de saisie de texte du mode (champ de l'écran). */
    static final int TEXT = 103;
    static final float[] SPEEDS = {0.25f, 0.5f, 1, 2};
    /** Actions de l'Atelier qui gardent leur sens dans ce mode ; les autres (cubes, os…) sont ignorées. */
    private static final Set<String> SHARED = Set.of("view.0", "view.1", "view.2", "view.3", "frame", "center",
            "mode.next", "tab.next", "palette", "views.next", "views.1", "views.2h", "views.4", "layout.reset",
            "layout.save", "keys", "scale.up", "scale.down", "scale.auto", "new_model", "help", "menu.models",
            "menu.close", "background", "wire", "player", "undo_list");

    // Lecture : gardée d'un écran à l'autre (onglets, peinture d'un motif).
    static float time;
    static boolean playing = true;
    static boolean loop = true;
    static int speed = 2;
    static int classCode = 2;
    static boolean particles = true;
    private static float last = -1;

    final AtelierScreen s;
    final AtelierFxPanels panels;
    final AtelierFxProps props;
    final AtelierFxTimeline timeline;
    final AtelierFxCircle circle;
    final AtelierFxBind bind;
    final AtelierFxStage stage;
    /** Volet Actions (compositeur, lot FX3) : quand il est allumé, les panneaux, la vue et la lecture sont les siens. */
    final AtelierAct act;
    /** Glisser en cours d'un panneau du mode, {@code null} sans glisser. */
    Drag dragging;
    /** Champ de texte en cours de saisie (nom de l'effet, du calque, texte des glyphes, valeur tapée). */
    String textField = "";
    private boolean listening;

    /** Un glisser : reçoit la position de la souris jusqu'au relâché. */
    interface Drag {
        void to(double mx, double my);

        default void end(boolean moved) {}
    }

    AtelierFx(AtelierScreen s) {
        this.s = s;
        this.panels = new AtelierFxPanels(this);
        this.props = new AtelierFxProps(this);
        this.timeline = new AtelierFxTimeline(this);
        this.circle = new AtelierFxCircle(this);
        this.bind = new AtelierFxBind(this);
        this.stage = new AtelierFxStage(this);
        this.act = new AtelierAct(this);
    }

    /** Effet en cours, ouvert à la demande (le premier de la liste s'il n'y en a pas). */
    public Draft draft() {
        Draft d = AtelierFxSession.current();
        if (d == null) {
            List<String> ids = AtelierFxSession.ids();
            d = AtelierFxSession.open(ids.isEmpty() ? FxEffectLimits.BUILTIN.get(0) : ids.get(0));
        }
        return d;
    }

    public float time() {
        return time;
    }

    public void time(float value) {
        FxEffect e = draft().effect();
        time = Math.max(0, Math.min(value, e.life()));
        last = -1;
    }

    public void play(boolean on) {
        playing = on;
        if (on && time >= draft().effect().life()) {
            time = 0;
        }
        last = -1;
    }

    public boolean playing() {
        return playing;
    }

    public void loop(boolean on) {
        loop = on;
    }

    public void speed(int index) {
        speed = Math.max(0, Math.min(SPEEDS.length - 1, index));
    }

    public int speedIndex() {
        return speed;
    }

    public boolean looping() {
        return loop;
    }

    /** Teinte du lanceur pour l'aperçu : 0 blanc, puis gardien, mage, ingénieur, chasseur. */
    public void casterClass(int code) {
        classCode = Math.max(0, Math.min(FxEffectLimits.CLASSES.size(), code));
    }

    public int casterClass() {
        return classCode;
    }

    // ---------------------------------------------------------------- tick et vue

    /** Fermeture de l'écran : l'écouteur des réponses ne retient plus cet écran. */
    void close() {
        if (listening) {
            listening = false;
            FxPublish.onResult(null);
        }
    }

    /** Un tick client : avance la lecture, lance les particules et sons de l'aperçu, écrit les brouillons. */
    void tick() {
        if (!listening) {
            listening = true;
            FxPublish.onResult(r -> {
                if (r.ok()) {
                    if (!r.reset()) {
                        AtelierFxSession.published(r.id());
                        AtelierActSession.published(r.id());
                    }
                    s.say(r.reset() ? "fx.reset_done" : "fx.published", AtelierTheme.SUCCESS, r.id());
                } else {
                    s.status(r.problem(), AtelierTheme.DANGER);
                }
            });
        }
        if (s.ticks % 40 == 0) {
            AtelierFxSession.save();
            AtelierActSession.save();
        }
        FxPreview.decay();
        if (s.tab == TAB && act.on()) {
            act.tick();
            return;
        }
        if (s.tab != TAB || !playing) {
            return;
        }
        Draft d = draft();
        FxEffect e = d.effect();
        float end = e.life();
        float from = time;
        time += SPEEDS[speed];
        if (time >= end) {
            if (loop) {
                time = time % Math.max(1, end);
                from = -1;
            } else {
                time = end;
                playing = false;
            }
        }
        // Chaque tick entier franchi joue ses particules, éclairs et sons.
        int first = (int) Math.floor(from) + 1;
        for (int t = Math.max(0, first); t <= (int) time && t < end; t++) {
            if (t != (int) last) {
                FxPreview.tick(d.compiled(), classCode, t);
            }
        }
        last = time;
    }

    /** Dessine l'effet dans la passe 3D de la vue (après le mannequin). */
    void renderView(GuiGraphics g, PoseStack pose, float partial) {
        if (act.on()) {
            act.view.render(g, pose, partial);
            return;
        }
        g.flush();
        float age = playing ? Math.min(time + partial * SPEEDS[speed], draft().effect().life()) : time;
        FxPreview.captureDistortion(true);
        try {
            FxPreview.render(draft().compiled(), classCode, age, s.camera.view, s.camera.proj, partial, particles);
        } finally {
            FxPreview.captureDistortion(false);
        }
    }

    private static boolean hasDistort(FxEffect e) {
        for (com.arcadia.dungeon.core.fx.FxLayer l : e.layers()) {
            if (l.type == com.arcadia.dungeon.core.fx.FxLayerType.DISTORT) {
                return true;
            }
        }
        return false;
    }

    /** Juste après la passe 3D (découpe levée) : déformation d'écran de l'aperçu, dans le cadre de la vue. */
    void distortView() {
        FxPost.preview(s.camera.view, s.camera.proj, s.vx, s.vy, s.vw, s.vh, s.width, s.height);
    }

    /** Après la passe 3D : voile d'éclair de l'aperçu et lisibilité du budget. */
    void overlay(GuiGraphics g) {
        if (act.on()) {
            act.view.overlay(g);
            return;
        }
        int flash = FxPreview.flash();
        if ((flash >>> 24) > 2) {
            g.fill(s.vx, s.vy, s.vx + s.vw, s.vy + s.vh, flash);
        }
        Draft d = draft();
        if (!d.problem.isEmpty()) {
            String text = AtelierUi.fit(s.font(), Problems.text(d.problem), s.vw - 30);
            AtelierUi.floating(g, s.vx + 4, s.vy + s.vh - 18, s.font().width(text) + 24, 14);
            AtelierIcons.draw(g, AtelierIcons.WARNING, s.vx + 7, s.vy + s.vh - 16, 10, AtelierTheme.WARNING);
            g.drawString(s.font(), text, s.vx + 20, s.vy + s.vh - 15, AtelierTheme.WARNING, false);
        }
        if (!FxPost.distortionOn() && hasDistort(d.effect())) {
            // Déformation demandée mais coupée : on dit pourquoi plutôt que de laisser croire à un calque vide.
            String why = s.t("fx.distort_off." + (FxPost.state().equals("on") ? "option" : FxPost.state()));
            String text = AtelierUi.fit(s.font(), why, s.vw - 30);
            AtelierUi.floating(g, s.vx + 4, s.vy + 18, s.font().width(text) + 24, 14);
            AtelierIcons.draw(g, AtelierIcons.WARNING, s.vx + 7, s.vy + 20, 10, AtelierTheme.TEXT_DIM);
            g.drawString(s.font(), text, s.vx + 20, s.vy + 21, AtelierTheme.TEXT_DIM, false);
        }
        if (FxPreview.shake() > 0.05f) {
            // Secousse de l'aperçu : cadre ambré qui tremble autour de la vue.
            int k = Math.round(FxPreview.shake() * 3);
            g.renderOutline(s.vx + k, s.vy + k, s.vw - 2 * k, s.vh - 2 * k, AtelierTheme.AMBER);
        }
        stage.overlay(g);
        props.path.overlay(g);
        String name = d.id + "   " + AtelierBars.trim(time) + " / " + d.effect().life();
        g.drawString(s.font(), name, s.vx + 6, s.vy + 6, AtelierTheme.TEXT_DIM, false);
    }

    // ---------------------------------------------------------------- barre d'outils

    void toolbar(GuiGraphics g) {
        AtelierWidgets ui = s.ui;
        if (AtelierAnimEvents.linked()) {
            // Venu de « Modifier l'effet » ou « Nouvel effet » de l'onglet Animer : retour au clip ouvert.
            ui.flow(g, 4, s.tr("anim.event.back"), true, () -> s.anim.events().back());
        }
        ui.flow(g, 4, s.tr("act.mode"), act.on(), () -> act.on(!act.on()));
        if (act.on()) {
            act.toolbar(g);
            return;
        }
        ui.flowIcon(g, 8, playing ? AtelierIcons.PAUSE : AtelierIcons.PLAY, s.tr("fx.play"), playing,
                () -> play(!playing));
        ui.flowIcon(g, 0, AtelierIcons.FIRST, s.tr("fx.rewind"), false, () -> time(0));
        ui.flowIcon(g, 0, AtelierIcons.LOOP, s.tr("fx.loop"), loop, () -> loop = !loop);
        ui.flowIcon(g, 0, AtelierIcons.SPEED, Component.translatable(AtelierScreen.K + "fx.speed",
                AtelierBars.trim(SPEEDS[speed])), speed != 2, () -> speed = (speed + 1) % SPEEDS.length);
        ui.flowIcon(g, 8, AtelierIcons.PARTICLES, s.tr("fx.particles"), particles, () -> particles = !particles);
        ui.flowIcon(g, 0, AtelierIcons.PERSON, Component.translatable(AtelierScreen.K + "fx.caster",
                s.t("fx.class." + classCode)), classCode > 0, () -> classCode = (classCode + 1) % 5);
        ui.flowIcon(g, 0, AtelierIcons.TARGET, s.tr("fx.target"), FxPreview.hasTarget(),
                () -> AtelierFxStage.toggle(!FxPreview.hasTarget()));
        ui.flowIcon(g, 8, AtelierIcons.TRY, s.tr("fx.try"), false, () -> run("fx.try"));
        ui.flowIcon(g, 0, AtelierIcons.TRASH, s.tr("fx.reset"), false, () -> run("fx.reset"));
    }

    // ---------------------------------------------------------------- panneaux

    /** Dernier état « l'effet a un calque de cercle » : le panneau Cercle se plie seul quand il n'en a pas. */
    Boolean circled;

    private void autoCircle() {
        boolean has = false;
        for (com.arcadia.dungeon.core.fx.FxLayer l : draft().effect().layers()) {
            has |= l.type.kind == com.arcadia.dungeon.core.fx.FxLayerType.Kind.CIRCLE;
        }
        if (circled == null || has != circled) {
            circled = has;
            s.dock.fold("fx_circle", !has);
        }
    }

    void slot(GuiGraphics g, int slot, int mx, int my) {
        if (act.on()) {
            act.slot(g, slot, mx, my);
            return;
        }
        if (slot == 3) {
            autoCircle();
        }
        if (!s.panel(g, slot)) {
            return;
        }
        int head = AtelierTheme.HEAD;
        int x = s.px[slot], y = s.py[slot] + head, w = s.pw[slot], h = s.ph[slot] - head;
        switch (slot) {
            case 0 -> panels.library(g, x, y, w, h, mx, my);
            case 1 -> panels.layers(g, x, y, w, h, mx, my);
            case 2 -> props.draw(g, x, y, w, h, mx, my);
            case 3 -> circle.draw(g, x, y, w, h, mx, my);
            case 4 -> timeline.draw(g, x, y, w, h, mx, my);
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- entrées

    void begin(Drag drag) {
        dragging = drag;
    }

    boolean dragged(double mx, double my) {
        if (dragging == null) {
            return false;
        }
        dragging.to(mx, my);
        return true;
    }

    boolean released() {
        if (dragging == null) {
            return false;
        }
        Drag d = dragging;
        dragging = null;
        d.end(s.moved);
        draft().endMerge();
        act.endMerge();
        return true;
    }

    boolean scrolled(double mx, double my, double delta) {
        if (act.on()) {
            return act.scrolled(mx, my, delta);
        }
        return props.scrolled(mx, my, delta) || panels.scrolled(mx, my, delta) || timeline.scrolled(mx, my, delta);
    }

    boolean keyPressed(int key, int mods) {
        if (act.on()) {
            return act.keyPressed(key, mods);
        }
        boolean arrow = key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_UP
                || key == GLFW.GLFW_KEY_DOWN;
        if (mods != 0) {
            // Flèches avec modificateurs : rien à pousser ici (pas de cube), on les garde pour ce mode.
            return arrow;
        }
        Draft d = draft();
        switch (key) {
            case GLFW.GLFW_KEY_SPACE -> play(!playing);
            case GLFW.GLFW_KEY_HOME -> time(0);
            case GLFW.GLFW_KEY_END -> time(d.effect().life());
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                playing = false;
                time(Math.round(time) + (key == GLFW.GLFW_KEY_LEFT ? -1 : 1));
            }
            case GLFW.GLFW_KEY_K -> props.keyHere(d.prop);
            case GLFW.GLFW_KEY_DELETE -> run(d.key >= 0 ? "fx.key.delete" : "fx.layer.delete");
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                int n = d.effect().layers().size();
                d.layer = Math.max(0, Math.min(n - 1, d.layer + (key == GLFW.GLFW_KEY_UP ? -1 : 1)));
                d.key = -1;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Ouvre la saisie d'un champ texte du mode ; {@code value} : texte de départ. */
    void edit(String field, String value) {
        textField = field;
        s.editing = TEXT;
        s.buffer = value == null ? "" : value;
    }

    boolean typed(char c) {
        if (s.editing != TEXT) {
            return false;
        }
        if (c >= ' ' && c != 0x7F && s.buffer.length() < FxEffectLimits.MAX_LABEL) {
            s.buffer += c;
        }
        return true;
    }

    /** Valide la saisie en cours (Entrée, clic ailleurs). */
    void commitText(String value) {
        String field = textField;
        textField = "";
        if (field.startsWith("act:") || field.startsWith("num:act:")) {
            act.commit(field, value);
            return;
        }
        props.commit(field, value);
    }

    // ---------------------------------------------------------------- actions

    /** Actions du mode (menus, raccourcis, MCP) ; vrai si l'identifiant est traité ou sans objet ici. */
    boolean run(String id) {
        if (act.on() && (act.run(id) || id.startsWith("fx.") || id.equals("hide"))) {
            // Gestes des effets sans objet dans le volet Actions : ils ne touchent pas à l'effet caché.
            return true;
        }
        Draft d = draft();
        switch (id) {
            case "undo" -> s.say(d.undo() ? "undone" : "nothing", AtelierTheme.TEXT_DIM);
            case "redo" -> s.say(d.redo() ? "redone" : "nothing", AtelierTheme.TEXT_DIM);
            case "publish" -> publish();
            case "fx.try" -> AtelierFxTry.start(s, d);
            case "fx.reset" -> s.over.confirm(Component.translatable(AtelierScreen.K + "fx.confirm_reset", d.id)
                    .getString(), s.t("fx.reset"), () -> FxPublish.reset(d.id));
            case "fx.export" -> files(AtelierFxFiles.export(d.id, d.effect()), "fx.exported");
            case "fx.import" -> {
                List<String> found = AtelierFxFiles.list();
                if (found.isEmpty()) {
                    s.say("fx.import_none", AtelierTheme.WARNING, AtelierFxFiles.folder().toString());
                } else {
                    s.popup("fx.import.title", found, name -> files(AtelierFxFiles.importFile(name), "fx.imported"));
                }
            }
            case "duplicate" -> panels.layerOp("duplicate");
            case "delete" -> panels.layerOp("delete");
            case "hide" -> panels.layerOp("hide");
            default -> {
                if (id.startsWith("fx.")) {
                    return panels.action(id) || props.action(id) || bind.action(id);
                }
                // Actions des autres modes (cubes, os, peinture) : sans objet ici, ne touchent pas au modèle.
                return !SHARED.contains(id) && !id.startsWith("dock.") && !id.startsWith("layout.")
                        && !id.startsWith("views.") && !id.startsWith("scale.");
            }
        }
        return true;
    }

    /** Compte rendu d'un export ou d'un import en fichier. */
    private void files(AtelierFxFiles.Result r, String done) {
        if (r.ok()) {
            s.say(done, AtelierTheme.SUCCESS, r.value());
        } else {
            s.say("fx.import_bad", AtelierTheme.DANGER, Problems.text(r.value()));
        }
    }

    /** Publie l'effet sur le serveur (mêmes paquets que l'écran et le MCP) après une relecture complète. */
    public String publish() {
        Draft d = draft();
        byte[] json = FxEffectWriter.bytes(d.effect());
        String problem = FxEffectJson.check(json);
        if (problem.isEmpty()) {
            problem = AtelierFxCompose.composition(d.id, d.effect());
        }
        if (!problem.isEmpty()) {
            s.status(Problems.text(problem), AtelierTheme.DANGER);
            return problem;
        }
        FxPublish.publish(d.id, json);
        s.say("fx.sending", AtelierTheme.TEXT_DIM, d.id);
        return "";
    }

    /** Menus de la barre du haut en mode Effets (volet Effets ou Actions). */
    List<AtelierUi.Menu> menus() {
        return AtelierFxMenus.menus(this);
    }
}
