package com.arcadia.dungeon.client.creator;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.creator.CreatorPlan;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Carte du donjon vue de dessus : pièces (couleur du type, profondeur), liens d'entrée, icônes des marqueurs, portes
 * ouvertes de l'assemblage manuel. La géométrie est refaite à la réception d'un plan ou au changement de cadre, jamais à
 * l'image.
 */
final class PlanView {

    /** Couleurs par type de pièce ({@code PieceKind.ordinal()}). */
    private static final int[] KIND_COLORS = {
            Theme.HEAL, 0xFF6E7A90, 0xFF8C7BB8, Theme.COPPER, 0xFF5AA6D6, Theme.WARM, Theme.DANGER, 0xFF3A4252};
    /** Couleurs par icône ({@code CreatorPlan.ICON_*}). */
    private static final int[] ICON_COLORS = {Theme.HEAL, 0xFFE0564F, 0xFFFFC94A, 0xFFFF8A2A, 0xFFFF3B6B, 0xFF6FE3C1};
    private static final int CELL = 16;

    private int x, y, w, h;
    private int builtVersion = -1;
    private int minX, minZ;
    private float scale = 8;
    private int ox, oy;
    /** Rectangles des pièces : x1, y1, x2, y2 par pièce. */
    private int[] rooms = new int[0];
    private int[] roomColor = new int[0];
    private Component[] roomLabel = new Component[0];
    private String[] depthText = new String[0];
    private int[] links = new int[0];
    private int[] icons = new int[0];
    private int[] doors = new int[0];
    private int level = Integer.MIN_VALUE;
    private int levelsMin, levelsMax;

    void bounds(int x, int y, int w, int h) {
        if (this.x != x || this.y != y || this.w != w || this.h != h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            builtVersion = -1;
        }
    }

    /** Étage montré : tous, puis chaque étage du plan. */
    void cycleLevel() {
        if (level == Integer.MIN_VALUE) {
            level = levelsMin;
        } else if (level >= levelsMax) {
            level = Integer.MIN_VALUE;
        } else {
            level++;
        }
        builtVersion = -1;
    }

    Component levelText() {
        return level == Integer.MIN_VALUE ? Component.translatable("arcadia_dungeon.creator.level_all")
                : Component.translatable("arcadia_dungeon.creator.level", level);
    }

    private void build(CreatorPlan plan) {
        builtVersion = CreatorClient.version();
        List<CreatorPlan.Room> list = plan.rooms();
        int maxX = 1, maxZ = 1;
        minX = 0;
        minZ = 0;
        levelsMin = 0;
        levelsMax = 0;
        for (CreatorPlan.Room r : list) {
            minX = Math.min(minX, r.x());
            minZ = Math.min(minZ, r.z());
            maxX = Math.max(maxX, r.x() + r.sx());
            maxZ = Math.max(maxZ, r.z() + r.sz());
            levelsMin = Math.min(levelsMin, r.y());
            levelsMax = Math.max(levelsMax, r.y() + r.sy() - 1);
        }
        for (CreatorPlan.Door d : plan.doors()) {
            minX = Math.min(minX, d.x());
            minZ = Math.min(minZ, d.z());
            maxX = Math.max(maxX, d.x() + 1);
            maxZ = Math.max(maxZ, d.z() + 1);
        }
        int spanX = maxX - minX, spanZ = maxZ - minZ;
        scale = Math.max(3, Math.min(28, Math.min((w - 12) / (float) spanX, (h - 12) / (float) spanZ)));
        ox = x + (int) ((w - spanX * scale) / 2);
        oy = y + (int) ((h - spanZ * scale) / 2);
        int n = list.size();
        rooms = new int[n * 4];
        roomColor = new int[n];
        roomLabel = new Component[n];
        depthText = new String[n];
        links = new int[n * 4];
        for (int i = 0; i < n; i++) {
            CreatorPlan.Room r = list.get(i);
            rooms[i * 4] = px(r.x());
            rooms[i * 4 + 1] = pz(r.z());
            rooms[i * 4 + 2] = px(r.x() + r.sx());
            rooms[i * 4 + 3] = pz(r.z() + r.sz());
            int kind = r.piece() >= 0 && r.piece() < plan.pieces().size() ? plan.pieces().get(r.piece()).kind() : 1;
            boolean shown = level == Integer.MIN_VALUE || (level >= r.y() && level < r.y() + r.sy());
            int color = KIND_COLORS[Math.max(0, Math.min(KIND_COLORS.length - 1, kind))];
            roomColor[i] = shown ? color : Theme.alpha(color, 0.18f);
            String id = r.piece() >= 0 && r.piece() < plan.pieces().size() ? plan.pieces().get(r.piece()).id() : "?";
            roomLabel[i] = Component.translatable("arcadia_dungeon.creator.room_tip", id, r.depth(), r.y(),
                    r.rotation() * 90);
            depthText[i] = Integer.toString(r.depth());
        }
        for (int i = 0; i < n; i++) {
            int parent = list.get(i).parent();
            if (parent >= 0 && parent < n) {
                links[i * 4] = (rooms[parent * 4] + rooms[parent * 4 + 2]) / 2;
                links[i * 4 + 1] = (rooms[parent * 4 + 1] + rooms[parent * 4 + 3]) / 2;
                links[i * 4 + 2] = (rooms[i * 4] + rooms[i * 4 + 2]) / 2;
                links[i * 4 + 3] = (rooms[i * 4 + 1] + rooms[i * 4 + 3]) / 2;
            } else {
                links[i * 4] = Integer.MIN_VALUE;
            }
        }
        List<CreatorPlan.Icon> list2 = plan.icons();
        icons = new int[list2.size() * 3];
        int k = 0;
        for (CreatorPlan.Icon icon : list2) {
            int cellY = Math.floorDiv(icon.y(), CELL);
            if (level != Integer.MIN_VALUE && cellY != level) {
                continue;
            }
            icons[k++] = ox + (int) ((icon.x() / (float) CELL - minX) * scale);
            icons[k++] = oy + (int) ((icon.z() / (float) CELL - minZ) * scale);
            icons[k++] = icon.type();
        }
        if (k < icons.length) {
            icons = java.util.Arrays.copyOf(icons, k);
        }
        doors = new int[plan.doors().size() * 4];
        for (int i = 0; i < plan.doors().size(); i++) {
            CreatorPlan.Door d = plan.doors().get(i);
            doors[i * 4] = px(d.x());
            doors[i * 4 + 1] = pz(d.z());
            doors[i * 4 + 2] = px(d.x() + 1);
            doors[i * 4 + 3] = pz(d.z() + 1);
        }
    }

    private int px(int cellX) {
        return ox + Math.round((cellX - minX) * scale);
    }

    private int pz(int cellZ) {
        return oy + Math.round((cellZ - minZ) * scale);
    }

    void render(GuiGraphics g, Font font, CreatorPlan plan, int mouseX, int mouseY, long now) {
        Draw.glass(g, x, y, w, h, Theme.alpha(Theme.INK, 0.85f), Theme.COPPER_DIM);
        if (plan == null) {
            return;
        }
        if (builtVersion != CreatorClient.version()) {
            build(plan);
        }
        // grille légère des cellules
        int grid = Theme.alpha(Theme.COPPER, 0.06f);
        if (scale >= 6) {
            for (float gx = ox; gx < x + w - 2; gx += scale) {
                if (gx > x + 1) {
                    g.fill((int) gx, y + 1, (int) gx + 1, y + h - 1, grid);
                }
            }
            for (float gz = oy; gz < y + h - 2; gz += scale) {
                if (gz > y + 1) {
                    g.fill(x + 1, (int) gz, x + w - 1, (int) gz + 1, grid);
                }
            }
        }
        int n = roomColor.length;
        for (int i = 0; i < n; i++) {
            int x1 = rooms[i * 4], y1 = rooms[i * 4 + 1], x2 = rooms[i * 4 + 2], y2 = rooms[i * 4 + 3];
            g.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, Theme.alpha(roomColor[i], 0.35f * (roomColor[i] >>> 24) / 255f));
            g.renderOutline(x1 + 1, y1 + 1, x2 - x1 - 2, y2 - y1 - 2, roomColor[i]);
        }
        int link = Theme.alpha(Theme.WARM, 0.55f);
        for (int i = 0; i < n; i++) {
            if (links[i * 4] != Integer.MIN_VALUE) {
                line(g, links[i * 4], links[i * 4 + 1], links[i * 4 + 2], links[i * 4 + 3], link);
            }
        }
        for (int i = 0; i + 2 < icons.length; i += 3) {
            int type = Math.max(0, Math.min(ICON_COLORS.length - 1, icons[i + 2]));
            Draw.diamond(g, icons[i], icons[i + 1], scale >= 10 ? 2 : 1, ICON_COLORS[type], true);
        }
        if (scale >= 9) {
            for (int i = 0; i < n; i++) {
                g.drawString(font, depthText[i], rooms[i * 4] + 3, rooms[i * 4 + 1] + 3, Theme.TEXT_DIM, false);
            }
        }
        float pulse = 0.55f + 0.45f * (float) Math.sin(now / 180.0);
        for (int i = 0; i * 4 < doors.length; i++) {
            boolean chosen = plan.door() == i;
            int color = chosen ? Theme.WARM : Theme.alpha(Theme.COPPER, pulse);
            int x1 = doors[i * 4], y1 = doors[i * 4 + 1], x2 = doors[i * 4 + 2], y2 = doors[i * 4 + 3];
            if (chosen) {
                g.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, Theme.alpha(Theme.WARM, 0.35f));
            }
            g.renderOutline(x1 + 1, y1 + 1, x2 - x1 - 2, y2 - y1 - 2, color);
        }
        int hovered = roomAt(mouseX, mouseY);
        if (hovered >= 0 && doorAt(mouseX, mouseY) < 0) {
            g.renderOutline(rooms[hovered * 4], rooms[hovered * 4 + 1], rooms[hovered * 4 + 2] - rooms[hovered * 4],
                    rooms[hovered * 4 + 3] - rooms[hovered * 4 + 1], Theme.WARM);
            g.renderTooltip(font, roomLabel[hovered], mouseX, mouseY);
        }
    }

    int roomAt(double mx, double my) {
        for (int i = roomColor.length - 1; i >= 0; i--) {
            if (mx >= rooms[i * 4] && mx < rooms[i * 4 + 2] && my >= rooms[i * 4 + 1] && my < rooms[i * 4 + 3]) {
                return i;
            }
        }
        return -1;
    }

    int doorAt(double mx, double my) {
        for (int i = 0; i * 4 < doors.length; i++) {
            if (mx >= doors[i * 4] && mx < doors[i * 4 + 2] && my >= doors[i * 4 + 1] && my < doors[i * 4 + 3]) {
                return i;
            }
        }
        return -1;
    }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Trait d'un pixel, horizontal puis vertical (plan en équerre). */
    private static void line(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(Math.min(x1, x2), y1, Math.max(x1, x2) + 1, y1 + 1, color);
        g.fill(x2, Math.min(y1, y2), x2 + 1, Math.max(y1, y2) + 1, color);
    }
}
