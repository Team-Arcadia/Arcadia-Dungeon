package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.Tooltip;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.net.HubRequest;
import com.arcadia.dungeon.net.HubState;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;

/**
 * Hub plein écran, façon menu de JRPG : en-tête à onglets (Personnage, Équipement, Talents, Classes, Donjons,
 * Quêtes, Options, et Administration pour les opérateurs),
 * contenu de l'onglet, rappel des touches en pied. La mise en page est refaite à chaque {@link #init()}
 * d'après la taille de l'écran. Clavier : Tab parcourt les boutons, Ctrl+Tab ou Pg.Préc/Pg.Suiv change
 * d'onglet, 1 à 8 y va directement, Échap ferme.
 */
public final class HubScreen extends Screen {

    public static final int CHARACTER = 0;
    public static final int EQUIPMENT = 1;
    public static final int TALENTS = 2;
    public static final int CLASSES = 3;
    public static final int DUNGEONS = 4;
    public static final int QUESTS = 5;
    public static final int OPTIONS = 6;
    /** Onglet Administration : opérateurs seulement (le serveur revérifie chaque demande). */
    public static final int ADMIN = 7;

    /** Rafraîchissement de l'état pendant que l'écran est ouvert. */
    private static final int POLL_TICKS = 40;
    private static final int HEADER = 22;
    /** Onglet gardé d'une ouverture à l'autre pendant la session. */
    private static int lastTab = CHARACTER;

    private final HubPage[] pages;
    private final Tooltip tooltip = new Tooltip();
    private HubState shown;
    private int tab;
    private int age;
    private long openedAt;
    private long switchedAt = -10_000;
    private int margin;
    private int contentX;
    private int contentY;
    private int contentW;
    private int contentH;
    private int tabsLeft;

    public HubScreen() {
        this(-1);
    }

    /** @param tab onglet à ouvrir, -1 pour le dernier vu */
    public HubScreen(int tab) {
        super(Component.translatable("arcadia_dungeon.hub.title"));
        pages = new HubPage[] {new CharacterPage(this), new EquipmentPage(this), new TalentsPage(this),
                new ClassesPage(this),
                new DungeonsPage(this), new QuestsPage(this), new OptionsPage(this), new AdminPage(this)};
        this.tab = tab >= 0 && tab < pages.length ? tab : lastTab;
        if (this.tab == ADMIN && !isAdmin()) {
            this.tab = CHARACTER;
        }
        // Déjà en partie ou en lobby : l'onglet Donjons est le plus utile.
        HubState state = ClientState.INSTANCE.hub();
        if (tab < 0 && state != null && state.currentLobby() != null) {
            this.tab = DUNGEONS;
        }
    }

    @Override
    protected void init() {
        if (age == 0 && openedAt == 0) {
            openedAt = Anim.now();
            send(new HubRequest());
        }
        shown = ClientState.INSTANCE.hub();
        margin = Math.max(6, Math.min(16, width / 60));
        initTabs();
        contentX = margin;
        contentY = margin + HEADER + 6;
        contentW = width - margin * 2;
        contentH = height - contentY - margin - 12;
        HubPage page = pages[tab];
        page.layout(contentX, contentY, contentW, contentH);
        if (shown != null) {
            page.init(shown);
        }
    }

    private void initTabs() {
        String[] keys = {"arcadia_dungeon.hub.tab.character", "arcadia_dungeon.hub.tab.equipment",
                "arcadia_dungeon.hub.tab.talents", "arcadia_dungeon.hub.tab.classes",
                "arcadia_dungeon.hub.tab.dungeons", "arcadia_dungeon.hub.tab.quests", "arcadia_dungeon.hub.tab.options",
                "arcadia_dungeon.hub.tab.admin"};
        if (!isAdmin()) {
            keys = java.util.Arrays.copyOf(keys, ADMIN);
        }
        Component[] labels = new Component[keys.length];
        int total = 0;
        for (int i = 0; i < keys.length; i++) {
            labels[i] = Component.translatable(keys[i]);
            total += font.width(labels[i]) + 16;
        }
        int available = width - margin * 2 - (showTitle(total) ? font.width(title) + 16 : 0);
        float scale = total > available ? available / (float) total : 1;
        int x = width - margin;
        for (int i = keys.length - 1; i >= 0; i--) {
            int w = Math.max(24, Math.round((font.width(labels[i]) + 16) * scale));
            x -= w;
            int index = i;
            addRenderableWidget(new UiButton(x, margin + 2, w, HEADER - 2, labels[i], () -> select(index))
                    .style(UiButton.Style.TAB).accent(Theme.WARM).selected(i == tab));
        }
        tabsLeft = x;
    }

    private boolean showTitle(int tabsWidth) {
        return width - margin * 2 - tabsWidth >= font.width(title) + 16;
    }

    /** Vrai si le joueur est opérateur : l'onglet Administration est montré. */
    public static boolean isAdmin() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return player != null && player.hasPermissions(2);
    }

    private int tabCount() {
        return isAdmin() ? pages.length : ADMIN;
    }

    /** Va à l'onglet {@code index}, avec un fondu court. */
    public void select(int index) {
        if (index == tab || index < 0 || index >= tabCount()) {
            return;
        }
        pages[tab].closed();
        tab = index;
        lastTab = index;
        switchedAt = Anim.now();
        UiSounds.page();
        rebuildWidgets();
    }

    HubState state() {
        return shown;
    }

    Font font() {
        return font;
    }

    Tooltip tooltip() {
        return tooltip;
    }

    <T extends GuiEventListener & Renderable & NarratableEntry> T add(T widget) {
        return addRenderableWidget(widget);
    }

    /** Reconstruit la page (après une action locale qui change ce qui est affiché). */
    void relayout() {
        rebuildWidgets();
    }

    /** Nouvel état reçu : les widgets ne sont refaits que s'il a changé (la saisie garde son focus). */
    public void refresh() {
        if (!Objects.equals(shown, ClientState.INSTANCE.hub())) {
            pages[tab].beforeRebuild();
            rebuildWidgets();
            pages[tab].restoreFocus();
        }
    }

    /** Nouvel état de l'équipement : la page d'équipement est refaite si elle est ouverte. */
    public void refreshGear() {
        if (tab == EQUIPMENT) {
            pages[tab].beforeRebuild();
            rebuildWidgets();
            pages[tab].restoreFocus();
        }
    }

    /** Nouvel état des talents : la page des talents est refaite si elle est ouverte. */
    public void refreshTalents() {
        if (tab == TALENTS) {
            pages[tab].beforeRebuild();
            rebuildWidgets();
            pages[tab].restoreFocus();
        }
    }

    /** Nouveau journal de quêtes : la page des quêtes est refaite si elle est ouverte. */
    public void refreshQuests() {
        if (tab == QUESTS) {
            pages[tab].beforeRebuild();
            rebuildWidgets();
            pages[tab].restoreFocus();
        }
    }

    /** Nouvel état du menu d'administration : la page est refaite si elle est ouverte. */
    public void refreshAdmin() {
        if (tab == ADMIN) {
            pages[tab].beforeRebuild();
            rebuildWidgets();
            pages[tab].restoreFocus();
        }
    }

    /** Page d'administration (auto-test). */
    public AdminPage admin() {
        return (AdminPage) pages[ADMIN];
    }

    /** Survole un nœud de l'arbre de talents (auto-test), {@code null} : aucun. */
    public void hoverTalent(String node) {
        if (pages[TALENTS] instanceof TalentsPage page) {
            page.forceHover(node);
        }
    }

    /** Choisit une pièce de l'équipement (auto-test). */
    public void selectGear(int id) {
        if (pages[EQUIPMENT] instanceof EquipmentPage page) {
            page.select(id);
            if (tab == EQUIPMENT) {
                rebuildWidgets();
            }
        }
    }

    public int tab() {
        return tab;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (shown != null && button == 0 && pages[tab] instanceof TalentsPage page) {
            return page.mouseClicked(mouseX, mouseY);
        }
        if (shown != null && button == 0 && pages[tab] instanceof QuestsPage page) {
            return page.mouseClicked(mouseX, mouseY);
        }
        if (shown != null && button == 0 && pages[tab] instanceof AdminPage page) {
            return page.mouseClicked(mouseX, mouseY);
        }
        return shown != null && button == 0 && pages[tab] instanceof EquipmentPage page
                && page.mouseClicked(mouseX, mouseY);
    }

    @Override
    public void tick() {
        age++;
        if (age % POLL_TICKS == 0) {
            send(new HubRequest());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float open = Anim.easeOut(Anim.progress(openedAt, Theme.SLOW));
        Draw.backdrop(g, width, height, 0.75f + 0.2f * open);
        renderHeader(g);
        if (shown == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), width / 2, height / 2 - 4,
                    width, Theme.TEXT_DIM);
        } else {
            pages[tab].render(g, shown, mouseX, mouseY, partialTick);
        }
        super.render(g, mouseX, mouseY, partialTick);
        // Fondu d'entrée de l'onglet : un voile d'encre qui se lève en 200 ms.
        float fade = 1 - Anim.easeOut(Anim.progress(switchedAt, Theme.NORMAL));
        float veil = Math.max(fade, 1 - open);
        if (veil > 0.01f) {
            g.fill(contentX, contentY, contentX + contentW, contentY + contentH, Theme.alpha(Theme.INK, veil * 0.85f));
        }
        Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.hint"), margin, height - margin - 8,
                width - margin * 2, Theme.TEXT_FAINT);
        for (GuiEventListener child : children()) {
            tooltip.offerWidget(child, mouseX, mouseY);
        }
        tooltip.render(g, font, mouseX, mouseY, width, height);
    }

    private void renderHeader(GuiGraphics g) {
        int y = margin;
        if (tabsLeft - margin >= font.width(title) + 16) {
            Draw.emblem(g, null, margin, y + 5, 1, Theme.COPPER);
            g.drawString(font, title, margin + Draw.EMBLEM + 6, y + 8, Theme.WARM, true);
        }
        Draw.hairline(g, margin, y + HEADER + 1, width - margin * 2, Theme.COPPER_DIM);
    }

    /** Pas de flou ni de fond vanilla : le fond est peint dans {@link #render}. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        boolean typing = pages[tab].typing();
        if (key == InputConstants.KEY_TAB && hasControlDown()) {
            select((tab + (hasShiftDown() ? tabCount() - 1 : 1)) % tabCount());
            return true;
        }
        if (key == InputConstants.KEY_PAGEDOWN) {
            select((tab + 1) % tabCount());
            return true;
        }
        if (key == InputConstants.KEY_PAGEUP) {
            select((tab + tabCount() - 1) % tabCount());
            return true;
        }
        if (!typing && key >= InputConstants.KEY_1 && key <= InputConstants.KEY_8) {
            select(key - InputConstants.KEY_1);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (shown != null && pages[tab].mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        for (HubPage page : pages) {
            page.closed();
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public static void send(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }
}
