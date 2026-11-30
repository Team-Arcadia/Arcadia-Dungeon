package com.arcadia.dungeon.client.gear;

import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import com.arcadia.dungeon.item.ModItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Dessin des pièces d'équipement : case d'inventaire teintée par la rareté (lueur animée pour la légendaire, pastille
 * « nouveau », marque « porté ») et fiche détaillée avec comparaison à la pièce portée au même emplacement.
 */
public final class GearUi {

    public static final int CELL = 22;
    private static final int PAD = 6;
    private static final int HEADER = 24;

    private static ItemStack hammer;
    private static ItemStack staff;
    private static ItemStack wrench;
    private static ItemStack bow;
    private static ItemStack coat;
    private static ItemStack talisman;
    private static ItemStack ring;

    private GearUi() {}

    /** Icône de la pièce : l'arme de sa classe, ou l'icône de son emplacement. Piles créées une fois. */
    public static ItemStack icon(GearPiece piece) {
        if (hammer == null) {
            hammer = new ItemStack(ModItems.GUARDIAN_HAMMER.get());
            staff = new ItemStack(ModItems.MAGE_STAFF.get());
            wrench = new ItemStack(ModItems.ENGINEER_WRENCH.get());
            bow = new ItemStack(ModItems.HUNTER_BOW.get());
            coat = new ItemStack(ModItems.GEAR_COAT.get());
            talisman = new ItemStack(ModItems.GEAR_TALISMAN.get());
            ring = new ItemStack(ModItems.GEAR_RING.get());
        }
        return switch (piece.slot()) {
            case WEAPON -> piece.classId().endsWith(":mage") ? staff
                    : piece.classId().endsWith(":engineer") ? wrench
                    : piece.classId().endsWith(":hunter") ? bow : hammer;
            case ARMOR -> coat;
            case CHARM -> talisman;
            case RING -> ring;
        };
    }

    // ---------------------------------------------------------------- case

    /**
     * Case d'une pièce ; {@code piece} nul : emplacement vide (contour pointillé, nom de l'emplacement en infobulle).
     *
     * @param pop échelle d'apparition (1 : normale)
     */
    public static void cell(GuiGraphics g, GearPiece piece, int x, int y, int size, boolean hovered, boolean selected,
                            boolean worn, float pop) {
        g.pose().pushPose();
        if (pop != 1) {
            g.pose().translate(x + size / 2f, y + size / 2f, 0);
            g.pose().scale(pop, pop, 1);
            g.pose().translate(-(x + size / 2f), -(y + size / 2f), 0);
        }
        g.fill(x, y, x + size, y + size, Theme.alpha(Theme.INK, 0.85f));
        if (piece == null) {
            int c = Theme.COPPER_FAINT;
            for (int i = 0; i < size; i += 3) {
                g.fill(x + i, y, x + Math.min(size, i + 1), y + 1, c);
                g.fill(x + i, y + size - 1, x + Math.min(size, i + 1), y + size, c);
                g.fill(x, y + i, x + 1, y + Math.min(size, i + 1), c);
                g.fill(x + size - 1, y + i, x + size, y + Math.min(size, i + 1), c);
            }
            g.pose().popPose();
            return;
        }
        int color = GearText.color(piece);
        float glow = piece.rarity() == Rarity.LEGENDARY ? 0.25f + 0.15f * (float) Math.sin(Anim.now() / 320.0) : 0;
        g.fillGradient(x + 1, y + 1, x + size - 1, y + size - 1, Theme.alpha(color, 0.06f + glow * 0.5f),
                Theme.alpha(color, 0.30f + glow));
        int border = Theme.alpha(color, selected ? 1f : hovered ? 0.9f : 0.55f);
        g.renderOutline(x, y, size, size, border);
        if (selected) {
            g.renderOutline(x - 1, y - 1, size + 2, size + 2, Theme.alpha(color, 0.35f));
        }
        if (piece.rarity().ordinal() >= Rarity.EPIC.ordinal()) {
            Draw.corners(g, x, y, size, size, Theme.alpha(Theme.mix(color, 0xFFFFFFFF, 0.3f), 0.9f));
        }
        int off = (size - 16) / 2;
        g.renderItem(icon(piece), x + off, y + off);
        g.pose().translate(0, 0, 200);
        if (worn) {
            g.fill(x + 1, y + size - 5, x + 5, y + size - 1, Theme.COPPER);
            g.fill(x + 2, y + size - 4, x + 4, y + size - 2, Theme.WARM);
        }
        if (piece.fresh()) {
            float pulse = 0.65f + 0.35f * (float) Math.sin(Anim.now() / 200.0);
            Draw.diamond(g, x + size - 4, y + 3, 2, Theme.alpha(Theme.WARM, pulse), true);
        }
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- fiche

    /** Hauteur de la fiche pour cette largeur. */
    public static int cardHeight(Font font, GearPiece piece, GearPiece compare, String classId, int w) {
        return card(null, font, piece, compare, classId, 0, 0, w, 1);
    }

    /**
     * Fiche de la pièce ; avec {@code compare} (pièce portée au même emplacement, autre que celle-ci), chaque
     * statistique montre l'écart. {@code g} nul : mesure seulement.
     *
     * @return la hauteur
     */
    public static int card(GuiGraphics g, Font font, GearPiece piece, GearPiece compare, String classId, int x, int y,
                           int w, float alpha) {
        int color = GearText.color(piece);
        int inner = w - PAD * 2;
        boolean comparing = compare != null && compare.id() != piece.id();
        int lines = piece.stats().size();
        if (comparing) {
            for (StatRoll roll : compare.stats()) {
                if (piece.value(roll.stat()) == 0) {
                    lines++;
                }
            }
        }
        Component description = piece.special() == null ? null
                : GearText.specialDescription(piece.special(), piece.specialValue());
        int h = PAD + HEADER + 4 + lines * Theme.LINE;
        if (description != null) {
            h += 4 + Theme.LINE + Draw.wrappedHeight(font, description, inner - 8);
        }
        boolean wrongClass = !piece.fits(classId);
        h += wrongClass ? Theme.LINE + 2 : 0;
        h += Theme.LINE + 4 + PAD - 2;
        if (g == null) {
            return h;
        }
        Draw.glass(g, x, y, w, h, Theme.alpha(Theme.GLASS_HI, 0.97f * alpha), Theme.alpha(color, 0.85f * alpha));
        g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 30), Theme.alpha(color, 0.22f * alpha), 0);
        int cx = x + PAD;
        int cy = y + PAD;
        cell(g, piece, cx, cy, 20, false, false, false, 1);
        int tx = cx + 26;
        int tw = x + w - PAD - tx;
        Draw.lineShadow(g, font, GearText.name(piece), tx, cy + 1, tw, Theme.alpha(color, alpha));
        Component level = Component.translatable("arcadia_dungeon.gear.level", piece.itemLevel());
        int levelW = font.width(level);
        Draw.line(g, font, Component.empty().append(GearText.rarity(piece.rarity())).append(" · ")
                .append(GearText.slot(piece.slot())), tx, cy + 12, tw - levelW - 6, Theme.alpha(Theme.TEXT_DIM, alpha));
        Draw.right(g, font, level, x + w - PAD, cy + 12, Theme.alpha(Theme.WARM, alpha));
        cy += HEADER;
        Draw.hairline(g, cx, cy, inner, Theme.alpha(color, 0.7f * alpha));
        cy += 4;
        for (StatRoll roll : piece.stats()) {
            statLine(g, font, roll.stat(), roll.value(), comparing ? compare.value(roll.stat()) : roll.value(),
                    comparing, cx, cy, inner, color, alpha);
            cy += Theme.LINE;
        }
        if (comparing) {
            for (StatRoll roll : compare.stats()) {
                if (piece.value(roll.stat()) == 0) {
                    statLine(g, font, roll.stat(), 0, roll.value(), true, cx, cy, inner, color, alpha);
                    cy += Theme.LINE;
                }
            }
        }
        if (description != null) {
            cy += 4;
            Draw.diamond(g, cx + 3, cy + 3, 3, Theme.alpha(color, alpha), true);
            Draw.line(g, font, GearText.specialName(piece.special()), cx + 10, cy, inner - 10, Theme.alpha(color, alpha));
            cy += Theme.LINE;
            cy = Draw.wrapped(g, font, description, cx + 8, cy, inner - 8, Theme.alpha(Theme.TEXT_DIM, alpha), y + h);
        }
        if (wrongClass) {
            cy += 2;
            Draw.line(g, font, Component.translatable("arcadia_dungeon.gear.wrong_class"), cx, cy, inner,
                    Theme.alpha(Theme.DANGER, alpha));
            cy += Theme.LINE;
        }
        cy += 4;
        Component footer = compare != null && compare.id() == piece.id()
                ? Component.translatable("arcadia_dungeon.gear.worn")
                : comparing ? Component.translatable("arcadia_dungeon.gear.compared", GearText.name(compare))
                : Component.translatable("arcadia_dungeon.gear.slot_free");
        Draw.line(g, font, footer, cx, cy, inner, Theme.alpha(compare != null && compare.id() == piece.id()
                ? Theme.COPPER : Theme.TEXT_FAINT, alpha));
        return h;
    }

    private static void statLine(GuiGraphics g, Font font, GearStat stat, int value, int against, boolean comparing,
                                 int x, int y, int w, int color, float alpha) {
        boolean absent = value == 0;
        Draw.diamond(g, x + 3, y + 3, 2, Theme.alpha(absent ? Theme.TEXT_FAINT : color, alpha), true);
        String amount = absent ? "—" : GearText.value(stat, value);
        g.drawString(font, amount, x + 9, y, Theme.alpha(absent ? Theme.TEXT_FAINT : Theme.WARM, alpha), false);
        int nameX = x + 9 + Math.max(26, font.width(amount) + 4);
        Draw.line(g, font, GearText.statName(stat), nameX, y, x + w - nameX - 30,
                Theme.alpha(absent ? Theme.TEXT_FAINT : Theme.TEXT, alpha));
        if (!comparing) {
            return;
        }
        int delta = value - against;
        String text = delta > 0 ? "▲" + GearText.value(stat, delta).substring(1)
                : delta < 0 ? "▼" + GearText.value(stat, delta).substring(1) : "=";
        int c = delta > 0 ? Theme.HEAL : delta < 0 ? Theme.DANGER : Theme.TEXT_FAINT;
        Draw.right(g, font, Component.literal(text), x + w, y, Theme.alpha(c, alpha));
    }

    /** Emplacement vide : le nom de l'emplacement, pour l'infobulle. */
    public static Component emptySlot(GearSlot slot) {
        return Component.translatable("arcadia_dungeon.gear.empty_slot", GearText.slot(slot));
    }
}
