package com.arcadia.dungeon.client.quest;

import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.net.QuestState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;

/**
 * Notification de quête en verre fumé : losange qui s'allume, type de nouvelle (acceptée, objectif atteint, réclamée,
 * nouvelles quêtes du jour) et nom de la quête. Cinq secondes ; une nouvelle du même genre remplace la précédente.
 */
public final class QuestToast implements Toast {

    private static final long DURATION = 5000;
    private static final int WIDTH = 170;
    private static final int HEIGHT = 32;

    private final int kind;
    private Component title;
    private Component name;
    private long changedAt = -1;

    private QuestToast(int kind, Component title, Component name) {
        this.kind = kind;
        this.title = title;
        this.name = name;
    }

    /** Montre la notification portée par le journal reçu, s'il y en a une. */
    public static void offer(QuestState state) {
        if (state.toast() == QuestState.NONE) {
            return;
        }
        QuestState.Entry quest = state.toastQuest();
        Component title = Component.translatable(switch (state.toast()) {
            case QuestState.ACCEPTED -> quest == null ? "arcadia_dungeon.quest.toast.dailies"
                    : "arcadia_dungeon.quest.toast.accepted";
            case QuestState.COMPLETE -> "arcadia_dungeon.quest.toast.complete";
            case QuestState.CLAIMED -> "arcadia_dungeon.quest.toast.claimed";
            default -> "arcadia_dungeon.quest.toast.renewed";
        });
        Component name = quest != null ? Component.translatable(quest.titleKey())
                : Component.translatable("arcadia_dungeon.quest.toast.board", state.quests().stream()
                .filter(QuestState.Entry::daily).count());
        Minecraft minecraft = Minecraft.getInstance();
        UiSounds.quest(state.toast() == QuestState.COMPLETE || state.toast() == QuestState.CLAIMED);
        // Journal ouvert : il montre déjà le changement, la notification le masquerait.
        if (minecraft.screen instanceof HubScreen hub && hub.tab() == HubScreen.QUESTS) {
            return;
        }
        QuestToast existing = minecraft.getToasts().getToast(QuestToast.class, state.toast());
        if (existing != null) {
            existing.title = title;
            existing.name = name;
            existing.changedAt = -1;
        } else {
            minecraft.getToasts().addToast(new QuestToast(state.toast(), title, name));
        }
    }

    @Override
    public Object getToken() {
        return kind;
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent component, long time) {
        if (changedAt < 0) {
            changedAt = time;
        }
        long age = time - changedAt;
        int accent = kind == QuestState.COMPLETE || kind == QuestState.CLAIMED ? Theme.HEAL : Theme.WARM;
        Draw.glass(g, 0, 0, WIDTH, HEIGHT, Theme.GLASS_HI, Theme.alpha(accent, 0.7f));
        g.fill(1, 1, 3, HEIGHT - 1, Theme.alpha(accent, 0.9f));
        // Le losange s'allume en 300 ms puis respire.
        float glow = Math.min(1, age / 300f);
        float pulse = 0.75f + 0.25f * (float) Math.sin(age / 260.0);
        Draw.diamond(g, 16, HEIGHT / 2, 7, Theme.alpha(accent, 0.25f * glow), true);
        Draw.diamond(g, 16, HEIGHT / 2, 5, Theme.alpha(accent, glow * pulse), true);
        Draw.diamond(g, 16, HEIGHT / 2, 7, Theme.alpha(Theme.COPPER, 0.9f), false);
        Font font = component.getMinecraft().font;
        Draw.line(g, font, title, 30, 7, WIDTH - 36, accent);
        Draw.line(g, font, name, 30, 18, WIDTH - 36, Theme.TEXT);
        // Fil de temps restant en bas.
        float left = 1 - Math.min(1, age / (float) DURATION);
        g.fill(4, HEIGHT - 2, 4 + Math.round((WIDTH - 8) * left), HEIGHT - 1, Theme.alpha(accent, 0.6f));
        return age >= DURATION * component.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE
                : Visibility.SHOW;
    }
}
