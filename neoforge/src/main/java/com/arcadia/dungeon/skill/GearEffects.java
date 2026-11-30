package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.gear.GearBonuses;
import com.arcadia.dungeon.core.run.RunPhase;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * Effets de l'équipement de donjon et des talents sur le combat d'un joueur entré dans une partie active : dégâts en plus, coups
 * critiques, vol de vie, énergie rendue à chaque ennemi vaincu. Hors donjon, aucun état : rien ne s'applique.
 */
public final class GearEffects {

    private GearEffects() {}

    /**
     * Dégâts infligés par un joueur à un mob, après les bonus d'enchaînement.
     *
     * @param roll tirage du critique, de 0 (inclus) à 100 (exclu)
     * @return les dégâts à appliquer
     */
    public static float outgoing(SkillService skills, LivingEntity victim, DamageSource source, float amount, int roll) {
        SkillState state = attacker(skills, source);
        if (state == null || victim instanceof ServerPlayer || amount <= 0) {
            return amount;
        }
        GearBonuses gear = state.gear;
        // Équipement et talents s'ajoutent : +25 % et +10 % font +35 %.
        double dealt = amount * (gear.damageFactor() + state.talents.damage() / 100.0);
        if (roll < gear.crit() + state.talents.crit()) {
            dealt *= GearBonuses.CRIT_MULTIPLIER;
        }
        if (gear.lifesteal() > 0 && state.player.isAlive()) {
            state.player.heal((float) (dealt * gear.lifesteal() / 100.0));
        }
        return (float) dealt;
    }

    /** Un ennemi de la partie vaincu par le joueur : énergie rendue. */
    public static void killed(SkillService skills, LivingEntity victim, DamageSource source) {
        SkillState state = attacker(skills, source);
        if (state != null && state.gear.energyOnKill() > 0 && MobSpawner.tokenOf(victim) != null) {
            state.restoreEnergy(state.gear.energyOnKill());
        }
    }

    private static SkillState attacker(SkillService skills, DamageSource source) {
        // La morsure du familier n'est pas un coup du joueur : ni son équipement ni ses talents ne s'y ajoutent.
        if (!(source.getEntity() instanceof ServerPlayer player) || Familiars.isBite(source)) {
            return null;
        }
        SkillState state = skills.state(player.getUUID()).orElse(null);
        return state != null && state.run.phase() == RunPhase.ACTIVE && state.run.hasEntered(player.getUUID())
                ? state : null;
    }
}
