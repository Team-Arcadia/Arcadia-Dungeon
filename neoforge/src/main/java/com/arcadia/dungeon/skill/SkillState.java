package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.gear.GearBonuses;
import com.arcadia.dungeon.core.talent.TalentLoadout;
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
    /** Bonus de l'équipement de donjon pris à l'entrée. */
    final GearBonuses gear;
    /** Talents pris à l'entrée : bonus et les deux compétences actives, déjà modifiées. */
    final TalentLoadout talents;
    final double maxEnergy;
    double energy;
    final int[] cooldowns = new int[ClassDefinition.SKILL_SLOTS];
    /** Ticks restants de la charge ; les mobs déjà touchés ne le sont qu'une fois. */
    int chargeTicks;
    final Set<UUID> chargeHits = new HashSet<>();
    /** Heure de jeu à partir de laquelle le sort de base est de nouveau prêt. */
    long basicReadyAt;
    /** Ticks restants du surrégime (énergie multipliée, recharges deux fois plus vite). */
    int overclockTicks;
    double overclockRegen = 1;
    /** Astre en chute : ticks avant l'impact, point visé, compétence lancée ({@code null} : aucun). */
    int meteorTicks;
    double meteorX;
    double meteorY;
    double meteorZ;
    SkillDefinition meteor;
    long meteorSeed;

    SkillState(RunInstance run, ServerPlayer player, ClassDefinition definition, int level, GearBonuses gear) {
        this(run, player, definition, level, gear, TalentLoadout.base(definition));
    }

    SkillState(RunInstance run, ServerPlayer player, ClassDefinition definition, int level, GearBonuses gear,
               TalentLoadout talents) {
        this.run = run;
        this.player = player;
        this.definition = definition;
        this.level = level;
        this.gear = gear;
        this.talents = talents;
        this.maxEnergy = definition.stats().energyAt(level) + gear.energy() + talents.energy();
        this.energy = maxEnergy;
    }

    public ClassDefinition definition() {
        return definition;
    }

    public int level() {
        return level;
    }

    public GearBonuses gear() {
        return gear;
    }

    public TalentLoadout talents() {
        return talents;
    }

    /** Compétence de cet emplacement, talents compris. */
    public SkillDefinition skill(int slot) {
        return talents.skill(slot);
    }

    /** Vrai pendant le surrégime. */
    public boolean overclocked() {
        return overclockTicks > 0;
    }

    /** Recharge pleine de la compétence de cet emplacement, talents, passif et équipement compris. */
    public int cooldownMax(int slot) {
        return gear.cooldownTicks(definition.cooldownTicks(skill(slot)));
    }

    /** Énergie rendue (effet d'équipement), sans dépasser le maximum. */
    void restoreEnergy(double amount) {
        energy = Math.min(maxEnergy, energy + amount);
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
        boolean overclock = overclockTicks > 0;
        double regen = definition.energyRegenPerSecond() * talents.regenFactor() * (overclock ? overclockRegen : 1);
        energy = Math.min(maxEnergy, energy + regen / 20.0);
        int step = overclock ? 2 : 1;
        for (int slot = 0; slot < cooldowns.length; slot++) {
            cooldowns[slot] = Math.max(0, cooldowns[slot] - step);
        }
        if (overclock) {
            overclockTicks--;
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
        overclockTicks = 0;
    }
}
