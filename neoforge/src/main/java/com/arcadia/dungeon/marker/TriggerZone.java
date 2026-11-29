package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.world.InstanceMarkers;

import java.util.List;

/** Zone qui déclenche ses liens (porte, piège, vague) quand un joueur y a les pieds. */
public final class TriggerZone extends Mechanism {

    private final List<Mechanism> targets;
    private final boolean once;
    private final int cooldownTicks;
    private boolean fired;
    private int cooldown;
    private int count;

    TriggerZone(InstanceMarkers.Placed placed, List<Mechanism> targets) {
        super(placed);
        this.targets = List.copyOf(targets);
        this.once = placed.marker().params().bool("once");
        this.cooldownTicks = placed.marker().params().ticks("cooldown_seconds");
    }

    /** Déclenchements depuis le début. */
    public int count() {
        return count;
    }

    @Override
    void scan(MarkerContext context) {
        if (once && fired) {
            return;
        }
        if (cooldown > 0) {
            cooldown -= MarkerRuntime.SCAN;
            return;
        }
        if (!anyFeetInside(context)) {
            return;
        }
        fired = true;
        count++;
        cooldown = cooldownTicks;
        for (int i = 0; i < targets.size(); i++) {
            targets.get(i).trigger(context);
        }
    }
}
