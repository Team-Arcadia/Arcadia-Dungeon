package com.arcadia.dungeon.client.sanctuary;

import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Repère du lieu central côté client, retrouvé sans message réseau : les trois personnages du mod sont à des places
 * fixes de la salle générée ({@code tools/sanctuary/generate_sanctuary.py}), on en déduit l'origine de la structure
 * (coin nord-ouest du bas). Recherché toutes les secondes, et seulement si les trois places concordent (une salle
 * modifiée par un autre plan n'a pas de décor). Une salle d'avant la version 2 (anneau de blocs de l'ancien astrolabe
 * encore là) garde ses effets mais pas l'astrolabe en maillage, qui le traverserait.
 */
public final class HallFrame {

    // ---------------------------------------------------------------- places dans la salle (depuis l'origine)
    /** Centre de la salle (x, z), sol (dessus du dallage). */
    public static final double CX = 16.5;
    public static final double CZ = 16.5;
    public static final double FLOOR = 1.0;
    public static final double CEILING = 12.0;
    /** Astrolabe flottant au-dessus du bassin. */
    public static final double ASTRO_Y = 8.4;
    /**
     * Engrenages des pans diagonaux, dans le plan du mur ({@link #wall}) : grand (décalé de {@code BIG_H} le long du
     * mur pour que la colonne devant le pan n'en cache pas le moyeu), petit et tout petit qui s'y engrènent.
     */
    public static final double WALL_GEAR_OFF = 9.42;
    public static final double WALL_GEAR_Y = 7.0;
    public static final double BIG_H = 1.9;
    public static final double SMALL_H = -1.0;
    public static final double SMALL_DY = 1.2;
    public static final double TINY_H = 3.9;
    public static final double TINY_DY = -1.9;
    /** Conduites verticales : cases (±13, ±6) et (±6, ±13) du centre. */
    public static final int PIPE_A = 13;
    public static final int PIPE_B = 6;
    /** Cristaux flottants : rayon, hauteur. */
    public static final double CRYSTAL_R = 9.4;
    public static final double CRYSTAL_Y = 8.3;
    /** Personnages : place (x, y, z) et lacet, par rôle (ordre de {@link NpcRole}). */
    private static final double[][] SPOTS = {{16.5, 2, 3.5, 0}, {29.5, 2, 16.5, 90}, {3.5, 2, 16.5, -90}};
    /** Au-delà, rien n'est dessiné ni joué. */
    public static final double RANGE = 56;
    private static final int SCAN = 20;

    private static final SanctuaryNpc[] NPCS = new SanctuaryNpc[NpcRole.values().length];
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static ClientLevel level;
    private static boolean found;
    private static boolean legacy;
    private static double ox;
    private static double oy;
    private static double oz;
    private static int scan;

    private HallFrame() {}

    /** Un tick client : nouvelle recherche toutes les secondes, oubli au changement de monde. */
    static void tick(Minecraft minecraft) {
        if (minecraft.level != level) {
            clear();
            level = minecraft.level;
        }
        if (level == null || minecraft.player == null || --scan > 0) {
            return;
        }
        scan = SCAN;
        find(minecraft);
    }

    private static void find(Minecraft minecraft) {
        java.util.Arrays.fill(NPCS, null);
        List<SanctuaryNpc> near = level.getEntitiesOfClass(SanctuaryNpc.class,
                minecraft.player.getBoundingBox().inflate(RANGE));
        for (SanctuaryNpc npc : near) {
            int i = npc.role().ordinal();
            if (NPCS[i] == null || npc.distanceToSqr(minecraft.player) < NPCS[i].distanceToSqr(minecraft.player)) {
                NPCS[i] = npc;
            }
        }
        found = false;
        SanctuaryNpc anchor = NPCS[0];
        if (anchor == null) {
            return;
        }
        double x = anchor.getX() - SPOTS[0][0];
        double y = anchor.getY() - SPOTS[0][1];
        double z = anchor.getZ() - SPOTS[0][2];
        for (int i = 1; i < NPCS.length; i++) {
            SanctuaryNpc npc = NPCS[i];
            if (npc == null || Math.abs(npc.getX() - x - SPOTS[i][0]) > 0.6 || Math.abs(npc.getY() - y - SPOTS[i][1]) > 0.6
                    || Math.abs(npc.getZ() - z - SPOTS[i][2]) > 0.6) {
                return;
            }
        }
        ox = x;
        oy = y;
        oz = z;
        found = true;
        // Ancien anneau de l'astrolabe en blocs (version 1) : encore là tant que le lieu n'est pas reconstruit.
        POS.set(Mth.floor(x + CX + 3), Mth.floor(y + 8), Mth.floor(z + CZ));
        legacy = !level.getBlockState(POS).isAir();
    }

    static void clear() {
        java.util.Arrays.fill(NPCS, null);
        found = false;
        legacy = false;
        scan = 0;
        level = null;
    }

    /** Lieu retrouvé et caméra assez proche pour le dessiner. */
    public static boolean here() {
        if (!found) {
            return false;
        }
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = cam.x - (ox + CX);
        double dy = cam.y - (oy + 6);
        double dz = cam.z - (oz + CZ);
        return dx * dx + dy * dy + dz * dz < RANGE * RANGE;
    }

    /** Caméra dans la salle (sons d'ambiance). */
    public static boolean inside(double x, double y, double z) {
        if (!found) {
            return false;
        }
        double dx = Math.abs(x - (ox + CX));
        double dz = Math.abs(z - (oz + CZ));
        double dy = y - oy;
        return dx <= 15 && dz <= 15 && dx + dz <= 21 && dy >= 0 && dy <= 14;
    }

    public static boolean legacy() {
        return legacy;
    }

    public static double x(double local) {
        return ox + local;
    }

    public static double y(double local) {
        return oy + local;
    }

    public static double z(double local) {
        return oz + local;
    }

    /**
     * Point du plan d'un pan diagonal (quadrant {@code sx}, {@code sz} = ±1), à {@code h} le long du mur (vers le côté
     * où |x| croît) et {@code off} du centre en diagonale : x, z (monde) dans {@code out}.
     */
    public static void wall(int sx, int sz, double h, double off, double[] out) {
        out[0] = ox + CX + sx * (off + 0.7071 * h);
        out[2] = oz + CZ + sz * (off - 0.7071 * h);
    }

    /** Personnage du rôle, s'il est encore là. */
    public static SanctuaryNpc npc(int role) {
        SanctuaryNpc npc = NPCS[role];
        return npc == null || npc.isRemoved() ? null : npc;
    }

    /** Place fixe d'un personnage, dans le monde : x, y, z. */
    public static double spotX(int role) {
        return ox + SPOTS[role][0];
    }

    public static double spotY(int role) {
        return oy + SPOTS[role][1];
    }

    public static double spotZ(int role) {
        return oz + SPOTS[role][2];
    }

    /** Direction du regard du personnage (vers le centre) : x, z. */
    public static float forwardX(int role) {
        return -Mth.sin((float) SPOTS[role][3] * Mth.DEG_TO_RAD);
    }

    public static float forwardZ(int role) {
        return Mth.cos((float) SPOTS[role][3] * Mth.DEG_TO_RAD);
    }

    public static float yaw(int role) {
        return (float) SPOTS[role][3];
    }

    /**
     * Point du stand d'un personnage, monde : {@code u} le long du mur (même sens que le générateur), {@code v} vers le
     * centre (0 : le mur, 2 : le personnage), {@code h} hauteur depuis l'origine. Écrit x, y, z dans {@code out}.
     */
    public static void stand(int role, double u, double v, double h, double[] out) {
        float fx = forwardX(role);
        float fz = forwardZ(role);
        // Axe u du générateur : (fz, -fx).
        out[0] = spotX(role) + fz * u + fx * (v - 2);
        out[1] = oy + h;
        out[2] = spotZ(role) - fx * u + fz * (v - 2);
    }
}
