package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierPoseLibrary;
import com.arcadia.dungeon.client.atelier.AtelierPreview;
import com.arcadia.dungeon.client.model.ModelClient;
import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.model.ModelDefinition;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.anim;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;
import static com.arcadia.dungeon.selftest.AtelierScenario.tr;

/**
 * Correctifs de l'audit E4, lot animation : état libre nommé « attack… » joué sur l'entité sans exception (B1),
 * états libres retirés du cycle de l'aperçu (m1), clés supprimées sur la seule couche éditée (I4), copier-coller de
 * clés avec leurs poignées (m6), retour au code confirmé (I5), noms de pose réservés (m17), os de coffre exigés à la
 * publication (B3), brouillon d'un clip gardé jusqu'à la réponse du serveur et réponse lue par le bon écran après
 * une réouverture de l'Atelier (I1, I2).
 */
final class AtelierE4AnimScenario {

    private static final String FREE = "attack_spin";
    private static String bone;

    private AtelierE4AnimScenario() {}

    static void add(Scenario s) {
        s.act("E4 : Atelier sur " + ID + ", onglet Animer", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("E4 : Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("E4 : onglet Animer", () -> on(a -> a.tab(2)))
                .waitTicks(5)
                .check("E4 B1 : seuls « attack » + chiffres sont des gestes codés", () -> {
                    boolean ok = AtelierPreview.attackMove("attack2") == 2 && AtelierPreview.attackMove("attack16") == 16
                            && AtelierPreview.attackMove("attack") == 0 && AtelierPreview.attackMove(FREE) == 0
                            && AtelierPreview.attackMove("attackx") == 0 && AtelierPreview.attackMove("attack17") == 0
                            && AtelierPreview.attackMove("attack99999999999") == 0;
                    return ok ? null : "attackMove ne trie pas les noms";
                })
                .act("E4 B1 : état libre « " + FREE + " » créé, montré sur l'entité, joué puis avancé", () -> {
                    String problem = anim().newState(FREE);
                    if (!problem.isEmpty()) {
                        throw new IllegalStateException("état refusé : " + problem);
                    }
                    // Avant le correctif : NumberFormatException dans state(), play() et tick().
                    anim().entity(true);
                    AtelierPreview preview = screen().preview();
                    preview.play(preview.indexOf(FREE));
                    for (int i = 0; i < 60; i++) {
                        preview.tick();
                    }
                })
                .waitTicks(10)
                .expect("E4 B1 : l'état libre est choisi et joué par l'aperçu, affiché sous son nom", () -> {
                    AtelierPreview preview = screen().preview();
                    return anim().state().equals(FREE) && preview.anims.get(preview.anim).equals(FREE)
                            && preview.label().getString().equals(FREE);
                }, () -> "état " + anim().state() + ", aperçu " + screen().preview().label().getString())
                .act("E4 m1 : état libre de passage créé, montré, puis supprimé", () -> {
                    if (!anim().newState("e4_passage").isEmpty()) {
                        throw new IllegalStateException("état de passage refusé");
                    }
                    anim().entity(true);
                    if (!screen().preview().anims.contains("e4_passage")) {
                        throw new IllegalStateException("l'aperçu n'a pas reçu l'état libre");
                    }
                    String problem = anim().deleteState();
                    if (!problem.isEmpty()) {
                        throw new IllegalStateException("suppression refusée : " + problem);
                    }
                })
                .expect("E4 m1 : l'état supprimé a quitté le cycle de l'aperçu", () -> !screen().preview().anims
                        .contains("e4_passage"), () -> "aperçu : " + screen().preview().anims)
                .act("E4 I4 : une clé sur la base et une sur une couche additive au même tick, la seconde supprimée",
                        () -> {
                            anim().state(FREE);
                            bone = doc().model().bones().get(0).name();
                            anim().selectBone(bone);
                            anim().playhead(5);
                            anim().key(bone, 0, 10);
                            if (!anim().addLayer()) {
                                throw new IllegalStateException("couche refusée");
                            }
                            anim().key(bone, 0, 4);
                            anim().selectKey(5, false);
                            anim().deleteKeys();
                        })
                .expect("E4 I4 : la clé de la base est restée, celle de la couche est partie", () -> {
                    var layers = anim().clip().layers;
                    AnimCurve base = layers.get(0).curve(bone, 0, false);
                    AnimCurve top = layers.size() < 2 ? null : layers.get(1).curve(bone, 0, false);
                    return base != null && base.at(5) != null && (top == null || top.at(5) == null);
                }, () -> "couches : " + anim().clip().layers.size())
                .act("E4 m6 : clé à poignées libres copiée puis collée plus loin", () -> {
                    anim().removeLayer();
                    AnimCurve.Key k = anim().clip().layers.get(0).curve(bone, 0, false).at(5);
                    k.interp = AnimCurve.BEZIER;
                    k.handle = AnimCurve.FREE;
                    k.lt = -2;
                    k.lv = -3;
                    k.rt = 2;
                    k.rv = 3;
                    anim().selectKey(5, false);
                    if (anim().copyKeys() < 1) {
                        throw new IllegalStateException("rien de copié");
                    }
                    anim().playhead(20);
                    anim().pasteKeys();
                })
                .expect("E4 m6 : la clé collée garde ses poignées", () -> {
                    AnimCurve.Key k = anim().clip().layers.get(0).curve(bone, 0, false).at(20);
                    return k != null && k.handle == AnimCurve.FREE && k.rv == 3 && k.lv == -3 && k.rt == 2;
                }, () -> "clé collée absente ou poignées perdues")
                .check("E4 I5 : « revenir au code » demande une confirmation tant qu'il y a un brouillon", () -> {
                    String problem = anim().backToCode(false);
                    return problem.equals("anim.to_code_confirm") && anim().edited(FREE) ? null
                            : "retour au code sans confirmation : « " + problem + " »";
                })
                .check("E4 m17 : noms de pose réservés par Windows refusés", () -> AtelierPoseLibrary.validPose("garde")
                        && !AtelierPoseLibrary.validPose("nul") && !AtelierPoseLibrary.validPose("con")
                        && !AtelierPoseLibrary.validPose("com1") && !AtelierPoseLibrary.validPose("Garde")
                        ? null : "validPose laisse passer un nom réservé")
                .check("E4 B3 : os de coffre exigés à la publication", AtelierE4AnimScenario::chest);
        s.act("E4 I1, I2 : clip de « " + FREE + " » publié, brouillon gardé, Atelier rouvert avant la réponse", () -> {
                    anim().publish();
                    if (!ModelClient.clipAwaited()) {
                        throw new IllegalStateException("publication refusée : " + screen().status());
                    }
                    // Avant le correctif : le brouillon et son fichier de travail partaient dès l'envoi.
                    if (!anim().edited(FREE)) {
                        throw new IllegalStateException("brouillon retiré avant la réponse du serveur");
                    }
                    AtelierClient.open(ID);
                })
                .until("E4 I2 : Atelier rouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .until("E4 I2 : réponse du serveur arrivée, clip publié", 400, () -> !ModelClient.clipAwaited()
                        && !ModelClient.sending() && ClipLibrary.published(ID, FREE) != null)
                .waitTicks(5)
                .expect("E4 I2 : la réponse est lue comme celle d'un clip par le nouvel écran",
                        () -> screen().status().equals(tr("anim.published")), () -> "barre d'état : " + screen().status())
                .act("E4 : nettoyage, état libre supprimé et clip retiré du serveur", () -> {
                    on(a -> a.tab(2));
                    anim().state(FREE);
                    String problem = anim().deleteState(true);
                    if (!problem.isEmpty()) {
                        throw new IllegalStateException("suppression refusée : " + problem + ", états "
                                + anim().states() + ", publiés " + ClipLibrary.states(ID));
                    }
                })
                .until("E4 : clip retiré du serveur", 400, () -> ClipLibrary.published(ID, FREE) == null
                        && !ModelClient.clipAwaited())
                .expect("E4 : l'état libre a quitté la liste", () -> !anim().states().contains(FREE),
                        () -> "états : " + anim().states());
    }

    /** Modèle de coffre par défaut accepté ; sans {@code coin}, ou avec {@code coin} sous un autre os, refusé. */
    private static String chest() {
        String id = "chest_legendary";
        ModelDefinition model = AtelierClient.defaults(id).model();
        if (!AtelierPreview.chestProblems(id, model).isEmpty()) {
            return "modèle par défaut refusé : " + AtelierPreview.chestProblems(id, model);
        }
        List<ModelDefinition.Bone> without = new ArrayList<>(), moved = new ArrayList<>();
        for (ModelDefinition.Bone b : model.bones()) {
            if (!b.name().equals("coin")) {
                without.add(b);
            }
            moved.add(b.name().equals("coin") ? new ModelDefinition.Bone(b.name(), "body", b.pivot(), b.rotation(),
                    b.glow(), b.visible(), b.cubes()) : b);
        }
        List<String> gone = AtelierPreview.chestProblems(id, new ModelDefinition(model.textureWidth(),
                model.textureHeight(), without));
        List<String> under = AtelierPreview.chestProblems(id, new ModelDefinition(model.textureWidth(),
                model.textureHeight(), moved));
        if (!gone.equals(List.of("coin")) || !under.equals(List.of("coin"))) {
            return "coin absent : " + gone + ", coin déplacé : " + under;
        }
        return AtelierPreview.chestProblems(ID, model).isEmpty() ? null : "un modèle d'ennemi est jugé comme un coffre";
    }
}
