package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.atelier.AtelierNewScreen;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierUv;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.NAME;
import static com.arcadia.dungeon.client.mcp.McpKit.array;
import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;
import static com.arcadia.dungeon.client.mcp.McpKit.number;
import static com.arcadia.dungeon.client.mcp.McpKit.string;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;
import static com.arcadia.dungeon.client.mcp.McpKit.vec;

/**
 * Outils de l'Atelier : modèles, arbre des os et des cubes, texture, UV, vue, annulation, publication. Chaque
 * modification est une étape d'annulation de l'éditeur et passe par le document ouvert à l'écran, comme un geste
 * du joueur ; l'ouverture passe par la commande du mod (permission vérifiée par le serveur de jeu), la publication
 * par les paquets de l'éditeur. Un changement qui rend le modèle invalide est défait aussitôt et refusé.
 */
final class AtelierTools {

    static final String[] TABS = {"model", "paint", "animate", "effects"};
    private static final double COORD = ModelLimits.MAX_COORD;
    private static final String COLOR = "#[0-9a-fA-F]{6}";
    private static final int MAX_POINTS = 4096;

    private AtelierTools() {}

    static List<McpTool> all() {
        McpSchema element = McpSchema.object()
                .req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                .opt("cube", McpSchema.integer("Index of a cube of that bone (see atelier_tree); omit to target the"
                        + " bone itself.", 0, ModelLimits.MAX_CUBES));
        return List.of(
                tool("atelier_list", "Lists the models the Atelier can open (custom models and local drafts, then the"
                        + " 34 models shipped with the mod: enemies, characters, familiar, turret, traps, chests),"
                        + " the open tabs and the templates for atelier_new. Works with the Atelier closed.",
                        McpSchema.object(), true, args -> McpResult.json(list())),
                new McpTool("atelier_open", "Opens the Atelier on a model, or on the model list when no id is given."
                        + " Uses the mod command, so the player needs the models permission.",
                        McpSchema.object().opt("id", McpSchema.pattern("Model id.", 48, NAME)).build(), false,
                        AtelierSessionTools::open),
                tool("atelier_new", "Creates a new custom model (local draft) from a template and opens it in the"
                        + " editor. The Atelier or its model list must be open.", McpSchema.object()
                        .req("id", McpSchema.pattern("New model id: lowercase letters, digits, underscore.",
                                ModelLimits.MAX_CUSTOM_ID, "[a-z0-9_]{1," + ModelLimits.MAX_CUSTOM_ID + "}"))
                        .opt("name", McpSchema.string("Display name.", ModelLimits.MAX_LABEL))
                        .opt("template", McpSchema.choice("Starting point (default empty: one root bone).", "empty",
                                "humanoid", "quadruped", "flyer", "object", "block"))
                        .opt("texture", McpSchema.integer("Texture side in pixels: 16, 32, 64, 128, 256 or 512"
                                + " (default 64; raised if the template needs more).", 16, 512))
                        .opt("fill", McpSchema.bool("Pre-fill the texture with flat colours per cube (default"
                                + " true).")), false, AtelierSessionTools::create),
                tool("atelier_tree", "Reads the open model: bones (parent, pivot, rest rotation in degrees), their"
                        + " cubes (index, name, from, size in model pixels, rotation, box UV origin or the six"
                        + " per-face rectangles [u0, v0, u1, v1, rotation]), texture size, selection and validation"
                        + " problems. Limits: 256 bones, 2048 cubes, coordinates within -1024..1024.",
                        McpSchema.object(), true, args -> McpResult.json(tree(atelier()))),
                tool("atelier_add_bone", "Adds an empty bone to the open model (one undo step)."
                        + " Coded animations find bones by name: see help topic 'templates'. Example:"
                        + " {\"name\":\"tail\",\"parent\":\"body\",\"pivot\":[0,10,4]}.", McpSchema.object()
                        .opt("name", McpSchema.pattern("Bone name (default: a free name).", 48, NAME))
                        .opt("parent", McpSchema.pattern("Parent bone (default: none, a root bone).", 48, NAME))
                        .opt("pivot", McpSchema.vec3("Pivot in model pixels (default: the parent's pivot).", -COORD,
                                COORD))
                        .opt("rotation", McpSchema.vec3("Rest rotation in degrees (any angle is brought back into -180..180).", -3600, 3600)), false,
                        AtelierTreeTools::addBone),
                tool("atelier_add_cube", "Adds a cube to a bone of the open model. Box UV is placed in a free area of"
                        + " the texture unless given.", McpSchema.object()
                        .req("bone", McpSchema.pattern("Bone that receives the cube.", 48, NAME))
                        .opt("name", McpSchema.pattern("Cube name (default: a free name).", 48, NAME))
                        .opt("from", McpSchema.vec3("Lowest corner in model pixels (default: at the bone pivot).",
                                -COORD, COORD))
                        .opt("size", McpSchema.vec3("Size in model pixels (default 2,2,2).", 0, COORD))
                        .opt("inflate", McpSchema.number("Inflation in pixels.", -8, 8))
                        .opt("uv", McpSchema.array("Box UV origin [u, v] in texture pixels.",
                                McpSchema.integer("", 0, ModelLimits.MAX_TEXTURE), 2, 2)), false,
                        AtelierTreeTools::addCube),
                tool("atelier_edit", "Changes a bone or a cube of the open model. Only the given fields change."
                        + " Cube fields: name, from, size, rotation, pivot, inflate, uv, mirror. Bone fields: name,"
                        + " parent, pivot, rotation, visible, glow.", element
                        .opt("name", McpSchema.pattern("New name.", 48, NAME))
                        .opt("from", McpSchema.vec3("Cube: lowest corner.", -COORD, COORD))
                        .opt("size", McpSchema.vec3("Cube: size.", 0, COORD))
                        .opt("rotation", McpSchema.vec3("Rotation in degrees (bone: rest rotation); any angle is brought back into -180..180.", -3600, 3600))
                        .opt("pivot", McpSchema.vec3("Pivot (bone pivot, or the cube's own rotation pivot).", -COORD,
                                COORD))
                        .opt("inflate", McpSchema.number("Cube: inflation in pixels.", -8, 8))
                        .opt("uv", McpSchema.array("Cube: box UV origin [u, v] in texture pixels.",
                                McpSchema.integer("", 0, ModelLimits.MAX_TEXTURE), 2, 2))
                        .opt("mirror", McpSchema.bool("Cube: mirror the texture."))
                        .opt("parent", McpSchema.pattern("Bone: new parent; empty string for a root bone.", 48,
                                "[a-z0-9_]{0,48}"))
                        .opt("visible", McpSchema.bool("Bone: drawn or hidden."))
                        .opt("glow", McpSchema.bool("Bone: drawn at full brightness.")), false, AtelierTreeTools::edit),
                tool("atelier_move", "Moves a bone (with its pivot, cubes and child bones) or a cube by an offset in"
                        + " model pixels.", McpSchema.object()
                        .req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                        .opt("cube", McpSchema.integer("Cube index; omit to move the whole bone.", 0,
                                ModelLimits.MAX_CUBES))
                        .req("offset", McpSchema.vec3("Offset [x, y, z].", -COORD, COORD)), false, AtelierTreeTools::move),
                tool("atelier_delete", "Deletes a cube, or a bone with its cubes and child bones (one undo step:"
                        + " atelier_undo brings it back).", McpSchema.object()
                        .req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                        .opt("cube", McpSchema.integer("Cube index; omit to delete the bone.", 0,
                                ModelLimits.MAX_CUBES)), false, AtelierTreeTools::delete),
                tool("atelier_paint", "Paints on the texture of the open model (one undo step per call). op 'pixels'"
                        + " uses points; 'line' and 'rect' use from and to; 'fill' flood-fills from 'from'.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "pixels", "line", "rect", "fill"))
                                .opt("color", McpSchema.pattern("Colour #RRGGBB (default: the current"
                                        + " colour). Ignored when erasing.", 7, COLOR))
                                .opt("erase", McpSchema.bool("Erase to transparent instead of painting."))
                                .opt("points", McpSchema.array("Pixels [[x, y], ...] for op 'pixels'.",
                                        McpSchema.array("", McpSchema.integer("", 0, ModelLimits.MAX_TEXTURE), 2, 2),
                                        1, MAX_POINTS))
                                .opt("from", McpSchema.array("First corner or start [x, y].",
                                        McpSchema.integer("", 0, ModelLimits.MAX_TEXTURE), 2, 2))
                                .opt("to", McpSchema.array("Opposite corner or end [x, y].",
                                        McpSchema.integer("", 0, ModelLimits.MAX_TEXTURE), 2, 2))
                                .opt("filled", McpSchema.bool("op 'rect': filled (default true) or outline.")), false,
                        AtelierPaintTools::paint),
                tool("atelier_texture", "Returns the texture of the open model as a PNG image, optionally enlarged"
                        + " so that pixels are easy to see.", McpSchema.object()
                        .opt("zoom", McpSchema.integer("Integer zoom factor (default 4, capped to 1024 pixels).", 1,
                                16)), true, AtelierPaintTools::texture),
                tool("atelier_uv", "Texture layout of the open model: 'pack' re-arranges the box UVs without"
                        + " overlap (pixels follow), 'resize' changes the texture size. To move one cube's UV use"
                        + " atelier_edit.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "pack", "resize"))
                        .opt("width", McpSchema.integer("op 'resize': new width (16 to 512, power of two).", 16, 512))
                        .opt("height", McpSchema.integer("op 'resize': new height.", 16, 512)), false,
                        AtelierPaintTools::uv),
                tool("atelier_view", "Sets the editor tab and the 3D camera: orbit angles, distance, target,"
                        + " orthographic, or 'frame' to fit the whole model.", McpSchema.object()
                        .opt("tab", McpSchema.choice("Editor tab.", TABS))
                        .opt("yaw", McpSchema.number("Orbit angle around the model in degrees.", -720, 720))
                        .opt("pitch", McpSchema.number("Elevation in degrees.", -89, 89))
                        .opt("distance", McpSchema.number("Camera distance in blocks.", 0.2, 64))
                        .opt("target", McpSchema.vec3("Point looked at, in model pixels.", -COORD, COORD))
                        .opt("orthographic", McpSchema.bool("Orthographic projection."))
                        .opt("wireframe", McpSchema.bool("Wireframe overlay."))
                        .opt("frame", McpSchema.bool("Fit the whole model in view (sets target and distance; applied last)."))
                        .opt("select", McpSchema.object().req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                                .opt("cube", McpSchema.integer("Cube index.", 0, ModelLimits.MAX_CUBES))), false,
                        AtelierTools::view),
                tool("atelier_undo", "Undoes (or redoes) the last steps of the open editor tab: model and texture"
                        + " steps on the model and paint tabs, clip steps on the animate tab.", McpSchema.object()
                        .opt("steps", McpSchema.integer("Number of steps (default 1).", 1, 32))
                        .opt("redo", McpSchema.bool("Redo instead of undo.")), false, AtelierTools::undo),
                new McpTool("atelier_publish", "Publishes the open model (target 'model': geometry and texture) or"
                        + " the current animation clip (target 'clip') to the server, through the editor's own"
                        + " packets; the server checks the permission and validates, and its refusal comes back"
                        + " as a tool error with its reason. Replaces the version every player sees (the server"
                        + " keeps the 16 previous ones: atelier_history, atelier_restore). Limits: model JSON 768"
                        + " KiB, texture PNG 512 KiB, clip 256 KiB, 64 custom models per world.",
                        McpSchema.object().opt("target", McpSchema.choice("What to publish (default model).", "model",
                                "clip"))
                                .opt("missing_bones_ok", McpSchema.bool("target 'model': publish even if bones"
                                        + " required by the coded animations of this model id are missing (they"
                                        + " are listed in the error otherwise).")).build(), false,
                        AtelierSessionTools::publish),
                tool("atelier_reset_default", "Destructive. Reverts the open model to the mod default: a published"
                        + " built-in model goes back to the shipped one for everyone, a published custom model is"
                        + " deleted on the server, an unpublished draft is dropped. Same as the editor's 'back to"
                        + " default'.", McpSchema.object(), false, args -> {
                            AtelierScreen screen = atelier();
                            screen.resetDefault();
                            return McpKit.ok("status", screen.status());
                        }).asDestructive());
    }

    // ---------------------------------------------------------------- modèles

    static JsonObject list() {
        JsonObject out = new JsonObject();
        Screen screen = mc().screen;
        out.addProperty("atelier_open", screen instanceof AtelierScreen);
        if (screen instanceof AtelierScreen open) {
            out.addProperty("current", open.doc().id);
            out.add("tabs", array(open.openTabs()));
        }
        out.add("custom", array(AtelierClient.customIds()));
        out.add("builtin", array(ModelLibrary.ids()));
        out.add("templates", array(AtelierNewScreen.STARTS.subList(0, 6)));
        return out;
    }

    // ---------------------------------------------------------------- arbre

    static JsonObject tree(AtelierScreen screen) {
        AtelierDoc doc = screen.doc();
        JsonObject out = new JsonObject();
        out.addProperty("id", doc.id);
        out.addProperty("name", doc.displayName);
        out.addProperty("tab", TABS[Math.max(0, Math.min(2, screen.tab()))]);
        out.addProperty("unsaved_changes", doc.dirty);
        out.addProperty("undo_steps", doc.undoSize());
        out.addProperty("texture_width", doc.width());
        out.addProperty("texture_height", doc.height());
        out.addProperty("cube_count", doc.model().cubeCount());
        JsonArray bones = new JsonArray();
        for (Bone bone : doc.model().bones()) {
            JsonObject b = new JsonObject();
            b.addProperty("name", bone.name());
            b.addProperty("parent", bone.parent());
            b.add("pivot", array(bone.pivot()));
            b.add("rotation", array(bone.rotation()));
            b.addProperty("visible", bone.visible());
            b.addProperty("glow", bone.glow());
            JsonArray cubes = new JsonArray();
            for (int i = 0; i < bone.cubes().size(); i++) {
                Cube cube = bone.cubes().get(i);
                JsonObject c = new JsonObject();
                c.addProperty("index", i);
                c.addProperty("name", cube.name());
                c.add("from", array(cube.from()));
                c.add("size", array(cube.size()));
                if (cube.inflate() != 0) {
                    c.addProperty("inflate", cube.inflate());
                }
                // La rotation est toujours écrite, même nulle : son absence cacherait une rotation perdue.
                c.add("rotation", array(cube.rotation()));
                if (cube.rotated()) {
                    c.add("pivot", array(cube.pivot()));
                }
                if (cube.boxUv()) {
                    JsonArray uv = new JsonArray();
                    uv.add(cube.boxU());
                    uv.add(cube.boxV());
                    c.add("uv", uv);
                } else {
                    c.addProperty("uv_mode", "per_face");
                    JsonObject faces = new JsonObject();
                    cube.faces().forEach((face, uv) -> {
                        JsonArray rect = new JsonArray();
                        rect.add(McpKit.round(uv.u0()));
                        rect.add(McpKit.round(uv.v0()));
                        rect.add(McpKit.round(uv.u1()));
                        rect.add(McpKit.round(uv.v1()));
                        rect.add(uv.rotation());
                        faces.add(face.id(), rect);
                    });
                    c.add("faces", faces);
                }
                if (cube.mirror()) {
                    c.addProperty("mirror", true);
                }
                cubes.add(c);
            }
            b.add("cubes", cubes);
            bones.add(b);
        }
        out.add("bones", bones);
        JsonArray selection = new JsonArray();
        for (Sel sel : doc.selection) {
            JsonObject s = new JsonObject();
            s.addProperty("bone", sel.bone());
            if (sel.cube() >= 0) {
                s.addProperty("cube", sel.cube());
            }
            selection.add(s);
        }
        out.add("selection", selection);
        out.add("problems", array(ModelValidator.problems(doc.model())));
        out.addProperty("uv_overlap", AtelierUv.overlaps(doc.model()));
        return out;
    }

    // ---------------------------------------------------------------- vue, annulation, publication

    private static McpResult view(JsonObject args) {
        AtelierScreen screen = atelier();
        if (args.has("tab")) {
            screen.tab(List.of(TABS).indexOf(args.get("tab").getAsString()));
        }
        if (args.has("select")) {
            screen.doc().select(McpKit.sel(screen.doc(), args.getAsJsonObject("select")), false);
        }
        AtelierView.Camera camera = screen.camera();
        camera.yaw = (float) number(args, "yaw", camera.yaw);
        camera.pitch = (float) number(args, "pitch", camera.pitch);
        camera.dist = (float) number(args, "distance", camera.dist);
        if (args.has("target")) {
            Vec3 target = vec(args, "target", Vec3.ZERO);
            camera.tx = (float) target.x() / 16;
            camera.ty = (float) target.y() / 16;
            camera.tz = (float) target.z() / 16;
        }
        camera.ortho = flag(args, "orthographic", camera.ortho);
        if (args.has("wireframe")) {
            screen.wire(args.get("wireframe").getAsBoolean());
        }
        if (flag(args, "frame", false)) {
            // Tout le modèle, quelle que soit la sélection : elle est mise de côté le temps du cadrage.
            List<Sel> kept = new ArrayList<>(screen.doc().selection);
            screen.doc().selection.clear();
            screen.frame();
            screen.doc().selection.addAll(kept);
        }
        JsonObject out = new JsonObject();
        out.addProperty("tab", TABS[Math.max(0, Math.min(2, screen.tab()))]);
        out.addProperty("yaw", McpKit.round(camera.yaw));
        out.addProperty("pitch", McpKit.round(camera.pitch));
        out.addProperty("distance", McpKit.round(camera.dist));
        out.add("target", array(new Vec3(camera.tx * 16, camera.ty * 16, camera.tz * 16)));
        out.addProperty("orthographic", camera.ortho);
        return McpResult.json(out);
    }

    private static McpResult undo(JsonObject args) {
        AtelierScreen screen = atelier();
        boolean redo = flag(args, "redo", false);
        int done = 0;
        for (int i = 0; i < integer(args, "steps", 1); i++) {
            boolean ok;
            if (screen.tab() == 2) {
                ok = redo ? screen.anim().redo() : screen.anim().undo();
            } else {
                int version = screen.doc().modelVersion + screen.doc().textureVersion;
                if (redo) {
                    screen.redo();
                } else {
                    screen.undo();
                }
                ok = version != screen.doc().modelVersion + screen.doc().textureVersion;
            }
            if (!ok) {
                break;
            }
            done++;
        }
        JsonObject out = new JsonObject();
        out.addProperty(redo ? "redone" : "undone", done);
        out.addProperty("undo_steps", screen.tab() == 2 ? screen.anim().undoSize() : screen.doc().undoSize());
        return McpResult.json(out);
    }

}
