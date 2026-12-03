package com.arcadia.dungeon.core.mcp;

import java.util.List;

/**
 * Tri des messages de chat reçus par le client pour le serveur de pilotage : seules les réponses aux commandes sont
 * gardées. Le chat des joueurs et la barre d'action n'entrent ni dans {@code messages} ni dans le compte qui termine
 * l'attente d'une réponse ; parmi les messages système, seuls ceux dont la clé de traduction est celle d'une réponse
 * de commande (du jeu ou du mod) passent. Un texte libre ({@code /tellraw}), un message de mort (qui porte le nom
 * d'un objet renommé par un autre joueur) ou un chat de joueur converti en message système par le serveur n'ont pas
 * une telle clé : ils ne peuvent ni entrer dans {@code messages}, ni faire passer une commande pour refusée.
 */
public final class McpChat {

    /** Origine d'un message reçu. */
    public enum Source { SYSTEM, PLAYER }

    /** Débuts des clés de traduction des réponses aux commandes : celles du jeu, puis celles du mod. */
    private static final List<String> COMMAND_KEYS = List.of("commands.", "command.", "argument.", "arguments.",
            "parsing.", "permissions.", "arcadia_dungeon.");

    private McpChat() {}

    /**
     * @param key première clé de traduction du message (racine d'abord, puis ses suites), {@code null} pour un texte
     *            sans clé
     * @return vrai si le message peut être rendu à l'assistant (réponse de commande, hors barre d'action)
     */
    public static boolean kept(Source source, boolean overlay, String key) {
        return source == Source.SYSTEM && !overlay && commandKey(key);
    }

    /** Vrai pour la clé de traduction d'une réponse de commande, du jeu ou du mod. */
    public static boolean commandKey(String key) {
        if (key == null) {
            return false;
        }
        for (String start : COMMAND_KEYS) {
            if (key.startsWith(start)) {
                return true;
            }
        }
        return false;
    }
}
