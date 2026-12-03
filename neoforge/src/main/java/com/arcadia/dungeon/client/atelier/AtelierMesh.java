package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.model.ModelBakery;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Maillage de la vue de l'Atelier : les faces du modèle telles que le jeu les dessinera. Il est relevé une fois sur
 * les pièces cuites par {@link ModelBakery} (mêmes sommets, mêmes UV que sur une entité) puis gardé : la vue ne le
 * refait que quand le modèle change. Repère de l'éditeur : pixels, y vers le haut. Sert aussi au lancer de rayon
 * (sélection, peinture sur le modèle).
 */
public final class AtelierMesh {

    /** Une face : quatre sommets (x, y, z), quatre UV (0 à 1), normale, os et rang du cube dans cet os. */
    public record Quad(float[] p, float[] uv, float nx, float ny, float nz, String bone, int cube) {}

    /** Face touchée par un rayon : distance et UV au point d'impact. */
    public record Hit(Quad quad, float t, float u, float v) {}

    public final List<Quad> quads = new ArrayList<>();

    private AtelierMesh() {}

    public static AtelierMesh build(ModelDefinition model) {
        AtelierMesh mesh = new AtelierMesh();
        // Rang des cubes non tournés de chaque os : c'est l'indice que le jeu leur donne dans la pièce de l'os.
        Map<String, int[]> straight = new HashMap<>();
        for (Bone bone : model.bones()) {
            int[] ranks = new int[bone.cubes().size()];
            int n = 0;
            for (int i = 0; i < ranks.length; i++) {
                if (!bone.cubes().get(i).rotated()) {
                    ranks[n++] = i;
                }
            }
            straight.put(bone.name(), ranks);
        }
        ModelBakery.Result baked = ModelBakery.bake(model, List.of());
        Capture capture = new Capture(mesh.quads);
        baked.root().visit(new PoseStack(), (pose, path, index, cube) -> {
            String name = path.substring(path.lastIndexOf('/') + 1);
            int hash = name.indexOf('#');
            if (hash >= 0) {
                capture.bone = name.substring(0, hash);
                capture.cube = Integer.parseInt(name.substring(hash + 1));
            } else {
                capture.bone = name;
                int[] ranks = straight.get(name);
                capture.cube = ranks != null && index < ranks.length ? ranks[index] : -1;
            }
            cube.compile(pose, capture, 0, 0, -1);
        });
        return mesh;
    }

    /** Copie posée : chaque face est transformée par la matrice de son os (repère de l'atelier) ; os absent : inchangée. */
    public AtelierMesh posed(Map<String, org.joml.Matrix4f> byBone) {
        AtelierMesh out = new AtelierMesh();
        Vector3f v = new Vector3f();
        for (Quad q : quads) {
            org.joml.Matrix4f m = byBone.get(q.bone());
            if (m == null) {
                out.quads.add(q);
                continue;
            }
            float[] p = new float[12];
            for (int i = 0; i < 4; i++) {
                m.transformPosition(q.p[i * 3], q.p[i * 3 + 1], q.p[i * 3 + 2], v);
                p[i * 3] = v.x;
                p[i * 3 + 1] = v.y;
                p[i * 3 + 2] = v.z;
            }
            m.transformDirection(q.nx, q.ny, q.nz, v).normalize();
            out.quads.add(new Quad(p, q.uv, v.x, v.y, v.z, q.bone, q.cube));
        }
        return out;
    }

    /** Envoie les faces au tampon ; {@code tint} donne la couleur d'une face (blanc : inchangée). */
    public void draw(PoseStack.Pose pose, VertexConsumer out, java.util.function.ToIntFunction<Quad> tint) {
        for (Quad q : quads) {
            int color = tint.applyAsInt(q);
            for (int i = 0; i < 4; i++) {
                out.addVertex(pose, q.p[i * 3], q.p[i * 3 + 1], q.p[i * 3 + 2]).setColor(color)
                        .setUv(q.uv[i * 2], q.uv[i * 2 + 1]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, q.nx, q.ny, q.nz);
            }
        }
    }

    /** Face la plus proche sur le rayon (origine et direction en pixels du modèle) ; {@code null} si rien. */
    public Hit pick(Vector3f o, Vector3f d, Predicate<Quad> allowed) {
        Hit best = null;
        float[] out = new float[3];
        for (Quad q : quads) {
            if (!allowed.test(q)) {
                continue;
            }
            for (int tri = 0; tri < 2; tri++) {
                int b = tri == 0 ? 1 : 2;
                int c = tri == 0 ? 2 : 3;
                if (ray(o, d, q.p, 0, b, c, out) && (best == null || out[0] < best.t)) {
                    float w = 1 - out[1] - out[2];
                    best = new Hit(q, out[0], w * q.uv[0] + out[1] * q.uv[b * 2] + out[2] * q.uv[c * 2],
                            w * q.uv[1] + out[1] * q.uv[b * 2 + 1] + out[2] * q.uv[c * 2 + 1]);
                }
            }
        }
        return best;
    }

    /** Rayon contre triangle (Möller-Trumbore) ; rend t et les deux coordonnées barycentriques. */
    private static boolean ray(Vector3f o, Vector3f d, float[] p, int a, int b, int c, float[] out) {
        float e1x = p[b * 3] - p[a * 3], e1y = p[b * 3 + 1] - p[a * 3 + 1], e1z = p[b * 3 + 2] - p[a * 3 + 2];
        float e2x = p[c * 3] - p[a * 3], e2y = p[c * 3 + 1] - p[a * 3 + 1], e2z = p[c * 3 + 2] - p[a * 3 + 2];
        float px = d.y * e2z - d.z * e2y, py = d.z * e2x - d.x * e2z, pz = d.x * e2y - d.y * e2x;
        float det = e1x * px + e1y * py + e1z * pz;
        if (Math.abs(det) < 1e-7f) {
            return false;
        }
        float inv = 1 / det;
        float tx = o.x - p[a * 3], ty = o.y - p[a * 3 + 1], tz = o.z - p[a * 3 + 2];
        float u = (tx * px + ty * py + tz * pz) * inv;
        if (u < 0 || u > 1) {
            return false;
        }
        float qx = ty * e1z - tz * e1y, qy = tz * e1x - tx * e1z, qz = tx * e1y - ty * e1x;
        float v = (d.x * qx + d.y * qy + d.z * qz) * inv;
        if (v < 0 || u + v > 1) {
            return false;
        }
        float t = (e2x * qx + e2y * qy + e2z * qz) * inv;
        if (t <= 0) {
            return false;
        }
        out[0] = t;
        out[1] = u;
        out[2] = v;
        return true;
    }

    /** Tampon qui relève les sommets du jeu et les ramène dans le repère de l'éditeur. */
    private static final class Capture implements VertexConsumer {
        private final List<Quad> into;
        private final float[] p = new float[12];
        private final float[] uv = new float[8];
        private int n;
        String bone;
        int cube;

        Capture(List<Quad> into) {
            this.into = into;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
            p[n * 3] = -x * 16;
            p[n * 3 + 1] = 24 - y * 16;
            p[n * 3 + 2] = z * 16;
            uv[n * 2] = u;
            uv[n * 2 + 1] = v;
            if (++n == 4) {
                n = 0;
                into.add(new Quad(p.clone(), uv.clone(), -nx, -ny, nz, bone, cube));
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
