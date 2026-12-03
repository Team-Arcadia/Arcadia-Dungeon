package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.anim.ClipEvents;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.entity.ModelDummyEntity;

import java.util.Arrays;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.anim;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.drag;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.press;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Passe 5 de l'Atelier, jouée dans le scénario {@code atelier} : rectangle d'UV d'une face tiré à la souris sur la
 * planche (déplacé, redimensionné par un coin, arrêté au bord de la texture, chaque geste annulé d'un coup), coup de
 * pinceau qui ne renvoie que son rectangle à la carte graphique, brouillon local retiré par le retour au défaut, et
 * événements posés sur un clip de coffre puis joués par un coffre mannequin en jeu.
 */
final class AtelierV5Scenario {

    private static final String CHEST = "chest_boss";
    private static final String STATE = "v5_salut";
    private static double[] before, moved, sized;
    private static int undoBefore, firedBefore, du, dv, dr, db;

    private AtelierV5Scenario() {}

    static void add(Scenario s) {
        uvDrag(s);
        brush(s);
        resetDraft(s);
        chestEvents(s);
    }

    static void cleanup() {
        Scenarios.cmd("arcadia_dungeon model despawn");
        Scenarios.cmd("arcadia_dungeon model reset " + CHEST + " " + STATE);
        AtelierClient.dropDraft(CHEST);
        try {
            java.nio.file.Files.deleteIfExists(AtelierClient.dir("anim").resolve(CHEST).resolve(STATE + ".json"));
        } catch (java.io.IOException e) {
            // Brouillon de clip resté : l'étape suivante l'accepte comme état déjà créé.
        }
    }

    private static void open(Scenario s, String id) {
        s.act("Atelier demandé sur " + id, () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(id);
                    AtelierClient.open(id);
                })
                .until("Atelier ouvert sur " + id, 100, () -> screen() != null && doc().id.equals(id))
                .waitTicks(6);
    }

    private static double[] rect() {
        return screen().uv().faceRect();
    }

    private static boolean same(double[] a, double[] b) {
        return a != null && b != null && Arrays.equals(a, b);
    }

    private static boolean whole(double[] r) {
        for (double v : r) {
            if (v != Math.rint(v)) {
                return false;
            }
        }
        return true;
    }

    /** Pixels d'écran par pixel de texture sur la planche. */
    private static double zoom() {
        int[] at = screen().uv().screenRect();
        double[] r = rect();
        return (at[2] - at[0]) / (r[2] - r[0]);
    }

    // ---------------------------------------------------------------- 1. rectangle d'UV tiré à la souris

    private static void uvDrag(Scenario s) {
        open(s, ID);
        s.act("onglet Modèle, un cube choisi, UV par face, face nord", () -> on(a -> {
                    a.tab(0);
                    for (ModelDefinition.Bone bone : a.doc().model().bones()) {
                        if (!bone.cubes().isEmpty()) {
                            a.doc().select(new AtelierDoc.Sel(bone.name(), 0), false);
                            break;
                        }
                    }
                    a.uvFaceMode(true);
                    a.uvFace(ModelDefinition.Face.NORTH.ordinal());
                }))
                .waitTicks(4)
                .expect("le rectangle de la face nord est sur la planche", () -> rect() != null
                        && screen().uv().screenRect() != null, () -> "pas de rectangle")
                .act("glisser l'intérieur du rectangle : 3 px de texture en largeur, 2 en hauteur", () -> on(a -> {
                    before = rect();
                    undoBefore = a.doc().undoSize();
                    du = before[2] + 3 <= a.doc().width() ? 3 : -3;
                    dv = before[3] + 2 <= a.doc().height() ? 2 : -2;
                    int[] at = a.uv().screenRect();
                    double z = zoom(), x = (at[0] + at[2]) / 2.0, y = (at[1] + at[3]) / 2.0;
                    // Arrivée un tiers de pixel de texture plus loin : l'accrochage doit ramener au pixel entier.
                    drag(a, x, y, x + (du + 0.3) * z, y + (dv - 0.3) * z);
                    moved = rect();
                }))
                .waitTicks(3)
                .expect("rectangle déplacé de 3 et 2 pixels entiers, taille gardée, une seule étape d'annulation",
                        () -> whole(moved) && moved[0] == before[0] + du && moved[1] == before[1] + dv
                                && moved[2] == before[2] + du && moved[3] == before[3] + dv
                                && doc().undoSize() == undoBefore + 1,
                        () -> "avant " + Arrays.toString(before) + ", après " + Arrays.toString(moved) + ", pile "
                                + doc().undoSize() + " (départ " + undoBefore + ")")
                .check("aucun bouton ne déborde (UV tiré)", AtelierScenario::overflow)
                .shot("v5-01-uv-rectangle-deplace-a-la-souris")
                .act("glisser le coin bas-droit : 2 px de texture en largeur, 1 en hauteur", () -> on(a -> {
                    dr = moved[2] + 2 <= a.doc().width() ? 2 : -1;
                    db = moved[3] + 1 <= a.doc().height() ? 1 : -1;
                    int[] at = a.uv().screenRect();
                    double z = zoom();
                    drag(a, at[2], at[3], at[2] + (dr + 0.2) * z, at[3] + (db + 0.2) * z);
                    sized = rect();
                }))
                .waitTicks(3)
                .expect("coin bas-droit déplacé au pixel près, coin haut-gauche immobile, une étape de plus",
                        () -> whole(sized) && sized[0] == moved[0] && sized[1] == moved[1]
                                && sized[2] == moved[2] + dr && sized[3] == moved[3] + db
                                && doc().undoSize() == undoBefore + 2,
                        () -> "avant " + Arrays.toString(moved) + ", après " + Arrays.toString(sized) + ", pile "
                                + doc().undoSize())
                .shot("v5-02-uv-rectangle-redimensionne-par-le-coin")
                .act("glisser le bord gauche loin hors de la texture, puis tout le rectangle loin en bas à droite",
                        () -> on(a -> {
                            int[] at = a.uv().screenRect();
                            drag(a, at[0], (at[1] + at[3]) / 2.0, at[0] - 4000, (at[1] + at[3]) / 2.0);
                            double[] r = rect();
                            if (r[0] != 0 || r[2] != sized[2] || r[1] != sized[1] || r[3] != sized[3]) {
                                throw new IllegalStateException("bord gauche pas arrêté à 0 : " + Arrays.toString(r));
                            }
                            at = a.uv().screenRect();
                            double x = (at[0] + at[2]) / 2.0, y = (at[1] + at[3]) / 2.0;
                            drag(a, x, y, x + 4000, y + 4000);
                        }))
                .waitTicks(2)
                .expect("le rectangle s'arrête aux bords de la texture sans changer de taille", () -> {
                            double[] r = rect();
                            return r[2] == doc().width() && r[3] == doc().height() && r[2] - r[0] == sized[2]
                                    && r[3] - r[1] == sized[3] - sized[1];
                        }, () -> "rectangle " + Arrays.toString(rect()) + ", texture " + doc().width() + " × "
                                + doc().height() + ", pile " + doc().undoSize())
                .act("gestes aux bords annulés (un coup chacun), puis une annulation : le redimensionnement", () -> on(a -> {
                    for (int i = 0; i < 2 && !same(rect(), sized); i++) {
                        a.undo();
                    }
                    if (!same(rect(), sized) || a.doc().undoSize() != undoBefore + 2) {
                        throw new IllegalStateException("gestes aux bords mal annulés : " + Arrays.toString(rect()));
                    }
                    a.undo();
                }))
                .expect("une annulation remet le rectangle d'avant le redimensionnement", () -> same(rect(), moved),
                        () -> "rectangle " + Arrays.toString(rect()) + ", attendu " + Arrays.toString(moved))
                .act("une annulation de plus : le déplacement", () -> on(a -> a.undo()))
                .expect("une annulation remet le rectangle de départ", () -> same(rect(), before)
                                && doc().undoSize() == undoBefore,
                        () -> "rectangle " + Arrays.toString(rect()) + ", attendu " + Arrays.toString(before));
    }

    // ---------------------------------------------------------------- 2. pinceau : seul le rectangle touché repart

    private static void brush(Scenario s) {
        s.act("onglet Peinture, une image passe, puis un coup de crayon d'un pixel", () -> on(a -> a.tab(1)))
                .waitTicks(4)
                .act("coup de crayon en (3, 3)", () -> on(a -> {
                    a.paint().tool = 0;
                    a.paint().size = 1;
                    a.paintPixel(3, 3);
                }))
                .waitTicks(4)
                .expect("un seul pixel renvoyé à la carte graphique, pas toute la texture",
                        () -> AtelierView.lastUpload() == 1, () -> "pixels envoyés : " + AtelierView.lastUpload()
                                + " sur " + doc().width() * doc().height())
                .expect("mémoire d'annulation sous la borne", () -> doc().undoBytes() <= 32L * 1024 * 1024,
                        () -> "octets : " + doc().undoBytes());
    }

    // ---------------------------------------------------------------- 3. retour au défaut : plus de brouillon

    private static void resetDraft(Scenario s) {
        s.until("brouillon local écrit (sauvegarde régulière)", 200, () -> AtelierClient.hasDraft(ID))
                .act("« Revenir au défaut »", () -> on(a -> a.resetDefault()))
                .waitTicks(80)
                .expect("le brouillon local a disparu et ne revient pas", () -> !AtelierClient.hasDraft(ID),
                        () -> "brouillon encore sur le disque")
                .act("Atelier fermé puis rouvert", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.open(ID);
                })
                .until("Atelier rouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .waitTicks(5)
                .expect("le modèle rouvert n'est pas annoncé comme modifié", () -> !doc().dirty
                        && !AtelierClient.hasDraft(ID), () -> "modifié : " + doc().dirty);
    }

    // ---------------------------------------------------------------- 4. événements d'un clip de coffre

    private static ModelDummyEntity chest() {
        for (var e : Scenarios.mc().level.entitiesForRendering()) {
            if (e instanceof ModelDummyEntity dummy && dummy.modelId().equals(CHEST)) {
                return dummy;
            }
        }
        return null;
    }

    private static void chestEvents(Scenario s) {
        s.act("aucun mannequin", () -> Scenarios.cmd("arcadia_dungeon model despawn")).waitTicks(10);
        open(s, CHEST);
        s.act("onglet Animer, état libre « " + STATE + " », une clé, trois événements au tick 5", () -> {
                    if (screen().tab() != 2) {
                        press("tab.anim");
                    }
                    on(a -> {
                        // Vide : état créé ; un brouillon resté d'un essai précédent le fait déjà exister.
                        String refused = a.anim().newState(STATE);
                        if (!refused.isEmpty() && !a.anim().states().contains(STATE)) {
                            throw new IllegalStateException("état libre refusé pour un coffre : " + refused);
                        }
                        a.anim().state(STATE);
                        String bone = a.doc().model().bones().get(0).name();
                        a.anim().selectBone(bone);
                        a.anim().playhead(0);
                        a.anim().key(bone, 1, 20);
                        a.anim().playhead(5);
                        if (!a.anim().addEvent("sound", AtelierV3Scenario.SOUND) || !a.anim().addEvent("fx", "sparks")
                                || !a.anim().addEvent("shake", "light")) {
                            throw new IllegalStateException("événement refusé sur un clip de coffre");
                        }
                        a.anim().playhead(12);
                    });
                })
                .waitTicks(3)
                .expect("trois événements posés sur le clip du coffre", () -> anim().clip().events.size() == 3,
                        () -> "événements : " + anim().clip().events)
                .check("aucun bouton ne déborde (événements d'un coffre)", AtelierScenario::overflow)
                .shot("v5-03-evenements-poses-sur-un-clip-de-coffre")
                .act("« Publier le clip »", () -> press("anim.publish"))
                .until("clip du coffre reçu du serveur", 300, () -> ClipLibrary.published(CHEST, STATE) != null)
                .waitTicks(10)
                .act("Atelier fermé, coffre mannequin posé devant le joueur", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.setXRot(10);
                    Scenarios.cmd("arcadia_dungeon model spawn " + CHEST);
                })
                .until("coffre mannequin vu par le client", 100, () -> chest() != null)
                .waitTicks(20)
                .act("le mannequin joue l'état", () -> {
                    firedBefore = ClipEvents.firedEvents();
                    Scenarios.cmd("arcadia_dungeon model play " + STATE);
                })
                .until("le coffre mannequin joue « " + STATE + " »", 100, () -> chest() != null
                        && chest().clipState().equals(STATE))
                .until("son, effet et secousse du clip joués par le coffre", 200, () -> ClipEvents.firedEvents()
                        >= firedBefore + 3)
                .waitTicks(4)
                .shot("v5-04-evenements-joues-par-le-coffre-mannequin")
                .act("mannequin retiré, clip du coffre retiré", () -> {
                    cleanup();
                    Scenarios.mc().gui.getChat().clearMessages(false);
                })
                .waitTicks(20);
    }
}
