package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.ScreenFx;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.item.ScepterStyle;
import com.arcadia.dungeon.mist.MistTravel;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Geste du sceptre de brume, pour chaque joueur visible (le porteur comme les autres) : charge (sceptre levé devant
 * puis au-dessus de la tête), plein (pause, verrouillage), relâche (sceptre planté au sol) ou annulation (retour à
 * la pose normale). Rien sur le réseau : l'utilisation d'un objet est déjà synchronisée par le jeu (drapeau
 * d'utilisation, durée comptée sur chaque client), une relâche après {@link MistTravel#CHARGE_TICKS} ticks est un
 * départ, avant c'est une annulation. Au plus {@value #SLOTS} gestes à la fois, cases réutilisées, aucune allocation.
 */
public final class MistGesture {

    public static final int NONE = 0;
    public static final int CHARGE = 1;
    public static final int RELEASE = 2;
    public static final int CANCEL = 3;
    /** Durée de la relâche (le lanceur est parti avant la fin) et de l'annulation, en ticks. */
    public static final int RELEASE_TICKS = 44;
    public static final int CANCEL_TICKS = 11;
    /** Tick où le sceptre touche le sol. */
    public static final float IMPACT = 2.5f;
    /** Ticks du verrouillage des anneaux au plein. */
    public static final float LOCK = 5;

    static final int SLOTS = 8;
    private static final int[] IDS = new int[SLOTS];
    private static final int[] PHASE = new int[SLOTS];
    private static final long[] START = new long[SLOTS];
    private static final int[] CHARGED = new int[SLOTS];
    private static final double[] X = new double[SLOTS];
    private static final double[] Y = new double[SLOTS];
    private static final double[] Z = new double[SLOTS];
    private static final float[] YAW = new float[SLOTS];
    /** Regard (lacet de la tête, degrés) gardé au dernier tick : la porte de la clé s'ouvre devant lui. */
    private static final float[] LOOK = new float[SLOTS];
    /** Allure du sceptre du geste ({@link ScepterStyle}). */
    private static final ScepterStyle[] STYLE = new ScepterStyle[SLOTS];
    private static ClientLevel level;
    private static int localSlot = -1;

    private MistGesture() {}

    // ---------------------------------------------------------------- tick

    static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel current = minecraft.level;
        if (current != level) {
            clear();
            level = current;
        }
        if (current == null) {
            return;
        }
        long now = current.getGameTime();
        List<? extends Player> players = current.players();
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            boolean local = player == minecraft.player;
            boolean using = player.isUsingItem() && player.getUseItem().is(ModItems.MIST_SCEPTER.get())
                    && !(local && MistCinematic.mode() == MistCinematic.Mode.FLIGHT);
            int slot = slotOf(player.getId());
            if (using) {
                if (slot < 0 || PHASE[slot] != CHARGE) {
                    slot = slot < 0 ? allocate(player.getId()) : slot;
                    PHASE[slot] = CHARGE;
                    START[slot] = now;
                    STYLE[slot] = ScepterStyle.of(player.getUseItem());
                }
                int previous = CHARGED[slot];
                CHARGED[slot] = player.getTicksUsingItem();
                anchor(slot, player);
                if (!local) {
                    remoteSounds(player, previous, CHARGED[slot]);
                } else if (previous < MistTravel.CHARGE_TICKS && CHARGED[slot] >= MistTravel.CHARGE_TICKS) {
                    ScreenFx.kick(0, -1.2f * FxConfig.shakeIntensity(), 0);
                }
                wind(player, Mth.clamp(CHARGED[slot] / (float) MistTravel.CHARGE_TICKS, 0, 1));
            } else if (slot >= 0 && PHASE[slot] == CHARGE) {
                boolean full = CHARGED[slot] >= MistTravel.CHARGE_TICKS;
                PHASE[slot] = full ? RELEASE : CANCEL;
                START[slot] = now;
                anchor(slot, player);
                if (full && !local && STYLE[slot] != ScepterStyle.KEY) {
                    current.playLocalSound(player.getX(), player.getY(), player.getZ(), ModSounds.MIST_RELEASE.get(),
                            SoundSource.PLAYERS, 0.7f, 1, false);
                }
            } else if (slot >= 0 && PHASE[slot] == RELEASE) {
                wind(player, 1 - Mth.clamp((now - START[slot]) / 20f, 0, 1));
            }
        }
        localSlot = minecraft.player == null ? -1 : slotOf(minecraft.player.getId());
        for (int s = 0; s < SLOTS; s++) {
            if (PHASE[s] == NONE) {
                continue;
            }
            long age = now - START[s];
            Entity entity = current.getEntity(IDS[s]);
            boolean gone = !(entity instanceof Player);
            if (PHASE[s] == CHARGE && gone || PHASE[s] == RELEASE && age > RELEASE_TICKS
                    || PHASE[s] == CANCEL && age > CANCEL_TICKS) {
                PHASE[s] = NONE;
            } else if (STYLE[s] == ScepterStyle.KEY && PHASE[s] == RELEASE) {
                if (age == KeyGestureFx.TURN_TICK) {
                    keyTurn(s, s == localSlot);
                }
            } else if (s == localSlot && PHASE[s] == RELEASE && age == 3) {
                impact(s);
            }
        }
    }

    /** Le sceptre touche le sol : secousse, coup de champ de vision, onde à l'écran (porteur seulement). */
    private static void impact(int slot) {
        float cine = FxConfig.spellCinematics();
        ScreenFx.shake(0.4f * FxConfig.shakeIntensity(), 0);
        ScreenFx.kick(0, 2.5f * FxConfig.shakeIntensity(), 0);
        ScreenFx.kickFov(0.07f * cine);
        ScreenFx.shockwave(X[slot], Y[slot] + 0.2, Z[slot], 5, 14, 0.6f * Math.max(0.3f, cine));
    }

    /**
     * Clé tournée : déclic (son de la relâche, aigu) puis porte qui s'ouvre (son de la porte) ; pour le porteur,
     * petite secousse et coup de champ de vision, sans onde de choc (la porte s'ouvre devant lui).
     */
    private static void keyTurn(int slot, boolean local) {
        double x = X[slot];
        double y = Y[slot];
        double z = Z[slot];
        if (local) {
            MistSounds.keyTurn();
            ScreenFx.shake(0.2f * FxConfig.shakeIntensity(), 0);
            ScreenFx.kickFov(0.05f * FxConfig.spellCinematics());
        } else {
            level.playLocalSound(x, y, z, ModSounds.MIST_RELEASE.get(), SoundSource.PLAYERS, 0.6f, 1.35f, false);
            level.playLocalSound(x, y, z, ModSounds.MIST_DOOR.get(), SoundSource.PLAYERS, 0.7f, 1, false);
        }
    }

    private static void remoteSounds(Player player, int previous, int ticks) {
        if (previous == 0 && ticks > 0) {
            level.playLocalSound(player.getX(), player.getY(), player.getZ(), ModSounds.MIST_CHARGE.get(),
                    SoundSource.PLAYERS, 0.6f, 1, false);
        } else if (previous < MistTravel.CHARGE_TICKS && ticks >= MistTravel.CHARGE_TICKS) {
            level.playLocalSound(player.getX(), player.getY(), player.getZ(), ModSounds.MIST_CHARGE_FULL.get(),
                    SoundSource.PLAYERS, 0.6f, 1, false);
        }
    }

    /** Vent ascendant : la cape se soulève et flotte (position de la cape retardée derrière le joueur, plus haut). */
    private static void wind(Player player, float k) {
        if (k <= 0) {
            return;
        }
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw);
        double fz = Mth.cos(yaw);
        float flutter = Mth.sin(player.tickCount * 0.9f) * 0.25f + Mth.sin(player.tickCount * 0.37f) * 0.15f;
        double back = (0.9 + flutter) * k;
        player.xCloak = player.getX() - fx * back;
        player.zCloak = player.getZ() - fz * back;
        player.yCloak = player.getY() + (1.6 + flutter) * k;
    }

    private static void anchor(int slot, Player player) {
        X[slot] = player.getX();
        Y[slot] = player.getY();
        Z[slot] = player.getZ();
        YAW[slot] = player.yBodyRot;
        LOOK[slot] = player.getYHeadRot();
    }

    private static int allocate(int id) {
        int free = -1;
        int oldest = 0;
        for (int s = 0; s < SLOTS; s++) {
            if (PHASE[s] == NONE && free < 0) {
                free = s;
            }
            if (START[s] < START[oldest]) {
                oldest = s;
            }
        }
        int slot = free >= 0 ? free : oldest;
        IDS[slot] = id;
        CHARGED[slot] = 0;
        return slot;
    }

    static void clear() {
        java.util.Arrays.fill(PHASE, NONE);
        localSlot = -1;
    }

    // ---------------------------------------------------------------- lecture

    /** Case du geste en cours de l'entité, -1 si aucun. */
    public static int slotOf(int entityId) {
        for (int s = 0; s < SLOTS; s++) {
            if (PHASE[s] != NONE && IDS[s] == entityId) {
                return s;
            }
        }
        return -1;
    }

    /** Case du geste du joueur local, -1 si aucun. */
    public static int localSlot() {
        return localSlot >= 0 && PHASE[localSlot] != NONE ? localSlot : -1;
    }

    public static boolean any() {
        for (int s = 0; s < SLOTS; s++) {
            if (PHASE[s] != NONE) {
                return true;
            }
        }
        return false;
    }

    public static int phase(int slot) {
        return PHASE[slot];
    }

    public static int entity(int slot) {
        return IDS[slot];
    }

    /** Ticks de charge interpolés (figés à la relâche ou à l'annulation). */
    public static float chargeTicks(int slot, float partial) {
        return PHASE[slot] == CHARGE ? CHARGED[slot] + partial : CHARGED[slot];
    }

    /** Charge de 0 à 1. */
    public static float charge(int slot, float partial) {
        return Mth.clamp(chargeTicks(slot, partial) / MistTravel.CHARGE_TICKS, 0, 1);
    }

    /** Ticks passés au plein (0 avant). */
    public static float held(int slot, float partial) {
        return Math.max(0, chargeTicks(slot, partial) - MistTravel.CHARGE_TICKS);
    }

    /** Âge de la relâche ou de l'annulation, en ticks. */
    public static float age(int slot, float partial) {
        return level == null || PHASE[slot] == CHARGE ? 0 : level.getGameTime() - START[slot] + partial;
    }

    public static double x(int slot) {
        return X[slot];
    }

    public static double y(int slot) {
        return Y[slot];
    }

    public static double z(int slot) {
        return Z[slot];
    }

    /** Regard (lacet de la tête, degrés) gardé au dernier tick. */
    public static float look(int slot) {
        return LOOK[slot];
    }

    /** Allure du sceptre du geste. */
    public static ScepterStyle style(int slot) {
        ScepterStyle style = STYLE[slot];
        return style == null ? ScepterStyle.CLASSIC : style;
    }

    /** Orientation du corps (degrés) gardée au dernier tick. */
    public static float yaw(int slot) {
        return YAW[slot];
    }

    /**
     * Poids du geste sur la pose et sur le sceptre : monte en 4 ticks à la charge, reste plein à la relâche (s'efface
     * à la fin si le lanceur est encore là), redescend en douceur à l'annulation.
     */
    public static float weight(int slot, float partial) {
        return switch (PHASE[slot]) {
            case CHARGE -> smooth(chargeTicks(slot, partial) / 4f);
            case RELEASE -> 1 - smooth((age(slot, partial) - (RELEASE_TICKS - 10)) / 10f);
            case CANCEL -> 1 - smooth(age(slot, partial) / (CANCEL_TICKS - 1f));
            default -> 0;
        };
    }

    /** Couronnes détachées du sceptre (0 : en place, 1 : en orbite). */
    public static float detach(int slot, float partial) {
        float d = smooth((charge(slot, partial) - 0.12f) / 0.45f);
        if (PHASE[slot] == CANCEL) {
            d *= 1 - smooth(age(slot, partial) / (CANCEL_TICKS - 2f));
        }
        return d;
    }

    public static float smooth(float t) {
        float x = Mth.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
