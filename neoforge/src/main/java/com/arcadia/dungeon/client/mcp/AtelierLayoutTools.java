package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierDock;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.ui.DockLayout;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.string;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/** Outil MCP de la disposition de l'Atelier : panneaux ancrés, en onglets, flottants ou fermés, et vue scindée. */
final class AtelierLayoutTools {

    private AtelierLayoutTools() {}

    private static final String[] OPS = {"get", "dock", "float", "close", "open", "fold", "unfold", "activate",
            "grid", "view_mode", "preset", "reset", "save", "load", "delete", "set"};

    static List<McpTool> all() {
        List<String> targets = new ArrayList<>(AtelierDock.ALL_PANELS);
        targets.add(DockLayout.VIEW);
        targets.add(DockLayout.ROOT);
        return List.of(tool("atelier_layout", "Reads or changes the Atelier panel layout of the current mode (each"
                        + " mode model|paint|animate has its own, kept between sessions). Panels: textures, plank (UV"
                        + " sheet, or Paint/Layers), element, color, structure (outliner, or Adjust in the image"
                        + " editor), animations, keyframe, timeline, history; each mode has only some of them. 'dock'"
                        + " puts a panel left|right|top|bottom of a target (a docked panel, 'view' = the central view,"
                        + " 'root' = the window edges) or as a 'tab' in a panel's stack; 'float' detaches it (rect"
                        + " [x, y, w, h] in GUI pixels, kept on screen); 'close'/'open' (reopens where it was);"
                        + " 'fold'/'unfold'; 'activate' shows a tab. 'grid' splits the central view (1, 2h, 2v, 3, 4);"
                        + " 'view_mode' sets a view to perspective|front|side|top|image (image: the texture in paint"
                        + " mode, the UV sheet in model mode). 'preset' blockbench|paint_wide|animation, 'reset',"
                        + " 'save'/'load'/'delete' a named layout, 'set' a layout text read from 'get'. Every op"
                        + " returns the layout: panels with state (docked, floating, closed), rectangles, stacks,"
                        + " views and named layouts.",
                McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", OPS))
                        .opt("tab", McpSchema.choice("Switch the editor to this mode first.", AtelierTools.TABS))
                        .opt("panel", McpSchema.choice("Panel.", AtelierDock.ALL_PANELS.toArray(String[]::new)))
                        .opt("target", McpSchema.choice("dock: panel, 'view' or 'root'.", targets.toArray(String[]::new)))
                        .opt("zone", McpSchema.choice("dock: side of the target, or tab.", "left", "right", "top",
                                "bottom", "tab"))
                        .opt("rect", McpSchema.array("float: [x, y, w, h] in GUI pixels.", McpSchema.integer("",
                                -10000, 10000), 4, 4))
                        .opt("grid", McpSchema.choice("grid: number and arrangement of views.",
                                DockLayout.GRIDS.toArray(String[]::new)))
                        .opt("slot", McpSchema.integer("view_mode: view index 0 to 3.", 0, 3))
                        .opt("mode", McpSchema.choice("view_mode: mode of the view.",
                                DockLayout.VIEW_MODES.toArray(String[]::new)))
                        .opt("preset", McpSchema.choice("preset: name.", AtelierDock.PRESETS.toArray(String[]::new)))
                        .opt("name", McpSchema.pattern("save/load/delete: layout name.", 32, AtelierDock.NAME))
                        .opt("text", McpSchema.string("set: layout text from 'get'.", DockLayout.MAX_TEXT)),
                false, AtelierLayoutTools::layout));
    }

    static McpResult layout(JsonObject args) {
        AtelierScreen screen = atelier();
        if (args.has("tab")) {
            screen.tab(List.of(AtelierTools.TABS).indexOf(args.get("tab").getAsString()));
        }
        AtelierDock dock = screen.dock();
        String op = args.get("op").getAsString();
        String panel = string(args, "panel", null);
        if (panel != null && !AtelierDock.panels(screen.tab()).contains(panel)) {
            throw fail("Panel '" + panel + "' does not exist in the " + AtelierTools.TABS[screen.tab()] + " mode; it has: "
                    + AtelierDock.panels(screen.tab()) + ".");
        }
        boolean ok = switch (op) {
            case "get" -> true;
            case "dock" -> dock.dock(need(panel, "panel"), need(string(args, "target", null), "target"),
                    need(string(args, "zone", null), "zone"));
            case "float" -> {
                if (!args.has("rect")) {
                    yield dock.floatPanel(need(panel, "panel"));
                }
                JsonArray r = args.getAsJsonArray("rect");
                yield dock.floatPanel(need(panel, "panel"), r.get(0).getAsInt(), r.get(1).getAsInt(),
                        r.get(2).getAsInt(), r.get(3).getAsInt());
            }
            case "close" -> dock.close(need(panel, "panel"));
            case "open" -> dock.open(need(panel, "panel"));
            case "fold", "unfold" -> dock.fold(need(panel, "panel"), op.equals("fold"));
            case "activate" -> dock.activate(need(panel, "panel"));
            case "grid" -> dock.grid(need(string(args, "grid", null), "grid"));
            case "view_mode" -> {
                int slot = integer(args, "slot", 0);
                if (slot >= dock.current().viewCount()) {
                    throw fail("View " + slot + " does not exist: the grid '" + dock.current().grid() + "' has "
                            + dock.current().viewCount() + " view(s).");
                }
                yield dock.viewMode(slot, need(string(args, "mode", null), "mode"));
            }
            case "preset" -> dock.applyPreset(need(string(args, "preset", null), "preset"));
            case "reset" -> dock.reset();
            case "save" -> dock.saveNamed(need(string(args, "name", null), "name"));
            case "load" -> dock.loadNamed(need(string(args, "name", null), "name"));
            case "delete" -> dock.deleteNamed(need(string(args, "name", null), "name"));
            case "set" -> dock.applyText(need(string(args, "text", null), "text"));
            default -> throw fail("Unknown op '" + op + "'.");
        };
        if (!ok) {
            throw fail("The layout refused '" + op + "' (closed panel, floating target, tab on the view or the edges,"
                    + " unknown or full named layouts, or invalid text). Nothing changed; read op 'get'.");
        }
        return McpResult.json(state(screen));
    }

    private static String need(String value, String key) {
        if (value == null) {
            throw fail("'" + key + "' is required for this op.");
        }
        return value;
    }

    /** État lisible : panneaux du mode, piles, vues, dispositions nommées et texte de la disposition. */
    static JsonObject state(AtelierScreen screen) {
        screen.relayout();
        AtelierDock dock = screen.dock();
        DockLayout d = dock.current();
        JsonObject out = new JsonObject();
        out.addProperty("tab", AtelierTools.TABS[Math.max(0, Math.min(2, screen.tab()))]);
        JsonArray panels = new JsonArray();
        for (String id : AtelierDock.panels(screen.tab())) {
            JsonObject p = new JsonObject();
            p.addProperty("panel", id);
            p.addProperty("state", d.isFloating(id) ? "floating" : d.isOpen(id) ? "docked" : "closed");
            p.addProperty("shown", d.isOpen(id) && d.isShown(id));
            p.addProperty("folded", d.isFolded(id));
            if (!d.isFloating(id) && d.isOpen(id)) {
                p.add("stack", McpKit.array(d.stackmates(id)));
            }
            int[] r = screen.panelRect(id);
            if (r != null) {
                p.add("rect", ints(r));
            }
            panels.add(p);
        }
        out.add("panels", panels);
        out.addProperty("grid", d.grid());
        JsonArray views = new JsonArray();
        List<int[]> rects = screen.viewRects();
        for (int i = 0; i < rects.size(); i++) {
            JsonObject v = new JsonObject();
            v.addProperty("slot", i);
            v.addProperty("mode", d.viewMode(i));
            v.addProperty("active", screen.activeView() == i);
            v.add("rect", ints(rects.get(i)));
            views.add(v);
        }
        out.add("views", views);
        out.add("named", McpKit.array(dock.named()));
        out.add("presets", McpKit.array(AtelierDock.PRESETS));
        out.addProperty("screen_width", screen.width);
        out.addProperty("screen_height", screen.height);
        out.addProperty("text", d.save());
        return out;
    }

    private static JsonArray ints(int[] r) {
        JsonArray a = new JsonArray();
        for (int v : r) {
            a.add(v);
        }
        return a;
    }
}
