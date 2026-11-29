package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.world.InstanceMarkers;

/**
 * Base des pièges. Trois déclenchements : {@code cyclic} (tous les {@code interval}), {@code linked}
 * (par une trigger_zone) et {@code step} (un joueur dans la zone du piège, réarmé après
 * {@code interval}). Un déclenchement attend {@code delay} ticks avant le coup.
 */
public abstract class Trap extends Mechanism {

    enum Trigger { CYCLIC, LINKED, STEP }

    final Trigger trigger;
    final int interval;
    final int delay;
    /** Ticks avant de pouvoir repartir (cyclique : avant le prochain coup). */
    int cooldown;
    /** Ticks avant le coup en attente, -1 sans coup en attente. */
    int pending = -1;
    int fired;

    Trap(InstanceMarkers.Placed placed, int interval, int delay) {
        super(placed);
        String mode = placed.marker().params().text("trigger");
        this.trigger = "linked".equals(mode) ? Trigger.LINKED : "step".equals(mode) ? Trigger.STEP : Trigger.CYCLIC;
        this.interval = Math.max(1, interval);
        this.delay = Math.max(0, delay);
        this.cooldown = trigger == Trigger.CYCLIC ? this.interval : 0;
    }

    /** Nombre de coups portés depuis le début. */
    public int fired() {
        return fired;
    }

    @Override
    void tick(MarkerContext context) {
        if (cooldown > 0) {
            cooldown--;
        }
        if (pending >= 0 && pending-- == 0) {
            fired++;
            fire(context);
        }
        if (trigger == Trigger.CYCLIC && cooldown == 0 && pending < 0) {
            arm(context);
            cooldown = interval;
        }
    }

    @Override
    void scan(MarkerContext context) {
        if (trigger == Trigger.STEP && cooldown == 0 && pending < 0 && stepped(context)) {
            arm(context);
            cooldown = interval + delay;
        }
    }

    @Override
    void trigger(MarkerContext context) {
        if (trigger == Trigger.LINKED && pending < 0) {
            arm(context);
        }
    }

    private void arm(MarkerContext context) {
        pending = delay;
        if (delay > 0) {
            warn(context);
        }
    }

    /** Un joueur a mis le pied sur le piège. */
    boolean stepped(MarkerContext context) {
        return anyFeetInside(context);
    }

    /** Signal avant le coup, quand il y a un délai. */
    void warn(MarkerContext context) {}

    abstract void fire(MarkerContext context);
}
