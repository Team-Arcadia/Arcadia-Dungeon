package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.core.model.ModelLimits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * Actions « en jeu » de l'Atelier : mannequin du modèle ouvert (tous les types), état joué par les mannequins ou par
 * la cible regardée, détachement du modèle de tous ses porteurs. Tout passe par les commandes du mod ; la réponse
 * lue est le résultat structuré du serveur ({@link ServerReplies}), montré dans la barre d'état dans la langue du
 * client, jamais le texte du chat. Les mêmes commandes servent au panneau d'ArcadiaBuild, écran fermé.
 */
public final class AtelierInGame {

    static final String ROOT = "arcadia_dungeon";
    private static final String P = ROOT + ".";
    /** Ticks sans réponse avant de le dire. */
    private static final int TIMEOUT = 100;
    /** Types proposés pour un modèle personnalisé (les autres entités ne portent que leur propre modèle). */
    public static final List<String> CUSTOM_KINDS = List.of("enemy", "npc");

    /** État joué en jeu la dernière fois : gardé une fois l'écran fermé. */
    private static String lastState = "";
    private static String lastText = "";
    private static String lastConfirm = "";
    private static long panelMark = -1;

    private final AtelierScreen s;
    private long mark = -1;
    private int since;
    /** Vrai : la demande en cours cherche seulement les porteurs après une suppression refusée. */
    private boolean probing;

    AtelierInGame(AtelierScreen screen) {
        this.s = screen;
    }

    // ---------------------------------------------------------------- envoi

    /** Vrai si le serveur a donné à ce joueur les commandes de modèles (l'arbre suit ses permissions). */
    public static boolean allowed() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        var root = mc.player.connection.getCommands().getRoot().getChild(ROOT);
        return root != null && root.getChild("model") != null;
    }

    /** Envoie {@code /arcadia_dungeon <rest>} ; faux si le joueur n'a pas ces commandes. */
    private static boolean send(String rest) {
        if (!allowed()) {
            return false;
        }
        Minecraft.getInstance().player.connection.sendCommand(ROOT + " " + rest);
        return true;
    }

    private void run(String rest) {
        probing = false;
        long before = ServerReplies.mark();
        if (!send(rest)) {
            say(s.t("status.ingame.unavailable"), false);
            return;
        }
        mark = before;
        since = s.ticks;
    }

    private void say(String text, boolean ok) {
        lastText = text;
        s.status(text, ok ? AtelierTheme.SUCCESS : AtelierTheme.DANGER);
    }

    /** Texte d'un résultat dans la langue du client ; un message sans clé arrive tel quel en premier argument. */
    static String text(ServerReplies.Command c) {
        return c.code().equals("literal") && !c.args().isEmpty() ? c.args().get(0) : c.text();
    }

    // ---------------------------------------------------------------- actions

    private String state() {
        return s.anim.state();
    }

    /** Mannequin du modèle ouvert ; un modèle personnalisé demande d'abord le type (ennemi ou personnage). */
    void spawn() {
        if (!ModelLimits.custom(s.doc.id)) {
            spawnAs("");
            return;
        }
        List<String> labels = new ArrayList<>();
        for (String kind : CUSTOM_KINDS) {
            labels.add(s.t("ingame.kind." + kind));
        }
        s.popup("ingame.kind", labels, label -> spawnAs(CUSTOM_KINDS.get(Math.max(0, labels.indexOf(label)))));
    }

    /** {@code kind} vide : type naturel du modèle. Dans l'onglet Animer, le mannequin joue l'état choisi. */
    public void spawnAs(String kind) {
        String state = s.tab == 2 ? state() : "";
        String tail = kind.isEmpty() ? (state.isEmpty() ? "" : " " + state) : " " + (state.isEmpty() ? "-" : state)
                + " " + kind;
        run("model spawn " + s.doc.id + tail);
    }

    void despawn() {
        run("model despawn");
    }

    /** Les mannequins du joueur jouent l'état choisi ({@code rest} : retour au repos). */
    void play(boolean rest) {
        if (!rest) {
            lastState = state();
        }
        run(rest ? "model play" : "model play " + state());
    }

    /** L'entité ou le coffre que le joueur regarde joue l'état choisi ({@code stop} : retour au repos). */
    void playAt(boolean stop) {
        if (!stop) {
            lastState = state();
        }
        run("model playat " + (stop ? "-" : state()));
    }

    /** Demande les porteurs du modèle ; la réponse ouvre la fenêtre de confirmation. */
    void detach() {
        run("model detach " + s.doc.id);
    }

    /** Suppression refusée par le serveur : si le modèle est porté, propose de le détacher partout. */
    void refusedDelete() {
        run("model detach " + s.doc.id);
        probing = mark >= 0;
    }

    // ---------------------------------------------------------------- réponse

    void tick() {
        if (mark < 0) {
            return;
        }
        List<ServerReplies.Command> got = ServerReplies.commandsSince(mark);
        List<ServerReplies.Guard> ignored = ServerReplies.guardsSince(mark);
        if (!got.isEmpty()) {
            mark = -1;
            reply(got.get(got.size() - 1));
        } else if (!ignored.isEmpty()) {
            mark = -1;
            say(ignored.get(ignored.size() - 1).text(), false);
        } else if (s.ticks - since > TIMEOUT) {
            mark = -1;
            if (!probing) {
                say(s.t("status.ingame.no_answer"), false);
            }
        }
    }

    private void reply(ServerReplies.Command c) {
        boolean probe = probing;
        probing = false;
        if (c.code().equals(P + "model.detach.confirm") && c.args().size() >= 3) {
            String id = c.args().get(0);
            lastConfirm = I18n.get(AtelierScreen.K + (probe ? "confirm.detach_in_use" : "confirm.detach"), id,
                    c.args().get(1), c.args().get(2).replace("arcadia_dungeon:", "").strip())
                    // Liste des porteurs vide : pas de parenthèses vides.
                    .replace(" ()", "");
            s.over.confirm(lastConfirm, s.t("ingame.detach"), () -> run("model detach " + id + " confirm"));
        } else if (!probe) {
            // Après une suppression refusée, le refus du serveur reste affiché si personne ne porte le modèle.
            say(text(c), c.ok());
        }
    }

    // ---------------------------------------------------------------- écran fermé, auto-test

    /** Texte de la dernière fenêtre de confirmation de détachement. */
    public static String lastConfirm() {
        return lastConfirm;
    }

    /** Dernier résultat d'une action en jeu, dans la langue du client. */
    public static String lastText() {
        if (panelMark >= 0) {
            List<ServerReplies.Command> got = ServerReplies.commandsSince(panelMark);
            if (!got.isEmpty()) {
                panelMark = -1;
                lastText = text(got.get(got.size() - 1));
            }
        }
        return lastText;
    }

    /** État que rejouent les boutons du panneau, vide si aucun n'a encore été joué depuis l'écran. */
    public static String lastState() {
        return lastState;
    }

    /**
     * Écran fermé (panneau d'ArcadiaBuild) : {@code spawn} (mannequin de {@code id}), {@code playat}, {@code stop},
     * {@code despawn}. La réponse se lit par {@link #lastText()}.
     */
    public static boolean fromPanel(String action, String id) {
        String rest = switch (action) {
            case "spawn" -> "model spawn " + id;
            case "playat" -> "model playat " + (lastState.isEmpty() ? "idle" : lastState);
            case "stop" -> "model playat -";
            case "despawn" -> "model despawn";
            default -> "";
        };
        long before = ServerReplies.mark();
        if (rest.isEmpty() || !send(rest)) {
            lastText = I18n.get(AtelierScreen.K + "status.ingame.unavailable");
            return false;
        }
        panelMark = before;
        lastText = "";
        return true;
    }
}
