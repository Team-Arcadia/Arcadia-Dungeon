package com.arcadia.dungeon.core.run;

import com.arcadia.dungeon.core.TestKits;
import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.arcadia.dungeon.core.dungeon.RewardDefinition;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.Points;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.PieceKind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewardsTest {

    private static final RewardDefinition DEFINITION =
            new RewardDefinition(15, 100, 50, 0.5, List.of(new ItemReward("minecraft:emerald", 4)));
    private static final String CLASS = "arcadia_dungeon:mage";

    @Test
    void victoryGivesRoomsBossBonusAndItems() {
        PlayerReward reward = Rewards.compute(DEFINITION, CLASS, Outcome.VICTORY, 4, true);
        assertEquals(60 + 100 + 50, reward.xp());
        assertEquals(DEFINITION.items(), reward.items());
        assertEquals(CLASS, reward.classId());
    }

    @Test
    void defeatKeepsAPartOfTheEarnedExperienceRoundedDown() {
        PlayerReward reward = Rewards.compute(DEFINITION, CLASS, Outcome.DEFEAT, 3, false);
        assertEquals(22, reward.xp());
        assertTrue(reward.items().isEmpty());
        assertEquals(0, Rewards.compute(DEFINITION, CLASS, Outcome.DEFEAT, 0, false).xp());
    }

    @Test
    void abandonGivesNothing() {
        PlayerReward reward = Rewards.compute(DEFINITION, CLASS, Outcome.ABANDON, 10, true);
        assertEquals(0, reward.xp());
        assertTrue(reward.items().isEmpty());
    }

    @Test
    void combatRoomsExcludeStartAndBoss() {
        Layout layout = DungeonAssembler.assemble(TestKits.bundled(), 42);
        List<Integer> rooms = RunRooms.combatRooms(layout);
        assertFalse(rooms.isEmpty());
        for (int i = 0; i < layout.pieces().size(); i++) {
            PlacedPiece piece = layout.pieces().get(i);
            PieceKind kind = piece.definition().kind();
            boolean expected = kind != PieceKind.START && kind != PieceKind.BOSS
                    && (!piece.points(Points.WAVE_SPAWNS).isEmpty()
                        || piece.definition().hasMarker(MarkerType.MOB_SPAWN));
            assertEquals(expected, rooms.contains(i), piece.definition().id());
        }
    }
}
