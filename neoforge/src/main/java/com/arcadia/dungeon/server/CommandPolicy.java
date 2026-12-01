package com.arcadia.dungeon.server;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import net.minecraft.commands.CommandSourceStack;

import java.util.Locale;
import java.util.Set;

/**
 * Filtre des commandes d'un joueur en donjon. Les {@code blocked_commands} du donjon sont toujours refusées. En mode
 * {@link ServerSettings.CommandMode#ALLOWLIST}, seules les racines de {@code allowedCommands} passent, plus celles du
 * mod pour qui a le nœud {@link ModPermissions#DUNGEON_COMMANDS} (opérateurs par défaut).
 */
public final class CommandPolicy {

    /** Racines des commandes du mod. */
    public static final Set<String> MOD_ROOTS = Set.of(ArcadiaDungeon.MOD_ID);

    private CommandPolicy() {}

    /** Vrai si la commande doit être refusée au joueur en partie. */
    public static boolean refused(DungeonDefinition dungeon, String commandLine, CommandSourceStack source) {
        if (dungeon.blocksCommand(commandLine)) {
            return true;
        }
        if (ServerSettings.commandMode() != ServerSettings.CommandMode.ALLOWLIST) {
            return false;
        }
        String root = root(commandLine);
        if (MOD_ROOTS.contains(root) && ModPermissions.has(source, ModPermissions.DUNGEON_COMMANDS)) {
            return false;
        }
        return !ServerSettings.allowedCommands().contains(root);
    }

    /** Racine d'une ligne de commande : sans barre, en minuscules, sans namespace ({@code minecraft:tp} → {@code tp}). */
    public static String root(String commandLine) {
        String text = commandLine.strip();
        if (text.startsWith("/")) {
            text = text.substring(1);
        }
        int end = 0;
        while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
            end++;
        }
        String root = text.substring(0, end).toLowerCase(Locale.ROOT);
        return root.substring(root.indexOf(':') + 1);
    }
}
