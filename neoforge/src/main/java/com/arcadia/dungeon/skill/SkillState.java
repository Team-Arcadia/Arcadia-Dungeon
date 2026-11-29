package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** État de compétences d'un joueur entré dans une partie : énergie, recharges, charge en cours. */
public final class SkillState {

    final RunInstance run;
    final ServerPlayer player;
    final ClassDefinition definition;
    final int level;
    final double maxEnergy;
    double energy;
    final int[] cooldowns = new int[ClassDefinition.SKILL_SLOTS];
    /** Ticks restants de la charge ; les mobs déjà touchés ne le sont qu'une fois. */
    int chargeTicks;
    final Set<UUID> chargeHits = new HashSet<>();
    /** Heure de jeu à partir de laquelle le sort de base est de nouveau prêt. */
    long basicReadyAt;

    SkillState(RunInstance run, ServerPlayer player, ClassDefinition definition, int level) {
        this.run = run;
        this.player = player;
        this.definition = definition;
        this.level = level;
        this.maxEnergy = definition.stats().energyAt(level);
        this.energy = maxEnergy;
    }

    public ClassDefinition definition() {
        return definition;
    }

    public int level() {
        return level;
    }

    public double energy() {
        return energy;
    }

    public double maxEnergy() {
        return maxEnergy;
    }

    /** Ticks avant que la compétence de cet emplacement soit de nouveau utilisable. */
    public int cooldown(int slot) {
        return cooldowns[slot];
    }

    /** Appelé chaque tick de la partie : énergie rendue, recharges qui avancent. Aucune allocation. */
    void tick() {
        energy = Math.min(maxEnergy, energy + definition.energyRegenPerSecond() / 20.0);
        for (int slot = 0; slot < cooldowns.length; slot++) {
            if (cooldowns[slot] > 0) {
                cooldowns[slot]--;
            }
        }
    }

    /** Pour les tests : l'énergie à une valeur donnée. */
    public void setEnergy(double value) {
        energy = Math.max(0, Math.min(maxEnergy, value));
    }

    /** Pour les tests : recharges remises à zéro. */
    public void resetCooldowns() {
        java.util.Arrays.fill(cooldowns, 0);
        basicReadyAt = 0;
    }
}
