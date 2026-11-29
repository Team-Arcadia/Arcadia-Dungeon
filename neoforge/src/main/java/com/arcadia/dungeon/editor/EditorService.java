package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.Doors;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.KitManifest;
import com.arcadia.dungeon.core.kit.KitParser;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.core.kit.marker.MarkerWriter;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.EditorState;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.ReturnPoint;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Éditeur de salles, côté serveur : sessions d'édition, marqueurs, enregistrement. Ne dépend pas
 * d'ArcadiaBuild : l'intégration ({@code integration.arcadiabuild}) et la commande {@code editor} ne
 * font qu'appeler {@link #onToolUse}, {@link #onRequest} et {@link #openWorkshop}.
 *
 * <p>Atelier : la pièce est posée dans la dimension des donjons, à {@code z = }{@value #WORKSHOP_Z},
 * loin des instances (alignées sur {@code z = 0}), un emplacement de {@value #WORKSHOP_SPACING} blocs
 * par session. Chaque action est revalidée : opérateur, session ouverte, valeurs bornées, fréquence.</p>
 */
public final class EditorService {

    public static final int WORKSHOP_Z = -65_536;
    public static final int WORKSHOP_Y = 64;
    public static final int WORKSHOP_SPACING = 256;
    public static final int MAX_SESSIONS = 16;
    public static final int MAX_MARKERS = 128;
    public static final int MAX_PARAMS_TEXT = 4096;
    /** Intervalles minimaux entre deux messages d'un joueur, en ticks. */
    public static final int ACTION_INTERVAL = 2;
    public static final int HEAVY_INTERVAL = 20;
    public static final int REQUEST_INTERVAL = 10;

    /** Opérations reçues par {@link #onToolUse}. */
    public static final String OP_OPEN = "open";
    public static final String OP_CLOSE = "close";
    public static final String OP_SAVE = "save";
    public static final String OP_MARKER = "marker";
    public static final String OP_LINK = "link";
    public static final String OP_REMOVE = "remove";
    public static final String OP_MOVE = "move";
    /** Change de pièce sans quitter l'atelier : {@code kit}, {@code piece}, {@code discard} pour abandonner les modifications. */
    public static final String OP_SWITCH = "switch";
    /** Kit ouvert quand le client n'en nomme aucun (entrée dans le mode sans pièce). */
    public static final ResourceLocation DEFAULT_KIT = ArcadiaDungeon.id("test");

    public record Result(EditorAnswer answer, String detail) {
        static Result of(EditorAnswer answer) {
            return new Result(answer, "");
        }

        public boolean ok() {
            return answer.ok();
        }
    }

    private final KitRegistry kits;
    private final BiConsumer<ServerPlayer, CustomPacketPayload> sink;
    private final Map<UUID, EditorSession> sessions = new HashMap<>();
    private final RateLimiter actions = new RateLimiter(ACTION_INTERVAL);
    private final RateLimiter heavy = new RateLimiter(HEAVY_INTERVAL);
    private final RateLimiter requests = new RateLimiter(REQUEST_INTERVAL);
    private Function<MinecraftServer, Path> packRoot =
            server -> server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(KitPack.FOLDER);
    private boolean installTemplates = true;
    private Predicate<ServerPlayer> mayEdit = player -> player.hasPermissions(2);

    public EditorService(KitRegistry kits, BiConsumer<ServerPlayer, CustomPacketPayload> sink) {
        this.kits = kits;
        this.sink = sink;
    }

    // ---------------------------------------------------------------- réglages (tests)

    /** Dossier du datapack écrit ; les tests écrivent ailleurs que dans le monde. */
    public EditorService packRoot(Function<MinecraftServer, Path> root) {
        this.packRoot = root;
        return this;
    }

    /** Faux : la structure enregistrée n'est pas remise dans le cache du serveur (tests en parallèle). */
    public EditorService installTemplates(boolean install) {
        this.installTemplates = install;
        return this;
    }

    /** Joueur connecté d'une session (GameTests : leurs faux joueurs, absents de la liste des joueurs). */
    private BiFunction<MinecraftServer, UUID, ServerPlayer> players = (server, id) -> server.getPlayerList().getPlayer(id);

    public EditorService players(BiFunction<MinecraftServer, UUID, ServerPlayer> lookup) {
        this.players = lookup;
        return this;
    }

    public EditorService mayEdit(Predicate<ServerPlayer> rule) {
        this.mayEdit = rule;
        return this;
    }

    public Optional<EditorSession> session(UUID player) {
        return Optional.ofNullable(sessions.get(player));
    }

    public Path packRoot(MinecraftServer server) {
        return packRoot.apply(server);
    }

    // ---------------------------------------------------------------- messages entrants

    /**
     * Une action d'éditeur (outil d'ArcadiaBuild ou fenêtre). Les paramètres viennent du client :
     * tout est revalidé. L'état est renvoyé au client dans tous les cas.
     */
    public Result onToolUse(ServerPlayer player, String op, BlockPos pos, CompoundTag params) {
        if (!mayEdit.test(player)) {
            return Result.of(EditorAnswer.NOT_ALLOWED);
        }
        boolean heavyOp = OP_OPEN.equals(op) || OP_CLOSE.equals(op) || OP_SAVE.equals(op) || OP_SWITCH.equals(op);
        RateLimiter limiter = heavyOp ? heavy : actions;
        if (!limiter.tryAcquire(player.getUUID(), player.serverLevel().getGameTime())) {
            return reply(player, Result.of(EditorAnswer.RATE_LIMITED));
        }
        Result result = switch (op) {
            case OP_OPEN -> openWorkshop(player, kitOrDefault(text(params, "kit", 128)), text(params, "piece", 64));
            case OP_SWITCH -> switchPiece(player, kitOrDefault(text(params, "kit", 128)), text(params, "piece", 64),
                    params.getBoolean("discard"));
            case OP_CLOSE -> close(player);
            case OP_SAVE -> save(player, params.getBoolean("export"));
            case OP_MARKER -> placeMarker(player, params, pos,
                    params.contains("max", Tag.TAG_INT_ARRAY) ? blockPos(params.getIntArray("max")) : null,
                    params.getBoolean("keep_pos"));
            case OP_LINK -> link(player, text(params, "from", 32), text(params, "to", 32));
            case OP_REMOVE -> remove(player, text(params, "id", 32), pos);
            case OP_MOVE -> move(player, text(params, "id", 32), pos);
            default -> Result.of(EditorAnswer.BAD_REQUEST);
        };
        return reply(player, result);
    }

    /** Le client demande l'état et la liste des pièces. */
    public boolean onRequest(ServerPlayer player) {
        if (!mayEdit.test(player) || !requests.tryAcquire(player.getUUID(), player.serverLevel().getGameTime())) {
            return false;
        }
        sink.accept(player, state(player, Result.of(EditorAnswer.UPDATED), true));
        return true;
    }

    public void onLogout(UUID player) {
        EditorSession session = sessions.remove(player);
        if (session != null) {
            clearWorkshop(session);
        }
        actions.forget(player);
        heavy.forget(player);
        requests.forget(player);
    }

    /** Arrêt du serveur : les blocs restent, la prochaine ouverture nettoie l'emplacement. */
    public void clear() {
        sessions.clear();
        actions.clear();
        heavy.clear();
        requests.clear();
    }

    // ---------------------------------------------------------------- sessions

    /** Ouvre la pièce dans l'atelier de la dimension des donjons et y mène le joueur. */
    public Result openWorkshop(ServerPlayer player, ResourceLocation kitId, String pieceId) {
        if (!mayEdit.test(player)) {
            return Result.of(EditorAnswer.NOT_ALLOWED);
        }
        ServerLevel level = player.server.getLevel(DungeonDimension.KEY);
        if (level == null) {
            return Result.of(EditorAnswer.NO_DIMENSION);
        }
        Set<Integer> used = new HashSet<>();
        sessions.values().forEach(s -> used.add(s.slot()));
        int slot = 0;
        while (used.contains(slot)) {
            slot++;
        }
        if (slot >= MAX_SESSIONS) {
            return Result.of(EditorAnswer.WORKSHOP_FULL);
        }
        Result result = open(player, level, new BlockPos(slot * WORKSHOP_SPACING, WORKSHOP_Y, WORKSHOP_Z),
                kitId, pieceId, slot);
        if (result.ok()) {
            EditorSession session = sessions.get(player.getUUID());
            ReturnPoint.remember(player);
            BlockPos at = entrance(session);
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), player.getXRot());
        }
        return result;
    }

    /**
     * Pose la pièce en {@code origin} et ouvre la session. Les GameTests l'appellent directement,
     * dans leur propre monde.
     *
     * @param slot emplacement de l'atelier, -1 hors atelier
     */
    public Result open(ServerPlayer player, ServerLevel level, BlockPos origin, ResourceLocation kitId,
                       String pieceId, int slot) {
        if (!mayEdit.test(player)) {
            return Result.of(EditorAnswer.NOT_ALLOWED);
        }
        if (sessions.containsKey(player.getUUID())) {
            return Result.of(EditorAnswer.ALREADY_EDITING);
        }
        Kit kit = kitId == null ? null : kits.get(kitId).orElse(null);
        if (kit == null) {
            return new Result(EditorAnswer.UNKNOWN_KIT, String.valueOf(kitId));
        }
        PieceDefinition piece = pieceId == null || pieceId.isEmpty()
                ? kit.pieces().stream().findFirst().orElse(null)
                : kit.pieces().stream().filter(p -> p.id().equals(pieceId)).findFirst().orElse(null);
        if (piece == null) {
            return new Result(EditorAnswer.UNKNOWN_PIECE, String.valueOf(pieceId));
        }
        String key = EditorSession.key(kitId, piece.id());
        if (sessions.values().stream().anyMatch(s -> s.key().equals(key))) {
            return Result.of(EditorAnswer.PIECE_BUSY);
        }
        ResourceLocation structure = ResourceLocation.tryParse(piece.structure());
        StructureTemplate template = structure == null
                ? null : level.getServer().getStructureManager().get(structure).orElse(null);
        if (template == null) {
            return new Result(EditorAnswer.NO_STRUCTURE, piece.structure());
        }
        Vec3i size = new Vec3i(piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks());
        if (!template.getSize().equals(size)) {
            return new Result(EditorAnswer.NO_STRUCTURE, piece.structure() + " mesure "
                    + template.getSize().toShortString() + " au lieu de " + size.toShortString());
        }
        EditorSession session = new EditorSession(player.getUUID(), kitId, kit.version(), piece, level, origin, slot);
        InstanceChunks.force(level, margin(session));
        fill(level, margin(session), Blocks.AIR.defaultBlockState());
        template.placeInWorld(level, origin, origin, new StructurePlaceSettings(), RandomSource.create(0),
                Block.UPDATE_CLIENTS);
        sessions.put(player.getUUID(), session);
        ArcadiaDungeon.LOGGER.info("Éditeur : {} ouvre {} {} en {}", player.getScoreboardName(), kitId, pieceId,
                origin.toShortString());
        return Result.of(EditorAnswer.OPENED);
    }

    /**
     * Ferme la pièce en cours et ouvre l'autre dans l'atelier, sans ramener le joueur à son point de
     * retour. Refusé si la pièce en cours a des modifications non enregistrées, sauf avec {@code discard}.
     */
    public Result switchPiece(ServerPlayer player, ResourceLocation kitId, String pieceId, boolean discard) {
        if (!mayEdit.test(player)) {
            return Result.of(EditorAnswer.NOT_ALLOWED);
        }
        EditorSession current = sessions.get(player.getUUID());
        if (current == null) {
            return openWorkshop(player, kitId, pieceId);
        }
        if (current.kit().equals(kitId) && current.piece().id().equals(pieceId)) {
            return Result.of(EditorAnswer.UPDATED);
        }
        if (current.dirty() && !discard) {
            return Result.of(EditorAnswer.UNSAVED);
        }
        Kit kit = kitId == null ? null : kits.get(kitId).orElse(null);
        if (kit == null) {
            return new Result(EditorAnswer.UNKNOWN_KIT, String.valueOf(kitId));
        }
        if (kit.pieces().stream().noneMatch(p -> p.id().equals(pieceId))) {
            return new Result(EditorAnswer.UNKNOWN_PIECE, String.valueOf(pieceId));
        }
        String key = EditorSession.key(kitId, pieceId);
        if (sessions.values().stream().anyMatch(s -> s != current && s.key().equals(key))) {
            return Result.of(EditorAnswer.PIECE_BUSY);
        }
        sessions.remove(player.getUUID());
        clearWorkshop(current);
        if (current.slot() < 0) {
            return open(player, current.level(), current.origin(), kitId, pieceId, -1);
        }
        Result opened = openWorkshop(player, kitId, pieceId);
        if (!opened.ok() && player.level() == current.level()) {
            ReturnPoint.sendBack(player);
        }
        return opened;
    }

    /** Une modification de blocs (outils d'ArcadiaBuild, pose ou casse à la main) : les sessions touchées ont des modifications non enregistrées. */
    public void onBlocksChanged(ServerLevel level, BoundingBox changed) {
        for (Map.Entry<UUID, EditorSession> entry : sessions.entrySet()) {
            EditorSession session = entry.getValue();
            if (session.level() == level && session.box().intersects(changed) && !session.dirty()) {
                session.edited();
                ServerPlayer player = players.apply(level.getServer(), entry.getKey());
                if (player != null) {
                    sink.accept(player, state(player, Result.of(EditorAnswer.UPDATED), false));
                }
            }
        }
    }

    private static ResourceLocation kitOrDefault(String text) {
        return text == null || text.isEmpty() ? DEFAULT_KIT : ResourceLocation.tryParse(text);
    }

    /** Retire la pièce de l'atelier ; ce qui n'a pas été enregistré est perdu. */
    public Result close(ServerPlayer player) {
        EditorSession session = sessions.remove(player.getUUID());
        if (session == null) {
            return Result.of(EditorAnswer.NO_SESSION);
        }
        clearWorkshop(session);
        if (session.slot() >= 0 && player.level() == session.level()) {
            ReturnPoint.sendBack(player);
        }
        return Result.of(EditorAnswer.CLOSED);
    }

    private void clearWorkshop(EditorSession session) {
        fill(session.level(), margin(session), Blocks.AIR.defaultBlockState());
        InstanceChunks.release(session.level(), margin(session));
    }

    // ---------------------------------------------------------------- marqueurs

    /**
     * Pose ou remplace (même {@code id}) un marqueur. {@code params} : {@code id}, {@code type},
     * {@code facing} (facultatif), {@code params} (objet JSON en texte, facultatif) ; {@code keep_pos}
     * garde la place du marqueur existant. Les liens du marqueur remplacé sont gardés.
     *
     * @param worldMin bloc visé (coin minimal)
     * @param worldMax coin opposé d'une zone, {@code null} pour un point
     */
    public Result placeMarker(ServerPlayer player, CompoundTag params, BlockPos worldMin, BlockPos worldMax,
                              boolean keepPos) {
        EditorSession session = sessions.get(player.getUUID());
        if (session == null) {
            return Result.of(EditorAnswer.NO_SESSION);
        }
        String id = text(params, "id", 32);
        MarkerType type = type(text(params, "type", 32));
        String facing = text(params, "facing", 8);
        String paramText = params.contains("params", Tag.TAG_STRING) ? params.getString("params") : "";
        if (id.isEmpty() || type == null || paramText.length() > MAX_PARAMS_TEXT) {
            return new Result(EditorAnswer.BAD_REQUEST, id.isEmpty() ? "id" : type == null ? "type" : "params");
        }
        List<Marker> markers = session.editableMarkers();
        int index = indexOf(markers, id);
        Marker existing = index < 0 ? null : markers.get(index);
        BlockPoint min;
        BlockPoint max;
        if (keepPos) {
            if (existing == null) {
                return new Result(EditorAnswer.UNKNOWN_MARKER, id);
            }
            min = existing.min();
            max = type.allowsBox() ? existing.max() : existing.min();
        } else {
            if (worldMin == null) {
                return new Result(EditorAnswer.BAD_REQUEST, "pos");
            }
            BlockPoint a = session.local(worldMin);
            BlockPoint b = worldMax == null || !type.allowsBox() ? a : session.local(worldMax);
            min = new BlockPoint(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()));
            max = new BlockPoint(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));
            if (!session.inside(min) || !session.inside(max)) {
                return Result.of(EditorAnswer.OUTSIDE);
            }
        }
        if (existing == null && markers.size() >= MAX_MARKERS) {
            return Result.of(EditorAnswer.TOO_MANY_MARKERS);
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("type", type.id());
        if (min.equals(max)) {
            json.add("pos", point(min));
        } else {
            JsonObject box = new JsonObject();
            box.add("min", point(min));
            box.add("max", point(max));
            json.add("box", box);
        }
        if (!facing.isEmpty()) {
            json.addProperty("facing", facing);
        }
        if (!paramText.isBlank()) {
            try {
                JsonElement values = JsonParser.parseString(paramText);
                json.add("params", values);
            } catch (JsonParseException e) {
                return new Result(EditorAnswer.INVALID_MARKER, "params illisibles : " + e.getMessage());
            }
        }
        if (existing != null && !existing.links().isEmpty()) {
            JsonArray links = new JsonArray();
            existing.links().forEach(links::add);
            json.add("links", links);
        }
        JsonArray array = new JsonArray();
        array.add(json);
        Marker marker;
        try {
            marker = MarkerParser.parse(array, session.piece().id()).getFirst();
        } catch (KitException e) {
            return new Result(EditorAnswer.INVALID_MARKER, e.getMessage());
        }
        if (index < 0) {
            markers.add(marker);
        } else {
            markers.set(index, marker);
        }
        session.edited();
        return Result.of(EditorAnswer.UPDATED);
    }

    /** Retire le marqueur {@code id}, ou à défaut le plus petit qui contient {@code worldPos} ; les liens vers lui partent avec. */
    public Result remove(ServerPlayer player, String id, BlockPos worldPos) {
        EditorSession session = sessions.get(player.getUUID());
        if (session == null) {
            return Result.of(EditorAnswer.NO_SESSION);
        }
        List<Marker> markers = session.editableMarkers();
        int index = id == null || id.isEmpty() ? at(session, worldPos) : indexOf(markers, id);
        if (index < 0) {
            return new Result(EditorAnswer.UNKNOWN_MARKER, id == null ? "" : id);
        }
        Marker removed = markers.remove(index);
        for (int i = 0; i < markers.size(); i++) {
            Marker m = markers.get(i);
            if (m.links().contains(removed.id())) {
                List<String> links = new ArrayList<>(m.links());
                links.remove(removed.id());
                markers.set(i, withLinks(m, links));
            }
        }
        session.edited();
        return Result.of(EditorAnswer.UPDATED);
    }

    /**
     * Lie {@code from} à {@code to}, ou retire ce lien s'il existe. Si seul le sens inverse est permis
     * (porte puis levier), le lien est posé dans ce sens.
     */
    public Result link(ServerPlayer player, String from, String to) {
        EditorSession session = sessions.get(player.getUUID());
        if (session == null) {
            return Result.of(EditorAnswer.NO_SESSION);
        }
        List<Marker> markers = session.editableMarkers();
        int a = indexOf(markers, from);
        int b = indexOf(markers, to);
        if (a < 0 || b < 0) {
            return new Result(EditorAnswer.UNKNOWN_MARKER, a < 0 ? from : to);
        }
        if (a == b) {
            return new Result(EditorAnswer.LINK_REFUSED, "un marqueur ne peut pas se lier à lui-même");
        }
        Marker source = markers.get(a);
        Marker target = markers.get(b);
        if (source.links().contains(target.id())) {
            List<String> links = new ArrayList<>(source.links());
            links.remove(target.id());
            markers.set(a, withLinks(source, links));
            session.edited();
            return Result.of(EditorAnswer.UPDATED);
        }
        if (!source.type().canLink(target.type())) {
            if (target.type().canLink(source.type()) && !target.links().contains(source.id())) {
                int swap = a;
                a = b;
                b = swap;
                source = markers.get(a);
                target = markers.get(b);
            } else {
                return new Result(EditorAnswer.LINK_REFUSED, source.type().id() + " ne peut pas se lier à "
                        + target.type().id());
            }
        }
        List<String> links = new ArrayList<>(source.links());
        links.add(target.id());
        markers.set(a, withLinks(source, links));
        session.edited();
        return Result.of(EditorAnswer.UPDATED);
    }

    /** Déplace le marqueur pour que son coin minimal soit en {@code worldPos} ; sa taille ne change pas. */
    public Result move(ServerPlayer player, String id, BlockPos worldPos) {
        EditorSession session = sessions.get(player.getUUID());
        if (session == null) {
            return Result.of(EditorAnswer.NO_SESSION);
        }
        List<Marker> markers = session.editableMarkers();
        int index = indexOf(markers, id);
        if (index < 0 || worldPos == null) {
            return new Result(EditorAnswer.UNKNOWN_MARKER, id);
        }
        Marker m = markers.get(index);
        BlockPoint min = session.local(worldPos);
        BlockPoint offset = new BlockPoint(min.x() - m.min().x(), min.y() - m.min().y(), min.z() - m.min().z());
        Marker moved = m.translate(offset);
        if (!session.inside(moved.min()) || !session.inside(moved.max())) {
            return Result.of(EditorAnswer.OUTSIDE);
        }
        markers.set(index, moved);
        session.edited();
        return Result.of(EditorAnswer.UPDATED);
    }

    // ---------------------------------------------------------------- validation et enregistrement

    /** Raisons pour lesquelles la pièce ne s'enregistrerait pas : marqueurs, kit, portes. Vide si valide. */
    public List<String> problems(EditorSession session) {
        PieceDefinition piece = session.piece();
        List<String> problems = new ArrayList<>(MarkerValidator.problems(piece.id(), session.markers(),
                piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks()));
        Optional<JsonObject> source = kits.source(session.kit());
        if (source.isEmpty()) {
            problems.add("manifeste du kit " + session.kit() + " introuvable");
        } else {
            try {
                KitManifest.withMarkers(source.get(), piece.id(), session.markers());
            } catch (KitException e) {
                for (String part : e.getMessage().split(" ; ")) {
                    if (!problems.contains(part)) {
                        problems.add(part);
                    }
                }
            }
        }
        problems.addAll(doorProblems(session));
        return problems;
    }

    /** Chaque sortie doit garder son ouverture libre (contrat des portes). */
    public static List<String> doorProblems(EditorSession session) {
        List<String> problems = new ArrayList<>();
        ServerLevel level = session.level();
        for (Exit exit : session.piece().exits()) {
            for (BlockPoint local : Doors.opening(exit)) {
                BlockPos pos = session.world(local);
                BlockState state = level.getBlockState(pos);
                if (!state.getCollisionShape(level, pos).isEmpty()) {
                    problems.add(session.piece().id() + " : porte " + side(exit.side()) + " de la cellule ["
                            + exit.cell().x() + ", " + exit.cell().y() + ", " + exit.cell().z() + "] bouchée en ["
                            + local.x() + ", " + local.y() + ", " + local.z() + "] ("
                            + BuiltInRegistries.BLOCK.getKey(state.getBlock()) + ")");
                    break;
                }
            }
        }
        return problems;
    }

    /**
     * Lit les blocs de la pièce, vérifie tout, écrit la structure et le manifeste (version + 1) dans le
     * datapack du monde, puis remplace le kit chargé : la génération suivante s'en sert.
     *
     * @param exportSources en développement seulement : écrit aussi dans {@code neoforge/src/main/resources}
     */
    public Result save(ServerPlayer player, boolean exportSources) {
        EditorSession session = sessions.get(player.getUUID());
        if (session == null) {
            return Result.of(EditorAnswer.NO_SESSION);
        }
        List<String> problems = problems(session);
        if (!problems.isEmpty()) {
            return new Result(EditorAnswer.SAVE_REFUSED, String.join(" ; ", problems.subList(0, Math.min(3, problems.size())))
                    + (problems.size() > 3 ? " (+" + (problems.size() - 3) + ")" : ""));
        }
        PieceDefinition piece = session.piece();
        JsonObject manifest;
        Kit kit;
        try {
            manifest = KitManifest.withMarkers(kits.source(session.kit()).orElseThrow(), piece.id(), session.markers());
            kit = KitParser.parse(manifest.toString());
        } catch (KitException e) {
            return new Result(EditorAnswer.SAVE_REFUSED, e.getMessage());
        }
        ResourceLocation structure = ResourceLocation.parse(piece.structure());
        StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(session.level(), session.origin(),
                new Vec3i(piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks()), false, Blocks.STRUCTURE_VOID);
        CompoundTag nbt = template.save(new CompoundTag());
        MinecraftServer server = session.level().getServer();
        Path pack = packRoot.apply(server);
        try {
            KitPack.write(pack, session.kit(), manifest, structure, nbt);
            if (exportSources && !FMLEnvironment.production) {
                Path sources = FMLPaths.GAMEDIR.get().resolve("../../neoforge/src/main/resources").normalize();
                if (Files.isDirectory(sources)) {
                    KitPack.writeSources(sources, session.kit(), manifest, structure, nbt);
                }
            }
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("Éditeur : écriture de {} impossible dans {}", session.kit(), pack, e);
            return new Result(EditorAnswer.SAVE_FAILED, e.getMessage());
        }
        if (installTemplates) {
            server.getStructureManager().getOrCreate(structure).load(BuiltInRegistries.BLOCK.asLookup(), nbt);
        }
        kits.replace(session.kit(), kit, manifest);
        session.saved(kit.piece(piece.id()), kit.version());
        session.clean();
        ArcadiaDungeon.LOGGER.info("Éditeur : {} enregistre {} {} (version {}) dans {}", player.getScoreboardName(),
                session.kit(), piece.id(), kit.version(), pack);
        return new Result(EditorAnswer.SAVED, "version " + kit.version());
    }

    // ---------------------------------------------------------------- état envoyé au client

    /** Renvoie l'état au client avec la réponse (commande, actions). */
    public Result reply(ServerPlayer player, Result result) {
        sink.accept(player, state(player, result, false));
        return result;
    }

    public EditorState state(ServerPlayer player, Result result, boolean withCatalog) {
        List<String> catalog = withCatalog ? catalog() : List.of();
        EditorSession session = sessions.get(player.getUUID());
        if (session == null) {
            return EditorState.inactive(result.answer().key(), result.detail(), catalog);
        }
        PieceDefinition piece = session.piece();
        List<Integer> exits = new ArrayList<>();
        for (Exit exit : piece.exits()) {
            exits.add(exit.side().ordinal());
            exits.add(exit.cell().x());
            exits.add(exit.cell().y());
            exits.add(exit.cell().z());
        }
        return new EditorState(true, session.dirty(), session.kit().toString(), piece.id(),
                piece.kind().name().toLowerCase(Locale.ROOT), session.kitVersion(), session.origin(),
                piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks(), exits,
                MarkerWriter.write(session.markers()).toString(), problems(session),
                result.answer().key(), result.detail(), catalog);
    }

    /** Pièces de tous les kits chargés : {@code kit|pièce|kind}. */
    public List<String> catalog() {
        List<String> entries = new ArrayList<>();
        for (ResourceLocation id : kits.ids()) {
            kits.get(id).ifPresent(kit -> kit.pieces().forEach(piece -> entries.add(id + "|" + piece.id() + "|"
                    + piece.kind().name().toLowerCase(Locale.ROOT))));
        }
        return entries;
    }

    // ---------------------------------------------------------------- outils

    /** Dans l'ouverture de la première porte, au sol : toujours libre dans une pièce valide. */
    private static BlockPos entrance(EditorSession session) {
        List<Exit> exits = session.piece().exits();
        if (exits.isEmpty()) {
            return session.origin().offset(session.piece().widthBlocks() / 2, Doors.FLOOR + 1,
                    session.piece().depthBlocks() / 2);
        }
        List<BlockPoint> opening = Doors.opening(exits.getFirst());
        // Colonne du milieu, bloc du bas (l'ordre est : le long du mur, puis la hauteur).
        return session.world(opening.get((Doors.LAST - Doors.FIRST + 1) / 2 * Doors.HEIGHT));
    }

    private static BoundingBox margin(EditorSession session) {
        return session.box().inflatedBy(1);
    }

    private static void fill(ServerLevel level, BoundingBox box, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!level.getBlockState(pos).isAir()) {
                level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    private int at(EditorSession session, BlockPos worldPos) {
        if (worldPos == null) {
            return -1;
        }
        BlockPoint local = session.local(worldPos);
        List<Marker> markers = session.editableMarkers();
        int best = -1;
        for (int i = 0; i < markers.size(); i++) {
            Marker m = markers.get(i);
            if (m.contains(local.x(), local.y(), local.z()) && (best < 0 || m.volume() < markers.get(best).volume())) {
                best = i;
            }
        }
        return best;
    }

    private static int indexOf(List<Marker> markers, String id) {
        for (int i = 0; i < markers.size(); i++) {
            if (markers.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static Marker withLinks(Marker m, List<String> links) {
        return new Marker(m.id(), m.type(), m.min(), m.max(), m.facing(), m.params(), links);
    }

    private static MarkerType type(String id) {
        for (MarkerType type : MarkerType.values()) {
            if (type.id().equals(id)) {
                return type;
            }
        }
        return null;
    }

    private static String side(Side side) {
        return side.name().toLowerCase(Locale.ROOT);
    }

    private static String text(CompoundTag tag, String key, int max) {
        if (!tag.contains(key, Tag.TAG_STRING)) {
            return "";
        }
        String value = tag.getString(key);
        return value.length() > max ? "" : value;
    }

    private static BlockPos blockPos(int[] c) {
        return c.length == 3 ? new BlockPos(c[0], c[1], c[2]) : null;
    }

    private static JsonArray point(BlockPoint p) {
        JsonArray array = new JsonArray();
        array.add(p.x());
        array.add(p.y());
        array.add(p.z());
        return array;
    }
}
