package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.Keys;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.TalentAction;
import com.arcadia.dungeon.net.TalentState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Talents de la classe choisie : arbre en grille (nœuds reliés en équerre, état lisible d'un coup d'œil : éteint,
 * achetable, appris, au maximum), fiche au survol, achat au clic ; à droite, les deux emplacements actifs (touches
 * des compétences), les compétences connues avec de quoi les placer, et la réinitialisation (confirmée). Le serveur
 * décide de tout : la page envoie des demandes et affiche l'état reçu.
 */
final class TalentsPage extends HubPage {

    private static final int PAD = 6;
    private static final int HEADER = 16;

    private boolean requested;
    private boolean confirmReset;
    /** Nœud survolé imposé (auto-test), sinon la souris décide. */
    private String forcedHover;
    // Mise en page (refaite à chaque init).
    private int sideW;
    private int treeX;
    private int treeY;
    private int treeW;
    private int treeH;
    private int radius;

    TalentsPage(HubScreen screen) {
        super(screen);
    }

    private static TalentState talents() {
        return ClientState.INSTANCE.talents();
    }

    void forceHover(String node) {
        forcedHover = node;
    }

    @Override
    void init(HubState state) {
        if (!requested) {
            requested = true;
            HubScreen.send(TalentAction.of(TalentAction.REQUEST));
        }
        sideW = Math.max(150, Math.min(196, w * 32 / 100));
        treeX = x;
        treeY = y + HEADER + 4;
        treeW = w - sideW - PAD * 2;
        treeH = h - HEADER - 4 - 12;
        int cellW = treeW / com.arcadia.dungeon.core.talent.TalentTree.COLUMNS;
        int cellH = treeH / com.arcadia.dungeon.core.talent.TalentTree.ROWS;
        radius = Math.max(7, Math.min(12, Math.min(cellW, cellH) / 2 - 7));
        TalentState talents = talents();
        if (talents == null || !talents.hasTree()) {
            return;
        }
        int sx = x + w - sideW;
        int sy = y + HEADER + 4 + 12 + ClassDefinition.SKILL_SLOTS * 26 + 6 + 12;
        int buttonW = 22;
        for (TalentState.Skill skill : talents.skills()) {
            for (int slot = ClassDefinition.SKILL_SLOTS - 1; slot >= 0; slot--) {
                int index = slot;
                boolean there = talents.slots().size() > slot && talents.slots().get(slot).equals(skill.effect());
                Component key = Keys.skill(slot).getTranslatedKeyMessage();
                screen.add(new UiButton(sx + sideW - (ClassDefinition.SKILL_SLOTS - slot) * (buttonW + 2), sy + 3,
                        buttonW, Theme.BUTTON, key, () -> {
                    HubScreen.send(new TalentAction(TalentAction.ASSIGN, skill.effect(), index));
                    UiSounds.click(1.1f);
                }).accent(Theme.classColor(talents.classId())).selected(there)
                        .enabled(talents.editable() && skill.unlocked() && !there)
                        .tooltipText(skill.unlocked() ? Component.translatable("arcadia_dungeon.hub.talents.assign", key)
                                : Component.translatable("arcadia_dungeon.hub.talents.locked_skill")));
            }
            sy += 24;
        }
        int spent = 0;
        for (int rank : talents.ranks()) {
            spent += rank;
        }
        screen.add(new UiButton(sx, y + h - Theme.BUTTON - 12, sideW, Theme.BUTTON, Component.translatable(confirmReset
                ? "arcadia_dungeon.hub.talents.confirm_reset" : "arcadia_dungeon.hub.talents.reset"), () -> {
            if (confirmReset) {
                HubScreen.send(TalentAction.of(TalentAction.RESET));
                UiSounds.click(0.8f);
                confirmReset = false;
            } else {
                confirmReset = true;
            }
            screen.relayout();
        }).accent(Theme.DANGER).enabled(talents.editable() && spent > 0));
    }

    @Override
    void closed() {
        requested = false;
        confirmReset = false;
        forcedHover = null;
    }

    // ---------------------------------------------------------------- dessin

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        Font font = font();
        TalentState talents = talents();
        if (talents == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), x + w / 2, y + h / 2, w,
                    Theme.TEXT_DIM);
            return;
        }
        if (!talents.hasTree()) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.talents.no_class"), x + w / 2,
                    y + h / 2, w, Theme.TEXT_DIM);
            return;
        }
        int accent = Theme.classColor(talents.classId());
        Component className = Component.translatable("arcadia_dungeon.class."
                + talents.classId().substring(talents.classId().indexOf(':') + 1) + ".name");
        Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.talents.title", className), x, y + 2,
                treeW - 90, Theme.WARM);
        Component points = Component.translatable("arcadia_dungeon.hub.talents.points", talents.points(),
                talents.level());
        Draw.right(g, font, points, x + treeW, y + 2, talents.points() > 0 ? accent : Theme.TEXT_DIM);
        Draw.hairline(g, x, y + 13, treeW, Theme.COPPER_DIM);
        Draw.glass(g, treeX, treeY, treeW, treeH, Theme.alpha(Theme.INK_2, 0.55f), Theme.COPPER_FAINT);
        int hovered = renderTree(g, talents, mouseX, mouseY);
        renderSide(g, font, talents, accent);
        Component hint = talents.editable() ? Component.translatable("arcadia_dungeon.hub.talents.hint")
                : Component.translatable("arcadia_dungeon.hub.talents.in_run");
        Draw.line(g, font, hint, x, y + h - 9, treeW, talents.editable() ? Theme.TEXT_FAINT : Theme.DANGER);
        if (hovered >= 0) {
            Component reason = reason(talents, hovered);
            TalentUi.card(g, font, TalentUi.lines(talents, hovered, reason), forcedHover != null ? nodeX(talents
                    .nodes().get(hovered)) : mouseX, forcedHover != null ? nodeY(talents.nodes().get(hovered))
                    : mouseY, screen.width, screen.height);
        }
    }

    private int nodeX(TalentState.Node node) {
        return treeX + treeW * (2 * node.column() + 1) / (2 * com.arcadia.dungeon.core.talent.TalentTree.COLUMNS);
    }

    private int nodeY(TalentState.Node node) {
        return treeY + treeH * (2 * node.row() + 1) / (2 * com.arcadia.dungeon.core.talent.TalentTree.ROWS) - 2;
    }

    /** Liens puis nœuds ; rend le nœud survolé, -1 sinon. */
    private int renderTree(GuiGraphics g, TalentState talents, int mx, int my) {
        int accent = Theme.classColor(talents.classId());
        for (int i = 0; i < talents.nodes().size(); i++) {
            TalentState.Node node = talents.nodes().get(i);
            for (int parent : node.requires()) {
                TalentState.Node from = talents.nodes().get(parent);
                boolean open = talents.rank(parent) > 0;
                boolean lit = open && talents.rank(i) > 0;
                int color = lit ? accent : open ? Theme.COPPER_DIM : Theme.alpha(Theme.TEXT_FAINT, 0.35f);
                int elbow = nodeY(from) + treeH / com.arcadia.dungeon.core.talent.TalentTree.ROWS / 2 + 2;
                TalentUi.link(g, nodeX(from), nodeY(from) + radius, nodeX(node), nodeY(node) - radius - 2, elbow,
                        color, lit);
            }
        }
        float pulse = 0.5f + 0.5f * (float) Math.sin(Anim.now() / 260.0);
        int hovered = -1;
        for (int i = 0; i < talents.nodes().size(); i++) {
            TalentState.Node node = talents.nodes().get(i);
            int cx = nodeX(node);
            int cy = nodeY(node);
            boolean over = forcedHover != null ? node.id().equals(forcedHover)
                    : Math.abs(mx - cx) <= radius + 2 && Math.abs(my - cy) <= radius + 2;
            if (over) {
                hovered = i;
            }
            TalentUi.node(g, node, talents.rank(i), look(talents, i), buyable(talents, i), talents.classId(), cx, cy,
                    radius, over, pulse);
        }
        return hovered;
    }

    private static TalentUi.Look look(TalentState talents, int index) {
        TalentState.Node node = talents.nodes().get(index);
        int rank = talents.rank(index);
        if (rank >= node.maxRank()) {
            return TalentUi.Look.MAXED;
        }
        if (rank > 0) {
            return TalentUi.Look.OWNED;
        }
        return buyable(talents, index) ? TalentUi.Look.BUYABLE : TalentUi.Look.LOCKED;
    }

    /** Ce que le serveur accepterait (affichage seulement ; il revérifie). */
    private static boolean buyable(TalentState talents, int index) {
        TalentState.Node node = talents.nodes().get(index);
        if (!talents.editable() || talents.points() < 1 || talents.rank(index) >= node.maxRank()
                || talents.level() < node.level()) {
            return false;
        }
        for (int parent : node.requires()) {
            if (talents.rank(parent) == 0) {
                return false;
            }
        }
        return true;
    }

    private static Component reason(TalentState talents, int index) {
        TalentState.Node node = talents.nodes().get(index);
        if (talents.rank(index) >= node.maxRank()) {
            return Component.translatable("arcadia_dungeon.hub.talents.maxed");
        }
        if (buyable(talents, index)) {
            return TalentUi.BUY;
        }
        if (!talents.editable()) {
            return Component.translatable("arcadia_dungeon.talent.answer.in_run");
        }
        return talents.points() < 1 ? Component.translatable("arcadia_dungeon.talent.answer.no_points") : null;
    }

    /** Emplacements actifs puis compétences connues (les boutons de placement sont des widgets). */
    private void renderSide(GuiGraphics g, Font font, TalentState talents, int accent) {
        int sx = x + w - sideW;
        int sy = y + HEADER + 4;
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.talents.slots"), sx, sy, Theme.WARM, false);
        Draw.hairline(g, sx, sy + 10, sideW, Theme.COPPER_DIM);
        sy += 14;
        for (int slot = 0; slot < ClassDefinition.SKILL_SLOTS; slot++) {
            String effect = talents.slots().size() > slot ? talents.slots().get(slot) : "";
            TalentState.Skill skill = talents.skill(effect);
            Draw.glass(g, sx, sy, sideW, 22, Theme.alpha(accent, 0.12f), Theme.alpha(accent, 0.6f));
            Component key = Keys.skill(slot).getTranslatedKeyMessage();
            int keyW = Math.max(14, font.width(key) + 6);
            g.fill(sx + 3, sy + 3, sx + 3 + keyW, sy + 19, Theme.alpha(Theme.INK, 0.9f));
            Draw.centered(g, font, key, sx + 3 + keyW / 2, sy + 7, keyW, accent);
            int tx = sx + keyW + 8;
            Draw.line(g, font, TalentUi.skillName(effect), tx, sy + 2, sideW - keyW - 10, Theme.TEXT);
            if (skill != null) {
                Draw.line(g, font, cost(skill), tx, sy + 12, sideW - keyW - 10, Theme.TEXT_DIM);
            }
            sy += 26;
        }
        sy += 6;
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.talents.skills"), sx, sy, Theme.WARM, false);
        Draw.hairline(g, sx, sy + 10, sideW, Theme.COPPER_DIM);
        sy += 12;
        int textW = sideW - ClassDefinition.SKILL_SLOTS * 24 - 4;
        for (TalentState.Skill skill : talents.skills()) {
            int color = skill.unlocked() ? Theme.TEXT : Theme.TEXT_FAINT;
            if (!skill.unlocked()) {
                Draw.diamond(g, sx + 3, sy + 7, 3, Theme.TEXT_FAINT, false);
            }
            Draw.line(g, font, TalentUi.skillName(skill.effect()), sx + (skill.unlocked() ? 0 : 9), sy + 2,
                    textW - (skill.unlocked() ? 0 : 9), color);
            Draw.line(g, font, cost(skill), sx, sy + 12, textW, skill.unlocked() ? Theme.TEXT_DIM : Theme.TEXT_FAINT);
            sy += 24;
        }
    }

    private static Component cost(TalentState.Skill skill) {
        return Component.translatable("arcadia_dungeon.hub.talents.cost", skill.cost(),
                TalentUi.number(skill.cooldownTicks() / 20f));
    }

    // ---------------------------------------------------------------- souris

    /** Clic sur un nœud : demande d'achat d'un rang. */
    boolean mouseClicked(double mx, double my) {
        TalentState talents = talents();
        if (talents == null || !talents.hasTree() || !talents.editable()) {
            return false;
        }
        for (TalentState.Node node : talents.nodes()) {
            if (Math.abs(mx - nodeX(node)) <= radius + 2 && Math.abs(my - nodeY(node)) <= radius + 2) {
                HubScreen.send(new TalentAction(TalentAction.BUY, node.id(), 0));
                if (buyable(talents, talents.indexOf(node.id()))) {
                    UiSounds.talent();
                } else {
                    UiSounds.click(0.7f);
                }
                return true;
            }
        }
        return false;
    }
}
