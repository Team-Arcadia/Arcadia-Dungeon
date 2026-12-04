package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierAnim;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierListScreen;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.model.ModelDefinition;
import fr.arcadia.build.api.Editor;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.function.Consumer;

import static com.arcadia.dungeon.selftest.AtelierScenarioCreate.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioAnim.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioEdit.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioFiles.*;

/**
 * Atelier de modèles piloté de bout en bout depuis ArcadiaBuild : outil « Atelier de modèles » de la palette, liste
 * des modèles, ouverture, puis l'éditeur manié par ses vraies entrées (clics sur les boutons, les lignes de l'arbre et
 * les fenêtres de choix, glisser d'une poignée, glisser dans l'arbre, cadre de sélection, saisie numérique, touches) :
 * cube ajouté, déplacé, tourné, changé de parent, annuler et rétablir, peinture, fil de fer, aperçu animé, import puis
 * export d'un {@code .bbmodel}, brouillon récupéré, publication vue sur une entité vivante, historique, retour au
 * défaut ; et le hub, qui n'a pas de section « Modèles ». Filtre : {@code -Pselftest=atelier}.
 *
 * <p>Les entrées passent par {@code mouseClicked}, {@code mouseDragged}, {@code mouseReleased}, {@code keyPressed} et
 * {@code charTyped} de l'écran, aux coordonnées de la dernière image : ce que fait la souris, sans le pointeur réel.
 */
final class AtelierScenario {

    static final String ID = "peaks_squire";
    static final String K = "arcadia_dungeon.atelier.";
    /** Second modèle, ouvert dans un autre onglet. */
    static final String OTHER = "sanctum_soldier";
    static int widthBefore;
    static double handleBefore;
    /** Taille de la fenêtre avant les captures en 640 × 360 et 1920 × 1080. */
    static int[] windowSize;
    static int cubesBefore;
    static int cubesEdited;
    static int undoBefore;
    static double xBefore;
    static int soldierBones;
    /** Dernier modèle de la liste : hors de la fenêtre de choix tant qu'on n'a pas fait défiler. */
    static String far = "";

    private AtelierScenario() {}

    static AtelierScreen screen() {
        return Scenarios.mc().screen instanceof AtelierScreen s ? s : null;
    }

    static AtelierListScreen list() {
        return Scenarios.mc().screen instanceof AtelierListScreen s ? s : null;
    }

    static void on(Consumer<AtelierScreen> action) {
        AtelierScreen s = screen();
        if (s == null) {
            throw new IllegalStateException("l'Atelier n'est pas ouvert");
        }
        action.accept(s);
    }

    static AtelierDoc doc() {
        AtelierScreen s = screen();
        return s == null ? null : s.doc();
    }

    static AtelierDoc.Sel added() {
        ModelDefinition.Bone head = doc().model().bone("head");
        return new AtelierDoc.Sel("head", head.cubes().size() - 1);
    }

    static int[] need(int[] point, String what) {
        if (point == null) {
            throw new IllegalStateException(what + " : introuvable à l'écran");
        }
        return point;
    }

    /** Clic gauche (appui puis relâché) en un point de l'écran. */
    static void click(AtelierScreen a, int[] p) {
        a.mouseClicked(p[0], p[1], 0);
        a.mouseReleased(p[0], p[1], 0);
    }

    /**
     * Clic sur un bouton de l'Atelier, trouvé par son libellé affiché ; s'il n'est pas à l'écran, par la barre de
     * menus : clic sur le titre du menu qui le contient, puis sur son entrée.
     */
    static void press(String key) {
        on(a -> {
            String label = I18n.get(K + key);
            int[] at = a.hotAt(label);
            if (at == null) {
                click(a, need(a.menuFor(label), "bouton ou entrée de menu « " + label + " »"));
                at = need(a.menuItemAt(label), "entrée de menu « " + label + " »");
            }
            click(a, at);
        });
    }

    /** Glisser du bouton gauche d'un point à un autre, en six pas. */
    static void drag(AtelierScreen a, double x0, double y0, double x1, double y1) {
        a.mouseClicked(x0, y0, 0);
        for (int k = 1; k <= 6; k++) {
            a.mouseDragged(x0 + (x1 - x0) * k / 6, y0 + (y1 - y0) * k / 6, 0, (x1 - x0) / 6, (y1 - y0) / 6);
        }
        a.mouseReleased(x1, y1, 0);
    }

    static String tr(String key) {
        return I18n.get(K + key);
    }

    /** Clic droit (appui puis relâché, sans glisser) : menu contextuel. */
    static void rightClick(AtelierScreen a, int x, int y) {
        a.mouseClicked(x, y, 1);
        a.mouseReleased(x, y, 1);
    }

    static void window(int w, int h) {
        var win = Scenarios.mc().getWindow();
        if (windowSize == null) {
            windowSize = new int[] {win.getWidth(), win.getHeight()};
        }
        GLFW.glfwSetWindowSize(win.getWindow(), w, h);
    }

    static String prefsFile() {
        try {
            return Files.readString(AtelierClient.dir("").resolve("prefs.json"), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return "";
        }
    }

    /** Aucun bouton hors de l'écran, aucun bouton de l'arbre dans la vue 3D. */
    static String overflow() {
        AtelierScreen a = screen();
        if (a == null) {
            return "Atelier fermé";
        }
        int[] view = a.viewRect();
        for (int[] r : a.hotRects()) {
            if (r[0] < 0 || r[0] + r[2] > a.width || r[1] < 0 || r[1] + r[3] > a.height) {
                return "bouton hors de l'écran en " + r[0] + "," + r[1] + " largeur " + r[2];
            }
            if (r[0] < a.treeWidth() && r[1] >= view[1] && r[1] < view[1] + view[3] && r[0] + r[2] > a.treeWidth()) {
                return "bouton de l'arbre qui déborde sur la vue en " + r[0] + "," + r[1] + " largeur " + r[2];
            }
            if (r[1] < view[1] && r[1] + r[3] > view[1]) {
                return "bouton des barres qui déborde sur la vue en " + r[0] + "," + r[1];
            }
        }
        return null;
    }

    static Scenario build() {
        Scenario s = new Scenario("atelier");
        s.act("brouillon et modèle publié d'un essai précédent retirés", () -> {
            AtelierClient.dropDraft(ID);
            AtelierClient.dropDraft(OTHER);
            dropAnimWork();
            Scenarios.mc().setScreen(null);
            // Panneaux, échelle et touches par défaut : les essais précédents ne décident pas de la mise en page.
            AtelierScreen.resetPrefs();
            // Les étapes d'avant la passe 3 visent une interface de 1280 × 720 : échelle 1 choisie dans les réglages.
            // L'échelle automatique est vérifiée à la fin (AtelierV3Scenario.sizes).
            AtelierScreen.scalePref(1);
            Scenarios.cmd("arcadia_dungeon model reset " + ID);
        }).waitTicks(20);
        opening(s);
        editing(s);
        ergonomics(s);
        sizes(s);
        painting(s);
        files(s);
        publishing(s);
        animating(s);
        creating(s);
        AtelierV3Scenario.add(s);
        AtelierV4Scenario.add(s);
        AtelierV5Scenario.add(s);
        AtelierV6Scenario.add(s);
        AtelierV7Scenario.add(s);
        AtelierE4AnimScenario.add(s);
        AtelierE4ImageScenario.add(s);
        AtelierE4ModelScenario.add(s);
        AtelierE4PanelScenario.add(s);
        AtelierE5LookScenario.add(s);
        AtelierTimelineScenario.add(s, true);
        hub(s);
        s.act("nettoyage", () -> {
            Scenarios.mc().setScreen(null);
            Scenarios.cmd("kill @e[type=arcadia_dungeon:" + ID + "]");
            Scenarios.cmd("arcadia_dungeon model reset " + ID);
            Scenarios.server(server -> {
                server.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                return null;
            });
            AtelierV3Scenario.cleanup();
            AtelierV5Scenario.cleanup();
            AtelierClient.dropDraft(ID);
            AtelierClient.dropDraft(OTHER);
            AtelierScreen.resetPrefs();
            if (windowSize != null) {
                window(windowSize[0], windowSize[1]);
            }
            dropAnimWork();
            dropCreated();
            Scenarios.cmd("arcadia_dungeon model reset " + ID + " idle");
            if (Editor.isOpen()) {
                Editor.close();
            }
        }).always();
        return s;
    }

    static final String GUARD_ID = "sf_garde";
    /** Ennemi vivant du monde client qui porte ce modèle, ou {@code null}. */
    static com.arcadia.dungeon.entity.enemy.EnemyEntity wearing(String model) {
        for (var e : Scenarios.mc().level.entitiesForRendering()) {
            if (e instanceof com.arcadia.dungeon.entity.enemy.EnemyEntity enemy && enemy.modelId().equals(model)) {
                return enemy;
            }
        }
        return null;
    }

    static AtelierAnim anim() {
        return screen().anim();
    }

    static void hot(String name) {
        on(a -> click(a, need(a.hotAt(name), "zone « " + name + " »")));
    }
}
