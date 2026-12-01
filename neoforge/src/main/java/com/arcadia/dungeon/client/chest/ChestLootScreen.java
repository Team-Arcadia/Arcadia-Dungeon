package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.gear.GearUi;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.net.ChestLootAction;
import com.arcadia.dungeon.net.ChestLootState;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Écran de butin d'un coffre de donjon, façon JRPG : les objets apparaissent un par un avec un effet selon leur rareté
 * (halo, rayons, étincelles, bannière « Légendaire ! » qui claque, son), fiche de l'objet choisi comparée à la pièce
 * portée, rouages et expérience qui défilent, « Prendre » et « Tout prendre ». Le serveur juge chaque prise et renvoie
 * l'état ({@link #update}) ; fermer laisse le reste au coffre. Clavier : flèches, Entrée/Espace (prendre ; passe
 * l'apparition), A (tout prendre), Échap/E (fermer). Souris : clic choisit, second clic ou Maj+clic prend.
 */
public final class ChestLootScreen extends Screen {

    private static final int FIRST = 280;
    private static final int STEP_FRESH = 380;
    private static final int STEP_REOPEN = 60;
    private static final int COLS = 5;
    private static final int PITCH = 32;
    private static final int GONE = 380;

    private final long pos;
    private final ChestStyle style;
    private final List<LootSlot> slots = new ArrayList<>();
    private final long opened = Anim.now();
    private final Component titleText;
    private final Component emptyText = Component.translatable("arcadia_dungeon.chest.empty");
    private final Component hintText = Component.translatable("arcadia_dungeon.chest.hint");
    private final Component partyItem = Component.translatable("arcadia_dungeon.chest.party_item");
    private ChestLootState state;
    private final LootCounters counters = new LootCounters();
    private int selected;
    private int hovered = -1;
    private long bannerAt = -1;
    private Component bannerText;
    private int bannerColor;
    private int notice;
    private Component noticeText;
    private long noticeAt;
    private long closeAt = -1;
    private long waitUntil;
    private int px;
    private int py;
    private int pw;
    private int ph;
    private UiButton take;
    private UiButton takeAll;

    ChestLootScreen(ChestLootState state, boolean fresh) {
        super(Component.translatable("arcadia_dungeon.chest.title." + styleOf(state).id()));
        this.pos = state.pos();
        this.style = styleOf(state);
        this.titleText = getTitle();
        this.state = state;
        int step = fresh ? STEP_FRESH : STEP_REOPEN;
        for (int i = 0; i < state.entries().size(); i++) {
            slots.add(LootSlot.of(state.entries().get(i), opened + (fresh ? FIRST : 0) + (long) i * step));
        }
        if (fresh) {
            play(SoundEvents.CHEST_OPEN, 1.25f, 0.5f);
        }
    }

    private static ChestStyle styleOf(ChestLootState state) {
        ChestStyle style = ChestStyle.byOrdinal(state.style());
        return style == null ? ChestStyle.COMMON : style;
    }

    long pos() {
        return pos;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 16, 380);
        ph = Math.min(height - 12, 232);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int by = py + ph - 24;
        int bw = Math.min(96, (pw - 40) / 3);
        take = addRenderableWidget(new UiButton(px + 14, by, bw, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.chest.take"), this::takeSelected));
        takeAll = addRenderableWidget(new UiButton(px + pw / 2 - bw / 2, by, bw, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.chest.take_all"), this::takeEverything)
                .style(UiButton.Style.PRIMARY).accent(style.color()));
        addRenderableWidget(new UiButton(px + pw - 14 - bw, by, bw, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.chest.close"), this::onClose));
    }

    // ---------------------------------------------------------------- état

    /** Réponse du serveur : objets pris (ils s'envolent), restes, avertissement. */
    void update(ChestLootState next) {
        long now = Anim.now();
        for (LootSlot slot : slots) {
            if (slot.goneAt >= 0) {
                continue;
            }
            ChestLootState.Entry kept = null;
            for (ChestLootState.Entry entry : next.entries()) {
                if (entry.id() == slot.entry.id()) {
                    kept = entry;
                    break;
                }
            }
            if (kept == null) {
                slot.goneAt = now;
                slot.revealed = true;
            } else {
                slot.entry = kept;
            }
        }
        boolean taken = LootSlot.live(slots) < state.entries().size();
        state = next;
        waitUntil = 0;
        if (next.notice() != ChestLootState.NONE) {
            notice = next.notice();
            noticeText = Component.translatable("arcadia_dungeon.chest.notice." + notice);
            noticeAt = now;
            play(SoundEvents.VILLAGER_NO, 1.3f, 0.35f);
        } else if (taken) {
            play(SoundEvents.ITEM_PICKUP, 1.1f, 0.6f);
        }
        if (next.entries().isEmpty() && closeAt < 0) {
            closeAt = now + 950;
            play(ModSounds.COINS.value(), 1.0f, 0.6f);
        }
        clampSelection();
    }

    private void clampSelection() {
        if (selected >= slots.size() || selected >= 0 && slots.get(selected).goneAt >= 0) {
            selected = LootSlot.next(slots, selected, 1);
            if (selected < 0) {
                selected = LootSlot.next(slots, selected, -1);
            }
        }
    }

    @Override
    public void tick() {
        long now = Anim.now();
        for (int i = slots.size() - 1; i >= 0; i--) {
            LootSlot slot = slots.get(i);
            if (slot.goneAt >= 0 && now - slot.goneAt > GONE) {
                slots.remove(i);
                if (i < selected) {
                    selected--;
                }
            }
        }
        clampSelection();
        if (closeAt >= 0 && now >= closeAt) {
            onClose();
        }
    }

    // ---------------------------------------------------------------- actions

    private void takeSelected() {
        if (selected >= 0 && selected < slots.size()) {
            take(slots.get(selected));
        }
    }

    private void take(LootSlot slot) {
        long now = Anim.now();
        if (slot.goneAt >= 0 || !slot.revealed || now < waitUntil) {
            return;
        }
        waitUntil = now + 300;
        ChestLootClient.send(pos, ChestLootAction.TAKE, slot.entry.id());
    }

    private void takeEverything() {
        long now = Anim.now();
        if (now < waitUntil || LootSlot.live(slots) == 0) {
            return;
        }
        revealAll();
        waitUntil = now + 300;
        ChestLootClient.send(pos, ChestLootAction.TAKE_ALL, 0);
    }

    /** Fait apparaître tout de suite les objets encore cachés (touche, ou « Tout prendre »). */
    private boolean revealAll() {
        long now = Anim.now();
        boolean skipped = false;
        for (int i = 0; i < slots.size(); i++) {
            LootSlot slot = slots.get(i);
            if (slot.revealAt > now) {
                slot.revealAt = now + i * 25L;
                skipped = true;
            }
        }
        return skipped;
    }

    @Override
    public void onClose() {
        ChestLootClient.send(pos, ChestLootAction.CLOSE, 0);
        super.onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> move(key == GLFW.GLFW_KEY_UP ? -COLS : -1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN -> move(key == GLFW.GLFW_KEY_DOWN ? COLS : 1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (!revealAll()) {
                    if ((modifiers & GLFW.GLFW_MOD_SHIFT) != 0) {
                        takeEverything();
                    } else {
                        takeSelected();
                    }
                }
            }
            case GLFW.GLFW_KEY_A -> takeEverything();
            case GLFW.GLFW_KEY_E -> onClose();
            default -> {
                return super.keyPressed(key, scan, modifiers);
            }
        }
        return true;
    }

    private void move(int delta) {
        if (slots.isEmpty()) {
            return;
        }
        int target = Math.max(0, Math.min(slots.size() - 1, selected + delta));
        int found = LootSlot.next(slots, target - Integer.signum(delta), Integer.signum(delta));
        if (found >= 0 && found != selected) {
            selected = found;
            UiSounds.click(1.4f);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int hit = cellAt(mx, my);
        if (hit >= 0 && button == 0) {
            LootSlot slot = slots.get(hit);
            if (slot.goneAt < 0 && slot.revealed) {
                if (hit == selected || hasShiftDown()) {
                    take(slot);
                } else {
                    selected = hit;
                    UiSounds.click(1.4f);
                }
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private int cellAt(double mx, double my) {
        for (int i = 0; i < slots.size(); i++) {
            int cx = cellX(i);
            int cy = cellY(i);
            if (mx >= cx && mx < cx + GearUi.CELL && my >= cy && my < cy + GearUi.CELL) {
                return i;
            }
        }
        return -1;
    }

    private int gridX() {
        return px + 18;
    }

    private int cellX(int i) {
        return gridX() + (i % COLS) * PITCH + (PITCH - GearUi.CELL) / 2;
    }

    private int cellY(int i) {
        return py + 50 + (i / COLS) * PITCH;
    }

    // ---------------------------------------------------------------- rendu

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Draw.backdrop(g, width, height, 0.55f * Anim.clamp((Anim.now() - opened) / 250f));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long now = Anim.now();
        revealStep(now);
        hovered = cellAt(mouseX, mouseY);
        if (hovered >= 0 && (slots.get(hovered).goneAt >= 0 || !slots.get(hovered).revealed)) {
            hovered = -1;
        }
        boolean waiting = now < waitUntil;
        take.active = !waiting && selected >= 0 && selected < slots.size() && slots.get(selected).revealed;
        takeAll.active = !waiting && LootSlot.live(slots) > 0;
        float shake = bannerAt >= 0 && now - bannerAt < 260 && bannerColor == Rarity.LEGENDARY.color()
                ? (float) Math.sin(now / 14.0) * 3 * (1 - (now - bannerAt) / 260f) : 0;
        g.pose().pushPose();
        g.pose().translate(shake, shake * 0.4f, 0);
        renderBackground(g, mouseX, mouseY, partial);
        ChestLootDraw.frame(g, px, py, pw, ph, style.color(), (now - opened) / 220f);
        Draw.centered(g, font, titleText, px + pw / 2, py + 14, pw - 40, style.color());
        Draw.hairline(g, px + 20, py + 28, pw - 40, Theme.alpha(ChestLootDraw.BRASS, 0.7f));
        ChestLootDraw.gear(g, px + 16, py + 17, 5, Theme.alpha(ChestLootDraw.BRASS, 0.8f));
        ChestLootDraw.gear(g, px + pw - 16, py + 17, 5, Theme.alpha(ChestLootDraw.BRASS, 0.8f));
        grid(g, now);
        card(g, now);
        counters.render(g, font, state.coins(), state.xp(), px + 20, py + ph - 52, now);
        if (LootSlot.live(slots) == 0 && closeAt < 0) {
            Draw.centered(g, font, emptyText, px + 18 + COLS * PITCH / 2, py + 60, COLS * PITCH, Theme.TEXT_DIM);
        }
        if (notice != ChestLootState.NONE && now - noticeAt < 2600) {
            float a = 1 - Anim.clamp((now - noticeAt - 2000) / 600f);
            Draw.centered(g, font, noticeText, px + pw / 2,
                    py + ph - 38, pw - 24, Theme.alpha(Theme.DANGER, a));
        } else {
            Draw.centered(g, font, hintText, px + pw / 2, py + ph - 38, pw - 24, Theme.TEXT_FAINT);
        }
        super.render(g, mouseX, mouseY, partial);
        if (bannerAt >= 0 && bannerText != null) {
            ChestLootDraw.banner(g, font, bannerText, px + pw / 2, py + ph / 2 - 10, pw + 40, bannerColor,
                    now - bannerAt);
        }
        g.pose().popPose();
    }

    /** Apparitions dues : son et bannière une seule fois par objet. */
    private void revealStep(long now) {
        for (LootSlot slot : slots) {
            if (slot.revealed || now < slot.revealAt) {
                continue;
            }
            slot.revealed = true;
            if (slot.tier >= Rarity.LEGENDARY.ordinal()) {
                play(ModSounds.LOOT_LEGENDARY.value(), 1.0f, 0.9f);
                banner(slot, "arcadia_dungeon.chest.banner.legendary", now);
            } else if (slot.tier >= Rarity.EPIC.ordinal()) {
                play(ModSounds.LOOT_RARE.value(), 0.8f, 0.8f);
                banner(slot, "arcadia_dungeon.chest.banner.epic", now);
            } else if (slot.tier >= Rarity.RARE.ordinal()) {
                play(ModSounds.LOOT_RARE.value(), 1.2f, 0.6f);
            } else {
                UiSounds.tick(1.0f + 0.1f * slot.tier);
            }
        }
        boolean all = true;
        for (LootSlot slot : slots) {
            all &= slot.revealed;
        }
        if (all) {
            counters.start(now + 150);
        }
    }

    private void banner(LootSlot slot, String key, long now) {
        bannerAt = now;
        bannerText = Component.translatable(key);
        bannerColor = slot.color;
    }

    private void grid(GuiGraphics g, long now) {
        for (int i = 0; i < slots.size(); i++) {
            LootSlot slot = slots.get(i);
            if (now < slot.revealAt) {
                int cx = cellX(i);
                int cy = cellY(i);
                Draw.diamond(g, cx + GearUi.CELL / 2, cy + GearUi.CELL / 2, 3, Theme.alpha(ChestLootDraw.BRASS, 0.35f),
                        false);
                continue;
            }
            int x = cellX(i);
            int y = cellY(i);
            float pop = Anim.easeOutBack(Anim.clamp((now - slot.revealAt) / (float) Theme.SLOW));
            if (slot.goneAt >= 0) {
                float f = Anim.clamp((now - slot.goneAt) / (float) GONE);
                y += (int) (f * f * 40);
                pop = 1 - f;
                if (pop <= 0.02f) {
                    continue;
                }
            }
            ChestLootDraw.reveal(g, x + GearUi.CELL / 2, y + GearUi.CELL / 2, slot.tier, slot.color,
                    now - slot.revealAt);
            boolean over = i == hovered;
            if (slot.entry.gear()) {
                GearUi.cell(g, slot.entry.piece(), x, y, GearUi.CELL, over, i == selected, false, pop);
            } else {
                ChestLootDraw.itemCell(g, font, slot.entry.stack(), x, y, over, i == selected, pop);
            }
            if (i == selected && slot.goneAt < 0) {
                ChestLootDraw.selection(g, x, y, slot.color);
            }
        }
    }

    /** Fiche de l'objet survolé, sinon choisi : pièce comparée à celle portée, ou pile vanilla. */
    private void card(GuiGraphics g, long now) {
        int index = hovered >= 0 ? hovered : selected;
        int x = gridX() + COLS * PITCH + 10;
        int w = px + pw - 14 - x;
        int top = py + 40;
        if (index < 0 || index >= slots.size() || w < 80) {
            return;
        }
        LootSlot slot = slots.get(index);
        if (!slot.revealed || slot.goneAt >= 0) {
            return;
        }
        float a = Anim.clamp((now - slot.revealAt) / 200f);
        if (slot.entry.gear()) {
            GearPiece piece = slot.entry.piece();
            GearState gear = ClientState.INSTANCE.gear();
            GearPiece worn = gear == null ? null : gear.worn(piece.slot());
            String classId = gear == null ? "" : gear.classId();
            GearUi.card(g, font, piece, worn, classId, x, top, w, a);
            return;
        }
        ChestLootDraw.itemCard(g, font, slot.name, slot.lines, partyItem, x, top, w, a);
    }

    static void play(SoundEvent sound, float pitch, float volume) {
        net.minecraft.client.Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ---------------------------------------------------------------- auto-test

    /** Choisit un objet comme au clavier (auto-test). */
    public void selectForTest(int index) {
        if (index >= 0 && index < slots.size()) {
            selected = index;
        }
    }

    /** Simule « Tout prendre » côté écran, comme si le serveur avait tout accepté (auto-test). */
    public void takeAllForTest() {
        revealAll();
        update(new ChestLootState(pos, state.style(), false, state.coins(), state.xp(), ChestLootState.NONE, List.of()));
    }

    /** Âge de la bannière de rareté (ms), -1 sans bannière (auto-test). */
    public long bannerAgeForTest() {
        return bannerAt < 0 ? -1 : Anim.now() - bannerAt;
    }

    /** Vrai si tous les objets sont apparus (auto-test). */
    public boolean revealedForTest() {
        for (LootSlot slot : slots) {
            if (!slot.revealed) {
                return false;
            }
        }
        return true;
    }
}
