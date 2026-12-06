package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.model.ModelClient;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.anim.IkRig;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * État de l'onglet « Animer » et édition du clip : état choisi, clip en cours, tête de lecture, clés choisies, pile
 * d'annulation (fichiers et publication : {@link AtelierAnimFiles}). Les autres morceaux de {@link AtelierAnim} (poses, panneaux,
 * ligne de temps, entrées) lisent et modifient cet état ; rien n'est dessiné ici.
 */
final class AtelierAnimClip {

    static final String[] GROUPS = {"rotation", "position", "scale"};
    private static final int MAX_UNDO = 100;

    final AtelierScreen screen;
    final AtelierDoc doc;
    final AtelierPreview preview;
    final Map<String, AnimClip> edited = new LinkedHashMap<>();
    final Deque<AnimClip> undo = new ArrayDeque<>();
    final Deque<AnimClip> redo = new ArrayDeque<>();
    final List<String> states = new ArrayList<>();
    final TreeSet<Integer> selected = new TreeSet<>();
    /** Pelures d'oignon en cache, par tick ; vidées à chaque changement du clip ou du squelette. */
    final Map<Integer, AtelierMesh> ghosts = new HashMap<>();
    /** Nombre d'états du type en tête de {@link #states} ; les suivants sont libres (créés, renommés, supprimés). */
    int fixed;
    /** Rang de la couche éditée (0 : la base). */
    int layer;
    String state = "idle";
    AnimClip clip = new AnimClip();
    String bone = "";
    float playhead;
    boolean playing, curves, onion, entity;
    boolean loop = true;
    float speed = 1;
    /** 0 tourner (FK), 1 déplacer, 2 cinématique inverse. */
    int tool;
    int group;
    /** Durées de l'état côté serveur (lecture seule) : anticipation et durée totale, -1 si l'état n'en a pas. */
    int serverWindup = -1, serverLength = -1;
    /** Compteur de changements : le maillage posé n'est refait que quand il bouge. */
    int stamp;
    /**
     * Retraits en attente : nouveau nom d'un état renommé, vers le nom sous lequel son clip est encore publié.
     * L'ancien clip n'est retiré du serveur qu'une fois le nouveau nom publié et accepté.
     */
    final Map<String, String> pendingRemovals = new HashMap<>();
    // Geste en cours : 0 rien, 1 tête de lecture, 2 clés dans le temps, 3 poignée d'axe, 4 poignée IK, 5 clé de
    // courbe, 6 poignée de Bézier.
    int drag;
    int dragAxis, dragTick, dragChannel, dragSide;
    IkRig.Chain dragChain;
    final AtelierAnimFiles files = new AtelierAnimFiles(this);
    private final List<int[]> keyClipboard = new ArrayList<>();
    private final List<double[]> keyClipboardValues = new ArrayList<>();

    AtelierAnimClip(AtelierScreen screen, AtelierDoc doc, AtelierPreview preview) {
        this.screen = screen;
        this.doc = doc;
        this.preview = preview;
        states.addAll(preview.anims);
        if (preview.entity() instanceof EnemyEntity) {
            states.add("hurt");
        }
        fixed = states.size();
        // États libres : ceux déjà publiés pour ce modèle, puis les brouillons du dossier de travail.
        for (String name : ClipLibrary.states(doc.id)) {
            if (!states.contains(name) && states.size() < com.arcadia.dungeon.core.anim.AnimJson.MAX_STATES) {
                states.add(name);
            }
        }
        files.loadWork();
        state(states.get(0));
    }

    final AtelierAnimExtras extras = new AtelierAnimExtras(this);
    /** Événements du clip sur la ligne de temps : choix, déplacement, presse-papiers. */
    final AtelierAnimEvents events = new AtelierAnimEvents(this);
    /** Événements montrés dans la vue (posé par {@link AtelierAnimPose}). */
    AtelierAnimFx fx;

    int layerIndex() {
        return Math.max(0, Math.min(layer, clip.layers.size() - 1));
    }

    /** Couche éditée : les clés posées, copiées, déplacées sont les siennes. */
    AnimClip.Layer layer() {
        return clip.layers.get(layerIndex());
    }

    Component tr(String key) {
        return Component.translatable(AtelierScreen.K + key);
    }

    /** Choisit l'état édité : son clip en cours, sinon le clip publié ou par défaut, sinon un clip vide. */
    void state(String name) {
        if (!states.contains(name)) {
            return;
        }
        state = name;
        AnimClip current = edited.get(name);
        if (current == null) {
            AnimClip known = ClipLibrary.published(doc.id, name);
            if (known == null && ClipLibrary.source(doc.id, name).equals("default")) {
                known = ClipLibrary.clip(doc.id, name);
            }
            current = known == null ? new AnimClip() : known.copy();
            current.model = doc.id;
        }
        clip = current;
        layer = 0;
        undo.clear();
        redo.clear();
        selected.clear();
        playhead = 0;
        serverWindup = serverLength = -1;
        Entity e = preview.entity();
        if (e instanceof EnemyEntity enemy) {
            int move = AtelierPreview.attackMove(name, enemy);
            if (move > 0 && move <= enemy.moveCount()) {
                enemy.previewMove(move);
                serverWindup = enemy.moveWindup();
                serverLength = enemy.moveLength();
                enemy.previewMove(0);
            } else if (name.equals("death")) {
                serverLength = enemy.deathLength();
            }
        }
        if (!edited.containsKey(name) && clip.keyCount() == 0) {
            clip.length = serverLength > 0 ? serverLength : 40;
            clip.end = name.equals("idle") || name.equals("walk") ? AnimClip.LOOP : name.equals("death")
                    ? AnimClip.HOLD : AnimClip.ONCE;
            if (serverWindup > 0) {
                clip.markers.put("strike", Math.min(clip.length, serverWindup));
            }
        }
        changed(false);
        if (entity) {
            entity(true);
        }
    }

    void playhead(float tick) {
        playhead = Math.max(0, Math.min(clip.length, tick));
        stamp++;
    }

    int tick() {
        return Math.round(playhead);
    }

    // ---------------------------------------------------------------- annulation

    /** À appeler avant un geste : l'état courant du clip devient une étape d'annulation. */
    void push() {
        undo.push(clip.copy());
        while (undo.size() > MAX_UNDO) {
            undo.removeLast();
        }
        redo.clear();
    }

    void changed(boolean dirty) {
        stamp++;
        ghosts.clear();
        if (dirty) {
            edited.put(state, clip);
            files.unsaved.add(state);
            doc.dirty = true;
        }
        if (entity) {
            ClipLibrary.draft(doc.id, state, clip.copy());
        }
    }

    boolean undo() {
        return swap(undo, redo);
    }

    boolean redo() {
        return swap(redo, undo);
    }

    private boolean swap(Deque<AnimClip> from, Deque<AnimClip> to) {
        if (from.isEmpty()) {
            return false;
        }
        to.push(clip);
        clip = from.pop();
        playhead = Math.min(playhead, clip.length);
        changed(true);
        return true;
    }

    // ---------------------------------------------------------------- clés

    /** Pose une clé à la tête de lecture sur un canal de l'os. */
    void key(String name, int channel, double value) {
        layer().curve(name, channel, true).set(tick(), value);
    }

    /** Clés du groupe affiché (rotation par défaut) de l'os sélectionné, à la valeur courante. */
    void keySelected() {
        if (bone.isEmpty()) {
            screen.say("anim.no_bone", AtelierTheme.DANGER);
            return;
        }
        push();
        for (int axis = 0; axis < 3; axis++) {
            int ch = group * 3 + axis;
            key(bone, ch, extras.value(bone, ch));
        }
        changed(true);
    }

    /** Écart ajouté à un canal de l'os sélectionné, clé posée à la tête de lecture (rotation FK, déplacement). */
    void nudge(int channel, double delta) {
        if (!bone.isEmpty()) {
            key(bone, channel, extras.value(bone, channel) + delta);
            changed(true);
        }
    }

    void deleteKeys() {
        if (bone.isEmpty() || selected.isEmpty()) {
            return;
        }
        push();
        // Seule la couche éditée : la sélection et l'affichage ne montrent qu'elle.
        AnimClip.Layer l = layer();
        AnimCurve[] cs = l.bones.get(bone);
        for (int ch = 0; cs != null && ch < 9; ch++) {
            if (cs[ch] != null) {
                for (int t : selected) {
                    cs[ch].remove(t);
                }
            }
        }
        l.prune();
        selected.clear();
        changed(true);
    }

    int copyKeys() {
        keyClipboard.clear();
        keyClipboardValues.clear();
        AnimCurve[] cs = layer().bones.get(bone);
        if (cs == null || selected.isEmpty()) {
            return 0;
        }
        int first = selected.first();
        for (int ch = 0; ch < 9; ch++) {
            for (int t : selected) {
                AnimCurve.Key k = cs[ch] == null ? null : cs[ch].at(t);
                if (k != null) {
                    keyClipboard.add(new int[] {ch, t - first, k.interp, k.handle});
                    keyClipboardValues.add(new double[] {k.value, k.lt, k.lv, k.rt, k.rv});
                }
            }
        }
        return keyClipboard.size();
    }

    /** Colle les clés copiées sur l'os sélectionné, à partir de la tête de lecture. */
    int pasteKeys() {
        if (keyClipboard.isEmpty() || bone.isEmpty()) {
            return 0;
        }
        push();
        selected.clear();
        for (int i = 0; i < keyClipboard.size(); i++) {
            int[] k = keyClipboard.get(i);
            int t = Math.min(clip.length, tick() + k[1]);
            double[] v = keyClipboardValues.get(i);
            AnimCurve.Key pasted = layer().curve(bone, k[0], true).set(t, v[0]);
            // Poignées de Bézier comprises : une clé libre ou alignée garde sa tangente.
            pasted.interp = k[2];
            pasted.handle = k[3];
            pasted.lt = v[1];
            pasted.lv = v[2];
            pasted.rt = v[3];
            pasted.rv = v[4];
            selected.add(t);
        }
        AnimCurve[] pastedCurves = layer().bones.get(bone);
        for (int ch = 0; pastedCurves != null && ch < 9; ch++) {
            if (pastedCurves[ch] != null) {
                pastedCurves[ch].recalc();
            }
        }
        changed(true);
        return keyClipboard.size();
    }

    /** Déplace les clés sélectionnées de l'os dans le temps (une clé d'arrivée est remplacée, jamais avant 0). */
    void moveKeys(int delta) {
        if (delta == 0 || selected.isEmpty() || selected.first() + delta < 0 || selected.last() + delta > clip.length) {
            return;
        }
        List<Integer> order = new ArrayList<>(delta > 0 ? selected.descendingSet() : selected);
        // Seule la couche éditée, comme la sélection.
        AnimCurve[] cs = layer().bones.get(bone);
        for (int ch = 0; cs != null && ch < 9; ch++) {
            if (cs[ch] != null) {
                for (int t : order) {
                    if (cs[ch].at(t) != null) {
                        cs[ch].move(t, t + delta);
                    }
                }
            }
        }
        TreeSet<Integer> moved = new TreeSet<>();
        selected.forEach(t -> moved.add(t + delta));
        selected.clear();
        selected.addAll(moved);
        changed(true);
    }

    void selectKey(int tick, boolean add) {
        if (!add) {
            selected.clear();
        }
        selected.add(tick);
    }

    void stretch(int length) {
        push();
        clip.stretch(Math.max(1, Math.min(AnimJson.MAX_LENGTH, length)));
        playhead = Math.min(playhead, clip.length);
        selected.clear();
        changed(true);
    }

    /** Interpolation des clés choisies : {@code wanted} de 0 à 2, ou -1 pour passer à la suivante. */
    void interp(int wanted) {
        AnimCurve[] cs = layer().bones.get(bone);
        if (cs == null || selected.isEmpty()) {
            return;
        }
        push();
        int next = wanted;
        for (int ch = 0; ch < 9; ch++) {
            for (int t : selected) {
                AnimCurve.Key k = cs[ch] == null ? null : cs[ch].at(t);
                if (k != null) {
                    next = next < 0 ? (k.interp + 1) % 3 : next;
                    k.interp = next;
                }
            }
        }
        changed(true);
    }

    /** Rend leurs poignées automatiques aux clés choisies (après un réglage à la main dans la vue courbes). */
    void autoHandles() {
        AnimCurve[] cs = layer().bones.get(bone);
        if (cs == null || selected.isEmpty()) {
            return;
        }
        push();
        for (int ch = 0; ch < 9; ch++) {
            for (int t : selected) {
                AnimCurve.Key k = cs[ch] == null ? null : cs[ch].at(t);
                if (k != null) {
                    k.handle = AnimCurve.AUTO_CLAMPED;
                }
            }
            if (cs[ch] != null) {
                cs[ch].recalc();
            }
        }
        changed(true);
    }

    AnimCurve.Key firstSelectedKey() {
        AnimCurve[] cs = layer().bones.get(bone);
        for (int ch = 0; cs != null && ch < 9; ch++) {
            AnimCurve.Key k = cs[ch] == null || selected.isEmpty() ? null : cs[ch].at(selected.first());
            if (k != null) {
                return k;
            }
        }
        return null;
    }

    /** Repère d'impact à la tête de lecture. */
    void marker() {
        push();
        clip.markers.put("strike", tick());
        changed(true);
    }

    void cycleEnd() {
        push();
        clip.end = (clip.end + 1) % 3;
        changed(true);
    }

    // ---------------------------------------------------------------- entité, lecture

    /** Montre (ou retire) le brouillon du clip sur une vraie entité, par le chemin de rendu du jeu. */
    void entity(boolean on) {
        entity = on;
        if (on) {
            ClipLibrary.draft(doc.id, state, clip.copy());
            screen.playPreview(true, preview.indexOf(state));
        } else {
            ClipLibrary.clearDrafts();
            screen.playPreview(false, 0);
        }
    }

    /** Alerte si le clip ne tient pas dans l'état du serveur ; vide si tout va bien. */
    String warning() {
        if (serverLength > 0 && clip.length != serverLength) {
            return Component.translatable(AtelierScreen.K + "anim.warn_length", clip.length, serverLength).getString();
        }
        Integer strike = clip.markers.get("strike");
        if (serverWindup > 0 && strike != null && strike != serverWindup) {
            return Component.translatable(AtelierScreen.K + "anim.warn_strike", strike, serverWindup).getString();
        }
        return "";
    }

    void close() {
        files.saveWork(true);
        ClipLibrary.clearDrafts();
    }

    void advance() {
        if (playing) {
            playhead += speed;
            if (playhead > clip.length) {
                playhead = loop ? clip.loopFrom + (playhead - clip.length) : clip.length;
                playing = loop;
            }
            stamp++;
        }
        if (fx != null) {
            fx.tick();
        }
    }

    /** Envoi de clip ignoré par le serveur : son attente est levée ; faux si aucun n'attendait. */
    boolean dropAwaited() {
        return ModelClient.dropClipAwait();
    }

    /**
     * Réponse du serveur à un envoi de clip. Une publication acceptée d'un état renommé déclenche le retrait du
     * clip resté publié sous l'ancien nom.
     *
     * @return {@code null} si aucun envoi de clip n'attendait de réponse ; sinon l'ancien nom dont le retrait
     *         vient de partir, ou vide
     */
    String takeResult(boolean ok) {
        // La file des attentes est celle du client (ModelClient) : elle survit aux écrans et aux onglets.
        ModelClient.ClipAwait sent = ModelClient.answeredClip();
        if (sent == null) {
            return null;
        }
        if (!sent.model().equals(doc.id) || sent.reset() || !ok) {
            // Clip d'un autre onglet, retrait, ou refus : le brouillon et son fichier de travail restent.
            return "";
        }
        files.published(sent.state(), sent.json());
        String old = pendingRemovals.remove(sent.state());
        if (old == null || ClipLibrary.published(doc.id, old) == null) {
            return "";
        }
        ModelClient.resetClip(doc.id, old);
        return old;
    }
}
