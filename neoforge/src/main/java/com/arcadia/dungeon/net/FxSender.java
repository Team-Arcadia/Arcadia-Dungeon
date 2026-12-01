package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.skill.SkillFxSink;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Envoie {@link SkillFx} aux joueurs de la même partie, entrés, dans le même niveau et à moins de
 * {@value #RANGE} blocs du lanceur. Hors partie, le service des compétences n'appelle jamais ceci.
 */
public final class FxSender implements SkillFxSink {

    /** Distance par défaut ; le réglage serveur {@code fxRange} la remplace. */
    public static final double RANGE = 64;

    private static double rangeSqr() {
        double range = com.arcadia.dungeon.server.ServerSettings.fxRange();
        return range * range;
    }

    private final RunManager runs;
    private final NetServer net;

    public FxSender(RunManager runs, NetServer net) {
        this.runs = runs;
        this.net = net;
    }

    /** Identifiant d'effet d'une compétence : {@code arcadia_dungeon:<effet>}. */
    public static String effectId(SkillDefinition skill) {
        return ArcadiaDungeon.MOD_ID + ":" + skill.effect().name().toLowerCase(Locale.ROOT);
    }

    @Override
    public void skillCast(RunInstance run, ServerPlayer caster, SkillDefinition skill) {
        send(run, caster, new SkillFx(effectId(skill), SkillFx.CAST, caster.getX(), caster.getY(), caster.getZ(),
                caster.getYRot(), ThreadLocalRandom.current().nextLong(), caster.getUUID(),
                caster.level().getGameTime()));
    }

    @Override
    public void skillImpact(RunInstance run, ServerPlayer caster, SkillDefinition skill, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return;
        }
        send(run, caster, new SkillFx(effectId(skill), SkillFx.IMPACT, x, y, z, caster.getYRot(),
                ThreadLocalRandom.current().nextLong(), caster.getUUID(), caster.level().getGameTime()));
    }

    @Override
    public void attackFx(RunInstance run, ServerPlayer caster, String effectId, int phase, double x, double y,
                         double z, long seed, boolean toCaster) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || phase < 0
                || phase > SkillFx.MAX_PHASE) {
            return;
        }
        send(run, caster, new SkillFx(effectId, phase, x, y, z, caster.getYRot(), seed, caster.getUUID(),
                caster.level().getGameTime()), toCaster);
    }

    private void send(RunInstance run, ServerPlayer caster, SkillFx fx) {
        send(run, caster, fx, true);
    }

    private void send(RunInstance run, ServerPlayer caster, SkillFx fx, boolean toCaster) {
        List<RunPlayer> members = run.run().players();
        for (int i = 0; i < members.size(); i++) {
            RunPlayer member = members.get(i);
            if (!run.hasEntered(member.id())) {
                continue;
            }
            boolean self = member.id().equals(caster.getUUID());
            if (self && !toCaster) {
                continue;
            }
            ServerPlayer viewer = self ? caster : runs.player(member.id());
            if (viewer != null && viewer.level() == caster.level() && viewer.distanceToSqr(caster) <= rangeSqr()) {
                net.send(viewer, fx);
            }
        }
    }
}
