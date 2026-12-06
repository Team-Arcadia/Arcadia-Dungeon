package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierActSession.Draft;
import com.arcadia.dungeon.client.fx.FxActions;
import com.arcadia.dungeon.core.clazz.SkillEffect;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.entity.enemy.ArcanistEntity;
import com.arcadia.dungeon.entity.enemy.ColossusEntity;
import com.arcadia.dungeon.entity.enemy.MarksmanEntity;
import com.arcadia.dungeon.entity.enemy.PeaksBannerEntity;
import com.arcadia.dungeon.entity.enemy.PeaksBulwarkEntity;
import com.arcadia.dungeon.entity.enemy.PeaksCaptainEntity;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.entity.enemy.PeaksGolemEntity;
import com.arcadia.dungeon.entity.enemy.PeaksHoundEntity;
import com.arcadia.dungeon.entity.enemy.PeaksPikemanEntity;
import com.arcadia.dungeon.entity.enemy.PeaksSquireEntity;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Panneaux de gauche et de droite du compositeur : bibliothèque des actions (créer depuis un modèle de départ,
 * dupliquer, oublier un brouillon), liste des entrées de toutes les pistes (choisir, retirer), et liaisons de
 * l'action (une compétence ou une attaque d'ennemi, en ajout ou en remplacement ; un crochet ne sert qu'une action).
 */
final class AtelierActPanels {

    private static final int ROW = 13;
    /** Ennemis dont les attaques peuvent porter une action (définitions par défaut, communes au client). */
    private static final List<EnemyDefinition> ENEMIES = List.of(SoldierEntity.DEFAULTS, MarksmanEntity.DEFAULTS,
            ArcanistEntity.DEFAULTS, ColossusEntity.DEFAULTS, RegentEntity.DEFAULTS, PeaksSquireEntity.DEFAULTS,
            PeaksBulwarkEntity.DEFAULTS, PeaksPikemanEntity.DEFAULTS, PeaksHoundEntity.DEFAULTS,
            PeaksGolemEntity.DEFAULTS, PeaksCaptainEntity.DEFAULTS, PeaksBannerEntity.DEFAULTS,
            PeaksChampionEntity.DEFAULTS);
    private final AtelierAct act;
    private final AtelierScreen s;
    private int libScroll, entScroll;
    private int[] libBox = new int[4], entBox = new int[4];

    AtelierActPanels(AtelierAct act) {
        this.act = act;
        this.s = act.s;
    }

    /** Crochets proposés : compétences ({@code skill:}) puis attaques d'ennemis ({@code enemy:}). */
    static List<String> hooks(boolean skills) {
        List<String> out = new ArrayList<>();
        if (skills) {
            for (SkillEffect e : SkillEffect.values()) {
                out.add(FxAction.skillHook(e.id()));
            }
        } else {
            for (EnemyDefinition def : ENEMIES) {
                for (EnemyAttack attack : def.attacks()) {
                    out.add(FxAction.enemyHook(def.id(), attack.id()));
                }
            }
            // Ennemis génériques : enemy:custom:<id>@<attaque>.
            for (var custom : com.arcadia.dungeon.client.hub.AdminCustomEnemiesView.known()) {
                for (var attack : custom.attacks) {
                    out.add(FxAction.enemyHook(FxAction.CUSTOM + custom.id, attack.id));
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- bibliothèque

    void library(GuiGraphics g, int x, int y, int w, int h) {
        int bx = x + 2;
        bx = s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.PLUS, s.t("act.new"), false, this::newMenu);
        bx = s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.COPY, s.t("act.duplicate"), false, this::duplicate);
        s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.TRASH, s.t("act.forget"), false, () -> {
            Draft d = act.draft();
            AtelierActSession.dropDraft(d.name);
            s.say("act.forgotten", AtelierTheme.TEXT_DIM, d.name);
        });
        int top = y + 19, rows = Math.max(0, (y + h - top - 2) / ROW);
        libBox = new int[] {x, top, w, rows * ROW};
        List<String> names = AtelierActSession.names();
        libScroll = Math.max(0, Math.min(libScroll, names.size() - rows));
        Draft current = AtelierActSession.current();
        Font font = s.font();
        for (int i = 0; i < rows && i + libScroll < names.size(); i++) {
            String name = names.get(i + libScroll);
            int ry = top + i * ROW;
            boolean on = current != null && current.name.equals(name);
            String id = "actlib:" + name;
            AtelierUi.row(g, x + 1, ry, w - 2, ROW - 1, s.ui.hover(id, x + 1, ry, w - 2, ROW - 1), on);
            boolean drafted = AtelierActSession.drafted(name), published = FxActions.get(name) != null;
            int dot = drafted ? AtelierTheme.AMBER : published ? AtelierTheme.ARCANE : AtelierTheme.TEXT_OFF;
            AtelierIcons.draw(g, AtelierIcons.TARGET, x + 4, ry + 2, 9, dot);
            g.drawString(font, AtelierUi.fit(font, name, w - 20), x + 16, ry + 2,
                    on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM, false);
            s.ui.hot(x + 1, ry, w - 2, ROW - 1, id, () -> open(name), name + " · " + s.t(drafted ? "fx.state.draft"
                    : published ? "fx.state.published" : "act.state.new"), "");
        }
    }

    void open(String name) {
        AtelierActSession.open(name);
        act.time(0);
    }

    /** « Nouvelle action » : nom demandé, puis modèle de départ. */
    void newMenu() {
        s.ask("act.new_name", typed -> {
            String name = typed.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!FxEffectLimits.validId(name)) {
                s.say("act.bad_name", AtelierTheme.DANGER, FxEffectLimits.MAX_ID);
                return;
            }
            List<String> labels = new ArrayList<>();
            for (String t : FxActionEdit.TEMPLATES) {
                labels.add(s.t("act.template." + t));
            }
            s.popup("act.template", labels, picked -> create(name,
                    FxActionEdit.TEMPLATES.get(Math.max(0, labels.indexOf(picked)))));
        });
    }

    /** Crée l'action {@code name} depuis un modèle de départ ; faux si le nom est déjà pris. */
    boolean create(String name, String template) {
        if (!FxEffectLimits.validId(name) || AtelierActSession.names().contains(name)) {
            s.say("act.taken", AtelierTheme.DANGER, name);
            return false;
        }
        AtelierActSession.create(name, FxActionEdit.template(template, ""));
        act.time(0);
        act.play(true);
        act.view.frame(false);
        s.say("act.created", AtelierTheme.SUCCESS, name);
        return true;
    }

    void duplicate() {
        Draft d = act.draft();
        List<String> names = AtelierActSession.names();
        String base = d.name.length() > FxEffectLimits.MAX_ID - 3 ? d.name.substring(0, FxEffectLimits.MAX_ID - 3)
                : d.name;
        for (int i = 2; i < 100; i++) {
            if (!names.contains(base + "_" + i)) {
                AtelierActSession.create(base + "_" + i, d.action());
                s.say("act.created", AtelierTheme.SUCCESS, base + "_" + i);
                return;
            }
        }
    }

    /** Ajoute une entrée à la piste, à la tête de lecture, et la choisit. */
    void add(String track) {
        Draft d = act.draft();
        int t = Math.round(AtelierAct.time);
        String problem = d.change("", a -> FxActionEdit.add(a, track, t));
        act.say(problem);
        if (problem.isEmpty()) {
            d.track = track;
            d.index = FxActionEdit.count(d.action(), track) - 1;
        }
    }

    // ---------------------------------------------------------------- entrées

    /** Texte court d'une entrée (bulle, liste). */
    static String describe(AtelierScreen s, FxAction a, String track, int i) {
        String at = s.t("act.at") + " " + FxActionEdit.time(a, track, i);
        return switch (track) {
            case FxActionEdit.ANIMS -> a.anims().get(i).state() + " · " + at;
            case FxActionEdit.EFFECTS -> a.effects().get(i).fx() + " · " + at;
            case FxActionEdit.ANNOUNCES -> a.announces().get(i).fx() + " · " + at;
            case FxActionEdit.SOUNDS -> {
                String id = a.sounds().get(i).sound();
                yield id.substring(id.indexOf(':') + 1) + " · " + at;
            }
            default -> {
                FxAction.Hit h = a.hits().get(i);
                yield s.t("act.form." + h.form().json()) + " " + AtelierBars.trim(h.range()) + " · "
                        + AtelierBars.trim(h.amount()) + " · " + at;
            }
        };
    }

    void entries(GuiGraphics g, int x, int y, int w, int h) {
        Draft d = act.draft();
        FxAction a = d.action();
        Font font = s.font();
        int rows = Math.max(0, (h - 2) / ROW);
        entBox = new int[] {x, y, w, rows * ROW};
        List<int[]> lines = new ArrayList<>();
        for (int k = 0; k < FxActionEdit.TRACKS.size(); k++) {
            lines.add(new int[] {k, -1});
            for (int i = 0; i < FxActionEdit.count(a, FxActionEdit.TRACKS.get(k)); i++) {
                lines.add(new int[] {k, i});
            }
        }
        entScroll = Math.max(0, Math.min(entScroll, lines.size() - rows));
        for (int r = 0; r < rows && r + entScroll < lines.size(); r++) {
            int[] line = lines.get(r + entScroll);
            String track = FxActionEdit.TRACKS.get(line[0]);
            int ry = y + 1 + r * ROW;
            if (line[1] < 0) {
                g.drawString(font, AtelierUi.fit(font, s.t("act.track." + track), w - 20), x + 4, ry + 2,
                        AtelierTheme.AMBER, false);
                if (FxActionEdit.count(a, track) < FxActionEdit.max(track)) {
                    s.ui.iconButton(g, x + w - 16, ry, 12, AtelierIcons.PLUS, s.t("act.add." + track), false,
                            () -> add(track));
                }
                continue;
            }
            int i = line[1];
            boolean on = d.track.equals(track) && d.index == i;
            String id = "actrow:" + track + ":" + i;
            AtelierUi.row(g, x + 1, ry, w - 2, ROW - 1, s.ui.hover(id, x + 1, ry, w - 16, ROW - 1), on);
            AtelierIcons.draw(g, AtelierActTimeline.icon(track), x + 6, ry + 2, 9,
                    on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
            String text = describe(s, a, track, i);
            g.drawString(font, AtelierUi.fit(font, text, w - 36), x + 18, ry + 2,
                    on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM, false);
            s.ui.hot(x + 1, ry, w - 18, ROW - 1, id, () -> {
                d.track = track;
                d.index = i;
                act.time(FxActionEdit.time(a, track, i));
            }, text, "");
            s.ui.iconButton(g, x + w - 16, ry, 12, AtelierIcons.CLOSE, s.t("act.remove"), false,
                    () -> act.say(d.change("", z -> FxActionEdit.remove(z, track, i))));
        }
    }

    // ---------------------------------------------------------------- liaisons

    void binds(GuiGraphics g, int x, int y, int w, int h) {
        Draft d = act.draft();
        FxAction a = d.action();
        Font font = s.font();
        int ry = y + 2;
        if (a.binds().size() < FxAction.MAX_BINDS) {
            String label = AtelierUi.fit(font, s.t("act.bind.button"), w - 28);
            s.ui.button(g, x + 2, ry, Component.literal(label), false, this::bindMenu);
            ry += 18;
        }
        if (a.binds().isEmpty()) {
            // Texte replié sur la largeur du panneau, autant de lignes que la hauteur en laisse.
            for (net.minecraft.util.FormattedCharSequence line : font.split(Component.literal(s.t("act.bind.none")),
                    Math.max(20, w - 8))) {
                if (ry + ROW > y + h) {
                    break;
                }
                g.drawString(font, line, x + 4, ry + 2, AtelierTheme.TEXT_OFF, false);
                ry += 10;
            }
        }
        for (int i = 0; i < a.binds().size() && ry + 2 * ROW <= y + h; i++) {
            FxAction.Bind b = a.binds().get(i);
            int index = i;
            g.drawString(font, AtelierUi.fit(font, b.hook(), w - 22), x + 4, ry + 2, AtelierTheme.TEXT, false);
            s.ui.iconButton(g, x + w - 16, ry, 12, AtelierIcons.CLOSE, s.t("act.bind.remove"), false,
                    () -> act.say(d.change("", z -> FxActionEdit.remove(z, "binds", index))));
            ry += ROW;
            String[] modes = {s.t("act.bind.mode.add"), s.t("act.bind.mode.replace")};
            AtelierFxUi.segments(s, g, x + 2, ry, w - 4, s.t("act.bind.mode"), modes, null, b.replace() ? 1 : 0,
                    m -> act.say(d.change("", z -> FxActionEdit.bind(z, b.hook(), m == 1))));
            ry += ROW + 3;
        }
        String owner = null;
        for (FxAction.Bind b : a.binds()) {
            String o = AtelierActSession.owner(b.hook());
            owner = o != null && !o.equals(d.name) ? o : owner;
        }
        if (owner != null && ry + ROW <= y + h) {
            g.drawString(font, AtelierUi.fit(font, s.t("act.bind.taken") + " " + owner, w - 8), x + 4, ry + 2,
                    AtelierTheme.WARNING, false);
        }
    }

    /** Assistant de liaison : sorte (compétence, attaque d'ennemi), crochet, mode. */
    void bindMenu() {
        Draft d = act.draft();
        List<String> kinds = List.of(s.t("act.bind.kind.skill"), s.t("act.bind.kind.enemy"));
        s.popup("act.bind.kind", kinds, kind -> {
            List<String> hooks = hooks(kinds.indexOf(kind) == 0);
            s.popup("act.bind.hook", hooks, hook -> {
                List<String> modes = List.of(s.t("act.bind.mode.add"), s.t("act.bind.mode.replace"));
                s.popup("act.bind.mode", modes, mode -> {
                    String problem = d.change("", z -> FxActionEdit.bind(z, hook, modes.indexOf(mode) == 1));
                    act.say(problem);
                    if (problem.isEmpty()) {
                        s.say("act.bind.added", AtelierTheme.SUCCESS, hook);
                    }
                });
            });
        });
    }

    boolean scrolled(double mx, double my, double delta) {
        if (in(libBox, mx, my)) {
            libScroll -= (int) Math.signum(delta);
            return true;
        }
        if (in(entBox, mx, my)) {
            entScroll -= (int) Math.signum(delta);
            return true;
        }
        return false;
    }

    private static boolean in(int[] r, double mx, double my) {
        return mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3];
    }
}
