package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.EditorState;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.ReturnPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
    public static final String OP_TRAP_TEST = "trap_test";
    /** Essai d'une vague {@code wave_trigger} sur place (sans dégâts) : {@code id}. */
    public static final String OP_SPAWN_TEST = "spawn_test";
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
    /** Pièces de l'atelier en préparation (chunks puis pose étalés), avant l'ouverture de leur session. */
    private final EditorPreparation preparing = new EditorPreparation();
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
        boolean heavyOp = OP_OPEN.equals(op) || OP_CLOSE.equals(op) || OP_SAVE.equals(op) || OP_SWITCH.equals(op)
                || OP_SPAWN_TEST.equals(op);
        RateLimiter limiter = heavyOp ? heavy : actions;
        if (!limiter.tryAcquire(player.getUUID(), player.serverLevel().getGameTime())) {
            return reply(player, Result.of(EditorAnswer.RATE_LIMITED));
        }
        Result result = switch (op) {
            case OP_OPEN -> openWorkshop(player, kitOrDefault(EditorMarkers.text(params, "kit", 128)), EditorMarkers.text(params, "piece", 64));
            case OP_SWITCH -> switchPiece(player, kitOrDefault(EditorMarkers.text(params, "kit", 128)), EditorMarkers.text(params, "piece", 64),
                    params.getBoolean("discard"));
            case OP_CLOSE -> close(player);
            case OP_SAVE -> save(player, params.getBoolean("export"));
            case OP_MARKER -> placeMarker(player, params, pos,
                    params.contains("max", Tag.TAG_INT_ARRAY) ? EditorMarkers.blockPos(params.getIntArray("max")) : null,
                    params.getBoolean("keep_pos"));
            case OP_LINK -> link(player, EditorMarkers.text(params, "from", 32), EditorMarkers.text(params, "to", 32));
            case OP_REMOVE -> remove(player, EditorMarkers.text(params, "id", 32), pos);
            case OP_MOVE -> move(player, EditorMarkers.text(params, "id", 32), pos);
            case OP_TRAP_TEST -> sessions.containsKey(player.getUUID())
                    ? EditorMarkers.trapTest(sessions.get(player.getUUID()), player, EditorMarkers.text(params, "id", 32))
                    : Result.of(EditorAnswer.NO_SESSION);
            case OP_SPAWN_TEST -> sessions.containsKey(player.getUUID())
                    ? EditorMarkers.spawnTest(sessions.get(player.getUUID()), player, EditorMarkers.text(params, "id", 32))
                    : Result.of(EditorAnswer.NO_SESSION);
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
        preparing.cancel(player);
        actions.forget(player);
        heavy.forget(player);
        requests.forget(player);
    }

    /** Arrêt du serveur : les blocs restent, la prochaine ouverture nettoie l'emplacement. */
    public void clear() {
        sessions.clear();
        preparing.clear();
        actions.clear();
        heavy.clear();
        requests.clear();
    }

    // ---------------------------------------------------------------- sessions

    /**
     * Ouvre la pièce dans l'atelier de la dimension des donjons et y mène le joueur, sans bloquer le serveur : la
     * réponse est {@link EditorAnswer#PREPARING} ; chunks et pose avancent dans le budget commun, puis la session
     * s'ouvre, le joueur y est mené et reçoit l'état {@link EditorAnswer#OPENED}.
     */
    public Result openWorkshop(ServerPlayer player, ResourceLocation kitId, String pieceId) {
        if (!mayEdit.test(player)) {
            return Result.of(EditorAnswer.NOT_ALLOWED);
        }
        if (preparing.preparing(player.getUUID())) {
            return Result.of(EditorAnswer.PREPARING);
        }
        ServerLevel level = player.server.getLevel(DungeonDimension.KEY);
        if (level == null) {
            return Result.of(EditorAnswer.NO_DIMENSION);
        }
        Set<Integer> used = new HashSet<>();
        sessions.values().forEach(s -> used.add(s.slot()));
        preparing.sessions().forEach(s -> used.add(s.slot()));
        int slot = 0;
        while (used.contains(slot)) {
            slot++;
        }
        if (slot >= MAX_SESSIONS) {
            return Result.of(EditorAnswer.WORKSHOP_FULL);
        }
        Opening opening = check(player, level, new BlockPos(slot * WORKSHOP_SPACING, WORKSHOP_Y, WORKSHOP_Z),
                kitId, pieceId, slot);
        if (opening.refused() != null) {
            return opening.refused();
        }
        preparing.start(opening.session(), opening.session().margin(), opening.template(), this::prepared,
                (session, error) -> {
                    ServerPlayer owner = players.apply(session.level().getServer(), session.player());
                    if (owner != null) {
                        reply(owner, new Result(EditorAnswer.PREPARE_FAILED, error));
                    }
                });
        return Result.of(EditorAnswer.PREPARING);
    }

    /** Pièce posée dans l'atelier : la session s'ouvre et le joueur y est mené. */
    private void prepared(EditorSession session) {
        ServerPlayer player = players.apply(session.level().getServer(), session.player());
        if (player == null) {
            clearWorkshop(session);
            return;
        }
        sessions.put(session.player(), session);
        ArcadiaDungeon.LOGGER.info("Éditeur : {} ouvre {} {} en {}", player.getScoreboardName(), session.kit(),
                session.piece().id(), session.origin().toShortString());
        ReturnPoint.remember(player);
        BlockPos at = session.entrance();
        player.teleportTo(session.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(),
                player.getXRot());
        reply(player, Result.of(EditorAnswer.OPENED));
    }

    /**
     * Pose la pièce en {@code origin} et ouvre la session dans l'appel. Les GameTests l'appellent directement, dans
     * leur propre monde (chunks déjà chargés) ; les joueurs passent par {@link #openWorkshop}.
     *
     * @param slot emplacement de l'atelier, -1 hors atelier
     */
    public Result open(ServerPlayer player, ServerLevel level, BlockPos origin, ResourceLocation kitId,
                       String pieceId, int slot) {
        Opening opening = check(player, level, origin, kitId, pieceId, slot);
        if (opening.refused() != null) {
            return opening.refused();
        }
        EditorSession session = opening.session();
        InstanceChunks.force(level, session.margin());
        fill(level, session.margin(), Blocks.AIR.defaultBlockState());
        com.arcadia.dungeon.world.TemplateWork.placeNow(level, opening.template(), origin, new StructurePlaceSettings(),
                RandomSource.create(0));
        sessions.put(player.getUUID(), session);
        ArcadiaDungeon.LOGGER.info("Éditeur : {} ouvre {} {} en {}", player.getScoreboardName(), kitId, pieceId,
                origin.toShortString());
        return Result.of(EditorAnswer.OPENED);
    }

    /** Une ouverture vérifiée (session à ouvrir et gabarit), ou son refus. */
    private record Opening(Result refused, EditorSession session, StructureTemplate template) {
        static Opening refuse(Result result) {
            return new Opening(result, null, null);
        }
    }

    private Opening check(ServerPlayer player, ServerLevel level, BlockPos origin, ResourceLocation kitId,
                          String pieceId, int slot) {
        if (!mayEdit.test(player)) {
            return Opening.refuse(Result.of(EditorAnswer.NOT_ALLOWED));
        }
        if (sessions.containsKey(player.getUUID()) || preparing.preparing(player.getUUID())) {
            return Opening.refuse(Result.of(EditorAnswer.ALREADY_EDITING));
        }
        Kit kit = kitId == null ? null : kits.get(kitId).orElse(null);
        if (kit == null) {
            return Opening.refuse(new Result(EditorAnswer.UNKNOWN_KIT, String.valueOf(kitId)));
        }
        PieceDefinition piece = pieceId == null || pieceId.isEmpty()
                ? kit.pieces().stream().findFirst().orElse(null)
                : kit.pieces().stream().filter(p -> p.id().equals(pieceId)).findFirst().orElse(null);
        if (piece == null) {
            return Opening.refuse(new Result(EditorAnswer.UNKNOWN_PIECE, String.valueOf(pieceId)));
        }
        String key = EditorSession.key(kitId, piece.id());
        if (sessions.values().stream().anyMatch(s -> s.key().equals(key))
                || preparing.sessions().stream().anyMatch(s -> s.key().equals(key))) {
            return Opening.refuse(Result.of(EditorAnswer.PIECE_BUSY));
        }
        ResourceLocation structure = ResourceLocation.tryParse(piece.structure());
        StructureTemplate template = structure == null
                ? null : level.getServer().getStructureManager().get(structure).orElse(null);
        if (template == null) {
            return Opening.refuse(new Result(EditorAnswer.NO_STRUCTURE, piece.structure()));
        }
        Vec3i size = new Vec3i(piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks());
        if (!template.getSize().equals(size)) {
            return Opening.refuse(new Result(EditorAnswer.NO_STRUCTURE, Problem.of("editor_structure_size", piece.structure(),
                    template.getSize().toShortString(), size.toShortString())));
        }
        return new Opening(null,
                new EditorSession(player.getUUID(), kitId, kit.version(), piece, level, origin, slot), template);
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
            return Result.of(preparing.cancel(player.getUUID()) ? EditorAnswer.CLOSED : EditorAnswer.NO_SESSION);
        }
        clearWorkshop(session);
        if (session.slot() >= 0 && player.level() == session.level()) {
            ReturnPoint.sendBack(player);
        }
        return Result.of(EditorAnswer.CLOSED);
    }

    private void clearWorkshop(EditorSession session) {
        com.arcadia.dungeon.marker.SpawnPreviews.stop(session.player());
        fill(session.level(), session.margin(), Blocks.AIR.defaultBlockState());
        InstanceChunks.release(session.level(), session.margin());
    }

    // ---------------------------------------------------------------- marqueurs (voir EditorMarkers)

    /**
     * Pose ou remplace (même {@code id}) un marqueur : voir {@link EditorMarkers#place}.
     *
     * @param worldMin bloc visé (coin minimal)
     * @param worldMax coin opposé d'une zone, {@code null} pour un point
     */
    public Result placeMarker(ServerPlayer player, CompoundTag params, BlockPos worldMin, BlockPos worldMax,
                              boolean keepPos) {
        EditorSession session = sessions.get(player.getUUID());
        return session == null ? Result.of(EditorAnswer.NO_SESSION)
                : EditorMarkers.place(session, params, worldMin, worldMax, keepPos);
    }

    /** Retire le marqueur {@code id}, ou à défaut le plus petit qui contient {@code worldPos} ; les liens vers lui partent avec. */
    public Result remove(ServerPlayer player, String id, BlockPos worldPos) {
        EditorSession session = sessions.get(player.getUUID());
        return session == null ? Result.of(EditorAnswer.NO_SESSION) : EditorMarkers.remove(session, id, worldPos);
    }

    /** Lie {@code from} à {@code to}, ou retire ce lien s'il existe (sens inverse accepté). */
    public Result link(ServerPlayer player, String from, String to) {
        EditorSession session = sessions.get(player.getUUID());
        return session == null ? Result.of(EditorAnswer.NO_SESSION) : EditorMarkers.link(session, from, to);
    }

    /** Déplace le marqueur pour que son coin minimal soit en {@code worldPos} ; sa taille ne change pas. */
    public Result move(ServerPlayer player, String id, BlockPos worldPos) {
        EditorSession session = sessions.get(player.getUUID());
        return session == null ? Result.of(EditorAnswer.NO_SESSION) : EditorMarkers.move(session, id, worldPos);
    }

    // ---------------------------------------------------------------- validation et enregistrement (voir EditorSave)

    /** Raisons pour lesquelles la pièce ne s'enregistrerait pas : marqueurs, kit, portes. Vide si valide. */
    public List<String> problems(EditorSession session) {
        return EditorSave.problems(kits, session);
    }

    /** Chaque sortie doit garder son ouverture libre (contrat des portes). */
    public static List<String> doorProblems(EditorSession session) {
        return EditorSave.doorProblems(session);
    }

    /**
     * Lit les blocs de la pièce, vérifie tout, écrit la structure et le manifeste (version + 1) dans le
     * datapack du monde, puis remplace le kit chargé : la génération suivante s'en sert.
     *
     * @param exportSources en développement seulement : écrit aussi dans {@code neoforge/src/main/resources}
     */
    public Result save(ServerPlayer player, boolean exportSources) {
        EditorSession session = sessions.get(player.getUUID());
        return session == null ? Result.of(EditorAnswer.NO_SESSION)
                : EditorSave.save(kits, packRoot, installTemplates, player, session, exportSources);
    }


    // ---------------------------------------------------------------- état envoyé au client

    /** Renvoie l'état au client avec la réponse (commande, actions). */
    public Result reply(ServerPlayer player, Result result) {
        sink.accept(player, state(player, result, false));
        return result;
    }

    public EditorState state(ServerPlayer player, Result result, boolean withCatalog) {
        return EditorStates.of(kits, sessions.get(player.getUUID()), result, withCatalog);
    }

    /** Pièces de tous les kits chargés : {@code kit|pièce|kind}. */
    public List<String> catalog() {
        return EditorStates.catalog(kits);
    }

    // ---------------------------------------------------------------- outils

    private static void fill(ServerLevel level, BoundingBox box, BlockState state) {
        // Seul l'air est posé ici : vidage par sections, les sections vides sont sautées.
        com.arcadia.dungeon.world.TemplateWork.clearNow(level, box);
    }

}
