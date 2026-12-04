package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.atelier.AtelierFxFiles;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxMcpHelp;
import com.arcadia.dungeon.core.fx.FxMcpSample;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.net.FxResult;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;
import static com.arcadia.dungeon.client.mcp.McpKit.number;
import static com.arcadia.dungeon.client.mcp.McpKit.readable;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils du mode Effets au-delà de l'édition : restaurer, supprimer, motif peint, aperçu en chiffres, capture et
 * bande d'images de l'aperçu, aide du format. Mêmes gestes et mêmes paquets que l'écran.
 */
final class AtelierFxMoreTools {

    private static final int MAX_CELLS = 16;

    private AtelierFxMoreTools() {}

    /** Caméra, onglet et lecture que la capture dérange et remet. */
    private record Saved(float yaw, float pitch, float dist, float tx, float ty, float tz, boolean ortho, int tab, float time, boolean playing) {}

    static List<McpTool> all() {
        return List.of(
                tool("atelier_fx_file", "Effect files in the game folder arcadia_fx/ (no other path): list returns"
                        + " the importable names, export writes the open effect as <id>.json after a full check,"
                        + " import reads <name>.json, checks it fully (format, bounds, composition) and opens it as a"
                        + " new draft (renamed name_2... when the name is taken).",
                        McpSchema.object().req("op", McpSchema.choice("Operation.", "list", "export", "import"))
                                .opt("name", McpSchema.pattern("import: file name without .json.", 32,
                                        "[a-z0-9_]{1,32}")), false,
                        args -> {
                            String op = args.get("op").getAsString();
                            JsonObject out = new JsonObject();
                            out.addProperty("folder", AtelierFxFiles.folder().toString());
                            if (!op.equals("list")) {
                                AtelierFxFiles.Result r = op.equals("export") ? AtelierFxFiles.exportOpen(atelier())
                                        : AtelierFxFiles.importFile(McpKit.string(args, "name", ""));
                                if (!r.ok()) {
                                    throw fail(readable(r.value()));
                                }
                                out.addProperty(op.equals("export") ? "exported" : "imported", r.value());
                            }
                            JsonArray files = new JsonArray();
                            AtelierFxFiles.list().forEach(files::add);
                            out.add("files", files);
                            return McpResult.json(out);
                        }),
                tool("atelier_fx_stage", "Preview staging: a target dummy on the ground at x, z blocks from the"
                        + " caster's feet (the caster faces +z). Paths aimed at the target stretch to it and, with no"
                        + " range set, range-fitted attack zones reach it (the effect keeps facing +z). Same as"
                        + " dragging the target in the view.",
                        McpSchema.object().req("target", McpSchema.bool("Show the target."))
                                .opt("x", McpSchema.number("Blocks to the side (default: kept).", -48, 48))
                                .opt("z", McpSchema.number("Blocks ahead (default: kept, 6 at first).", -48, 48)),
                        false, args -> {
                            boolean on = args.get("target").getAsBoolean();
                            double x = number(args, "x", FxPreview.targetX());
                            double z = number(args, "z", on && !FxPreview.hasTarget() && FxPreview.targetZ() == 0
                                    ? 6 : FxPreview.targetZ());
                            FxPreview.target(on, x, z);
                            JsonObject out = new JsonObject();
                            out.addProperty("target", FxPreview.hasTarget());
                            out.addProperty("x", McpKit.round(FxPreview.targetX()));
                            out.addProperty("z", McpKit.round(FxPreview.targetZ()));
                            return McpResult.json(out);
                        }),
                tool("atelier_fx_preset", "Layer presets (docs/EFFETS.md): list returns the shipped presets"
                        + " (embers, heavy smoke, impact sparks...) and the personal ones (my:<name>); insert adds"
                        + " preset name after the selected layer (one undo step, its painted motif comes along);"
                        + " save stores the selected layer as personal preset name (a-z 0-9 _, kept in the game"
                        + " folder); delete forgets personal preset my:<name>.",
                        McpSchema.object().req("op", McpSchema.choice("Operation.", "list", "insert", "save",
                                        "delete"))
                                .opt("name", McpSchema.pattern("Preset name, my:<name> for a personal one.", 40,
                                        "(my:)?[a-z0-9_]{1,32}")), false,
                        args -> {
                            String op = args.get("op").getAsString();
                            if (op.equals("list")) {
                                return McpResult.json(AtelierFxApi.presets());
                            }
                            String problem = AtelierFxApi.preset(atelier(), op, McpKit.string(args, "name", ""));
                            if (!problem.isEmpty()) {
                                throw fail(problem);
                            }
                            JsonObject out = AtelierFxApi.presets();
                            out.add("state", AtelierFxApi.state(atelier()));
                            return McpResult.json(out);
                        }).asDestructive(),
                tool("atelier_fx_restore", "Drops the draft of the open effect and reopens its published version"
                        + " (else the shipped one). The draft's edits are lost.", McpSchema.object(), false,
                        args -> done(AtelierFxApi.restore(atelier()))).asDestructive(),
                new McpTool("atelier_fx_delete", "Deletes the open effect: drops its draft and, when it is"
                        + " published, removes it from the server (same packet as the screen, permission checked by"
                        + " the server; a shipped effect comes back). Waits for the server's answer.",
                        McpSchema.object().build(), false, AtelierFxMoreTools::delete).asDestructive(),
                tool("atelier_fx_motif", "Painted image of the selected motif, image or free particles layer:"
                        + " paint opens the image editor on it (a built-in sprite first gets a new 2x2 sheet; then"
                        + " use the atelier_paint tools), apply puts the painted motif back into the effect and"
                        + " returns to the effects tab, import sets a PNG (base64, square, side 8..128, power of two)"
                        + " as the image of an image or free particles layer, cut in cols x rows frames.",
                        McpSchema.object().req("op", McpSchema.choice("Operation.", "paint", "apply", "import"))
                                .opt("png", McpSchema.string("import: PNG in base64.", 65536))
                                .opt("cols", McpSchema.integer("import: sheet columns.", 1, 16))
                                .opt("rows", McpSchema.integer("import: sheet rows.", 1, 16)), false,
                        args -> {
                            AtelierScreen s = atelier();
                            String op = args.get("op").getAsString();
                            String problem = switch (op) {
                                case "paint" -> AtelierFxApi.paintMotif(s);
                                case "import" -> importPng(s, args);
                                default -> AtelierFxApi.applyMotif(s);
                            };
                            if (!problem.isEmpty()) {
                                throw fail(problem);
                            }
                            JsonObject out = new JsonObject();
                            out.addProperty("op", args.get("op").getAsString());
                            out.addProperty("effect", AtelierFxApi.openEffect(s));
                            return McpResult.json(out);
                        }),
                tool("atelier_fx_preview", "The effect in numbers at a moment of its life: the layer copies running"
                        + " then, their local time and progress, every animated property value and their color."
                        + " Several ticks at once with 'ticks'. Changes nothing.",
                        McpSchema.object()
                                .opt("ticks", McpSchema.array("Ages in ticks (default: the preview time).",
                                        McpSchema.number("", 0, FxEffectLimits.MAX_TICKS), 1, MAX_CELLS)),
                        true, args -> {
                            AtelierScreen s = atelier();
                            JsonArray out = new JsonArray();
                            if (args.has("ticks")) {
                                args.getAsJsonArray("ticks").forEach(t -> out.add(FxMcpSample.at(
                                        AtelierFxApi.effect(s), t.getAsFloat())));
                            } else {
                                out.add(FxMcpSample.at(AtelierFxApi.effect(s), AtelierFxApi.time(s)));
                            }
                            JsonObject result = new JsonObject();
                            result.addProperty("effect", AtelierFxApi.openEffect(s));
                            result.add("samples", out);
                            return McpResult.json(result);
                        }),
                tool("atelier_fx_help", "Reference of the effect format (docs/EFFETS.md): layer types and their"
                        + " modes, properties with bounds and defaults, easings, particle kinds, planes, tints,"
                        + " templates, binding hooks and anchors, budget limits and the usual workflow.",
                        McpSchema.object(), true, args -> McpResult.json(FxMcpHelp.describe())),
                new McpTool("atelier_fx_capture", "PNG of the effect preview in the 3D view at a given tick (paused"
                        + " there), from a given angle. Camera, tab and playback are put back afterwards.",
                        McpSchema.object()
                                .opt("tick", McpSchema.number("Preview time in ticks (default: current).", 0,
                                        FxEffectLimits.MAX_TICKS))
                                .opt("yaw", McpSchema.number("Orbit angle in degrees (default: current).", -720, 720))
                                .opt("pitch", McpSchema.number("Elevation in degrees (default: current).", -89, 89))
                                .opt("max_width", McpSchema.integer("Maximum image width (default 640).", 160, 1280))
                                .build(), true, AtelierShotTools.alone(AtelierFxMoreTools::capture)),
                new McpTool("atelier_fx_filmstrip", "One PNG with the effect preview at several moments, in reading"
                        + " order, to judge its timing. Frames are spread evenly from 'from' to 'to' (default: the"
                        + " whole timeline). The answer lists the tick of each cell. Camera, tab and playback are"
                        + " put back afterwards.",
                        McpSchema.object()
                                .opt("frames", McpSchema.integer("Number of thumbnails (default 8).", 2, MAX_CELLS))
                                .opt("from", McpSchema.number("First tick (default 0).", 0, FxEffectLimits.MAX_TICKS))
                                .opt("to", McpSchema.number("Last tick (default: the length).", 0,
                                        FxEffectLimits.MAX_TICKS))
                                .opt("columns", McpSchema.integer("Cells per row (default: up to 8).", 1, 16))
                                .opt("cell_width", McpSchema.integer("Width of one cell (default 200).", 96, 480))
                                .opt("yaw", McpSchema.number("Orbit angle in degrees (default: current).", -720, 720))
                                .opt("pitch", McpSchema.number("Elevation in degrees (default: current).", -89, 89))
                                .build(), false, AtelierShotTools.alone(AtelierFxMoreTools::filmstrip)));
    }

    private static McpResult done(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw fail(problem);
        }
        return McpResult.json(AtelierFxApi.state(atelier()));
    }

    private static McpResult delete(JsonObject args) {
        FxResult before = client(FxPublish::lastResult);
        String id = client(() -> AtelierFxApi.openEffect(atelier()));
        boolean published = client(() -> AtelierFxApi.published(id));
        String problem = client(() -> AtelierFxApi.delete(atelier()));
        if (!problem.isEmpty()) {
            throw fail(problem);
        }
        JsonObject out = new JsonObject();
        out.addProperty("deleted", id);
        if (published) {
            if (!McpKit.await(8000, () -> FxPublish.lastResult() != before)) {
                throw fail("The draft is gone but the game server did not answer the removal within 8 s.");
            }
            FxResult result = client(FxPublish::lastResult);
            if (!result.problem().isEmpty()) {
                throw fail("The game server refused the removal: " + readable(result.problem()));
            }
        }
        out.addProperty("unpublished", published);
        return McpResult.json(out);
    }

    // ---------------------------------------------------------------- captures

    private static Saved save() {
        AtelierScreen s = atelier();
        AtelierView.Camera c = s.camera();
        return new Saved(c.yaw, c.pitch, c.dist, c.tx, c.ty, c.tz, c.ortho, s.tab(), AtelierFxApi.time(s), AtelierFxApi.playing(s));
    }

    private static void aim(Saved saved, JsonObject args) {
        AtelierScreen s = atelier();
        AtelierFxApi.showEffects(s);
        AtelierFxApi.play(s, false, null, null, null);
        AtelierView.Camera c = s.camera();
        c.yaw = (float) number(args, "yaw", saved.yaw);
        c.pitch = (float) number(args, "pitch", saved.pitch);
        c.ortho = false;
        frame(c, AtelierFxApi.effect(s));
        s.bare(true);
    }

    /**
     * Cadre la caméra sur l'effet et le mannequin (2 blocs de haut, au pied de l'origine) : boîte englobant chaque
     * calque à son plus grand (rayon, hauteur, décalages), puis la distance qui la fait tenir dans le champ de 45°.
     * Sans ça la capture garde la caméra de l'éditeur, qui peut être collée à un cube ou dedans.
     */
    static void frame(AtelierView.Camera c, com.arcadia.dungeon.core.fx.FxEffect effect) {
        float minX = -0.5f, maxX = 0.5f, minY = 0, maxY = 2, minZ = -0.5f, maxZ = 0.5f;
        if (effect != null) {
            for (com.arcadia.dungeon.core.fx.FxLayer l : effect.layers()) {
                float r = Math.min(16, Math.max(0, l.peak(com.arcadia.dungeon.core.fx.FxProp.SIZE)));
                float x = l.peak(com.arcadia.dungeon.core.fx.FxProp.X);
                float y = l.peak(com.arcadia.dungeon.core.fx.FxProp.Y);
                float z = l.peak(com.arcadia.dungeon.core.fx.FxProp.Z);
                float h = Math.max(0, l.peak(com.arcadia.dungeon.core.fx.FxProp.HEIGHT));
                minX = Math.min(minX, x - r);
                maxX = Math.max(maxX, x + r);
                minZ = Math.min(minZ, z - r);
                maxZ = Math.max(maxZ, z + r);
                minY = Math.min(minY, y - (l.plane == com.arcadia.dungeon.core.fx.FxLayer.Plane.GROUND ? 0 : r));
                maxY = Math.max(maxY, Math.min(24, y + h + (l.plane == com.arcadia.dungeon.core.fx.FxLayer.Plane.GROUND
                        ? 0.2f : r)));
            }
        }
        c.tx = (minX + maxX) / 2;
        c.ty = (minY + maxY) / 2;
        c.tz = (minZ + maxZ) / 2;
        float dx = maxX - minX, dy = maxY - minY, dz = maxZ - minZ;
        // Vue plus large que haute (~16/9) : la largeur au sol compte moins que la hauteur.
        float across = Math.max(dx, dz) / 2;
        float half = Math.max(dy / 2, across / 1.6f);
        c.dist = Math.max(1.5f, Math.min(40, half / (float) Math.tan(Math.toRadians(22.5)) * 1.1f + across * 0.3f));
    }

    private static void restore(Saved saved) {
        client(() -> {
            if (!(mc().screen instanceof AtelierScreen s)) {
                return 0;
            }
            AtelierView.Camera c = s.camera();
            c.yaw = saved.yaw;
            c.pitch = saved.pitch;
            c.dist = saved.dist;
            c.tx = saved.tx;
            c.ty = saved.ty;
            c.tz = saved.tz;
            c.ortho = saved.ortho;
            s.bare(false);
            AtelierFxApi.play(s, saved.playing, saved.time, null, null);
            s.tab(saved.tab);
            return 0;
        });
    }

    private static McpResult capture(JsonObject args) {
        Saved saved = client(AtelierFxMoreTools::save);
        try {
            float tick = (float) number(args, "tick", saved.time);
            client(() -> {
                aim(saved, args);
                AtelierFxApi.play(atelier(), false, tick, null, null);
                return 0;
            });
            McpKit.frames(3);
            AtelierShotTools.Cell cell = client(() -> AtelierShotTools.grab(atelier(), integer(args, "max_width", 640)));
            JsonObject info = new JsonObject();
            info.addProperty("effect", client(() -> AtelierFxApi.openEffect(atelier())));
            JsonArray cells = new JsonArray();
            JsonObject one = new JsonObject();
            one.addProperty("tick", McpKit.round(tick));
            cells.add(one);
            return client(() -> AtelierShotTools.compose(List.of(cell), 1, info, cells));
        } finally {
            restore(saved);
        }
    }

    private static McpResult filmstrip(JsonObject args) {
        Saved saved = client(AtelierFxMoreTools::save);
        try {
            int length = client(() -> {
                aim(saved, args);
                return AtelierFxApi.effect(atelier()).length();
            });
            double from = number(args, "from", 0), to = Math.min(length, number(args, "to", length));
            if (from > to) {
                throw fail("'from' (" + from + ") is after 'to' (" + to + "); the effect is " + length
                        + " ticks long.");
            }
            int frames = integer(args, "frames", 8);
            int width = integer(args, "cell_width", 200);
            List<AtelierShotTools.Cell> cells = new ArrayList<>();
            JsonArray described = new JsonArray();
            for (int i = 0; i < frames; i++) {
                float tick = (float) (from + (to - from) * i / (frames - 1));
                client(() -> {
                    AtelierFxApi.play(atelier(), false, tick, null, null);
                    return 0;
                });
                McpKit.frames(3);
                cells.add(client(() -> AtelierShotTools.grab(atelier(), width)));
                JsonObject cell = new JsonObject();
                cell.addProperty("tick", McpKit.round(tick));
                described.add(cell);
            }
            JsonObject info = new JsonObject();
            info.addProperty("effect", client(() -> AtelierFxApi.openEffect(atelier())));
            info.addProperty("length", length);
            info.addProperty("seconds", McpKit.round(length / 20.0));
            return client(() -> AtelierShotTools.compose(cells, integer(args, "columns", Math.min(8, cells.size())),
                    info, described));
        } finally {
            restore(saved);
        }
    }

    private static String importPng(AtelierScreen s, JsonObject args) {
        byte[] png;
        try {
            png = java.util.Base64.getDecoder().decode(McpKit.string(args, "png", ""));
        } catch (IllegalArgumentException e) {
            return "png: base64 expected";
        }
        return AtelierFxApi.importImage(s, png, McpKit.integer(args, "cols", 1), McpKit.integer(args, "rows", 1));
    }
}
