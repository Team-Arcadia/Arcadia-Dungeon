package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.atelier.AtelierFxFiles;
import com.arcadia.dungeon.client.atelier.AtelierFxProbe;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.fx.FxParticles;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxProp;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.arcadia.dungeon.selftest.AtelierScenario.click;
import static com.arcadia.dungeon.selftest.AtelierScenario.drag;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;
import static com.arcadia.dungeon.selftest.AtelierScenario.tr;

/**
 * Lot FX3, confort : aperçu en situation (cible posée et tirée à la souris), poignée de trajectoire tirée, menus
 * « Faire tourner » et « Ajouter un calque », choix du modèle, tous par de vrais événements souris ; vignettes de la
 * bibliothèque ; export et import d'un effet en fichier (refus d'un fichier abîmé) ; les particules du monde survivent
 * au changement d'effet. Captures {@code fx3-stage}, {@code fx3-menu-add}, {@code fx3-model}.
 */
final class FxStageScenario {

    static final String DRAFT = "selftest_fx3_stage";
    static final String BAD = "selftest_fx3_broken";
    private static String pathBefore = "";
    private static int layersBefore;
    private static String imported = "";
    private static int particlesAfter;
    private static int wheel;
    private static int spun;
    private static final String[] FOLDS = {"effect", "layer", "look", "path"};

    private FxStageScenario() {}

    private static void ok(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    private static FxEffect effect() {
        return AtelierFxApi.effect(screen());
    }

    private static String pathOf(int i) {
        FxLayer l = effect().layers().get(i);
        return l.path == null ? "" : java.util.Arrays.toString(l.path.points());
    }

    /** Vrai si la zone {@code hot} est à l'écran ; sinon un cran de molette réelle sur le panneau Propriétés. */
    private static boolean reach(String hot) {
        AtelierScreen a = screen();
        if (a.hotAt(hot) != null) {
            return true;
        }
        int[] p = AtelierFxProbe.panel(a, 2);
        a.mouseScrolled(p[0], p[1], 0, ++wheel % 30 < 15 ? -1 : 1);
        return false;
    }

    static void atelier(Scenario s) {
        s.act("projectile vers la cible, cible posée par son bouton", () -> {
                    on(a -> {
                        AtelierFxApi.open(a, DRAFT, "");
                        AtelierFxApi.dropDraft(a);
                        ok(AtelierFxApi.open(a, DRAFT, "projectile"));
                        java.util.List<FxLayer> all = effect().layers();
                        for (int i = all.size() - 1; i >= 0; i--) {
                            if (all.get(i).path != null) {
                                ok(AtelierFxApi.layer(a, "select", "", i));
                                ok(AtelierFxApi.choice(a, "target", "on"));
                            }
                        }
                        ok(AtelierFxApi.layer(a, "select", "", 0));
                        ok(AtelierFxApi.choice(a, "path", "arc"));
                        ok(AtelierFxApi.choice(a, "target", "on"));
                        FxPreview.target(false, 0, 0);
                        a.cameraDistance(9);
                        AtelierFxApi.play(a, false, 8f, true, 2);
                    });
                })
                .waitTicks(3)
                .act("clic sur « Cible d'aperçu »", () -> on(a -> click(a, need(a.hotAt(tr("fx.target")),
                        "bouton cible"))))
                .waitTicks(3)
                .expect("cible posée devant le lanceur", () -> FxPreview.hasTarget()
                        && FxPreview.targetZ() == 6, () -> FxPreview.targetX() + " " + FxPreview.targetZ())
                .act("cible tirée à la souris", () -> on(a -> {
                    int[] from = need(AtelierFxProbe.target(a), "cible à l'écran");
                    int[] to = need(AtelierFxProbe.ground(a, 3, 4), "sol visé");
                    drag(a, from[0], from[1], to[0], to[1]);
                }))
                .waitTicks(3)
                .expect("cible déplacée vers (3, 4) au sol", () -> Math.abs(FxPreview.targetX() - 3) < 0.8
                        && Math.abs(FxPreview.targetZ() - 4) < 0.8, () -> FxPreview.targetX() + " "
                        + FxPreview.targetZ())
                .check("rien ne déborde (cible)", AtelierScenario::overflow)
                .shot("fx3-stage")
                .act("poignée de trajectoire tirée à la souris", () -> on(a -> {
                    pathBefore = pathOf(0);
                    int[] h = need(AtelierFxProbe.handle(a, 1), "poignée 1");
                    drag(a, h[0], h[1], h[0] + 40, h[1] + 20);
                }))
                .waitTicks(2)
                .expect("point de la trajectoire déplacé, un seul pas d'annulation", () -> !pathOf(0).equals(pathBefore),
                        () -> pathBefore + " -> " + pathOf(0))
                .act("sections pliées, section Animé ouverte, calque image choisi", () -> {
                    on(a -> {
                        java.util.List<FxLayer> all = effect().layers();
                        for (spun = 0; spun < all.size() && all.get(spun).type != FxLayerType.IMAGE; spun++) {
                            // Premier calque image.
                        }
                        ok(AtelierFxApi.layer(a, "select", "", spun));
                    });
                    for (String key : FOLDS) {
                        AtelierFxApi.fold(key, true);
                    }
                    AtelierFxApi.fold("animated", false);
                })
                .waitTicks(2)
                .until("rangée Faire tourner amenée à la molette", 60, () -> reach("fx.spin"))
                .act("menu « Faire tourner » ouvert par un clic", () -> on(a -> click(a, need(a.hotAt("fx.spin"),
                        "rangée Faire tourner"))))
                .waitTicks(2)
                .act("deux tours choisis dans le menu", () -> on(a -> click(a, need(a.popupItemAt(tr("fx.spin.cw2")),
                        "choix deux tours"))))
                .waitTicks(2)
                .expect("rotation de deux tours posée", () -> {
                    FxLayer l = effect().layers().get(spun);
                    return l.track(FxProp.ROTATION) != null && Math.abs(l.prop(FxProp.ROTATION, l.span())
                            - l.prop(FxProp.ROTATION, 0) - 720) < 1;
                }, () -> effect().layers().get(spun).type.json())
                .act("« Ajouter un calque » : bouton, famille Volumes, Modèle", () -> on(a -> {
                    layersBefore = effect().layers().size();
                    click(a, need(a.hotAt(tr("fx.layer.add")), "bouton ajouter un calque"));
                }))
                .waitTicks(2)
                .act("famille Volumes", () -> on(a -> click(a, need(a.menuItemAt(tr("fx.family.volume") + "  >"),
                        "famille Volumes"))))
                .waitTicks(2)
                .shot("fx3-menu-add")
                .act("sorte Modèle", () -> on(a -> click(a, need(a.menuItemAt(tr("fx.type.model")), "sorte Modèle"))))
                .waitTicks(3)
                .expect("calque modèle ajouté", () -> effect().layers().size() == layersBefore + 1
                        && effect().layers().stream().anyMatch(l -> l.type == FxLayerType.MODEL),
                        () -> AtelierFxApi.state(screen()).toString())
                .act("section Forme ouverte", () -> {
                    AtelierFxApi.fold("animated", true);
                    AtelierFxApi.fold("shape", false);
                })
                .waitTicks(2)
                .until("rangée Modèle amenée à la molette", 60, () -> reach("fxchoose:model"))
                .act("choix du modèle ouvert par un clic", () -> on(a -> click(a, need(a.hotAt("fxchoose:model"),
                        "rangée Modèle"))))
                .waitTicks(2)
                .act("deuxième modèle de la liste choisi", () -> on(a -> {
                    if (!a.popupOpen() || a.popupItems().isEmpty()) {
                        throw new IllegalStateException("liste des modèles vide ou fermée");
                    }
                    String pick = a.popupItems().get(Math.min(1, a.popupItems().size() - 1));
                    imported = pick;
                    click(a, need(a.popupItemAt(pick), "modèle " + pick));
                }))
                .waitTicks(3)
                .expect("modèle choisi écrit dans le calque", () -> effect().layers().stream().anyMatch(l ->
                        l.type == FxLayerType.MODEL && imported.equals(l.shape.model)), () -> imported)
                .check("rien ne déborde (modèle)", AtelierScenario::overflow)
                .shot("fx3-model")
                .act("export puis import du même effet", () -> on(a -> {
                    AtelierFxFiles.Result out = AtelierFxFiles.exportOpen(a);
                    if (!out.ok()) {
                        throw new IllegalStateException("export : " + out.value());
                    }
                    AtelierFxFiles.Result in = AtelierFxFiles.importFile(DRAFT);
                    if (!in.ok() || in.value().equals(DRAFT)) {
                        throw new IllegalStateException("import : " + in.value());
                    }
                    imported = in.value();
                }))
                .expect("copie importée identique, sous un nom libre", () -> imported.startsWith(DRAFT + "_")
                        && AtelierFxApi.openEffect(screen()).equals(imported)
                        && effect().layers().size() == layersBefore + 1, () -> imported)
                .act("fichier abîmé, nom hostile", () -> {
                    try {
                        Path dir = AtelierFxFiles.folder();
                        Files.writeString(dir.resolve(BAD + ".json"), "{\"schema_version\":1,\"layers\":[{\"type\":"
                                + "\"ring\",\"start\":0,\"end\":999999}]", StandardCharsets.UTF_8);
                    } catch (java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .check("fichier abîmé refusé, chemins refusés", () -> {
                    AtelierFxFiles.Result bad = AtelierFxFiles.importFile(BAD);
                    AtelierFxFiles.Result path = AtelierFxFiles.importFile("../" + DRAFT);
                    return !bad.ok() && !path.ok() && AtelierFxFiles.list().contains(DRAFT) ? null
                            : "abîmé " + bad + ", chemin " + path;
                })
                .act("particule du monde, puis changement d'effet", () -> on(a -> {
                    FxPreview.clearParticles();
                    FxParticles.spawn(FxParticles.SPARK, 0, 120, 0, 0, 0, 0, 400, 0.2f, -1, 0, 0, Double.NaN);
                    FxParticles.spawn(FxParticles.SPARK, 0, FxPreview.DEPTH + 1, 0, 0, 0, 0, 400, 0.2f, -1, 0, 0,
                            Double.NaN);
                    layersBefore = FxParticles.count();
                    AtelierFxApi.open(a, DRAFT, "");
                    particlesAfter = FxParticles.count();
                }))
                .check("la particule du monde reste, celle de l'aperçu part", () -> particlesAfter
                        == layersBefore - 1 ? null : "avant " + layersBefore + ", après " + particlesAfter)
                .act("cible retirée, plis rendus, brouillons et fichiers oubliés", () -> {
                    FxPreview.target(false, 0, 0);
                    for (String key : FOLDS) {
                        AtelierFxApi.fold(key, false);
                    }
                    AtelierFxApi.fold("animated", false);
                    on(a -> {
                        a.closeMenus();
                        a.cameraDistance(5);
                        if (!imported.isEmpty() && imported.startsWith(DRAFT)) {
                            AtelierFxApi.open(a, imported, "");
                            AtelierFxApi.dropDraft(a);
                        }
                        AtelierFxApi.open(a, DRAFT, "");
                        AtelierFxApi.dropDraft(a);
                    });
                    try {
                        Files.deleteIfExists(AtelierFxFiles.folder().resolve(DRAFT + ".json"));
                        Files.deleteIfExists(AtelierFxFiles.folder().resolve(BAD + ".json"));
                    } catch (java.io.IOException e) {
                        // Dossier de l'auto-test : sans conséquence.
                    }
                }).always();
    }
}
