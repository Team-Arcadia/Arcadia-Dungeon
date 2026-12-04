package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.model.ModelClient;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.AnimJson;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Onglet « Animer », compléments : états libres (créer, renommer, supprimer), couches (base et couches en plus, mode,
 * poids, masque d'os) et événements de clip (son, effet, secousse) posés à la tête de lecture.
 */
final class AtelierAnimExtras {

    private static final int MAX_LAYERS = 8;

    private final AtelierAnimClip ed;
    /** État dont la suppression attend un second clic (un clip publié serait retiré du serveur). */
    private String armed = "";
    /** Clips retirés du serveur par la dernière suppression d'état. */
    List<String> removed = List.of();

    AtelierAnimExtras(AtelierAnimClip ed) {
        this.ed = ed;
    }

    private AtelierUi.Item item(String key, Runnable action) {
        return new AtelierUi.Item(ed.tr(key).getString(), action);
    }

    // ---------------------------------------------------------------- états libres

    boolean free(String name) {
        return ed.states.indexOf(name) >= ed.fixed;
    }

    /** @return raison du refus (clé de message), vide si l'état est créé et choisi */
    String newState(String name) {
        if (!AnimJson.validState(name)) {
            return "anim.state.bad";
        }
        if (ed.states.contains(name)) {
            return "anim.state.exists";
        }
        if (ed.states.size() >= AnimJson.MAX_STATES) {
            return "anim.state.full";
        }
        AnimClip clip = new AnimClip();
        clip.model = ed.doc.id;
        clip.length = 40;
        clip.end = AnimClip.LOOP;
        // Le nom revient en service : le clip publié sous ce nom n'est plus à retirer.
        ed.pendingRemovals.values().remove(name);
        ed.states.add(name);
        ed.edited.put(name, clip);
        ed.files.unsaved.add(name);
        ed.doc.dirty = true;
        ed.state(name);
        return "";
    }

    /**
     * Renomme l'état libre choisi : son clip suit. Le clip publié sous l'ancien nom reste sur le serveur jusqu'à
     * la publication acceptée du nouveau nom ({@link AtelierAnimClip#pendingRemovals}) ; revenir à l'ancien nom
     * abandonne ce retrait.
     */
    String renameState(String to) {
        String from = ed.state;
        if (!free(from)) {
            return "anim.state.fixed";
        }
        if (!AnimJson.validState(to)) {
            return "anim.state.bad";
        }
        if (ed.states.contains(to)) {
            return "anim.state.exists";
        }
        AnimClip clip = ed.clip;
        String old = ed.pendingRemovals.remove(from);
        if (old == null && ClipLibrary.published(ed.doc.id, from) != null) {
            old = from;
        }
        forget(from);
        if (old != null && !old.equals(to)) {
            ed.pendingRemovals.put(to, old);
        }
        ed.preview.forget(from);
        ed.states.set(ed.states.indexOf(from), to);
        ed.edited.put(to, clip);
        ed.files.unsaved.add(to);
        ed.doc.dirty = true;
        ed.state(to);
        return "";
    }

    /**
     * Supprime l'état libre choisi (brouillon et fichier de travail). Si un clip de l'état est publié (sous son nom,
     * ou sous l'ancien nom d'un renommage pas encore publié), il faut {@code confirmed} : il est alors retiré du
     * serveur ; sinon rien ne change et la clé {@code anim.state.confirm} est rendue.
     */
    String deleteState(boolean confirmed) {
        String name = ed.state;
        if (!free(name)) {
            return "anim.state.fixed";
        }
        List<String> published = new ArrayList<>();
        String old = ed.pendingRemovals.get(name);
        for (String candidate : old == null ? List.of(name) : List.of(name, old)) {
            if (ClipLibrary.published(ed.doc.id, candidate) != null) {
                published.add(candidate);
            }
        }
        if (!published.isEmpty() && !confirmed) {
            return "anim.state.confirm";
        }
        if (ModelClient.sending() && (!published.isEmpty() || ModelClient.clipAwaited())) {
            // Un envoi est en file : un retrait par-dessus décalerait les réponses attendues, et un clip de cet
            // état encore en route reviendrait publié après la suppression.
            return "busy";
        }
        ed.pendingRemovals.remove(name);
        for (String clip : published) {
            ModelClient.resetClip(ed.doc.id, clip);
        }
        removed = List.copyOf(published);
        forget(name);
        ed.preview.forget(name);
        ed.states.remove(name);
        ed.state(ed.states.get(0));
        return "";
    }

    /** Oublie le travail local d'un état ; le clip publié n'est pas touché. */
    private void forget(String name) {
        ed.edited.remove(name);
        ed.files.dropWork(name);
        ClipLibrary.draft(ed.doc.id, name, null);
    }

    private void report(String problem, String done) {
        ed.screen.say(problem.isEmpty() ? done : problem, problem.isEmpty() ? AtelierTheme.SUCCESS
                : AtelierTheme.DANGER, ed.state);
    }

    List<AtelierUi.Item> stateItems() {
        List<AtelierUi.Item> out = new ArrayList<>();
        out.add(item("anim.state.new", () -> ed.screen.ask("anim.state.ask", name ->
                report(newState(name), "anim.state.created"))));
        out.add(item("anim.state.rename", () -> {
            if (!free(ed.state)) {
                ed.screen.say("anim.state.fixed", AtelierTheme.DANGER);
            } else {
                ed.screen.ask("anim.state.ask", name -> {
                    String problem = renameState(name);
                    String old = ed.pendingRemovals.get(ed.state);
                    if (problem.isEmpty() && old != null) {
                        ed.screen.say("anim.state.renamed_pending", AtelierTheme.AMBER, ed.state, old);
                    } else {
                        report(problem, "anim.state.renamed");
                    }
                });
            }
        }));
        out.add(item("anim.state.delete", () -> {
            // Second clic sur le même état : confirmation du retrait du clip publié.
            String target = ed.state;
            String problem = deleteState(target.equals(armed));
            // Envoi en cours : la confirmation reste acquise, il suffit de recliquer.
            armed = problem.equals("anim.state.confirm") || problem.equals("busy") && target.equals(armed)
                    ? target : "";
            if (problem.equals("busy")) {
                ed.screen.say("busy", AtelierTheme.AMBER);
            } else if (armed.isEmpty()) {
                report(problem, removed.isEmpty() ? "anim.state.deleted" : "anim.state.deleted_published");
            } else {
                ed.screen.say("anim.state.confirm", AtelierTheme.AMBER, target);
            }
        }));
        return out;
    }

    // ---------------------------------------------------------------- couches

    /** Ajoute une couche additive au-dessus des autres et la choisit ; {@code false} au plafond. */
    boolean addLayer() {
        if (ed.clip.layers.size() >= MAX_LAYERS) {
            return false;
        }
        ed.push();
        AnimClip.Layer layer = new AnimClip.Layer();
        layer.name = "layer" + ed.clip.layers.size();
        layer.additive = true;
        ed.clip.layers.add(layer);
        ed.layer = ed.clip.layers.size() - 1;
        ed.selected.clear();
        ed.changed(true);
        return true;
    }

    void pickLayer(int index) {
        ed.layer = Math.floorMod(index, ed.clip.layers.size());
        ed.selected.clear();
        ed.stamp++;
    }

    /** Retire la couche éditée ; la base ne se retire pas. */
    boolean removeLayer() {
        if (ed.layerIndex() == 0) {
            return false;
        }
        ed.push();
        ed.clip.layers.remove(ed.layerIndex());
        ed.layer = 0;
        ed.selected.clear();
        ed.changed(true);
        return true;
    }

    void weight(double value) {
        ed.push();
        ed.layer().weight = Math.max(0, Math.min(1, Math.round(value * 20) / 20.0));
        ed.changed(true);
    }

    /** Remplace ou ajoute, pour une couche autre que la base. */
    void toggleMode() {
        if (ed.layerIndex() > 0) {
            ed.push();
            ed.layer().additive = !ed.layer().additive;
            ed.changed(true);
        }
    }

    /** Met l'os choisi dans le masque de la couche, ou l'en retire (masque vide : tous les os). */
    void toggleMask() {
        if (ed.bone.isEmpty()) {
            ed.screen.say("anim.no_bone", AtelierTheme.DANGER);
            return;
        }
        ed.push();
        if (!ed.layer().mask.remove(ed.bone)) {
            ed.layer().mask.add(ed.bone);
        }
        ed.changed(true);
    }

    /** Ligne d'état de la couche : rang, mode, poids, masque. */
    String layerText() {
        AnimClip.Layer l = ed.layer();
        return ed.tr("anim.layer.status").getString() + " " + (ed.layerIndex() + 1) + "/" + ed.clip.layers.size()
                + " · " + ed.tr(l.additive ? "anim.layer.add_mode" : "anim.layer.replace_mode").getString() + " · "
                + String.format(Locale.ROOT, "%.2f", l.weight)
                + (l.mask.isEmpty() ? "" : " · " + l.mask.size() + " " + ed.tr("anim.layer.masked").getString());
    }

    List<AtelierUi.Item> layerItems() {
        List<AtelierUi.Item> out = new ArrayList<>();
        out.add(item("anim.layer.add", () -> ed.screen.say(addLayer() ? "anim.layer.added" : "anim.layer.full",
                AtelierTheme.TEXT_DIM)));
        out.add(item("anim.layer.next", () -> pickLayer(ed.layerIndex() + 1)));
        out.add(item("anim.layer.mode", this::toggleMode));
        out.add(item("anim.layer.weight_up", () -> weight(ed.layer().weight + 0.25)));
        out.add(item("anim.layer.weight_down", () -> weight(ed.layer().weight - 0.25)));
        out.add(item("anim.layer.mask", this::toggleMask));
        out.add(item("anim.layer.remove", () -> ed.screen.say(removeLayer() ? "anim.layer.removed"
                : "anim.layer.base_fixed", AtelierTheme.TEXT_DIM)));
        return out;
    }

    // ---------------------------------------------------------------- événements

    /** Sons du mod proposés pour un événement (liste blanche : son espace de noms seulement). */
    static List<String> sounds() {
        List<String> out = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.SOUND_EVENT.keySet()) {
            if (id.getNamespace().equals(AnimEvents.SOUND_SPACE) && AnimEvents.sound(id.toString())) {
                out.add(id.toString());
            }
        }
        out.sort(null);
        return out;
    }

    /** Pose un événement à la tête de lecture ; refusé hors de la liste blanche ou au plafond. */
    boolean addEvent(String type, String id) {
        return ed.events.add(type, id, ed.tick(), ed.bone);
    }

    /** Retire les événements du tick courant ; rend leur nombre. */
    int clearEvents() {
        int tick = ed.tick();
        int before = ed.clip.events.size();
        if (ed.clip.events.stream().anyMatch(e -> e.at() == tick)) {
            ed.push();
            ed.clip.events.removeIf(e -> e.at() == tick);
            ed.changed(true);
        }
        return before - ed.clip.events.size();
    }

    /** Événements du tick, en clair (info-bulle de la règle). */
    String eventsAt(int tick) {
        StringBuilder out = new StringBuilder();
        for (AnimClip.Event e : ed.clip.events) {
            if (e.at() == tick) {
                out.append(out.isEmpty() ? "" : ", ").append(ed.fx.text(e));
            }
        }
        return out.toString();
    }

    /** Effets proposés : liste blanche, effets livrés et publiés, puis brouillons locaux. */
    static List<String> fxIds() {
        List<String> out = new ArrayList<>(com.arcadia.dungeon.client.fx.FxBinds.clipFxIds());
        for (String id : AtelierFxSession.ids()) {
            if (!out.contains(AnimEvents.DATA_FX + id)) {
                out.add(AnimEvents.DATA_FX + id);
            }
        }
        return out;
    }

    /** Effet à poser à {@code tick} : un effet en données demande encore son attache (pied, tête, arme, cible, os). */
    void fxPopup(int tick) {
        ed.screen.popup("anim.event.fx", fxIds(), id -> {
            if (!AnimEvents.dataFx(id)) {
                ed.events.add(AnimEvents.FX, id, tick, ed.bone);
                return;
            }
            java.util.Map<String, String> anchors = ed.fx.anchors();
            ed.screen.popup("anim.event.anchor", new ArrayList<>(anchors.keySet()), label -> {
                String at = anchors.getOrDefault(label, com.arcadia.dungeon.core.fx.FxBindings.FEET);
                ed.events.add(AnimEvents.FX, at.equals(com.arcadia.dungeon.core.fx.FxBindings.FEET) ? id
                        : id + "@" + at, tick, ed.bone);
            });
        });
    }

    /** Menu « Clip », événements : son, effet, secousse à la tête de lecture, retrait de ceux du tick. */
    List<AtelierUi.Item> eventItems() {
        List<AtelierUi.Item> out = new ArrayList<>(AtelierAnimInput.addItems(ed, ed.tick()));
        out.add(item("anim.event_search", () -> ed.screen.anim.timeline.library.search()));
        out.add(item("anim.event.clear", () -> ed.screen.say("anim.event.cleared", AtelierTheme.TEXT_DIM,
                clearEvents())));
        return out;
    }

    // ---------------------------------------------------------------- valeur à clé

    /** Valeur à écrire dans la couche éditée pour ce canal, au temps courant. */
    double value(String bone, int channel) {
        double neutral = AnimClip.scale(channel) ? 1 : 0;
        if (ed.layerIndex() == 0 || !ed.layer().additive) {
            return ed.clip.eval(bone, channel, ed.playhead, neutral);
        }
        AnimCurve curve = ed.layer().curve(bone, channel, false);
        return curve == null || curve.isEmpty() ? neutral : curve.eval(ed.playhead);
    }
}
