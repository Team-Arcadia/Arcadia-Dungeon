package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.block.FragmentSteleBlockEntity;
import com.arcadia.dungeon.core.fragment.FragmentDefinition;
import com.arcadia.dungeon.fragment.FragmentService;
import com.arcadia.dungeon.fragment.FragmentSetup;
import com.arcadia.dungeon.fragment.FragmentStore;
import com.arcadia.dungeon.marker.FragmentMarker;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.net.FragmentState;
import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * Fragments de récit : données des Cimes, stèle posée par le marqueur, lecture par un joueur seul (texte jamais connu
 * d'un autre), expérience donnée une fois, magasin persistant, rien au tick. Espace {@code arcadia_dungeon_peaks}
 * ({@code -Pgametests=peaks}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_peaks")
@PrefixGameTestTemplate(false)
public final class FragmentGameTests {

    private static final String FIRST = "arcadia_dungeon:peaks_fragment_1";
    private static final String HIDDEN = "arcadia_dungeon:peaks_fragment_6";

    private FragmentGameTests() {}

    private static FragmentService service() {
        return FragmentSetup.SERVICE;
    }

    /** Les huit fragments des Cimes sont chargés, rangs 1 à 8, textes par clés de traduction. */
    @GameTest(template = "empty", batch = "peaks")
    public static void peaksFragmentsAreLoaded(GameTestHelper helper) {
        List<FragmentDefinition> peaks = service().definitions().all().stream()
                .filter(f -> f.dungeon().equals("arcadia_dungeon:peaks")).toList();
        helper.assertTrue(peaks.size() == 8, "8 fragments des Cimes attendus : " + peaks.size());
        for (int order = 1; order <= 8; order++) {
            int o = order;
            helper.assertTrue(peaks.stream().anyMatch(f -> f.order() == o
                    && f.id().equals("arcadia_dungeon:peaks_fragment_" + o)
                    && f.text().startsWith("arcadia_dungeon.fragment.")), "rang " + order + " absent");
        }
        FragmentState state = service().state(UUID.randomUUID(), "", 0);
        helper.assertTrue(state.total("arcadia_dungeon:peaks") == 8 && state.entries().isEmpty(),
                "codex d'un nouveau joueur : 8 à trouver, aucun texte");
        helper.succeed();
    }

    /** Le marqueur pose la stèle du mod (allure, orientation, fragment) par le travail du monde. */
    @GameTest(template = "empty", batch = "peaks")
    public static void markerPlacesTheStele(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 310);
        try {
            bench.build("""
                    [{ "id": "frag", "type": "fragment", "pos": [4, 5, 4], "facing": "south",
                       "params": { "fragment": "arcadia_dungeon:peaks_fragment_1", "style": "lectern" } },
                     { "id": "stele", "type": "fragment", "pos": [9, 5, 9],
                       "params": { "fragment": "arcadia_dungeon:peaks_fragment_2" } }]""");
            WorldWork.finishNowForTest();
            BlockState lectern = bench.state(4, 5, 4);
            helper.assertTrue(lectern.getBlock() instanceof FragmentSteleBlock, "pupitre non posé : " + lectern);
            helper.assertTrue(lectern.getValue(FragmentSteleBlock.STYLE) == FragmentSteleBlock.Style.LECTERN
                    && lectern.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.SOUTH
                    && lectern.getValue(FragmentSteleBlock.LIT), "allure ou orientation : " + lectern);
            BlockState stele = bench.state(9, 5, 9);
            helper.assertTrue(stele.getBlock() instanceof FragmentSteleBlock
                    && stele.getValue(FragmentSteleBlock.STYLE) == FragmentSteleBlock.Style.STELE, "stèle : " + stele);
            helper.assertTrue(bench.level.getBlockEntity(bench.at(4, 5, 4)) instanceof FragmentSteleBlockEntity be
                    && FIRST.equals(be.fragment()), "fragment non porté par le bloc");
            helper.assertTrue(bench.runtime.get().mechanism(0, "frag", FragmentMarker.class)
                    .map(FragmentMarker::isPlaced).orElse(false), "mécanisme non marqué posé");
        } finally {
            bench.release();
        }
        helper.succeed();
    }

    /** Un clic découvre le fragment pour ce joueur seul ; l'autre ne reçoit ni titre ni texte. Expérience une fois. */
    @GameTest(template = "empty", batch = "peaks")
    public static void readingDiscoversForThatPlayerOnly(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 311);
        MinecraftServer server = bench.level.getServer();
        try {
            bench.build("""
                    [{ "id": "frag", "type": "fragment", "pos": [4, 5, 4],
                       "params": { "fragment": "arcadia_dungeon:peaks_fragment_6" } }]""");
            WorldWork.finishNowForTest();
            var reader = bench.player(4, 5, 6);
            var other = bench.player(6, 5, 6);
            BlockPos pos = bench.at(4, 5, 4);
            helper.assertTrue(service().onUse(reader, pos, InteractionHand.MAIN_HAND), "clic non pris");
            FragmentStore store = FragmentStore.get(server);
            helper.assertTrue(store.has(reader.getUUID(), HIDDEN), "fragment non découvert");
            helper.assertFalse(store.has(other.getUUID(), HIDDEN), "découvert pour un autre joueur");
            FragmentState mine = service().state(reader.getUUID(), "", 0);
            FragmentState theirs = service().state(other.getUUID(), "", 0);
            helper.assertTrue(mine.entry(HIDDEN) != null && mine.entry(HIDDEN).text().endsWith("peaks_fragment_6.text"),
                    "texte absent du codex du lecteur");
            helper.assertTrue(theirs.entry(HIDDEN) == null && theirs.entries().isEmpty(),
                    "texte envoyé à un joueur qui ne l'a pas lu");
            helper.assertTrue(theirs.total("arcadia_dungeon:peaks") == 8, "compte du codex");
            // Expérience : donnée à la première lecture seulement.
            int xp = service().definitions().get(FIRST).map(FragmentDefinition::xp).orElse(-1);
            helper.assertTrue(service().read(other, FIRST) == xp && xp > 0, "expérience de première lecture");
            helper.assertTrue(service().read(other, FIRST) == 0, "expérience donnée deux fois");
            helper.assertTrue(service().read(reader, HIDDEN) == 0, "relire redonne de l'expérience");
            // Trop loin : le clic est pris mais rien n'est lu.
            var far = bench.player(14, 5, 14);
            service().onUse(far, pos, InteractionHand.MAIN_HAND);
            helper.assertFalse(store.has(far.getUUID(), HIDDEN), "lu de trop loin");
            store.remove(reader.getUUID(), HIDDEN);
            store.remove(other.getUUID(), FIRST);
        } finally {
            bench.release();
        }
        helper.succeed();
    }

    /** Les fragments découverts sont écrits dans le fichier du joueur et relus après fermeture. */
    @GameTest(template = "empty", batch = "peaks")
    public static void discoveriesPersist(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("arcadia_dungeon/test_fragments");
        UUID id = UUID.randomUUID();
        PlayerData data = PlayerData.open(server, dir);
        try {
            helper.assertTrue(FragmentStore.of(data).add(id, FIRST), "ajout refusé");
            helper.assertFalse(FragmentStore.of(data).add(id, FIRST), "doublon accepté");
            FragmentStore.of(data).add(id, HIDDEN);
        } finally {
            data.close();
        }
        PlayerData again = PlayerData.open(server, dir);
        try {
            FragmentStore store = FragmentStore.of(again);
            helper.assertTrue(store.has(id, FIRST) && store.has(id, HIDDEN) && store.discovered(id).size() == 2,
                    "découvertes perdues : " + store.discovered(id));
        } finally {
            again.close();
        }
        helper.succeed();
    }

    /** Rien au tick : le mécanisme n'a ni tick ni examen de présence (lecture au clic seulement). */
    @GameTest(template = "empty", batch = "peaks")
    public static void nothingRunsAtTick(GameTestHelper helper) {
        for (String name : new String[] {"tick", "scan"}) {
            try {
                FragmentMarker.class.getDeclaredMethod(name, MarkerContext.class);
                helper.fail("FragmentMarker." + name + " ne doit pas exister");
            } catch (NoSuchMethodException expected) {
                // attendu
            }
        }
        helper.succeed();
    }
}
