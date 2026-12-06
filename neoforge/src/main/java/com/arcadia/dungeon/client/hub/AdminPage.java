package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.HubState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Onglet Administration (opérateurs) : neuf sections, Quêtes (liste, fiche, réglages du renouvellement), Joueurs
 * (journal d'un joueur, réinitialisation), Dialogues (répliques d'un personnage), Triche (niveau, rouages, talents,
 * équipement, quêtes, soin, classe, pour soi ou un joueur en ligne), Butin (tables de butin des coffres, simulateur),
 * Ennemis et Donjons (réglages des définitions du datapack, gardés avec le monde), Export (datapack, import) et
 * Historique (modifications, annulation). L'onglet n'est montré qu'aux
 * opérateurs ; le serveur revérifie la permission à chaque demande et renvoie l'état, avec sa réponse, affichée en
 * haut à droite quelques secondes.
 */
public final class AdminPage extends HubPage {

    public static final int QUESTS = 0;
    public static final int PLAYERS = 1;
    public static final int DIALOGUES = 2;
    public static final int CHEATS = 3;
    public static final int LOOT = 4;
    public static final int ENEMIES = 5;
    public static final int DUNGEONS = 6;
    public static final int EXPORT = 7;
    public static final int HISTORY = 8;
    public static final int NPCS = 9;
    /** Ennemis génériques : création, retouche, suppression en jeu. */
    public static final int CUSTOMS = 10;

    private static final int BAR = 16;
    private static final long ANSWER_MS = 6000;
    private static final String[] SECTIONS = {"arcadia_dungeon.admin.section.quests",
            "arcadia_dungeon.admin.section.players", "arcadia_dungeon.admin.section.dialogues",
            "arcadia_dungeon.admin.section.cheats", "arcadia_dungeon.admin.section.loot",
            "arcadia_dungeon.admin.section.enemies", "arcadia_dungeon.admin.section.dungeons",
            "arcadia_dungeon.admin.section.export", "arcadia_dungeon.admin.section.history",
            "arcadia_dungeon.admin.section.npcs", "arcadia_dungeon.admin.section.customs"};

    private final AdminView[] views = {new AdminQuestsView(this), new AdminPlayersView(this),
            new AdminDialoguesView(this), new AdminCheatView(this), new AdminLootView(this),
            new AdminEnemiesView(this), new AdminDungeonsView(this), new AdminExportView(this),
            new AdminHistoryView(this), new AdminNpcsView(this), new AdminCustomEnemiesView(this)};
    private int section = QUESTS;
    private boolean requested;
    private AdminState answered;
    private boolean contentRequested;
    private com.arcadia.dungeon.net.ContentState contentAnswered;
    private long answeredAt;
    /** Fin des boutons de section : le libellé de droite ne les recouvre pas (la réponse, brève, peut). */
    private int barEnd;
    private Component answer = Component.empty();
    private int answerColor = Theme.TEXT_DIM;

    AdminPage(HubScreen screen) {
        super(screen);
    }

    HubScreen screen() {
        return screen;
    }

    static void send(AdminAction action) {
        HubScreen.send(action);
    }

    @Override
    void init(HubState state) {
        if (!requested) {
            requested = true;
            // Réponse d'une ouverture précédente : pas remontrée.
            answered = ClientState.INSTANCE.admin();
            send(AdminAction.of(AdminAction.REQUEST));
        }
        int bx = x;
        for (int i = 0; i < SECTIONS.length; i++) {
            Component label = Component.translatable(SECTIONS[i]);
            int bw = font().width(label) + 18;
            int index = i;
            screen.add(new UiButton(bx, y, bw, BAR, label, () -> section(index)).selected(i == section)
                    .accent(Theme.WARM));
            bx += bw + 3;
        }
        barEnd = bx;
        AdminState admin = ClientState.INSTANCE.admin();
        if (admin == null) {
            return;
        }
        noteAnswer(admin);
        AdminView view = views[section];
        view.layout(x, y + BAR + 5, w, h - BAR - 5);
        view.init(admin);
    }

    /** Sections Ennemis et Donjons : leur état est demandé une fois par ouverture du hub. */
    void requestContent() {
        if (!contentRequested) {
            contentRequested = true;
            // Réponse d'une ouverture précédente : pas remontrée.
            contentAnswered = ClientState.INSTANCE.content();
            HubScreen.send(com.arcadia.dungeon.net.ContentAction.of(com.arcadia.dungeon.net.ContentAction.REQUEST));
        }
    }

    private void noteAnswer(AdminState admin) {
        if (admin == answered) {
            return;
        }
        answered = admin;
        note(admin.answer(), admin.message());
    }

    private void noteContent(com.arcadia.dungeon.net.ContentState content) {
        if (content == null || content == contentAnswered || !contentRequested) {
            return;
        }
        contentAnswered = content;
        note(content.answer(), content.message());
    }

    private void note(int code, String message) {
        if (code == AdminState.NONE) {
            return;
        }
        answeredAt = System.currentTimeMillis();
        String key = switch (code) {
            case AdminState.SAVED -> "arcadia_dungeon.admin.answer.saved";
            case AdminState.APPLIED -> "arcadia_dungeon.admin.answer.applied";
            case AdminState.LIMITED -> "arcadia_dungeon.admin.answer.limited";
            case AdminState.FULL -> "arcadia_dungeon.admin.answer.full";
            case AdminState.FAILED -> "arcadia_dungeon.admin.answer.failed";
            default -> "arcadia_dungeon.admin.answer.refused";
        };
        answer = message.isEmpty() ? Component.translatable(key)
                : Component.translatable(key).append(" : ").append(com.arcadia.dungeon.model.Problems.list(message));
        boolean good = code == AdminState.SAVED || code == AdminState.APPLIED;
        answerColor = good ? Theme.HEAL
                : code == AdminState.LIMITED ? Theme.TEXT_DIM : Theme.DANGER;
        UiSounds.click(good ? 1.4f : 0.7f);
    }

    /** Change de section (boutons, auto-test). */
    public void section(int index) {
        if (index == section || index < 0 || index >= views.length) {
            return;
        }
        section = index;
        // La réponse montrée concernait l'autre section.
        answeredAt = 0;
        UiSounds.page();
        screen.relayout();
    }

    public int section() {
        return section;
    }

    public AdminQuestsView questsView() {
        return (AdminQuestsView) views[QUESTS];
    }

    public AdminPlayersView playersView() {
        return (AdminPlayersView) views[PLAYERS];
    }

    public AdminCheatView cheatView() {
        return (AdminCheatView) views[CHEATS];
    }

    public AdminLootView lootView() {
        return (AdminLootView) views[LOOT];
    }

    public AdminCustomEnemiesView customsView() {
        return (AdminCustomEnemiesView) views[CUSTOMS];
    }

    public AdminEnemiesView enemiesView() {
        return (AdminEnemiesView) views[ENEMIES];
    }

    public AdminNpcsView npcsView() {
        return (AdminNpcsView) views[NPCS];
    }

    public AdminDungeonsView dungeonsView() {
        return (AdminDungeonsView) views[DUNGEONS];
    }

    public AdminExportView exportView() {
        return (AdminExportView) views[EXPORT];
    }

    public AdminHistoryView historyView() {
        return (AdminHistoryView) views[HISTORY];
    }

    public AdminDialoguesView dialoguesView() {
        return (AdminDialoguesView) views[DIALOGUES];
    }

    /** Texte de la dernière réponse montrée (auto-test). */
    public String answerText() {
        return answer.getString();
    }

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        Font font = font();
        AdminState admin = ClientState.INSTANCE.admin();
        if (admin == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), x + w / 2, y + h / 2,
                    w, Theme.TEXT_DIM);
            return;
        }
        if (admin != answered) {
            noteAnswer(admin);
        }
        noteContent(ClientState.INSTANCE.content());
        long age = System.currentTimeMillis() - answeredAt;
        int room = x + w - barEnd - 10;
        if (answeredAt > 0 && age < ANSWER_MS) {
            float alpha = age > ANSWER_MS - 800 ? (ANSWER_MS - age) / 800f : 1;
            int maxW = w / 2;
            Component text = answer;
            int tw = Math.min(maxW, font.width(text));
            int tx = x + w - tw - 2;
            g.fill(tx - 6, y, x + w, y + BAR, Theme.alpha(Theme.GLASS, alpha));
            g.fill(tx - 6, y + BAR - 1, x + w, y + BAR, Theme.alpha(answerColor, alpha * 0.8f));
            Draw.line(g, font, text, tx, y + 4, maxW, Theme.alpha(answerColor, Math.max(0.1f, alpha)));
        } else if (font.width(Component.translatable("arcadia_dungeon.admin.operator")) < room) {
            Draw.right(g, font, Component.translatable("arcadia_dungeon.admin.operator"), x + w - 2, y + 4,
                    Theme.TEXT_FAINT);
        }
        views[section].render(g, admin, mouseX, mouseY);
    }

    boolean mouseClicked(double mouseX, double mouseY) {
        return ClientState.INSTANCE.admin() != null && views[section].mouseClicked(mouseX, mouseY);
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return ClientState.INSTANCE.admin() != null && views[section].mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    boolean typing() {
        return views[section].typing();
    }

    @Override
    void beforeRebuild() {
        views[section].beforeRebuild();
    }

    @Override
    void restoreFocus() {
        views[section].restoreFocus();
    }

    @Override
    void closed() {
        requested = false;
        contentRequested = false;
        exportView().closed();
        historyView().closed();
    }
}
