package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierAnim;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.atelier.AtelierListScreen;
import com.arcadia.dungeon.client.atelier.AtelierNewScreen;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.anim.BbAnim;
import com.arcadia.dungeon.core.anim.BedrockAnim;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.model.BbModel;
import com.arcadia.dungeon.core.model.BedrockGeo;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelValidator;
import com.arcadia.dungeon.net.ModelHistoryAsk;
import com.arcadia.dungeon.net.ModelHistoryList;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.arcadia.dungeon.client.mcp.McpKit.NAME;
import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.readable;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;
import static com.arcadia.dungeon.client.mcp.McpKit.string;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils d'échange et de gestion des modèles : copier, coller, dupliquer, symétrie ; UV par face ; import et export
 * ({@code .bbmodel}, Bedrock) dont le contenu voyage dans l'appel, jamais par un chemin de fichier ; copie d'un
 * modèle ; historique des versions du serveur et restauration. Le contenu importé est relu par les lecteurs
 * stricts de {@code core} puis validé comme un modèle saisi à la main.
 */
final class AtelierFileTools {

    /**
     * Contenu importé dans un seul appel, en caractères. Le corps de requête du serveur HTTP est borné en octets
     * ({@value #MAX_BODY}), une fois le contenu échappé en JSON : la description de l'outil le dit.
     */
    private static final int MAX_IMPORT = 250_000;
    private static final int MAX_BODY = com.arcadia.dungeon.core.mcp.McpHttpServer.MAX_BODY;
    /** Contenu exporté : au-delà, l'outil refuse plutôt que de rendre une réponse énorme. */
    private static final int MAX_EXPORT = 1_500_000;
    private static final String[] FACES = {"north", "east", "south", "west", "up", "down"};

    private AtelierFileTools() {}

    static List<McpTool> all() {
        return List.of(
                tool("atelier_clipboard", "Copy, paste and duplicate in the open model, and X symmetry. 'copy' takes"
                        + " the cubes of the selection (a selected bone gives all its cubes); 'paste' adds them to"
                        + " the bone of the first selected element; 'duplicate' copies the selected cubes or bones"
                        + " in place (bones with their children, under a free name); 'symmetry' switches mirrored"
                        + " editing on or off: with it, moving or editing a bone named *_r or *_l applies the"
                        + " mirrored change to its twin. 'select' sets the selection first. Example: {op:"
                        + "'duplicate', select:[{bone:'arm_r'}]}.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "copy", "paste", "duplicate", "symmetry"))
                        .opt("select", McpSchema.array("Elements to select before the operation.",
                                McpSchema.object().req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                                        .opt("cube", McpSchema.integer("Cube index; omit for the bone.", 0,
                                                ModelLimits.MAX_CUBES)), 1, 64))
                        .opt("on", McpSchema.bool("symmetry: true or false (default: toggle).")), false,
                        AtelierFileTools::clipboard),
                tool("atelier_face_uv", "Per-face UV of one cube. mode 'faces' turns the box UV into six"
                        + " independent rectangles (same pixels), mode 'box' goes back to one box origin. With"
                        + " 'face': 'uv' sets its rectangle [u0, v0, u1, v1] in texture pixels (u1 < u0 or v1 < v0"
                        + " flips it), 'rotation' turns it by 0, 90, 180 or 270 degrees, 'enabled' false hides the"
                        + " face (not drawn), true shows it again. Publishing a per-face model needs the server"
                        + " option allowFaceUvModels. Example: {bone:'head', cube:0, mode:'faces', face:'north',"
                        + " uv:[8, 8, 16, 16]}.", McpSchema.object()
                        .req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                        .req("cube", McpSchema.integer("Cube index in that bone (see atelier_tree).", 0,
                                ModelLimits.MAX_CUBES))
                        .opt("mode", McpSchema.choice("UV mode of the cube.", "box", "faces"))
                        .opt("face", McpSchema.choice("Face to edit.", FACES))
                        .opt("uv", McpSchema.array("Rectangle [u0, v0, u1, v1] in texture pixels.",
                                McpSchema.number("", 0, ModelLimits.MAX_TEXTURE), 4, 4))
                        .opt("rotation", McpSchema.integer("0, 90, 180 or 270.", 0, 270))
                        .opt("enabled", McpSchema.bool("false hides the face, true shows it.")), false,
                        AtelierFileTools::faceUv),
                new McpTool("atelier_import", "Imports file content into the open model; the content travels in"
                        + " the call (at most " + MAX_IMPORT + " characters, and the whole request at most " + MAX_BODY
                        + " bytes of UTF-8 once the content is escaped as a JSON string: quotes, line breaks and"
                        + " non-ASCII characters count for more than one byte, so pretty-printed or heavily escaped"
                        + " content is refused with a 413 well under the character limit; larger content, up to "
                        + BedrockAnim.MAX_FILE_BYTES + " bytes of UTF-8, goes through atelier_import_chunk), no file"
                        + " path is read. 'bbmodel' (Blockbench"
                        + " project, embedded texture kept when its size matches) and 'geo' (Bedrock .geo.json"
                        + " 1.12.0 or 1.8.0, no texture) replace the geometry in one undo step; 'bbmodel_animation'"
                        + " and 'bedrock_animation' (.animation.json 1.8.0, constants only, no Molang) turn the"
                        + " animations whose name is a state of the model into clips being edited. Create free"
                        + " states with atelier_state before importing animations under new names.",
                        McpSchema.object()
                                .req("format", McpSchema.choice("Format of the content.", "bbmodel", "geo",
                                        "bbmodel_animation", "bedrock_animation"))
                                .req("content", McpSchema.string("The whole file as text (JSON).", MAX_IMPORT))
                                .build(), false, AtelierFileTools::importContent),
                tool("atelier_export", "Returns the open model as file content (text), without writing any file:"
                        + " 'model_json' (the mod's own format), 'bbmodel' (Blockbench project with the texture"
                        + " embedded), 'bbmodel_animated' (same, plus the clips), 'geo' (Bedrock .geo.json 1.12.0),"
                        + " 'bedrock_animation' (.animation.json 1.8.0), 'clip_json' (the clip being edited, the"
                        + " mod's format). Lost in Bedrock exports: glowing bones, cube names, free curve handles,"
                        + " shakes and markers; layers are flattened. Refused above 1.5 million characters.",
                        McpSchema.object().req("format", McpSchema.choice("Format wanted.", "model_json", "bbmodel",
                                "bbmodel_animated", "geo", "bedrock_animation", "clip_json"))
                                .opt(ExportOptions.BEZIER, ExportOptions.bezier()), true, AtelierFileTools::export),
                tool("atelier_duplicate_model", "Creates a new custom model (local draft, opened in the editor) as a"
                        + " copy of an existing one, geometry and texture, through the 'New model' wizard. The"
                        + " Atelier or its model list must be open. Clips are not copied: export them with"
                        + " atelier_export and import them into the copy.", McpSchema.object()
                        .req("source", McpSchema.pattern("Model to copy (see atelier_list).", 48, NAME))
                        .req("id", McpSchema.pattern("Id of the copy: lowercase letters, digits, underscore.",
                                ModelLimits.MAX_CUSTOM_ID, "[a-z0-9_]{1," + ModelLimits.MAX_CUSTOM_ID + "}"))
                        .opt("name", McpSchema.string("Display name.", ModelLimits.MAX_LABEL)), false,
                        AtelierFileTools::duplicate),
                new McpTool("atelier_history", "Lists the previous published versions of the open model kept by"
                        + " the game server, newest first (at most " + ModelHistoryList.MAX + "), as names"
                        + " '<time in ms>-<revision>' to give to atelier_restore.", McpSchema.object().build(),
                        true, AtelierHistoryTools::history),
                new McpTool("atelier_restore", "Destructive. Puts a previous published version of the open model"
                        + " back in place on the game server, for every player, then reloads the editor on it."
                        + " Unpublished changes of the open model are lost: refused unless discard_changes is"
                        + " true. The version replaced joins the history.", McpSchema.object()
                        .req("version", McpSchema.pattern("Version name from atelier_history.",
                                ModelHistoryAsk.MAX_STAMP, "[0-9A-Za-z_.-]{1," + ModelHistoryAsk.MAX_STAMP + "}"))
                        .opt("discard_changes", McpSchema.bool("Accept losing unpublished changes.")).build(),
                        false, true, AtelierHistoryTools::restore));
    }

    // ---------------------------------------------------------------- copier, coller, symétrie

    private static McpResult clipboard(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        if (args.has("select")) {
            boolean first = true;
            for (JsonElement element : args.getAsJsonArray("select")) {
                doc.select(McpKit.sel(doc, element.getAsJsonObject()), !first);
                first = false;
            }
        }
        String op = args.get("op").getAsString();
        JsonObject out = new JsonObject();
        if (op.equals("symmetry")) {
            doc.mirrorX = flag(args, "on", !doc.mirrorX);
        } else if (doc.selection.isEmpty()) {
            throw fail("Nothing is selected: give 'select'.");
        } else if (op.equals("copy")) {
            int copied = doc.copy();
            if (copied == 0) {
                throw fail("The selection holds no cube.");
            }
            out.addProperty("copied", copied);
        } else {
            int before = doc.model().cubeCount() + doc.model().bones().size();
            doc.label("MCP");
            try {
                if (op.equals("paste")) {
                    doc.paste();
                } else {
                    doc.duplicate();
                }
            } finally {
                doc.label("");
            }
            if (doc.model().cubeCount() + doc.model().bones().size() == before) {
                throw fail(op.equals("paste") ? "Nothing pasted: copy first, and stay under "
                        + ModelLimits.MAX_CUBES + " cubes." : "Nothing duplicated: the limits would be passed.");
            }
            AtelierTreeTools.rollbackIfInvalid(doc);
        }
        out.addProperty("symmetry", doc.mirrorX);
        out.addProperty("cube_count", doc.model().cubeCount());
        out.addProperty("bone_count", doc.model().bones().size());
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
        return McpResult.json(out);
    }

    // ---------------------------------------------------------------- UV par face

    private static McpResult faceUv(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        Sel sel = McpKit.sel(doc, args);
        if (args.has("mode")) {
            boolean faces = args.get("mode").getAsString().equals("faces");
            if (doc.cube(sel).boxUv() == faces) {
                doc.select(sel, false);
                screen.uvFaceMode(faces);
                AtelierTreeTools.rollbackIfInvalid(doc);
            }
        }
        if (args.has("face")) {
            Cube cube = doc.cube(sel);
            if (cube.boxUv()) {
                throw fail("This cube uses box UV: call with mode 'faces' first.");
            }
            Face face = Face.byId(args.get("face").getAsString());
            Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
            faces.putAll(cube.faces());
            FaceUv old = faces.get(face);
            if (args.has("enabled") && !args.get("enabled").getAsBoolean()) {
                faces.remove(face);
            } else {
                if (old == null && !args.has("uv")) {
                    throw fail("This face is hidden: give 'uv' to show it again.");
                }
                double[] r = old == null ? new double[4] : new double[] {old.u0(), old.v0(), old.u1(), old.v1()};
                if (args.has("uv")) {
                    JsonArray uv = args.getAsJsonArray("uv");
                    for (int i = 0; i < 4; i++) {
                        r[i] = uv.get(i).getAsDouble();
                    }
                }
                int rotation = McpKit.integer(args, "rotation", old == null ? 0 : old.rotation());
                if (rotation % 90 != 0) {
                    throw fail("rotation must be 0, 90, 180 or 270.");
                }
                if (Math.max(r[0], r[2]) > doc.width() || Math.max(r[1], r[3]) > doc.height()) {
                    throw fail("The rectangle leaves the " + doc.width() + "x" + doc.height() + " texture.");
                }
                faces.put(face, new FaceUv(r[0], r[1], r[2], r[3], rotation));
            }
            Cube next = new Cube(cube.name(), cube.from(), cube.size(), cube.inflate(), cube.pivot(),
                    cube.rotation(), cube.mirror(), -1, -1, faces);
            List<Bone> bones = new ArrayList<>();
            for (Bone bone : doc.model().bones()) {
                if (bone.name().equals(sel.bone())) {
                    List<Cube> cubes = new ArrayList<>(bone.cubes());
                    cubes.set(sel.cube(), next);
                    bone = new Bone(bone.name(), bone.parent(), bone.pivot(), bone.rotation(), bone.glow(),
                            bone.visible(), cubes);
                }
                bones.add(bone);
            }
            AtelierTreeTools.apply(doc, bones, sel);
        } else if (!args.has("mode")) {
            throw fail("Give 'mode', or 'face' with uv, rotation or enabled.");
        }
        // Le cube tel que le rend atelier_tree.
        for (JsonElement bone : AtelierTools.tree(screen).getAsJsonArray("bones")) {
            if (bone.getAsJsonObject().get("name").getAsString().equals(sel.bone())) {
                JsonObject out = bone.getAsJsonObject().getAsJsonArray("cubes").get(sel.cube()).getAsJsonObject();
                out.addProperty("bone", sel.bone());
                return McpResult.json(out);
            }
        }
        throw fail("Cube not found after the change.");
    }

    // ---------------------------------------------------------------- import, export

    private static String reason(RuntimeException e) {
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    /** Le contenu est lu hors du thread client (lecteurs stricts et bornés de core), puis appliqué sur ce thread. */
    private static McpResult importContent(JsonObject args) {
        return importText(args.get("format").getAsString(), args.get("content").getAsString());
    }

    /** Import d'un contenu (appel direct ou envoi par morceaux validé) : relu hors du thread client, posé dessus. */
    static McpResult importText(String format, String content) {
        // Même plafond que les fichiers du dossier d'import, en octets, quel que soit le chemin d'arrivée.
        if (content.length() > BedrockAnim.MAX_FILE_BYTES || utf8Length(content) > BedrockAnim.MAX_FILE_BYTES) {
            throw fail("Content refused: more than " + BedrockAnim.MAX_FILE_BYTES + " bytes of UTF-8.");
        }
        if (format.endsWith("animation")) {
            Map<String, AnimClip> clips;
            try {
                clips = format.startsWith("bedrock") ? BedrockAnim.read(content) : BbAnim.read(content);
            } catch (RuntimeException e) {
                throw fail("Content refused: " + reason(e));
            }
            return client(() -> {
                AtelierScreen screen = atelier();
                AtelierAnim anim = screen.anim();
                screen.tab(2);
                int imported = anim.importClips(clips);
                if (imported == 0) {
                    throw fail("No animation imported. Names found: " + clips.keySet() + "; states of this model: "
                            + anim.states() + ". An animation is imported when its name is a state of the model"
                            + " (create free states with atelier_state) and it passes the clip limits.");
                }
                JsonObject out = AtelierAnimTools.clips(screen);
                out.addProperty("imported", imported);
                out.add("found", McpKit.array(List.copyOf(clips.keySet())));
                return McpResult.json(out);
            });
        }
        ModelDefinition model;
        byte[] texture = null;
        try {
            if (format.equals("geo")) {
                model = BedrockGeo.read(content).model();
            } else {
                BbModel.Imported imported = BbModel.read(content);
                model = imported.model();
                texture = imported.texture();
            }
        } catch (RuntimeException e) {
            throw fail("Content refused: " + reason(e));
        }
        List<String> problems = ModelValidator.problems(model);
        if (!problems.isEmpty()) {
            throw fail("Content refused, the model is invalid: " + String.join("; ", problems.subList(0,
                    Math.min(4, problems.size()))));
        }
        byte[] png = texture;
        return client(() -> {
            AtelierScreen screen = atelier();
            AtelierDoc doc = screen.doc();
            // Dimensions lues dans l'en-tête du PNG avant tout décodage : seule une texture de la taille du
            // modèle (donc bornée) est décodée.
            int[] size = png == null ? null : ModelLimits.pngSize(png);
            boolean fits = size != null && size[0] == model.textureWidth() && size[1] == model.textureHeight();
            int[] pixels = fits ? AtelierView.pixels(png, model.textureWidth(), model.textureHeight()) : null;
            boolean kept = pixels != null;
            if (pixels == null) {
                // Texture non embarquée ou d'une autre taille : image vide aux dimensions du modèle.
                pixels = new int[model.textureWidth() * model.textureHeight()];
            }
            doc.label("MCP");
            try {
                doc.replace(model, pixels);
            } finally {
                doc.label("");
            }
            JsonObject out = AtelierTools.tree(screen);
            out.addProperty("texture_imported", kept);
            return McpResult.json(out);
        });
    }

    /** Taille du texte en UTF-8, sans le copier. */
    private static int utf8Length(String text) {
        int bytes = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x80) {
                bytes++;
            } else if (c < 0x800) {
                bytes += 2;
            } else if (Character.isHighSurrogate(c) && i + 1 < text.length()
                    && Character.isLowSurrogate(text.charAt(i + 1))) {
                bytes += 4;
                i++;
            } else {
                bytes += 3;
            }
        }
        return bytes;
    }

    private static McpResult export(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        AtelierAnim anim = screen.anim();
        String format = args.get("format").getAsString();
        byte[] png = AtelierView.png(doc.pixels(), doc.width(), doc.height());
        String content, file;
        List<String> notes = new java.util.ArrayList<>();
        switch (format) {
            case "model_json" -> {
                content = ModelJson.write(doc.model(), doc.displayName);
                file = doc.id + ".json";
            }
            case "bbmodel" -> {
                content = BbModel.write(doc.id, doc.model(), png);
                file = doc.id + ".bbmodel";
            }
            case "bbmodel_animated" -> {
                content = BbAnim.attach(BbModel.write(doc.id, doc.model(), png), doc.id, anim.clips());
                file = doc.id + "-anim.bbmodel";
            }
            case "geo" -> {
                content = BedrockGeo.write(doc.id, doc.model());
                file = doc.id + ".geo.json";
            }
            case "bedrock_animation" -> {
                content = BedrockAnim.write(doc.id, anim.clips(), ExportOptions.bezier(args), notes);
                file = doc.id + ".animation.json";
            }
            default -> {
                if (anim.clip() == null || anim.state().isEmpty()) {
                    throw fail("No clip is being edited. Call atelier_clip with a state first.");
                }
                content = AnimJson.write(anim.clip());
                file = doc.id + "-" + anim.state() + ".json";
            }
        }
        if (content.length() > MAX_EXPORT) {
            throw fail("The " + format + " export is " + content.length() + " characters, above the "
                    + MAX_EXPORT + " limit. Use the editor's File > Export instead.");
        }
        JsonObject out = new JsonObject();
        out.addProperty("format", format);
        out.addProperty("file_name", file);
        out.addProperty("characters", content.length());
        if (format.contains("anim")) {
            out.add("clips", McpKit.array(List.copyOf(anim.clips().keySet())));
        }
        if (!notes.isEmpty()) {
            // Plafond de cuisson atteint sur un canal : la courbe exportée ne suit plus la tolérance demandée.
            out.addProperty("warning", "Bake ceiling reached (" + com.arcadia.dungeon.core.anim.BezierBake.MAX_ADDED
                    + " added keys per channel): these curves are only approximated in the export. Raise the"
                    + " tolerance or shorten the clip.");
            out.add("approximated", McpKit.array(notes.subList(0, Math.min(16, notes.size()))));
        }
        out.addProperty("content", content);
        return McpResult.json(out);
    }

    // ---------------------------------------------------------------- copie d'un modèle

    private static McpResult duplicate(JsonObject args) {
        Screen from = mc().screen;
        if (!(from instanceof AtelierScreen) && !(from instanceof AtelierListScreen)) {
            throw fail("Open the Atelier first: call atelier_open without id.");
        }
        AtelierNewScreen wizard = new AtelierNewScreen(from instanceof AtelierScreen s ? s.doc().id : "");
        mc().setScreen(wizard);
        wizard.type(args.get("id").getAsString(), false);
        wizard.type(string(args, "name", ""), true);
        int[] r = wizard.rect("start.duplicate");
        wizard.mouseClicked(r[0] + r[2] / 2.0, r[1] + r[3] / 2.0, 0);
        String source = args.get("source").getAsString();
        String problem = wizard.pickSource(source) ? wizard.problem() : "unknown source '" + source
                + "' (see atelier_list)";
        if (problem.isEmpty()) {
            wizard.create();
        }
        if (!(mc().screen instanceof AtelierScreen made)) {
            String failure = wizard.failure();
            mc().setScreen(from);
            throw fail("Model not copied: " + (problem.isEmpty() ? readable(failure) : readable("arcadia_dungeon.atelier.new.", problem, "")) + ".");
        }
        return McpResult.json(AtelierTools.tree(made));
    }

}
