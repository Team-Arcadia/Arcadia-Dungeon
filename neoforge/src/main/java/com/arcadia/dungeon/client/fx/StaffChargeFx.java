package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Charge du bâton du Mage, dessinée pour tout joueur proche qui maintient le clic droit (état d'utilisation d'objet
 * vanilla, déjà connu de chaque client : aucun message). Pendant la charge, des éclats convergent vers la pointe du
 * cristal, des anneaux se resserrent et le cœur grossit ; chargé, le cercle runique se fige et le cœur bat. À la
 * première personne, le joueur local ne voit rien de cela (la pointe calculée serait collée à l'œil) : la jauge du
 * viseur ({@code HudLayer}) le remplace ; il entend un tintement quand la charge est pleine. La règle (durée, dégâts) reste au serveur.
 */
public final class StaffChargeFx implements FxEngine.Ambient {

    private static final int ARCANE = FxColors.MAGE;
    private static final int ETHER = 0xFFB8D8FF;
    private static final int VIOLET = 0xFF9A86FF;
    private static final int CORAL = FxColors.HUNTER;
    private static final int EMBER = 0xFFFFD2B8;
    private static final double RANGE_SQR = 48 * 48;
    private static final double[] TIP = new double[3];
    private static boolean localFull;

    private StaffChargeFx() {}

    static void register() {
        FxEngine.ambient(new StaffChargeFx());
    }

    static void clear() {
        localFull = false;
    }

    /** Charge visible de {@code player} (0 à 1, 1 = tir chargé prêt), négative s'il ne charge pas le bâton. */
    public static float progress(Player player, float partial) {
        if (!player.isUsingItem() || player.isSpectator() || player.isInvisible()
                || !(player.getUseItem().is(ModItems.MAGE_STAFF.get()) || bow(player))) {
            return -1;
        }
        float held = player.getTicksUsingItem() + partial;
        if (held < SkillTimelines.MISSILE_CHARGE_SHOWN) {
            return -1;
        }
        return Math.min(1, held / SkillTimelines.MISSILE_CHARGE);
    }

    /** L'arc du Chasseur se tend avec la même règle ; ses éclats sont corail. */
    private static boolean bow(Player player) {
        return player.getUseItem().is(ModItems.HUNTER_BOW.get());
    }

    private static List<? extends Player> players() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? List.of() : level.players();
    }

    private static boolean near(Player player) {
        Player me = Minecraft.getInstance().player;
        return me != null && player.distanceToSqr(me) < RANGE_SQR;
    }

    @Override
    public boolean active() {
        List<? extends Player> players = players();
        for (int i = 0; i < players.size(); i++) {
            if (progress(players.get(i), 0) >= 0 && near(players.get(i))) {
                return true;
            }
        }
        // Le tintement ne doit pas rejouer si la charge reprend après un relâchement.
        localFull = false;
        return false;
    }

    @Override
    public void tick(long gameTime) {
        Player me = Minecraft.getInstance().player;
        List<? extends Player> players = players();
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            float p = progress(player, 0);
            if (p < 0 || !near(player)) {
                if (player == me) {
                    localFull = false;
                }
                continue;
            }
            FxOrigin.heldTip(player, 1, TIP);
            long seed = gameTime * 31 + player.getId();
            if (player == me && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                // Rien dans le monde à la première personne (voir la classe) ; le tintement reste.
            } else if (p < 1) {
                inhale(seed, TIP[0], TIP[1], TIP[2], p, bow(player));
            } else if ((gameTime & 3) == 0) {
                SkillFxHandlers.sparks(seed, 1, 2, TIP[0], TIP[1], TIP[2], 0.01f, 0.03f, 0.3f, 10, 0.06f,
                        bow(player) ? EMBER : ETHER, 0, Double.NaN);
            }
            if (player == me) {
                if (p >= 1 && !localFull) {
                    if (bow(player)) {
                        FxSounds.play(TIP[0], TIP[1], TIP[2], net.minecraft.sounds.SoundEvents.CROSSBOW_LOADING_END.value(),
                                0.8f, 1.3f);
                    } else {
                        FxSounds.play(TIP[0], TIP[1], TIP[2], ModSounds.STAFF_CHARGE, 0.9f, 1.0f);
                    }
                    if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                        SkillFxHandlers.sparks(seed, 2, 14, TIP[0], TIP[1], TIP[2], 0.04f, 0.12f, 0.1f, 10, 0.07f,
                                bow(player) ? EMBER : ETHER, 0, Double.NaN);
                    }
                    ScreenFx.kickFov(0.008f);
                }
                localFull = p >= 1;
            }
        }
    }

    /** Éclats qui partent d'une sphère autour de la pointe et y arrivent en fin de vie. */
    private static void inhale(long seed, double x, double y, double z, float p, boolean bow) {
        int count = 1 + Math.round(2 * p);
        float radius = 0.9f - 0.3f * p;
        for (int i = 0; i < count; i++) {
            int k = i * 11;
            float a = FxDraw.unit(seed, k) * 6.2831855f;
            float e = FxDraw.signed(seed, k + 1);
            float h = (float) Math.sqrt(Math.max(0, 1 - e * e));
            float ox = (float) Math.cos(a) * h * radius;
            float oy = e * radius;
            float oz = (float) Math.sin(a) * h * radius;
            float life = 7;
            FxParticles.spawn(FxParticles.SPARK, x + ox, y + oy, z + oz, -ox / life, -oy / life, -oz / life, life,
                    0.05f + 0.03f * FxDraw.unit(seed, k + 2), bow ? ((i & 1) == 0 ? EMBER : CORAL)
                            : (i & 1) == 0 ? ETHER : VIOLET, 1, 0, Double.NaN);
        }
    }

    @Override
    public void render(long gameTime, float partial, FxDraw draw) {
        Minecraft minecraft = Minecraft.getInstance();
        Player me = minecraft.player;
        boolean firstPerson = minecraft.options.getCameraType().isFirstPerson();
        List<? extends Player> players = players();
        float t = gameTime + partial;
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            float p = progress(player, partial);
            if (p < 0 || !near(player)) {
                continue;
            }
            if (player == me && firstPerson) {
                continue;
            }
            FxOrigin.heldTip(player, partial, TIP);
            float scale = 1;
            boolean bow = bow(player);
            int main = bow ? CORAL : ARCANE;
            int light = bow ? EMBER : ETHER;
            int ring = bow ? CORAL : VIOLET;
            int style = bow ? FxDraw.CIRCLE_GUARDIAN : FxDraw.CIRCLE_MAGE;
            double x = TIP[0];
            double y = TIP[1];
            double z = TIP[2];
            float yaw = (float) Math.toRadians(player.getViewYRot(partial));
            float pitch = (float) Math.toRadians(player.getViewXRot(partial));
            float nx = (float) (-Math.sin(yaw) * Math.cos(pitch));
            float ny = (float) -Math.sin(pitch);
            float nz = (float) (Math.cos(yaw) * Math.cos(pitch));
            if (p < 1) {
                // Deux anneaux qui se resserrent vers la pointe, de plus en plus vite.
                for (int r = 0; r < 2; r++) {
                    float phase = ((t * (0.08f + 0.1f * p) + r * 0.5f) % 1f);
                    float radius = (0.75f - 0.55f * phase) * scale;
                    int alpha = FxColors.withAlpha(ring, (0.25f + 0.5f * p) * phase);
                    draw.circle(x, y, z, nx, ny, nz, radius, t * 0.05f + r, style, r, 1, alpha);
                }
                draw.halo(x, y, z, (0.18f + 0.3f * p) * scale, FxColors.withAlpha(main, 0.4f + 0.5f * p));
                draw.flare(x, y, z, (0.08f + 0.22f * p) * scale, t * 0.15f, FxColors.withAlpha(light, 0.4f + 0.6f * p));
                continue;
            }
            // Chargé : cercle runique fixe, cœur qui bat, éclat qui tourne.
            float beat = 0.5f + 0.5f * (float) Math.sin(t * 0.6f);
            draw.circle(x, y, z, nx, ny, nz, 0.42f * scale, t * 0.08f, style, 2, 1,
                    FxColors.withAlpha(main, 0.75f));
            draw.halo(x, y, z, (0.5f + 0.08f * beat) * scale, FxColors.withAlpha(main, 0.85f));
            draw.flare(x, y, z, (0.32f + 0.06f * beat) * scale, t * 0.25f, light);
            draw.halo(x, y, z, 0.16f * scale, FxColors.WHITE);
        }
    }
}
