package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierAnimFx;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Screenshot;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Mode Animer : un effet en données ({@code fx:rune_burst@head}) posé sur un clip vide, tête de lecture glissée au
 * delà de l'événement, lecture arrêtée ; l'effet doit se voir dans la vue (pixels comparés avec et sans la bascule
 * des événements). Capture {@code animer-effet}.
 */
final class FxAnimScenario {

    static final String STATE = "selftest_fx_anim";
    static final String EVENT = "fx:rune_burst@head";
    private static int[] hidden;

    private FxAnimScenario() {}

    static void add(Scenario s) {
        s.act("mode Animer, état vide, effet rune_burst à la tête au tick 2", () -> on(a -> {
                    a.tab(2);
                    String refused = a.anim().newState(STATE);
                    if (!refused.isEmpty() && !a.anim().states().contains(STATE)) {
                        throw new IllegalStateException("état refusé : " + refused);
                    }
                    a.anim().state(STATE);
                    a.anim().play(false);
                    a.anim().clip().events.clear();
                    a.anim().playhead(2);
                    if (!a.anim().addEvent("fx", EVENT)) {
                        throw new IllegalStateException("événement refusé : " + EVENT);
                    }
                    AtelierAnimFx.show(false);
                    // Glissé : la tête de lecture passe l'événement par petits pas.
                    for (float t = 2.5f; t <= 9; t += 1.5f) {
                        a.anim().playhead(t);
                    }
                }))
                .waitTicks(40)
                .expect("événement posé, lecture arrêtée", () -> screen().anim().clip().events.size() == 1
                        && !screen().anim().playing(), () -> "événements : " + screen().anim().clip().events)
                .check("vue sans les événements relevée", () -> {
                    hidden = pixels();
                    return null;
                })
                .act("événements montrés", () -> AtelierAnimFx.show(true))
                .waitTicks(3)
                .check("effet dessiné à l'arrêt, pixels de l'effet dans la vue", () -> {
                    int[] shown = pixels();
                    int changed = 0;
                    for (int i = 0; i < shown.length && i < hidden.length; i++) {
                        int a = shown[i], b = hidden[i];
                        int d = Math.abs((a & 0xFF) - (b & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF))
                                + Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF));
                        if (d > 60) {
                            changed++;
                        }
                    }
                    return AtelierAnimFx.drawnEffects() == 1 && changed > 400 ? null
                            : "effets dessinés " + AtelierAnimFx.drawnEffects() + ", pixels changés " + changed;
                })
                .shot("animer-effet");
        s.act("retour du mode Animer", () -> {
            AtelierAnimFx.show(true);
            on(a -> {
                a.anim().clip().events.clear();
                a.tab(0);
            });
        }).always();
    }

    private static int[] pixels() {
        try (NativeImage img = Screenshot.takeScreenshot(Scenarios.mc().getMainRenderTarget())) {
            int w = img.getWidth(), h = img.getHeight();
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out[y * w + x] = img.getPixelRGBA(x, y);
                }
            }
            return out;
        }
    }
}
