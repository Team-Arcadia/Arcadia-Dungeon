package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.entity.enemy.EnemyModel;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.IkRig;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.integration.arcadiabuild.AtelierPanel;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;

import static com.arcadia.dungeon.selftest.AtelierScenario.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioCreate.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioEdit.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioFiles.*;

/** Étapes du scénario {@code atelier} : onglet « Animer ». */
final class AtelierScenarioAnim {

    // ---------------------------------------------------------------- animations (onglet « Animer »)

    static double armBefore;
    static double[] tipBefore;
    static int keysBefore;

    static void dropAnimWork() {
        try {
            Path folder = AtelierClient.dir("anim").resolve(ID);
            if (Files.isDirectory(folder)) {
                try (var files = Files.list(folder)) {
                    for (Path f : files.toList()) {
                        Files.deleteIfExists(f);
                    }
                }
            }
        } catch (java.io.IOException ignored) {
            // Dossier de travail resté : sans effet sur l'essai.
        }
    }

    /** Clip joué par le rendu de l'entité vivante à la dernière image ({@code null} : le code). */
    static Object liveClip() {
        var mc = Scenarios.mc();
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof com.arcadia.dungeon.entity.enemy.EnemyEntity
                    && mc.getEntityRenderDispatcher().getRenderer(e)
                    instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> r
                    && r.getModel() instanceof EnemyModel<?> m) {
                return m.lastClip();
            }
        }
        return "aucune entité";
    }

    static void animating(Scenario s) {
        s.act("réouverture de l'Atelier", () -> {
            if (!AtelierPanel.openChosen()) {
                throw new IllegalStateException("demande d'ouverture non envoyée");
            }
        })
                .until("Atelier rouvert", 100, () -> screen() != null)
                .waitTicks(5)
                .act("clic sur « Animer »", () -> press("tab.anim"))
                .waitTicks(4)
                .act("onglet « Animer », état Attaque 1, os arm_r choisi dans l'arbre", () -> {
                    hot("state:attack1");
                    on(a -> click(a, need(a.rowAt(new AtelierDoc.Sel("arm_r", -1)), "ligne arm_r")));
                })
                .waitTicks(4)
                .expect("os choisi et durées du serveur lues", () -> anim().bone().equals("arm_r")
                                && anim().serverTiming()[1] > 0 && anim().serverTiming()[0] > 0,
                        () -> "os " + anim().bone() + ", serveur " + anim().serverTiming()[1])
                .expect("aucun bouton ne déborde", () -> overflow() == null, AtelierScenario::overflow)
                .waitTicks(3).shot("anim-01-onglet-animer")
                .act("tête de lecture au tick 6 (clic sur la règle), clé (K), puis poignée X tirée : rotation FK", () -> {
                    on(a -> click(a, need(a.anim().rulerPoint(6), "règle")));
                    press("anim.key");
                    armBefore = anim().clip().eval("arm_r", 0, 6, 0);
                    on(a -> {
                        float[] p = a.anim().axisPoint(a.camera(), 0, a.handleLength());
                        drag(a, p[0], p[1], p[0] + 60, p[1]);
                    });
                })
                .waitTicks(3)
                .expect("clés posées au tick 6 et bras tourné de 30°", () -> anim().clip().keyCount() == 3
                                && Math.abs(anim().clip().eval("arm_r", 0, 6, 0) - armBefore - 30) < 0.5
                                && anim().undoSize() == 2,
                        () -> "clés " + anim().clip().keyCount() + ", rx " + anim().clip().eval("arm_r", 0, 6, 0)
                                + ", annulations " + anim().undoSize())
                .shot("anim-02-cle-et-rotation-fk")
                .act("outil IK : la main droite tirée au tick 12", () -> {
                    press("anim.tool.2");
                    on(a -> click(a, need(a.anim().rulerPoint(12), "règle")));
                    on(a -> {
                        IkRig.Chain chain = a.anim().rig().chainOf("arm_r");
                        tipBefore = a.anim().tip(chain);
                        float[] p = a.camera().project(tipBefore[0], tipBefore[1], tipBefore[2]);
                        drag(a, p[0], p[1], p[0] - 30, p[1] - 22);
                    });
                })
                .waitTicks(3)
                .expect("main déplacée, résultat cuit en clés de rotation au tick 12", () -> {
                    double[] t = anim().tip(anim().rig().chainOf("arm_r"));
                    double moved = Math.abs(t[0] - tipBefore[0]) + Math.abs(t[1] - tipBefore[1]) + Math.abs(t[2] - tipBefore[2]);
                    AnimClip c = anim().clip();
                    return moved > 3 && c.base().curve("arm_r", 0, false).at(12) != null
                            && c.base().curve("arm_r", 2, false).at(12) != null;
                }, () -> "clés " + anim().clip().keyCount())
                .shot("anim-03-main-tiree-en-ik")
                .act("feuille de clés : clé du tick 6 glissée au tick 9, copiée puis collée au tick 20", () -> {
                    on(a -> {
                        int[] from = need(a.anim().keyPoint(6), "clé 6");
                        int[] to = a.anim().keyPoint(9);
                        drag(a, from[0], from[1], to[0], to[1]);
                    });
                    anim().copyKeys();
                    on(a -> click(a, need(a.anim().rulerPoint(20), "règle")));
                    keysBefore = anim().clip().keyCount();
                    anim().pasteKeys();
                })
                .waitTicks(3)
                .expect("clé déplacée (6 → 9) et collée (20)", () -> {
                    var c = anim().clip().base().curve("arm_r", 0, false);
                    return c.at(6) == null && c.at(9) != null && c.at(20) != null
                            && anim().clip().keyCount() == keysBefore + 3;
                }, () -> "clés " + anim().clip().keyCount())
                .shot("anim-04-feuille-de-cles").shot("v2-15-animation-cles")
                .act("clic droit sur la clé du tick 9", () -> on(a -> {
                    int[] p = need(a.anim().keyPoint(9), "clé 9");
                    rightClick(a, p[0], p[1]);
                }))
                .waitTicks(3)
                .expect("menu contextuel de la clé, avec les interpolations",
                        () -> screen().menuItemAt(tr("anim.interp.linear")) != null, () -> "menu absent")
                .shot("v2-17-menu-contextuel-ligne-de-temps")
                .act("Échap referme le menu", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)))
                .expect("Atelier toujours ouvert", () -> screen() != null, () -> "Atelier fermé")
                .act("panneau de courbes", () -> press("anim.curves"))
                .waitTicks(3).shot("anim-05-courbes")
                .act("clé du tick 9 choisie", () -> anim().selectKey(9, false))
                .waitTicks(3)
                .act("poignée de Bézier droite tirée à la souris", () -> on(a -> {
                    int[] p = need(a.anim().bezierHandlePoint(9, 1), "poignée de Bézier");
                    handleBefore = handles();
                    drag(a, p[0], p[1], p[0] + 14, p[1] - 12);
                }))
                .waitTicks(3)
                .expect("la poignée est devenue libre et a bougé", () -> handles() != handleBefore && freeHandle(),
                        () -> "poignées : " + handleBefore + " -> " + handles())
                .shot("v2-16-animation-courbes")
                .act("fenêtre en 640 × 360", () -> window(640, 360))
                .waitTicks(12)
                .expect("interface de 640 × 360", () -> screen().width == 640 && screen().height == 360,
                        () -> screen().width + " × " + screen().height)
                .check("aucun bouton ne déborde (Animer, 640 × 360)", AtelierScenario::overflow)
                .shot("v2-20-animation-640x360")
                .act("fenêtre rendue à sa taille", () -> window(windowSize[0], windowSize[1]))
                .waitTicks(12)
                .act("retour aux clés, pelure d'oignon, miroir de pose, lecture", () -> {
                    press("anim.sheet");
                    press("anim.onion");
                    on(a -> click(a, need(a.anim().rulerPoint(9), "règle")));
                    press("anim.mirror_pose");
                    on(a -> a.anim().play(true));
                })
                .until("la tête de lecture avance", 60, () -> anim().playhead() > 12)
                .expect("miroir : le bras gauche a reçu des clés", () -> anim().clip().keyed("arm_l", 0),
                        () -> "os " + anim().clip().bones())
                .shot("anim-06-lecture-pelure-miroir")
                .act("pause, annuler puis rétablir le miroir", () -> {
                    on(a -> a.anim().play(false));
                    anim().undo();
                })
                .expect("annulé : plus de clé à gauche", () -> !anim().clip().keyed("arm_l", 0), () -> "toujours là")
                .act("rétablir, puis « Créer depuis le code »", () -> {
                    anim().redo();
                    press("anim.bake");
                })
                .waitTicks(3)
                .expect("animation codée de l'attaque cuite en clés, repère d'impact sur l'anticipation du serveur",
                        () -> anim().clip().keyCount() > 10 && anim().clip().length == anim().serverTiming()[1]
                                && anim().clip().markers.get("strike") == anim().serverTiming()[0]
                                && anim().warning().isEmpty(),
                        () -> "clés " + anim().clip().keyCount() + ", " + anim().warning() + " " + screen().status())
                .act("tête de lecture sur l'impact", () -> on(a -> click(a,
                        need(a.anim().rulerPoint(a.anim().serverTiming()[0]), "règle"))))
                .waitTicks(3).shot("anim-07-cuit-depuis-le-code")
                .act("état Repos : cuit depuis le code, tête grossie (clé d'échelle), aperçu sur l'entité vivante", () -> {
                    press("anim.onion");
                    hot("state:idle");
                    press("anim.bake");
                    on(a -> {
                        a.anim().selectBone("head");
                        a.anim().playhead(0);
                        for (int ch = 6; ch < 9; ch++) {
                            a.anim().key("head", ch, 1.7);
                        }
                    });
                    press("anim.entity");
                })
                .waitTicks(12)
                .expect("aperçu actif, brouillon joué par le rendu du jeu", () -> screen().preview().active()
                                && ClipLibrary.source(ID, "idle").equals("draft"),
                        () -> "source " + ClipLibrary.source(ID, "idle") + ", " + screen().status())
                .shot("anim-08-apercu-entite-vivante")
                .act("fin de l'aperçu, « Publier le clip »", () -> {
                    press("anim.entity");
                    press("anim.publish");
                })
                .until("clip publié reçu du serveur", 300, () -> ClipLibrary.published(ID, "idle") != null)
                .waitTicks(10)
                .expect("le serveur a répondu", () -> screen().status().equals(I18n.get(K + "anim.published")),
                        () -> screen().status())
                .shot("anim-09-clip-publie")
                .act("Échap : l'entité vivante du monde joue le clip", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)))
                .waitTicks(30)
                .expect("le rendu de l'entité joue le clip publié", () -> liveClip() instanceof
                        com.arcadia.dungeon.core.anim.CompiledClip, () -> "joué : " + liveClip())
                .shot("anim-10-entite-vivante-joue-le-clip")
                .act("réouverture, onglet Animer, « Revenir au code »", () -> {
                    if (!AtelierPanel.openChosen()) {
                        throw new IllegalStateException("demande d'ouverture non envoyée");
                    }
                })
                .until("Atelier rouvert", 100, () -> screen() != null)
                .waitTicks(5)
                .act("clic sur « Animer »", () -> press("tab.anim"))
                .waitTicks(4)
                .act("retour au code pour le repos", () -> {
                    hot("state:idle");
                    // Depuis E4 (I5), le retour au code se confirme par un second clic.
                    press("anim.to_code");
                    press("anim.to_code");
                })
                .until("clip retiré chez le client", 300, () -> ClipLibrary.published(ID, "idle") == null)
                .waitTicks(10).shot("anim-11-retour-au-code")
                .act("Échap", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)))
                .waitTicks(30)
                .expect("l'entité est de nouveau animée par le code", () -> liveClip() == null,
                        () -> "joué : " + liveClip())
                .shot("anim-12-entite-vivante-code");
    }
}
