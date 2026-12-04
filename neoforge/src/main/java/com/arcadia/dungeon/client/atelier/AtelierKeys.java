package com.arcadia.dungeon.client.atelier;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Raccourcis de l'Atelier : chaque action a un identifiant (sa clé de traduction, sous
 * {@code arcadia_dungeon.atelier.}), une touche par défaut proche de celles de Blockbench, des modificateurs et les
 * modes où elle vaut. L'utilisateur peut réassigner chaque touche (écran « Raccourcis ») ; ses choix sont gardés dans
 * {@link AtelierPrefs}. Les actions de l'onglet Animer sont déclarées par {@link AtelierAnim#KEYS}.
 */
final class AtelierKeys {

    static final int CTRL = 1, SHIFT = 2, ALT = 4;
    static final int EDIT = 1, PAINT = 2, ANIM = 4, FX = 8, ALL = 15;

    /** Une action : identifiant, touche GLFW par défaut (0 : aucune), modificateurs, modes (bits). */
    record Def(String id, int key, int mods, int tabs) {}

    private static final List<Def> SCREEN = List.of(
            new Def("undo", GLFW.GLFW_KEY_Z, CTRL, ALL),
            new Def("redo", GLFW.GLFW_KEY_Y, CTRL, ALL),
            new Def("copy", GLFW.GLFW_KEY_C, CTRL, EDIT | PAINT),
            new Def("paste", GLFW.GLFW_KEY_V, CTRL, EDIT | PAINT),
            new Def("duplicate", GLFW.GLFW_KEY_D, CTRL, EDIT | PAINT),
            new Def("delete", GLFW.GLFW_KEY_DELETE, 0, EDIT | PAINT),
            new Def("rename", GLFW.GLFW_KEY_F2, 0, ALL),
            new Def("select_all", GLFW.GLFW_KEY_A, CTRL, EDIT | PAINT),
            new Def("hide", GLFW.GLFW_KEY_H, 0, ALL),
            new Def("add_cube", GLFW.GLFW_KEY_N, CTRL, EDIT),
            new Def("add_bone", GLFW.GLFW_KEY_G, CTRL, EDIT),
            new Def("tool.0", GLFW.GLFW_KEY_V, 0, EDIT),
            new Def("tool.1", GLFW.GLFW_KEY_S, 0, EDIT),
            new Def("tool.2", GLFW.GLFW_KEY_R, 0, EDIT),
            new Def("tool.3", GLFW.GLFW_KEY_P, 0, EDIT),
            new Def("mirror", GLFW.GLFW_KEY_M, 0, EDIT | PAINT),
            new Def("space", GLFW.GLFW_KEY_L, CTRL, EDIT),
            new Def("paint.pencil", GLFW.GLFW_KEY_B, 0, PAINT),
            new Def("paint.eraser", GLFW.GLFW_KEY_E, 0, PAINT),
            new Def("paint.fill", GLFW.GLFW_KEY_F, 0, PAINT),
            new Def("paint.pipette", GLFW.GLFW_KEY_I, 0, PAINT),
            new Def("paint.line", GLFW.GLFW_KEY_L, 0, PAINT),
            new Def("paint.rect", GLFW.GLFW_KEY_R, 0, PAINT),
            new Def("view.0", GLFW.GLFW_KEY_KP_1, 0, ALL),
            new Def("view.1", GLFW.GLFW_KEY_KP_3, 0, ALL),
            new Def("view.2", GLFW.GLFW_KEY_KP_7, 0, ALL),
            new Def("view.3", GLFW.GLFW_KEY_KP_5, 0, ALL),
            new Def("wire", GLFW.GLFW_KEY_Z, 0, EDIT | PAINT),
            new Def("center", GLFW.GLFW_KEY_F, 0, EDIT | ANIM),
            new Def("frame", GLFW.GLFW_KEY_F, SHIFT, ALL),
            new Def("preview", GLFW.GLFW_KEY_SPACE, 0, EDIT | PAINT),
            new Def("mode.next", GLFW.GLFW_KEY_TAB, 0, ALL),
            new Def("tab.next", GLFW.GLFW_KEY_TAB, CTRL, ALL),
            new Def("palette", GLFW.GLFW_KEY_F4, 0, ALL),
            // Disposition : comme dans l'éditeur de salles, seules les vues ont une touche ; le reste est à choisir.
            new Def("views.next", GLFW.GLFW_KEY_F6, 0, ALL),
            new Def("views.1", 0, 0, ALL),
            new Def("views.2h", 0, 0, ALL),
            new Def("views.4", 0, 0, ALL),
            new Def("layout.reset", 0, 0, ALL),
            new Def("layout.save", 0, 0, ALL),
            new Def("keys", GLFW.GLFW_KEY_K, CTRL, ALL),
            new Def("undo_list", GLFW.GLFW_KEY_H, CTRL, ALL),
            new Def("scale.up", GLFW.GLFW_KEY_KP_ADD, CTRL, ALL),
            new Def("scale.down", GLFW.GLFW_KEY_KP_SUBTRACT, CTRL, ALL),
            new Def("search", GLFW.GLFW_KEY_F, CTRL, ALL),
            new Def("publish", GLFW.GLFW_KEY_S, CTRL, EDIT | PAINT),
            new Def("new_model", GLFW.GLFW_KEY_N, CTRL | SHIFT, ALL),
            new Def("export", GLFW.GLFW_KEY_E, CTRL, ALL),
            new Def("help", GLFW.GLFW_KEY_F1, 0, ALL));

    private static List<Def> all;

    private AtelierKeys() {}

    /** Toutes les actions à raccourci, dans l'ordre d'affichage. */
    static List<Def> defs() {
        if (all == null) {
            List<Def> out = new ArrayList<>(SCREEN);
            out.addAll(AtelierAnim.KEYS);
            out.addAll(AtelierImageActions.KEYS);
            all = List.copyOf(out);
        }
        return all;
    }

    static Def def(String id) {
        for (Def def : defs()) {
            if (def.id().equals(id)) {
                return def;
            }
        }
        return null;
    }

    /** Touche et modificateurs en vigueur pour une action : {@code {touche, modificateurs}}. */
    static int[] binding(Def def) {
        String saved = AtelierPrefs.get().keys.get(def.id());
        if (saved != null) {
            try {
                String[] parts = saved.split(":");
                return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) & 7};
            } catch (RuntimeException e) {
                // Entrée abîmée : la touche par défaut.
            }
        }
        return new int[] {def.key(), def.mods()};
    }

    /** Réassigne une action (touche 0 : sans raccourci) et enregistre. */
    static void bind(String id, int key, int mods) {
        Def def = def(id);
        if (def == null) {
            return;
        }
        if (def.key() == key && def.mods() == mods) {
            AtelierPrefs.get().keys.remove(id);
        } else {
            AtelierPrefs.get().keys.put(id, key + ":" + mods);
        }
        AtelierPrefs.get().save();
    }

    /** Remet toutes les touches par défaut (préréglage proche de Blockbench). */
    static void reset() {
        AtelierPrefs.get().keys.clear();
        AtelierPrefs.get().save();
    }

    /** Action liée à cette touche dans ce mode ({@code tab} 0 à 2), ou {@code null}. */
    static String find(int key, int mods, int tab) {
        // Pavé numérique et rangée du haut valent pareil pour les chiffres.
        int alt = key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9 ? key - GLFW.GLFW_KEY_0 + GLFW.GLFW_KEY_KP_0 : key;
        for (Def def : defs()) {
            int[] b = binding(def);
            if ((def.tabs() & 1 << tab) != 0 && b[0] != 0 && (b[0] == key || b[0] == alt) && b[1] == (mods & 7)) {
                return def.id();
            }
        }
        return null;
    }

    /** Autre action du même mode déjà sur cette touche, ou {@code null} (avertissement de l'écran des raccourcis). */
    static String clash(String id, int key, int mods) {
        Def mine = def(id);
        for (Def def : defs()) {
            int[] b = binding(def);
            if (mine != null && !def.id().equals(id) && (def.tabs() & mine.tabs()) != 0 && key != 0 && b[0] == key
                    && b[1] == mods) {
                return def.id();
            }
        }
        return null;
    }

    /** Raccourci en clair (« Ctrl+Z »), vide s'il n'y en a pas. */
    static String label(String id) {
        Def def = def(id);
        if (def == null) {
            return "";
        }
        int[] b = binding(def);
        return name(b[0], b[1]);
    }

    static String name(int key, int mods) {
        if (key == 0) {
            return "";
        }
        String text = InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
        return ((mods & CTRL) != 0 ? mod("ctrl") : "") + ((mods & SHIFT) != 0 ? mod("shift") : "")
                + ((mods & ALT) != 0 ? mod("alt") : "") + text;
    }

    /** Nom d'un modificateur dans la langue du jeu, suivi de « + ». */
    private static String mod(String id) {
        return I18n.get(AtelierScreen.K + "key." + id) + "+";
    }
}
