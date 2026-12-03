package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.editor.EditorAnswer;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.net.EditorRequest;
import com.arcadia.dungeon.net.EditorState;
import fr.arcadia.build.api.Editor;
import fr.arcadia.build.api.EditorMode;
import fr.arcadia.build.api.EditorModes;
import fr.arcadia.build.api.ImGuiOptions;
import fr.arcadia.build.api.ToolbarLayout;
import fr.arcadia.build.api.WindowRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;

/**
 * Mode « Éditeur de donjon » d'ArcadiaBuild : entrée et sortie par le menu Éditeur &gt; Mode, profil de barre d'outils du
 * mode (outils du donjon et outils de construction utiles), barre du mode avec le choix du kit et de la pièce,
 * Enregistrer et Fermer. Changer de pièce ou fermer avec des modifications non enregistrées demande d'abord quoi en
 * faire : enregistrer, abandonner ou annuler.
 *
 * <p>Les méthodes publiques statiques sont celles qu'appellent la barre, le menu et les fenêtres ; l'auto-test client les
 * appelle aussi.
 */
public final class DungeonEditorMode implements EditorMode {

    public static final ResourceLocation ID = ArcadiaDungeon.id("dungeon_editor");
    public static final DungeonEditorMode INSTANCE = new DungeonEditorMode();
    private static final String AB = "arcadiabuild";
    /** Demandes de liste espacées (le serveur limite aussi). */
    private static final long REQUEST_MS = 2000;
    /** Ticks au plus pendant lesquels on attend l'arrivée pour rouvrir l'éditeur. */
    private static final int REOPEN_TICKS = 200;
    private static final Path LAST = Path.of("config", "arcadia_dungeon-editor.properties");

    /** Ce qu'on attend de faire une fois la question des modifications réglée. */
    public record Pending(String kit, String piece) {
        public boolean close() {
            return piece == null;
        }
    }

    public enum Choice { SAVE, DISCARD, CANCEL }

    private static Pending pending;
    /** Révision de l'état au moment d'envoyer l'enregistrement demandé par la question, -1 si aucun. */
    private static int savingSince = -1;
    /** Ticks avant de continuer après l'enregistrement (le serveur espace ouvrir, enregistrer et fermer), -1 si rien. */
    private static int continueIn = -1;
    private static final int HEAVY_GAP = EditorService.HEAVY_INTERVAL + 2;
    private static String browseKit;
    private static long requestedAt;
    private static String lastKit = "";
    private static String lastPiece = "";
    private static boolean lastLoaded;
    private static boolean reopen;
    private static Object reopenLevel;
    private static int reopenTicks;
    /** Dernier besoin de la fenêtre Marqueur : elle n'est ouverte ou fermée qu'au changement, le joueur garde la main. */
    private static boolean markerWanted;

    private DungeonEditorMode() {}

    // ---------------------------------------------------------------- EditorMode

    @Override public ResourceLocation id() { return ID; }
    @Override public String nameKey() { return "arcadia_dungeon.editor.mode"; }
    @Override public boolean hasBar() { return true; }

    @Override
    public void onEnter() {
        // fermée à l'entrée : elle s'ouvre avec l'outil Marqueur ou un marqueur choisi (voir markerWindow)
        WindowRegistry.setOpen(MarkerWindow.ID, false);
        markerWanted = false;
        requestCatalog(true);
    }

    @Override
    public void onExit() {
        // une téléportation fait sortir du mode : une suite d'enregistrement en cours est gardée
        if (continueIn < 0) {
            pending = null;
            savingSince = -1;
        }
    }

    @Override
    public void onMenuEnter() {
        enter();
    }

    @Override
    public void onMenuExit() {
        requestClose();
    }

    @Override
    public ToolbarLayout toolbar() {
        return new ToolbarLayout("arcadia_dungeon.editor.toolbar.profile", List.of(
                new ToolbarLayout.Group("arcadia_dungeon.editor.toolbar.dungeon", 0xb87333, List.of(
                        ArcadiaBuildIntegration.MARKER, ArcadiaBuildIntegration.LINK,
                        ArcadiaBuildIntegration.REMOVE, ArcadiaBuildIntegration.MOVE)),
                new ToolbarLayout.Group("arcadia_dungeon.atelier.build.group", 0x4fb3a5, List.of(
                        ArcadiaBuildIntegration.ATELIER)),
                new ToolbarLayout.Group("arcadia_dungeon.editor.toolbar.select", 0x4772b3, List.of(
                        ab("box_select"), ab("magic_select"), ab("wand"))),
                new ToolbarLayout.Group("arcadia_dungeon.editor.toolbar.build", 0xe87d0d, List.of(
                        ab("draw"), ab("floodfill"), ab("painter"), ab("erase"), ab("extrude"),
                        ab("clone"), ab("move"), ab("stack"), ab("mirror"))),
                new ToolbarLayout.Group("arcadia_dungeon.editor.toolbar.shape", 0xb35ab3, List.of(ab("shape"))),
                new ToolbarLayout.Group("arcadia_dungeon.editor.toolbar.utility", 0x8c8c8c, List.of(ab("ruler")))));
    }

    private static ResourceLocation ab(String path) {
        return ResourceLocation.fromNamespaceAndPath(AB, path);
    }

    @Override
    public void renderBar(ImGuiOptions ui) {
        EditorState s = EditorClientState.state();
        if (s == null || !s.active()) {
            ui.label("arcadia_dungeon.editor.bar.opening");
            if (s != null && !s.answer().isEmpty()) {
                // « Atelier en préparation… » pendant que le serveur charge et pose la pièce, ou la raison d'un refus.
                ui.text(I18n.get(s.answer()) + (s.detail().isEmpty() ? "" : " : " + com.arcadia.dungeon.model.Problems.list(s.detail()).getString()));
            }
            if (ui.smallButton("arcadia_dungeon.editor.bar.leave")) {
                EditorModes.exit();
            }
            return;
        }
        List<String> catalog = EditorClientState.catalog();
        if (catalog.isEmpty()) {
            requestCatalog(false);
        }
        List<String> kits = kits(catalog);
        if (!kits.contains(s.kit())) {
            kits.add(0, s.kit());
        }
        if (browseKit == null || !kits.contains(browseKit)) {
            browseKit = s.kit();
        }
        int kitIndex = ui.comboRaw("arcadia_dungeon.editor.bar.kit", kits.indexOf(browseKit), kits);
        if (kitIndex >= 0 && kitIndex < kits.size()) {
            browseKit = kits.get(kitIndex);
        }
        List<String[]> pieces = pieces(catalog, browseKit);
        List<String> names = new ArrayList<>();
        boolean sameKit = browseKit.equals(s.kit());
        int pieceIndex = -1;
        if (!sameKit) {
            names.add(I18n.get("arcadia_dungeon.editor.bar.choose"));
            pieceIndex = 0;
        }
        for (String[] p : pieces) {
            if (sameKit && p[1].equals(s.piece())) {
                pieceIndex = names.size();
            }
            names.add(p[1] + " (" + p[2] + ")");
        }
        if (pieceIndex < 0) {
            pieceIndex = names.size();
            names.add(s.piece());
        }
        int chosen = ui.comboRaw("arcadia_dungeon.editor.bar.piece", pieceIndex, names);
        int offset = sameKit ? 0 : 1;
        if (chosen != pieceIndex && chosen - offset >= 0 && chosen - offset < pieces.size()) {
            choose(browseKit, pieces.get(chosen - offset)[1]);
        }
        ui.text("v" + s.version());
        ui.label(s.dirty() ? "arcadia_dungeon.editor.bar.unsaved" : "arcadia_dungeon.editor.bar.saved");
        if (ui.smallButton("arcadia_dungeon.editor.action.save")) {
            save(false);
        }
        if (ui.smallButton("arcadia_dungeon.editor.action.close")) {
            requestClose();
        }
        if (!s.answer().isEmpty()) {
            ui.text(I18n.get(s.answer()) + (s.detail().isEmpty() ? "" : " : " + com.arcadia.dungeon.model.Problems.list(s.detail()).getString()));
        }
        if (pending != null) {
            ui.separator();
            if (savingSince >= 0) {
                ui.label("arcadia_dungeon.editor.bar.saving");
            } else {
                ui.label(pending.close() ? "arcadia_dungeon.editor.bar.ask_close" : "arcadia_dungeon.editor.bar.ask_switch");
                if (ui.smallButton("arcadia_dungeon.editor.bar.ask_save")) {
                    resolve(Choice.SAVE);
                }
                if (ui.smallButton("arcadia_dungeon.editor.bar.ask_discard")) {
                    resolve(Choice.DISCARD);
                }
                if (ui.smallButton("arcadia_dungeon.editor.bar.ask_cancel")) {
                    resolve(Choice.CANCEL);
                }
            }
        }
    }

    // ---------------------------------------------------------------- actions (barre, menu, fenêtres)

    /**
     * Entrée dans le mode (menu) : la pièce ouverte, sinon la dernière éditée, sinon la première du kit par défaut
     * ({@link EditorService#DEFAULT_KIT}, choisie par le serveur).
     */
    public static void enter() {
        EditorModes.enter(ID);
        if (!EditorClientState.active()) {
            loadLast();
            open(lastKit, lastPiece);
        }
    }

    /** Ouvre cette pièce ou y passe ; avec des modifications non enregistrées, pose d'abord la question. */
    public static void choose(String kit, String piece) {
        EditorState s = EditorClientState.state();
        if (s == null || !s.active()) {
            EditorModes.enter(ID);
            open(kit, piece);
            return;
        }
        if (s.kit().equals(kit) && s.piece().equals(piece)) {
            return;
        }
        if (s.dirty()) {
            pending = new Pending(kit, piece);
            savingSince = -1;
            return;
        }
        send(new Pending(kit, piece), false);
    }

    /** Fermer (bouton, menu) : la session, puis le mode ; avec des modifications non enregistrées, pose d'abord la question. */
    public static void requestClose() {
        EditorState s = EditorClientState.state();
        if (s == null || !s.active()) {
            if (EditorModes.active().map(m -> m.id().equals(ID)).orElse(false)) {
                EditorModes.exit();
            }
            return;
        }
        if (s.dirty()) {
            pending = new Pending(null, null);
            savingSince = -1;
            return;
        }
        send(new Pending(null, null), false);
    }

    /** Réponse à la question : enregistrer puis continuer, abandonner les modifications, ou ne rien faire. */
    public static void resolve(Choice choice) {
        Pending p = pending;
        if (p == null) {
            return;
        }
        switch (choice) {
            case CANCEL -> {
                pending = null;
                savingSince = -1;
                continueIn = -1;
            }
            case DISCARD -> {
                pending = null;
                savingSince = -1;
                continueIn = -1;
                send(p, true);
            }
            case SAVE -> {
                savingSince = EditorClientState.revision();
                save(false);
            }
        }
    }

    public static void save(boolean export) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("export", export);
        session(EditorService.OP_SAVE, tag);
    }

    /** Type du marqueur à poser, comme le choix « Type » de l'outil Marqueur ; faux pour un type inconnu. */
    public static boolean draftType(String typeId) {
        int index = MarkerDraft.TYPE_IDS.indexOf(typeId);
        if (index < 0) {
            return false;
        }
        MarkerDraft.INSTANCE.setType(index);
        MarkerDraft.INSTANCE.id = "";
        return true;
    }

    /** Question en attente, {@code null} si aucune. */
    public static Pending pending() {
        return pending;
    }

    public static boolean active() {
        return EditorModes.active().map(m -> m.id().equals(ID)).orElse(false);
    }

    // ---------------------------------------------------------------- tick (ArcadiaBuildClient)

    /** Suite d'une question : l'enregistrement demandé a répondu. Réouverture de l'éditeur après une téléportation. */
    static void tick(Object level, boolean stable) {
        markerWindow();
        EditorState s = EditorClientState.state();
        if (continueIn >= 0 && --continueIn < 0) {
            Pending p = pending;
            pending = null;
            savingSince = -1;
            if (p != null) {
                send(p, false);
            }
        }
        if (pending != null && savingSince >= 0 && continueIn < 0 && s != null && EditorClientState.revision() > savingSince) {
            if (EditorAnswer.SAVED.key().equals(s.answer()) && !s.dirty()) {
                continueIn = HEAVY_GAP;
            } else if (EditorAnswer.SAVE_REFUSED.key().equals(s.answer()) || EditorAnswer.SAVE_FAILED.key().equals(s.answer())
                    || EditorAnswer.RATE_LIMITED.key().equals(s.answer())) {
                // les raisons restent affichées dans la barre ; la question est retirée
                pending = null;
                savingSince = -1;
            }
        }
        if (s != null && s.active() && (!s.kit().equals(lastKit) || !s.piece().equals(lastPiece))) {
            lastKit = s.kit();
            lastPiece = s.piece();
            lastLoaded = true;
            storeLast();
        }
        if (reopen) {
            if (Editor.isOpen() && level != reopenLevel) {
                reopen = false;
            } else if (level != null && level != reopenLevel && stable) {
                Editor.open();
                reopen = false;
            } else if (++reopenTicks > REOPEN_TICKS) {
                reopen = false;
            }
        }
    }

    /** Plus aucun marqueur choisi (la fenêtre Marqueur se ferme si l'outil Marqueur n'est pas actif). */
    public static void deselect() {
        EditorClient.selected = null;
    }

    /**
     * Ouvre la fenêtre Marqueur quand l'outil Marqueur devient actif ou qu'un marqueur est choisi, la ferme quand ni l'un
     * ni l'autre ne l'est plus. Seuls les changements comptent : le joueur peut la fermer ou la rouvrir entre-temps.
     */
    private static void markerWindow() {
        boolean inMode = EditorModes.active().map(m -> m.id().equals(ID)).orElse(false);
        boolean wanted = inMode && (ArcadiaBuildIntegration.MARKER.equals(Editor.activeTool()) || EditorClient.selected != null);
        if (wanted != markerWanted) {
            markerWanted = wanted;
            WindowRegistry.setOpen(MarkerWindow.ID, wanted);
        }
    }

    // ---------------------------------------------------------------- envoi

    private static void open(String kit, String piece) {
        CompoundTag tag = new CompoundTag();
        tag.putString("kit", kit == null ? "" : kit);
        tag.putString("piece", piece == null ? "" : piece);
        session(EditorService.OP_OPEN, tag);
    }

    private static void send(Pending p, boolean discard) {
        if (p.close()) {
            session(EditorService.OP_CLOSE, null);
            return;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("kit", p.kit());
        tag.putString("piece", p.piece());
        tag.putBoolean("discard", discard);
        session(EditorService.OP_SWITCH, tag);
    }

    private static void session(String op, CompoundTag tag) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        // Ouvrir et fermer téléportent le joueur, ce qui ferme l'éditeur : il se rouvre à l'arrivée.
        if (Editor.isOpen() && (EditorService.OP_OPEN.equals(op) || EditorService.OP_CLOSE.equals(op)
                || EditorService.OP_SWITCH.equals(op))) {
            reopen = true;
            reopenLevel = mc.level;
            reopenTicks = 0;
        }
        EditorClient.session(mc.player, op, tag);
    }

    private static void requestCatalog(boolean force) {
        long now = System.currentTimeMillis();
        if (force || now - requestedAt > REQUEST_MS) {
            requestedAt = now;
            if (Minecraft.getInstance().getConnection() != null) {
                PacketDistributor.sendToServer(new EditorRequest());
            }
        }
    }

    // ---------------------------------------------------------------- catalogue

    static List<String> kits(List<String> catalog) {
        Set<String> kits = new LinkedHashSet<>();
        for (String entry : catalog) {
            String[] parts = entry.split("\\|");
            if (parts.length == 3) {
                kits.add(parts[0]);
            }
        }
        return new ArrayList<>(kits);
    }

    /** Pièces d'un kit : {kit, pièce, kind}. */
    static List<String[]> pieces(List<String> catalog, String kit) {
        List<String[]> out = new ArrayList<>();
        for (String entry : catalog) {
            String[] parts = entry.split("\\|");
            if (parts.length == 3 && Objects.equals(parts[0], kit)) {
                out.add(parts);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- dernière pièce

    private static void loadLast() {
        if (lastLoaded) {
            return;
        }
        lastLoaded = true;
        Path file = FMLPaths.GAMEDIR.get().resolve(LAST);
        if (!Files.isRegularFile(file)) {
            return;
        }
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(in);
            lastKit = p.getProperty("kit", "");
            lastPiece = p.getProperty("piece", "");
        } catch (IOException | IllegalArgumentException e) {
            ArcadiaDungeon.LOGGER.warn("Éditeur : {} illisible", file, e);
        }
    }

    private static void storeLast() {
        Path file = FMLPaths.GAMEDIR.get().resolve(LAST);
        Properties p = new Properties();
        p.setProperty("kit", lastKit);
        p.setProperty("piece", lastPiece);
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(out, "Arcadia Dungeon : dernière pièce ouverte dans l'éditeur de donjon");
            }
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("Éditeur : écriture de {} impossible", file, e);
        }
    }

    /** Oublie la dernière pièce (auto-test : chaque course part de la pièce par défaut). */
    public static void forgetLast() {
        lastKit = "";
        lastPiece = "";
        lastLoaded = true;
        try {
            Files.deleteIfExists(FMLPaths.GAMEDIR.get().resolve(LAST));
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("Éditeur : {} non supprimé", LAST, e);
        }
    }
}
