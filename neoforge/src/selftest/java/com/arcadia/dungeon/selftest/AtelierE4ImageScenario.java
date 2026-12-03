package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierImage;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.image.Mask;
import org.lwjgl.glfw.GLFW;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Correctifs de l'audit E4, éditeur d'image, joués avec de vrais gestes : changer d'outil au clavier pendant un trait
 * (le trait continue avec l'outil de l'appui, sans erreur), annuler en plein trait (le trait ne reprend pas), calque
 * unique non supprimable sans étape d'annulation vide, Suppr qui laisse le presse-papiers, agrandissement démesuré
 * refusé avant l'étape d'annulation, PNG géant refusé à la lecture de son en-tête.
 */
final class AtelierE4ImageScenario {

    private static final int INK = 0xFF12AB34;
    private static int[] before;
    private static int undoBefore, cx, cy;
    private static boolean refused;
    private static long tookMs;

    private AtelierE4ImageScenario() {}

    static void add(Scenario s) {
        s.act("E4 image : Atelier sur " + ID + " sans brouillon", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("mode Peinture, éditeur d'image, tout voir, pinceau de 1 pixel", () -> on(a -> {
                    a.tab(1);
                    if (!a.image().on) {
                        a.runAction("image.mode");
                    }
                    a.zoomCanvas(0, 0, 0);
                    a.image().ops.deselect();
                    a.image().symmetryV = false;
                    a.paint().color = INK;
                    a.paint().size = 1;
                    a.paint().opacity = 1f;
                    a.paint().mirror = false;
                    cx = a.doc().width() / 2;
                    cy = a.doc().height() / 2;
                }))
                .waitTicks(3);
        // B2 : avant le correctif, le premier glisser après la touche V levait une NullPointerException. L'écran
        // retient maintenant les raccourcis pendant un glisser ; l'outil est aussi changé directement, pour prouver
        // que le geste garde l'outil de l'appui même si un changement passe (menu, pilotage).
        s.act("pinceau : appui, outil déplacer, glisser, dégradé, glisser, tampon, glisser, relâché", () -> on(a -> {
                    a.image().tool = AtelierImage.BRUSH;
                    before = a.doc().pixels().clone();
                    undoBefore = a.doc().undoSize();
                    double[] p = at(a, cx, cy);
                    a.mouseClicked(p[0], p[1], 0);
                    a.keyPressed(GLFW.GLFW_KEY_V, 0, 0);
                    a.image().tool = AtelierImage.MOVE;
                    move(a, cx + 1, cy);
                    a.keyPressed(GLFW.GLFW_KEY_G, 0, GLFW.GLFW_MOD_SHIFT);
                    a.image().tool = AtelierImage.GRADIENT;
                    move(a, cx + 2, cy);
                    a.keyPressed(GLFW.GLFW_KEY_S, 0, 0);
                    a.image().tool = AtelierImage.STAMP;
                    p = move(a, cx + 3, cy);
                    a.mouseReleased(p[0], p[1], 0);
                }))
                .waitTicks(2)
                .expect("le trait de pinceau a continué : 4 pixels, une étape, l'outil choisi vaut pour le geste suivant",
                        () -> changed() == 4 && row(cx, cy, 4) && doc().undoSize() == undoBefore + 1
                                && screen().image().tool == AtelierImage.STAMP,
                        () -> "changés " + changed() + ", étapes " + (doc().undoSize() - undoBefore) + ", outil "
                                + screen().image().tool)
                .shot("e4-image-01-outil-change-pendant-le-trait");
        s.act("pinceau : appui, glisser, annuler en plein trait, glisser encore, relâché", () -> on(a -> {
                    a.image().tool = AtelierImage.BRUSH;
                    before = a.doc().pixels().clone();
                    undoBefore = a.doc().undoSize();
                    double[] p = at(a, cx, cy + 3);
                    a.mouseClicked(p[0], p[1], 0);
                    move(a, cx + 1, cy + 3);
                    a.undo();
                    move(a, cx + 2, cy + 3);
                    p = move(a, cx + 3, cy + 3);
                    a.mouseReleased(p[0], p[1], 0);
                }))
                .waitTicks(2)
                .expect("le trait annulé ne reprend pas : image et pile d'annulation d'avant le trait",
                        () -> changed() == 0 && doc().undoSize() == undoBefore,
                        () -> "changés " + changed() + ", étapes " + (doc().undoSize() - undoBefore));
        s.act("supprimer le seul calque", () -> on(a -> {
                    undoBefore = a.doc().undoSize();
                    refused = a.image().layers().size() == 1 && !a.image().layerDelete() && !a.image().layerMerge()
                            && !a.image().layerMove(1);
                }))
                .expect("refusé, sans étape d'annulation vide", () -> refused && doc().undoSize() == undoBefore,
                        () -> "étapes " + (doc().undoSize() - undoBefore));
        s.act("copier le trait, effacer une autre zone avec Suppr, coller plus bas", () -> on(a -> {
                    Mask m = a.image().mask();
                    m.rect(cx, cy, cx + 3, cy, Mask.REPLACE);
                    a.runAction("img.copy");
                    m.rect(cx, cy + 6, cx + 3, cy + 6, Mask.REPLACE);
                    a.keyPressed(GLFW.GLFW_KEY_DELETE, 0, 0);
                    a.image().ops.deselect();
                    a.image().ops.paste(cx, cy + 10);
                }))
                .expect("le presse-papiers tient toujours le trait copié", () -> row(cx, cy + 10, 4),
                        () -> String.format("#%08x", doc().pixels()[(cy + 10) * doc().width() + cx]));
        s.act("agrandir la sélection 1000 fois", () -> on(a -> {
                    a.image().mask().rect(cx, cy, cx + 3, cy, Mask.REPLACE);
                    before = a.doc().pixels().clone();
                    undoBefore = a.doc().undoSize();
                    refused = !a.image().ops.transform("scale", 1000);
                    a.image().ops.deselect();
                }))
                .expect("refusé avant l'étape d'annulation, image intacte",
                        () -> refused && changed() == 0 && doc().undoSize() == undoBefore,
                        () -> "refusé " + refused + ", changés " + changed());
        s.act("import d'un PNG valide de 20000 × 20000 (1 bit, quelques dizaines de Kio)", () -> {
                    byte[] png = hugePng(20000);
                    on(a -> {
                        long t0 = System.nanoTime();
                        refused = !a.image().ops.importPng(png, false);
                        tookMs = (System.nanoTime() - t0) / 1_000_000;
                    });
                })
                .expect("refusé à la lecture de l'en-tête, sans le décoder", () -> refused && tookMs < 50,
                        () -> "refusé " + refused + " en " + tookMs + " ms")
                // I18 : le même calcul que atelier_image_paint (pixels, rect) ; avant le correctif, un rectangle plein
                // au pinceau de 64 repassait un milliard de fois sur les mêmes pixels dans le fil du client.
                .act("4096 points au pinceau de 64 sur toute la texture, puis annuler", () -> on(a -> {
                    int w = a.doc().width(), h = a.doc().height();
                    java.util.List<int[]> boxes = new java.util.ArrayList<>();
                    for (int i = 0; i < 4096; i++) {
                        int x = i * 131 % w, y = i * 197 % h;
                        boxes.add(new int[] {x - 31, y - 31, x + 33, y + 33});
                    }
                    a.image().ops.deselect();
                    undoBefore = a.doc().undoSize();
                    a.doc().pushPaint();
                    long t0 = System.nanoTime();
                    int[] box = com.arcadia.dungeon.core.image.ImageOps.boxes(a.doc().paintTarget(), w, h, null, boxes,
                            INK, false);
                    com.arcadia.dungeon.client.atelier.AtelierLayers.touch(a.doc(), box[0], box[1], box[2], box[3]);
                    tookMs = (System.nanoTime() - t0) / 1_000_000;
                    refused = a.doc().pixels()[0] == INK;
                    a.undo();
                }))
                .expect("posés en une passe sur l'image, une étape d'annulation rendue",
                        () -> refused && tookMs < 50 && doc().undoSize() == undoBefore,
                        () -> "peint " + refused + " en " + tookMs + " ms")
                .act("retour à la vue 3D", () -> on(a -> a.runAction("image.mode")));
    }

    /** Point de l'écran au centre d'un pixel de la texture, dans l'éditeur d'image. */
    private static double[] at(AtelierScreen a, int x, int y) {
        float[] b = a.canvasBox();
        return new double[] {b[0] + (x + 0.5) * b[2], b[1] + (y + 0.5) * b[2]};
    }

    private static double[] move(AtelierScreen a, int x, int y) {
        double[] p = at(a, x, y);
        a.mouseDragged(p[0], p[1], 0, a.canvasBox()[2], 0);
        return p;
    }

    private static int changed() {
        int[] now = doc().pixels();
        int n = 0;
        for (int i = 0; i < now.length; i++) {
            n += now[i] != before[i] ? 1 : 0;
        }
        return n;
    }

    private static boolean row(int x, int y, int length) {
        for (int i = 0; i < length; i++) {
            if (doc().pixels()[y * doc().width() + x + i] != INK) {
                return false;
            }
        }
        return true;
    }

    /** PNG bien formé d'un bit par pixel, tout noir, de {@code side} pixels de côté. */
    private static byte[] hugePng(int side) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            ByteArrayOutputStream header = new ByteArrayOutputStream();
            DataOutputStream h = new DataOutputStream(header);
            h.writeInt(side);
            h.writeInt(side);
            h.write(new byte[] {1, 0, 0, 0, 0});
            chunk(out, "IHDR", header.toByteArray());
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            try (DeflaterOutputStream z = new DeflaterOutputStream(data, new Deflater(Deflater.BEST_SPEED))) {
                byte[] line = new byte[1 + (side + 7) / 8];
                for (int y = 0; y < side; y++) {
                    z.write(line);
                }
            }
            chunk(out, "IDAT", data.toByteArray());
            chunk(out, "IEND", new byte[0]);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] body) throws IOException {
        DataOutputStream d = new DataOutputStream(out);
        byte[] name = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(body);
        d.writeInt(body.length);
        d.write(name);
        d.write(body);
        d.writeInt((int) crc.getValue());
    }
}
