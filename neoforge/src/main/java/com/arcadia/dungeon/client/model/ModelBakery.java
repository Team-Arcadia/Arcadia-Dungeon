package com.arcadia.dungeon.client.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.GameSpace;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fabrique des pièces de modèle du jeu depuis un modèle en données. Le résultat a la forme d'un calque cuit par le
 * jeu : une pièce conteneur sans cube, dont les enfants sont les os racines. Un cube à UV boîte donne exactement le
 * cube que produirait la géométrie compilée ; un cube tourné sur lui-même devient une pièce enfant ({@code os#rang})
 * ; un cube à UV par face voit ses coordonnées de texture réécrites face par face. Un os masqué ne dessine pas ses
 * propres cubes. Client seulement, à appeler sur le thread de rendu.
 */
public final class ModelBakery {

    /** Pièce conteneur et os par nom. */
    public record Result(ModelPart root, Map<String, ModelPart> bones) {}

    private static boolean faceUvBroken;

    private ModelBakery() {}

    /**
     * Construit le modèle. {@code placeholders} : os à garantir ; ceux que le modèle n'a pas sont ajoutés vides sous
     * le conteneur (une animation qui les vise ne plante pas).
     */
    public static Result bake(ModelDefinition model, Collection<String> placeholders) {
        return bake(model, placeholders, Map.of());
    }

    /**
     * Comme {@link #bake(ModelDefinition, Collection)}, mais les os vides listés dans {@code parents} (os vers parent,
     * {@code ""} pour la racine) sont rattachés à leur parent : un os du modèle ou un autre os vide. Le point vide
     * suit alors les mouvements de son parent comme dans le gabarit.
     */
    public static Result bake(ModelDefinition model, Collection<String> placeholders, Map<String, String> parents) {
        Map<String, List<Bone>> children = new HashMap<>();
        for (Bone bone : model.bones()) {
            children.computeIfAbsent(bone.parent(), k -> new ArrayList<>()).add(bone);
        }
        Map<String, List<String>> empties = new HashMap<>();
        for (Map.Entry<String, String> e : parents.entrySet()) {
            if (model.bone(e.getKey()) == null) {
                String parent = e.getValue() == null ? "" : e.getValue();
                boolean known = parent.isEmpty() || model.bone(parent) != null || parents.containsKey(parent);
                empties.computeIfAbsent(known ? parent : "", k -> new ArrayList<>()).add(e.getKey());
            }
        }
        Map<String, ModelPart> bones = new HashMap<>();
        Map<String, ModelPart> top = new HashMap<>();
        for (Bone bone : children.getOrDefault("", List.of())) {
            top.put(bone.name(), part(model, bone, GameSpace.ROOT_PARENT, children, bones, 0, empties));
        }
        for (String name : empties.getOrDefault("", List.of())) {
            top.put(name, empty(name, empties, bones, 0));
        }
        for (String name : placeholders) {
            if (!bones.containsKey(name)) {
                ModelPart empty = new ModelPart(List.of(), Map.of());
                bones.put(name, empty);
                top.put(name, empty);
            }
        }
        return new Result(new ModelPart(List.of(), ordered(top)), bones);
    }

    private static ModelPart part(ModelDefinition model, Bone bone, Vec3 parentPivot,
                                  Map<String, List<Bone>> children, Map<String, ModelPart> bones, int depth,
                                  Map<String, List<String>> empties) {
        if (depth > 256) {
            throw new IllegalStateException("arbre d'os trop profond");
        }
        List<ModelPart.Cube> cubes = new ArrayList<>();
        Map<String, ModelPart> kids = new HashMap<>();
        if (bone.visible()) {
            int rank = 0;
            for (Cube cube : bone.cubes()) {
                if (cube.rotated()) {
                    ModelPart turned = new ModelPart(List.of(cube(model, cube, cube.pivot())), Map.of());
                    pose(turned, GameSpace.pose(cube.pivot(), cube.rotation(), bone.pivot()));
                    kids.put(bone.name() + "#" + rank, turned);
                } else {
                    cubes.add(cube(model, cube, bone.pivot()));
                }
                rank++;
            }
        }
        for (Bone child : children.getOrDefault(bone.name(), List.of())) {
            kids.put(child.name(), part(model, child, bone.pivot(), children, bones, depth + 1, empties));
        }
        for (String name : empties.getOrDefault(bone.name(), List.of())) {
            kids.put(name, empty(name, empties, bones, depth + 1));
        }
        ModelPart part = new ModelPart(cubes, ordered(kids));
        pose(part, GameSpace.pose(bone.pivot(), bone.rotation(), parentPivot));
        bones.put(bone.name(), part);
        return part;
    }

    /** Os vide (sans cube) posé sur le pivot de son parent, avec ses éventuels enfants vides. */
    private static ModelPart empty(String name, Map<String, List<String>> empties, Map<String, ModelPart> bones,
                                   int depth) {
        Map<String, ModelPart> kids = new HashMap<>();
        if (depth < 256) {
            for (String child : empties.getOrDefault(name, List.of())) {
                kids.put(child, empty(child, empties, bones, depth + 1));
            }
        }
        ModelPart part = new ModelPart(List.of(), ordered(kids));
        bones.put(name, part);
        return part;
    }

    /**
     * Enfants dans l'ordre où le jeu les range quand il cuit un calque (parcours d'une table de hachage des noms) :
     * l'ordre de dessin des os frères, qui départage deux faces superposées, reste celui de la géométrie compilée.
     */
    private static Map<String, ModelPart> ordered(Map<String, ModelPart> children) {
        Object2ObjectArrayMap<String, ModelPart> out = new Object2ObjectArrayMap<>(children.size());
        for (Map.Entry<String, ModelPart> entry : children.entrySet()) {
            out.put(entry.getKey(), entry.getValue());
        }
        return out;
    }

    private static void pose(ModelPart part, GameSpace.Pose p) {
        PartPose pose = PartPose.offsetAndRotation(p.x(), p.y(), p.z(), p.rx(), p.ry(), p.rz());
        part.setInitialPose(pose);
        part.loadPose(pose);
    }

    private static ModelPart.Cube cube(ModelDefinition model, Cube cube, Vec3 pivot) {
        GameSpace.Box b = GameSpace.box(cube, pivot);
        float grow = (float) cube.inflate();
        float tw = model.textureWidth();
        float th = model.textureHeight();
        if (cube.boxUv()) {
            return new ModelPart.Cube(cube.boxU(), cube.boxV(), b.x(), b.y(), b.z(), b.w(), b.h(), b.d(), grow, grow,
                    grow, cube.mirror(), tw, th, EnumSet.allOf(Direction.class));
        }
        Set<Direction> visible = EnumSet.noneOf(Direction.class);
        for (Face face : cube.faces().keySet()) {
            visible.add(direction(face));
        }
        ModelPart.Cube baked = new ModelPart.Cube(0, 0, b.x(), b.y(), b.z(), b.w(), b.h(), b.d(), grow, grow, grow,
                false, tw, th, visible);
        faceUv(baked, cube, tw, th);
        return baked;
    }

    /** Face du repère de l'atelier vers la face de la pièce du jeu (x et y inversés). */
    private static Direction direction(Face face) {
        return switch (face) {
            case NORTH -> Direction.NORTH;
            case SOUTH -> Direction.SOUTH;
            case EAST -> Direction.WEST;
            case WEST -> Direction.EAST;
            case UP -> Direction.DOWN;
            case DOWN -> Direction.UP;
        };
    }

    private static Face face(Direction direction) {
        for (Face face : Face.values()) {
            if (direction(face) == direction) {
                return face;
            }
        }
        throw new IllegalStateException();
    }

    /** Ordre des polygones d'un cube du jeu. */
    private static final Direction[] POLYGON_ORDER = {Direction.DOWN, Direction.UP, Direction.WEST, Direction.NORTH,
            Direction.EAST, Direction.SOUTH};

    /** Accès aux polygones, à leurs sommets et à la copie d'un sommet : cherchés une fois, puis gardés. */
    private static Field polygonsField;
    private static Field verticesField;
    private static Method remapMethod;
    /** Un seul avertissement pour les cubes isolés dont les UV par face n'ont pas pu être posés. */
    private static boolean faceUvWarned;

    /**
     * Réécrit les UV de chaque polygone (le constructeur du jeu ne connaît que le dépliage en boîte). Les polygones
     * et leurs sommets ne sont pas publics : accès par réflexion, cherché une fois. Si le jeu n'a pas ces membres,
     * les UV par face sont coupés pour de bon (journal une fois) ; une erreur sur un cube ne touche que ce cube, qui
     * garde son dépliage en boîte.
     */
    private static void faceUv(ModelPart.Cube baked, Cube cube, float tw, float th) {
        if (faceUvBroken) {
            return;
        }
        try {
            if (polygonsField == null) {
                Field field = ModelPart.Cube.class.getDeclaredField("polygons");
                field.setAccessible(true);
                polygonsField = field;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            unavailable(e);
            return;
        }
        try {
            Object[] polygons = (Object[]) polygonsField.get(baked);
            int index = 0;
            for (Direction direction : POLYGON_ORDER) {
                FaceUv uv = cube.faces().get(face(direction));
                if (uv == null) {
                    continue;
                }
                Object polygon = polygons[index++];
                if (verticesField == null) {
                    try {
                        Field field = polygon.getClass().getDeclaredField("vertices");
                        field.setAccessible(true);
                        verticesField = field;
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        unavailable(e);
                        return;
                    }
                }
                Object[] vertices = (Object[]) verticesField.get(polygon);
                // Coins dans l'ordre des sommets du polygone : haut-droit, haut-gauche, bas-gauche, bas-droit.
                float[][] corners = {{(float) uv.u1(), (float) uv.v0()}, {(float) uv.u0(), (float) uv.v0()},
                        {(float) uv.u0(), (float) uv.v1()}, {(float) uv.u1(), (float) uv.v1()}};
                int turn = Math.floorMod(uv.rotation() / 90, 4);
                for (int i = 0; i < 4; i++) {
                    float[] corner = corners[(i + turn) % 4];
                    if (remapMethod == null) {
                        try {
                            Method method = vertices[i].getClass().getDeclaredMethod("remap", float.class,
                                    float.class);
                            method.setAccessible(true);
                            remapMethod = method;
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            unavailable(e);
                            return;
                        }
                    }
                    vertices[i] = remapMethod.invoke(vertices[i], corner[0] / tw, corner[1] / th);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Ce cube seulement (polygones inattendus) : les autres modèles gardent leurs UV par face.
            if (!faceUvWarned) {
                faceUvWarned = true;
                ArcadiaDungeon.LOGGER.warn("models event=face_uv_cube_skipped (dépliage en boîte gardé) : {}",
                        e.toString());
            }
        }
    }

    /** Le jeu n'expose pas les membres attendus : rien ne changera avant le redémarrage, inutile de réessayer. */
    private static void unavailable(Exception e) {
        faceUvBroken = true;
        ArcadiaDungeon.LOGGER.warn("models event=face_uv_unavailable (UV par face ignorés) : {}", e.toString());
    }
}
