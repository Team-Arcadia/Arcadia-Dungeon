package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.entity.enemy.EnemyModel;
import com.arcadia.dungeon.core.anim.AnimBaker;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.IkRig;
import com.arcadia.dungeon.core.anim.IkSolver;
import com.arcadia.dungeon.core.anim.Skeleton;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Poses de l'onglet « Animer » : squelette et rig du modèle, pose du clip à un instant, presse-papiers et
 * bibliothèque de poses, cinématique inverse, cuisson de l'animation codée, et ce qui se dessine dans la vue 3D
 * (modèle posé, pelures d'oignon, poignées d'axe et de cinématique inverse).
 */
final class AtelierAnimPose {

    /** Multiplicateur de teinte neutre du maillage. */
    private static final int NO_TINT = -1;

    private final AtelierAnimClip ed;
    private Skeleton sk;
    private IkRig rig, declared;
    private boolean rigAsked, rigEdited;
    private int skVersion = -1;
    private float[] poseClipboard;
    private AtelierMesh posed;
    private long posedStamp = Long.MIN_VALUE;

    final AtelierPoseLibrary library;

    AtelierAnimPose(AtelierAnimClip ed) {
        this.ed = ed;
        this.library = new AtelierPoseLibrary(ed, this);
        ed.fx = new AtelierAnimFx(ed, this);
    }

    Skeleton skeleton() {
        if (sk == null || skVersion != ed.doc.modelVersion) {
            skVersion = ed.doc.modelVersion;
            sk = new Skeleton(ed.doc.model());
            // Rig déduit des noms tout de suite ; le rig déclaré, lu hors du fil de rendu, le remplace à son arrivée.
            rig = declared != null ? declared : IkRig.guess(ed.doc.model());
            if (!rigAsked) {
                rigAsked = true;
                ed.files.job(this::loadRig, read -> {
                    if (read != null && !rigEdited) {
                        declared = rig = read;
                        ed.stamp++;
                    }
                });
            }
            ed.stamp++;
            ed.ghosts.clear();
        }
        return sk;
    }

    IkRig rig() {
        skeleton();
        return rig;
    }

    /** Rig déclaré ({@code config/…/atelier/rig/<id>.json}, puis ressource {@code arcadia_rigs/<id>.json}) ; {@code null} : aucun. */
    private IkRig loadRig() {
        String id = ed.doc.id;
        try {
            Path file = AtelierClient.dir("rig").resolve(id + ".json");
            if (Files.isRegularFile(file) && Files.size(file) < 64 * 1024) {
                return IkRig.parse(Files.readString(file));
            }
            var resource = Minecraft.getInstance().getResourceManager()
                    .getResource(ArcadiaDungeon.id("arcadia_rigs/" + id + ".json"));
            if (resource.isPresent()) {
                try (var in = resource.get().open()) {
                    return IkRig.parse(new String(in.readNBytes(64 * 1024), StandardCharsets.UTF_8));
                }
            }
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("atelier event=rig_unreadable id={} : {}", id, e.toString());
        }
        return null;
    }

    /** Vrai si le rig vient d'un fichier (ou de l'assistant), faux s'il est déduit des noms des os. */
    boolean rigDeclared() {
        skeleton();
        return declared != null;
    }

    /**
     * Rig déclaré par l'assistant (ou l'éditeur) : remplace le rig courant tout de suite et s'écrit dans
     * {@code config/…/atelier/rig/<id>.json} hors du fil de rendu ; un rig lu plus tard du disque ne l'écrase pas.
     */
    void declareRig(IkRig next) {
        skeleton();
        rigEdited = true;
        declared = rig = next;
        ed.stamp++;
        Path file = AtelierClient.dir("rig").resolve(ed.doc.id + ".json");
        String text = next.write();
        AtelierIo.later(() -> AtelierAnimFiles.write(file, text));
    }

    /** Choisit l'os animé ; la ligne de l'arbre (panneau Structure) suit. Les clés choisies tombent s'il change. */
    void selectBone(String name) {
        if (skeleton().index(name) >= 0) {
            if (!name.equals(ed.bone)) {
                ed.selected.clear();
            }
            ed.bone = name;
            if (ed.doc.model().bone(name) != null) {
                ed.doc.select(new AtelierDoc.Sel(name, -1), false);
            }
        }
    }

    /** Pose du clip au temps donné, sur le repos (l'animation codée n'est visible que sur l'entité vivante). */
    float[] pose(float time) {
        Skeleton s = skeleton();
        float[] pose = s.neutral();
        for (String name : ed.clip.bones()) {
            int b = s.index(name);
            for (int ch = 0; b >= 0 && ch < 9; ch++) {
                pose[b * 9 + ch] = (float) ed.clip.eval(name, ch, time, ch >= 6 ? 1 : 0);
            }
        }
        return pose;
    }

    // ---------------------------------------------------------------- poses

    void copyPose() {
        poseClipboard = pose(ed.playhead);
        ed.screen.say("anim.pose_copied", AtelierTheme.TEXT_DIM);
    }

    void pastePose(boolean mirrored) {
        if (poseClipboard == null || poseClipboard.length != skeleton().size() * 9) {
            return;
        }
        float[] pose = poseClipboard.clone();
        if (mirrored) {
            IkSolver.mirror(sk, rig, pose, null);
        }
        ed.push();
        writePose(pose, null);
        ed.changed(true);
    }

    /** Miroir de la pose courante : chaque côté reçoit la pose réfléchie de l'autre. */
    void mirrorPose() {
        float[] pose = pose(ed.playhead);
        IkSolver.mirror(skeleton(), rig, pose, null);
        ed.push();
        writePose(pose, null);
        ed.changed(true);
    }

    /** Écrit en clés, à la tête de lecture, tout ce qui s'écarte du neutre ou porte déjà une courbe. */
    void writePose(float[] pose, List<String> only) {
        Skeleton sk = skeleton();
        for (int b = 0; b < sk.size(); b++) {
            String name = sk.names[b];
            if (only != null && !only.contains(name)) {
                continue;
            }
            for (int ch = 0; ch < 9; ch++) {
                float v = pose[b * 9 + ch];
                boolean has = ed.layer().curve(name, ch, false) != null;
                if (has || Math.abs(v - (ch >= 6 ? 1 : 0)) > 1.0e-3) {
                    ed.key(name, ch, v);
                }
            }
        }
    }

    /** Bibliothèque de poses du modèle : dossier lu hors du fil de rendu, puis fenêtre de choix. */
    void libraryPopup() {
        library.listPoses(names -> ed.screen.popup("anim.library", names == null ? List.of() : names,
                n -> library.loadPose(n, null)));
    }

    /** Range la pose courante dans la bibliothèque du modèle (fichier local, écrit hors du fil de rendu). */
    String savePose() {
        String name = ed.state + "_" + ed.tick();
        library.savePose(name, null);
        return name;
    }

    void loadPose(String name) {
        library.loadPose(name, null);
    }

    // ---------------------------------------------------------------- cinématique inverse

    private double[] worldNow;
    private long worldStamp = Long.MIN_VALUE;
    private float worldAt = Float.NaN;

    /**
     * Matrices du squelette posé à la tête de lecture : calculées une fois par changement (clip, tête de lecture,
     * modèle), puis relues par le pivot et par chaque chaîne de cinématique inverse à chaque image.
     */
    private double[] worldNow() {
        Skeleton s = skeleton();
        long now = ((long) ed.stamp << 20) ^ ed.doc.modelVersion;
        if (worldNow == null || worldStamp != now || worldAt != ed.playhead || worldNow.length != s.size() * 12) {
            worldStamp = now;
            worldAt = ed.playhead;
            worldNow = new double[s.size() * 12];
            s.world(pose(ed.playhead), worldNow);
        }
        return worldNow;
    }

    /** Pivot de l'os {@code name} posé à la tête de lecture (repère de l'atelier, pixels) ; {@code null} s'il manque. */
    double[] bonePoint(String name) {
        Skeleton s = skeleton();
        int b = s.index(name);
        if (b < 0) {
            return null;
        }
        double[] out = new double[3];
        Skeleton.point(worldNow(), b, 0, 0, 0, out);
        Skeleton.toModeler(out);
        return out;
    }

    private double[] worldPast;

    /** Pivot de l'os {@code name} posé à l'instant {@code time} du clip (pixels) dans {@code out} ; faux s'il manque. */
    boolean bonePointAt(String name, float time, double[] out) {
        Skeleton s = skeleton();
        int b = s.index(name);
        if (b < 0) {
            return false;
        }
        if (worldPast == null || worldPast.length != s.size() * 12) {
            worldPast = new double[s.size() * 12];
        }
        s.world(pose(Math.max(0, time)), worldPast);
        Skeleton.point(worldPast, b, 0, 0, 0, out);
        Skeleton.toModeler(out);
        return true;
    }

    /** Bout d'une chaîne dans le repère de l'atelier (pixels, y vers le haut). */
    double[] tip(IkRig.Chain chain) {
        Skeleton s = skeleton();
        int last = s.index(chain.bones().get(chain.bones().size() - 1));
        if (last < 0) {
            return null;
        }
        double[] world = worldNow(), out = new double[3];
        Skeleton.point(world, last, chain.tip()[0], chain.tip()[1], chain.tip()[2], out);
        Skeleton.toModeler(out);
        return out;
    }

    /** Tire le bout d'une chaîne vers une cible (repère de l'atelier) : le résultat est cuit en clés de rotation. */
    boolean ik(IkRig.Chain chain, double x, double y, double z) {
        float[] pose = pose(ed.playhead);
        boolean reached = IkSolver.solve(skeleton(), pose, chain, new double[] {-x, 24 - y, z}, null);
        for (String name : chain.bones()) {
            int b = sk.index(name);
            for (int ch = 0; b >= 0 && ch < 3; ch++) {
                ed.key(name, ch, pose[b * 9 + ch]);
            }
        }
        ed.changed(true);
        return reached;
    }

    /**
     * « Créer depuis le code » : l'animation codée de l'état est échantillonnée tick par tick sur l'entité d'aperçu
     * (sur le fil du client : elle pose l'entité), puis la réduction en clés (à 0,05 près), la partie lourde, se
     * fait hors du fil de rendu ; le clip est posé à son arrivée, si l'état n'a pas changé entre-temps.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    boolean bake() {
        Entity e = ed.preview.entity();
        EntityRenderer<?> renderer = e == null ? null : Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
        if (!(e instanceof EnemyEntity enemy) || !(renderer instanceof LivingEntityRenderer living)
                || !(living.getModel() instanceof EnemyModel model)) {
            ed.screen.say("anim.no_code", AtelierTheme.DANGER);
            return false;
        }
        String state = ed.state;
        boolean shown = ed.entity;
        ClipLibrary.draft(ed.doc.id, state, null);
        int slot = AtelierPreview.attackMove(state, enemy);
        int length = ed.serverLength > 0 ? ed.serverLength : state.equals("hurt") ? 10 : 40;
        String[] names = model.boneNames();
        int deathBefore = enemy.deathTime;
        float[][] frames = AnimBaker.sample(names, length, (tick, out) -> {
            enemy.previewMove(slot, tick);
            enemy.deathTime = state.equals("death") ? tick : 0;
            float swing = state.equals("walk") ? tick / 1.5F : 0;
            model.codePose(enemy, swing, state.equals("walk") ? 0.5F : 0, tick, out);
        });
        enemy.deathTime = deathBefore;
        enemy.previewMove(0);
        String id = ed.doc.id;
        ed.screen.say("anim.working", AtelierTheme.AMBER);
        ed.files.<AnimClip>job(() -> AnimBaker.reduce(id, names, frames, 0.05), baked -> {
            if (baked == null || !state.equals(ed.state)) {
                // Cuisson échouée ou état changé : le brouillon retiré de l'entité pour l'échantillonnage y revient.
                if (ed.entity) {
                    ClipLibrary.draft(id, ed.state, ed.clip.copy());
                }
                if (baked == null) {
                    ed.screen.say("anim.bake_failed", AtelierTheme.DANGER);
                }
                return;
            }
            ed.push();
            baked.end = ed.clip.end;
            baked.markers.putAll(ed.clip.markers);
            if (ed.serverWindup > 0) {
                baked.markers.put("strike", Math.min(length, ed.serverWindup));
            }
            ed.clip = baked;
            ed.playhead = 0;
            ed.selected.clear();
            ed.changed(true);
            ed.entity = shown;
            ed.screen.say("anim.baked", AtelierTheme.SUCCESS, ed.clip.keyCount());
        });
        return true;
    }

    // ---------------------------------------------------------------- vue 3D

    /** Maillage posé : refait seulement quand le clip, la tête de lecture ou le modèle changent. */
    private AtelierMesh posed(AtelierMesh rest, float time) {
        Skeleton s = skeleton();
        double[] restWorld = new double[s.size() * 12], world = new double[s.size() * 12];
        s.world(null, restWorld);
        s.world(pose(time), world);
        Matrix4f flip = new Matrix4f().translation(0, 24, 0).scale(-1, -1, 1);
        Map<String, Matrix4f> byBone = new HashMap<>();
        for (int b = 0; b < s.size(); b++) {
            byBone.put(s.names[b], new Matrix4f(flip).mul(matrix(world, b)).mul(matrix(restWorld, b).invert()).mul(flip));
        }
        return rest.posed(byBone);
    }

    private static Matrix4f matrix(double[] w, int bone) {
        int o = bone * 12;
        return new Matrix4f((float) w[o], (float) w[o + 3], (float) w[o + 6], 0, (float) w[o + 1], (float) w[o + 4],
                (float) w[o + 7], 0, (float) w[o + 2], (float) w[o + 5], (float) w[o + 8], 0, (float) w[o + 9],
                (float) w[o + 10], (float) w[o + 11], 1);
    }

    AtelierMesh mesh(AtelierMesh rest) {
        long now = ((long) ed.stamp << 20) ^ ed.doc.modelVersion;
        if (posed == null || posedStamp != now) {
            posedStamp = now;
            posed = posed(rest, ed.playhead);
        }
        return posed;
    }

    /** Passe 3D : le modèle posé (l'entité vivante est dessinée par l'écran quand l'aperçu est actif). */
    void renderView(GuiGraphics g, PoseStack pose, AtelierMesh rest) {
        int tint = AtelierTheme.mix(NO_TINT, AtelierTheme.AMBER, 0.6f);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        AtelierMesh posedMesh = mesh(rest);
        posedMesh.draw(pose.last(), g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(AtelierView.TEXTURE)),
                q -> q.bone().equals(ed.bone) ? tint : NO_TINT);
        ed.fx.render(g, posedMesh);
    }

    private static boolean near(float[] p, int mx, int my) {
        return Math.abs(p[0] - mx) < 7 && Math.abs(p[1] - my) < 7;
    }

    /** Par-dessus la vue : pelures d'oignon, poignées de l'os sélectionné, poignées de cinématique inverse. */
    void overlay(GuiGraphics g, AtelierMesh rest, AtelierView.Camera camera, double handle) {
        ed.fx.overlay(g);
        int mx = ed.screen.mouseX(), my = ed.screen.mouseY();
        if (ed.onion) {
            // Le squelette d'abord : s'il est refait, il vide les pelures, ce qui ne doit pas arriver pendant
            // qu'on en ajoute une.
            skeleton();
            for (int side = -1; side <= 1; side += 2) {
                int t = ed.tick() + side * 5;
                if (t < 0 || t > ed.clip.length) {
                    continue;
                }
                AtelierMesh ghost = ed.ghosts.get(t);
                if (ghost == null) {
                    ghost = posed(rest, t);
                    ed.ghosts.put(t, ghost);
                }
                // Avant : rouge ; après : bleu.
                int color = AtelierTheme.alpha(side < 0 ? AtelierTheme.DANGER : AtelierTheme.ARCANE, 0.45f);
                for (AtelierMesh.Quad q : ghost.quads) {
                    float[] p = q.p();
                    for (int i = 0; i < 4; i++) {
                        int j = (i + 1) % 4;
                        AtelierView.line3(g, camera, p[i * 3], p[i * 3 + 1], p[i * 3 + 2], p[j * 3], p[j * 3 + 1],
                                p[j * 3 + 2], 0.6f, color);
                    }
                }
            }
        }
        double[] c = pivot();
        if (c != null && ed.tool < 2) {
            for (int a = 0; a < 3; a++) {
                float[] from = camera.project(c[0], c[1], c[2]);
                float[] to = camera.project(c[0] + (a == 0 ? handle : 0), c[1] + (a == 1 ? handle : 0),
                        c[2] + (a == 2 ? handle : 0));
                if (from != null && to != null) {
                    // Couleur d'axe à 85 %, ambre au survol, épaissie d'un pixel pendant le glissement.
                    boolean held = ed.drag == 3 && ed.dragAxis == a;
                    boolean over = held || ed.drag == 0 && near(to, mx, my);
                    int color = over ? AtelierTheme.AMBER : AtelierTheme.alpha(AtelierTheme.AXIS[a], 0.85f);
                    AtelierView.line(g, from[0], from[1], to[0], to[1], held ? 3f : 2f, color);
                    if (ed.tool == 0) {
                        AtelierUi.soft(g, (int) to[0] - 3, (int) to[1] - 3, 7, 7, color);
                    } else {
                        g.fill((int) to[0] - 2, (int) to[1] - 2, (int) to[0] + 3, (int) to[1] + 3, color);
                    }
                }
            }
        }
        if (ed.tool == 2) {
            for (IkRig.Chain chain : rig().chains) {
                double[] t = tip(chain);
                float[] p = t == null ? null : camera.project(t[0], t[1], t[2]);
                if (p != null) {
                    boolean over = chain == ed.dragChain || ed.drag == 0 && near(p, mx, my);
                    boolean on = chain.bones().contains(ed.bone);
                    AtelierUi.soft(g, (int) p[0] - 4, (int) p[1] - 4, 9, 9, AtelierTheme.INK);
                    AtelierUi.soft(g, (int) p[0] - 3, (int) p[1] - 3, 7, 7, over ? AtelierTheme.AMBER
                            : on ? AtelierTheme.ARCANE : AtelierTheme.BRONZE);
                }
            }
        }
    }

    /** Pivot de l'os sélectionné dans le repère de l'atelier, {@code null} sans sélection. */
    private double[] pivot() {
        int b = skeleton().index(ed.bone);
        if (b < 0) {
            return null;
        }
        double[] world = worldNow(), out = new double[3];
        Skeleton.point(world, b, 0, 0, 0, out);
        Skeleton.toModeler(out);
        return out;
    }

    /** Point d'écran d'une poignée d'axe de l'os sélectionné (auto-test). */
    float[] axisPoint(AtelierView.Camera camera, int axis, double handle) {
        double[] c = pivot();
        return c == null ? null : camera.project(c[0] + (axis == 0 ? handle : 0), c[1] + (axis == 1 ? handle : 0),
                c[2] + (axis == 2 ? handle : 0));
    }
}
