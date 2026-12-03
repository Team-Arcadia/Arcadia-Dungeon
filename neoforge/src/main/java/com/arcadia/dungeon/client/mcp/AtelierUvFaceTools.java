package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierUvTools;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.UvLayout;
import com.arcadia.dungeon.core.model.UvLayout.Island;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Locale;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.number;
import static com.arcadia.dungeon.client.mcp.McpKit.string;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils MCP du dépliage UV à la main : placer chaque face de chaque cube (déplacer, redimensionner, tourner,
 * retourner, accrocher, aligner, répartir, coller un placement, UV boîte ou par face, densité, dépliage d'une
 * sélection, verrou), puis vérifier chevauchements et densités de texels.
 */
final class AtelierUvFaceTools {

    private static final String FACE_KEY = "[a-z0-9_]{1,48}/[0-9]{1,4}/(north|east|south|west|up|down)";

    private AtelierUvFaceTools() {}

    static List<McpTool> all() {
        return List.of(
                tool("atelier_uv_face", "Hand UV unwrapping of the open model. Faces are named 'bone/cube/face'"
                        + " (face north|east|south|west|up|down; atelier_uv_check lists them). 'select' chooses faces;"
                        + " the other ops act on the given faces (or the current choice): 'move' (du, dv texels),"
                        + " 'set' (rect [u0, v0, u1, v1]), 'resize' (width, height), 'rotate' (quarters, +"
                        + " clockwise), 'flip' (horizontal), 'snap' (to pixel and other islands), 'align'"
                        + " (left|right|top|bottom|hcenter|vcenter), 'distribute' (horizontal), 'copy'/'paste' a"
                        + " placement, 'density' (texels per model pixel, 0 = median), 'box' (toggle box UV and"
                        + " per-face UV of their cubes), 'unwrap' (re-place their cubes in free space, pixels"
                        + " follow), 'lock'/'unlock' (pack leaves locked islands in place). move_pixels makes"
                        + " pixels follow 'move'. A box-UV cube becomes per-face when one of its faces is edited.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "select", "move", "set", "resize", "rotate",
                                        "flip", "snap", "align", "distribute", "copy", "paste", "density", "box",
                                        "unwrap", "lock", "unlock"))
                                .opt("faces", McpSchema.array("Faces 'bone/cube/face'.", McpSchema.pattern("", 64,
                                        FACE_KEY), 1, ModelLimits.MAX_CUBES * 6))
                                .opt("du", McpSchema.number("move: texels right.", -512, 512))
                                .opt("dv", McpSchema.number("move: texels down.", -512, 512))
                                .opt("rect", McpSchema.array("set: [u0, v0, u1, v1] in texels.", McpSchema.number("",
                                        -512, 1024), 4, 4))
                                .opt("width", McpSchema.number("resize: width.", 0, 512))
                                .opt("height", McpSchema.number("resize: height.", 0, 512))
                                .opt("quarters", McpSchema.integer("rotate: quarter turns.", -3, 3))
                                .opt("horizontal", McpSchema.bool("flip/distribute: horizontal (default true)."))
                                .opt("mode", McpSchema.choice("align: edge.", "left", "right", "top", "bottom",
                                        "hcenter", "vcenter"))
                                .opt("density", McpSchema.number("density: texels per model pixel.", 0, 64))
                                .opt("move_pixels", McpSchema.bool("move: pixels follow the islands.")), false,
                        AtelierUvFaceTools::face),
                tool("atelier_uv_check", "UV check of the open model: every face island (bone/cube/face, rect,"
                        + " texel density, deviation from the median), overlapping pairs, locked cubes. checker"
                        + " true/false shows a test checker on the model instead of the texture (texture untouched).",
                        McpSchema.object()
                                .opt("checker", McpSchema.bool("Show (true) or hide (false) the test checker."))
                                .opt("faces", McpSchema.bool("Include the list of faces (default true).")),
                        // Pas en lecture seule : « checker » change l'affichage de l'éditeur.
                        false, AtelierUvFaceTools::check));
    }

    /** Clé interne d'une face d'après son nom public {@code os/cube/face}. */
    private static String key(String name) {
        String[] p = name.split("/");
        Face face = Face.byId(p[2]);
        return p[0] + "|" + Integer.parseInt(p[1]) + "|" + face.name();
    }

    private static String name(Island i) {
        return i.bone() + "/" + i.cube() + "/" + i.face().id();
    }

    static McpResult face(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierUvTools uv = screen.uvTools();
        if (args.has("faces")) {
            uv.faces.clear();
            java.util.Set<String> known = new java.util.HashSet<>();
            uv.islands().forEach(i -> known.add(AtelierUvTools.key(i)));
            for (JsonElement e : args.getAsJsonArray("faces")) {
                String k = key(e.getAsString());
                if (!known.contains(k)) {
                    throw fail("Unknown face '" + e.getAsString() + "' (atelier_uv_check lists the faces).");
                }
                uv.faces.add(k);
            }
        }
        if (args.has("move_pixels")) {
            uv.movePixels = flag(args, "move_pixels", false);
        }
        String op = args.get("op").getAsString();
        List<Island> before = uv.selected();
        if (before.isEmpty() && !op.equals("select") && !op.equals("box") && !op.equals("unwrap")
                && !op.startsWith("lock") && !op.equals("unlock")) {
            throw fail("No face chosen: pass 'faces'.");
        }
        boolean done = switch (op) {
            case "select" -> true;
            case "move" -> uv.moveFaces(number(args, "du", 0), number(args, "dv", 0));
            case "set" -> {
                JsonArray r = args.getAsJsonArray("rect");
                if (r == null) {
                    throw fail("'rect' is required for op 'set'.");
                }
                yield uv.editFaces("uv.move", (i, f) -> new com.arcadia.dungeon.core.model.ModelDefinition.FaceUv(
                        r.get(0).getAsDouble(), r.get(1).getAsDouble(), r.get(2).getAsDouble(),
                        r.get(3).getAsDouble(), f.rotation()));
            }
            case "resize" -> uv.resize(number(args, "width", before.get(0).width()),
                    number(args, "height", before.get(0).height()));
            case "rotate" -> uv.rotate((int) number(args, "quarters", 1));
            case "flip" -> uv.flip(flag(args, "horizontal", true));
            case "snap" -> uv.snap();
            case "align" -> uv.align(string(args, "mode", "left"));
            case "distribute" -> uv.distribute(flag(args, "horizontal", true));
            case "copy" -> {
                uv.copy();
                yield true;
            }
            case "paste" -> uv.paste();
            case "density" -> uv.density(number(args, "density", 0));
            case "box" -> uv.toggleBox();
            case "unwrap" -> uv.unwrap(uv.cubesOfSelection(), "uv.unwrap");
            default -> {
                boolean lock = op.equals("lock");
                java.util.Set<String> cubes = uv.cubesOfSelection();
                if (lock) {
                    screen.doc().uvLocked.addAll(cubes);
                } else {
                    screen.doc().uvLocked.removeAll(cubes);
                }
                yield !cubes.isEmpty();
            }
        };
        if (!done) {
            throw fail("UV operation '" + op + "' changed nothing (no room to unwrap, empty clipboard or no face).");
        }
        return check(new JsonObject());
    }

    static McpResult check(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierUvTools uv = screen.uvTools();
        if (args.has("checker")) {
            uv.checker(flag(args, "checker", false));
        }
        List<Island> islands = uv.islands();
        double median = UvLayout.medianDensity(islands);
        JsonObject out = new JsonObject();
        out.addProperty("texture_width", screen.doc().width());
        out.addProperty("texture_height", screen.doc().height());
        out.addProperty("median_density", Math.round(median * 1000) / 1000.0);
        if (flag(args, "faces", true)) {
            JsonArray faces = new JsonArray();
            for (Island i : islands) {
                JsonObject f = new JsonObject();
                f.addProperty("face", name(i));
                JsonArray rect = new JsonArray();
                rect.add(i.u0());
                rect.add(i.v0());
                rect.add(i.u1());
                rect.add(i.v1());
                f.add("rect", rect);
                f.addProperty("rotation", i.rotation());
                f.addProperty("density", Math.round(i.density() * 1000) / 1000.0);
                f.addProperty("deviation", String.format(Locale.ROOT, "%+.0f%%", 100 * UvLayout.deviation(i, median)));
                f.addProperty("selected", uv.faces.contains(AtelierUvTools.key(i)));
                faces.add(f);
            }
            out.add("faces", faces);
        }
        JsonArray overlaps = new JsonArray();
        for (Island[] pair : UvLayout.overlaps(islands)) {
            JsonArray p = new JsonArray();
            p.add(name(pair[0]));
            p.add(name(pair[1]));
            overlaps.add(p);
        }
        out.add("overlaps", overlaps);
        JsonArray locked = new JsonArray();
        screen.doc().uvLocked.forEach(k -> locked.add(k.replace('|', '/')));
        out.add("locked", locked);
        out.addProperty("checker", AtelierView.checker);
        out.addProperty("move_pixels", uv.movePixels);
        return McpResult.json(out);
    }
}
