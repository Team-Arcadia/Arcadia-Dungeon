package com.arcadia.dungeon.run;

/** Mise en forme des durées. */
public final class RunTime {

    private RunTime() {}

    /** {@code mm:ss}, ou {@code h:mm:ss} au-delà d'une heure. */
    public static String format(long ticks) {
        long seconds = Math.max(0, ticks) / 20;
        long hours = seconds / 3600;
        long minutes = seconds / 60 % 60;
        long rest = seconds % 60;
        return hours > 0
                ? String.format("%d:%02d:%02d", hours, minutes, rest)
                : String.format("%02d:%02d", minutes, rest);
    }
}
