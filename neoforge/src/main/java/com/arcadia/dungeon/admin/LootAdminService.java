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
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.gear.ChestTables;
import com.arcadia.dungeon.net.LootAdminAction;
import com.arcadia.dungeon.net.LootAdminState;
import com.arcadia.dungeon.net.RateLimiter;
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

    private final ChestTables tables;
    private final DataRegistry<DungeonLoot> dungeonLoot;
    private final RateLimiter limiter = new RateLimiter(INTERVAL);
    private BiConsumer<ServerPlayer, CustomPacketPayload> send = (player, payload) -> {};
    private Predicate<ServerPlayer> mayAdmin = player -> player.hasPermissions(AdminService.PERMISSION);

    public LootAdminService(ChestTables tables, DataRegistry<DungeonLoot> dungeonLoot) {
        this.tables = tables;
        this.dungeonLoot = dungeonLoot;
    }

    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> sender, Predicate<ServerPlayer> permission) {
        this.send = sender == null ? (player, payload) -> {} : sender;
        this.mayAdmin = permission == null ? player -> player.hasPermissions(AdminService.PERMISSION) : permission;
    }

    public ChestTables tables() {
        return tables;
    }

    public void forget(UUID player) {
        limiter.forget(player);
    }

    public void clear() {
        limiter.clear();
    }

    /** Réponse et état renvoyés à l'opérateur ; {@code null} si refusé sans réponse (non-opérateur). */
    public LootAdminState onAction(ServerPlayer player, LootAdminAction action) {
        if (!mayAdmin.test(player)) {
            ArcadiaDungeon.LOGGER.warn("loot_admin event=denied player={} action={}", player.getUUID(),
                    action.action());
            return null;
        }
        LootAdminState state;
        if (!limiter.tryAcquire(player.getUUID(), player.server.getTickCount())) {
            state = state(LootAdminState.LIMITED, "", null);
        } else {
            state = dispatch(player, action);
        }
        send.accept(player, state);
        return state;
    }

    private LootAdminState dispatch(ServerPlayer player, LootAdminAction action) {
        MinecraftServer server = player.server;
        try {
            return switch (action.action()) {
                case LootAdminAction.REQUEST -> state(LootAdminState.NONE, "", null);
                case LootAdminAction.SAVE -> save(server, player, action);
                case LootAdminAction.DELETE -> change(server, player, "delete", id(action.id()), (next, id) -> {
                    if (id.equals(ChestTable.DEFAULT_ID)) {
                        throw new DataException("la table par défaut ne se supprime pas (Rendre le datapack la rétablit)");
                    }
                    next.remove(id, tables.registry().base(id).isPresent());
                });
                case LootAdminAction.RESTORE -> change(server, player, "restore", id(action.id()),
                        (next, id) -> next.restore(id));
                case LootAdminAction.SIMULATE -> simulate(action);
                case LootAdminAction.RELOAD -> {
                    List<String> problems = tables.load(server);
                    yield state(problems.isEmpty() ? LootAdminState.SAVED : LootAdminState.REFUSED,
                            String.join(" ; ", problems), null);
                }
                default -> state(LootAdminState.REFUSED, "demande inconnue", null);
            };
        } catch (DataException e) {
            ArcadiaDungeon.LOGGER.info("loot_admin event=refused player={} action={} reason={}", player.getUUID(),
                    action.action(), e.getMessage());
            return state(LootAdminState.REFUSED, clip(e.getMessage()), null);
        }
    }

    /** Identifiant saisi : {@code nom} seul devient {@code arcadia_dungeon:nom} ; borné et vérifié. */
    static String id(String raw) {
        String id = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
        if (!id.isEmpty() && id.indexOf(':') < 0) {
            id = ArcadiaDungeon.MOD_ID + ":" + id;
        }
        if (id.length() > MAX_ID || !Identifiers.isNamespaced(id)) {
            throw new DataException("identifiant invalide « " + clip(raw) + " » (lettres, chiffres, _ - . /)");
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
        return failed == null ? state(LootAdminState.SAVED, "", null) : state(LootAdminState.FAILED, clip(failed), null);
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
            return e.getMessage() == null ? "écriture impossible" : e.getMessage();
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
                    return "table trop longue";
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
                    return "table inconnue « " + id + " »";
                }
                if (id.equals(ChestTable.DEFAULT_ID)) {
                    return "la table par défaut ne se supprime pas";
                }
                return write(server, by, "delete", id, (next, key) -> next.remove(key,
                        tables.registry().base(key).isPresent()));
            }
            return write(server, by, "restore", id, (next, key) -> next.restore(key));
        } catch (DataException e) {
            return e.getMessage();
        }
    }

    private LootAdminState simulate(LootAdminAction action) {
        String id = id(action.id());
        ChestTable table = action.json().isBlank() ? tables.registry().get(id)
                .orElseThrow(() -> new DataException("table inconnue « " + id + " »"))
                : ChestTableJson.parse(id, action.json());
        if (action.style() < 0 || action.style() >= ChestStyle.values().length) {
            throw new DataException("allure hors bornes");
        }
        ChestStyle style = ChestStyle.values()[action.style()];
        if (action.depth() < 0 || action.depth() > ChestTable.MAX_DEPTH || action.players() < 1
                || action.players() > ChestTable.MAX_PLAYERS || action.count() < 1
                || action.count() > ChestTableRoller.MAX_SIMULATIONS) {
            throw new DataException("profondeur 0-" + ChestTable.MAX_DEPTH + ", joueurs 1-" + ChestTable.MAX_PLAYERS
                    + ", ouvertures 1-" + ChestTableRoller.MAX_SIMULATIONS);
        }
        LootTable dungeon = null;
        if (!action.dungeon().isBlank()) {
            dungeon = dungeonLoot.get(action.dungeon()).flatMap(loot -> loot.table(LootSource.CHEST))
                    .orElseThrow(() -> new DataException("donjon sans butin de coffre « " + clip(action.dungeon())
                            + " »"));
        }
        ChestTable.Context context = new ChestTable.Context(action.depth(), style, action.players());
        ChestTableRoller.Distribution d = ChestTableRoller.simulate(table, dungeon, context, action.count(),
                System.nanoTime(), tables.bases()::get, tables::slotBases, "arcadia_dungeon:guardian", 10);
        return state(LootAdminState.SIMULATED, "", LootAdminState.Simulation.of(id, style.ordinal(), action.depth(),
                action.players(), action.dungeon(), d));
    }

    /** État pour un opérateur : tables effectives et retirées (64 au plus), pièces, donjons. */
    public LootAdminState state(int answer, String message, LootAdminState.Simulation simulation) {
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
        return new LootAdminState(answer, clip(message), refs, gear, dungeons, simulation);
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= LootAdminState.MAX_MESSAGE - 1 ? text : text.substring(0,
                LootAdminState.MAX_MESSAGE - 2) + "…";
    }
}
