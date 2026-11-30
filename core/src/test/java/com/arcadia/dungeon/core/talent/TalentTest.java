package com.arcadia.dungeon.core.talent;

import com.arcadia.dungeon.core.TestData;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.clazz.SkillEffect;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.progression.Levels;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TalentTest {

    private static TalentTree tree(String name) {
        return TalentParser.parse("arcadia_dungeon:" + name, TestData.read("dungeon_talent/" + name + ".json"));
    }

    private static TalentBuild buy(TalentTree tree, TalentBuild build, int level, String... nodes) {
        for (String node : nodes) {
            Talents.Result result = Talents.buy(tree, build, level, node);
            assertEquals(TalentAnswer.OK, result.answer(), node);
            build = result.build();
        }
        return build;
    }

    @Test
    void shipsOneTreePerClass() throws IOException {
        try (Stream<Path> files = Files.list(TestData.directory("dungeon_talent"))) {
            assertEquals(List.of("engineer.json", "guardian.json", "hunter.json", "mage.json"),
                    files.map(f -> f.getFileName().toString()).sorted().toList());
        }
    }

    @ParameterizedTest
    @CsvSource({"guardian, SLAM", "mage, METEOR", "engineer, OVERCLOCK", "hunter, MARK"})
    void bundledTreesFitTheirClass(String name, SkillEffect unlocked) {
        TalentTree tree = tree(name);
        ClassDefinition definition = TestData.bundledClass(name);
        assertEquals(List.of(), tree.problems(definition));
        assertTrue(tree.nodes().size() >= 10 && tree.nodes().size() <= 12, "nœuds : " + tree.nodes().size());
        assertEquals(List.of(unlocked), tree.skills().stream().map(SkillDefinition::effect).toList());
        // Au niveau maximal, on ne peut pas tout prendre : il faut choisir.
        assertTrue(tree.totalRanks() > Talents.points(Levels.MAX_LEVEL), "rangs : " + tree.totalRanks());
    }

    @Test
    void buyingFollowsPointsLinksAndLevels() {
        TalentTree tree = tree("mage");
        TalentBuild build = TalentBuild.EMPTY;
        assertEquals(TalentAnswer.LOCKED, Talents.check(tree, build, 5, "mending"));
        assertEquals(TalentAnswer.UNKNOWN, Talents.check(tree, build, 5, "nothing"));
        build = buy(tree, build, 2, "insight", "insight");
        assertEquals(TalentAnswer.NO_POINTS, Talents.check(tree, build, 2, "insight"));
        build = buy(tree, build, 3, "insight");
        assertEquals(TalentAnswer.MAXED, Talents.check(tree, build, 10, "insight"));
        build = buy(tree, build, 10, "mending", "potency");
        assertEquals(TalentAnswer.LEVEL, Talents.check(tree, build, 5, "starfall"));
        assertEquals(TalentAnswer.OK, Talents.check(tree, build, 6, "starfall"));
        Talents.Result refused = Talents.buy(tree, build, 5, "starfall");
        assertSame(build, refused.build());
        assertEquals(5, build.spent());
        assertEquals(Levels.MAX_LEVEL, Talents.points(Levels.MAX_LEVEL));
    }

    @Test
    void unlockedSkillGoesInEitherSlotAndSwaps() {
        TalentTree tree = tree("mage");
        ClassDefinition mage = TestData.bundledClass("mage");
        TalentBuild build = buy(tree, TalentBuild.EMPTY, 6, "insight", "mending", "potency");
        assertEquals(TalentAnswer.NOT_UNLOCKED, Talents.assign(tree, mage, build, 1, "meteor").answer());
        assertEquals(TalentAnswer.UNKNOWN, Talents.assign(tree, mage, build, 1, "turret").answer());
        assertEquals(TalentAnswer.BAD_SLOT, Talents.assign(tree, mage, build, 2, "bolt").answer());
        build = buy(tree, build, 6, "starfall");
        build = Talents.assign(tree, mage, build, 1, "meteor").build();
        assertEquals(List.of("bolt", "meteor"), Talents.slots(tree, mage, build));
        build = Talents.assign(tree, mage, build, 0, "meteor").build();
        assertEquals(List.of("meteor", "bolt"), Talents.slots(tree, mage, build));
        TalentLoadout loadout = Talents.loadout(tree, mage, build, 6);
        assertEquals(SkillEffect.METEOR, loadout.skill(0).effect());
        // Réinitialisation : tout rendu, emplacements de la classe.
        TalentBuild reset = Talents.reset();
        assertEquals(0, reset.spent());
        assertEquals(List.of("bolt", "healing_circle"), Talents.slots(tree, mage, reset));
    }

    @Test
    void familiarTalentsAddUpAndCap() {
        TalentTree tree = tree("hunter");
        ClassDefinition hunter = TestData.bundledClass("hunter");
        assertEquals(TalentLoadout.Familiar.NONE, Talents.loadout(tree, hunter, TalentBuild.EMPTY, 1).familiar());
        TalentBuild build = buy(tree, TalentBuild.EMPTY, 20, "keen_eye", "bonded_core", "bonded_core", "bonded_core",
                "honed_fangs", "honed_fangs", "swift_rebuild", "swift_rebuild", "fletching", "hunters_mark",
                "patient_stalk", "pack_instinct");
        TalentLoadout.Familiar familiar = Talents.loadout(tree, hunter, build, 20).familiar();
        assertEquals(45, familiar.health());
        assertEquals(50, familiar.damage());
        assertEquals(30, familiar.respawn());
        assertEquals(1.45, familiar.healthFactor(), 1e-9);
        assertEquals(0.7, familiar.respawnFactor(), 1e-9);
        assertEquals(0.4, new TalentLoadout.Familiar(0, 0, 90).respawnFactor(), 1e-9);
    }

    @Test
    void loadoutAppliesBonusesAndSkillChanges() {
        TalentTree tree = tree("mage");
        ClassDefinition mage = TestData.bundledClass("mage");
        TalentBuild build = buy(tree, TalentBuild.EMPTY, 12, "insight", "insight", "potency", "potency",
                "sharpened", "sharpened", "thrift", "mending", "serenity");
        TalentLoadout loadout = Talents.loadout(tree, mage, build, 12);
        assertEquals(20, loadout.energy());
        assertEquals(10, loadout.damage());
        assertEquals(10, loadout.regen());
        SkillDefinition bolt = loadout.skill(0);
        assertEquals(mage.skill(0).param("damage") * 1.4, bolt.param("damage"), 1e-9);
        assertEquals(mage.skill(0).cost() * 0.85, bolt.cost(), 1e-9);
        SkillDefinition heal = loadout.skill(1);
        assertEquals(Math.round(mage.skill(1).cooldownTicks() * 0.85), heal.cooldownTicks());
        assertEquals(mage.skill(1).params(), heal.params());
        TalentLoadout none = Talents.loadout(null, mage, build, 12);
        assertEquals(mage.skills(), none.skills());
        assertEquals(0, none.damage());
    }

    @Test
    void savedChoicesAreSanitizedWhenDataChanges() {
        TalentTree tree = tree("guardian");
        ClassDefinition guardian = TestData.bundledClass("guardian");
        TalentBuild stale = new TalentBuild(Map.of("vigor", 9, "gone", 2), List.of("charge", "slam"));
        TalentBuild clean = Talents.sanitize(tree, guardian, stale, 10);
        assertEquals(Map.of("vigor", 3), clean.ranks());
        assertEquals(List.of("charge", "ward"), clean.slots());
        // Plus de rangs que de points, ou prérequis perdu : tout est rendu.
        assertEquals(TalentBuild.EMPTY, Talents.sanitize(tree, guardian,
                new TalentBuild(Map.of("vigor", 3), List.of()), 2));
        assertEquals(TalentBuild.EMPTY, Talents.sanitize(tree, guardian,
                new TalentBuild(Map.of("might", 1), List.of()), 5));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"max_rank\": 3, \"value\": 3}|\"max_rank\": 3, \"value\": 300}",
            "\"column\": 2, \"row\": 0|\"column\": 9, \"row\": 0",
            "\"effect\": \"health\"|\"effect\": \"flying\"",
            "\"requires\": [\"vigor\"]|\"requires\": [\"nowhere\"]",
            "\"id\": \"vigor\", \"column\": 2|\"id\": \"vigor\", \"bonus\": 1, \"column\": 2"
    })
    void rejectsBrokenTrees(String change) {
        String[] parts = change.split("\\|");
        String json = TestData.edit(TestData.read("dungeon_talent/guardian.json"), parts[0], parts[1]);
        assertThrows(DataException.class, () -> TalentParser.parse("arcadia_dungeon:guardian", json));
    }

    @Test
    void rejectsSkillChangesOutOfBounds() {
        String json = TestData.edit(TestData.read("dungeon_talent/guardian.json"),
                "\"skill\": \"charge\", \"param\": \"damage\"", "\"skill\": \"charge\", \"param\": \"wings\"");
        TalentTree tree = TalentParser.parse("arcadia_dungeon:guardian", json);
        assertTrue(!tree.problems(TestData.bundledClass("guardian")).isEmpty());
        assertTrue(!tree("guardian").problems(TestData.bundledClass("mage")).isEmpty());
    }

    /** L'arbre reste dans les bornes du paquet d'état envoyé au client (sinon déconnexion). */
    @Test
    void treeFitsTheStatePacket() {
        TalentTree tree = tree("guardian");
        TalentNode first = tree.nodes().getFirst();
        java.util.List<TalentNode> nodes = new java.util.ArrayList<>(tree.nodes());
        nodes.add(new TalentNode("wide", first.column(), first.row(), 1,
                java.util.Collections.nCopies(TalentTree.MAX_REQUIRES + 1, first.id()), 1, first.effect(),
                first.skill(), first.param(), first.value()));
        DataException requires = assertThrows(DataException.class,
                () -> new TalentTree(tree.classId(), tree.skills(), nodes));
        assertTrue(requires.getMessage().contains("au plus " + TalentTree.MAX_REQUIRES), requires.getMessage());
        java.util.List<SkillDefinition> skills = new java.util.ArrayList<>();
        for (int i = 0; i <= TalentTree.MAX_SKILLS - ClassDefinition.SKILL_SLOTS; i++) {
            skills.addAll(tree.skills());
        }
        DataException many = assertThrows(DataException.class,
                () -> new TalentTree(tree.classId(), skills, tree.nodes()));
        assertTrue(many.getMessage().contains("compétences dans l'arbre"), many.getMessage());
    }
}
