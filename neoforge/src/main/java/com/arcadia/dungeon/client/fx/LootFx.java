package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.gear.Rarity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Butin trouvé, vu seulement par qui le trouve (phase = rareté) : onde au sol et gerbe d'étincelles à l'arrivée, cercle
 * qui se trace, colonne de lumière à la couleur de la rareté (plus haute et plus large à chaque rang), losange qui
 * flotte au-dessus, braises qui montent pour les rares et au-delà, rayons tournants et éclat au sommet pour la
 * légendaire. Trois temps : apparition (0-8), tenue, extinction (45-70). Sans allocation au rendu.
 */
public final class LootFx implements FxHandler {

    public static final String ID = "arcadia_dungeon:loot";
    private static final int DURATION = 70;
    private static final int FADE = 45;

    private LootFx() {}

    public static void register() {
        FxEngine.register(ID, new LootFx());
    }

    private static Rarity rarity(FxInstance fx) {
        Rarity rarity = Rarity.byOrdinal(fx.phase);
        return rarity == null ? Rarity.COMMON : rarity;
    }

    @Override
    public int durationTicks(FxInstance fx) {
        return DURATION;
    }

    @Override
    public void start(FxInstance fx, float distanceToCamera) {
        fx.color = rarity(fx).color();
        fx.lod = SkillFxHandlers.lod(distanceToCamera);
    }

    @Override
    public void tick(FxInstance fx, int age) {
        int rank = rarity(fx).ordinal();
        if (FxSounds.cue(fx, 1, age, 0)) {
            FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.0F + 0.12F * rank);
            if (rank == Rarity.LEGENDARY.ordinal()) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.LOOT_LEGENDARY, 1F, 1F);
            } else if (rank >= Rarity.RARE.ordinal()) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.LOOT_RARE, 0.9F, rank == Rarity.EPIC.ordinal() ? 0.9F : 1F);
            }
            int sparks = SkillFxHandlers.count(fx, 8 + rank * 6);
            for (int i = 0; i < sparks; i++) {
                float a = i * 6.2832F / sparks + FxDraw.signed(fx.seed, i) * 0.4F;
                float speed = 0.08F + 0.06F * FxDraw.unit(fx.seed, i + 40) + 0.02F * rank;
                FxParticles.spawn(FxParticles.SPARK, fx.x, fx.y + 0.15, fx.z, Mth.cos(a) * speed,
                        0.18F + 0.12F * FxDraw.unit(fx.seed, i + 80), Mth.sin(a) * speed, 14 + rank * 3, 0.07F,
                        FxColors.withAlpha(fx.color, 1), 0.9F, 0.03F, fx.y);
            }
        }
        // Braises qui montent dans la colonne (rare et au-delà), de moins en moins vers la fin.
        if (rank >= Rarity.RARE.ordinal() && age < FADE + 10 && age % 3 == 0) {
            float r = 0.2F + 0.05F * rank;
            float a = FxDraw.signed(fx.seed, age) * 3.1416F;
            FxParticles.spawn(FxParticles.EMBER, fx.x + Mth.cos(a) * r, fx.y + 0.1, fx.z + Mth.sin(a) * r, 0,
                    0.04F + 0.01F * rank, 0, 30, 0.05F + 0.01F * rank, FxColors.withAlpha(fx.color, 0.9F), 0.98F,
                    -0.001F, Double.NaN);
        }
    }

    @Override
    public void render(FxInstance fx, float age, FxDraw draw) {
        int rank = rarity(fx).ordinal();
        int color = fx.color;
        double x = fx.x;
        double y = fx.y + 0.03;
        double z = fx.z;
        float grow = FxCurves.easeOutCubic(Mth.clamp(age / 10F, 0, 1));
        float fade = 1 - Mth.clamp((age - FADE) / (float) (DURATION - FADE), 0, 1);
        float on = grow * fade;
        // Arrivée : onde et éclair au sol.
        if (age < 12) {
            float t = age / 12F;
            draw.shockRing(x, y, z, 0.3F + (1.1F + 0.3F * rank) * FxCurves.easeOutCubic(t),
                    FxColors.withAlpha(color, 0.8F * (1 - t)), fx.seed);
            draw.ground(x, y + 0.01, z, 0.9F + 0.2F * rank, 0, FxAtlas.HALO, FxColors.withAlpha(color, 0.9F * (1 - t)));
        }
        // Cercle qui se trace, style selon le rang (patine, arcane, or).
        float radius = 0.55F + 0.12F * rank;
        if (rank > 0) {
            int style = rank >= Rarity.LEGENDARY.ordinal() ? FxDraw.CIRCLE_GUARDIAN
                    : rank >= Rarity.RARE.ordinal() ? FxDraw.CIRCLE_MAGE : FxDraw.CIRCLE_ENGINEER;
            draw.groundCircle(x, y + 0.02, z, radius, age * 0.03F, style, (int) (fx.seed & 3),
                    Mth.clamp(age / 12F, 0, 1), FxColors.withAlpha(color, 0.85F * fade));
        }
        draw.ground(x, y + 0.015, z, radius * 1.3F, 0, FxAtlas.HALO, FxColors.withAlpha(color, 0.35F * on));
        if (rank == Rarity.LEGENDARY.ordinal()) {
            draw.ground(x, y + 0.025, z, radius * 1.8F, -age * 0.02F, FxAtlas.RAYS, FxColors.withAlpha(color, 0.5F * on));
        }
        // Colonne de lumière.
        float height = (1.2F + 0.9F * rank) * grow;
        float width = 0.6F + 0.16F * rank;
        float pulse = 0.85F + 0.15F * Mth.sin(age * 0.25F);
        draw.column(x, y, z, width, height, FxDraw.BEAM, fx.seed, FxColors.withAlpha(color, 0.55F * on * pulse));
        draw.column(x, y, z, width * 0.3F, height * 0.95F, FxDraw.BEAM, fx.seed + 1,
                FxColors.withAlpha(FxDraw.mix(color, FxColors.WHITE, 0.5F), 0.6F * on));
        // Losange qui flotte et tourne.
        float bob = 0.08F * Mth.sin(age * 0.15F);
        double sy = y + 0.85 + 0.1 * rank + bob;
        draw.halo(x, sy, z, 0.7F + 0.12F * rank, FxColors.withAlpha(color, 0.5F * on));
        draw.sprite(x, sy, z, 0.32F + 0.06F * rank, age * 0.08F, FxAtlas.STAR, FxColors.withAlpha(color, on), 0.7F);
        if (rank >= Rarity.EPIC.ordinal()) {
            draw.flare(x, y + height, z, 0.6F + 0.3F * (rank - 3), age * 0.05F, FxColors.withAlpha(color, 0.8F * on));
        }
    }
}
