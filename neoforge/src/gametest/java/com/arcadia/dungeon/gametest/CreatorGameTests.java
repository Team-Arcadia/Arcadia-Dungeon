package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.creator.CreatorAssembly;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.creator.ManualAssembler;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceKind;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.creator.CreatorAction;
import com.arcadia.dungeon.creator.CreatorPlan;
import com.arcadia.dungeon.creator.CreatorService;
import com.arcadia.dungeon.creator.CreatorSetup;
import com.arcadia.dungeon.creator.CreatorStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Créateur de donjons : plan = vraie génération pour une seed, assemblage manuel valide et refusé, partie test aller et
 * retour (position d'édition, instance nettoyée), donjon créé enregistré puis joué, non-opérateur refusé.
 * Filtre : {@code -Pgametests=creator}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_creator")
@PrefixGameTestTemplate(false)
public final class CreatorGameTests {

    private static final String KIT = "arcadia_dungeon:test";
    private static final String TEMPLATE = "arcadia_dungeon:test";
    private static final Set<UUID> OPERATORS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();
    /** Entre deux actions lourdes du même joueur (limite de fréquence du serveur). */
    private static final int GAP = 12;

    private CreatorGameTests() {}

    private static CreatorService service() {
        CreatorService service = CreatorSetup.service();
        service.mayCreate(player -> OPERATORS.contains(player.getUUID()));
        service.useSender((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        return service;
    }

    private static ServerPlayer op(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = CombatSupport.player(helper, runs);
        OPERATORS.add(player.getUUID());
        return player;
    }

    private static CreatorPlan last(GameTestHelper helper, ServerPlayer player) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (sent.get(i) instanceof CreatorPlan plan) {
                return plan;
            }
        }
        throw new AssertionError("aucun plan reçu");
    }

    private static Kit kit() {
        return ArcadiaDungeon.kits().get(ResourceLocation.parse(KIT)).orElseThrow();
    }

    private static CreatorAction action(int op, CreatorSpec spec, String name, int door) {
        return new CreatorAction(op, spec, name, TEMPLATE, door, false);
    }

    @GameTest(template = "empty", batch = "creator")
    public static void planIsTheRealGenerationForASeed(GameTestHelper helper) {
        CreatorService service = service();
        ServerPlayer op = op(helper, CombatSupport.runs(helper));
        CreatorSpec spec = CreatorSpec.of(KIT, 42);
        helper.assertTrue(service.onAction(op, action(CreatorAction.PREVIEW, spec, "", -1)) == CreatorPlan.OK,
                "aperçu refusé");
        CreatorPlan plan = last(helper, op);
        Layout real = DungeonAssembler.assemble(kit(), 42);
        helper.assertTrue(plan.valid(), "plan invalide : " + plan.message());
        helper.assertTrue(plan.rooms().size() == real.pieces().size(), "pièces : " + plan.rooms().size());
        for (int i = 0; i < real.pieces().size(); i++) {
            PlacedPiece p = real.pieces().get(i);
            CreatorPlan.Room r = plan.rooms().get(i);
            helper.assertTrue(plan.pieces().get(r.piece()).id().equals(p.definition().id())
                    && r.x() == p.origin().x() && r.y() == p.origin().y() && r.z() == p.origin().z()
                    && r.rotation() == p.rotation() && r.depth() == p.depth(), "pièce " + i + " différente");
        }
        helper.assertTrue(plan.icons().stream().anyMatch(icon -> icon.type() == CreatorPlan.ICON_START), "pas de départ");
        helper.assertTrue(plan.icons().stream().anyMatch(icon -> icon.type() == CreatorPlan.ICON_ENEMY
                || icon.type() == CreatorPlan.ICON_BOSS), "pas d'ennemis ni de boss");
        // Une autre seed change le plan aussitôt.
        helper.runAfterDelay(CreatorService.PREVIEW_INTERVAL + 1, () -> {
            service.onAction(op, action(CreatorAction.PREVIEW, spec.withSeed(43), "", -1));
            helper.assertTrue(last(helper, op).seed() == 43, "seed non reprise");
            helper.assertTrue(last(helper, op).rooms().size() == DungeonAssembler.assemble(kit(), 43).pieces().size(),
                    "plan de la seed 43 faux");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "creator")
    public static void manualAssemblyValidAndRefused(GameTestHelper helper) {
        CreatorService service = service();
        ServerPlayer op = op(helper, CombatSupport.runs(helper));
        CreatorSpec spec = manualToBoss(kit());
        service.onAction(op, action(CreatorAction.PREVIEW, spec, "", 0));
        CreatorPlan plan = last(helper, op);
        helper.assertTrue(plan.valid(), "assemblage refusé : " + plan.message());
        helper.assertTrue(plan.rooms().size() == spec.steps().size() + 1, "pièces : " + plan.rooms().size());
        Layout layout = CreatorAssembly.layout(kit(), spec, 0);
        helper.assertTrue(layout.boss().definition().kind() == PieceKind.BOSS, "pas de boss");
        // Porte déjà prise : refusée avec sa raison.
        List<CreatorSpec.Step> steps = new ArrayList<>(spec.steps());
        steps.add(steps.getFirst());
        helper.runAfterDelay(CreatorService.PREVIEW_INTERVAL + 1, () -> {
            service.onAction(op, action(CreatorAction.PREVIEW, spec.withSteps(steps), "", -1));
            CreatorPlan refused = last(helper, op);
            helper.assertFalse(refused.valid(), "pas refusé");
            helper.assertTrue(refused.message().startsWith("cr_door_taken"), "raison : " + refused.message());
            // Sans boss : incomplet.
            helper.runAfterDelay(CreatorService.PREVIEW_INTERVAL + 1, () -> {
                service.onAction(op, action(CreatorAction.PREVIEW, spec.withSteps(List.of()), "", 0));
                CreatorPlan partial = last(helper, op);
                helper.assertFalse(partial.valid(), "incomplet accepté");
                helper.assertTrue(!partial.doors().isEmpty() && !partial.choices().isEmpty(), "ni portes ni candidats");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "creator_test", timeoutTicks = CombatSupport.TIMEOUT)
    public static void testRunRoundTripAndCleanup(GameTestHelper helper) {
        CreatorService service = service();
        RunManager runs = CombatSupport.runs(helper);
        ServerPlayer op = op(helper, runs);
        double x = op.getX(), y = op.getY(), z = op.getZ();
        AtomicReference<RunInstance> run = new AtomicReference<>();
        helper.assertTrue(service.onAction(op, action(CreatorAction.TEST, CreatorSpec.of(KIT, 42), "", -1))
                == CreatorPlan.TEST_STARTED, "partie test refusée : " + last(helper, op).message());
        helper.assertTrue(service.testing(op.getUUID()), "partie test non suivie");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(op), "pas encore dans l'instance"))
                .thenExecute(() -> {
                    run.set(runs.runOf(op.getUUID()).orElseThrow());
                    helper.assertTrue(run.get().dungeon().orElseThrow().layout().describe()
                            .equals(DungeonAssembler.assemble(kit(), 42).describe()), "plan de la partie différent");
                })
                .thenExecuteAfter(GAP, () -> helper.assertTrue(
                        service.onAction(op, action(CreatorAction.BACK, CreatorSpec.of(KIT, 42), "", -1))
                                == CreatorPlan.BACK, "retour refusé"))
                .thenExecute(() -> {
                    helper.assertTrue(runs.runOf(op.getUUID()).isEmpty(), "toujours dans la partie");
                    helper.assertTrue(run.get().phase() == RunPhase.ENDED, "partie non finie");
                    helper.assertTrue(!service.testing(op.getUUID()), "partie test gardée");
                    helper.assertTrue(op.distanceToSqr(x, y, z) < 0.01, "pas à la position d'édition : "
                            + op.position());
                })
                .thenWaitUntil(() -> {
                    BlockPos spawn = run.get().playerSpawn();
                    helper.assertTrue(helper.getLevel().getBlockState(spawn.below()).isAir(), "instance non nettoyée");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "creator_saved", timeoutTicks = CombatSupport.TIMEOUT)
    public static void savedDungeonIsListedAndPlayable(GameTestHelper helper) {
        CreatorService service = service();
        RunManager runs = CombatSupport.runs(helper);
        ServerPlayer op = op(helper, runs);
        String name = "Crypte du test " + op.getUUID().toString().substring(0, 4);
        String id = CreatedDungeon.idFor(name);
        CreatorSpec spec = new CreatorSpec(KIT, CreatorSpec.Mode.SEED, 7, 0, 0, 0, "", "", List.of());
        Layout expected = CreatorAssembly.layout(kit(), spec, 0);
        helper.assertTrue(service.onAction(op, action(CreatorAction.SAVE, spec, name, -1)) == CreatorPlan.SAVED,
                "enregistrement refusé : " + last(helper, op).message());
        helper.assertTrue(runs.dungeons().get(id).isPresent(), "absent des donjons");
        helper.assertTrue(runs.dungeons().get(id).orElseThrow().nameKey().equals(name), "nom perdu");
        com.arcadia.dungeon.archive.DeferredFiles.flush();
        helper.assertTrue(Files.isRegularFile(CreatorStore.path(op.server)), "fichier du monde absent");
        helper.assertTrue(last(helper, op).saved().stream().anyMatch(s -> s.id().equals(id)), "absent de la liste");
        AtomicReference<RunInstance> run = new AtomicReference<>();
        // Seed de partie quelconque : la seed fixée du donjon créé l'emporte.
        helper.assertTrue(runs.create(op, id, 123456).ok(), "partie refusée");
        helper.assertTrue(runs.start(op).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(op), "pas dans le donjon créé"))
                .thenExecute(() -> {
                    run.set(runs.runOf(op.getUUID()).orElseThrow());
                    helper.assertTrue(run.get().dungeon().orElseThrow().layout().describe().equals(expected.describe()),
                            "plan du donjon créé différent");
                    runs.stop(op.getUUID());
                })
                .thenExecuteAfter(GAP, () -> helper.assertTrue(
                        service.onAction(op, action(CreatorAction.DELETE, spec, name, -1)) == CreatorPlan.DELETED,
                        "suppression refusée"))
                .thenExecute(() -> helper.assertTrue(runs.dungeons().get(id).isEmpty(), "toujours listé"))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "creator")
    public static void nonOperatorIsRefused(GameTestHelper helper) {
        CreatorService service = service();
        RunManager runs = CombatSupport.runs(helper);
        ServerPlayer player = CombatSupport.player(helper, runs);
        for (int op = 0; op <= CreatorAction.LOAD; op++) {
            helper.assertTrue(service.onAction(player, action(op, CreatorSpec.of(KIT, 1), "Pirate", -1))
                    == CreatorPlan.REFUSED, "action " + op + " acceptée");
        }
        helper.assertTrue(SENT.getOrDefault(player.getUUID(), List.of()).isEmpty(), "réponse envoyée");
        helper.assertTrue(runs.runOf(player.getUUID()).isEmpty() && !service.testing(player.getUUID()),
                "partie lancée");
        helper.assertTrue(runs.dungeons().get(CreatedDungeon.idFor("Pirate")).isEmpty(), "donjon enregistré");
        helper.assertTrue(service.open(player) == CreatorPlan.REFUSED, "écran ouvert");
        helper.succeed();
    }

    /** Assemblage manuel d'un joueur : premier candidat utile à chaque pas, antichambre puis boss dès que permis. */
    static CreatorSpec manualToBoss(Kit kit) {
        CreatorSpec spec = new CreatorSpec(KIT, CreatorSpec.Mode.MANUAL, 3, 0, 0, 0, "", "", List.of());
        for (int guard = 0; guard < 20; guard++) {
            ManualAssembler.State state = ManualAssembler.replay(kit, spec);
            if (state.bossPlaced()) {
                return spec;
            }
            ManualAssembler.Door door = null;
            ManualAssembler.Candidate chosen = null;
            int best = 9;
            for (ManualAssembler.Door d : state.doors()) {
                for (ManualAssembler.Candidate c : ManualAssembler.candidates(kit, state, d, "")) {
                    PieceKind kind = kit.piece(c.piece()).kind();
                    int rank = kind == PieceKind.BOSS ? 0 : kind == PieceKind.ANTECHAMBER ? 1
                            : kind == PieceKind.DEAD_END ? 3 : 2;
                    if (rank < best) {
                        best = rank;
                        chosen = c;
                        door = d;
                    }
                }
            }
            if (chosen == null) {
                throw new AssertionError("aucun candidat");
            }
            List<CreatorSpec.Step> steps = new ArrayList<>(spec.steps());
            steps.add(new CreatorSpec.Step(door.piece(), door.exit(), chosen.piece(), chosen.rotation(), chosen.entry()));
            spec = spec.withSteps(steps);
        }
        throw new AssertionError("boss jamais atteint");
    }
}
