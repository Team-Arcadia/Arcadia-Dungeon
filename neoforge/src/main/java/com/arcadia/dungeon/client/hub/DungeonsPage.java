package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.net.AbandonRun;
import com.arcadia.dungeon.net.HubAction;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.Wire;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Donjons. Hors lobby : liste des donjons et lobbies ouverts à gauche, fiche du donjon choisi à droite
 * (description, joueurs, record, seed facultative, créer). Dans un lobby : membres avec leur classe et
 * leur état (hôte, prêt, en attente), puis Prêt, Lancer, Quitter ou Abandonner selon le rôle et la phase.
 */
final class DungeonsPage extends HubPage {

    private static final int PAD = 6;

    private String chosen;
    private String seedText = "";
    private EditBox seed;
    private boolean seedFocused;
    private int leftW;
    private int dungeonsBottom;
    private int lobbiesTop;
    private int seedY;
    private boolean selfReady;

    DungeonsPage(HubScreen screen) {
        super(screen);
    }

    @Override
    void init(HubState state) {
        seed = null;
        leftW = w < 330 ? w / 2 - PAD : Math.max(150, Math.min(260, w * 40 / 100));
        HubState.LobbyEntry lobby = state.currentLobby();
        if (lobby != null) {
            initLobby(state, lobby);
        } else {
            initBrowse(state);
        }
    }

    // ---------------------------------------------------------------- hors lobby

    private void initBrowse(HubState state) {
        if (chosen == null || state.dungeons().stream().noneMatch(d -> d.id().equals(chosen))) {
            chosen = state.dungeons().isEmpty() ? null : state.dungeons().getFirst().id();
        }
        int bx = x + PAD;
        int bw = leftW - PAD * 2;
        int by = y + 22;
        int half = y + h / 2;
        for (HubState.DungeonEntry entry : state.dungeons()) {
            if (by + Theme.BUTTON > half - 4) {
                break;
            }
            screen.add(new UiButton(bx, by, bw, Theme.BUTTON, Component.translatable(entry.nameKey()), () -> {
                chosen = entry.id();
                screen.relayout();
            }).selected(entry.id().equals(chosen)).tooltipText(Component.translatable(entry.descriptionKey())));
            by += Theme.BUTTON + 3;
        }
        dungeonsBottom = by;
        lobbiesTop = Math.max(by + 6, half);
        int ly = lobbiesTop + 18;
        boolean hasClass = !state.selectedClass().isEmpty();
        for (HubState.LobbyEntry open : state.lobbies()) {
            if (ly + Theme.BUTTON > y + h - PAD) {
                break;
            }
            if (!joinable(open)) {
                continue;
            }
            String host = open.members().isEmpty() ? "?" : open.members().getFirst().name();
            Component label = Component.translatable("arcadia_dungeon.hub.join", host,
                    Component.translatable(open.dungeonNameKey()), open.members().size(), open.maxPlayers());
            screen.add(new UiButton(bx, ly, bw, Theme.BUTTON, label,
                    () -> HubScreen.send(new HubAction(HubAction.JOIN, open.host().toString(), "")))
                    .enabled(hasClass)
                    .tooltipText(hasClass ? null : Component.translatable("arcadia_dungeon.hub.choose_class")));
            ly += Theme.BUTTON + 3;
        }
        if (chosen == null) {
            return;
        }
        int rx = x + leftW + PAD * 2;
        int rw = w - leftW - PAD * 2;
        int inner = rw - PAD * 2;
        int buttonY = y + h - PAD - Theme.BUTTON;
        seedY = buttonY - Theme.BUTTON - 16;
        seed = new EditBox(font(), rx + PAD + 4, seedY + 4, inner - 8, Theme.BUTTON - 6,
                Component.translatable("arcadia_dungeon.hub.seed_hint"));
        seed.setBordered(false);
        seed.setMaxLength(Wire.MAX_SEED);
        seed.setTextColor(Theme.TEXT);
        seed.setValue(seedText);
        seed.setHint(Component.translatable("arcadia_dungeon.hub.seed_hint").withColor(Theme.TEXT_FAINT));
        seed.setResponder(value -> seedText = value);
        screen.add(seed);
        boolean canCreate = hasClass;
        screen.add(new UiButton(rx + PAD, buttonY, inner, Theme.BUTTON, Component.translatable("arcadia_dungeon.hub.create"),
                () -> HubScreen.send(new HubAction(HubAction.CREATE, chosen, seedText.trim())))
                .style(UiButton.Style.PRIMARY).enabled(canCreate)
                .tooltipText(canCreate ? null : Component.translatable("arcadia_dungeon.hub.choose_class")));
    }

    private static boolean joinable(HubState.LobbyEntry lobby) {
        return lobby.phase() == RunPhase.LOBBY.ordinal() && lobby.members().size() < lobby.maxPlayers();
    }

    // ---------------------------------------------------------------- dans un lobby

    private void initLobby(HubState state, HubState.LobbyEntry lobby) {
        int rx = x + leftW + PAD * 2;
        int rw = w - leftW - PAD * 2;
        int bw = rw - PAD * 2;
        int by = y + h - PAD - Theme.BUTTON;
        int bx = rx + PAD;
        if (lobby.phase() == RunPhase.ACTIVE.ordinal()) {
            screen.add(new UiButton(bx, by, bw, Theme.BUTTON, Component.translatable("arcadia_dungeon.hub.abandon"),
                    () -> {
                        HubScreen.send(new AbandonRun());
                        screen.onClose();
                    }).accent(Theme.DANGER).tooltipText(Component.translatable("arcadia_dungeon.hub.abandon_tip")));
            return;
        }
        screen.add(new UiButton(bx, by, bw, Theme.BUTTON, Component.translatable("arcadia_dungeon.hub.leave"),
                () -> HubScreen.send(HubAction.of(HubAction.LEAVE))));
        if (lobby.phase() != RunPhase.LOBBY.ordinal()) {
            return;
        }
        by -= Theme.BUTTON + 4;
        if (isHost(lobby)) {
            boolean all = lobby.members().stream().skip(1).allMatch(HubState.Member::ready);
            screen.add(new UiButton(bx, by, bw, Theme.BUTTON, Component.translatable("arcadia_dungeon.hub.start"),
                    () -> HubScreen.send(HubAction.of(HubAction.START)))
                    .style(UiButton.Style.PRIMARY).enabled(all)
                    .tooltipText(all ? null : Component.translatable("arcadia_dungeon.hub.start_waiting")));
        } else {
            HubState.Member self = self(lobby);
            boolean ready = self != null && self.ready();
            if (ready && !selfReady) {
                UiSounds.ready();
            }
            selfReady = ready;
            screen.add(new UiButton(bx, by, bw, Theme.BUTTON,
                    Component.translatable(ready ? "arcadia_dungeon.hub.not_ready" : "arcadia_dungeon.hub.ready"),
                    () -> HubScreen.send(HubAction.of(HubAction.READY)))
                    .style(UiButton.Style.PRIMARY).accent(Theme.HEAL).selected(ready));
        }
    }

    private static boolean isHost(HubState.LobbyEntry lobby) {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null && lobby.host().equals(minecraft.player.getUUID());
    }

    private static HubState.Member self(HubState.LobbyEntry lobby) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return null;
        }
        String name = minecraft.player.getGameProfile().getName();
        return lobby.members().stream().filter(m -> m.name().equals(name)).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- rendu

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        HubState.LobbyEntry lobby = state.currentLobby();
        if (lobby != null) {
            renderLobby(g, state, lobby);
        } else {
            renderBrowse(g, state);
        }
    }

    private void renderBrowse(GuiGraphics g, HubState state) {
        Font font = font();
        Draw.glass(g, x, y, leftW, h);
        header(g, font, Component.translatable("arcadia_dungeon.hub.dungeons"), x + PAD, y + PAD, leftW - PAD * 2);
        if (state.dungeons().isEmpty()) {
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.hub.no_dungeon"), x + PAD, y + 24,
                    leftW - PAD * 2, Theme.TEXT_DIM, y + h);
        }
        boolean any = state.lobbies().stream().anyMatch(DungeonsPage::joinable);
        header(g, font, Component.translatable(any ? "arcadia_dungeon.hub.lobbies" : "arcadia_dungeon.hub.no_lobby"),
                x + PAD, lobbiesTop, leftW - PAD * 2);
        HubState.DungeonEntry entry = state.dungeons().stream().filter(d -> d.id().equals(chosen)).findFirst()
                .orElse(null);
        int rx = x + leftW + PAD * 2;
        int rw = w - leftW - PAD * 2;
        Draw.glass(g, rx, y, rw, h);
        if (entry == null) {
            return;
        }
        int inner = rw - PAD * 2;
        int ty = y + PAD;
        g.fillGradient(rx + 1, y + 1, rx + rw - 1, y + 36, Theme.alpha(Theme.WARM, 0.12f), 0);
        Draw.lineShadow(g, font, Component.translatable(entry.nameKey()), rx + PAD, ty + 2, inner, Theme.WARM);
        ty += 16;
        Draw.hairline(g, rx + PAD, ty, inner, Theme.COPPER_DIM);
        ty += 6;
        Component players = Component.translatable("arcadia_dungeon.hub.players", entry.minPlayers(),
                entry.maxPlayers());
        Draw.line(g, font, players, rx + PAD, ty, inner, Theme.TEXT);
        ty += Theme.LINE;
        Component record = entry.recordTicks() < 0 ? Component.translatable("arcadia_dungeon.hub.no_record")
                : Component.translatable("arcadia_dungeon.hub.record", Draw.time(entry.recordTicks()));
        Draw.line(g, font, record, rx + PAD, ty, inner, entry.recordTicks() < 0 ? Theme.TEXT_DIM : Theme.HEAL);
        ty += Theme.LINE + 6;
        Draw.wrapped(g, font, Component.translatable(entry.descriptionKey()), rx + PAD, ty, inner, Theme.TEXT_DIM,
                seedY - 14);
        if (seed != null) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.seed_label"), rx + PAD, seedY - 11, inner,
                    Theme.TEXT_FAINT);
            boolean focused = seed.isFocused();
            Draw.glass(g, rx + PAD, seedY, inner, Theme.BUTTON, Theme.GLASS_HI,
                    focused ? Theme.WARM : Theme.COPPER_DIM);
        }
        if (state.selectedClass().isEmpty()) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.choose_class"), rx + PAD,
                    y + h - PAD - Theme.BUTTON - 12, inner, Theme.DANGER);
        }
    }

    private void renderLobby(GuiGraphics g, HubState state, HubState.LobbyEntry lobby) {
        Font font = font();
        Draw.glass(g, x, y, leftW, h);
        int inner = leftW - PAD * 2;
        int ty = y + PAD;
        g.fillGradient(x + 1, y + 1, x + leftW - 1, y + 40, Theme.alpha(Theme.WARM, 0.12f), 0);
        Draw.lineShadow(g, font, Component.translatable(lobby.dungeonNameKey()), x + PAD, ty + 2, inner, Theme.WARM);
        ty += 14;
        Draw.line(g, font, phaseName(lobby.phase()), x + PAD, ty, inner, phaseColor(lobby.phase()));
        ty += Theme.LINE;
        Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.seed", lobby.seed()), x + PAD, ty, inner,
                Theme.TEXT_FAINT);
        ty += Theme.LINE + 4;
        header(g, font, Component.translatable("arcadia_dungeon.hub.members", lobby.members().size(),
                lobby.maxPlayers()), x + PAD, ty, inner);
        ty += 18;
        boolean inLobby = lobby.phase() == RunPhase.LOBBY.ordinal();
        for (int i = 0; i < lobby.members().size(); i++) {
            if (ty + 18 > y + h - PAD) {
                break;
            }
            HubState.Member member = lobby.members().get(i);
            String classId = classIdOf(state, member.classNameKey());
            int color = Theme.classColor(classId);
            Draw.glass(g, x + PAD, ty, inner, 18, Theme.GLASS_HI, Theme.COPPER_FAINT);
            Draw.emblem(g, classId, x + PAD + 4, ty + 4, 1, color);
            int nx = x + PAD + 4 + Draw.EMBLEM + 5;
            Component tag;
            int tagColor;
            if (i == 0) {
                tag = Component.translatable("arcadia_dungeon.hub.host_tag");
                tagColor = Theme.WARM;
            } else if (!inLobby || member.ready()) {
                tag = Component.translatable("arcadia_dungeon.hub.ready_tag");
                tagColor = Theme.HEAL;
            } else {
                tag = Component.translatable("arcadia_dungeon.hub.waiting_tag");
                tagColor = Theme.TEXT_FAINT;
            }
            int tagW = font.width(tag);
            Component name = member.classNameKey().isEmpty() ? Component.literal(member.name())
                    : Component.translatable("arcadia_dungeon.hub.member", member.name(),
                    Component.translatable(member.classNameKey()));
            Draw.line(g, font, name, nx, ty + 5, x + PAD + inner - nx - tagW - 8, Theme.TEXT);
            g.drawString(font, tag, x + PAD + inner - tagW - 5, ty + 5, tagColor, false);
            ty += 20;
        }
        int rx = x + leftW + PAD * 2;
        int rw = w - leftW - PAD * 2;
        Draw.glass(g, rx, y, rw, h);
        Component help = Component.translatable(lobby.phase() == RunPhase.ACTIVE.ordinal()
                ? "arcadia_dungeon.hub.lobby_active" : isHost(lobby) ? "arcadia_dungeon.hub.lobby_host"
                : "arcadia_dungeon.hub.lobby_guest");
        Draw.wrapped(g, font, help, rx + PAD, y + PAD + 2, rw - PAD * 2, Theme.TEXT_DIM,
                y + h - PAD - Theme.BUTTON * 2 - 10);
    }

    private static String classIdOf(HubState state, String nameKey) {
        for (HubState.ClassEntry entry : state.classes()) {
            if (entry.nameKey().equals(nameKey)) {
                return entry.id();
            }
        }
        return null;
    }

    private static void header(GuiGraphics g, Font font, Component text, int x, int y, int w) {
        g.drawString(font, text, x, y + 2, Theme.WARM, false);
        Draw.hairline(g, x, y + 13, w, Theme.COPPER_DIM);
    }

    private static int phaseColor(int phase) {
        return phase == RunPhase.LOBBY.ordinal() ? Theme.TEXT_DIM
                : phase == RunPhase.ACTIVE.ordinal() ? Theme.HEAL : Theme.WARM;
    }

    static Component phaseName(int phase) {
        RunPhase[] phases = RunPhase.values();
        String name = phase >= 0 && phase < phases.length ? phases[phase].name().toLowerCase(Locale.ROOT) : "ended";
        return switch (name) {
            case "lobby" -> Component.translatable("arcadia_dungeon.hub.phase.lobby");
            case "countdown" -> Component.translatable("arcadia_dungeon.hub.phase.countdown");
            case "building" -> Component.translatable("arcadia_dungeon.hub.phase.building");
            case "active" -> Component.translatable("arcadia_dungeon.hub.phase.active");
            default -> Component.translatable("arcadia_dungeon.hub.phase.ended");
        };
    }

    // ---------------------------------------------------------------- saisie

    @Override
    boolean typing() {
        return seed != null && seed.isFocused();
    }

    @Override
    void restoreFocus() {
        if (seedFocused && seed != null) {
            screen.setFocused(seed);
            seed.setFocused(true);
        }
    }

    @Override
    void closed() {
        seedFocused = false;
    }

    @Override
    void beforeRebuild() {
        seedFocused = typing();
    }
}
