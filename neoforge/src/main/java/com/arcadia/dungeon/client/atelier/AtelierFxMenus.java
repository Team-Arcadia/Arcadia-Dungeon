package com.arcadia.dungeon.client.atelier;

import java.util.ArrayList;
import java.util.List;

/**
 * Menus de la barre du haut en mode Effets : ceux du volet Effets (effets, calques, clés, liaisons d'effets) ou, volet
 * Actions allumé, ceux du compositeur (action, entrées, essai, publication, liaison).
 */
final class AtelierFxMenus {

    private AtelierFxMenus() {}

    static List<AtelierUi.Menu> menus(AtelierFx fx) {
        AtelierScreen s = fx.s;
        AtelierActions a = s.act;
        List<AtelierUi.Menu> out = new ArrayList<>();
        if (fx.act.on()) {
            out.add(new AtelierUi.Menu(s.t("menu.file"), List.of(a.item("act.new"), a.item("act.duplicate"),
                    a.item("act.forget"), AtelierUi.Item.separator(), a.item("publish"), a.item("act.reset"),
                    a.item("act.try"), AtelierUi.Item.separator(), a.item("menu.models"), a.item("menu.close"))));
            out.add(new AtelierUi.Menu(s.t("menu.edit"), List.of(a.item("undo"), a.item("redo"),
                    AtelierUi.Item.separator(), a.item("act.add.hits"), a.item("act.add.effects"),
                    a.item("act.add.announces"), a.item("act.add.sounds"), a.item("act.add.anims"),
                    AtelierUi.Item.separator(), a.item("delete"))));
            out.add(new AtelierUi.Menu(s.t("act.bind.menu"), List.of(a.item("act.bind.add"))));
        } else {
            out.add(new AtelierUi.Menu(s.t("menu.file"), List.of(a.item("fx.new"), a.item("fx.duplicate"),
                    a.item("fx.delete"), AtelierUi.Item.separator(), a.item("publish"), a.item("fx.reset"),
                    a.item("fx.try"), AtelierUi.Item.separator(), a.item("fx.export"), a.item("fx.import"),
                    AtelierUi.Item.separator(), a.item("menu.models"), a.item("menu.close"))));
            out.add(new AtelierUi.Menu(s.t("menu.edit"), List.of(a.item("undo"), a.item("redo"),
                    AtelierUi.Item.separator(), a.item("fx.layer.add"), a.item("duplicate"), a.item("delete"),
                    a.item("hide"), a.item("fx.layer.lock"), a.item("fx.layer.up"), a.item("fx.layer.down"),
                    AtelierUi.Item.separator(), a.item("fx.key.add"), a.item("fx.key.delete"))));
            out.add(new AtelierUi.Menu(s.t("fx.bind.menu"), List.of(a.item("fx.bind.add"),
                    a.item("fx.bind.list"))));
        }
        List<AtelierUi.Item> view = AtelierMenuLists.items(s, "view.0", "view.1", "view.2", "view.3", "",
                "background", "frame", "");
        view.addAll(AtelierMenuLists.panels(s));
        view.addAll(AtelierMenuLists.items(s, "", "mode.next", "tab.next"));
        out.add(new AtelierUi.Menu(s.t("menu.view"), view));
        out.add(new AtelierUi.Menu(s.t("menu.layout"), AtelierMenuLists.layout(s)));
        out.add(new AtelierUi.Menu(s.t("menu.help"), List.of(a.item("help"), a.item("keys"), a.item("palette"))));
        return out;
    }
}
