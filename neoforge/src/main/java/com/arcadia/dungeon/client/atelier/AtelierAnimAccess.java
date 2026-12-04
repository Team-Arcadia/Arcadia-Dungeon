package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.IkRig;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Accès publics de l'onglet « Animer » pour l'auto-test et le MCP : clip, état, tête de lecture, clés, poses,
 * cinématique inverse, fichiers, états libres, couches et événements. Les morceaux de l'onglet sont construits ici ;
 * {@link AtelierAnim} ajoute ce que l'écran appelle (dessin, entrées, menus).
 */
public abstract class AtelierAnimAccess {

    final AtelierAnimClip ed;
    final AtelierAnimPose poses;
    final AtelierAnimPanels panels;
    final AtelierAnimTimeline timeline;
    final AtelierAnimInput input;

    AtelierAnimAccess(AtelierScreen screen, AtelierDoc doc, AtelierPreview preview) {
        ed = new AtelierAnimClip(screen, doc, preview);
        poses = new AtelierAnimPose(ed);
        panels = new AtelierAnimPanels(ed, poses);
        timeline = new AtelierAnimTimeline(ed, poses);
        input = new AtelierAnimInput(ed, poses, timeline, panels);
    }

    // ---------------------------------------------------------------- lecture

    public AnimClip clip() {
        return ed.clip;
    }

    public String state() {
        return ed.state;
    }

    public List<String> states() {
        return ed.states;
    }

    public String bone() {
        return ed.bone;
    }

    public float playhead() {
        return ed.playhead;
    }

    public boolean playing() {
        return ed.playing;
    }

    public boolean edited(String name) {
        return ed.edited.containsKey(name);
    }

    public int undoSize() {
        return ed.undo.size();
    }

    public int[] serverTiming() {
        return new int[] {ed.serverWindup, ed.serverLength};
    }

    /** Événements du clip sur la ligne de temps : choix, déplacement, bibliothèque (auto-test, MCP). */
    public AtelierAnimEvents events() {
        return ed.events;
    }

    /** Ligne de temps : zoom, défilement, pistes (auto-test). */
    public AtelierAnimTimeline timeline() {
        return timeline;
    }

    /** Envoi de clip ignoré par le serveur : son attente est levée ; faux si aucun n'attendait. */
    boolean dropAwaited() {
        return ed.dropAwaited();
    }

    /** Réponse du serveur à un envoi de clip, voir {@link AtelierAnimClip#takeResult}. */
    public String takeResult(boolean ok) {
        return ed.takeResult(ok);
    }

    // ---------------------------------------------------------------- état, tête de lecture, outils

    /** Choisit l'état édité : son clip en cours, sinon le clip publié ou par défaut, sinon un clip vide. */
    public void state(String name) {
        ed.state(name);
    }

    public void selectBone(String name) {
        poses.selectBone(name);
    }

    public void playhead(float tick) {
        ed.playhead(tick);
    }

    public void play(boolean on) {
        ed.playing = on;
    }

    public void tool(int value) {
        ed.tool = value;
    }

    /** Vue courbes (vrai) ou feuille de clés (faux). */
    public void curves(boolean on) {
        ed.curves = on;
    }

    public boolean curves() {
        return ed.curves;
    }

    public IkRig rig() {
        return poses.rig();
    }

    // ---------------------------------------------------------------- annulation, clés

    public boolean undo() {
        return ed.undo();
    }

    public boolean redo() {
        return ed.redo();
    }

    /** Pose du clip au temps donné, sur le repos (l'animation codée n'est visible que sur l'entité vivante). */
    public float[] pose(float time) {
        return poses.pose(time);
    }

    /** Pose une clé à la tête de lecture sur un canal de l'os. */
    public void key(String name, int channel, double value) {
        ed.key(name, channel, value);
    }

    /** Clés de rotation (ou du groupe affiché) de l'os sélectionné, à la valeur courante. */
    public void keySelected() {
        ed.keySelected();
    }

    /** Écart ajouté à un canal de l'os sélectionné, clé posée à la tête de lecture (rotation FK, déplacement). */
    public void nudge(int channel, double delta) {
        ed.nudge(channel, delta);
    }

    public void deleteKeys() {
        ed.deleteKeys();
    }

    /** Avant une modification du clip faite hors des gestes de l'écran : garde une étape d'annulation. */
    public void begin() {
        ed.push();
    }

    /** Après une modification du clip : le brouillon est marqué modifié, l'aperçu suit. */
    public void changed() {
        ed.changed(true);
    }

    public int copyKeys() {
        return ed.copyKeys();
    }

    /** Colle les clés copiées sur l'os sélectionné, à partir de la tête de lecture. */
    public int pasteKeys() {
        return ed.pasteKeys();
    }

    /** Déplace les clés sélectionnées de l'os dans le temps (une clé d'arrivée est remplacée, jamais avant 0). */
    public void moveKeys(int delta) {
        ed.moveKeys(delta);
    }

    public void selectKey(int tick, boolean add) {
        ed.selectKey(tick, add);
    }

    public void stretch(int length) {
        ed.stretch(length);
    }

    // ---------------------------------------------------------------- poses, cinématique inverse

    public void copyPose() {
        poses.copyPose();
    }

    public void pastePose(boolean mirrored) {
        poses.pastePose(mirrored);
    }

    /** Miroir de la pose courante : chaque côté reçoit la pose réfléchie de l'autre. */
    public void mirrorPose() {
        poses.mirrorPose();
    }

    public String savePose() {
        return poses.savePose();
    }

    public void loadPose(String name) {
        poses.loadPose(name);
    }

    /** Bibliothèque de poses du modèle (lectures et écritures hors du fil de rendu). */
    public AtelierPoseLibrary library() {
        return poses.library;
    }

    /** Vrai si le rig vient d'un fichier ou a été déclaré, faux s'il est déduit des noms des os. */
    public boolean rigDeclared() {
        return poses.rigDeclared();
    }

    /** Remplace le rig du modèle (chaînes de cinématique inverse) et l'écrit dans le dossier local de l'atelier. */
    public void declareRig(IkRig rig) {
        poses.declareRig(rig);
    }

    /** Bout d'une chaîne dans le repère de l'atelier (pixels, y vers le haut). */
    public double[] tip(IkRig.Chain chain) {
        return poses.tip(chain);
    }

    /** Tire le bout d'une chaîne vers une cible (repère de l'atelier) : le résultat est cuit en clés de rotation. */
    public boolean ik(IkRig.Chain chain, double x, double y, double z) {
        return poses.ik(chain, x, y, z);
    }

    // ---------------------------------------------------------------- code, fichiers, publication

    /** Vrai tant qu'un travail lourd tourne hors du fil de rendu (import, cuisson, lecture) ; affiché « en cours ». */
    public boolean busy() {
        return ed.files.jobs > 0;
    }

    /** « Créer depuis le code » : l'animation codée de l'état, cuite en clés sur l'entité d'aperçu. */
    public boolean bake() {
        return poses.bake();
    }

    /** Montre (ou retire) le brouillon du clip sur une vraie entité, par le chemin de rendu du jeu. */
    public void entity(boolean on) {
        ed.entity(on);
    }

    public boolean entityShown() {
        return ed.entity;
    }

    /** Alerte si le clip ne tient pas dans l'état du serveur ; vide si tout va bien. */
    public String warning() {
        return ed.warning();
    }

    public void publish() {
        ed.files.publish();
    }

    /** Retire le clip publié : l'état revient à l'animation codée. */
    public void backToCode() {
        ed.files.backToCode();
    }

    /**
     * Retour au code sans passer par le second clic de l'interface.
     *
     * @param confirmed vrai pour perdre le brouillon et retirer le clip publié
     * @return clé du message de refus ({@code anim.to_code_confirm}, {@code busy}), vide si le retrait est parti
     */
    public String backToCode(boolean confirmed) {
        return ed.files.backToCode(confirmed);
    }

    /** Clips en cours, pour l'export {@code .bbmodel}. */
    public Map<String, AnimClip> clips() {
        return ed.files.clips();
    }

    /** Écrit {@code export/<id>-anim.bbmodel} : le modèle et ses clips. */
    public Path export() {
        return ed.files.export();
    }

    /** Animations d'un {@code .bbmodel} du dossier d'import : celles qui portent un nom d'état deviennent des clips en cours. */
    public void importFile(String name) {
        ed.files.importFile(name);
    }

    /** Clips déjà lus : ceux qui portent le nom d'un état du modèle deviennent des clips en cours ; rend leur nombre. */
    public int importClips(Map<String, AnimClip> read) {
        return ed.files.adopt(read);
    }

    // ---------------------------------------------------------------- états libres, couches, événements

    /** @return clé du message de refus, vide si l'état libre est créé et choisi */
    public String newState(String name) {
        return ed.extras.newState(name);
    }

    public String renameState(String to) {
        return ed.extras.renameState(to);
    }

    /** Sans confirmation : refusé ({@code anim.state.confirm}) si un clip de l'état est publié. */
    public String deleteState() {
        return ed.extras.deleteState(false);
    }

    /** @param confirmed vrai pour retirer aussi du serveur le clip publié de l'état */
    public String deleteState(boolean confirmed) {
        return ed.extras.deleteState(confirmed);
    }

    /** Nom sous lequel le clip de cet état renommé est encore publié, vide s'il n'y en a pas. */
    public String pendingRemoval(String state) {
        return ed.pendingRemovals.getOrDefault(state, "");
    }

    /** Clips retirés du serveur par la dernière suppression d'état. */
    public List<String> lastRemoved() {
        return ed.extras.removed;
    }

    public boolean freeState(String name) {
        return ed.extras.free(name);
    }

    public boolean addLayer() {
        return ed.extras.addLayer();
    }

    public boolean removeLayer() {
        return ed.extras.removeLayer();
    }

    public void pickLayer(int index) {
        ed.extras.pickLayer(index);
    }

    public int layerIndex() {
        return ed.layerIndex();
    }

    public void layerWeight(double weight) {
        ed.extras.weight(weight);
    }

    public void layerMask() {
        ed.extras.toggleMask();
    }

    /** Pose un événement à la tête de lecture ; refusé hors de la liste blanche ou au plafond. */
    public boolean addEvent(String type, String id) {
        return ed.extras.addEvent(type, id);
    }

    public int clearEvents() {
        return ed.extras.clearEvents();
    }
}
