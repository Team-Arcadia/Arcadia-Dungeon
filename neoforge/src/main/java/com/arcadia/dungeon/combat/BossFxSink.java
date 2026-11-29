package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

/**
 * Prévenu des moments visuels du boss (apparition, alerte avant un coup lourd, phase 2, mort), pour les
 * effets. Le combat n'en dépend pas. {@code event} : une constante de
 * {@link com.arcadia.dungeon.core.fx.BossTimelines}.
 */
@FunctionalInterface
public interface BossFxSink {

    BossFxSink NONE = (run, viewers, event, x, y, z, yaw, bossId) -> {};

    void bossFx(RunInstance run, List<ServerPlayer> viewers, String event, double x, double y, double z, float yaw,
                UUID bossId);
}
