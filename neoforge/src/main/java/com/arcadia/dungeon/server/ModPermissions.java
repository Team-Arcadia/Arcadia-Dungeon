package com.arcadia.dungeon.server;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

import java.util.List;
import java.util.function.Predicate;

/**
 * Nœuds de permission du mod, déclarés à la PermissionAPI de NeoForge : un gestionnaire comme LuckPerms ou FTB Ranks
 * peut les donner ou les retirer. Sans gestionnaire, chaque nœud garde la règle d'avant (opérateur de niveau 2, ou
 * tout le monde pour {@code sanctuary.go}). La console et les blocs de commande gardent le niveau vanilla.
 */
public final class ModPermissions {

    /** Niveau opérateur des anciennes gardes. */
    public static final int OPERATOR = 2;

    private static final PermissionNode.PermissionResolver<Boolean> OPS =
            (player, id, context) -> player != null && player.hasPermissions(OPERATOR);
    private static final PermissionNode.PermissionResolver<Boolean> EVERYONE = (player, id, context) -> true;

    public static final PermissionNode<Boolean> GENERATE = node("command.generate", OPS);
    /** {@code admin stop}, {@code admin skill}, onglet et menu d'administration. */
    public static final PermissionNode<Boolean> ADMIN = node("admin", OPS);
    public static final PermissionNode<Boolean> EDITOR = node("editor", OPS);
    public static final PermissionNode<Boolean> CREATOR = node("creator", OPS);
    public static final PermissionNode<Boolean> SANCTUARY_PLACE = node("command.sanctuary.place", OPS);
    public static final PermissionNode<Boolean> SANCTUARY_GO = node("command.sanctuary.go", EVERYONE);
    public static final PermissionNode<Boolean> MIST = node("mist", OPS);
    public static final PermissionNode<Boolean> SPELLTEST = node("command.spelltest", OPS);
    public static final PermissionNode<Boolean> TRAPTEST = node("command.traptest", OPS);
    /** Commandes du mod permises en donjon quel que soit le mode du filtre. */
    public static final PermissionNode<Boolean> DUNGEON_COMMANDS = node("dungeon.mod_commands", OPS);
    /** Casse, pose et usage d'outils dans les dimensions du mod, hors partie. */
    public static final PermissionNode<Boolean> PROTECTION_BYPASS = node("protection.bypass", OPS);

    /** Atelier de modèles : publier ou retirer un modèle, {@code /arcadia_dungeon model}. */
    public static final PermissionNode<Boolean> MODELS_EDIT = node("models.edit", OPS);
    /**
     * Créer, régler, supprimer ou essayer un ennemi générique ({@code custom_enemies}). Sans gestionnaire, suit
     * {@link #ADMIN} : qui administre peut aussi le faire.
     */
    public static final PermissionNode<Boolean> ENEMIES_EDIT = node("enemies.edit",
            (player, id, context) -> player != null && has(player, ADMIN));
    /** Commandes {@code /arcadia_dungeon debug}, en plus de l'option serveur {@code debugCommands}. */
    public static final PermissionNode<Boolean> DEBUG = node("debug", OPS);
    public static final List<PermissionNode<Boolean>> ALL = List.of(GENERATE, ADMIN, EDITOR, CREATOR, SANCTUARY_PLACE,
            SANCTUARY_GO, MIST, SPELLTEST, TRAPTEST, DUNGEON_COMMANDS, PROTECTION_BYPASS, MODELS_EDIT, ENEMIES_EDIT, DEBUG);

    private ModPermissions() {}

    private static PermissionNode<Boolean> node(String name, PermissionNode.PermissionResolver<Boolean> resolver) {
        return new PermissionNode<>(ArcadiaDungeon.MOD_ID, name, PermissionTypes.BOOLEAN, resolver);
    }

    public static void gather(PermissionGatherEvent.Nodes event) {
        for (PermissionNode<Boolean> node : ALL) {
            if (!event.getNodes().contains(node)) {
                event.addNodes(node);
            }
        }
    }

    /** Vrai si le joueur a le nœud ; règle par défaut si la PermissionAPI ne le connaît pas encore. */
    public static boolean has(ServerPlayer player, PermissionNode<Boolean> node) {
        if (player == null) {
            return false;
        }
        try {
            return PermissionAPI.getPermission(player, node);
        } catch (RuntimeException e) {
            // Nœud non déclaré (gestionnaire pas encore prêt, tests) : règle par défaut.
            return node.getDefaultResolver().resolve(player, player.getUUID());
        }
    }

    /** Garde de commande : nœud pour un joueur, niveau opérateur pour la console et les blocs de commande. */
    public static boolean has(CommandSourceStack source, PermissionNode<Boolean> node) {
        ServerPlayer player = source.getPlayer();
        return player == null ? source.hasPermission(OPERATOR) : has(player, node);
    }

    /** Pour les {@code requires(...)} de Brigadier. */
    public static Predicate<CommandSourceStack> command(PermissionNode<Boolean> node) {
        return source -> has(source, node);
    }

    /** Pour les services qui prennent une règle par joueur (administration, éditeur, brume…). */
    public static Predicate<ServerPlayer> player(PermissionNode<Boolean> node) {
        return player -> has(player, node);
    }
}
