package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.ChestTableOverrides;
import com.arcadia.dungeon.core.gear.ChestTableRoller;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.LootSource;
import com.arcadia.dungeon.core.gear.LootTable;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.gear.ChestTables;
import com.arcadia.dungeon.net.LootAdminAction;
import com.arcadia.dungeon.net.LootAdminState;
import com.arcadia.dungeon.net.AdminReply;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.net.StatePart;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Écran Butin du menu d'administration (opérateurs, permission revérifiée à chaque demande) : tables de butin des
 * coffres créées, modifiées, supprimées ou rendues au datapack, sans JSON à la main ; simulateur « ouvrir N fois ».
 * Chaque table passe par la même lecture stricte que le datapack, puis par les registres (objets, pièces) ; écrite dans
 * la configuration du monde ({@link ChestTables}) puis appliquée tout de suite. Une demande tous les
 * {@value #INTERVAL} ticks par joueur.
 */
public final class LootAdminService {

    public static final int INTERVAL = 4;
    /** Longueur d'un identifiant de table au plus. */
    public static final int MAX_ID = 64;

    /** Une simulation au plus toutes les {@value} ticks par opérateur. */
    public static final int SIMULATE_INTERVAL = 20;

    private final ChestTables tables;
    private final DataRegistry<DungeonLoot> dungeonLoot;
    private final PacketGuard guard = new PacketGuard("loot_admin", INTERVAL);
    private final RateLimiter simulations = new RateLimiter(SIMULATE_INTERVAL);
    private final LootSimulator simulator = new LootSimulator();
    private BiConsumer<ServerPlayer, CustomPacketPayload> send = (player, payload) -> {};
    private Predicate<ServerPlayer> mayAdmin = com.arcadia.dungeon.server.ModPermissions.player(com.arcadia.dungeon.server.ModPermissions.ADMIN);

    public LootAdminService(ChestTables tables, DataRegistry<DungeonLoot> dungeonLoot) {
        this.tables = tables;
        this.dungeonLoot = dungeonLoot;
    }

    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> sender, Predicate<ServerPlayer> permission) {
        this.send = sender == null ? (player, payload) -> {} : sender;
        this.mayAdmin = permission == null ? com.arcadia.dungeon.server.ModPermissions.player(com.arcadia.dungeon.server.ModPermissions.ADMIN) : permission;
    }

    public ChestTables tables() {
        return tables;
    }

    public void forget(UUID player) {
        guard.forget(player);
        simulations.forget(player);
    }

    public void clear() {
        guard.clear();
        simulations.clear();
        simulator.clear();
    }

    public LootSimulator simulator() {
        return simulator;
    }

    /**
     * Fréquence, permission, puis action. Renvoie ce qui est parti vers l'opérateur : l'état complet après une
     * réussite, une réponse courte (listes vides ici, gardées par le client) pour un refus ou une simulation ;
     * {@code null} si rien n'est parti (non-opérateur, aucun log par paquet). Limitée : rien n'est envoyé.
     */
    public LootAdminState onAction(ServerPlayer player, LootAdminAction action) {
        switch (guard.check(player, mayAdmin)) {
            case DENIED -> {
                return null;
            }
            case LIMITED -> {
                return light(LootAdminState.LIMITED, "", null);
            }
            case PASS -> { }
        }
        LootAdminState state = dispatch(player, action);
        if (state == null) {
            return null;
        }
        if (state.tables() == NO_TABLES) {
            send.accept(player, new AdminReply(StatePart.LOOT, state.answer(), state.message(), state.simulation()));
        } else {
            send.accept(player, state);
        }
        return state;
    }

    /** Marque des réponses courtes (comparée par identité). */
    private static final List<LootAdminState.TableRef> NO_TABLES = java.util.Collections.unmodifiableList(
            new ArrayList<>());

    private static LootAdminState light(int answer, String message, LootAdminState.Simulation simulation) {
        return new LootAdminState(answer, clip(message), NO_TABLES, List.of(), List.of(), simulation);
    }

    private LootAdminState dispatch(ServerPlayer player, LootAdminAction action) {
        MinecraftServer server = player.server;
        try {
            return switch (action.action()) {
                case LootAdminAction.REQUEST -> state(LootAdminState.NONE, "", null);
                case LootAdminAction.SAVE -> save(server, player, action);
                case LootAdminAction.DELETE -> change(server, player, "delete", id(action.id()), (next, id) -> {
                    if (id.equals(ChestTable.DEFAULT_ID)) {
                        throw new DataException(Problem.of("loot_default_locked_hint"));
                    }
                    next.remove(id, tables.registry().base(id).isPresent());
                });
                case LootAdminAction.RESTORE -> change(server, player, "restore", id(action.id()),
                        (next, id) -> next.restore(id));
                case LootAdminAction.SIMULATE -> simulate(player, action);
                case LootAdminAction.RELOAD -> {
                    // Une écriture encore en attente passe d'abord : le fichier relu est le dernier enregistré.
                    com.arcadia.dungeon.archive.DeferredFiles.flush();
                    List<String> problems = tables.load(server);
                    yield state(problems.isEmpty() ? LootAdminState.SAVED : LootAdminState.REFUSED,
                            String.join(" ; ", problems), null);
                }
                default -> light(LootAdminState.REFUSED, Problem.of("loot_request_unknown"), null);
            };
        } catch (DataException e) {
            ArcadiaDungeon.LOGGER.debug("loot_admin event=refused player={} action={} reason={}", player.getUUID(),
                    action.action(), e.getMessage());
            return light(LootAdminState.REFUSED, clip(e.getMessage()), null);
        }
    }

    /** Identifiant saisi : {@code nom} seul devient {@code arcadia_dungeon:nom} ; borné et vérifié. */
    static String id(String raw) {
        String id = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
        if (!id.isEmpty() && id.indexOf(':') < 0) {
            id = ArcadiaDungeon.MOD_ID + ":" + id;
        }
        if (id.length() > MAX_ID || !Identifiers.isNamespaced(id)) {
            throw new DataException(Problem.of("loot_id_invalid", clip(raw)));
        }
        return id;
    }

    private LootAdminState save(MinecraftServer server, ServerPlayer player, LootAdminAction action) {
        String id = id(action.id());
        ChestTable table = ChestTableJson.parse(id, action.json());
        List<String> problems = tables.problems(table);
        if (!problems.isEmpty()) {
            throw new DataException(String.join(" ; ", problems));
        }
        return change(server, player, "save", id, (next, key) -> next.put(table));
    }

    private interface Change {
        void apply(ChestTableOverrides next, String id);
    }

    private LootAdminState change(MinecraftServer server, ServerPlayer player, String what, String id, Change change) {
        String failed = write(server, player.getGameProfile().getName(), what, id, change);
        return failed == null ? state(LootAdminState.SAVED, "", null) : light(LootAdminState.FAILED, failed, null);
    }

    /** Écrit puis applique ; {@code null} si fait, sinon l'erreur d'écriture. Gardé dans l'historique. */
    private String write(MinecraftServer server, String by, String what, String id, Change change) {
        ChestTableOverrides next = tables.current().copy();
        change.apply(next, id);
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(
                com.arcadia.dungeon.archive.ChangeLog.LOOT, id);
        try {
            tables.save(server, next);
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("loot_admin event=write_failed file={} : {}", ChestTables.path(server),
                    e.getMessage());
            return e.getMessage() == null ? Problem.of("admin_write_failed") : e.getMessage();
        }
        pending.done(server, by, what);
        ArcadiaDungeon.LOGGER.info("loot_admin event={} by={} table={}", what, by, id);
        return null;
    }

    /**
     * Met une table dans l'état voulu (import, annulation) : {@code json} écrit la table (mêmes contrôles que le menu),
     * {@code removed} la retire, ni l'un ni l'autre rend celle du datapack. {@code null} si fait, sinon la raison.
     */
    public String setTable(MinecraftServer server, String rawId, String json, boolean removed, String by) {
        try {
            String id = id(rawId);
            if (json != null) {
                if (json.length() > ChestTableJson.MAX_JSON) {
                    return Problem.of("loot_table_too_long");
                }
                ChestTable table = ChestTableJson.parse(id, json);
                List<String> problems = tables.problems(table);
                if (!problems.isEmpty()) {
                    return String.join(" ; ", problems);
                }
                return write(server, by, "save", id, (next, key) -> next.put(table));
            }
            if (removed) {
                if (tables.registry().base(id).isEmpty() && !tables.current().tables().containsKey(id)) {
                    return Problem.of("loot_table_unknown", id);
                }
                if (id.equals(ChestTable.DEFAULT_ID)) {
                    return Problem.of("loot_default_locked");
                }
                return write(server, by, "delete", id, (next, key) -> next.remove(key,
                        tables.registry().base(key).isPresent()));
            }
            return write(server, by, "restore", id, (next, key) -> next.restore(key));
        } catch (DataException e) {
            return e.getMessage();
        }
    }

    /**
     * Simulation : limiteur propre ({@value #SIMULATE_INTERVAL} ticks), résultat en cache rendu tout de suite, sinon
     * calcul hors du thread serveur ; la réponse part quand il est fini. Renvoie la réponse immédiate.
     */
    private LootAdminState simulate(ServerPlayer player, LootAdminAction action) {
        String id = id(action.id());
        LootSimulator.Key key = new LootSimulator.Key(id, action.json(), action.style(), action.depth(),
                action.players(), action.dungeon(), action.count(), tables.registry().revision(),
                tables.bases().revision(), dungeonLoot.revision());
        LootAdminState.Simulation known = simulator.cached(key);
        if (known != null) {
            return light(LootAdminState.SIMULATED, "", known);
        }
        if (simulator.busy(player.getUUID())
                || !simulations.tryAcquire(player.getUUID(), player.server.getTickCount())) {
            return light(LootAdminState.LIMITED, "", null);
        }
        Prepared prepared = prepare(id, action);
        simulator.start(player.server, player.getUUID(), key, prepared.table(), prepared.dungeon(), prepared.context(),
                tables.bases().all(), simulation -> {
                    if (!player.hasDisconnected()) {
                        send.accept(player, new AdminReply(StatePart.LOOT, LootAdminState.SIMULATED, "", simulation));
                    }
                });
        // Rien à renvoyer tout de suite : le résultat suit.
        return null;
    }

    private record Prepared(ChestTable table, LootTable dungeon, ChestTable.Context context) {}

    private Prepared prepare(String id, LootAdminAction action) {
        ChestTable table = action.json().isBlank() ? tables.registry().get(id)
                .orElseThrow(() -> new DataException(Problem.of("loot_table_unknown", id)))
                : ChestTableJson.parse(id, action.json());
        if (action.style() < 0 || action.style() >= ChestStyle.values().length) {
            throw new DataException(Problem.of("loot_style_range"));
        }
        ChestStyle style = ChestStyle.values()[action.style()];
        if (action.depth() < 0 || action.depth() > ChestTable.MAX_DEPTH || action.players() < 1
                || action.players() > ChestTable.MAX_PLAYERS || action.count() < 1
                || action.count() > ChestTableRoller.MAX_SIMULATIONS) {
            throw new DataException(Problem.of("loot_sim_range", ChestTable.MAX_DEPTH, ChestTable.MAX_PLAYERS,
                    ChestTableRoller.MAX_SIMULATIONS));
        }
        LootTable dungeon = null;
        if (!action.dungeon().isBlank()) {
            dungeon = dungeonLoot.get(action.dungeon()).flatMap(loot -> loot.table(LootSource.CHEST))
                    .orElseThrow(() -> new DataException(Problem.of("loot_dungeon_no_chest",
                            clip(action.dungeon()))));
        }
        return new Prepared(table, dungeon, new ChestTable.Context(action.depth(), style, action.players()));
    }

    /** Listes de l'état, gardées tant que tables, configuration du monde, modèles et donjons ne changent pas. */
    private record Lists(Object tables, ChestTableOverrides world, Object bases, Object dungeons,
                         List<LootAdminState.TableRef> refs, List<LootAdminState.GearRef> gear,
                         List<String> dungeonIds) {}

    private Lists lists;

    /** État pour un opérateur : tables effectives et retirées (64 au plus), pièces, donjons. */
    public LootAdminState state(int answer, String message, LootAdminState.Simulation simulation) {
        Lists last = lists;
        if (last == null || last.tables() != tables.registry().revision() || last.world() != tables.current()
                || last.bases() != tables.bases().revision() || last.dungeons() != dungeonLoot.revision()) {
            last = buildLists();
            lists = last;
        }
        return new LootAdminState(answer, clip(message), last.refs(), last.gear(), last.dungeonIds(), simulation);
    }

    private Lists buildLists() {
        Object tablesRev = tables.registry().revision();
        Object basesRev = tables.bases().revision();
        Object dungeonsRev = dungeonLoot.revision();
        List<LootAdminState.TableRef> refs = new ArrayList<>();
        ChestTableOverrides world = tables.current();
        Set<String> ids = new TreeSet<>();
        tables.registry().ids().forEach(id -> ids.add(id.toString()));
        ids.addAll(world.removed());
        for (String id : ids) {
            if (refs.size() >= com.arcadia.dungeon.net.Wire.MAX_LIST) {
                break;
            }
            boolean inPack = tables.registry().base(id).isPresent();
            ChestTable table = world.removed().contains(id) ? tables.registry().base(id).orElse(null)
                    : tables.registry().get(id).orElse(null);
            if (table == null) {
                continue;
            }
            int source = world.removed().contains(id) ? LootAdminState.REMOVED
                    : world.tables().containsKey(id) ? (inPack ? LootAdminState.MODIFIED : LootAdminState.WORLD)
                    : LootAdminState.PACK;
            String json = ChestTableJson.compact(table);
            if (json.length() <= ChestTableJson.MAX_JSON) {
                refs.add(new LootAdminState.TableRef(id, source, json));
            }
        }
        List<LootAdminState.GearRef> gear = new ArrayList<>();
        for (GearBase base : tables.bases().all()) {
            if (gear.size() < com.arcadia.dungeon.net.Wire.MAX_LIST) {
                gear.add(new LootAdminState.GearRef(base.id(), base.slot().ordinal()));
            }
        }
        List<String> dungeons = new ArrayList<>();
        for (ResourceLocation id : dungeonLoot.ids()) {
            if (dungeons.size() < com.arcadia.dungeon.net.Wire.MAX_LIST) {
                dungeons.add(id.toString());
            }
        }
        return new Lists(tablesRev, world, basesRev, dungeonsRev, List.copyOf(refs), List.copyOf(gear),
                List.copyOf(dungeons));
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= LootAdminState.MAX_MESSAGE - 1 ? text : text.substring(0,
                LootAdminState.MAX_MESSAGE - 2) + "…";
    }
}
