package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierAnim;
import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Screenshot;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;
import static com.arcadia.dungeon.client.mcp.McpKit.number;

/**
 * Captures de la seule vue 3D de l'Atelier : un angle, une planche de plusieurs angles, une bande d'images d'un état
 * d'animation. L'outil règle la caméra (ou la tête de lecture) sur le thread client, laisse le jeu rendre deux
 * images, découpe la vue dans la capture de la fenêtre, puis remet la caméra, la sélection, l'onglet et la lecture
 * comme ils étaient. Rien n'est rendu hors écran et aucun fichier n'est écrit.
 */
final class AtelierShotTools {

    private static final int MAX_CELLS = 16;
    private static final int MAX_BYTES = 1_500_000;
    private static final int GAP = 2;
    /** Fond entre les vignettes (ABGR opaque). */
    private static final int BACK = 0xFF140E0A;

    /** Un seul outil de capture à la fois : deux captures entremêleraient caméra, onglet et tête de lecture. */
    private static final Object SHOTS = new Object();

    private AtelierShotTools() {}

    private static McpTool.Handler alone(McpTool.Handler shot) {
        return args -> {
            synchronized (SHOTS) {
                return shot.call(args);
            }
        };
    }

    private record Cell(int w, int h, int[] pixels) {}

    /** Ce que la capture dérange et qu'elle remet en place. */
    private record Saved(float yaw, float pitch, float dist, float tx, float ty, float tz, boolean ortho, int tab,
                         List<Sel> selection, float playhead, boolean playing, String state) {}

    static List<McpTool> all() {
        McpSchema camera = McpSchema.object()
                .opt("yaw", McpSchema.number("Orbit angle in degrees (default: the current one; the editor opens"
                        + " at 205, a three-quarter front view; add 180 for the back).", -720, 720))
                .opt("pitch", McpSchema.number("Elevation in degrees, 0 = level, 89 = from above (default:"
                        + " current).", -89, 89))
                .opt("distance", McpSchema.number("Camera distance in blocks (default: fitted to the model).", 0.2,
                        64))
                .opt("orthographic", McpSchema.bool("Orthographic projection (default: current)."))
                .opt("clean", McpSchema.bool("Hide the selection and its handles during the capture (default"
                        + " true)."))
                .opt("max_width", McpSchema.integer("Maximum image width in pixels (default 640).", 160, 1280));
        return List.of(
                new McpTool("atelier_view_capture", "PNG of the 3D view of the Atelier alone (no panels), from a"
                        + " given angle, with the whole model fitted in view unless 'distance' is given. The"
                        + " editor camera is put back afterwards. Use it to check a shape; for several angles at"
                        + " once prefer atelier_view_sheet. Example: {yaw:25, pitch:15}.", camera.build(), true,
                        alone(AtelierShotTools::capture)),
                new McpTool("atelier_view_sheet", "One PNG with the 3D view of the Atelier from several angles,"
                        + " side by side (a contact sheet), the model fitted in each cell. Default: four views"
                        + " around the model (yaw 205, 295, 25, 115 at pitch 15) plus one from above. The answer"
                        + " lists each cell with its angle and its rectangle in the image. The editor camera is"
                        + " put back afterwards.", McpSchema.object()
                        .opt("angles", McpSchema.array("Views as [yaw, pitch] in degrees, in reading order.",
                                McpSchema.array("", McpSchema.number("", -720, 720), 2, 2), 1, MAX_CELLS))
                        .opt("columns", McpSchema.integer("Cells per row (default: up to 4).", 1, 8))
                        .opt("cell_width", McpSchema.integer("Width of one cell in pixels (default 320).", 96, 640))
                        .opt("orthographic", McpSchema.bool("Orthographic projection (default: current)."))
                        .opt("clean", McpSchema.bool("Hide the selection and its handles (default true)."))
                        .build(), true, alone(AtelierShotTools::sheet)),
                new McpTool("atelier_filmstrip", "One PNG with the open model posed at several moments of an"
                        + " animation state, in reading order (a strip of thumbnails), to judge a clip frame by"
                        + " frame: timing, arcs, a foot that slides. Frames are spread evenly from 'from' to 'to'"
                        + " (default: the whole clip). The answer lists the tick of each cell. Tab, playhead and"
                        + " camera are put back afterwards; the state being edited too when there was one (with none,"
                        + " the state shown stays selected). Example: {state:'walk', frames:8, yaw:115}.",
                        McpSchema.object()
                                .opt("state", McpSchema.pattern("State to show (default: the one being edited).",
                                        AnimJson.MAX_STATE_NAME, "[a-z0-9_]{1," + AnimJson.MAX_STATE_NAME + "}"))
                                .opt("frames", McpSchema.integer("Number of thumbnails (default 8).", 2, MAX_CELLS))
                                .opt("from", McpSchema.number("First tick (default 0).", 0, AnimJson.MAX_LENGTH))
                                .opt("to", McpSchema.number("Last tick (default: the clip length).", 0,
                                        AnimJson.MAX_LENGTH))
                                .opt("columns", McpSchema.integer("Cells per row (default: up to 8).", 1, 16))
                                .opt("cell_width", McpSchema.integer("Width of one cell in pixels (default 200).",
                                        96, 480))
                                .opt("yaw", McpSchema.number("Orbit angle in degrees (default: current).", -720, 720))
                                .opt("pitch", McpSchema.number("Elevation in degrees (default: current).", -89, 89))
                                .opt("clean", McpSchema.bool("Hide the selection and its handles (default true)."))
                                .build(),
                        // Pas en lecture seule : l'état montré devient l'état édité quand aucun ne l'était.
                        false, alone(AtelierShotTools::filmstrip)));
    }

    // ---------------------------------------------------------------- état de l'éditeur

    private static Saved save() {
        AtelierScreen screen = atelier();
        AtelierView.Camera c = screen.camera();
        AtelierAnim anim = screen.anim();
        return new Saved(c.yaw, c.pitch, c.dist, c.tx, c.ty, c.tz, c.ortho, screen.tab(),
                new ArrayList<>(screen.doc().selection), anim.playhead(), anim.playing(), anim.state());
    }

    /** Remet l'éditeur comme avant la capture ; sans effet s'il a été fermé entre-temps. */
    private static void restore(Saved saved, boolean animation) {
        client(() -> {
            if (!(mc().screen instanceof AtelierScreen screen)) {
                return 0;
            }
            if (animation) {
                AtelierAnim anim = screen.anim();
                if (!saved.state.isEmpty() && !saved.state.equals(anim.state()) && anim.states().contains(saved.state)) {
                    anim.state(saved.state);
                }
                anim.playhead(saved.playhead);
                anim.play(saved.playing);
                screen.tab(saved.tab);
            }
            screen.bare(false);
            AtelierView.Camera c = screen.camera();
            c.yaw = saved.yaw;
            c.pitch = saved.pitch;
            c.dist = saved.dist;
            c.tx = saved.tx;
            c.ty = saved.ty;
            c.tz = saved.tz;
            c.ortho = saved.ortho;
            screen.doc().selection.clear();
            screen.doc().selection.addAll(saved.selection);
            return 0;
        });
    }

    /** Caméra de la prochaine capture : tout le modèle cadré, puis l'angle voulu (thread client). */
    private static void aim(AtelierScreen screen, Saved saved, JsonObject args, double yaw, double pitch,
                            boolean refit) {
        AtelierView.Camera c = screen.camera();
        c.ortho = flag(args, "orthographic", saved.ortho);
        c.yaw = (float) yaw;
        c.pitch = (float) pitch;
        screen.doc().selection.clear();
        if (refit) {
            screen.frameNow();
        }
        if (args.has("distance")) {
            c.dist = (float) args.get("distance").getAsDouble();
        }
        if (!flag(args, "clean", true)) {
            screen.doc().selection.addAll(saved.selection);
        }
        screen.bare(flag(args, "clean", true));
    }

    // ---------------------------------------------------------------- image

    /** Découpe la vue 3D dans la dernière image rendue et la réduit à {@code maxWidth} (thread client). */
    private static Cell grab(AtelierScreen screen, int maxWidth) {
        try (NativeImage full = Screenshot.takeScreenshot(mc().getMainRenderTarget())) {
            int[] r = screen.viewRect();
            double k = mc().getWindow().getGuiScale();
            int x = Math.max(0, Math.min(full.getWidth() - 1, (int) Math.round(r[0] * k)));
            int y = Math.max(0, Math.min(full.getHeight() - 1, (int) Math.round(r[1] * k)));
            int w = Math.max(1, Math.min(full.getWidth() - x, (int) Math.round(r[2] * k)));
            int h = Math.max(1, Math.min(full.getHeight() - y, (int) Math.round(r[3] * k)));
            double scale = Math.min(1, maxWidth / (double) w);
            int cw = Math.max(1, (int) Math.round(w * scale));
            int ch = Math.max(1, (int) Math.round(h * scale));
            try (NativeImage small = new NativeImage(cw, ch, false)) {
                full.resizeSubRectTo(x, y, w, h, small);
                int[] pixels = new int[cw * ch];
                for (int py = 0; py < ch; py++) {
                    for (int px = 0; px < cw; px++) {
                        pixels[py * cw + px] = small.getPixelRGBA(px, py) | 0xFF000000;
                    }
                }
                return new Cell(cw, ch, pixels);
            }
        }
    }

    /** Assemble les vignettes en une image ; {@code info.cells} reçoit le rectangle de chacune. */
    private static McpResult compose(List<Cell> cells, int columns, JsonObject info, JsonArray described) {
        int cw = cells.get(0).w, ch = cells.get(0).h;
        int cols = Math.max(1, Math.min(columns, cells.size()));
        int rows = (cells.size() + cols - 1) / cols;
        int width = cols * cw + (cols - 1) * GAP;
        int height = rows * ch + (rows - 1) * GAP;
        for (int i = 0; i < cells.size(); i++) {
            JsonObject cell = described.get(i).getAsJsonObject();
            cell.addProperty("x", i % cols * (cw + GAP));
            cell.addProperty("y", i / cols * (ch + GAP));
        }
        info.addProperty("width", width);
        info.addProperty("height", height);
        info.addProperty("cell_width", cw);
        info.addProperty("cell_height", ch);
        info.addProperty("columns", cols);
        info.add("cells", described);
        try (NativeImage sheet = new NativeImage(width, height, false)) {
            sheet.fillRect(0, 0, width, height, BACK);
            for (int i = 0; i < cells.size(); i++) {
                Cell cell = cells.get(i);
                int ox = i % cols * (cw + GAP), oy = i / cols * (ch + GAP);
                for (int py = 0; py < Math.min(ch, cell.h); py++) {
                    for (int px = 0; px < Math.min(cw, cell.w); px++) {
                        sheet.setPixelRGBA(ox + px, oy + py, cell.pixels[py * cell.w + px]);
                    }
                }
            }
            byte[] png = sheet.asByteArray();
            if (png.length > MAX_BYTES) {
                throw fail("The image is too large (" + png.length + " bytes): ask for fewer or smaller cells.");
            }
            return McpResult.png(png, info);
        } catch (java.io.IOException e) {
            throw fail("Image not encoded: " + e);
        }
    }

    private static JsonObject described(double yaw, double pitch) {
        JsonObject out = new JsonObject();
        out.addProperty("yaw", McpKit.round(yaw));
        out.addProperty("pitch", McpKit.round(pitch));
        return out;
    }

    // ---------------------------------------------------------------- outils

    private static McpResult capture(JsonObject args) {
        Saved saved = client(AtelierShotTools::save);
        try {
            double yaw = number(args, "yaw", saved.yaw), pitch = number(args, "pitch", saved.pitch);
            client(() -> {
                aim(atelier(), saved, args, yaw, pitch, true);
                return 0;
            });
            McpKit.frames(2);
            Cell cell = client(() -> grab(atelier(), integer(args, "max_width", 640)));
            JsonObject info = new JsonObject();
            info.addProperty("model", client(() -> atelier().doc().id));
            JsonArray cells = new JsonArray();
            cells.add(described(yaw, pitch));
            return client(() -> compose(List.of(cell), 1, info, cells));
        } finally {
            restore(saved, false);
        }
    }

    private static McpResult sheet(JsonObject args) {
        List<double[]> angles = new ArrayList<>();
        if (args.has("angles")) {
            for (JsonElement angle : args.getAsJsonArray("angles")) {
                JsonArray a = angle.getAsJsonArray();
                double pitch = a.get(1).getAsDouble();
                if (Math.abs(pitch) > 89) {
                    throw fail("pitch must be between -89 and 89.");
                }
                angles.add(new double[] {a.get(0).getAsDouble(), pitch});
            }
        } else {
            for (double[] view : new double[][] {{205, 15}, {295, 15}, {25, 15}, {115, 15}, {205, 80}}) {
                angles.add(view);
            }
        }
        int width = integer(args, "cell_width", 320);
        Saved saved = client(AtelierShotTools::save);
        try {
            List<Cell> cells = new ArrayList<>();
            JsonArray described = new JsonArray();
            for (double[] angle : angles) {
                client(() -> {
                    aim(atelier(), saved, args, angle[0], angle[1], true);
                    return 0;
                });
                McpKit.frames(2);
                cells.add(client(() -> grab(atelier(), width)));
                described.add(described(angle[0], angle[1]));
            }
            JsonObject info = new JsonObject();
            info.addProperty("model", client(() -> atelier().doc().id));
            return client(() -> compose(cells, integer(args, "columns", Math.min(4, cells.size())), info, described));
        } finally {
            restore(saved, false);
        }
    }

    private static McpResult filmstrip(JsonObject args) {
        Saved saved = client(AtelierShotTools::save);
        try {
            int length = client(() -> {
                AtelierScreen screen = atelier();
                AtelierAnim anim = screen.anim();
                if (args.has("state")) {
                    AtelierAnimTools.choose(screen, args.get("state").getAsString());
                } else if (anim.clip() == null || anim.state().isEmpty()) {
                    throw fail("No state is being edited: give 'state' (see atelier_clips).");
                } else {
                    screen.tab(2);
                }
                anim.play(false);
                aim(screen, saved, args, number(args, "yaw", saved.yaw), number(args, "pitch", saved.pitch), true);
                return anim.clip().length;
            });
            double from = number(args, "from", 0), to = Math.min(length, number(args, "to", length));
            if (from > to) {
                throw fail("'from' (" + from + ") is after 'to' (" + to + "); the clip is " + length + " ticks long.");
            }
            int frames = integer(args, "frames", 8);
            int width = integer(args, "cell_width", 200);
            List<Cell> cells = new ArrayList<>();
            JsonArray described = new JsonArray();
            for (int i = 0; i < frames; i++) {
                double tick = from + (to - from) * i / (frames - 1);
                client(() -> {
                    atelier().anim().playhead((float) tick);
                    return 0;
                });
                McpKit.frames(2);
                cells.add(client(() -> grab(atelier(), width)));
                JsonObject cell = new JsonObject();
                cell.addProperty("tick", McpKit.round(tick));
                described.add(cell);
            }
            JsonObject info = client(() -> {
                JsonObject out = new JsonObject();
                AtelierScreen screen = atelier();
                out.addProperty("model", screen.doc().id);
                out.addProperty("state", screen.anim().state());
                out.addProperty("length", length);
                out.addProperty("seconds", McpKit.round(length / 20.0));
                return out;
            });
            return client(() -> compose(cells, integer(args, "columns", Math.min(8, cells.size())), info, described));
        } finally {
            restore(saved, true);
        }
    }
}
