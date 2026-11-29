package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.BossFxSink;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Envoie les moments du boss en {@link SkillFx} ({@code arcadia_dungeon:boss_*}, lanceur = le boss) aux
 * joueurs entrés de la partie qui sont dans le niveau du donjon. Hors partie, le combat n'appelle jamais ceci.
 */
public final class BossFxSender implements BossFxSink {

    private final NetServer net;

    public BossFxSender(NetServer net) {
        this.net = net;
    }

    public static String effectId(String event) {
        return ArcadiaDungeon.MOD_ID + ":" + event;
    }

    @Override
    public void bossFx(RunInstance run, List<ServerPlayer> viewers, String event, double x, double y, double z,
                       float yaw, UUID bossId) {
        ServerLevel level = run.level().orElse(null);
        if (level == null || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return;
        }
        SkillFx fx = new SkillFx(effectId(event), SkillFx.CAST, x, y, z, yaw, ThreadLocalRandom.current().nextLong(),
                bossId, level.getGameTime());
        for (int i = 0; i < viewers.size(); i++) {
            ServerPlayer viewer = viewers.get(i);
            if (viewer.level() == level && run.hasEntered(viewer.getUUID())) {
                net.send(viewer, fx);
            }
        }
    }
}
