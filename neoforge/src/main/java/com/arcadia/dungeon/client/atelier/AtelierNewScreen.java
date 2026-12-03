package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelTemplates;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Assistant « Nouveau modèle » de l'Atelier : identifiant, nom affiché, taille de texture et point de départ (vide,
 * gabarit maison, copie d'un modèle, fichier {@code .bbmodel} du dossier d'import). Rien n'est envoyé au serveur :
 * le modèle créé est un brouillon local, ouvert dans l'éditeur ; il devient un modèle personnalisé du serveur à sa
 * première publication. Tout se fait à la souris ou au clavier (Tab, flèches, Entrée, Échap).
 */
public final class AtelierNewScreen extends Screen {

    static final String K = "arcadia_dungeon.atelier.new.";
    static final int W = 430, H = 252, BAR = 20, PAD = 10, FIELD_W = 180, ROW = 14;
    public static final int[] SIZES = {16, 32, 64, 128, 256, 512};
    /** Points de départ, dans l'ordre de la liste : les gabarits, puis la copie et l'import. */
    public static final List<String> STARTS = List.of("empty", "humanoid", "quadruped", "flyer", "object", "block",
            "duplicate", "import");

    /** Modèle ouvert d'où vient l'assistant (on y revient à l'annulation) ; vide : la liste des modèles. */
    private final String back;
    private final AtelierUi.Fades fades = new AtelierUi.Fades();
    private final List<String> models = new ArrayList<>();
    private final List<String> files = new ArrayList<>();
    private String id = "";
    private String name = "";
    private int size = 2;
    private int start = 1;
    private int source;
    private boolean fill = true;
    /** Champ qui reçoit le texte : 0 identifiant, 1 nom affiché. */
    private int focus;
    private String failure = "";
    /** Vrai pendant la lecture d'un fichier d'import hors du fil de rendu : un second « Créer » attend. */
    private boolean reading;
    private ModelTemplates.Kind sampleKind;
    private ModelDefinition sample;
    private boolean closing;

    public AtelierNewScreen(String back) {
        super(Component.translatable(K + "title"));
        this.back = back;
    }

    // ---------------------------------------------------------------- géométrie

    private int listX() {
        return AtelierNewLayout.listX(this.width);
    }

    private int listW() {
        return AtelierNewLayout.listW(this.width);
    }

    private int listY() {
        return AtelierNewLayout.listY(this.height);
    }

    /** Rectangle {x, y, l, h} d'un contrôle : {@code id}, {@code name}, {@code size.N}, {@code start.<nom>}, … */
    public int[] rect(String what) {
        return AtelierNewLayout.rect(this.font, this.width, this.height, what);
    }

    private boolean over(String what, double mx, double my) {
        int[] r = rect(what);
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    // ---------------------------------------------------------------- état

    @Override
    protected void init() {
        AtelierScale.apply(this.minecraft);
        this.width = this.minecraft.getWindow().getGuiScaledWidth();
        this.height = this.minecraft.getWindow().getGuiScaledHeight();
        models.clear();
        models.addAll(ModelLibrary.customIds());
        models.addAll(ModelLibrary.ids());
        files.clear();
        files.addAll(AtelierClient.imports());
        AtelierClient.rescanDrafts();
    }

    public String id() {
        return id;
    }

    public String startId() {
        return STARTS.get(start);
    }

    /** Copie ou import : modèle ou fichier choisi comme source ; vide s'il n'y en a pas. */
    public String source() {
        List<String> list = sources();
        return list.isEmpty() ? "" : list.get(Math.floorMod(source, list.size()));
    }

    /** Choisit par son nom la source d'une copie ou d'un import ; faux si elle n'est pas proposée. */
    public boolean pickSource(String name) {
        int index = sources().indexOf(name);
        if (index >= 0) {
            source = index;
        }
        return index >= 0;
    }

    private List<String> sources() {
        return startId().equals("duplicate") ? models : startId().equals("import") ? files : List.of();
    }

    /** Clé du problème qui empêche de créer (identifiant vide, invalide ou pris ; source absente), vide sinon. */
    public String problem() {
        if (id.isEmpty()) {
            return "id_empty";
        }
        if (!ModelLimits.custom(id)) {
            return ModelLimits.known(id) ? "id_taken" : "id_invalid";
        }
        if (ModelLibrary.exists(id) || AtelierClient.hasDraft(id) || AtelierTabs.find(id) != null) {
            return "id_taken";
        }
        if (!sources().isEmpty() || startId().equals("duplicate") || startId().equals("import")) {
            return source().isEmpty() ? "no_source" : "";
        }
        return "";
    }

    /** Message d'échec de la dernière création (import illisible…), vide sinon. */
    public String failure() {
        return failure;
    }

    public void type(String text, boolean intoName) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (intoName) {
                if (c >= ' ' && c != 127 && c != '"' && c != '\\' && name.length() < ModelLimits.MAX_LABEL) {
                    name += c;
                }
            } else {
                c = c == ' ' || c == '-' ? '_' : Character.toLowerCase(c);
                if ((c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_')
                        && id.length() < ModelLimits.MAX_CUSTOM_ID) {
                    id += c;
                }
            }
        }
        failure = "";
    }

    private void pick(int index) {
        start = Math.max(0, Math.min(STARTS.size() - 1, index));
        source = 0;
        failure = "";
        ModelTemplates.Kind kind = ModelTemplates.Kind.byId(startId());
        if (kind != null && SIZES[size] < kind.minTexture()) {
            // Le dépliage du gabarit ne tient pas dans une texture plus petite.
            for (int i = 0; i < SIZES.length; i++) {
                if (SIZES[i] >= kind.minTexture()) {
                    size = i;
                    break;
                }
            }
        }
    }

    /** Crée le brouillon et l'ouvre dans l'éditeur ; sans effet tant qu'un problème reste. */
    public void create() {
        if (!problem().isEmpty()) {
            UiSounds.tick(0.6f);
            return;
        }
        ModelTemplates.Kind kind = ModelTemplates.Kind.byId(startId());
        AtelierDoc doc;
        if (kind != null) {
            int side = Math.max(SIZES[size], kind.minTexture());
            ModelDefinition model = ModelTemplates.create(kind, side, side);
            doc = new AtelierDoc(id, model, fill ? ModelTemplates.fill(model)
                    : ModelTemplates.blank(model.textureWidth(), model.textureHeight()));
        } else if (startId().equals("duplicate")) {
            AtelierDoc other = AtelierClient.current(source());
            if (other == null) {
                failure = I18n.get(K + "no_source");
                return;
            }
            doc = new AtelierDoc(id, other.model(), other.pixels().clone());
        } else {
            ModelDefinition empty = ModelTemplates.create(ModelTemplates.Kind.EMPTY, SIZES[size], SIZES[size]);
            doc = new AtelierDoc(id, empty, ModelTemplates.blank(SIZES[size], SIZES[size]));
            String refused = AtelierClient.importFile(doc, source());
            if (!refused.isEmpty()) {
                failure = refused;
                UiSounds.tick(0.6f);
                return;
            }
            doc = new AtelierDoc(id, doc.model(), doc.pixels());
        }
        finish(doc);
    }

    /**
     * Création demandée à la souris ou au clavier : un import est lu et analysé hors du fil de rendu, puis l'éditeur
     * s'ouvre ; les autres départs ne lisent aucun fichier et passent par {@link #create}.
     */
    private void createLater() {
        if (!startId().equals("import") || !problem().isEmpty()) {
            create();
            return;
        }
        if (reading) {
            return;
        }
        reading = true;
        String wanted = id;
        ModelDefinition empty = ModelTemplates.create(ModelTemplates.Kind.EMPTY, SIZES[size], SIZES[size]);
        AtelierDoc read = new AtelierDoc(id, empty, ModelTemplates.blank(SIZES[size], SIZES[size]));
        AtelierClient.importFileLater(read, source(), refused -> {
            reading = false;
            if (this.minecraft == null || this.minecraft.screen != this || !wanted.equals(id)
                    || !problem().isEmpty()) {
                // Assistant fermé ou identifiant changé pendant la lecture : rien n'est créé.
                return;
            }
            if (!refused.isEmpty()) {
                failure = refused;
                UiSounds.tick(0.6f);
                return;
            }
            finish(new AtelierDoc(id, read.model(), read.pixels()));
        });
    }

    private void finish(AtelierDoc doc) {
        doc.displayName = ModelLimits.cleanLabel(name);
        doc.dirty = true;
        AtelierClient.saveDraft(doc);
        AtelierTabs.add(doc); // déjà connu des onglets : pas d'annonce « brouillon récupéré » pour un modèle neuf
        UiSounds.click(1.2f);
        this.minecraft.setScreen(new AtelierScreen(doc));
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, this.width, this.height, AtelierTheme.INK, AtelierTheme.INK_LOW);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g, mouseX, mouseY, partial);
        fades.frame();
        int x0 = AtelierNewLayout.left(this.width);
        int y0 = AtelierNewLayout.top(this.height);
        int w = AtelierNewLayout.panelW(this.width);
        AtelierUi.shadow(g, x0, y0, w, H);
        AtelierUi.floating(g, x0, y0, w, H);
        g.fill(x0 + 1, y0 + 1, x0 + w - 1, y0 + BAR, AtelierTheme.HEADER);
        g.fillGradient(x0 + 1, y0 + 1, x0 + w - 1, y0 + BAR, AtelierTheme.PANEL_LIGHT, 0x00FFD08A);
        g.fill(x0 + 1, y0 + BAR - 1, x0 + w - 1, y0 + BAR, AtelierTheme.EDGE_BOTTOM);
        AtelierIcons.draw(g, AtelierIcons.PLUS, x0 + 4, y0 + 2, 16, AtelierTheme.BRONZE);
        AtelierUi.label(g, this.font, this.title.getString().toUpperCase(Locale.ROOT), x0 + 24, y0, w - 50, BAR,
                AtelierTheme.BRONZE);
        int[] c = rect("close");
        float closeHover = fades.get("close", over("close", mouseX, mouseY));
        AtelierUi.ghost(g, c[0], c[1], c[2], c[3], closeHover, false);
        AtelierIcons.draw(g, AtelierIcons.CLOSE, c[0], c[1], 16,
                AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, closeHover));

        int x = x0 + PAD;
        int y = y0 + BAR + PAD;
        String problem = problem();
        field(g, "id", K + "id", id, I18n.get(K + "id.hint"), 0, mouseX, mouseY,
                problem.startsWith("id_") && !id.isEmpty());
        AtelierUi.small(g, this.font, AtelierUi.fit(this.font, I18n.get(K + "id.rule", ModelLimits.MAX_CUSTOM_ID),
                FIELD_W), x, y + 30,
                AtelierTheme.TEXT_FAINT);
        field(g, "name", K + "name", name, I18n.get(K + "name.hint"), 1, mouseX, mouseY, false);

        AtelierUi.small(g, this.font, I18n.get(K + "texture"), x, y + 80, AtelierTheme.TEXT_DIM);
        ModelTemplates.Kind kind = ModelTemplates.Kind.byId(startId());
        boolean sized = !startId().equals("duplicate");
        for (int i = 0; i < SIZES.length; i++) {
            int[] r = rect("size." + i);
            boolean allowed = sized && (kind == null || SIZES[i] >= kind.minTexture());
            float hover = fades.get("size" + i, allowed && over("size." + i, mouseX, mouseY));
            AtelierUi.control(g, r[0], r[1], r[2], r[3], hover, allowed && i == size);
            String text = String.valueOf(SIZES[i]);
            g.drawString(this.font, text, r[0] + (r[2] - this.font.width(text)) / 2, r[1] + (r[3] - 7) / 2,
                    !allowed ? AtelierTheme.alpha(AtelierTheme.TEXT_OFF, 0.5f) : i == size ? AtelierTheme.TEXT
                            : AtelierTheme.TEXT_DIM, false);
        }
        int[] f = rect("fill");
        boolean canFill = kind != null && kind != ModelTemplates.Kind.EMPTY;
        float fillHover = fades.get("fill", canFill && over("fill", mouseX, mouseY));
        AtelierUi.control(g, f[0], f[1] + 1, 12, 12, fillHover, canFill && fill);
        if (canFill && fill) {
            AtelierIcons.draw(g, AtelierIcons.CHECK, f[0] - 2, f[1] - 1, 16, AtelierTheme.TEXT);
        }
        AtelierUi.label(g, this.font, I18n.get(K + "fill"), f[0] + 17, f[1], FIELD_W - 17, ROW,
                canFill ? AtelierTheme.TEXT : AtelierTheme.TEXT_OFF);
        AtelierUi.small(g, this.font, AtelierUi.fit(this.font, I18n.get(K + "fill.hint"), FIELD_W), x, y + 136,
                AtelierTheme.TEXT_FAINT);

        // Points de départ.
        AtelierUi.small(g, this.font, I18n.get(K + "start"), listX(), y, AtelierTheme.TEXT_DIM);
        AtelierUi.well(g, listX() - 2, listY() - 2, listW() + 4, STARTS.size() * ROW + 4, 0, 0);
        for (int i = 0; i < STARTS.size(); i++) {
            int[] r = rect("start." + STARTS.get(i));
            float hover = fades.get("start" + i, over("start." + STARTS.get(i), mouseX, mouseY));
            AtelierUi.row(g, r[0], r[1], r[2], r[3], hover, i == start);
            int icon = switch (STARTS.get(i)) {
                case "empty" -> AtelierIcons.BONE;
                case "humanoid" -> AtelierIcons.PERSON;
                case "duplicate" -> AtelierIcons.COPY;
                case "import" -> AtelierIcons.IMPORT;
                default -> AtelierIcons.CUBE;
            };
            AtelierIcons.draw(g, icon, r[0] + 2, r[1] - 1, 16, i == start ? AtelierTheme.ARCANE
                    : AtelierTheme.TEXT_DIM);
            AtelierUi.label(g, this.font, I18n.get(K + "start." + STARTS.get(i)), r[0] + 20, r[1], r[2] - 24, r[3],
                    i == start ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
        }
        int below = listY() + STARTS.size() * ROW + 6;
        if (kind != null) {
            if (sampleKind != kind) {
                // Exemple du gabarit construit une fois par choix, pas à chaque image.
                sample = ModelTemplates.create(kind, 64, 64);
                sampleKind = kind;
            }
            AtelierUi.small(g, this.font, AtelierUi.fit(this.font, I18n.get(K + "about." + startId()),
                    listW()), listX(), below, AtelierTheme.TEXT_DIM);
            AtelierUi.small(g, this.font, AtelierUi.fit(this.font, I18n.get(K + "bones", sample.bones().size(),
                    sample.cubeCount(), String.join(", ", sample.boneNames())), listW()), listX(), below + 10,
                    AtelierTheme.TEXT_FAINT);
        } else {
            AtelierUi.small(g, this.font, I18n.get(K + "source." + startId()), listX(), below, AtelierTheme.TEXT_DIM);
            int[] p = rect("source.prev");
            int[] n = rect("source.next");
            AtelierUi.well(g, p[0] + 18, p[1], n[0] - p[0] - 20, p[3], 0, source().isEmpty() ? 2 : 0);
            AtelierUi.label(g, this.font, source().isEmpty() ? I18n.get(K + "source.none") : source(), p[0] + 22,
                    p[1], n[0] - p[0] - 28, p[3], source().isEmpty() ? AtelierTheme.TEXT_OFF : AtelierTheme.TEXT);
            AtelierUi.ghost(g, p[0], p[1], 16, p[3], fades.get("prev", over("source.prev", mouseX, mouseY)), false);
            AtelierIcons.draw(g, AtelierIcons.CHEVRON_LEFT, p[0], p[1], 16, AtelierTheme.TEXT_DIM);
            AtelierUi.ghost(g, n[0], n[1], 16, n[3], fades.get("next", over("source.next", mouseX, mouseY)), false);
            AtelierIcons.draw(g, AtelierIcons.CHEVRON_RIGHT, n[0], n[1], 16, AtelierTheme.TEXT_DIM);
        }

        // Pied : problème à gauche, actions à droite.
        int[] create = rect("create");
        int[] cancel = rect("cancel");
        g.fill(x0 + PAD, create[1] - 8, x0 + w - PAD, create[1] - 7, AtelierTheme.SEPARATOR);
        String message = !failure.isEmpty() ? failure : problem.isEmpty() ? I18n.get(K + "ready", id)
                : I18n.get(K + problem, id);
        int tint = !failure.isEmpty() || problem.equals("id_taken") || problem.equals("id_invalid")
                ? AtelierTheme.DANGER : problem.isEmpty() ? AtelierTheme.SUCCESS : AtelierTheme.TEXT_DIM;
        AtelierUi.label(g, this.font, message, x, create[1], cancel[0] - x - 8, create[3], tint);
        AtelierUi.ghost(g, cancel[0], cancel[1], cancel[2], cancel[3],
                Math.max(0.35f, fades.get("cancel", over("cancel", mouseX, mouseY))), false);
        center(g, I18n.get(K + "cancel"), cancel, AtelierTheme.TEXT);
        if (problem.isEmpty()) {
            AtelierUi.primary(g, create[0], create[1], create[2], create[3],
                    fades.get("create", over("create", mouseX, mouseY)));
            center(g, I18n.get(K + "create"), create, AtelierTheme.ON_GOLD);
        } else {
            AtelierUi.control(g, create[0], create[1], create[2], create[3], 0, false);
            center(g, I18n.get(K + "create"), create, AtelierTheme.alpha(AtelierTheme.TEXT_OFF, 0.6f));
        }
    }

    private void center(GuiGraphics g, String text, int[] r, int color) {
        g.drawString(this.font, text, r[0] + (r[2] - this.font.width(text)) / 2, r[1] + (r[3] - 7) / 2, color, false);
    }

    private void field(GuiGraphics g, String what, String labelKey, String value, String hint, int index, int mouseX,
                       int mouseY, boolean wrong) {
        int[] r = rect(what);
        AtelierUi.small(g, this.font, I18n.get(labelKey), r[0], r[1] - 11, AtelierTheme.TEXT_DIM);
        AtelierUi.well(g, r[0], r[1], r[2], r[3], fades.get(what, over(what, mouseX, mouseY)),
                wrong ? 2 : focus == index ? 1 : 0);
        String tail = value;
        while (this.font.width(tail) > r[2] - 12 && tail.length() > 1) {
            tail = tail.substring(1);
        }
        if (value.isEmpty()) {
            AtelierUi.label(g, this.font, hint, r[0] + 5, r[1], r[2] - 10, r[3], AtelierTheme.TEXT_OFF);
        } else {
            AtelierUi.text(g, this.font, tail, r[0] + 5, r[1] + (r[3] - 7) / 2, AtelierTheme.TEXT);
        }
        if (focus == index && System.currentTimeMillis() / 500 % 2 == 0) {
            int cx = r[0] + 5 + (value.isEmpty() ? 0 : this.font.width(tail) + 1);
            g.fill(cx, r[1] + 3, cx + 1, r[1] + r[3] - 3, AtelierTheme.AMBER);
        }
    }

    // ---------------------------------------------------------------- entrées

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) {
            return super.mouseClicked(mx, my, button);
        }
        if (over("close", mx, my) || over("cancel", mx, my)) {
            UiSounds.click(1f);
            onClose();
        } else if (over("create", mx, my)) {
            createLater();
        } else if (over("id", mx, my)) {
            focus = 0;
        } else if (over("name", mx, my)) {
            focus = 1;
        } else if (over("fill", mx, my)) {
            fill = !fill;
            UiSounds.click(1f);
        } else if (!sources().isEmpty() && over("source.prev", mx, my)) {
            source--;
            UiSounds.click(1f);
        } else if (!sources().isEmpty() && over("source.next", mx, my)) {
            source++;
            UiSounds.click(1f);
        } else {
            for (int i = 0; i < SIZES.length; i++) {
                ModelTemplates.Kind kind = ModelTemplates.Kind.byId(startId());
                if (over("size." + i, mx, my) && (kind == null || SIZES[i] >= kind.minTexture())) {
                    size = i;
                    UiSounds.click(1f);
                    return true;
                }
            }
            for (int i = 0; i < STARTS.size(); i++) {
                if (over("start." + STARTS.get(i), mx, my)) {
                    pick(i);
                    UiSounds.click(1f);
                    return true;
                }
            }
            return super.mouseClicked(mx, my, button);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> createLater();
            case GLFW.GLFW_KEY_TAB -> focus = 1 - focus;
            case GLFW.GLFW_KEY_UP -> pick(start - 1);
            case GLFW.GLFW_KEY_DOWN -> pick(start + 1);
            case GLFW.GLFW_KEY_PAGE_UP -> source--;
            case GLFW.GLFW_KEY_PAGE_DOWN -> source++;
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (focus == 0 && !id.isEmpty()) {
                    id = Screen.hasControlDown() ? "" : id.substring(0, id.length() - 1);
                } else if (focus == 1 && !name.isEmpty()) {
                    name = Screen.hasControlDown() ? "" : name.substring(0, name.length() - 1);
                }
                failure = "";
            }
            case GLFW.GLFW_KEY_V -> {
                if (!Screen.hasControlDown()) {
                    return super.keyPressed(key, scan, mods);
                }
                type(this.minecraft.keyboardHandler.getClipboard(), focus == 1);
            }
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        type(String.valueOf(c), focus == 1);
        return true;
    }

    @Override
    public void onClose() {
        AtelierClient.open(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        super.removed();
        closing = true;
        AtelierScale.restore(this.minecraft);
    }

    @Override
    public void resize(net.minecraft.client.Minecraft mc, int w, int h) {
        if (closing) {
            return;
        }
        AtelierScale.apply(mc);
        super.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }
}
