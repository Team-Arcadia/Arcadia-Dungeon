package com.vyrriox.arcadiadungeon.dungeon;

import com.vyrriox.arcadiadungeon.config.DungeonConfig;

import java.util.List;

/**
 * How a run ended for one player.
 *
 * @param previousBest their record in seconds before this run, 0 when they had never cleared the dungeon
 * @param team         names of those who were there at the end, this player included
 * @param loot         still filling up when the player is dead: their rewards wait for the respawn
 * @param showFrom     server tick from which it may be shown
 *
 * @author vyrriox
 */
public record RunResult(DungeonConfig dungeon, Ending ending, long seconds, long previousBest,
                        List<String> team, RunLoot loot, int showFrom) {

    /** The player is still clicking at a boss, or at the respawn button, when a run ends. */
    public static final int DELAY_TICKS = 30;

    public enum Ending { CLEARED, TIME_UP, NO_LIVES, BOSS_LOST }

    public RunResult shownFrom(int tick) {
        return new RunResult(dungeon, ending, seconds, previousBest, team, loot, tick);
    }

    public boolean isRecord() {
        return ending == Ending.CLEARED && previousBest > 0 && seconds < previousBest;
    }
}
