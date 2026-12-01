package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.entity.enemy.PeaksRocks;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Salve de rochers d'un éboulement (piège {@code rockfall}, événement {@code collapse}) : points d'impact tirés dans la
 * zone par une graine (seed de la partie, marqueur, déclenchement), sol et plafond cherchés au-dessus de chacun, puis
 * annonce (ombre qui grandit, poussière du plafond, rocher qui sort et tombe : {@link PeaksRocks}) et, au tick exact de
 * chaque impact, les joueurs sous le rocher. Un joueur n'est touché qu'une fois par salve. Rien n'est alloué hors du
 * tirage d'une salve ; {@link #strike} ne fait que lire des tableaux.
 */
public final class RockVolley {

    static final int MAX = 16;
    /** Distance verticale (au-dessus des pieds du joueur) où un rocher touche encore. */
    private static final double REACH_UP = 2.6;

    private final double[] x = new double[MAX];
    private final double[] y = new double[MAX];
    private final double[] z = new double[MAX];
    private final double[] top = new double[MAX];
    private final int[] at = new int[MAX];
    private int count;
    private float radius = 1;
    private final Map<ServerPlayer, Boolean> struck = new IdentityHashMap<>();
    private final List<ServerPlayer> hit = new ArrayList<>(4);
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

    public int count() {
        return count;
    }

    /** Tick (depuis le début de la chute) du dernier impact. */
    public int last() {
        int last = 0;
        for (int i = 0; i < count; i++) {
            last = Math.max(last, at[i]);
        }
        return last;
    }

    public double impactX(int i) {
        return x[i];
    }

    public double impactY(int i) {
        return y[i];
    }

    public double impactZ(int i) {
        return z[i];
    }

    public int impactAt(int i) {
        return at[i];
    }

    public float radius() {
        return radius;
    }

    /**
     * Tire {@code wanted} impacts dans la zone de blocs {@code [x0..x1] x [z0..z1]}, sol cherché autour de {@code y0},
     * étalés sur {@code spread} ticks.
     */
    void plan(ServerLevel level, long seed, int x0, int y0, int z0, int x1, int z1, int wanted, int spread, float r) {
        SplittableRandom random = new SplittableRandom(seed);
        this.radius = r;
        this.count = 0;
        this.struck.clear();
        int n = Math.max(1, Math.min(MAX, wanted));
        double sx = x1 - x0 + 1;
        double sz = z1 - z0 + 1;
        double minGap = Math.min(r * 1.4, Math.sqrt(sx * sz / n) * 0.7);
        for (int i = 0; i < n; i++) {
            double px = 0;
            double pz = 0;
            for (int attempt = 0; attempt < 8; attempt++) {
                px = x0 + 0.5 + random.nextDouble() * (sx - 1);
                pz = z0 + 0.5 + random.nextDouble() * (sz - 1);
                if (clear(px, pz, minGap)) {
                    break;
                }
            }
            x[count] = px;
            z[count] = pz;
            y[count] = floor(level, px, y0, pz);
            top[count] = ceiling(level, px, y[count], pz);
            at[count] = n == 1 ? 0 : Math.min(spread, i * spread / (n - 1) + random.nextInt(3));
            count++;
        }
    }

    private boolean clear(double px, double pz, double gap) {
        for (int i = 0; i < count; i++) {
            double dx = x[i] - px;
            double dz = z[i] - pz;
            if (dx * dx + dz * dz < gap * gap) {
                return false;
            }
        }
        return true;
    }

    /** Sol : premier bloc d'air posé sur du solide, de {@code y0 + 1} jusqu'à trois blocs plus bas. */
    private double floor(ServerLevel level, double px, int y0, double pz) {
        int bx = (int) Math.floor(px);
        int bz = (int) Math.floor(pz);
        for (int by = y0 + 1; by >= y0 - 3; by--) {
            boolean air = level.getBlockState(probe.set(bx, by, bz)).getCollisionShape(level, probe).isEmpty();
            boolean solid = !level.getBlockState(probe.set(bx, by - 1, bz)).getCollisionShape(level, probe).isEmpty();
            if (air && solid) {
                return by;
            }
        }
        return y0;
    }

    /** Plafond : premier bloc solide au-dessus (14 blocs au plus : ciel ouvert, les rochers tombent de haut). */
    private double ceiling(ServerLevel level, double px, double py, double pz) {
        int bx = (int) Math.floor(px);
        int bz = (int) Math.floor(pz);
        int base = (int) py;
        for (int by = base + 2; by <= base + 14; by++) {
            if (!level.getBlockState(probe.set(bx, by, bz)).getCollisionShape(level, probe).isEmpty()) {
                return by;
            }
        }
        return base + 14;
    }

    /** Annonce de la salve : chaque rocher s'écrase {@code lead + at[i]} ticks plus tard. */
    void announce(ServerLevel level, int lead, float size) {
        for (int i = 0; i < count; i++) {
            PeaksRocks.fall(level, x[i], y[i], z[i], top[i], lead + at[i], radius, size);
        }
    }

    /**
     * Impacts du tick {@code age} (depuis le début de la chute) : joueurs qui comptent, pieds sous le rocher, pas encore
     * touchés par cette salve.
     *
     * @return joueurs touchés à ce tick (liste réutilisée, vide le plus souvent)
     */
    List<ServerPlayer> strike(MarkerContext context, int age) {
        hit.clear();
        for (int i = 0; i < count; i++) {
            if (at[i] != age) {
                continue;
            }
            context.level().playSound(null, x[i], y[i] + 0.5, z[i], ModSounds.PEAKS_ROCK_IMPACT.get(),
                    SoundSource.BLOCKS, 0.9F, 0.75F + 0.1F * (i % 4));
            List<ServerPlayer> players = context.players();
            for (int p = 0; p < players.size(); p++) {
                ServerPlayer player = players.get(p);
                if (!Mechanism.counts(player, context) || struck.containsKey(player)) {
                    continue;
                }
                double dx = player.getX() - x[i];
                double dz = player.getZ() - z[i];
                double reach = radius + player.getBbWidth() / 2;
                double dy = player.getY() - y[i];
                if (dx * dx + dz * dz <= reach * reach && dy > -0.6 && dy < REACH_UP) {
                    struck.put(player, Boolean.TRUE);
                    hit.add(player);
                }
            }
        }
        return hit;
    }

    /** Fin de salve : mémoire des joueurs touchés vidée. */
    void reset() {
        struck.clear();
        hit.clear();
    }
}
