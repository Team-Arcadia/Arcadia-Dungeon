package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.RubbleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Gravats d'un éboulement côté client ({@link RubbleEntity}) : jauge du dégagement en volume au-dessus du tas (anneau de
 * pierres d'ambre qui s'allument une à une, halo qui bat plus vite à mesure qu'on approche), gerbe d'éclats et d'ambre à
 * chaque coup compté, poussière qui s'élève des fissures et, quand le tas cède, nuage de poussière et secousse légère
 * (options d'effets du client respectées par {@link ScreenFx}). Sans allocation par image.
 */
public final class RubbleFx {

    private static final int MAX = 16;
    /** Pierres de la jauge au plus (les coups demandés au-delà sont regroupés). */
    private static final int PIPS = 12;
    private static final List<RubbleEntity> PILES = new ArrayList<>();
    private static final int[] SEEN = new int[MAX];
    private static final int[] STATE = new int[MAX];

    private RubbleFx() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(ModEntities.RUBBLE.get(), NoopRenderer::new));
        FxEngine.ambient(new Layer());
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getLevel().isClientSide() && event.getEntity() instanceof RubbleEntity rubble
                    && PILES.size() < MAX) {
                SEEN[PILES.size()] = rubble.hits();
                STATE[PILES.size()] = rubble.state();
                PILES.add(rubble);
            }
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getLevel().isClientSide()) {
                left(event.getEntity());
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> PILES.clear());
    }

    private static void left(Entity entity) {
        int i = PILES.indexOf(entity);
        if (i < 0) {
            return;
        }
        PILES.remove(i);
        for (int k = i; k < PILES.size(); k++) {
            SEEN[k] = SEEN[k + 1];
            STATE[k] = STATE[k + 1];
        }
    }

    /** Tas suivis (tests, captures). */
    public static int tracked() {
        return PILES.size();
    }

    private static final class Layer implements FxEngine.Ambient {
        @Override
        public boolean active() {
            return !PILES.isEmpty();
        }

        @Override
        public void tick(long gameTime) {
            ClientLevel level = Minecraft.getInstance().level;
            for (int i = PILES.size() - 1; i >= 0; i--) {
                RubbleEntity pile = PILES.get(i);
                if (pile.isRemoved() || pile.level() != level) {
                    left(pile);
                    continue;
                }
                long seed = pile.getId() * 977L + gameTime;
                double x = pile.getX();
                double y = pile.getY();
                double z = pile.getZ();
                float half = Math.max(pile.sizeX(), pile.sizeZ()) / 2F;
                float top = pile.height();
                int hits = pile.hits();
                if (hits > SEEN[i]) {
                    // Coup compté : éclats de pierre et étincelles d'ambre au sommet du tas.
                    SkillFxHandlers.sparks(seed, 3, 14, x, y + top * 0.8, z, 0.08F, 0.3F, 0.5F, 16, 0.1F,
                            PeaksFx.AMBER, 0.05F, y);
                    SkillFxHandlers.rise(FxParticles.SHARD, seed, 4, 8, x, y + top * 0.7, z, half * 0.6F, 0.12F, 18,
                            0.12F, PeaksFx.DUST);
                    SkillFxHandlers.rise(FxParticles.PUFF, seed, 5, 3, x, y + top * 0.6, z, half * 0.7F, 0.04F, 26,
                            0.5F, PeaksFx.HAZE);
                }
                SEEN[i] = hits;
                if (pile.state() == RubbleEntity.CLEARING && STATE[i] != RubbleEntity.CLEARING) {
                    // Le tas cède : nuage de poussière en volume et secousse légère pour qui est tout près.
                    SkillFxHandlers.ringOut(FxParticles.PUFF, seed, 6, 18, x, y + 0.2, z, half * 0.8F, 0.1F, 34, 0.8F,
                            PeaksFx.HAZE);
                    SkillFxHandlers.rise(FxParticles.SHARD, seed, 7, 20, x, y + top * 0.5, z, half, 0.2F, 22, 0.14F,
                            PeaksFx.DUST);
                    Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                    ScreenFx.shake(0.35F, (float) camera.distanceTo(pile.position()));
                }
                STATE[i] = pile.state();
                float done = progress(pile);
                if (gameTime % 5 == 0) {
                    // Poussière qui s'élève des fissures, plus vive à mesure que le tas se fend.
                    SkillFxHandlers.rise(FxParticles.PUFF, seed, 8, 1, x, y + top * 0.5, z, half, 0.03F, 30, 0.45F,
                            PeaksFx.HAZE);
                    if (done > 0) {
                        SkillFxHandlers.rise(FxParticles.EMBER, seed, 9, 1 + Math.round(done * 3), x, y + top * 0.6, z,
                                half * 0.8F, 0.05F, 18, 0.08F, PeaksFx.AMBER);
                    }
                }
            }
        }

        @Override
        public void render(long gameTime, float partial, FxDraw draw) {
            float t = gameTime + partial;
            for (int i = 0; i < PILES.size(); i++) {
                RubbleEntity pile = PILES.get(i);
                if (pile.state() != RubbleEntity.BLOCKED) {
                    continue;
                }
                gauge(pile, t, draw);
            }
        }
    }

    private static float progress(RubbleEntity pile) {
        return Mth.clamp(pile.hits() / (float) Math.max(1, pile.needed()), 0, 1);
    }

    /** Anneau de pierres d'ambre au-dessus du tas : une par coup demandé (au plus {@link #PIPS}), allumées une à une. */
    private static void gauge(RubbleEntity pile, float t, FxDraw draw) {
        float done = progress(pile);
        int pips = Math.min(PIPS, pile.needed());
        int lit = Math.round(done * pips);
        double x = pile.getX();
        double y = pile.getY() + pile.height() + 0.9;
        double z = pile.getZ();
        float ring = 0.5F + 0.07F * pips;
        float spin = t * 0.01F;
        float beat = FxCurves.pulse(t, 30 - 18 * done, 0.4F);
        for (int k = 0; k < pips; k++) {
            float a = spin + k * Mth.TWO_PI / pips;
            double px = x + Mth.cos(a) * ring;
            double pz = z + Mth.sin(a) * ring;
            double py = y + 0.06 * Mth.sin(t * 0.08F + k);
            if (k < lit) {
                FxVolume.sphere(draw, px, py, pz, 0.14F, FxColors.withAlpha(PeaksFx.EMBER, 0.95F),
                        FxColors.withAlpha(PeaksFx.AMBER, 0.6F));
                draw.halo(px, py, pz, 0.5F, FxColors.withAlpha(PeaksFx.AMBER, 0.35F + 0.25F * beat));
            } else {
                FxVolume.sphere(draw, px, py, pz, 0.1F, FxColors.withAlpha(PeaksFx.DUST, 0.45F),
                        FxColors.withAlpha(PeaksFx.HAZE, 0.25F));
            }
        }
        // Cœur de la jauge : lueur qui grandit et bat plus vite à mesure que le tas se fend.
        draw.halo(x, y, z, 0.4F + 0.9F * done, FxColors.withAlpha(PeaksFx.AMBER, (0.15F + 0.45F * done) * (0.6F + 0.4F * beat)));
    }
}
