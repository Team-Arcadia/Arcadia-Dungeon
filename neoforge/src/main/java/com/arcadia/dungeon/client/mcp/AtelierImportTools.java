package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.mcp.McpUploads;
import com.arcadia.dungeon.core.model.BbModel;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelValidator;
import com.google.gson.JsonObject;

import java.util.Base64;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;

/**
 * Import d'une texture PNG seule (base64 dans l'appel, taille et dimensions vérifiées avant le décodage) et import
 * par morceaux : un contenu plus long que ce qu'une requête porte (256 Kio) arrive en plusieurs appels, gardé en
 * mémoire ({@link McpUploads}), puis importé d'un bloc. Aucun fichier n'est lu ni écrit.
 */
final class AtelierImportTools {

    /** Base64 d'un PNG dans un seul appel (le corps de requête est plafonné à 256 Kio). */
    static final int MAX_PNG_BASE64 = 240_000;
    /** Un morceau d'envoi. */
    static final int MAX_CHUNK = 200_000;
    /** Envoi entier : le plafond des fichiers que l'éditeur importe ({@code .bbmodel}, animations : 4 Mio). */
    static final int MAX_UPLOAD = BbModel.MAX_FILE_BYTES;
    /** Base64 du plus gros PNG accepté ({@link ModelLimits#MAX_PNG_BYTES}). */
    static final int MAX_PNG_UPLOAD = (ModelLimits.MAX_PNG_BYTES + 2) / 3 * 4;

    private static final String[] FORMATS = {"bbmodel", "geo", "bbmodel_animation", "bedrock_animation",
            "png_base64"};
    private static final McpUploads UPLOADS = new McpUploads(MAX_UPLOAD);

    private AtelierImportTools() {}

    static List<McpTool> all() {
        return List.of(
                new McpTool("atelier_texture_import", "Replaces the texture of the open model with a PNG given in"
                        + " the call as base64 (at most " + MAX_PNG_BASE64 + " characters here; a larger PNG, up to"
                        + " 512 KiB, goes through atelier_import_chunk with format 'png_base64'). The image must be"
                        + " 16 to 512 pixels per side. If its size differs from the model's texture size, it is"
                        + " refused unless resize=true, which changes the texture size of the model (refused when"
                        + " a cube's UV would fall outside). One undo step.", McpSchema.object()
                        .req("png_base64", McpSchema.string("PNG file encoded in base64 (no data: prefix).",
                                MAX_PNG_BASE64))
                        .opt("resize", McpSchema.bool("Accept a size different from the model's texture size"
                                + " (default false).")).build(), false,
                        args -> png(args.get("png_base64").getAsString(), McpKit.flag(args, "resize", false))),
                new McpTool("atelier_import_chunk", "Imports content longer than one call allows, in pieces."
                        + " 'begin' with a format opens an upload and returns its id; 'append' adds chunk number"
                        + " 'index' (0, 1, 2… in order; at most " + MAX_CHUNK + " characters each); 'commit'"
                        + " imports the whole content exactly like atelier_import (or atelier_texture_import for"
                        + " 'png_base64'); 'abort' drops it. Limits: " + MAX_UPLOAD + " characters per upload ("
                        + MAX_PNG_UPLOAD + " for png_base64) and, at commit, " + MAX_UPLOAD + " bytes of UTF-8"
                        + " (non-ASCII characters count for more than one); each call is also bounded to "
                        + com.arcadia.dungeon.core.mcp.McpHttpServer.MAX_BODY
                        + " bytes once its chunk is escaped as a JSON string, so keep chunks of heavily escaped"
                        + " content well under the character limit; " + McpUploads.MAX_OPEN + " uploads open at once,"
                        + " forgotten after 10 idle minutes. Kept in memory only.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "begin", "append", "commit", "abort"))
                        .opt("format", McpSchema.choice("begin: format of the content.", FORMATS))
                        .opt("upload", McpSchema.pattern("Upload id returned by 'begin'.", 16, "[0-9a-f]{16}"))
                        .opt("index", McpSchema.integer("append: chunk number, from 0.", 0, 10_000))
                        .opt("data", McpSchema.string("append: the next piece of the content.", MAX_CHUNK))
                        .opt("resize", McpSchema.bool("commit of png_base64: same as atelier_texture_import."))
                        .build(), false, AtelierImportTools::chunk));
    }

    // ---------------------------------------------------------------- texture

    /** Décode et vérifie le PNG hors du thread client, puis remplace la texture (une étape d'annulation). */
    static McpResult png(String base64, boolean resize) {
        byte[] png;
        try {
            png = Base64.getMimeDecoder().decode(base64.strip());
        } catch (IllegalArgumentException e) {
            throw fail("png_base64 is not valid base64.");
        }
        if (png.length > ModelLimits.MAX_PNG_BYTES) {
            throw fail("The PNG is " + png.length + " bytes; at most " + ModelLimits.MAX_PNG_BYTES + ".");
        }
        int[] size = ModelLimits.pngSize(png);
        if (size == null) {
            throw fail("Not a PNG, or larger than " + ModelLimits.MAX_TEXTURE + " pixels per side.");
        }
        if (size[0] < ModelLimits.MIN_TEXTURE || size[1] < ModelLimits.MIN_TEXTURE) {
            throw fail("The PNG is " + size[0] + "x" + size[1] + "; at least " + ModelLimits.MIN_TEXTURE
                    + " pixels per side.");
        }
        int[] pixels = AtelierView.pixels(png, size[0], size[1]);
        if (pixels == null) {
            throw fail("The PNG could not be decoded.");
        }
        return client(() -> {
            AtelierScreen screen = atelier();
            AtelierDoc doc = screen.doc();
            ModelDefinition model = doc.model();
            ModelDefinition next = model;
            if (size[0] != model.textureWidth() || size[1] != model.textureHeight()) {
                if (!resize) {
                    throw fail("The PNG is " + size[0] + "x" + size[1] + " but the model's texture is "
                            + model.textureWidth() + "x" + model.textureHeight() + ". Give resize=true to change"
                            + " the texture size of the model, or use atelier_uv first.");
                }
                next = new ModelDefinition(size[0], size[1], model.bones());
                List<String> problems = ModelValidator.problems(next);
                if (!problems.isEmpty()) {
                    throw fail("The model does not fit a " + size[0] + "x" + size[1] + " texture: "
                            + String.join("; ", problems.subList(0, Math.min(3, problems.size()))));
                }
            }
            doc.label("MCP");
            try {
                doc.replace(next, pixels);
            } finally {
                doc.label("");
            }
            JsonObject out = new JsonObject();
            out.addProperty("model", doc.id);
            out.addProperty("width", size[0]);
            out.addProperty("height", size[1]);
            out.addProperty("resized", next != model);
            out.addProperty("undo_steps", doc.undoSize());
            return McpResult.json(out);
        });
    }

    // ---------------------------------------------------------------- par morceaux

    private static McpResult chunk(JsonObject args) {
        String op = args.get("op").getAsString();
        JsonObject out = new JsonObject();
        switch (op) {
            case "begin" -> {
                if (!args.has("format")) {
                    throw fail("'format' is required for op 'begin'.");
                }
                McpUploads.Upload upload = UPLOADS.begin(args.get("format").getAsString());
                out.addProperty("upload", upload.id);
                out.addProperty("format", upload.format);
                out.addProperty("max_characters", upload.format.equals("png_base64") ? MAX_PNG_UPLOAD : MAX_UPLOAD);
                out.addProperty("max_chunk", MAX_CHUNK);
            }
            case "append" -> {
                String id = need(args, "upload", op);
                if (!args.has("index") || !args.has("data")) {
                    throw fail("'index' and 'data' are required for op 'append'.");
                }
                McpUploads.Upload upload = UPLOADS.append(id, args.get("index").getAsInt(),
                        args.get("data").getAsString());
                if (upload.format.equals("png_base64") && upload.length() > MAX_PNG_UPLOAD) {
                    UPLOADS.abort(id);
                    throw fail("A png_base64 upload holds at most " + MAX_PNG_UPLOAD + " characters; it is dropped.");
                }
                out.addProperty("upload", id);
                out.addProperty("chunks", upload.chunks());
                out.addProperty("characters", upload.length());
            }
            case "commit" -> {
                McpUploads.Upload upload = UPLOADS.commit(need(args, "upload", op));
                String text = UPLOADS.text(upload);
                if (text.isEmpty()) {
                    throw fail("Upload " + upload.id + " is empty.");
                }
                return upload.format.equals("png_base64") ? png(text, McpKit.flag(args, "resize", false))
                        : AtelierFileTools.importText(upload.format, text);
            }
            default -> {
                String id = need(args, "upload", op);
                out.addProperty("upload", id);
                out.addProperty("aborted", UPLOADS.abort(id));
            }
        }
        return McpResult.json(out);
    }

    private static String need(JsonObject args, String key, String op) {
        if (!args.has(key)) {
            throw fail("'" + key + "' is required for op '" + op + "'.");
        }
        return args.get(key).getAsString();
    }
}
