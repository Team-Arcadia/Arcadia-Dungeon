package com.arcadia.dungeon.command;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.dungeon.Difficulty;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.ActInfo;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.entity.enemy.EnemyKey;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.server.ModPermissions;
import com.arcadia.dungeon.server.ServerSettings;
import com.arcadia.dungeon.world.PreparedDungeon;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Commandes de débogage {@code /arcadia_dungeon debug …} (docs/MCP.md, « Débogage du donjon ») : {@code tp room
 * <indice|id|boss>}, {@code spawn <ennemi> [nombre]}, {@code boss intro|phase <n>|kill}, {@code state}. Elles servent
 * au pilotage par un assistant, qui les tape comme le joueur.
 *
 * <p>Deux verrous : l'option serveur {@code debug.debugCommands} (éteinte par défaut) et la permission
 * {@code arcadia_dungeon.debug}. Sans l'un des deux, la branche n'existe pas pour le joueur (ni saisie, ni
 * complétion). Chaque commande n'agit que sur la partie en cours de l'appelant, où il doit se trouver, et chaque
 * usage est écrit dans le journal du serveur. Rien ne charge de chunk : l'instance d'une partie est tenue chargée.
 */
public final class DebugCommand {

    /** Ennemis au plus par commande {@code spawn}. */
    public static final int MAX_SPAWN = 8;
    /** Mot qui désigne la salle du boss dans {@code tp room}. */
    public static final String BOSS_ROOM = "boss";

    private DebugCommand() {}

    /** Vrai si la source peut utiliser les commandes de débogage : option allumée et permission. */
    public static boolean allowed(CommandSourceStack source) {
        return ServerSettings.debugCommands() && ModPermissions.has(source, ModPermissions.DEBUG);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, RunManager runs,
                                CombatTracker combat, DataRegistry<EnemyDefinition> enemies) {
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("debug")
                        .requires(DebugCommand::allowed)
                        .then(Commands.literal("tp")
                                .then(Commands.literal("room")
                                        .then(Commands.argument("room", StringArgumentType.word())
                                                .suggests((context, suggestions) -> SharedSuggestionProvider.suggest(
                                                        rooms(runs, context.getSource()), suggestions))
                                                .executes(context -> teleport(context.getSource(), runs, combat,
                                                        StringArgumentType.getString(context, "room"), false))
                                                .then(Commands.literal("safe")
                                                        .executes(context -> teleport(context.getSource(), runs,
                                                                combat, StringArgumentType.getString(context, "room"),
                                                                true))))))
                        .then(Commands.literal("god")
                                .then(Commands.literal("on")
                                        .executes(context -> god(context.getSource(), runs, combat, true)))
                                .then(Commands.literal("off")
                                        .executes(context -> god(context.getSource(), runs, combat, false))))
                        .then(Commands.literal("clear")
                                .executes(context -> clear(context.getSource(), runs, combat, false))
                                .then(Commands.literal("all")
                                        .executes(context -> clear(context.getSource(), runs, combat, false)))
                                .then(Commands.literal("room")
                                        .executes(context -> clear(context.getSource(), runs, combat, true))))
                        .then(Commands.literal("spawn")
                                // Ennemi générique : spawn custom <id> [nombre] (clé custom:<id>).
                                .then(Commands.literal("custom")
                                        .then(Commands.argument("custom", ResourceLocationArgument.id())
                                                .suggests((context, suggestions) -> SharedSuggestionProvider
                                                        .suggestResource(com.arcadia.dungeon.ArcadiaDungeon
                                                                .customEnemies().ids(), suggestions))
                                                .executes(context -> spawn(context.getSource(), runs, combat, enemies,
                                                        EnemyKey.PREFIX + DungeonCommand.id(context, "custom"), 1))
                                                .then(Commands.argument("count", IntegerArgumentType.integer(1, MAX_SPAWN))
                                                        .executes(context -> spawn(context.getSource(), runs, combat,
                                                                enemies, EnemyKey.PREFIX + DungeonCommand.id(context, "custom"),
                                                                IntegerArgumentType.getInteger(context, "count"))))))
                                .then(Commands.argument("enemy", ResourceLocationArgument.id())
                                        .suggests((context, suggestions) ->
                                                SharedSuggestionProvider.suggestResource(enemies.ids(), suggestions))
                                        .executes(context -> spawn(context.getSource(), runs, combat, enemies,
                                                DungeonCommand.id(context, "enemy").toString(), 1))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, MAX_SPAWN))
                                                .executes(context -> spawn(context.getSource(), runs, combat, enemies,
                                                        DungeonCommand.id(context, "enemy").toString(),
                                                        IntegerArgumentType.getInteger(context, "count"))))))
                        .then(Commands.literal("boss")
                                .then(Commands.literal("intro")
                                        .executes(context -> boss(context.getSource(), runs, combat, "intro", 0)))
                                .then(Commands.literal("phase")
                                        .then(Commands.argument("phase", IntegerArgumentType.integer(1, 3))
                                                .executes(context -> boss(context.getSource(), runs, combat, "phase",
                                                        IntegerArgumentType.getInteger(context, "phase")))))
                                .then(Commands.literal("kill")
                                        .executes(context -> boss(context.getSource(), runs, combat, "kill", 0))))
                        .then(Commands.literal("state")
                                .executes(context -> state(context.getSource(), runs, combat)))));
    }

    // ---------------------------------------------------------------- commandes

    private static int teleport(CommandSourceStack source, RunManager runs, CombatTracker combat, String room,
                                boolean safe) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        String line = "tp room " + room + (safe ? " safe" : "");
        RunInstance run = run(source, runs, player, line);
        if (run == null) {
            return 0;
        }
        int index = roomIndex(run, combat, room);
        if (index < 0) {
            return refuse(source, player, line, "unknown_room", room);
        }
        BlockPos at = spot(run, index);
        // Option safe : renforts retirés et invulnérable 10 s, pour arriver au milieu d'une salle sans mourir.
        int cleared = 0;
        if (safe) {
            cleared = combat.debugClear(run, -1, mob -> -1);
            DebugGod.on(player, DebugGod.SAFE_TICKS);
        }
        runs.teleport(player, run.level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
                player.getYRot(), 0);
        String id = pieces(run).get(index).definition().id();
        // Salles sautées : la partie n'est plus une vraie partie.
        combat.debugTouched(run);
        log(player, line, "room=" + index + " piece=" + id + " forced=" + run.debugForced() + " cleared=" + cleared);
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("teleported", index, id), false);
        return 1;
    }

    private static int spawn(CommandSourceStack source, RunManager runs, CombatTracker combat,
                             DataRegistry<EnemyDefinition> enemies, String enemy, int count)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        String line = "spawn " + enemy + " " + count;
        RunInstance run = run(source, runs, player, line);
        if (run == null) {
            return 0;
        }
        // Clé d'ennemi : générique connu (custom:<id>), ou ennemi du mod réglé et enregistré.
        boolean known = EnemyKey.custom(enemy) ? EnemyKey.definition(enemy) != null
                : enemies.get(enemy).isPresent() && EntityType.byString(enemy).isPresent();
        if (!known) {
            return refuse(source, player, line, "unknown_enemy", enemy);
        }
        int wanted = Math.max(1, Math.min(MAX_SPAWN, count));
        int spawned = combat.spawnDebug(run, enemy, around(player), wanted);
        if (spawned <= 0) {
            return refuse(source, player, line, "spawn_failed", enemy);
        }
        combat.debugTouched(run);
        log(player, line, "spawned=" + spawned + " loot=" + com.arcadia.dungeon.server.ServerSettings.debugLoot());
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("spawned", spawned, enemy), false);
        return spawned;
    }

    private static int god(CommandSourceStack source, RunManager runs, CombatTracker combat, boolean on) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        String line = "god " + (on ? "on" : "off");
        RunInstance run = run(source, runs, player, line);
        if (run == null) {
            return 0;
        }
        if (on) {
            DebugGod.on(player, 0);
            combat.debugTouched(run);
            log(player, line, "ok");
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("god_on", "run"), false);
        } else {
            DebugGod.off(player);
            log(player, line, "ok");
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("god_off"), false);
        }
        return 1;
    }

    private static int clear(CommandSourceStack source, RunManager runs, CombatTracker combat, boolean here)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        String line = here ? "clear room" : "clear all";
        RunInstance run = run(source, runs, player, line);
        if (run == null) {
            return 0;
        }
        int room = here ? roomAt(run, player.blockPosition()) : -1;
        if (here && room < 0) {
            return refuse(source, player, line, "unknown_room", "-");
        }
        int removed = combat.debugClear(run, room, mob -> roomAt(run, mob.blockPosition()));
        log(player, line, "removed=" + removed);
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("cleared", removed), false);
        return 1;
    }

    private static int boss(CommandSourceStack source, RunManager runs, CombatTracker combat, String action, int phase)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        String line = "boss " + action + (action.equals("phase") ? " " + phase : "");
        RunInstance run = run(source, runs, player, line);
        if (run == null) {
            return 0;
        }
        if (combat.boss(run).isEmpty()) {
            return refuse(source, player, line, "no_boss");
        }
        switch (action) {
            case "intro" -> {
                if (!combat.debugBossIntro(run)) {
                    return refuse(source, player, line, "no_boss");
                }
                log(player, line, "ok");
                com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("boss_intro"), false);
            }
            case "phase" -> {
                int before = combat.bossPhase(run);
                int phases = combat.bossPhases(run);
                if (!combat.debugBossPhase(run, phase)) {
                    return refuse(source, player, line, "boss_phase_refused", phase, before, phases);
                }
                combat.debugTouched(run);
                log(player, line, "from=" + before);
                com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("boss_phase", phase, phases), false);
            }
            default -> {
                if (!combat.debugBossKill(run)) {
                    return refuse(source, player, line, "no_boss");
                }
                log(player, line, "ok loot=" + com.arcadia.dungeon.server.ServerSettings.debugLoot());
                com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("boss_killed"), false);
            }
        }
        return 1;
    }

    private static int state(CommandSourceStack source, RunManager runs, CombatTracker combat)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        RunInstance run = run(source, runs, player, "state");
        if (run == null) {
            return 0;
        }
        String line = stateLine(run, combat, player);
        log(player, "state", "ok");
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.literal(line), false);
        return 1;
    }

    // ---------------------------------------------------------------- lecture

    /**
     * État de la partie vu par un joueur, en une ligne JSON : donjon, seed, difficulté, acte et salle où il se tient
     * ({@code room} : -1 hors de toute pièce), phase du boss (0 tant qu'il n'est pas là) et ennemis vivants.
     */
    public static String stateLine(RunInstance run, CombatTracker combat, ServerPlayer player) {
        JsonObject out = new JsonObject();
        out.addProperty("dungeon", run.definition().id());
        out.addProperty("seed", Long.toString(run.run().seed()));
        Difficulty difficulty = run.definition().difficulty();
        JsonObject level = new JsonObject();
        level.addProperty("health", difficulty == null ? 1 : difficulty.health());
        level.addProperty("damage", difficulty == null ? 1 : difficulty.damage());
        level.addProperty("loot", difficulty == null ? 1 : difficulty.loot());
        out.add("difficulty", level);
        int room = roomAt(run, player.blockPosition());
        out.addProperty("act", actOf(run, room));
        out.addProperty("room", room);
        out.addProperty("room_id", room < 0 ? "" : pieces(run).get(room).definition().id());
        out.addProperty("rooms", pieces(run).size());
        out.addProperty("rooms_cleared", run.run().roomsCleared());
        out.addProperty("boss_room", combat.bossRoomIndex(run));
        out.addProperty("boss_phase", combat.bossPhase(run));
        out.addProperty("boss_phases", combat.bossPhases(run));
        out.addProperty("enemies", combat.liveEnemies(run));
        return out.toString();
    }

    /** Indice de la pièce qui contient ce point, -1 si aucune. */
    public static int roomAt(RunInstance run, BlockPos at) {
        PreparedDungeon dungeon = run.dungeon().orElse(null);
        BlockPos origin = run.origin().orElse(null);
        if (dungeon == null || origin == null) {
            return -1;
        }
        int count = dungeon.layout().pieces().size();
        for (int i = 0; i < count; i++) {
            if (dungeon.pieceBounds(origin, i).isInside(at)) {
                return i;
            }
        }
        return -1;
    }

    /** Acte d'une pièce, vide pour un kit sans acte ou hors de toute pièce. */
    public static String actOf(RunInstance run, int room) {
        List<PlacedPiece> pieces = pieces(run);
        if (room < 0 || room >= pieces.size()) {
            return "";
        }
        ActInfo info = pieces.get(room).definition().act();
        return info == null || info.act() == null ? "" : info.act();
    }

    /** Salle désignée par son indice, par l'identifiant de sa pièce (la première du plan) ou par {@code boss}. */
    public static int roomIndex(RunInstance run, CombatTracker combat, String room) {
        List<PlacedPiece> pieces = pieces(run);
        if (room.equals(BOSS_ROOM)) {
            return combat.bossRoomIndex(run);
        }
        if (room.chars().allMatch(Character::isDigit) && room.length() <= 4) {
            int index = Integer.parseInt(room);
            return index < pieces.size() ? index : -1;
        }
        for (int i = 0; i < pieces.size(); i++) {
            if (pieces.get(i).definition().id().equals(room)) {
                return i;
            }
        }
        return -1;
    }

    private static List<PlacedPiece> pieces(RunInstance run) {
        return run.dungeon().map(dungeon -> dungeon.layout().pieces()).orElse(List.of());
    }

    private static List<String> rooms(RunManager runs, CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        RunInstance run = player == null ? null : runs.runOf(player.getUUID()).orElse(null);
        if (run == null) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        out.add(BOSS_ROOM);
        List<PlacedPiece> pieces = pieces(run);
        for (int i = 0; i < pieces.size(); i++) {
            out.add(Integer.toString(i));
        }
        pieces.forEach(piece -> out.add(piece.definition().id()));
        return List.copyOf(out);
    }

    // ---------------------------------------------------------------- positions

    /**
     * Où poser le joueur dans une salle : le départ de la partie, le point du boss, un point d'apparition, sinon une
     * case libre au milieu de la pièce.
     */
    private static BlockPos spot(RunInstance run, int room) {
        BoundingBox box = run.dungeon().orElseThrow().pieceBounds(run.origin().orElseThrow(), room);
        BlockPos start = run.playerSpawn();
        if (box.isInside(start)) {
            return start;
        }
        BlockPos boss = run.markers().bossSpawn(room).orElse(null);
        if (boss != null) {
            return boss;
        }
        var points = run.markers().spawnPoints(room);
        if (!points.isEmpty()) {
            return points.getFirst().pos();
        }
        ServerLevel level = run.level().orElseThrow();
        BlockPos centre = box.getCenter();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int radius = 0; radius <= 3; radius++) {
            for (int y = box.minY() + 1; y < box.maxY(); y++) {
                at.set(centre.getX() + radius, y, centre.getZ());
                if (standable(level, at)) {
                    return at.immutable();
                }
                at.set(centre.getX(), y, centre.getZ() + radius);
                if (standable(level, at)) {
                    return at.immutable();
                }
            }
        }
        return new BlockPos(centre.getX(), box.minY() + 1, centre.getZ());
    }

    /** Cases libres autour du joueur pour les ennemis ; la sienne si rien d'autre ne convient. */
    private static List<BlockPos> around(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        List<BlockPos> out = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos at = feet.offset(dx, 0, dz);
                if ((dx != 0 || dz != 0) && Math.abs(dx) + Math.abs(dz) >= 2 && standable(level, at)) {
                    out.add(at);
                }
            }
        }
        return out.isEmpty() ? List.of(feet) : out;
    }

    /** Sol plein dessous, deux cases libres : sans charger de chunk. */
    private static boolean standable(ServerLevel level, BlockPos at) {
        if (!level.isLoaded(at)) {
            return false;
        }
        return level.getBlockState(at.below()).blocksMotion() && !level.getBlockState(at).blocksMotion()
                && level.getFluidState(at).isEmpty() && !level.getBlockState(at.above()).blocksMotion();
    }

    // ---------------------------------------------------------------- garde, journal

    /** La partie active où se tient l'appelant, ou {@code null} après un refus expliqué. */
    private static RunInstance run(CommandSourceStack source, RunManager runs, ServerPlayer player, String line) {
        RunInstance run = runs.runOf(player.getUUID()).orElse(null);
        if (run == null || run.phase() != RunPhase.ACTIVE || !run.hasEntered(player.getUUID())
                || !runs.isInside(player) || run.dungeon().isEmpty() || run.level().orElse(null) != player.level()) {
            refuse(source, player, line, "not_in_run");
            return null;
        }
        return run;
    }

    private static int refuse(CommandSourceStack source, ServerPlayer player, String line, String key, Object... args) {
        log(player, line, "refused=" + key);
        com.arcadia.dungeon.net.CommandReplies.fail(source, message(key, args));
        return 0;
    }

    /** Chaque usage est écrit dans le journal du serveur : qui, quoi, avec quel résultat. */
    private static void log(ServerPlayer player, String line, String result) {
        ArcadiaDungeon.LOGGER.info("debug_command player={} uuid={} command=\"{}\" {}",
                player.getGameProfile().getName(), player.getUUID(), line.toLowerCase(Locale.ROOT), result);
    }

    private static Component message(String key, Object... arguments) {
        return Component.translatable(ArcadiaDungeon.MOD_ID + ".command.debug." + key, arguments);
    }
}
