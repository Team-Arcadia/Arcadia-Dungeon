package com.arcadia.dungeon.client.atelier;

import java.util.ArrayList;
import java.util.List;

/**
 * Entrées de menu communes à tous les modes de l'Atelier : disposition (vues, préréglages, dispositions nommées,
 * échelle) et cases des panneaux du mode (un clic ferme ou rouvre un panneau).
 */
final class AtelierMenuLists {

    private AtelierMenuLists() {}

    static List<AtelierUi.Item> items(AtelierScreen s, String... ids) {
        List<AtelierUi.Item> out = new ArrayList<>();
        for (String id : ids) {
            out.add(id.isEmpty() ? AtelierUi.Item.separator() : s.act.item(id));
        }
        return out;
    }

    /** Menu Disposition : vues, préréglages, dispositions nommées, réinitialisation. */
    static List<AtelierUi.Item> layout(AtelierScreen s) {
        List<AtelierUi.Item> out = items(s, "views.1", "views.2h", "views.2v", "views.3", "views.4", "views.next", "",
                "layout.blockbench", "layout.paint_wide", "layout.animation", "");
        for (String name : s.dock.named()) {
            out.add(new AtelierUi.Item(s.t("layout.load") + " " + name, () -> {
                s.dock.loadNamed(name);
                s.say("dock.loaded", AtelierTheme.TEXT_DIM, name);
            }));
        }
        out.addAll(items(s, "layout.save", "layout.delete", "", "layout.reset", "", "scale.up", "scale.down",
                "scale.auto"));
        return out;
    }

    /** Cases des panneaux du mode : cochées si ouverts ; un clic ferme ou rouvre. */
    static List<AtelierUi.Item> panels(AtelierScreen s) {
        List<AtelierUi.Item> out = new ArrayList<>();
        for (String id : AtelierDock.panels(s.tab)) {
            int slot = s.dock.slotOf(id);
            out.add(new AtelierUi.Item((s.dock.current().isOpen(id) ? "✔ " : "    ") + s.screenTitle(slot),
                    () -> s.act.run("dock." + id), AtelierKeys.def("dock." + id) == null ? "" : "dock." + id));
        }
        return out;
    }
}
