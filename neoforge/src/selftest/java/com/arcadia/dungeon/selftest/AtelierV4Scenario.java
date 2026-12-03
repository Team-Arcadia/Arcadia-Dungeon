package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierInGame;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.hub.AdminPage;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.ModelDummyEntity;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.TurretEntity;
import com.arcadia.dungeon.model.CustomModels;
import com.arcadia.dungeon.sanctuary.NpcLooks;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import static com.arcadia.dungeon.selftest.AtelierScenario.GUARD_ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.click;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.press;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;
import static com.arcadia.dungeon.selftest.AtelierScenario.tr;
import static com.arcadia.dungeon.selftest.AtelierScenario.wearing;

/**
 * Passe 4 de l'Atelier, jouée dans le scénario {@code atelier} : menu « En jeu » (mannequin d'un personnage, du
 * familier, de la tourelle, d'un coffre, d'un piège, d'un modèle personnalisé en personnage puis en ennemi), état
 * joué par la cible regardée puis arrêté, refus structuré montré dans la barre d'état, raccourci du configurateur
 * vers l'historique des allures, suppression refusée qui propose de détacher, détachement confirmé, demande
 * d'historique ignorée par le serveur qui n'attend plus sans fin.
 */
final class AtelierV4Scenario {

    private static final String P = "arcadia_dungeon.";
    private static final String ROLE = NpcRole.MERCHANT.id();
    private static final String CHEST = "chest_boss";
    private static final String TRAP = "trap_pendulum";
    private static Vec3 base;
    private static long mark;

    private AtelierV4Scenario() {}

    static void add(Scenario s) {
        dummies(s);
        states(s);
        refusal(s);
        looks(s);
        detach(s);
        ignored(s);
    }

    // ---------------------------------------------------------------- aides

    /** Joueur posé à côté du point de départ, regard vers le sud ({@code pitch} : tangage). */
    private static void place(double dx, double dz, float pitch) {
        var id = Scenarios.mc().player.getUUID();
        Scenarios.server(server -> {
            var player = server.getPlayerList().getPlayer(id);
            if (base == null) {
                base = player.position();
            }
            player.teleportTo(player.serverLevel(), base.x + dx, base.y, base.z + dz, 0, pitch);
            return null;
        });
    }

    private static <T extends Entity> T find(Class<T> type, Predicate<T> wanted) {
        for (var e : Scenarios.mc().level.entitiesForRendering()) {
            if (type.isInstance(e) && wanted.test(type.cast(e))) {
                return type.cast(e);
            }
        }
        return null;
    }

    private static ModelDummyEntity chest() {
        return find(ModelDummyEntity.class, e -> e.modelId().equals(CHEST));
    }

    private static ServerReplies.Command last() {
        var got = ServerReplies.commandsSince(mark);
        return got.isEmpty() ? null : got.get(got.size() - 1);
    }

    /** Vrai si le serveur a répondu ce code depuis le repère. */
    private static boolean got(String code) {
        var c = last();
        return c != null && c.code().equals(P + code);
    }

    /** Vrai si la barre d'état de l'Atelier montre le texte traduit du résultat structuré attendu. */
    private static boolean shown(String code) {
        var c = last();
        return got(code) && screen() != null && screen().status().equals(c.text());
    }

    private static String seen() {
        var c = last();
        return (c == null ? "aucun résultat" : c.code() + " " + c.args()) + ", barre d'état : "
                + (screen() == null ? "écran fermé" : screen().status());
    }

    /** Clic sur une entrée du menu « En jeu », repère pris juste avant. */
    private static void inGame(String action) {
        mark = ServerReplies.mark();
        press("ingame." + action);
    }

    private static AdminPage page() {
        return Scenarios.mc().screen instanceof HubScreen hub ? hub.admin() : null;
    }

    private static void open(Scenario s, String id, double dx, float pitch) {
        s.act("joueur placé, Atelier demandé sur " + id, () -> {
                    Scenarios.mc().setScreen(null);
                    place(dx, 0, pitch);
                    AtelierClient.open(id);
                })
                .until("Atelier ouvert sur " + id, 100, () -> screen() != null && doc().id.equals(id))
                .waitTicks(6);
    }

    /** Mannequin posé par le menu « En jeu » de l'Atelier ouvert sur ce modèle. */
    private static void spawn(Scenario s, String id, int slot, String what, BooleanSupplier there) {
        open(s, id, slot * 3.0, 0);
        s.act("menu En jeu, « Poser un mannequin en jeu »", () -> inGame("spawn"))
                .until("résultat structuré montré : mannequin de " + id + " posé", 100,
                        () -> shown("model.spawn.done"))
                .until(what + " vu par le client", 100, there);
    }

    // ---------------------------------------------------------------- 1. mannequins de tous les types

    private static void dummies(Scenario s) {
        s.act("échelle 1, aucun mannequin, chat vidé", () -> {
            Scenarios.mc().setScreen(null);
            AtelierScreen.scalePref(1);
            Scenarios.cmd("arcadia_dungeon model despawn");
            Scenarios.cmd("kill @e[type=arcadia_dungeon:" + ID + "]");
            base = null;
            place(0, 0, 0);
        }).waitTicks(20);
        spawn(s, ROLE, 0, "personnage mannequin", () -> find(SanctuaryNpc.class, e -> e.modelId().isEmpty()) != null);
        spawn(s, "hunter_familiar", 1, "familier mannequin", () -> find(FamiliarEntity.class, e -> true) != null);
        spawn(s, "engineer_turret", 2, "tourelle mannequin", () -> find(TurretEntity.class, e -> true) != null);
        spawn(s, CHEST, 3, "coffre mannequin", () -> chest() != null);
        s.act("Atelier fermé, recul pour voir les quatre", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().gui.getChat().clearMessages(false);
                    place(4.5, -3.5, 8);
                })
                .waitTicks(40)
                .expect("les quatre mannequins sont à trois blocs l'un de l'autre, devant le joueur", () -> {
                    var eye = Scenarios.mc().player;
                    Entity[] all = {find(SanctuaryNpc.class, e -> true), find(FamiliarEntity.class, e -> true),
                            find(TurretEntity.class, e -> true), chest()};
                    for (Entity e : all) {
                        if (e == null || e.isInvisible() || e.position().subtract(eye.position()).normalize()
                                .dot(eye.getLookAngle()) < 0.6) {
                            return false;
                        }
                    }
                    return true;
                }, () -> "joueur " + Scenarios.mc().player.position())
                .shot("v4-01-mannequins-personnage-familier-tourelle-coffre");
    }

    // ---------------------------------------------------------------- 2. état joué par la cible regardée

    private static void states(Scenario s) {
        open(s, CHEST, 9, 20);
        s.act("onglet Animer, état « open », « Jouer en jeu sur la cible regardée »", () -> {
                    if (screen().tab() != 2) {
                        press("tab.anim");
                    }
                    on(a -> a.anim().state("open"));
                    inGame("playat");
                })
                .until("résultat structuré montré, le coffre mannequin joue « open »", 100,
                        () -> shown("model.playat.done") && chest() != null && chest().clipState().equals("open"))
                .act("Atelier fermé : l'état reste joué", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().gui.getChat().clearMessages(false);
                })
                .waitTicks(45)
                .expect("état gardé écran fermé", () -> chest().clipState().equals("open")
                        && AtelierInGame.lastState().equals("open"), () -> "état : " + chest().clipState())
                .shot("v4-02-etat-open-joue-par-le-coffre-mannequin");
        open(s, TRAP, 9, 20);
        s.act("« Arrêter (cible regardée) »", () -> inGame("stop"))
                .until("le coffre mannequin revient au repos", 100, () -> shown("model.playat.done")
                        && chest().clipState().isEmpty())
                .act("« Jouer l'état sur mes mannequins »", () -> inGame("play"))
                .until("résultat structuré : état joué par les quatre mannequins", 100, () -> shown("model.play.done")
                        && last().args().size() == 2 && last().args().get(1).equals("4"))
                .act("« Mannequins au repos »", () -> inGame("rest"))
                .until("mannequins au repos", 100, () -> shown("model.play.done") && chest().clipState().isEmpty());
    }

    // ---------------------------------------------------------------- 3. refus structuré, piège, modèle personnalisé

    private static void refusal(Scenario s) {
        s.act("cinquième mannequin demandé (piège)", () -> inGame("spawn"))
                .until("refus structuré montré dans la barre d'état", 100, () -> shown("model.spawn.cap"))
                .expect("refus : résultat en échec, texte traduit avec le plafond", () -> !last().ok()
                        && screen().status().equals(I18n.get(P + "model.spawn.cap", TRAP, "4")), AtelierV4Scenario::seen)
                .waitTicks(2)
                .shot("v4-03-refus-structure-cinquieme-mannequin")
                .act("« Retirer mes mannequins »", () -> inGame("despawn"))
                .until("mannequins retirés", 100, () -> shown("model.despawn.done") && chest() == null
                        && find(TurretEntity.class, e -> true) == null)
                .act("mannequin du piège", () -> inGame("spawn"))
                .until("piège mannequin vu par le client", 100, () -> shown("model.spawn.done")
                        && find(TrapCoreEntity.class, e -> true) != null);
        open(s, GUARD_ID, 12, 0);
        s.act("modèle personnalisé : « Poser un mannequin en jeu » demande le type", () -> inGame("spawn"))
                .waitTicks(3)
                .expect("fenêtre du type : ennemi ou personnage", () -> screen().popupOpen()
                        && screen().popupItems().equals(java.util.List.of(tr("ingame.kind.enemy"),
                        tr("ingame.kind.npc"))), () -> "choix : " + screen().popupItems())
                .act("« Personnage »", () -> {
                    mark = ServerReplies.mark();
                    on(a -> click(a, need(a.popupItemAt(tr("ingame.kind.npc")), "choix Personnage")));
                })
                .until("personnage mannequin habillé du modèle personnalisé", 100, () -> shown("model.spawn.done")
                        && find(SanctuaryNpc.class, e -> e.modelId().equals(GUARD_ID)) != null);
        open(s, GUARD_ID, 15, 0);
        s.act("même modèle, type « Ennemi »", () -> inGame("spawn"))
                .waitTicks(3)
                .act("« Ennemi »", () -> {
                    mark = ServerReplies.mark();
                    on(a -> click(a, need(a.popupItemAt(tr("ingame.kind.enemy")), "choix Ennemi")));
                })
                .until("ennemi mannequin habillé du modèle personnalisé", 100, () -> shown("model.spawn.done")
                        && wearing(GUARD_ID) != null);
        spawn(s, ID, 6, "écuyer mannequin", () -> find(com.arcadia.dungeon.entity.enemy.EnemyEntity.class,
                e -> e.modelId().isEmpty()) != null);
        s.act("Atelier fermé, recul pour voir les quatre", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().gui.getChat().clearMessages(false);
                    place(13.5, -3.5, 8);
                })
                .waitTicks(40)
                .shot("v4-04-mannequins-piege-personnalise-ennemi")
                .act("mannequins retirés", () -> Scenarios.cmd("arcadia_dungeon model despawn"))
                .waitTicks(10);
    }

    // ---------------------------------------------------------------- 4. allure de personnage dans l'historique

    private static EditBox modelBox() {
        for (var child : Scenarios.mc().screen.children()) {
            if (child instanceof EditBox box && box.getWidth() == 120 - 6 && box.visible) {
                return box;
            }
        }
        throw new IllegalStateException("champ Modèle introuvable");
    }

    private static void looks(Scenario s) {
        s.act("commande /arcadia_dungeon admin", () -> {
                    Scenarios.server(server -> NpcLooks.restore(ROLE, "selftest"));
                    Scenarios.cmd("arcadia_dungeon admin");
                })
                .until("onglet Administration ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN && ClientState.INSTANCE.admin() != null)
                .act("section Personnages", () -> page().section(AdminPage.NPCS))
                .until("personnages reçus", 100, () -> ClientState.INSTANCE.content() != null
                        && ClientState.INSTANCE.content().npcs().size() == NpcRole.values().length)
                .act("marchand choisi", () -> page().npcsView().select(ROLE))
                .waitTicks(10)
                .act("champ Modèle rempli du modèle personnalisé", () -> modelBox().setValue(GUARD_ID))
                .waitTicks(8)
                .shot("v4-05-personnages-allure-exportee-annulable")
                .act("enregistré", () -> page().npcsView().save())
                .until("allure appliquée par le serveur", 100, () -> Scenarios.server(server ->
                        NpcLooks.get(NpcRole.MERCHANT).model().equals(GUARD_ID)))
                .waitTicks(10)
                .act("raccourci « Historique des allures »", () -> page().npcsView().openHistory())
                .until("historique filtré sur les allures de personnages", 100, () -> {
                    var state = ClientState.INSTANCE.archive();
                    return page().section() == AdminPage.HISTORY && state != null && state.kind().equals("npc")
                            && !state.rows().isEmpty() && state.rows().get(0).kind().equals("npc")
                            && state.rows().get(0).target().contains(ROLE);
                })
                .waitTicks(10)
                .expect("le genre « npc » a son libellé", () -> I18n.exists(P + "archive.kind.npc")
                        && I18n.exists(P + "archive.kind.model"), () -> "clés de genre absentes")
                .shot("v4-06-historique-allure-de-personnage")
                .act("hub fermé", () -> Scenarios.mc().setScreen(null));
    }

    // ---------------------------------------------------------------- 5. détacher le modèle partout

    private static void detach(Scenario s) {
        open(s, GUARD_ID, 0, 0);
        s.act("suppression du modèle demandée alors que le marchand le porte", () -> press("reset"))
                .until("confirmation de suppression", 40, () -> screen().confirmOpen())
                .act("confirmé", () -> {
                    mark = ServerReplies.mark();
                    screen().confirm(true);
                })
                .until("suppression refusée : la fenêtre propose de détacher, porteurs nommés", 200,
                        () -> screen().confirmOpen() && got("model.detach.confirm")
                                && AtelierInGame.lastConfirm().contains(GUARD_ID)
                                && AtelierInGame.lastConfirm().contains(last().args().get(2).replace("arcadia_dungeon:", "").strip()))
                .waitTicks(3)
                .expect("modèle toujours là", () -> com.arcadia.dungeon.client.model.ModelLibrary.overridden(GUARD_ID),
                        () -> "modèle supprimé")
                .shot("v4-07-suppression-refusee-detacher-partout")
                .act("annulé", () -> screen().confirm(false))
                .expect("rien n'a changé", () -> Scenarios.server(server -> !CustomModels.users(GUARD_ID).isEmpty()),
                        () -> "modèle détaché sans confirmation")
                .act("menu En jeu, « Détacher ce modèle partout »", () -> inGame("detach"))
                .until("fenêtre de confirmation avec les porteurs", 100, () -> screen().confirmOpen()
                        && got("model.detach.confirm"))
                .waitTicks(3)
                .shot("v4-08-confirmation-du-detachement")
                .act("confirmé", () -> {
                    mark = ServerReplies.mark();
                    screen().confirm(true);
                })
                .until("résultat structuré montré : modèle détaché", 100, () -> shown("model.detach.done"))
                .expect("plus aucun porteur, le marchand revient à son allure", () -> Scenarios.server(server ->
                                CustomModels.users(GUARD_ID).isEmpty()
                                        && NpcLooks.get(NpcRole.MERCHANT).model().isEmpty()),
                        () -> "porteurs : " + Scenarios.server(server -> CustomModels.users(GUARD_ID)))
                .waitTicks(2)
                .shot("v4-09-modele-detache");
    }

    // ---------------------------------------------------------------- 6. demande ignorée par le serveur

    private static void ignored(Scenario s) {
        s.waitTicks(45)
                .act("historique du modèle demandé", () -> press("history"))
                .waitTicks(8)
                .act("redemandé aussitôt : le serveur ignore la demande (trop tôt)", () -> {
                    if (screen().popupOpen()) {
                        on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                    }
                    press("history");
                })
                .until("l'attente s'arrête avec le message du serveur", 100, () -> screen() != null
                        && screen().status().equals(I18n.get(P + "guard.too_soon", "models_history")))
                .waitTicks(2)
                .shot("v4-10-demande-ignoree-message-du-serveur")
                .act("Atelier fermé", () -> {
                    if (screen().popupOpen()) {
                        on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                    }
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().gui.getChat().clearMessages(false);
                });
    }
}
