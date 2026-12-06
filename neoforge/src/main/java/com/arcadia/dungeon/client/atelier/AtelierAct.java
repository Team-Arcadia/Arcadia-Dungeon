package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierActSession.Draft;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.model.Problems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Compositeur d'actions (lot FX3, éditeur) : second volet du mode Effets de l'Atelier, allumé par le bouton
 * « Actions » de la barre d'outils. Mêmes cinq panneaux que les effets : actions (bibliothèque), entrées des pistes,
 * propriétés de l'entrée choisie, liaisons, et une ligne de temps à pistes comme celle d'Animer (animation, effets,
 * sons, annonces, dégâts). La vue 3D joue les effets et montre la forme des coups autour du mannequin (le lanceur,
 * tourné vers +z) avec la cible d'aperçu ; les poignées de la forme choisie se tirent à la souris. L'essai en jeu
 * envoie le brouillon au serveur ({@code ActionTry}), qui le revérifie et le joue depuis le joueur ; la publication
 * passe par {@code FxUpload} sous {@code action.<nom>}. Cette classe tient la lecture et l'aiguillage.
 */
public final class AtelierAct {

    /** Volet allumé (gardé d'un écran à l'autre, comme la lecture des effets). */
    static boolean on;
    static float time;
    static boolean playing = true;
    static boolean loop = true;
    /** Grande vue (lot FX4) : la vue 3D sur toute la largeur, la ligne de temps dessous ({@link AtelierDock}). */
    static boolean theater;

    final AtelierFx fx;
    final AtelierScreen s;
    final AtelierActPanels panels;
    final AtelierActProps props;
    final AtelierActTimeline timeline;
    final AtelierActView view;
    private float last = -1;

    AtelierAct(AtelierFx fx) {
        this.fx = fx;
        this.s = fx.s;
        this.panels = new AtelierActPanels(this);
        this.props = new AtelierActProps(this);
        this.timeline = new AtelierActTimeline(this);
        this.view = new AtelierActView(this);
    }

    /** Caméra d'avant le compositeur (yaw, pitch, distance, cible), rendue à sa sortie. */
    private float[] orbit;

    public boolean on() {
        return on;
    }

    /** Allume ou éteint le volet Actions (les particules de l'autre volet ne restent pas). */
    public void on(boolean value) {
        if (on != value) {
            FxPreview.clearParticles();
            FxPreview.at(0, 0, 0);
            FxPreview.context(0, 0);
        }
        boolean entering = value && !on;
        if (!value && on && orbit != null) {
            // Au retour, la caméra d'avant le compositeur (cadrage de trois quarts propre aux actions).
            s.camera.yaw = orbit[0];
            s.camera.pitch = orbit[1];
            s.camera.dist = orbit[2];
            s.camera.tx = orbit[3];
            s.camera.ty = orbit[4];
            s.camera.tz = orbit[5];
            orbit = null;
        }
        on = value;
        if (entering) {
            orbit = new float[] {s.camera.yaw, s.camera.pitch, s.camera.dist, s.camera.tx, s.camera.ty, s.camera.tz};
            // Cadré sur le lanceur et ses coups, comme au tournage.
            s.relayout();
            view.frame(true);
        }
        // Le panneau Cercle des effets porte ici les liaisons : déplié ; au retour, les effets décident à nouveau.
        fx.circled = null;
        if (value && s.dock.slotOf("fx_circle") >= 0) {
            s.dock.fold("fx_circle", false);
        }
        s.act.dropMenus();
    }

    /** Action en cours, ouverte à la demande (la première de la liste, sinon une action vide). */
    public Draft draft() {
        Draft d = AtelierActSession.current();
        if (d == null) {
            List<String> names = AtelierActSession.names();
            d = AtelierActSession.open(names.isEmpty() ? "action_1" : names.get(0));
        }
        return d;
    }

    /** Durée lue : l'action et le vol de ses projectiles. */
    int span() {
        return draft().action().span();
    }

    public float time() {
        return time;
    }

    public void time(float value) {
        time = Math.max(0, Math.min(value, span()));
        last = -1;
    }

    public void play(boolean value) {
        playing = value;
        if (value && time >= span()) {
            time = 0;
        }
        last = -1;
    }

    public boolean playing() {
        return playing;
    }

    // ---------------------------------------------------------------- lecture

    /** Un tick client du volet : avance la lecture, lance particules et sons des effets, les sons de l'action. */
    void tick() {
        if (!playing) {
            return;
        }
        int end = span();
        float from = time;
        time += AtelierFx.SPEEDS[AtelierFx.speed];
        if (time >= end) {
            if (loop) {
                time = time % Math.max(1, end);
                from = -1;
            } else {
                time = end;
                playing = false;
            }
        }
        FxAction a = draft().action();
        for (int t = Math.max(0, (int) Math.floor(from) + 1); t <= (int) time && t < end; t++) {
            if (t != (int) last) {
                view.tick(a, t);
                for (FxAction.Sound snd : a.sounds()) {
                    if (snd.t() == t) {
                        sound(snd);
                    }
                }
            }
        }
        last = time;
    }

    private static void sound(FxAction.Sound snd) {
        ResourceLocation id = ResourceLocation.tryParse(snd.sound());
        if (id == null) {
            return;
        }
        SoundEvent event = BuiltInRegistries.SOUND_EVENT.getOptional(id)
                .orElseGet(() -> SoundEvent.createVariableRangeEvent(id));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, snd.pitch(), snd.volume()));
    }

    // ---------------------------------------------------------------- panneaux

    void slot(GuiGraphics g, int slot, int mx, int my) {
        if (s.dock.hidden[slot] || s.dock.idOf(slot) == null) {
            return;
        }
        s.dockUi.header(g, slot, s.t("act.panel." + slot));
        if (s.folded(slot)) {
            return;
        }
        int head = AtelierTheme.HEAD;
        int x = s.px[slot], y = s.py[slot] + head, w = s.pw[slot], h = s.ph[slot] - head;
        switch (slot) {
            case 0 -> panels.library(g, x, y, w, h);
            case 1 -> panels.entries(g, x, y, w, h);
            case 2 -> props.draw(g, x, y, w, h);
            case 3 -> panels.binds(g, x, y, w, h);
            case 4 -> timeline.draw(g, x, y, w, h);
            default -> {
            }
        }
    }

    void toolbar(GuiGraphics g) {
        AtelierWidgets ui = s.ui;
        ui.flowIcon(g, 8, playing ? AtelierIcons.PAUSE : AtelierIcons.PLAY, s.tr("fx.play"), playing,
                () -> play(!playing));
        ui.flowIcon(g, 0, AtelierIcons.FIRST, s.tr("fx.rewind"), false, () -> time(0));
        ui.flowIcon(g, 0, AtelierIcons.LOOP, s.tr("fx.loop"), loop, () -> loop = !loop);
        ui.flowIcon(g, 0, AtelierIcons.SPEED, Component.translatable(AtelierScreen.K + "fx.speed",
                AtelierBars.trim(AtelierFx.SPEEDS[AtelierFx.speed])), AtelierFx.speed != 2,
                () -> AtelierFx.speed = (AtelierFx.speed + 1) % AtelierFx.SPEEDS.length);
        ui.flowIcon(g, 8, AtelierIcons.TARGET, s.tr("fx.target"), FxPreview.hasTarget(),
                () -> AtelierFxStage.toggle(!FxPreview.hasTarget()));
        ui.flowIcon(g, 0, AtelierIcons.CAMERA, s.tr("act.theater"), theater, () -> theater(!theater));
        ui.flowIcon(g, 8, AtelierIcons.TRY, s.tr("act.try"), false, () -> run("fx.try"));
        ui.flowIcon(g, 0, AtelierIcons.TRASH, s.tr("act.reset"), false, () -> run("fx.reset"));
    }

    /** Allume ou éteint la grande vue, puis recadre sur l'action. */
    public void theater(boolean value) {
        theater = value;
        s.relayout();
        view.frame(true);
    }

    // ---------------------------------------------------------------- entrées

    boolean keyPressed(int key, int mods) {
        if (mods != 0) {
            return key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_UP
                    || key == GLFW.GLFW_KEY_DOWN;
        }
        Draft d = draft();
        switch (key) {
            case GLFW.GLFW_KEY_SPACE -> play(!playing);
            case GLFW.GLFW_KEY_HOME -> time(0);
            case GLFW.GLFW_KEY_END -> time(span());
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                playing = false;
                time(Math.round(time) + (key == GLFW.GLFW_KEY_LEFT ? -1 : 1));
            }
            case GLFW.GLFW_KEY_DELETE -> run("delete");
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                int n = FxActionEdit.count(d.action(), d.track);
                d.index = Math.max(0, Math.min(n - 1, d.index + (key == GLFW.GLFW_KEY_UP ? -1 : 1)));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    boolean scrolled(double mx, double my, double delta) {
        return props.scrolled(mx, my, delta) || panels.scrolled(mx, my, delta);
    }

    /** Valide une saisie du volet ({@code act:<champ>} ou {@code num:act:<champ>}). */
    void commit(String field, String value) {
        if (field.startsWith("num:")) {
            props.typed(field.substring(4), value);
        } else {
            props.commit(field, value);
        }
    }

    // ---------------------------------------------------------------- actions

    /** Actions du volet ; vrai si l'identifiant est traité ici. */
    boolean run(String id) {
        Draft d = draft();
        switch (id) {
            case "undo" -> s.say(d.undo() ? "undone" : "nothing", AtelierTheme.TEXT_DIM);
            case "redo" -> s.say(d.redo() ? "redone" : "nothing", AtelierTheme.TEXT_DIM);
            case "publish", "fx.publish" -> publish();
            case "fx.try", "act.try" -> say(tryInGame());
            case "fx.reset", "act.reset" -> s.over.confirm(Component.translatable(AtelierScreen.K + "act.confirm_reset",
                    d.name).getString(), s.t("act.reset"), () -> FxPublish.reset(FxEffectLimits.action(d.name)));
            case "fx.new", "act.new" -> panels.newMenu();
            case "act.forget" -> {
                AtelierActSession.dropDraft(d.name);
                s.say("act.forgotten", AtelierTheme.TEXT_DIM, d.name);
            }
            case "act.bind.add" -> panels.bindMenu();
            case "frame", "act.frame" -> view.frame(false);
            case "act.announce" -> announce(d.track.equals(FxActionEdit.HITS) ? d.index : 0);
            case "delete", "fx.layer.delete" -> say(edit("", a -> FxActionEdit.remove(a, d.track, d.index)));
            case "duplicate", "act.duplicate" -> panels.duplicate();
            default -> {
                if (id.startsWith("act.add.") && FxActionEdit.TRACKS.contains(id.substring(8))) {
                    panels.add(id.substring(8));
                    return true;
                }
                return false;
            }
        }
        return true;
    }

    /**
     * Crée ou remet d'accord l'annonce au sol du coup {@code hit} (lot FX4) : la forme et la portée viennent du coup ;
     * rend le refus, ou une chaîne vide.
     */
    public String announce(int hit) {
        String problem = edit("", a -> com.arcadia.dungeon.core.fx.FxActionAnnounce.sync(a, hit));
        if (problem.isEmpty()) {
            s.say("act.announce.done", AtelierTheme.SUCCESS, String.valueOf(hit + 1));
        } else {
            say(problem);
        }
        return problem;
    }

    /** Change l'action en cours ; rend le refus du geste, ou une chaîne vide. */
    String edit(String merge, java.util.function.UnaryOperator<FxAction> op) {
        return draft().change(merge, op);
    }

    /** Affiche un refus de geste, s'il y en a un. */
    void say(String problem) {
        if (problem != null && !problem.isEmpty()) {
            s.status(Problems.text(problem), AtelierTheme.DANGER);
        }
    }

    /** Publie l'action sur le serveur (mêmes paquets que les effets) après une relecture complète. */
    public String publish() {
        Draft d = draft();
        d.check();
        if (!d.problem.isEmpty()) {
            s.status(Problems.text(d.problem), AtelierTheme.DANGER);
            return d.problem;
        }
        FxPublish.publish(FxEffectLimits.action(d.name), FxActionJson.write(d.action()));
        s.say("fx.sending", AtelierTheme.TEXT_DIM, FxEffectLimits.action(d.name));
        return "";
    }

    /**
     * Essai en jeu : le brouillon part au serveur, qui le revérifie (permission, bornes, effets connus) et le joue
     * depuis le joueur, liaisons ignorées ; l'Atelier se ferme puis revient sur ce volet.
     */
    public String tryInGame() {
        return tryInGame("");
    }

    /** Essai depuis un lanceur voulu : {@code looked}, {@code nearest_dummy} ou l'UUID d'un mannequin. */
    public String tryInGame(String caster) {
        Draft d = draft();
        d.check();
        if (!d.problem.isEmpty()) {
            s.status(Problems.text(d.problem), AtelierTheme.DANGER);
            return d.problem;
        }
        return AtelierActTry.start(s, d.action(), caster);
    }

    void endMerge() {
        draft().endMerge();
    }
}
