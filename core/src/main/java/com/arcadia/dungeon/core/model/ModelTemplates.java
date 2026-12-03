package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Points de départ d'un modèle créé dans l'Atelier : vide (un os {@code root}) ou gabarit maison. Les os des
 * gabarits portent les noms que visent les animations codées et les chaînes déclarées ({@code body}, {@code head},
 * {@code arm_r}, {@code arm_l}, {@code leg_r}, {@code leg_l}, {@code hind_r}, {@code hind_l}, {@code tail},
 * {@code jaw}, {@code weapon}, {@code shield}, {@code core} ; suffixe {@code _r} du côté +x) : un gabarit attribué à
 * un ennemi du même gabarit bouge sans qu'on écrive un clip. Les UV boîte sont rangés sans chevauchement dans la
 * texture demandée. Sans Minecraft.
 */
public final class ModelTemplates {

    /** Gabarits proposés par l'assistant « Nouveau modèle ». */
    public enum Kind {
        EMPTY("empty", ModelLimits.MIN_TEXTURE),
        HUMANOID("humanoid", 64),
        QUADRUPED("quadruped", 64),
        FLYER("flyer", 64),
        OBJECT("object", 32),
        BLOCK("block", 64);

        private final String id;
        private final int minTexture;

        Kind(String id, int minTexture) {
            this.id = id;
            this.minTexture = minTexture;
        }

        public String id() {
            return id;
        }

        /** Côté de texture au moins pour que le dépliage du gabarit tienne. */
        public int minTexture() {
            return minTexture;
        }

        public static Kind byId(String id) {
            for (Kind kind : values()) {
                if (kind.id.equals(id)) {
                    return kind;
                }
            }
            return null;
        }
    }

    /** Teintes de départ, une par cube à tour de rôle (RVB). */
    private static final int[] PALETTE = {0x5B8DD9, 0xD98A5B, 0x6FBF73, 0xC96FBF, 0xD9C45B, 0x5BC4C9, 0xD95B6A, 0x8F7AD9,
            0xA3B35C, 0xD9A05B, 0x5BA0A3, 0xB36F8A};

    private ModelTemplates() {}

    /** Vrai si la taille est permise pour une texture créée dans l'Atelier. */
    public static boolean validTexture(int width, int height) {
        return width >= ModelLimits.MIN_TEXTURE && height >= ModelLimits.MIN_TEXTURE
                && width <= ModelLimits.MAX_TEXTURE && height <= ModelLimits.MAX_TEXTURE;
    }

    /**
     * Modèle de départ. La texture est agrandie au côté minimal du gabarit s'il le faut ; le résultat passe
     * toujours {@link ModelValidator}.
     *
     * @throws IllegalArgumentException taille de texture hors de 16 à 512
     */
    public static ModelDefinition create(Kind kind, int width, int height) {
        if (!validTexture(width, height)) {
            throw new IllegalArgumentException(Problem.of("template_texture_size", ModelLimits.MIN_TEXTURE,
                    ModelLimits.MAX_TEXTURE));
        }
        Sketch s = new Sketch(Math.max(width, kind.minTexture), Math.max(height, kind.minTexture));
        s.bone("root", "", 0, 0, 0, false);
        switch (kind) {
            case EMPTY -> { }
            case HUMANOID -> {
                s.bone("leg_r", "root", 2, 12, 0, false).cube("jambe_d", 0, 0, -2, 4, 12, 4);
                s.bone("leg_l", "root", -2, 12, 0, false).cube("jambe_g", -4, 0, -2, 4, 12, 4);
                s.bone("body", "root", 0, 12, 0, false).cube("torse", -4, 12, -2, 8, 12, 4);
                s.bone("head", "body", 0, 24, 0, false).cube("tete", -4, 24, -4, 8, 8, 8);
                s.bone("core", "body", 0, 19, -2, true).cube("coeur", -1, 18, -3, 2, 2, 1);
                s.bone("arm_r", "body", 6, 22, 0, false).cube("bras_d", 4, 12, -2, 4, 12, 4);
                s.bone("weapon", "arm_r", 6, 13, 0, false).cube("arme", 5.5, 12.5, -12, 1, 1, 12);
                s.bone("arm_l", "body", -6, 22, 0, false).cube("bras_g", -8, 12, -2, 4, 12, 4);
                s.bone("shield", "arm_l", -8, 16, 0, false).cube("bouclier", -9, 12, -4, 1, 8, 8);
            }
            case QUADRUPED -> {
                s.bone("leg_r", "root", 3, 8, -6, false).cube("patte_avant_d", 1, 0, -8, 4, 8, 4);
                s.bone("leg_l", "root", -3, 8, -6, false).cube("patte_avant_g", -5, 0, -8, 4, 8, 4);
                s.bone("hind_r", "root", 3, 8, 6, false).cube("patte_arriere_d", 1, 0, 4, 4, 8, 4);
                s.bone("hind_l", "root", -3, 8, 6, false).cube("patte_arriere_g", -5, 0, 4, 4, 8, 4);
                s.bone("body", "root", 0, 10, 0, false).cube("corps", -5, 7, -8, 10, 8, 16);
                s.bone("head", "body", 0, 13, -8, false).cube("tete", -4, 10, -16, 8, 6, 8);
                s.bone("jaw", "head", 0, 10, -9, false).cube("machoire", -3, 8, -16, 6, 2, 7);
                s.bone("tail", "body", 0, 13, 8, false).cube("queue", -1, 12, 8, 2, 2, 8);
            }
            case FLYER -> {
                s.bone("body", "root", 0, 12, 0, false).cube("corps", -3, 9, -5, 6, 6, 10);
                s.bone("head", "body", 0, 14, -5, false).cube("tete", -3, 12, -11, 6, 6, 6);
                s.bone("wing_r", "body", 3, 14, 0, false).cube("aile_d", 3, 13.5, -4, 12, 1, 8);
                s.bone("wing_l", "body", -3, 14, 0, false).cube("aile_g", -15, 13.5, -4, 12, 1, 8);
                s.bone("tail", "body", 0, 12, 5, false).cube("queue", -2, 11.5, 5, 4, 1, 6);
                s.bone("leg_r", "body", 1.5, 9, 1, false).cube("serre_d", 0.5, 5, 0, 2, 4, 2);
                s.bone("leg_l", "body", -1.5, 9, 1, false).cube("serre_g", -2.5, 5, 0, 2, 4, 2);
            }
            case OBJECT -> {
                s.bone("weapon", "root", 0, 6, 0, false).cube("poignee", -0.5, 0, -0.5, 1, 6, 1);
                s.bone("guard", "weapon", 0, 6, 0, false).cube("garde", -2.5, 6, -0.5, 5, 1, 1);
                s.bone("blade", "weapon", 0, 7, 0, false).cube("lame", -0.5, 7, -1.5, 1, 14, 3);
            }
            case BLOCK -> {
                s.bone("base", "root", 0, 0, 0, false).cube("socle", -8, 0, -8, 16, 2, 16);
                s.bone("block", "base", 0, 2, 0, false).cube("bloc", -6, 2, -6, 12, 12, 12);
                s.bone("top", "block", 0, 14, 0, false).cube("chapeau", -4, 14, -4, 8, 2, 8);
            }
        }
        ModelDefinition model = new ModelDefinition(s.width, s.height, s.bones());
        List<String> problems = ModelValidator.problems(model);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("gabarit " + kind.id + " invalide : " + problems.get(0));
        }
        return model;
    }

    /** Texture vide : tous les pixels transparents (ARVB, ligne par ligne). */
    public static int[] blank(int width, int height) {
        return new int[width * height];
    }

    /**
     * « Remplir les UV d'une couleur par cube » : chaque face dépliée reçoit la teinte de son cube, un peu plus
     * claire dessus et plus sombre dessous et derrière, pour lire le volume avant de peindre. Rend les pixels (ARVB,
     * ligne par ligne) ; ce qui n'est couvert par aucun cube reste transparent.
     */
    public static int[] fill(ModelDefinition model) {
        int w = model.textureWidth();
        int h = model.textureHeight();
        int[] pixels = blank(w, h);
        int rank = 0;
        for (Bone bone : model.bones()) {
            for (Cube cube : bone.cubes()) {
                int tint = PALETTE[rank++ % PALETTE.length];
                if (cube.boxUv()) {
                    int sx = (int) Math.ceil(cube.size().x());
                    int sy = (int) Math.ceil(cube.size().y());
                    int sz = (int) Math.ceil(cube.size().z());
                    int u = cube.boxU();
                    int v = cube.boxV();
                    rect(pixels, w, h, u + sz, v, sx, sz, shade(tint, 1.15));
                    rect(pixels, w, h, u + sz + sx, v, sx, sz, shade(tint, 0.6));
                    rect(pixels, w, h, u, v + sz, sz, sy, shade(tint, 0.9));
                    rect(pixels, w, h, u + sz, v + sz, sx, sy, shade(tint, 1));
                    rect(pixels, w, h, u + sz + sx, v + sz, sz, sy, shade(tint, 0.9));
                    rect(pixels, w, h, u + sz + sx + sz, v + sz, sx, sy, shade(tint, 0.75));
                } else {
                    for (Map.Entry<Face, FaceUv> face : cube.faces().entrySet()) {
                        FaceUv uv = face.getValue();
                        int x0 = (int) Math.floor(Math.min(uv.u0(), uv.u1()));
                        int y0 = (int) Math.floor(Math.min(uv.v0(), uv.v1()));
                        int x1 = (int) Math.ceil(Math.max(uv.u0(), uv.u1()));
                        int y1 = (int) Math.ceil(Math.max(uv.v0(), uv.v1()));
                        double light = switch (face.getKey()) {
                            case UP -> 1.15;
                            case DOWN -> 0.6;
                            case NORTH -> 1;
                            case SOUTH -> 0.75;
                            default -> 0.9;
                        };
                        rect(pixels, w, h, x0, y0, x1 - x0, y1 - y0, shade(tint, light));
                    }
                }
            }
        }
        return pixels;
    }

    private static int shade(int rgb, double light) {
        int r = (int) Math.min(255, (rgb >> 16 & 0xFF) * light);
        int g = (int) Math.min(255, (rgb >> 8 & 0xFF) * light);
        int b = (int) Math.min(255, (rgb & 0xFF) * light);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void rect(int[] pixels, int w, int h, int x, int y, int rw, int rh, int argb) {
        for (int py = Math.max(0, y); py < Math.min(h, y + rh); py++) {
            for (int px = Math.max(0, x); px < Math.min(w, x + rw); px++) {
                pixels[py * w + px] = argb;
            }
        }
    }

    /** Os en cours d'écriture ; les UV boîte sont rangés par étagères, de gauche à droite puis vers le bas. */
    private static final class Sketch {
        final int width;
        final int height;
        private final List<Object[]> open = new ArrayList<>();
        private List<Cube> cubes;
        private int shelfX;
        private int shelfY;
        private int shelfH;

        Sketch(int width, int height) {
            this.width = width;
            this.height = height;
        }

        Sketch bone(String name, String parent, double px, double py, double pz, boolean glow) {
            cubes = new ArrayList<>();
            open.add(new Object[] {name, parent, new Vec3(px, py, pz), glow, cubes});
            return this;
        }

        Sketch cube(String name, double x, double y, double z, double sx, double sy, double sz) {
            int w = 2 * ((int) Math.ceil(sx) + (int) Math.ceil(sz));
            int h = (int) Math.ceil(sz) + (int) Math.ceil(sy);
            if (shelfX + w > width) {
                shelfX = 0;
                shelfY += shelfH;
                shelfH = 0;
            }
            if (shelfX + w > width || shelfY + h > height) {
                throw new IllegalStateException("texture trop petite pour le dépliage du gabarit");
            }
            cubes.add(Cube.box(name, new Vec3(x, y, z), new Vec3(sx, sy, sz), 0, shelfX, shelfY));
            shelfX += w;
            shelfH = Math.max(shelfH, h);
            return this;
        }

        @SuppressWarnings("unchecked")
        List<Bone> bones() {
            List<Bone> out = new ArrayList<>(open.size());
            for (Object[] o : open) {
                out.add(new Bone((String) o[0], (String) o[1], (Vec3) o[2], Vec3.ZERO, (Boolean) o[3], true,
                        (List<Cube>) o[4]));
            }
            return out;
        }
    }
}
