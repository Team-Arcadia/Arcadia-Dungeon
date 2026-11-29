package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.net.RunHud;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

import java.util.function.Supplier;

/**
 * Les trois passifs, sur le joueur local : un signe permanent et discret, et un moment quand le passif agit.
 * Robuste (Gardien) : anneau sacré aux pieds ; quand on est touché, la bulle d'or encaisse et vole en éclats.
 * Concentration (Mage) : runes en orbite ; énergie pleine, onde runique et runes qui montent.
 * Bricoleur (Ingénieur) : engrenage aux pieds, étincelle en orbite ; compétence rechargée, arcs et étincelles.
 */
final class PassiveFx {

    private static final String STURDY = SkillFxHandlers.id("passive_sturdy");
    private static final String FOCUS = SkillFxHandlers.id("passive_focus");
    private static final String TINKER = SkillFxHandlers.id("passive_tinker");
    private static final int MOMENT = 24;

    private static Supplier<RunHud> hud = () -> null;
    // Valeurs précédentes pour détecter les moments (tick seulement).
    private static int lastHurt;
    private static boolean energyFull = true;
    private static final int[] COOLDOWNS = new int[4];
    private static long counter;

    private PassiveFx() {}

    static void register(Supplier<RunHud> runHud) {
        hud = runHud;
        FxEngine.ambient(new Signs());
        FxEngine.register(STURDY, new Moment(1));
        FxEngine.register(FOCUS, new Moment(2));
        FxEngine.register(TINKER, new Moment(3));
    }

    static void clear() {
        lastHurt = 0;
        energyFull = true;
        for (int i = 0; i < COOLDOWNS.length; i++) {
            COOLDOWNS[i] = 0;
        }
    }

    /** 0 aucun, 1 Robuste (Gardien), 2 Concentration (Mage), 3 Bricoleur (Ingénieur). */
    private static int passive() {
        RunHud value = hud.get();
        if (value == null || value.skillKeys().isEmpty()) {
            return 0;
        }
        String key = value.skillKeys().get(0);
        if (key.contains(".charge.") || key.contains(".ward.")) {
            return 1;
        }
        if (key.contains(".bolt.") || key.contains(".healing_circle.")) {
            return 2;
        }
        if (key.contains(".turret.") || key.contains(".slow_bomb.")) {
            return 3;
        }
        return 0;
    }

    private static Player me() {
        Player me = Minecraft.getInstance().player;
        return me == null || me.isSpectator() || me.isInvisible() ? null : me;
    }

    // ---------------------------------------------------------------- signes permanents et détection

    private static final class Signs implements FxEngine.Ambient {
        @Override
        public boolean active() {
            return me() != null && passive() != 0;
        }

        @Override
        public void tick(long gameTime) {
            Player me = me();
            RunHud value = hud.get();
            if (me == null || value == null) {
                return;
            }
            counter++;
            switch (passive()) {
                case 1 -> {
                    if (me.hurtTime > 0 && lastHurt == 0) {
                        FxEngine.spawnLocal(STURDY, me.getX(), me.getY(), me.getZ(), me.getYRot(), counter, me.getUUID());
                    }
                    lastHurt = me.hurtTime;
                }
                case 2 -> {
                    boolean full = value.maxEnergy() > 0 && value.energy() >= value.maxEnergy() - 1e-3f;
                    if (full && !energyFull) {
                        FxEngine.spawnLocal(FOCUS, me.getX(), me.getY(), me.getZ(), me.getYRot(), counter, me.getUUID());
                    }
                    energyFull = full;
                }
                case 3 -> {
                    int n = Math.min(COOLDOWNS.length, value.cooldowns().size());
                    for (int i = 0; i < n; i++) {
                        int cd = value.cooldowns().get(i);
                        if (cd == 0 && COOLDOWNS[i] > 0) {
                            FxEngine.spawnLocal(TINKER, me.getX(), me.getY(), me.getZ(), me.getYRot(), counter + i,
                                    me.getUUID());
                        }
                        COOLDOWNS[i] = cd;
                    }
                }
                default -> {
                }
            }
        }

        @Override
        public void render(long gameTime, float partial, FxDraw draw) {
            Player me = me();
            if (me == null) {
                return;
            }
            double x = me.xo + (me.getX() - me.xo) * partial;
            double y = me.yo + (me.getY() - me.yo) * partial;
            double z = me.zo + (me.getZ() - me.zo) * partial;
            float time = (gameTime % 24000) + partial;
            boolean firstPerson = Minecraft.getInstance().options.getCameraType().isFirstPerson();
            switch (passive()) {
                case 1 -> {
                    draw.groundCircle(x, y, z, 0.75f, time * 0.01f, FxDraw.CIRCLE_GUARDIAN, 0, 1,
                            FxColors.withAlpha(FxColors.GUARDIAN, 0.2f * FxCurves.pulse(time, 60, 0.5f)));
                    if (!firstPerson) {
                        for (int i = 0; i < 2; i++) {
                            float a = time * 0.06f + i * (float) Math.PI;
                            draw.sprite(x + Math.cos(a) * 0.6, y + 0.9, z + Math.sin(a) * 0.6, 0.14f, 0, FxAtlas.DOT,
                                    FxColors.withAlpha(FxColors.GUARDIAN, 0.5f), 0.5f);
                        }
                    }
                }
                case 2 -> {
                    for (int i = 0; i < 3; i++) {
                        float a = time * 0.045f + i * 2.0943952f;
                        double gy = firstPerson ? y + 0.4 : y + 1.25 + 0.1 * Math.sin(time * 0.07f + i);
                        draw.glyph(x + Math.cos(a) * 0.7, gy, z + Math.sin(a) * 0.7, 0.2f, i,
                                FxColors.withAlpha(FxColors.MAGE, 0.5f));
                        draw.halo(x + Math.cos(a) * 0.7, gy, z + Math.sin(a) * 0.7, 0.3f,
                                FxColors.withAlpha(FxColors.MAGE, 0.25f));
                    }
                }
                case 3 -> {
                    draw.groundCore(x, y + 0.03, z, 0.6f, time * 0.03f, FxAtlas.GEAR,
                            FxColors.withAlpha(FxColors.ENGINEER, 0.22f), 0.2f);
                    float a = time * 0.12f;
                    double sx = x + Math.cos(a) * 0.55;
                    double sz = z + Math.sin(a) * 0.55;
                    draw.sprite(sx, y + 0.8, sz, 0.14f, a, FxAtlas.STAR, FxColors.withAlpha(FxColors.ENGINEER, 0.6f), 0.7f);
                    float cycle = time % 60;
                    if (!firstPerson && cycle < 3) {
                        draw.lightning(sx, y + 0.8, sz, x, y + 1.0, z, (long) (time / 60), 3, 0.08f, 0.04f,
                                FxColors.withAlpha(FxColors.ENGINEER, 0.7f * (1 - cycle / 3)), 0);
                    }
                }
                default -> {
                }
            }
        }
    }

    // ---------------------------------------------------------------- moments

    private static final class Moment implements FxHandler {
        private final int kind;

        Moment(int kind) {
            this.kind = kind;
        }

        @Override
        public int durationTicks(FxInstance fx) {
            return MOMENT;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            Player me = me();
            if (me == null || !FxSounds.cue(fx, 1, age, 0)) {
                return;
            }
            double x = me.getX();
            double y = me.getY();
            double z = me.getZ();
            switch (kind) {
                case 1 -> {
                    FxSounds.play(x, y, z, SoundEvents.ARMOR_EQUIP_NETHERITE, 0.5f, 1.4f);
                    FxSounds.play(x, y, z, SoundEvents.ANVIL_LAND, 0.12f, 2f);
                    for (int i = 0; i < 12; i++) {
                        FxParticles.spawn(FxParticles.SHARD, x + FxDraw.signed(fx.seed, i) * 0.6, y + 0.5 + FxDraw.unit(fx.seed, i + 1),
                                z + FxDraw.signed(fx.seed, i + 2) * 0.6, FxDraw.signed(fx.seed, i) * 0.12f, 0.06f,
                                FxDraw.signed(fx.seed, i + 2) * 0.12f, 16, 0.25f, 0xFFFFF1C8, 0.9f, 0.03f, y);
                    }
                }
                case 2 -> {
                    FxSounds.play(x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.8f);
                    FxSounds.play(x, y, z, SoundEvents.BEACON_POWER_SELECT, 0.25f, 2f);
                    SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed, 1, 8, x, y, z, 1.1f, 0.05f, 22, 0.22f, FxColors.MAGE);
                }
                default -> {
                    FxSounds.play(x, y, z, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.06f, 2f);
                    FxSounds.play(x, y, z, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.35f, 1.8f);
                    SkillFxHandlers.sparks(fx.seed, 1, 24, x, y + 1, z, 0.08f, 0.25f, 0.5f, 12, 0.08f, 0xFFC8FFE8,
                            0.05f, y + 0.05);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            Player me = me();
            if (me == null) {
                return;
            }
            float partial = age - (float) Math.floor(age);
            double x = me.xo + (me.getX() - me.xo) * partial;
            double y = me.yo + (me.getY() - me.yo) * partial;
            double z = me.zo + (me.getZ() - me.zo) * partial;
            float t = age / MOMENT;
            float fade = 1 - t;
            boolean firstPerson = Minecraft.getInstance().options.getCameraType().isFirstPerson();
            switch (kind) {
                case 1 -> {
                    if (!firstPerson) {
                        draw.shield(x, y + 1, z, 1.1f * FxCurves.easeOutBack(FxCurves.window(age, 0, 4)), false, t,
                                FxColors.withAlpha(FxColors.GUARDIAN, fade));
                    }
                    draw.groundCircle(x, y, z, 1.3f, age * 0.05f, FxDraw.CIRCLE_GUARDIAN, 1, 1,
                            FxColors.withAlpha(FxColors.GUARDIAN, fade * 0.8f));
                }
                case 2 -> {
                    draw.groundCircle(x, y, z, 1.4f, age * 0.08f, FxDraw.CIRCLE_MAGE, 3, FxCurves.window(age, 0, 6),
                            FxColors.withAlpha(FxColors.MAGE, fade));
                    draw.shockRing(x, y, z, 2.2f * FxCurves.easeOutExpo(t), FxColors.withAlpha(0xFFB8D8FF, fade), fx.seed);
                }
                default -> {
                    draw.groundCircle(x, y, z, 1.1f, -age * 0.08f, FxDraw.CIRCLE_ENGINEER, 2, FxCurves.window(age, 0, 5),
                            FxColors.withAlpha(FxColors.ENGINEER, fade));
                    if (age < 6) {
                        for (int i = 0; i < 3; i++) {
                            float a = i * 2.0943952f + fx.seed;
                            draw.lightning(x + Math.cos(a) * 1.0, y + 0.05, z + Math.sin(a) * 1.0, x, y + 1.1, z,
                                    fx.seed + i, 4, 0.12f, 0.05f, FxColors.withAlpha(FxColors.ENGINEER, 1 - age / 6), 0);
                        }
                    }
                }
            }
        }
    }
}
