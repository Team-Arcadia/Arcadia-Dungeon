package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.run.RunInstance;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;

/**
 * Marques du chasseur : un mob marqué prend {@code damage_multiplier} fois plus de dégâts des joueurs de sa partie
 * (et de leurs familiers, comptés comme leurs coups) jusqu'à l'échéance. Un seul marqueur par mob : une nouvelle
 * marque remplace l'ancienne. Oubliées en fin de partie et au départ du marqueur.
 */
final class HunterMarks {

    private record Mark(RunInstance run, UUID owner, long until, double multiplier) {}

    private final Map<UUID, Mark> marks = new HashMap<>();

    void mark(RunInstance run, UUID owner, LivingEntity mob, int ticks, double multiplier) {
        marks.put(mob.getUUID(), new Mark(run, owner, mob.level().getGameTime() + ticks, multiplier));
    }

    /** Facteur des dégâts reçus par {@code victim} d'un joueur de la partie {@code run} ; 1 sans marque. */
    double factor(RunInstance run, LivingEntity victim) {
        Mark mark = marks.get(victim.getUUID());
        if (mark == null) {
            return 1;
        }
        if (victim.level().getGameTime() >= mark.until() || !victim.isAlive()) {
            marks.remove(victim.getUUID());
            return 1;
        }
        return mark.run() == run ? mark.multiplier() : 1;
    }

    boolean marked(LivingEntity victim) {
        Mark mark = marks.get(victim.getUUID());
        return mark != null && victim.level().getGameTime() < mark.until();
    }

    void remove(RunInstance run, UUID owner) {
        for (Iterator<Mark> it = marks.values().iterator(); it.hasNext(); ) {
            Mark mark = it.next();
            if (mark.run() == run && (owner == null || mark.owner().equals(owner))) {
                it.remove();
            }
        }
    }

    void clear() {
        marks.clear();
    }
}
