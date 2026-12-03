package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.entity.enemy.EnemyModel;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierPaint;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.model.ModelDefinition;
import org.lwjgl.glfw.GLFW;


import static com.arcadia.dungeon.selftest.AtelierScenario.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioAnim.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioEdit.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioFiles.*;

/** Étapes du scénario {@code atelier} : modèles créés de zéro par l'assistant (lot U2). */
final class AtelierScenarioCreate {

    // ---------------------------------------------------------------- modèles créés de zéro (lot U2)

    static final String EMPTY_ID = "sf_vide";

    static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";

    static com.arcadia.dungeon.client.atelier.AtelierNewScreen wizard() {
        return Scenarios.mc().screen instanceof com.arcadia.dungeon.client.atelier.AtelierNewScreen w ? w : null;
    }

    /** Clic au centre d'un contrôle de l'assistant « Nouveau modèle ». */
    static void wizardClick(String what) {
        var w = wizard();
        if (w == null) {
            throw new IllegalStateException("l'assistant n'est pas ouvert");
        }
        int[] r = w.rect(what);
        w.mouseClicked(r[0] + r[2] / 2.0, r[1] + r[3] / 2.0, 0);
    }

    static void wizardType(String text) {
        for (char c : text.toCharArray()) {
            wizard().charTyped(c, 0);
        }
    }

    /** Vrai si le rendu de cet ennemi dessine bien le modèle qu'il porte, animations codées jouées. */
    static String dressedProblem(String model) {
        var enemy = wearing(model);
        if (enemy == null) {
            return "aucun ennemi ne porte " + model;
        }
        if (Scenarios.mc().getEntityRenderDispatcher().getRenderer(enemy)
                instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> r
                && r.getModel() instanceof EnemyModel<?> m) {
            ModelDefinition def = ModelLibrary.definition(model);
            for (ModelDefinition.Bone bone : def.bones()) {
                if (!java.util.Arrays.asList(m.boneNames()).contains(bone.name())) {
                    return "le rendu ne dessine pas " + model + " (os " + bone.name() + " absent)";
                }
            }
            return m.frozen() ? "animations codées figées, os manquants : "
                    + ModelLibrary.missingBones("sanctum_soldier", def) : null;
        }
        return "rendu inattendu";
    }

    static void dropCreated() {
        Scenarios.server(server -> {
            com.arcadia.dungeon.ArcadiaDungeon.content().restore(server,
                    com.arcadia.dungeon.core.admin.ContentOverrides.Kind.ENEMY, SOLDIER, "selftest");
            return null;
        });
        Scenarios.cmd("arcadia_dungeon model despawn");
        Scenarios.cmd("kill @e[type=arcadia_dungeon:sanctum_soldier]");
        Scenarios.cmd("arcadia_dungeon model reset " + EMPTY_ID);
        Scenarios.cmd("arcadia_dungeon model reset " + GUARD_ID);
        AtelierClient.dropDraft(EMPTY_ID);
        AtelierClient.dropDraft(GUARD_ID);
    }

    static void creating(Scenario s) {
        s.act("restes d'un essai précédent retirés, liste des modèles par la commande", () -> {
            Scenarios.mc().setScreen(null);
            dropCreated();
            Scenarios.cmd("kill @e[type=arcadia_dungeon:" + ID + "]");
        })
                .waitTicks(30)
                .act("commande /arcadia_dungeon atelier", () -> Scenarios.cmd("arcadia_dungeon atelier"))
                .until("liste des modèles ouverte", 100, () -> list() != null)
                .waitTicks(10)
                .act("clic sur « Nouveau modèle »", () -> {
                    int[] r = list().newRect();
                    list().mouseClicked(r[0] + r[2] / 2.0, r[1] + r[3] / 2.0, 0);
                })
                .until("assistant ouvert", 40, () -> wizard() != null)
                .waitTicks(5).shot("v2-nouveau-01-assistant")
                .act("identifiant d'un modèle du mod saisi au clavier", () -> wizardType("Peaks Squire"))
                .expect("identifiant refusé : il existe déjà", () -> wizard().id().equals("peaks_squire")
                        && wizard().problem().equals("id_taken"), () -> wizard().id() + " : " + wizard().problem())
                .waitTicks(3).shot("v2-nouveau-02-identifiant-pris")
                .act("effacé, nouvel identifiant, point de départ « Vide »", () -> {
                    for (int i = 0; i < 12; i++) {
                        wizard().keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0);
                    }
                    wizardType(EMPTY_ID);
                    wizardClick("start.empty");
                })
                .expect("prêt à créer", () -> wizard().problem().isEmpty() && wizard().startId().equals("empty"),
                        () -> wizard().problem())
                .waitTicks(3).shot("v2-nouveau-03-depuis-vide")
                .act("clic sur « Créer »", () -> wizardClick("create"))
                .until("éditeur ouvert sur le modèle neuf", 60, () -> doc() != null && doc().id.equals(EMPTY_ID))
                .expect("un seul os root, aucun cube", () -> doc().model().boneNames().equals(java.util.List.of("root"))
                        && doc().model().cubeCount() == 0, () -> doc().model().boneNames().toString())
                .waitTicks(8).shot("v2-nouveau-04-vide-ouvert")
                .act("os root choisi, deux cubes ajoutés, le second monté et élargi", () -> {
                    on(a -> click(a, need(a.rowAt(new AtelierDoc.Sel("root", -1)), "ligne root")));
                    press("add_cube");
                    on(a -> click(a, need(a.rowAt(new AtelierDoc.Sel("root", -1)), "ligne root")));
                    press("add_cube");
                    on(a -> {
                        a.nudge(1, 0, 6, 0);
                        a.nudge(0, 2, 4, 2);
                    });
                })
                .expect("deux cubes", () -> doc().model().cubeCount() == 2, () -> "cubes : " + doc().model().cubeCount())
                .waitTicks(5).shot("v2-nouveau-05-cubes-ajoutes")
                .act("onglet Peinture : pot de peinture sur la première face touchée", () -> on(a -> {
                    a.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
                    a.paint().color(0xFFD9452E);
                    a.paint().tool = AtelierPaint.FILL;
                    int[] v = a.viewRect();
                    boolean hit = false;
                    for (int y = v[1] + 8; y < v[1] + v[3] - 8 && !hit; y += 4) {
                        hit = a.paintAt(v[0] + v[2] / 2, y);
                    }
                    if (!hit) {
                        throw new IllegalStateException("aucune face sous le rayon");
                    }
                }))
                .expect("texture peinte", () -> doc().textureVersion > 0, () -> "texture intacte")
                .waitTicks(5).shot("v2-nouveau-06-peint")
                .act("clic sur « Publier »", () -> press("publish"))
                .until("modèle personnalisé reçu du serveur", 300, () -> ModelLibrary.overridden(EMPTY_ID))
                .waitTicks(10)
                .expect("listé parmi les modèles personnalisés", () -> ModelLibrary.customIds().contains(EMPTY_ID),
                        () -> ModelLibrary.customIds().toString())
                .shot("v2-nouveau-07-publie")
                .act("menu Fichier, « Nouveau modèle »", () -> press("new_model"))
                .until("assistant ouvert depuis l'éditeur", 40, () -> wizard() != null)
                .act("identifiant, nom affiché, gabarit humanoïde (déjà choisi)", () -> {
                    wizardType(GUARD_ID);
                    wizardClick("name");
                    wizardType("Garde d'essai");
                    wizardClick("start.humanoid");
                })
                .expect("prêt à créer", () -> wizard().problem().isEmpty(), () -> wizard().problem())
                .waitTicks(3).shot("v2-nouveau-08-gabarit-humanoide")
                .act("touche Entrée", () -> wizard().keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0))
                .until("éditeur ouvert sur le gabarit", 60, () -> doc() != null && doc().id.equals(GUARD_ID))
                .expect("os du gabarit, une couleur par cube", () -> doc().model().bone("arm_r") != null
                                && doc().model().cubeCount() == 9 && doc().displayName.equals("Garde d'essai")
                                && java.util.Arrays.stream(doc().pixels()).anyMatch(p -> p >>> 24 == 0xFF),
                        () -> doc().model().boneNames() + " " + doc().displayName)
                .waitTicks(8).shot("v2-nouveau-09-humanoide-ouvert")
                .act("clic sur « Publier »", () -> press("publish"))
                .until("gabarit publié", 300, () -> ModelLibrary.overridden(GUARD_ID))
                .waitTicks(10)
                .expect("nom affiché gardé par le serveur", () -> ModelLibrary.label(GUARD_ID).equals("Garde d'essai"),
                        () -> ModelLibrary.label(GUARD_ID))
                .act("onglet « Animer »", () -> press("tab.anim"))
                .waitTicks(4)
                .act("os arm_r choisi dans l'arbre", () ->
                        on(a -> click(a, need(a.rowAt(new AtelierDoc.Sel("arm_r", -1)), "ligne arm_r"))))
                .waitTicks(4)
                .expect("os choisi, état en cours", () -> anim().bone().equals("arm_r"),
                        () -> "os « " + anim().bone() + " », état « " + anim().state() + " »")
                .act("clé au tick 6, bras tourné", () -> {
                    on(a -> click(a, need(a.anim().rulerPoint(6), "règle")));
                    press("anim.key");
                    on(a -> {
                        float[] p = a.anim().axisPoint(a.camera(), 0, a.handleLength());
                        drag(a, p[0], p[1], p[0] + 60, p[1]);
                    });
                })
                .waitTicks(4)
                .expect("clés posées", () -> anim().clip().keyCount() > 0, () -> "aucune clé")
                .shot("v2-nouveau-10-etat-anime")
                .act("« Publier le clip »", () -> press("anim.publish"))
                .until("clip du modèle personnalisé reçu du serveur", 300,
                        () -> !ClipLibrary.states(GUARD_ID).isEmpty())
                .waitTicks(5)
                .act("soldat habillé du modèle par le configurateur, puis un soldat posé devant le joueur", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.server(server -> {
                        server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                        com.google.gson.JsonObject json = com.arcadia.dungeon.core.enemy.EnemyWriter.json(
                                com.arcadia.dungeon.ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow());
                        json.addProperty("model", GUARD_ID);
                        var result = com.arcadia.dungeon.ArcadiaDungeon.content().saveEnemy(server, SOLDIER,
                                json.toString(), "selftest");
                        if (!result.message().isEmpty()) {
                            throw new IllegalStateException("attribution refusée : " + result.message());
                        }
                        var player = server.getPlayerList().getPlayers().get(0);
                        var level = player.serverLevel();
                        var mob = (com.arcadia.dungeon.entity.enemy.EnemyEntity) com.arcadia.dungeon.entity.enemy
                                .ModEnemies.SOLDIER.get().create(level);
                        var at = player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0,
                                player.getYRot()).scale(4));
                        mob.moveTo(at.x, player.getY(), at.z, player.getYRot() + 180, 0);
                        com.arcadia.dungeon.combat.MobSpawner.finalizeSpawn(mob, level,
                                net.minecraft.core.BlockPos.containing(at));
                        mob.setYBodyRot(mob.getYRot());
                        mob.setYHeadRot(mob.getYRot());
                        mob.setNoAi(true);
                        mob.setPersistenceRequired();
                        level.addFreshEntity(mob);
                        return null;
                    });
                })
                .until("le soldat porte le modèle créé", 100, () -> wearing(GUARD_ID) != null)
                .waitTicks(30)
                .expect("rendu par le modèle créé, animations codées jouées", () -> dressedProblem(GUARD_ID) == null,
                        () -> dressedProblem(GUARD_ID))
                .shot("v2-nouveau-11-ennemi-vivant")
                .act("suppression demandée alors qu'un ennemi le porte", () ->
                        Scenarios.cmd("arcadia_dungeon model reset " + GUARD_ID))
                .waitTicks(20)
                .expect("suppression refusée", () -> ModelLibrary.overridden(GUARD_ID), () -> "modèle supprimé")
                .act("soldat retiré", () -> {
                    Scenarios.server(server -> {
                        for (var level : server.getAllLevels()) {
                            for (var e : level.getAllEntities()) {
                                if (e instanceof com.arcadia.dungeon.entity.enemy.EnemyEntity) {
                                    e.discard();
                                }
                            }
                        }
                        return null;
                    });
                    Scenarios.mc().gui.getChat().clearMessages(false);
                })
                .waitTicks(20)
                .act("regard à l'horizontale, aucun écran ouvert (le cadrage ne dépend plus des étapes d'avant)", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.setXRot(0);
                    Scenarios.mc().player.xRotO = 0;
                })
                .waitTicks(5)
                .act("mannequin du premier modèle : /arcadia_dungeon model spawn", () ->
                        Scenarios.cmd("arcadia_dungeon model spawn " + EMPTY_ID))
                .until("mannequin habillé du modèle parti de zéro", 100, () -> wearing(EMPTY_ID) != null)
                .until("modèle du mannequin cuit côté client", 100, () -> {
                    String problem = dressedProblem(EMPTY_ID);
                    return problem == null || problem.startsWith("animations");
                })
                .waitTicks(30)
                .expect("mannequin inoffensif", () -> wearing(EMPTY_ID).isNoAi(), () -> "mannequin avec IA")
                .expect("mannequin devant le joueur, dans le champ", () -> {
                            var d = wearing(EMPTY_ID);
                            var pl = Scenarios.mc().player;
                            var to = d.position().subtract(pl.position());
                            return to.length() < 4.5 && to.normalize().dot(pl.getLookAngle()) > 0.8
                                    && !d.isInvisible();
                        }, () -> "mannequin " + wearing(EMPTY_ID).position() + ", joueur "
                                + Scenarios.mc().player.position() + " lacet " + Scenarios.mc().player.getYRot()
                                + " tangage " + Scenarios.mc().player.getXRot())
                .shot("v2-nouveau-12-mannequin")
                .act("liste des modèles : les personnalisés d'abord", () -> Scenarios.cmd("arcadia_dungeon atelier"))
                .until("liste ouverte", 100, () -> list() != null)
                .waitTicks(15)
                .expect("modèles personnalisés en tête de liste", () -> list().shown().indexOf(GUARD_ID) == 0
                        && list().shown().indexOf(EMPTY_ID) == 1, () -> list().shown().subList(0, 3).toString())
                .act("le premier est choisi", () -> {
                    int[] c = need(list().cardAt(GUARD_ID), "carte du modèle créé");
                    list().mouseClicked(c[0], c[1], 0);
                })
                .waitTicks(5).shot("v2-nouveau-13-accueil-personnalises")
                .act("fermeture", () -> Scenarios.mc().setScreen(null));
    }
}
