package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierScale;
import com.arcadia.dungeon.client.chest.ChestModel;
import com.arcadia.dungeon.client.hub.AdminPage;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.sanctuary.NpcLooks;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.arcadia.dungeon.selftest.AtelierScenario.GUARD_ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.anim;
import static com.arcadia.dungeon.selftest.AtelierScenario.click;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.overflow;
import static com.arcadia.dungeon.selftest.AtelierScenario.press;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;
import static com.arcadia.dungeon.selftest.AtelierScenario.window;

import static com.arcadia.dungeon.selftest.AtelierV3ScenarioEdit.*;

/**
 * Passe 3 de l'Atelier, jouée dans le scénario {@code atelier} : personnage du lieu central habillé par le champ du
 * configurateur (échelle et boîte comprises), coffre animé par un clip, état libre créé, renommé, publié puis joué
 * par un mannequin, couche additive, événements de clip, UV par face avec aller-retour {@code .bbmodel}, gestes de
 * l'éditeur (dupliquer, trait d'insertion de l'arbre, repère global ou local, survol d'une poignée, info-bulle) et
 * échelle par défaut en 1280 × 720, 1920 × 1080 et 2560 × 1440.
 */
final class AtelierV3Scenario {

    static final String ROLE = NpcRole.MERCHANT.id();
    static final String CHEST = "chest_boss";
    static final String SOUND = "arcadia_dungeon:sword_swing";
    static UUID npcId;
    static int firedBefore;
    static int cubesBefore;
    static int spaceBefore;
    static int undoBefore;

    private AtelierV3Scenario() {}

    static void add(Scenario s) {
        character(s);
        chest(s);
        faces(s);
        gestures(s);
        clips(s);
        sizes(s);
    }

    /** Ce que la passe 3 a posé dans le monde et sur le serveur : retiré avant la suppression des modèles créés. */
    static void cleanup() {
        Scenarios.server(server -> {
            NpcLooks.restore(ROLE, "selftest");
            ModelSetup.service().anims().resetAll(server, "selftest", CHEST);
            for (var level : server.getAllLevels()) {
                if (npcId != null && level.getEntity(npcId) != null) {
                    level.getEntity(npcId).discard();
                }
            }
            return null;
        });
        Scenarios.cmd("arcadia_dungeon model despawn");
        AtelierClient.dropDraft(CHEST);
        try {
            Files.deleteIfExists(AtelierClient.dir("import").resolve("v3_faces.bbmodel"));
        } catch (java.io.IOException ignored) {
            // Fichier d'essai resté : sans effet.
        }
    }

    static SanctuaryNpc npc() {
        for (var e : Scenarios.mc().level.entitiesForRendering()) {
            if (e instanceof SanctuaryNpc n && e.getUUID().equals(npcId)) {
                return n;
            }
        }
        return null;
    }

    static AdminPage page() {
        return Scenarios.mc().screen instanceof HubScreen hub ? hub.admin() : null;
    }

    static List<EditBox> boxes(int width) {
        List<EditBox> out = new ArrayList<>();
        for (var child : Scenarios.mc().screen.children()) {
            if (child instanceof EditBox box && box.getWidth() == width && box.visible) {
                out.add(box);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- 1. personnage habillé par le configurateur

    static void character(Scenario s) {
        s.act("un marchand posé devant le joueur, sans réglage", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.setXRot(0);
                    Scenarios.server(server -> {
                        NpcLooks.restore(ROLE, "selftest");
                        var player = server.getPlayerList().getPlayers().get(0);
                        var level = player.serverLevel();
                        SanctuaryNpc npc = ModEntities.npc(NpcRole.MERCHANT).create(level);
                        Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(4));
                        npc.moveTo(at.x, player.getY(), at.z, player.getYRot() + 180, 0);
                        npc.setYBodyRot(npc.getYRot());
                        npc.setYHeadRot(npc.getYRot());
                        npc.setNoAi(true);
                        level.addFreshEntity(npc);
                        npcId = npc.getUUID();
                        return null;
                    });
                })
                .until("marchand vu par le client, modèle d'origine", 100, () -> npc() != null
                        && npc().modelId().isEmpty())
                .act("commande /arcadia_dungeon admin", () ->
                        Scenarios.mc().player.connection.sendCommand("arcadia_dungeon admin"))
                .until("onglet Administration ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN && ClientState.INSTANCE.admin() != null)
                .act("section Personnages", () -> page().section(AdminPage.NPCS))
                .until("personnages reçus", 100, () -> ClientState.INSTANCE.content() != null
                        && ClientState.INSTANCE.content().npcs().size() == NpcRole.values().length)
                .act("marchand choisi", () -> page().npcsView().select(ROLE))
                .waitTicks(10)
                .act("champ Modèle rempli, puis échelle et boîte de collision", () -> {
                    List<EditBox> model = boxes(120 - 6);
                    List<EditBox> body = boxes(48 - 6);
                    if (model.size() != 1 || body.size() != 3) {
                        throw new IllegalStateException("champs : " + model.size() + " modèle, " + body.size()
                                + " corps");
                    }
                    model.get(0).setValue(GUARD_ID);
                    body.get(0).setValue("1.3");
                    body.get(1).setValue("0.9");
                    body.get(2).setValue("2.2");
                })
                .waitTicks(8)
                .expect("le brouillon porte le modèle saisi", () -> GUARD_ID.equals(page().npcsView().draft()
                        .get("model")), () -> "modèle : " + page().npcsView().draft().get("model"))
                .shot("v3-01-configurateur-personnages")
                .act("enregistré", () -> page().npcsView().save())
                .until("allure appliquée par le serveur", 100, () -> Scenarios.server(server ->
                        NpcLooks.get(NpcRole.MERCHANT).model().equals(GUARD_ID)))
                .waitTicks(10)
                .act("hub fermé", () -> Scenarios.mc().setScreen(null))
                .until("le marchand porte le modèle créé", 100, () -> npc() != null
                        && npc().modelId().equals(GUARD_ID))
                .waitTicks(30)
                .expect("échelle et boîte synchronisées chez le client", () -> Math.abs(npc().getScale() - 1.3f) < 1e-3
                                && Math.abs(npc().getBbWidth() - 0.9f * 1.3f) < 1e-2
                                && Math.abs(npc().getBbHeight() - 2.2f * 1.3f) < 1e-2,
                        () -> "échelle " + npc().getScale() + ", boîte " + npc().getBbWidth() + " × "
                                + npc().getBbHeight())
                .shot("v3-02-personnage-modele-perso")
                .act("suppression du modèle demandée alors que le marchand le porte", () ->
                        Scenarios.cmd("arcadia_dungeon model reset " + GUARD_ID))
                .waitTicks(20)
                .expect("suppression refusée", () -> com.arcadia.dungeon.client.model.ModelLibrary.overridden(GUARD_ID),
                        () -> "modèle supprimé")
                .act("marchand rendu à son allure d'origine", () -> {
                    Scenarios.server(server -> NpcLooks.restore(ROLE, "selftest"));
                    Scenarios.mc().gui.getChat().clearMessages(false);
                })
                .until("repli sur le modèle d'origine", 100, () -> npc() != null && npc().modelId().isEmpty()
                        && Math.abs(npc().getScale() - 1f) < 1e-3)
                .waitTicks(10)
                .shot("v3-03-personnage-repli")
                .act("marchand retiré", () -> Scenarios.server(server -> {
                    for (var level : server.getAllLevels()) {
                        if (level.getEntity(npcId) != null) {
                            level.getEntity(npcId).discard();
                        }
                    }
                    return null;
                }));
    }

    // ---------------------------------------------------------------- 2. coffre animé par un clip

    static void chest(Scenario s) {
        s.act("clip « idle » publié pour le coffre de boss (couvercle entrouvert)", () -> Scenarios.server(server -> {
                    AnimClip clip = new AnimClip();
                    clip.model = CHEST;
                    clip.length = 40;
                    clip.end = AnimClip.LOOP;
                    clip.base().curve("lid", 0, true).set(0, -50);
                    clip.base().curve("lid", 0, true).set(20, -20);
                    clip.base().curve("lid", 0, true).set(40, -50);
                    String problem = ModelSetup.service().anims().publish(server, "selftest", CHEST, "idle",
                            AnimJson.write(clip).getBytes(StandardCharsets.UTF_8));
                    if (!problem.isEmpty()) {
                        throw new IllegalStateException("clip du coffre refusé : " + problem);
                    }
                    return null;
                }))
                .until("clip du coffre reçu du serveur", 300, () -> ClipLibrary.published(CHEST, "idle") != null)
                .act("Atelier ouvert sur le coffre, aperçu animé au repos", () -> {
                    AtelierClient.dropDraft(CHEST);
                    AtelierClient.open(CHEST);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(CHEST))
                .waitTicks(5)
                .act("aperçu : état « idle »", () -> on(a -> a.playPreview(true, a.preview().indexOf("idle"))))
                .waitTicks(12)
                .expect("le rendu du coffre joue le clip en données", () -> screen().preview().active()
                        && ChestModel.lastClip() != null, () -> "clip joué : " + ChestModel.lastClip())
                .shot("v3-04-coffre-anime-par-clip")
                .act("fin de l'aperçu, clip retiré : retour à l'animation codée", () -> {
                    on(a -> a.playPreview(false, 0));
                    Scenarios.server(server -> ModelSetup.service().anims().resetAll(server, "selftest", CHEST));
                })
                .until("clip retiré chez le client", 300, () -> ClipLibrary.published(CHEST, "idle") == null)
                .act("aperçu de nouveau", () -> on(a -> a.playPreview(true, a.preview().indexOf("idle"))))
                .waitTicks(12)
                .expect("repli sur l'animation codée", () -> ChestModel.lastClip() == null,
                        () -> "clip encore joué : " + ChestModel.lastClip())
                .act("fin de l'aperçu", () -> on(a -> a.playPreview(false, 0)));
    }

    // ---------------------------------------------------------------- 6. échelle par défaut selon la fenêtre

    static void size(Scenario s, int w, int h, int scale, String shot) {
        s.act("fenêtre en " + w + " × " + h, () -> window(w, h))
                .waitTicks(14)
                .expect("échelle par défaut " + scale + " en " + w + " × " + h, () -> AtelierScale.auto(w, h) == scale,
                        () -> "échelle : " + AtelierScale.auto(w, h))
                .check("interface à l'échelle de la fenêtre obtenue", () -> {
                    var win = Scenarios.mc().getWindow();
                    int expected = win.getWidth() / AtelierScale.auto(win.getWidth(), win.getHeight());
                    return Math.abs(screen().width - expected) <= 1 ? null : "largeur d'interface " + screen().width
                            + " pour une fenêtre de " + win.getWidth() + " × " + win.getHeight();
                })
                .check("aucun bouton ne déborde (" + w + " × " + h + ")", AtelierScenario::overflow)
                .shot(shot);
    }

    static void sizes(Scenario s) {
        s.act("échelle automatique (réglage par défaut), onglet Modèle, os de la tête choisi", () -> on(a -> {
            if (!a.run("scale.auto")) {
                throw new IllegalStateException("action « scale.auto » inconnue");
            }
            a.tab(0);
            click(a, need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head"));
        })).waitTicks(3);
        size(s, 1280, 720, 2, "v3-17-1280x720");
        size(s, 1920, 1080, 2, "v3-18-1920x1080");
        size(s, 2560, 1440, 3, "v3-19-2560x1440");
        s.act("onglet Animer en 2560 × 1440", () -> press("tab.anim"))
                .waitTicks(6)
                .check("aucun bouton ne déborde (Animer, grande fenêtre)", AtelierScenario::overflow)
                .shot("v3-20-animer-2560x1440")
                .act("fenêtre rendue à sa taille, Atelier fermé", () -> {
                    window(AtelierScenario.windowSize[0], AtelierScenario.windowSize[1]);
                    Scenarios.mc().setScreen(null);
                })
                .waitTicks(12);
    }
}
