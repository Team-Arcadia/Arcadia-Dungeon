package com.arcadia.dungeon.core.mcp;

/** Échec attendu d'un outil (mauvais état du jeu, refus, délai) : renvoyé à l'assistant comme résultat en erreur. */
public final class McpToolException extends RuntimeException {

    public McpToolException(String message) {
        super(message, null, false, false);
    }
}
