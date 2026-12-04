package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierFx;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.anim.AnimClip;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.anim;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.drag;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.press;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Ligne de temps d'Animer : effet tiré de la bibliothèque sur la piste Effets, bloc déplacé à la souris, dupliqué
 * (Ctrl+D), supprimé (Suppr), annuler et rétablir, recherche E puis Entrée, aller-retour « Modifier l'effet » vers
 * l'onglet Effets sans perdre le clip ni ses événements ; aucun bouton hors de l'écran. Avec captures : {@code tl-*}
 * en 1280 × 720 et 1920 × 1080 (échelle automatique).
 */
final class AtelierTimelineScenario {

    static final String STATE = "selftest_tl";
    static final String EFFECT = "fx:rune_burst";
    private static List<AnimClip.Event> kept = List.of();

    private AtelierTimelineScenario() {}

    private static List<AnimClip.Event> events() {
        return anim().clip().events;
    }

    private static int at(int index) {
        return index < events().size() ? events().get(index).at() : -1;
    }

    private static void key(AtelierScreen a, int key, int mods) {
        a.keyPressed(key, 0, mods);
        a.keyReleased(key, 0, mods);
    }

    static void add(Scenario s, boolean shots) {
        s.act("ligne de temps : Atelier sur " + ID, () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("ligne de temps : Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("onglet Animer, état vide de 40 ticks, bibliothèque des effets ouverte", () -> on(a -> {
                    a.tab(2);
                    String refused = a.anim().newState(STATE);
                    if (!refused.isEmpty() && !a.anim().states().contains(STATE)) {
                        throw new IllegalStateException("état refusé : " + refused);
                    }
                    a.anim().state(STATE);
                    a.anim().play(false);
                    a.anim().clip().events.clear();
                    a.anim().stretch(40);
                    a.anim().timeline().fit();
                    a.anim().playhead(4);
                    a.anim().events().library(true, 0);
                }))
                .waitTicks(3)
                .act("ligne de l'effet amenée dans la liste", () -> anim().events().libraryPoint(EFFECT))
                .waitTicks(2)
                .act("effet tiré de la bibliothèque sur la piste Effets au tick 10", () -> on(a -> {
                    int[] from = need(a.anim().events().libraryPoint(EFFECT), "ligne " + EFFECT);
                    int[] to = need(a.anim().events().lanePoint("fx", 10), "piste Effets");
                    drag(a, from[0], from[1], to[0], to[1]);
                }))
                .waitTicks(2)
                .expect("un effet posé vers le tick 10", () -> events().size() == 1
                        && events().get(0).id().equals(EFFECT) && Math.abs(at(0) - 10) <= 1, () -> "" + events())
                .act("bloc tiré de 10 ticks vers la droite", () -> on(a -> {
                    int[] p = need(a.anim().events().blockPoint(0), "bloc 0");
                    int dx = need(a.anim().events().lanePoint("fx", 20), "piste")[0]
                            - need(a.anim().events().lanePoint("fx", 10), "piste")[0];
                    drag(a, p[0], p[1], p[0] + dx, p[1]);
                }))
                .waitTicks(2)
                .expect("bloc déplacé vers le tick 20 et choisi", () -> Math.abs(at(0) - 20) <= 1
                        && anim().events().selection().size() == 1, () -> events() + " choisis "
                        + anim().events().selection())
                .act("Ctrl+D", () -> on(a -> key(a, GLFW.GLFW_KEY_D, GLFW.GLFW_MOD_CONTROL)))
                .waitTicks(2)
                .expect("bloc dupliqué", () -> events().size() == 2, () -> "" + events())
                .act("Suppr", () -> on(a -> key(a, GLFW.GLFW_KEY_DELETE, 0)))
                .waitTicks(2)
                .expect("copie supprimée", () -> events().size() == 1, () -> "" + events())
                .act("annuler puis rétablir", () -> anim().undo())
                .expect("annuler rend la copie", () -> events().size() == 2, () -> "" + events())
                .act("rétablir", () -> anim().redo())
                .expect("rétablir la retire", () -> events().size() == 1, () -> "" + events())
                .act("tête au tick 30, E, « rune_burst », Entrée", () -> on(a -> {
                    a.anim().playhead(30);
                    key(a, GLFW.GLFW_KEY_E, 0);
                    // Le caractère de la touche E arrive aussi : la recherche l'avale.
                    a.charTyped('e', 0);
                    for (char c : "rune_burst".toCharArray()) {
                        a.charTyped(c, 0);
                    }
                    key(a, GLFW.GLFW_KEY_ENTER, 0);
                }))
                .waitTicks(2)
                .expect("effet cherché posé à la tête de lecture", () -> events().size() == 2
                        && events().stream().anyMatch(e -> e.at() == 30 && e.id().equals(EFFECT)), () -> "" + events())
                .act("bloc du tick 20 choisi, « Modifier l'effet »", () -> on(a -> {
                    a.anim().events().select(0, false);
                    kept = new ArrayList<>(events());
                    if (!a.anim().events().editEffect()) {
                        throw new IllegalStateException("« Modifier l'effet » refusé");
                    }
                }))
                .waitTicks(5)
                .expect("onglet Effets ouvert", () -> screen().tab() == AtelierFx.TAB, () -> "onglet " + screen().tab())
                .act("« Retour au clip »", () -> press("anim.event.back"))
                .waitTicks(5)
                .expect("retour sur Animer, même état, mêmes événements", () -> screen().tab() == 2
                        && anim().state().equals(STATE) && events().equals(kept), () -> "onglet " + screen().tab()
                        + ", état " + anim().state() + ", " + events())
                .check("aucun bouton ne déborde (ligne de temps)", AtelierScenario::overflow);
        if (shots) {
            s.act("échelle automatique ; clip garni (sons, secousses, effets, pistes d'os), bibliothèque ouverte", () -> {
                        AtelierScreen.scalePref(0);
                        AtelierScenario.window(1280, 720);
                        on(a -> {
                            var clip = a.anim().clip();
                            String snd = "arcadia_dungeon:mage_cast";
                            clip.events.add(new AnimClip.Event(6, "sound", snd, ""));
                            clip.events.add(new AnimClip.Event(26, "sound", snd, ""));
                            clip.events.add(new AnimClip.Event(14, "shake", "medium", ""));
                            clip.events.add(new AnimClip.Event(34, "shake", "light", ""));
                            clip.events.add(new AnimClip.Event(8, "fx", "sparks", ""));
                            int n = 0;
                            for (var bone : doc().model().bones()) {
                                if (n++ >= 4) {
                                    break;
                                }
                                var c = clip.base().curve(bone.name(), 0, true);
                                c.set(0, 0);
                                c.set(12 + 4 * n, 0.4 * n);
                                c.set(36, 0);
                                c.recalc();
                            }
                            a.anim().events().library(true, 0);
                            a.anim().events().select(0, false);
                        });
                    })
                    .waitTicks(14)
                    .check("aucun bouton ne déborde (ligne de temps, 1280 × 720)", AtelierScenario::overflow)
                    .shot("tl-1280x720")
                    .act("fenêtre en 1920 × 1080", () -> AtelierScenario.window(1920, 1080))
                    .waitTicks(14)
                    .check("aucun bouton ne déborde (ligne de temps, 1920 × 1080)", AtelierScenario::overflow)
                    .shot("tl-1920x1080");
        }
        s.act("ligne de temps : événements retirés, état effacé", () -> {
            AtelierScreen a = screen();
            if (a != null && a.tab() == 2 && a.anim().states().contains(STATE)) {
                a.anim().clip().events.clear();
                a.anim().state(STATE);
                a.anim().deleteState(true);
                a.tab(0);
            }
            if (shots && AtelierScenario.windowSize != null) {
                AtelierScenario.window(AtelierScenario.windowSize[0], AtelierScenario.windowSize[1]);
            }
        }).always();
    }
}
