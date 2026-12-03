package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitParser;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.editor.EditorAnswer;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.editor.EditorSession;
import com.arcadia.dungeon.editor.KitPack;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.EditorState;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Éditeur de salles côté serveur, sans ArcadiaBuild : sessions (une par pièce et par joueur,
 * opérateurs seuls), marqueurs (pose, lien, déplacement, retrait, refus motivés), validation (portes
 * au contrat, marqueurs), enregistrement dans un datapack et remplacement du kit chargé. Chaque test a
 * son propre service, son propre registre de kits et son propre dossier : rien ne touche au kit livré.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EditorGameTests {

    private static final BlockPos BASE = new BlockPos(3_000_000, 120, 3_000_000);
    private static final ResourceLocation KIT = ArcadiaDungeon.id("test");
    private static final AtomicInteger NAMES = new AtomicInteger();

    /** Un banc : service à part, opérateurs choisis, état reçu par joueur. */
    private static final class Bench {
        final GameTestHelper helper;
        final ServerLevel level;
        final KitRegistry kits = new KitRegistry();
        final Set<UUID> operators = new java.util.HashSet<>();
        final java.util.Map<UUID, ServerPlayer> players = new java.util.HashMap<>();
        final List<EditorState> sent = new ArrayList<>();
        final EditorService editor;
        final Path pack;
        final int index;

        Bench(GameTestHelper helper, int index) {
            this.helper = helper;
            this.level = helper.getLevel();
            this.index = index;
            Kit kit = ArcadiaDungeon.kits().get(KIT).orElseThrow();
            kits.replace(KIT, kit, ArcadiaDungeon.kits().source(KIT).orElseThrow());
            pack = level.getServer().getServerDirectory().resolve("editor-tests").resolve("bench-" + index)
                    .resolve(KitPack.FOLDER);
            delete(pack);
            editor = new EditorService(kits, (player, payload) -> record(payload))
                    .packRoot(server -> pack)
                    .installTemplates(false)
                    .mayEdit(player -> operators.contains(player.getUUID()))
                    .players((server, id) -> players.get(id));
        }

        private void record(CustomPacketPayload payload) {
            if (payload instanceof EditorState state) {
                sent.add(state);
            }
        }

        ServerPlayer player(boolean operator) {
            ServerPlayer player = FakePlayerFactory.get(level,
                    new GameProfile(UUID.randomUUID(), "ad_ed" + NAMES.incrementAndGet()));
            if (operator) {
                operators.add(player.getUUID());
            }
            players.put(player.getUUID(), player);
            return player;
        }

        BlockPos origin(int slot) {
            return BASE.offset(index * 128, 0, slot * 64);
        }

        EditorService.Result open(ServerPlayer player, String piece, int slot) {
            return editor.open(player, level, origin(slot), KIT, piece, -1);
        }

        EditorSession session(ServerPlayer player) {
            return editor.session(player.getUUID()).orElseThrow();
        }

        CompoundTag marker(String id, String type, String facing, String params) {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", id);
            tag.putString("type", type);
            if (facing != null) {
                tag.putString("facing", facing);
            }
            if (params != null) {
                tag.putString("params", params);
            }
            return tag;
        }

        void expect(EditorService.Result result, EditorAnswer answer, String what) {
            helper.assertTrue(result.answer() == answer, what + " : attendu " + answer + ", reçu " + result.answer()
                    + " " + result.detail());
        }
    }

    private static void delete(Path root) {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Marker marker(EditorSession session, String id) {
        return session.markers().stream().filter(m -> m.id().equals(id)).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- sessions

    /** Une session par joueur et par pièce, opérateurs seuls ; la pièce est posée puis retirée à la fermeture. */
    @GameTest(template = "empty", batch = "editor")
    public static void editorSessionsArePerPieceAndOperatorsOnly(GameTestHelper helper) {
        Bench bench = new Bench(helper, 0);
        ServerPlayer alice = bench.player(true);
        ServerPlayer bob = bench.player(true);
        ServerPlayer guest = bench.player(false);

        bench.expect(bench.open(guest, "treasure", 2), EditorAnswer.NOT_ALLOWED, "non opérateur");
        bench.expect(bench.open(alice, "nope", 0), EditorAnswer.UNKNOWN_PIECE, "pièce inconnue");
        bench.expect(bench.open(alice, "treasure", 0), EditorAnswer.OPENED, "ouverture");
        EditorSession session = bench.session(alice);
        helper.assertTrue(session.markers().size() == 3, "marqueurs du manifeste repris : " + session.markers());
        long solid = BlockPos.betweenClosedStream(session.box()).filter(p -> !bench.level.getBlockState(p).isAir()).count();
        helper.assertTrue(solid > 100, "pièce posée : " + solid + " blocs");
        helper.assertTrue(bench.editor.problems(session).isEmpty(),
                "la pièce livrée est valide (portes comprises) : " + bench.editor.problems(session));

        bench.expect(bench.open(alice, "dead_end", 1), EditorAnswer.ALREADY_EDITING, "deuxième session du même joueur");
        bench.expect(bench.open(bob, "treasure", 1), EditorAnswer.PIECE_BUSY, "même pièce, autre joueur");
        bench.expect(bench.open(bob, "dead_end", 1), EditorAnswer.OPENED, "autre pièce");

        // Les actions passent par le même point d'entrée que les outils : refus et fréquence.
        bench.expect(bench.editor.onToolUse(guest, EditorService.OP_SAVE, BlockPos.ZERO, new CompoundTag()),
                EditorAnswer.NOT_ALLOWED, "action d'un non opérateur");
        bench.expect(bench.editor.onToolUse(alice, "explode", BlockPos.ZERO, new CompoundTag()),
                EditorAnswer.BAD_REQUEST, "opération inconnue");
        bench.expect(bench.editor.onToolUse(alice, EditorService.OP_LINK, BlockPos.ZERO, new CompoundTag()),
                EditorAnswer.RATE_LIMITED, "deux actions dans le même tick");
        CompoundTag open = new CompoundTag();
        open.putString("kit", KIT.toString());
        open.putString("piece", "trap_room");
        ServerPlayer carol = bench.player(true);
        bench.expect(bench.editor.onToolUse(carol, EditorService.OP_OPEN, BlockPos.ZERO, open),
                EditorAnswer.NO_DIMENSION, "atelier sans la dimension des donjons");
        EditorState last = bench.sent.getLast();
        helper.assertTrue(!last.active() && last.answer().equals(EditorAnswer.NO_DIMENSION.key()),
                "l'état est renvoyé avec la réponse");

        bench.expect(bench.editor.close(alice), EditorAnswer.CLOSED, "fermeture");
        helper.assertTrue(BlockPos.betweenClosedStream(session.box()).allMatch(p -> bench.level.getBlockState(p).isAir()),
                "pièce retirée de l'atelier");
        bench.expect(bench.editor.close(alice), EditorAnswer.NO_SESSION, "deuxième fermeture");
        bench.expect(bench.open(bob, "treasure", 0), EditorAnswer.ALREADY_EDITING, "bob édite encore dead_end");
        bench.editor.onLogout(bob.getUUID());
        helper.assertTrue(bench.editor.session(bob.getUUID()).isEmpty(), "déconnexion : session fermée");
        bench.expect(bench.open(bob, "treasure", 0), EditorAnswer.OPENED, "pièce libérée");
        bench.editor.close(bob);
        helper.succeed();
    }

    // ---------------------------------------------------------------- marqueurs

    /** Pose, lien (dans les deux sens, bascule), déplacement, retrait, et refus avec leurs raisons. */
    @GameTest(template = "empty", batch = "editor")
    public static void editorEditsMarkersWithReasons(GameTestHelper helper) {
        Bench bench = new Bench(helper, 1);
        ServerPlayer op = bench.player(true);
        bench.expect(bench.open(op, "treasure", 0), EditorAnswer.OPENED, "ouverture");
        EditorSession session = bench.session(op);
        BlockPos o = session.origin();

        bench.expect(bench.editor.placeMarker(op, bench.marker("side_lever", "lever", "west", null),
                o.offset(11, 6, 7), null, false), EditorAnswer.UPDATED, "levier posé");
        Marker lever = marker(session, "side_lever");
        helper.assertTrue(lever != null && lever.min().x() == 11 && lever.facing() != null, "levier en blocs locaux : " + lever);
        helper.assertTrue(bench.editor.problems(session).stream().anyMatch(p -> p.contains("side_lever") && p.contains("marker_needs_link")),
                "un levier sans lien est signalé : " + bench.editor.problems(session));

        bench.expect(bench.editor.link(op, "vault_chest", "side_lever"), EditorAnswer.LINK_REFUSED, "coffre vers levier");
        // Porte puis levier : seul le sens levier → porte est permis, il est posé dans ce sens.
        bench.expect(bench.editor.link(op, "vault_door", "side_lever"), EditorAnswer.UPDATED, "lien inversé");
        helper.assertTrue(marker(session, "side_lever").links().equals(List.of("vault_door")), "lien levier → porte");
        helper.assertTrue(bench.editor.problems(session).isEmpty(), "pièce valide : " + bench.editor.problems(session));
        bench.expect(bench.editor.link(op, "side_lever", "vault_door"), EditorAnswer.UPDATED, "bascule");
        helper.assertTrue(marker(session, "side_lever").links().isEmpty(), "lien retiré");
        bench.editor.link(op, "side_lever", "vault_door");

        // Remplacement du même id : paramètres et orientation changent, les liens restent.
        bench.expect(bench.editor.placeMarker(op, bench.marker("side_lever", "lever", "up", null),
                null, null, true), EditorAnswer.UPDATED, "levier modifié sur place");
        helper.assertTrue(marker(session, "side_lever").links().equals(List.of("vault_door"))
                && marker(session, "side_lever").min().x() == 11, "place et liens gardés");

        bench.expect(bench.editor.placeMarker(op, bench.marker("jet", "fire_jet", null, null),
                o.offset(2, 6, 2), null, false), EditorAnswer.INVALID_MARKER, "jet sans orientation");
        EditorService.Result badParam = bench.editor.placeMarker(op,
                bench.marker("spikes", "spike_trap", null, "{\"damage\": 99}"), o.offset(3, 5, 3), o.offset(5, 5, 4), false);
        bench.expect(badParam, EditorAnswer.INVALID_MARKER, "dégâts hors limites");
        helper.assertTrue(badParam.detail().contains("damage") && badParam.detail().contains("marker_param_bounds"),
                "raison donnée : " + badParam.detail());
        bench.expect(bench.editor.placeMarker(op, bench.marker("far", "mob_spawn", null, null),
                o.offset(20, 5, 2), null, false), EditorAnswer.OUTSIDE, "hors de la pièce");

        bench.expect(bench.editor.placeMarker(op, bench.marker("spikes", "spike_trap", null, "{\"damage\": 4}"),
                o.offset(5, 5, 4), o.offset(3, 5, 3), false), EditorAnswer.UPDATED, "zone, coins dans le désordre");
        Marker spikes = marker(session, "spikes");
        helper.assertTrue(spikes.isBox() && spikes.min().x() == 3 && spikes.max().x() == 5
                && spikes.params().isExplicit("damage"), "zone remise en ordre : " + spikes);

        bench.expect(bench.editor.move(op, "spikes", o.offset(10, 5, 10)), EditorAnswer.UPDATED, "déplacement");
        spikes = marker(session, "spikes");
        helper.assertTrue(spikes.min().x() == 10 && spikes.max().x() == 12 && spikes.max().z() == 11, "taille gardée : " + spikes);
        bench.expect(bench.editor.move(op, "spikes", o.offset(15, 5, 15)), EditorAnswer.OUTSIDE, "déplacement hors pièce");

        // Retrait par position : le plus petit marqueur sous le bloc ; les liens vers lui partent.
        bench.expect(bench.editor.remove(op, "", o.offset(7, 6, 8)), EditorAnswer.UPDATED, "porte retirée");
        helper.assertTrue(marker(session, "vault_door") == null, "porte retirée");
        helper.assertTrue(marker(session, "vault_lever").links().isEmpty() && marker(session, "side_lever").links().isEmpty(),
                "liens vers la porte retirés");
        helper.assertTrue(bench.editor.problems(session).stream().filter(p -> p.contains("marker_needs_link")).count() == 2,
                "les deux leviers sont signalés : " + bench.editor.problems(session));
        bench.expect(bench.editor.remove(op, "ghost", null), EditorAnswer.UNKNOWN_MARKER, "marqueur inconnu");

        EditorState state = bench.editor.state(op, new EditorService.Result(EditorAnswer.UPDATED, ""), false);
        helper.assertTrue(state.active() && state.markers().contains("side_lever") && !state.problems().isEmpty()
                && state.exits().size() == 4, "état envoyé : marqueurs, problèmes, sortie");
        bench.editor.close(op);
        helper.succeed();
    }

    // ---------------------------------------------------------------- enregistrement

    /**
     * Enregistrement : refusé tant qu'une porte est bouchée ou qu'un marqueur est invalide ; sinon
     * structure et manifeste (version + 1) écrits dans le datapack, kit remplacé dans le registre.
     */
    @GameTest(template = "empty", batch = "editor", timeoutTicks = 200)
    public static void editorSavesIntoTheWorldDatapack(GameTestHelper helper) throws IOException {
        Bench bench = new Bench(helper, 2);
        ServerPlayer op = bench.player(true);
        bench.expect(bench.open(op, "treasure", 0), EditorAnswer.OPENED, "ouverture");
        EditorSession session = bench.session(op);
        BlockPos o = session.origin();
        int version = bench.kits.get(KIT).orElseThrow().version();

        // Porte nord bouchée : refus avec la raison.
        BlockPos door = o.offset(7, 5, 0);
        bench.level.setBlock(door, Blocks.STONE.defaultBlockState(), 2);
        EditorService.Result blocked = bench.editor.save(op, false);
        bench.expect(blocked, EditorAnswer.SAVE_REFUSED, "porte bouchée");
        helper.assertTrue(blocked.detail().contains("editor_door_blocked|north"), "raison : " + blocked.detail());
        bench.level.setBlock(door, Blocks.AIR.defaultBlockState(), 2);

        bench.editor.placeMarker(op, bench.marker("lonely", "lever", null, null), o.offset(11, 6, 7), null, false);
        bench.expect(bench.editor.save(op, false), EditorAnswer.SAVE_REFUSED, "levier sans lien");
        bench.editor.remove(op, "lonely", null);
        helper.assertTrue(!Files.exists(bench.pack), "rien d'écrit tant que c'est refusé");

        // Une modification de blocs et un marqueur de plus.
        BlockPos gold = o.offset(3, 5, 12);
        bench.level.setBlock(gold, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
        bench.expect(bench.editor.placeMarker(op, bench.marker("bonus", "chest", "north",
                "{\"items\": [{\"item\": \"minecraft:emerald\", \"count\": 2}]}"), o.offset(9, 5, 12), null, false),
                EditorAnswer.UPDATED, "coffre ajouté");
        EditorService.Result saved = bench.editor.save(op, false);
        bench.expect(saved, EditorAnswer.SAVED, "enregistrement");

        helper.assertTrue(Files.exists(bench.pack.resolve("pack.mcmeta")), "pack.mcmeta écrit");
        String json = Files.readString(KitPack.manifest(bench.pack, KIT), StandardCharsets.UTF_8);
        Kit written = KitParser.parse(json);
        helper.assertTrue(written.version() == version + 1, "version augmentée : " + written.version());
        Marker bonus = written.piece("treasure").markers().stream().filter(m -> m.id().equals("bonus")).findFirst().orElse(null);
        helper.assertTrue(bonus != null && bonus.type() == MarkerType.CHEST
                && bonus.params().items("items").getFirst().count() == 2, "marqueur écrit : " + bonus);
        helper.assertTrue(written.piece("pillar_room").markers().equals(bench.kits.get(KIT).orElseThrow().piece("pillar_room").markers()),
                "les autres pièces sont gardées");

        Path nbt = KitPack.structure(bench.pack, ResourceLocation.parse("arcadia_dungeon:test/treasure"));
        CompoundTag tag = NbtIo.readCompressed(nbt, NbtAccounter.unlimitedHeap());
        StructureTemplate template = bench.level.getServer().getStructureManager().readStructure(tag);
        helper.assertTrue(template.getSize().getX() == 16 && template.getSize().getY() == 16 && template.getSize().getZ() == 16,
                "structure de la taille de la pièce : " + template.getSize());
        BlockPos check = BASE.offset(bench.index * 128, 40, 0);
        template.placeInWorld(bench.level, check, check, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                bench.level.getRandom(), 2);
        helper.assertTrue(bench.level.getBlockState(check.offset(3, 5, 12)).is(Blocks.GOLD_BLOCK), "blocs modifiés enregistrés");

        Kit reloaded = bench.kits.get(KIT).orElseThrow();
        helper.assertTrue(reloaded.version() == version + 1 && reloaded.piece("treasure").markers().size() == 4,
                "kit rechargé dans le registre : version " + reloaded.version());
        helper.assertTrue(bench.kits.source(KIT).orElseThrow().get("version").getAsInt() == version + 1,
                "manifeste gardé pour l'enregistrement suivant");
        helper.assertTrue(session.kitVersion() == version + 1, "session à jour");
        helper.assertTrue(ArcadiaDungeon.kits().get(KIT).orElseThrow().version() == version, "le kit du mod n'est pas touché");

        // Deuxième enregistrement : la version monte encore, le pack est réécrit.
        bench.expect(bench.editor.save(op, false), EditorAnswer.SAVED, "deuxième enregistrement");
        helper.assertTrue(KitParser.parse(Files.readString(KitPack.manifest(bench.pack, KIT))).version() == version + 2,
                "version + 2");
        bench.editor.close(op);
        BlockPos.betweenClosed(check, check.offset(15, 15, 15)).forEach(p -> bench.level.setBlock(p, Blocks.AIR.defaultBlockState(), 2));
        helper.succeed();
    }

    /** La liste des pièces n'est donnée qu'aux opérateurs, avec une limite de fréquence. */
    @GameTest(template = "empty", batch = "editor")
    public static void editorCatalogForOperatorsOnly(GameTestHelper helper) {
        Bench bench = new Bench(helper, 3);
        ServerPlayer op = bench.player(true);
        ServerPlayer guest = bench.player(false);
        helper.assertTrue(!bench.editor.onRequest(guest), "refusé à un non opérateur");
        helper.assertTrue(bench.editor.onRequest(op), "accepté");
        helper.assertTrue(!bench.editor.onRequest(op), "limité en fréquence");
        EditorState state = bench.sent.getLast();
        helper.assertTrue(!state.active() && state.catalog().contains("arcadia_dungeon:test|treasure|dead_end")
                && state.catalog().size() == bench.kits.get(KIT).orElseThrow().pieces().size(), "catalogue : " + state.catalog());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "editor")
    public static void editorSwitchesPiecesAndGuardsUnsavedChanges(GameTestHelper helper) {
        Bench bench = new Bench(helper, 4);
        ServerPlayer op = bench.player(true);
        ServerPlayer other = bench.player(true);
        bench.expect(bench.open(op, "treasure", 0), EditorAnswer.OPENED, "ouverture");
        EditorSession session = bench.session(op);
        BlockPos o = session.origin();
        helper.assertTrue(!session.dirty(), "pièce ouverte : rien à enregistrer");
        // Sans pièce nommée : la première du kit (entrée dans le mode sans pièce ouverte).
        bench.expect(bench.editor.open(other, bench.level, bench.origin(1), EditorService.DEFAULT_KIT, "", -1),
                EditorAnswer.OPENED, "première pièce du kit par défaut");
        String first = bench.kits.get(KIT).orElseThrow().pieces().get(0).id();
        helper.assertTrue(bench.session(other).piece().id().equals(first), "pièce " + bench.session(other).piece().id());

        bench.expect(bench.editor.placeMarker(op, bench.marker("rest", "rest_point", null, null), o.offset(7, 5, 7), null, false),
                EditorAnswer.UPDATED, "repos posé");
        helper.assertTrue(session.dirty(), "un marqueur posé : modifications non enregistrées");
        helper.assertTrue(bench.editor.state(op, new EditorService.Result(EditorAnswer.UPDATED, ""), false).dirty(),
                "l'état envoyé au client le dit");

        // Changer de pièce avec des modifications : refusé, sauf en les abandonnant.
        bench.expect(bench.editor.switchPiece(op, KIT, "corridor_straight", false), EditorAnswer.UNSAVED, "garde");
        helper.assertTrue(bench.session(op) == session && marker(session, "rest") != null, "la pièce reste ouverte telle quelle");
        bench.expect(bench.editor.switchPiece(op, KIT, first, true), EditorAnswer.PIECE_BUSY, "pièce d'un autre");
        bench.expect(bench.editor.switchPiece(op, KIT, "nope", true), EditorAnswer.UNKNOWN_PIECE, "pièce inconnue");
        helper.assertTrue(bench.session(op) == session, "rien ne change sur un refus");
        bench.expect(bench.editor.switchPiece(op, KIT, "corridor_straight", true), EditorAnswer.OPENED, "abandon");
        EditorSession next = bench.session(op);
        helper.assertTrue(next.piece().id().equals("corridor_straight") && next.origin().equals(o) && !next.dirty(),
                "nouvelle pièce au même endroit, propre : " + next.piece().id());
        bench.expect(bench.editor.switchPiece(op, KIT, "corridor_straight", false), EditorAnswer.UPDATED, "même pièce");

        // Blocs modifiés dans la pièce (outils, pose à la main) : non enregistrée, et le client le sait.
        int before = bench.sent.size();
        bench.editor.onBlocksChanged(bench.level, new BoundingBox(bench.origin(3)));
        helper.assertTrue(!next.dirty() && bench.sent.size() == before, "hors de la pièce : rien");
        bench.editor.onBlocksChanged(bench.level, new BoundingBox(o.offset(2, 5, 2)));
        helper.assertTrue(next.dirty(), "bloc modifié dans la pièce");
        helper.assertTrue(bench.sent.size() == before + 1 && bench.sent.get(bench.sent.size() - 1).dirty(), "état envoyé");
        helper.assertTrue(!bench.session(other).dirty(), "l'autre session n'est pas touchée");
        helper.succeed();
    }
}
