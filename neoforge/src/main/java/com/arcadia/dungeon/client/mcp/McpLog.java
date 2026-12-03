package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.net.CommandReplies;
import com.google.gson.JsonArray;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayDeque;

/**
 * Ce que l'outil {@code game_state} rapporte en plus de l'état : les derniers avertissements et erreurs du journal
 * du mod, et les dernières réponses aux commandes reçues en messages système. Deux petits tampons bornés, remplis
 * seulement pendant que le serveur de pilotage est actif.
 */
final class McpLog {

    private static final int LINES = 30, MESSAGES = 12, MAX_LINE = 300;
    /** Verrou des outils qui tapent une commande : un seul à la fois lit les tampons de chat et de résultats. */
    static final Object COMMANDS = new Object();
    private static final ArrayDeque<String> ERRORS = new ArrayDeque<>();
    private static final ArrayDeque<String> CHAT = new ArrayDeque<>();
    /** Refus du serveur de jeu (messages système en rouge : ceux de {@code sendFailure}) depuis le dernier envoi. */
    private static final ArrayDeque<String> FAILURES = new ArrayDeque<>();
    /** Messages système sans clé de traduction, en attente d'une confirmation du serveur de jeu. */
    private static final ArrayDeque<Unkeyed> UNKEYED = new ArrayDeque<>();
    private static final int MAX_UNKEYED = 4096;

    private record Unkeyed(String text, boolean failure, long mark) {}

    private static boolean installed;
    private static volatile boolean unknownCommand;
    static volatile boolean active;

    private McpLog() {}

    /** Branche la lecture du journal (une fois) ; sans effet si le journal ne s'y prête pas. */
    static void install() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            LoggerContext context = (LoggerContext) LogManager.getContext(false);
            AbstractAppender tap = new AbstractAppender("ArcadiaDungeonMcp", null, null, true, Property.EMPTY_ARRAY) {
                @Override
                public void append(LogEvent event) {
                    if (active && event.getLevel().isMoreSpecificThan(Level.WARN)
                            && ArcadiaDungeon.MOD_ID.equals(event.getLoggerName())) {
                        String line = event.getLevel() + " " + event.getMessage().getFormattedMessage()
                                + (event.getThrown() == null ? "" : " | " + event.getThrown());
                        push(ERRORS, line, LINES);
                    }
                }
            };
            tap.start();
            context.getConfiguration().getRootLogger().addAppender(tap, Level.WARN, null);
            context.updateLoggers();
        } catch (RuntimeException | LinkageError e) {
            ArcadiaDungeon.LOGGER.warn("mcp event=log_tap_failed : {}", e.toString());
        }
    }

    /**
     * Réponse de commande reçue (triée avant par {@code McpChat} : ni chat des joueurs, ni message système sans clé
     * de réponse de commande) ; {@code failure} : message d'échec d'une commande (rouge).
     */
    static void chat(String message, boolean failure, boolean unknown) {
        if (active) {
            push(CHAT, message, MESSAGES);
            if (failure) {
                push(FAILURES, message, MESSAGES);
                unknownCommand |= unknown;
            }
        }
    }

    /**
     * Message système sans clé de traduction : il peut venir de n'importe où ({@code /tellraw}, chat converti par le
     * serveur). Il attend, hors de {@code messages} et des refus, et n'y entre que si le mod du serveur de jeu
     * confirme l'avoir écrit : un résultat structuré de code {@code literal} arrivé après lui, au même texte (les
     * commandes du mod qui répondent par un texte brut, comme {@code debug state}, l'envoient juste après le chat).
     */
    static void unkeyed(String message, boolean failure) {
        if (active && message.length() <= MAX_UNKEYED) {
            synchronized (UNKEYED) {
                UNKEYED.addLast(new Unkeyed(message, failure, ServerReplies.mark()));
                while (UNKEYED.size() > MESSAGES) {
                    UNKEYED.removeFirst();
                }
            }
        }
    }

    /** Fait entrer dans les tampons les textes sans clé que le serveur de jeu a confirmés entre-temps. */
    private static void confirm() {
        synchronized (UNKEYED) {
            for (java.util.Iterator<Unkeyed> it = UNKEYED.iterator(); it.hasNext();) {
                Unkeyed waiting = it.next();
                for (ServerReplies.Command result : ServerReplies.commandsSince(waiting.mark())) {
                    if (CommandReplies.LITERAL.equals(result.code()) && result.args().size() == 1
                            && waiting.text().equals(result.args().get(0))) {
                        it.remove();
                        push(CHAT, waiting.text(), MESSAGES);
                        if (waiting.failure() && !result.ok()) {
                            push(FAILURES, waiting.text(), MESSAGES);
                        }
                        break;
                    }
                }
            }
        }
    }

    /** Vrai si un refus reçu depuis le dernier {@link #clearChat} dit que la commande n'existe pas pour le joueur. */
    static boolean unknownCommand() {
        return unknownCommand;
    }

    /** Nombre de messages reçus depuis le dernier {@link #clearChat}. */
    static int chatCount() {
        confirm();
        synchronized (CHAT) {
            return CHAT.size();
        }
    }

    /** Refus du serveur de jeu depuis le dernier {@link #clearChat}. */
    static java.util.List<String> failures() {
        confirm();
        synchronized (FAILURES) {
            return new java.util.ArrayList<>(FAILURES);
        }
    }

    private static void push(ArrayDeque<String> into, String line, int max) {
        String kept = line.length() > MAX_LINE ? line.substring(0, MAX_LINE) + "…" : line;
        synchronized (into) {
            into.addLast(kept);
            while (into.size() > max) {
                into.removeFirst();
            }
        }
    }

    static void clearChat() {
        synchronized (UNKEYED) {
            UNKEYED.clear();
        }
        synchronized (CHAT) {
            CHAT.clear();
        }
        synchronized (FAILURES) {
            FAILURES.clear();
        }
        unknownCommand = false;
    }

    static void clear() {
        synchronized (ERRORS) {
            ERRORS.clear();
        }
        clearChat();
    }

    static JsonArray errors() {
        return copy(ERRORS);
    }

    static JsonArray messages() {
        confirm();
        return copy(CHAT);
    }

    private static JsonArray copy(ArrayDeque<String> from) {
        JsonArray out = new JsonArray();
        synchronized (from) {
            from.forEach(out::add);
        }
        return out;
    }
}
