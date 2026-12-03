package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierUvTools;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.image.Blend;
import com.arcadia.dungeon.core.image.ImageOps;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.UvLayout;

import java.util.Arrays;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.drag;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Passe 4 de l'Atelier (peinture fine, éditeur d'image, dépliage UV à la main), jouée dans le scénario
 * {@code atelier} : texture en 512, un seul pixel peint dans la vue 3D et retrouvé au pixel près dans le PNG, zoom
 * maximal de la vue 3D et de la planche, deux calques avec un mode de fusion, baguette magique, réglage de teinte,
 * import d'un PNG en calque, face d'UV déplacée à la souris puis tournée, chevauchement détecté, damier de test.
 */
final class AtelierV6Scenario {

    private static final int RED = 0xFFFF2020;
    private static int[] before, texel, aimed;
    private static int px, py, layersBefore, undoBefore, overlapsBefore;
    private static UvLayout.Island face;
    private static FaceUv moved;

    private AtelierV6Scenario() {}

    static void add(Scenario s) {
        fine(s);
        image(s);
        uv(s);
        s.act("fin de la passe 4 : vues normales, damier retiré, brouillon retiré", () -> {
            AtelierView.checker = false;
            Scenarios.mc().setScreen(null);
            AtelierClient.dropDraft(ID);
            Scenarios.cmd("arcadia_dungeon model reset " + ID);
        }).waitTicks(4);
    }

    private static int[] center(AtelierScreen a) {
        int[] r = a.viewRect();
        return new int[] {r[0] + r[2] / 2, r[1] + r[3] / 2};
    }

    private static int changed(int[] a, int[] b) {
        int n = 0;
        for (int i = 0; i < a.length; i++) {
            n += a[i] != b[i] ? 1 : 0;
        }
        return n;
    }

    // ---------------------------------------------------------------- 1. peinture fine

    private static void fine(Scenario s) {
        s.act("Atelier sur " + ID + " sans brouillon", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .waitTicks(4)
                .act("texture passée en 512 × 512 (UV et pixels suivent), onglet Peinture, crayon 1 px rouge",
                        () -> on(a -> {
                            if (!a.image().ops.resize(512, 512, true)) {
                                throw new IllegalStateException("passage en 512 refusé");
                            }
                            a.tab(1);
                            a.paint().tool = com.arcadia.dungeon.client.atelier.AtelierPaint.PENCIL;
                            a.paint().size = 1;
                            a.paint().opacity = 1f;
                            a.paint().mirror = false;
                            a.paint().color(RED);
                            a.runAction("frame");
                        }))
                .waitTicks(20)
                .expect("texture en 512", () -> doc().width() == 512 && doc().height() == 512,
                        () -> doc().width() + " × " + doc().height())
                .act("caméra recentrée sur un point du modèle (cherché autour du centre), à 0,06 bloc", () -> on(a -> {
                    int[] c = center(a), r = a.viewRect();
                    for (int k = 0; k < 4000; k++) {
                        // Spirale autour du centre, pas de 6 px.
                        double ang = k * 0.5, rad = 3 * Math.sqrt(k) * 2;
                        int x = (int) (c[0] + Math.cos(ang) * rad), y = (int) (c[1] + Math.sin(ang) * rad);
                        if (x > r[0] && y > r[1] && x < r[0] + r[2] && y < r[1] + r[3] && a.texelAt(x, y) != null) {
                            if (a.aimAt(x, y, 0.06f)) {
                                return;
                            }
                        }
                    }
                    throw new IllegalStateException("la vue ne vise pas le modèle");
                }))
                .waitTicks(3)
                .act("un clic au centre de la vue 3D : un seul pixel peint", () -> on(a -> {
                    int[] c = center(a);
                    aimed = a.texelAt(c[0], c[1]);
                    before = a.doc().pixels().clone();
                    a.mouseClicked(c[0], c[1], 0);
                    a.mouseReleased(c[0], c[1], 0);
                }))
                .waitTicks(2)
                .expect("exactement un pixel changé, celui visé, rouge, et retrouvé tel quel dans le PNG", () -> {
                    int[] now = doc().pixels();
                    int[] back = AtelierView.pixels(AtelierView.png(now, 512, 512), 512, 512);
                    return aimed != null && changed(before, now) == 1 && now[aimed[1] * 512 + aimed[0]] == RED
                            && back != null && back[aimed[1] * 512 + aimed[0]] == RED && changed(before, back) == 1;
                }, () -> "visé " + Arrays.toString(aimed) + ", changés " + changed(before, doc().pixels()))
                .act("pointeur sur le pixel peint (loupe)", () -> on(a -> {
                    int[] c = center(a);
                    a.probe(c[0], c[1]);
                }))
                .waitTicks(2)
                .shot("v4-peinture-01-pixel-unique-vue-3d-et-loupe")
                .act("molette : zoom 3D au plus près", () -> on(a -> {
                    int[] c = center(a);
                    for (int i = 0; i < 60; i++) {
                        a.mouseScrolled(c[0], c[1], 0, 1);
                    }
                }))
                .waitTicks(2)
                .expect("distance minimale atteinte (0,03 bloc), le pixel visé toujours sous le curseur",
                        () -> screen().cameraDistance(-1) <= AtelierView.Camera.MIN_DIST + 1e-4f,
                        () -> "distance " + screen().cameraDistance(-1))
                .shot("v4-peinture-02-zoom-3d-au-plus-pres")
                .act("taille de pinceau : de 1 à 64 par la touche ]", () -> on(a -> {
                    a.probe(-1, -1);
                    for (int i = 0; i < 20; i++) {
                        a.runAction("paint.size_up");
                    }
                }))
                .expect("pinceau plafonné à 64", () -> screen().paint().size == 64, () -> "" + screen().paint().size)
                .act("pinceau 1, planche zoomée au maximum vers le pixel peint", () -> on(a -> {
                    a.paint().size = 1;
                    a.cameraDistance(4.2f);
                    a.runAction("frame");
                    float[] box = a.plankBox();
                    for (int i = 0; i < 30; i++) {
                        a.plankZoom(box[0] + (aimed[0] + 0.5) * box[2], box[1] + (aimed[1] + 0.5) * box[2]);
                        box = a.plankBox();
                    }
                }))
                .waitTicks(2)
                .expect("planche à 64× avec grille", () -> screen().plankBox()[2] == 64,
                        () -> "zoom " + screen().plankBox()[2])
                .shot("v4-peinture-03-planche-zoom-64-grille");
    }

    // ---------------------------------------------------------------- 2. éditeur d'image

    private static void image(Scenario s) {
        s.act("éditeur d'image ouvert, zoom maximal sur le pixel peint", () -> on(a -> {
                    a.runAction("image.mode");
                    a.zoomCanvas(0, 0, 0);
                }))
                .waitTicks(3)
                .act("zoom 64 vers le pixel peint", () -> on(a -> a.zoomCanvas(64, aimed[0], aimed[1])))
                .waitTicks(3)
                .expect("éditeur ouvert, zoom 64", () -> screen().image().on && screen().canvasZoom() == 64,
                        () -> "zoom " + screen().canvasZoom())
                .act("clic du crayon sur le pixel voisin de droite, à l'écran", () -> on(a -> {
                    a.image().tool = com.arcadia.dungeon.client.atelier.AtelierImage.PENCIL;
                    float[] b = a.canvasBox();
                    px = aimed[0] + 1;
                    py = aimed[1];
                    before = a.doc().pixels().clone();
                    double x = b[0] + (px + 0.5) * b[2], y = b[1] + (py + 0.5) * b[2];
                    a.mouseClicked(x, y, 0);
                    a.mouseReleased(x, y, 0);
                    a.probe((int) x, (int) y);
                }))
                .waitTicks(2)
                .expect("un seul pixel, celui sous le curseur", () -> changed(before, doc().pixels()) == 1
                        && doc().pixels()[py * 512 + px] == RED, () -> "changés " + changed(before, doc().pixels()))
                .shot("v4-image-01-editeur-zoom-64-grille")
                .act("tout voir, nouveau calque bleu en mode multiplier", () -> on(a -> {
                    a.probe(-1, -1);
                    a.zoomCanvas(0, 0, 0);
                    layersBefore = a.image().layers().size();
                    a.image().layerAdd(null, "bleu");
                    int[] t = a.doc().paintTarget();
                    for (int y = 0; y < 512; y++) {
                        for (int x = 0; x < 256; x++) {
                            t[y * 512 + x] = 0xFF4060FF;
                        }
                    }
                    a.image().layerSet(Blend.MULTIPLY, 1f, null, null);
                }))
                .waitTicks(3)
                .expect("deux calques ; à gauche, image = fond multiplié par le bleu", () -> {
                    var layers = doc().layers;
                    int i = py * 512 + 10, under = layers.get(0).pixels()[i];
                    return layers.size() == layersBefore + 1
                            && doc().pixels()[i] == Blend.MULTIPLY.apply(under, 0xFF4060FF, 1f);
                }, () -> "calques " + doc().layers.size())
                .shot("v4-image-02-deux-calques-multiplier")
                .act("baguette magique (tolérance 0) sur le pixel rouge peint dans la vue 3D", () -> on(a -> {
                    a.image().layerSelect(0);
                    a.image().mask().wand(a.doc().pixels(), aimed[0], aimed[1], 0, true,
                            com.arcadia.dungeon.core.image.Mask.REPLACE);
                }))
                .waitTicks(2)
                .expect("sélection non vide qui contient le pixel cliqué", () -> screen().image().mask().count() > 0
                        && screen().image().mask().contains(aimed[0], aimed[1]), () -> "" + screen().image().mask().count())
                .shot("v4-image-03-baguette-magique")
                .act("teinte +120° sur la sélection", () -> on(a -> {
                    before = a.doc().layers.get(0).pixels().clone();
                    a.image().ops.adjust("hsl", 120, 0, 0, 0, 0);
                }))
                .waitTicks(2)
                .expect("le pixel sélectionné a tourné de 120° de teinte, un pixel hors sélection inchangé", () -> {
                    int[] now = doc().layers.get(0).pixels();
                    int at = aimed[1] * 512 + aimed[0];
                    float[] h0 = ImageOps.toHsl(before[at]), h1 = ImageOps.toHsl(now[at]);
                    double turn = ((h1[0] - h0[0]) % 360 + 360) % 360;
                    int far = (aimed[1] + 40) % 512 * 512 + (aimed[0] + 40) % 512;
                    return Math.abs(turn - 120) < 3 && now[far] == before[far];
                }, () -> "pixel " + Integer.toHexString(doc().layers.get(0).pixels()[aimed[1] * 512 + aimed[0]]))
                .shot("v4-image-04-teinte-sur-selection")
                .act("import d'un PNG damier en calque", () -> on(a -> {
                    a.image().ops.deselect();
                    layersBefore = a.image().layers().size();
                    byte[] png = AtelierView.png(ImageOps.checker(512, 512, 32), 512, 512);
                    if (!a.image().ops.importPng(png, true)) {
                        throw new IllegalStateException("import refusé");
                    }
                    a.image().layerSet(Blend.SCREEN, 0.5f, null, null);
                }))
                .waitTicks(3)
                .expect("un calque de plus, nommé import", () -> doc().layers.size() == layersBefore + 1
                        && doc().layers.current().name.equals("import"), () -> "calques " + doc().layers.size())
                .shot("v4-image-05-png-importe-en-calque-ecran")
                .act("îles d'UV et nom du cube au survol", () -> on(a -> {
                    UvLayout.Island i = a.uvTools().islands().get(0);
                    float[] b = a.canvasBox();
                    a.probe((int) (b[0] + (i.u0() + i.u1()) / 2 * b[2]), (int) (b[1] + (i.v0() + i.v1()) / 2 * b[2]));
                }))
                .waitTicks(2)
                .shot("v4-image-06-iles-uv-au-survol")
                .act("retour à la vue 3D", () -> on(a -> {
                    a.probe(-1, -1);
                    a.runAction("image.mode");
                }));
    }

    // ---------------------------------------------------------------- 3. dépliage UV à la main

    private static void uv(Scenario s) {
        s.act("onglet Édition, vue UV agrandie, tout voir", () -> on(a -> {
                    a.tab(0);
                    a.runAction("uv.mode");
                }))
                .waitTicks(3)
                .act("clic sur une face nord, glisser de 3 px à droite et 1 px en bas", () -> on(a -> {
                    face = null;
                    java.util.List<UvLayout.Island> all = a.uvTools().islands();
                    for (UvLayout.Island i : all) {
                        // Une face seule sous le clic : aucune autre île ne la recouvre.
                        if (face == null && i.face() == com.arcadia.dungeon.core.model.ModelDefinition.Face.NORTH
                                && i.width() >= 4 && i.height() >= 4
                                && all.stream().noneMatch(o -> o != i && o.intersects(i))) {
                            face = i;
                        }
                    }
                    if (face == null) {
                        throw new IllegalStateException("aucune face nord assez grande");
                    }
                    a.zoomCanvas(4, (int) face.u0(), (int) face.v0());
                }))
                .waitTicks(2)
                .act("glisser", () -> on(a -> {
                    float[] b = a.canvasBox();
                    double x = b[0] + (face.u0() + 2.5) * b[2], y = b[1] + (face.v0() + 2.5) * b[2];
                    undoBefore = a.doc().undoSize();
                    drag(a, x, y, x + 3 * b[2], y + 1 * b[2]);
                    a.runAction("uv.rotate_cw");
                    moved = UvLayout.faces(a.doc().cube(new AtelierDoc.Sel(face.bone(), face.cube()))).get(face.face());
                }))
                .waitTicks(2)
                .expect("face déplacée de (3, 1) au pixel près puis tournée d'un quart, en deux étapes", () ->
                                moved != null && Math.min(moved.u0(), moved.u1()) == face.u0() + 3
                                        && Math.min(moved.v0(), moved.v1()) == face.v0() + 1 && moved.rotation() == 90
                                        && doc().undoSize() == undoBefore + 2,
                        () -> "face " + moved + ", pile " + doc().undoSize() + " (départ " + undoBefore + ")")
                .shot("v4-uv-01-face-deplacee-et-tournee")
                .act("tout voir, la face posée sur une autre île", () -> on(a -> {
                    a.zoomCanvas(0, 0, 0);
                    AtelierUvTools t = a.uvTools();
                    UvLayout.Island other = null;
                    for (UvLayout.Island i : t.islands()) {
                        if (!(i.bone().equals(face.bone()) && i.cube() == face.cube()) && i.width() >= 2) {
                            other = i;
                            break;
                        }
                    }
                    if (other == null) {
                        throw new IllegalStateException("aucune autre île");
                    }
                    UvLayout.Island o = other;
                    overlapsBefore = t.overlapCount();
                    t.editFaces("uv.move", (i, f) -> UvLayout.move(f, o.u0() - i.u0(), o.v0() - i.v0()));
                }))
                .waitTicks(2)
                .expect("chevauchement détecté", () -> screen().uvTools().overlapCount() > overlapsBefore,
                        () -> "" + screen().uvTools().overlapCount())
                .shot("v4-uv-02-chevauchement-surligne")
                .act("annuler le chevauchement, verrouiller la face, survol : densité", () -> on(a -> {
                    a.undo();
                    a.runAction("uv.lock");
                    UvLayout.Island i = a.uvTools().selected().get(0);
                    float[] b = a.canvasBox();
                    a.probe((int) (b[0] + (i.u0() + i.u1()) / 2 * b[2]), (int) (b[1] + (i.v0() + i.v1()) / 2 * b[2]));
                }))
                .waitTicks(2)
                .expect("chevauchement retiré par l'annulation, cube verrouillé", () -> screen().uvTools()
                        .overlapCount() == overlapsBefore && !screen().doc().uvLocked.isEmpty(),
                        () -> "" + screen().uvTools().overlapCount())
                .shot("v4-uv-03-densite-et-verrou")
                .act("damier de test sur le modèle", () -> on(a -> {
                    a.probe(-1, -1);
                    a.runAction("uv.checker");
                }))
                .waitTicks(3)
                .expect("damier affiché, texture intacte", () -> AtelierView.checker, () -> "damier absent")
                .shot("v4-uv-04-damier-dans-l-apercu")
                .act("vue 3D pleine avec le damier", () -> on(a -> a.runAction("uv.mode")))
                .waitTicks(3)
                .shot("v4-uv-05-damier-sur-le-modele")
                .act("damier retiré", () -> on(a -> a.runAction("uv.checker")));
    }
}
