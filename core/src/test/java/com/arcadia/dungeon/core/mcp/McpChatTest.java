package com.arcadia.dungeon.core.mcp;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McpChatTest {

    @Test
    void seuleLaReponseDeCommandeHorsBarreDActionEstGardee() {
        String key = "commands.give.success.single";
        assertTrue(McpChat.kept(McpChat.Source.SYSTEM, false, key));
        assertFalse(McpChat.kept(McpChat.Source.SYSTEM, true, key));
        assertFalse(McpChat.kept(McpChat.Source.PLAYER, false, key));
        assertFalse(McpChat.kept(McpChat.Source.PLAYER, true, key));
        assertFalse(McpChat.kept(null, false, key));
    }

    /** I25 : texte libre, message de mort et chat converti en message système ne sont pas des réponses de commande. */
    @Test
    void lesMessagesSystemeQuiNeSontPasDesReponsesDeCommandeSontEcartes() {
        assertFalse(McpChat.kept(McpChat.Source.SYSTEM, false, null));
        assertFalse(McpChat.kept(McpChat.Source.SYSTEM, false, "death.attack.player.item"));
        assertFalse(McpChat.kept(McpChat.Source.SYSTEM, false, "chat.type.text"));
        assertFalse(McpChat.kept(McpChat.Source.SYSTEM, false, "chat.type.announcement"));
        assertFalse(McpChat.kept(McpChat.Source.SYSTEM, false, "multiplayer.player.joined"));
        assertFalse(McpChat.kept(McpChat.Source.SYSTEM, false, "commandsfaux"));
        assertTrue(McpChat.kept(McpChat.Source.SYSTEM, false, "command.unknown.command"));
        assertTrue(McpChat.kept(McpChat.Source.SYSTEM, false, "command.context.here"));
        assertTrue(McpChat.kept(McpChat.Source.SYSTEM, false, "argument.entity.notfound.player"));
        assertTrue(McpChat.kept(McpChat.Source.SYSTEM, false, "parsing.int.expected"));
        assertTrue(McpChat.kept(McpChat.Source.SYSTEM, false, "arcadia_dungeon.command.export.done"));
    }
}
