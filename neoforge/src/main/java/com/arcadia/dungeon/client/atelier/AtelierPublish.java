package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.model.ModelClient;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelValidator;
import com.arcadia.dungeon.net.ModelHistoryAsk;
import com.arcadia.dungeon.net.ModelHistoryList;
import com.arcadia.dungeon.net.ModelResult;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Publication de l'Atelier : contrôle et envoi du modèle, retour au défaut, historique et restauration, suivi de la
 * réponse du serveur (gardé jusqu'à la réponse même si l'écran se ferme pendant l'envoi), brouillon écrit à
 * intervalles, rechargement quand le modèle change ailleurs. Base de {@link AtelierActions}.
 */
abstract class AtelierPublish {

    /** Ticks sans réponse du serveur après le dernier morceau envoyé avant d'abandonner l'attente. */
    private static final int ANSWER_TIMEOUT = 200;

    final AtelierScreen s;
    final AtelierDoc doc;
    /** Actions en jeu (mannequins, état joué, détachement) et lecture de leurs résultats structurés. */
    final AtelierInGame game;
    private final Consumer<ModelResult> listener = this::result;
    /** Geste dangereux en attente d'un second clic (os requis, publication incomplète, restauration). */
    String confirm = "";
    private boolean waitingHistory, awaiting, restoring, closed;
    private int savedStamp, awaitingSince;
    private long reloadWhen, seenPrint;
    private String treeBone = "";
    /** Messages d'éditeur ignorés par le serveur : repère de lecture, puis texte gardé un instant avant de lever l'attente. */
    private long guardMark = ServerReplies.mark();
    private String guardText;
    private int guardAt;

    AtelierPublish(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
        this.game = new AtelierInGame(screen);
        this.savedStamp = stamp();
        this.seenPrint = doc.base;
    }

    private int stamp() {
        return doc.modelVersion * 31 + doc.textureVersion;
    }

    // ---------------------------------------------------------------- publication

    /** Vérifie puis envoie au serveur ; la réponse arrive dans la barre d'état. */
    void publish() {
        List<String> problems = ModelValidator.problems(doc.model());
        if (!problems.isEmpty()) {
            s.status(com.arcadia.dungeon.model.Problems.text(problems.get(0)), AtelierTheme.DANGER);
            return;
        }
        // Un modèle sans cube visible rendrait l'entité invisible pour tous : refusé ici comme sur le serveur.
        boolean drawable = false;
        List<String> missing = new ArrayList<>();
        for (Bone bone : doc.model().bones()) {
            drawable |= bone.visible() && !bone.cubes().isEmpty();
        }
        for (String required : ModelLibrary.requiredBones(doc.id)) {
            if (doc.model().bone(required) == null) {
                missing.add(required);
            }
        }
        if (!drawable) {
            s.say("no_cube", AtelierTheme.DANGER);
            return;
        }
        List<String> chest = AtelierPreview.chestProblems(doc.id, doc.model());
        if (!chest.isEmpty()) {
            // Le rendu des coffres va chercher ces os par leur nom, chez tous les clients : pas de second clic ici.
            confirm = "";
            s.say("chest_bones", AtelierTheme.DANGER, String.join(", ", chest));
            UiSounds.tick(0.6f);
            return;
        }
        if (!missing.isEmpty() && !confirm.equals("publish")) {
            // Os visés par les animations absents : il faut un second clic pour publier quand même.
            confirm = "publish";
            s.say("missing_required", AtelierTheme.DANGER, String.join(", ", missing));
            UiSounds.tick(0.6f);
            return;
        }
        confirm = "";
        // Encodage après les refus : un clic refusé (ou la demande de second clic) ne le paie pas.
        byte[] json = ModelJson.bytes(doc.model(), doc.displayName);
        if (json.length > ModelLimits.MAX_JSON_BYTES) {
            s.say("too_big", AtelierTheme.DANGER);
            return;
        }
        // Encodage PNG hors du fil de rendu, sur une copie des pixels ; l'envoi revient sur le fil du client.
        int[] pixels = doc.pixels().clone();
        int w = doc.width(), h = doc.height();
        String id = doc.id;
        long base = doc.base;
        await(false);
        s.say("publishing", AtelierTheme.AMBER);
        AtelierIo.ask(() -> AtelierView.png(pixels, w, h), png -> {
            if (png == null || png.length > ModelLimits.MAX_PNG_BYTES) {
                awaiting = false;
                s.say("too_big", AtelierTheme.DANGER);
                return;
            }
            ModelClient.publish(id, json, png, base);
        });
    }

    boolean publishing() {
        return awaiting;
    }

    private void await(boolean restore) {
        awaiting = true;
        restoring = restore;
        awaitingSince = s.ticks;
    }

    void resetDefault() {
        AtelierDoc base = AtelierClient.defaults(doc.id);
        if (base != null) {
            doc.label(s.t("reset"));
            doc.replace(base.model(), base.pixels());
            doc.label("");
        }
        // Le brouillon local part tout de suite, et l'état remis au défaut n'en refait pas un (ni au tick suivant,
        // ni à la fermeture pendant l'attente du serveur) : il ne reviendra pas comme « modifié » à l'ouverture.
        savedStamp = stamp();
        AtelierClient.dropDraft(doc.id);
        if (ModelLibrary.overridden(doc.id)) {
            ModelClient.reset(doc.id);
            await(false);
        } else {
            doc.dirty = false;
            s.say("reset_done", AtelierTheme.SUCCESS);
        }
    }

    void askHistory() {
        AtelierClient.forgetHistory();
        waitingHistory = true;
        PacketDistributor.sendToServer(new ModelHistoryAsk(doc.id, ""));
    }

    /** Demande au serveur de remettre en place une version de l'historique ; le document est rechargé à son arrivée. */
    void restore(String stamp) {
        confirm = "";
        PacketDistributor.sendToServer(new ModelHistoryAsk(doc.id, stamp));
        await(true);
        s.say("publishing", AtelierTheme.AMBER);
    }

    /** S'inscrit aux réponses du serveur (à chaque {@code init} de l'écran). */
    void listen() {
        closed = false;
        ModelClient.onResult(listener);
    }

    /** Fermeture de l'écran : brouillon écrit ; l'écouteur reste jusqu'à la réponse d'un envoi en cours. */
    void close() {
        closed = true;
        if (doc.dirty && stamp() != savedStamp) {
            AtelierClient.saveDraft(doc);
        }
        if (!awaiting) {
            ModelClient.onResult(null);
        }
    }

    private void result(ModelResult result) {
        String oldClip = s.anim.takeResult(result.ok());
        if (oldClip != null) {
            // Réponse à une publication de clip : le brouillon du modèle est laissé tel quel.
            s.status(!result.ok() ? result.problem() : oldClip.isEmpty() ? s.t("anim.published")
                    : net.minecraft.network.chat.Component.translatable(AtelierScreen.K + "anim.published_renamed",
                            oldClip).getString(), result.ok() ? AtelierTheme.SUCCESS : AtelierTheme.DANGER);
        } else if (!result.id().equals(doc.id)) {
            // Réponse pour un autre onglet, publié juste avant d'en changer : son brouillon n'a plus lieu d'être.
            AtelierDoc other = AtelierTabs.find(result.id());
            if (result.ok()) {
                if (other != null) {
                    other.dirty = false;
                    other.base = result.current();
                }
                AtelierClient.dropDraft(result.id());
            }
        } else if (result.ok() && restoring) {
            // Restauration acceptée : le document est rechargé quand la version restaurée arrive du serveur.
            awaiting = false;
            restoring = false;
            reloadWhen = result.current();
            s.say("restoring", AtelierTheme.AMBER);
        } else if (result.ok()) {
            awaiting = false;
            doc.dirty = false;
            doc.base = result.current();
            AtelierClient.dropDraft(doc.id);
            if (ModelLimits.custom(doc.id)) {
                // Modèle personnalisé : dit ce que les animations codées en feront une fois attribué à un ennemi.
                // Ennemi générique : sans idle, walk ou clip d'attaque, il jouera la pose de repos balancée.
                java.util.List<String> missing = result.reset() ? java.util.List.of()
                        : com.arcadia.dungeon.client.anim.ClipLibrary.missingBasics(doc.id);
                s.status(result.reset() ? s.t("status.model_deleted") : s.t("status.published") + "  "
                        + AtelierClient.compat(doc.id, doc.model()) + (missing.isEmpty() ? "" : "  "
                        + net.minecraft.network.chat.Component.translatable(AtelierScreen.K + "status.clips_missing",
                                String.join(", ", missing)).getString()),
                        missing.isEmpty() ? AtelierTheme.SUCCESS : AtelierTheme.AMBER);
            } else {
                s.say(result.reset() ? "reset_done" : "published", AtelierTheme.SUCCESS);
            }
        } else {
            awaiting = false;
            restoring = false;
            if (result.conflict()) {
                // Un autre a publié entre-temps : un second clic sur « Publier » écrasera sa version.
                doc.base = result.current();
            }
            s.status(result.problem(), AtelierTheme.DANGER);
            if (result.reset() && ModelLimits.custom(doc.id) && !closed) {
                // Suppression refusée : si le modèle est porté, la fenêtre propose de le détacher partout.
                game.refusedDelete();
            }
        }
        if (closed) {
            ModelClient.onResult(null);
        }
    }

    /** Recharge le document depuis la version en place chez ce client (publiée par un autre, ou restaurée). */
    private void reloadFromServer(String key) {
        AtelierDoc current = AtelierClient.current(doc.id);
        if (current != null) {
            doc.replace(current.model(), current.pixels());
            doc.base = current.base;
            doc.dirty = false;
            savedStamp = stamp();
            AtelierClient.dropDraft(doc.id);
            s.say(key, AtelierTheme.SUCCESS);
        }
    }

    /**
     * Un message d'éditeur ignoré par le serveur (trop tôt, permission, trop gros, invalide) ne reçoit aucune
     * réponse : la publication ou la demande d'historique en attente s'arrête avec la raison donnée par le serveur.
     * Le texte attend quelques ticks, le temps qu'un résultat envoyé avec l'avis soit traité d'abord.
     */
    private void guards() {
        for (ServerReplies.Guard guard : ServerReplies.guardsSince(guardMark)) {
            guardMark = guard.seq();
            if (guard.channel().startsWith("models") || guard.channel().startsWith("anims")) {
                guardText = guard.text();
                guardAt = s.ticks;
            }
        }
        if (guardText != null && s.ticks - guardAt >= 5) {
            boolean clip = !awaiting && s.anim.dropAwaited();
            if (awaiting || waitingHistory || clip) {
                awaiting = false;
                restoring = false;
                waitingHistory = false;
                s.status(guardText, AtelierTheme.DANGER);
            }
            guardText = null;
        }
    }

    void tick() {
        game.tick();
        guards();
        s.preview.tick();
        s.anim.advance();
        s.fx.tick();
        Sel chosen = doc.primary();
        if (s.tab == 2 && chosen != null && !chosen.bone().equals(treeBone)) {
            // Une ligne de l'arbre choisit aussi l'os à animer.
            treeBone = chosen.bone();
            s.anim.selectBone(treeBone);
        }
        if (s.ticks % 200 == 0) {
            s.anim.saveWork();
        }
        if (s.preview.active()) {
            s.preview.show(doc);
        }
        if (s.ticks % 60 == 0 && doc.dirty && stamp() != savedStamp) {
            savedStamp = stamp();
            AtelierClient.saveDraft(doc);
        }
        if (awaiting && ModelClient.sending()) {
            awaitingSince = s.ticks;
        } else if (awaiting && s.ticks - awaitingSince > ANSWER_TIMEOUT) {
            // Le serveur n'a rien répondu (envoi perdu, serveur en peine) : l'écran ne reste pas en attente.
            awaiting = false;
            restoring = false;
            s.say("no_answer", AtelierTheme.DANGER);
        }
        long print = ModelLibrary.fingerprint(doc.id);
        if (reloadWhen != 0 && print == reloadWhen) {
            reloadWhen = 0;
            seenPrint = print;
            reloadFromServer("restored");
        } else if (print != seenPrint) {
            seenPrint = print;
            if (print != doc.base && !awaiting && reloadWhen == 0) {
                // Un autre a publié ce modèle (ou l'a remis au défaut) pendant que l'écran est ouvert.
                if (doc.dirty) {
                    s.say("changed_elsewhere", AtelierTheme.DANGER);
                } else {
                    reloadFromServer("updated");
                }
            }
        }
        ModelHistoryList list = AtelierClient.history();
        if (waitingHistory && list != null && list.id().equals(doc.id)) {
            waitingHistory = false;
            if (list.stamps().isEmpty()) {
                s.say("no_history", AtelierTheme.TEXT_DIM);
                return;
            }
            s.popup("history", list.stamps(), stampName -> {
                if (doc.dirty && !confirm.equals("restore")) {
                    // Travail non publié : la restauration le remplacera, il faut la redemander pour confirmer.
                    confirm = "restore";
                    s.say("restore_dirty", AtelierTheme.DANGER);
                    return;
                }
                confirm = "";
                PacketDistributor.sendToServer(new ModelHistoryAsk(doc.id, stampName));
                await(true);
                s.say("publishing", AtelierTheme.AMBER);
            });
        }
    }
}
