package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerPlayer;

/** Prévenu à chaque compétence réussie, pour les effets visuels. Le service n'en dépend pas. */
@FunctionalInterface
public interface SkillFxSink {

    SkillFxSink NONE = (run, caster, skill) -> {};

    void skillCast(RunInstance run, ServerPlayer caster, SkillDefinition skill);

    /**
     * Point d'arrivée d'une compétence (fin de charge, cible du trait, centre de la bombe, tir de tourelle).
     * Facultatif.
     */
    default void skillImpact(RunInstance run, ServerPlayer caster, SkillDefinition skill, double x, double y,
                             double z) {}

    /**
     * Effet d'une attaque de base (missile, coup d'arme) : {@code effectId} complet, {@code phase} libre
     * (0 à 15), envoyé au lanceur aussi si {@code toCaster}. Facultatif.
     */
    default void attackFx(RunInstance run, ServerPlayer caster, String effectId, int phase, double x, double y,
                          double z, long seed, boolean toCaster) {}
}
