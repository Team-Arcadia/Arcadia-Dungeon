package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.net.ArchiveState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Réponse du serveur aux sections Export et Historique, montrée quelques secondes en bas de la section. */
final class AdminArchiveAnswer {

    private static final long SHOWN_MS = 8000;

    private ArchiveState noted;
    private Component text = Component.empty();
    private int color = Theme.TEXT_DIM;
    private long at;

    /** À chaque état reçu ; un état déjà vu ne remontre rien. */
    void note(ArchiveState state) {
        if (state == null || state == noted) {
            return;
        }
        boolean first = noted == null;
        noted = state;
        if (first || state.answer() == ArchiveState.NONE) {
            return;
        }
        String key = switch (state.answer()) {
            case ArchiveState.DONE -> "arcadia_dungeon.archive.answer.done";
            case ArchiveState.STARTED -> "arcadia_dungeon.archive.answer.started";
            case ArchiveState.LIMITED -> "arcadia_dungeon.admin.answer.limited";
            case ArchiveState.FAILED -> "arcadia_dungeon.archive.answer.failed";
            default -> "arcadia_dungeon.admin.answer.refused";
        };
        text = state.message().isEmpty() ? Component.translatable(key)
                : Component.translatable(key).append(" : ").append(com.arcadia.dungeon.model.Problems.list(state.message()));
        boolean good = state.answer() == ArchiveState.DONE || state.answer() == ArchiveState.STARTED;
        color = good ? Theme.HEAL : state.answer() == ArchiveState.LIMITED ? Theme.TEXT_DIM : Theme.DANGER;
        at = System.currentTimeMillis();
        UiSounds.click(good ? 1.4f : 0.7f);
    }

    String text() {
        return text.getString();
    }

    void render(GuiGraphics g, Font font, int x, int y, int w) {
        long age = System.currentTimeMillis() - at;
        if (at == 0 || age > SHOWN_MS) {
            return;
        }
        float alpha = age > SHOWN_MS - 800 ? (SHOWN_MS - age) / 800f : 1;
        Draw.line(g, font, text, x, y, w, Theme.alpha(color, Math.max(0.1f, alpha)));
    }
}
