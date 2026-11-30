package com.arcadia.dungeon.client.trap;

import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import com.arcadia.dungeon.client.fx.mesh.FxTerrain;
import com.arcadia.dungeon.core.trap.TrapGeometry;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Pièces pleines des pièges, dessinées après les entités (géométrie de {@code client.fx.mesh}, textures de blocs
 * vanilla) : chaînes qui jaillissent des portails, dalles qui tremblent puis tombent sur un creux sombre, grilles
 * des bouches de vapeur, engrenages du broyeur, boulons qui se plantent, rail de la scie. Fonctions pures de
 * l'état et de son âge ; rien n'est alloué.
 */
final class TrapSolids {

    private static final ResourceLocation BARS = ResourceLocation.withDefaultNamespace("block/iron_bars");
    private static final ResourceLocation DARK_STEEL = ResourceLocation.withDefaultNamespace("block/polished_blackstone");
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    /** Dalles au plus par piège qui s'effondre, boulons par pluie. */
    static final int MAX_TILES = 49;
    static final int BOLTS = 24;

    private TrapSolids() {}

    static void draw(TrapCoreEntity trap, FxInstance fx, float age, FxSolids s) {
        TrapGeometry g = trap.geometry();
        int state = trap.state();
        boolean active = state == TrapCoreEntity.ACTIVE;
        boolean warning = state == TrapCoreEntity.TELEGRAPH;
        float span = Math.max(1, trap.stateSpan());
        fx.seed = trap.getId() * 31L;
        switch (trap.kind()) {
            case CHAIN_SNARE -> {
                if (active) {
                    chains(trap, g, age, s);
                }
            }
            case COLLAPSE_RIFT -> tiles(g, warning ? age / span : 0, active ? age : -1, s);
            case STEAM_VENTS -> vents(g, s);
            case GEAR_GRINDER -> gears(g, active ? age : -1, warning ? age / span : 0, s);
            case BOLT_RAIN -> {
                if (active) {
                    bolts(fx, g, age, s);
                }
            }
            case SAW_RAIL -> rail(g, s);
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- chaînes

    /** Quatre chaînes partent des coins vers la victime la plus proche dans la zone (ou le centre), s'y enroulent. */
    private static void chains(TrapCoreEntity trap, TrapGeometry g, float age, FxSolids s) {
        double tx = g.coreX;
        double ty = g.coreY + 0.9;
        double tz = g.coreZ;
        List<AbstractClientPlayer> players = Minecraft.getInstance().level.players();
        for (int i = 0; i < players.size(); i++) {
            AbstractClientPlayer p = players.get(i);
            if (g.feetIn(p.getX(), p.getY() + 0.01, p.getZ())) {
                tx = p.getX();
                ty = p.getY() + 0.9;
                tz = p.getZ();
                break;
            }
        }
        float reach = FxEmit.easeOut(FxEmit.clamp(age / 6F));
        float release = FxEmit.clamp((age - 54) / 6F);
        double hx = g.sizeX / 2.0 - 0.3;
        double hz = g.sizeZ / 2.0 - 0.3;
        for (int c = 0; c < 4; c++) {
            double ax = g.coreX + (c % 2 == 0 ? -hx : hx);
            double az = g.coreZ + (c < 2 ? -hz : hz);
            double ay = g.coreY + 0.05;
            // Courbe : monte d'abord, puis plonge vers la cible ; se rétracte à la fin.
            float k = reach * (1 - release);
            int links = 14;
            double px = ax;
            double py = ay;
            double pz = az;
            for (int l = 1; l <= links; l++) {
                float u = (float) l / links * k;
                double bx = ax + (tx - ax) * u;
                double bz = az + (tz - az) * u;
                double by = ay + (ty - ay) * u + Math.sin(u * Math.PI) * 0.9 + 0.04 * Math.sin(age * 0.8 + l + c);
                s.link(px, py, pz, bx, by, bz, 0.16f, l % 2 == 0 ? 0 : 90, FxSolids.IRON, 0xFFD8DEE8, s.light());
                px = bx;
                py = by;
                pz = bz;
            }
        }
        // Menottes : deux anneaux autour de la cible.
        if (reach >= 1 && release <= 0) {
            for (int r = 0; r < 2; r++) {
                s.push(tx, ty - 0.35 + r * 0.55, tz);
                s.yaw(age * 6 + r * 45);
                for (int k = 0; k < 8; k++) {
                    s.yaw(45);
                    s.box(0, 0, 0.42f, 0.2f, 0.08f, 0.08f, FxSolids.IRON, 0xFFC9D2E0, s.light());
                }
                s.pop();
            }
        }
    }

    // ---------------------------------------------------------------- dalles

    /** Dalles du sol (sous la zone) : tremblent au télégraphe, tombent au coup ; un creux sombre les remplace. */
    private static void tiles(TrapGeometry g, float tremble, float fall, FxSolids s) {
        if (tremble <= 0 && fall < 0) {
            return;
        }
        int x0 = (int) Math.floor(g.coreX - g.sizeX / 2.0);
        int z0 = (int) Math.floor(g.coreZ - g.sizeZ / 2.0);
        int y = (int) Math.floor(g.coreY) - 1;
        int n = 0;
        for (int dx = 0; dx < g.sizeX && n < MAX_TILES; dx++) {
            for (int dz = 0; dz < g.sizeZ && n < MAX_TILES; dz++, n++) {
                int x = x0 + dx;
                int z = z0 + dz;
                POS.set(x, y, z);
                BlockState state = s.level().getBlockState(POS);
                if (state.isAir()) {
                    continue;
                }
                float r = FxDraw.unit(n * 977L, 3);
                if (fall < 0) {
                    float j = tremble * tremble * 0.035f;
                    s.push(x + 0.5 + FxDraw.signed(n, (int) (tremble * 40)) * j, y + 0.001 + j, z + 0.5);
                    s.block(state, s.light());
                    s.pop();
                    continue;
                }
                float t = Math.max(0, fall - r * 6);
                double drop = 0.012 * t * t;
                // Creux : le dessus du bloc réel, recouvert d'une plaque noire.
                s.push(x + 0.5, y + 1.0005, z + 0.5);
                s.box(0, 0, 0, 1.002f, 0.002f, 1.002f, FxTerrain.HOLE, 0xFF000000 | 0x101018, FxSolids.DARK_LIGHT);
                s.pop();
                if (drop < 3) {
                    s.push(x + 0.5, y + 0.02 - drop, z + 0.5);
                    s.yaw(r * 40 * Math.min(1, t / 10));
                    s.pitch((FxDraw.signed(n, 7) * 25) * Math.min(1, t / 8));
                    s.scale(0.96f, 0.96f, 0.96f);
                    s.block(state, s.light());
                    s.pop();
                }
            }
        }
    }

    // ---------------------------------------------------------------- vapeur, rail

    /** Grilles de fer cerclées de laiton sur chaque bouche. */
    private static void vents(TrapGeometry g, FxSolids s) {
        for (int v = 0; v < g.length; v++) {
            double a = g.vent(v);
            s.push(g.lineX(a, 0), g.coreY + 0.01, g.lineZ(a, 0));
            s.box(0, 0.02f, 0, 0.78f, 0.04f, 0.78f, BARS, 0xFFFFFFFF, s.light());
            s.box(0, 0.015f, 0.42f, 0.9f, 0.03f, 0.06f, FxSolids.BRASS, 0xFFE0C080, s.light());
            s.box(0, 0.015f, -0.42f, 0.9f, 0.03f, 0.06f, FxSolids.BRASS, 0xFFE0C080, s.light());
            s.box(0.42f, 0.015f, 0, 0.06f, 0.03f, 0.9f, FxSolids.BRASS, 0xFFE0C080, s.light());
            s.box(-0.42f, 0.015f, 0, 0.06f, 0.03f, 0.9f, FxSolids.BRASS, 0xFFE0C080, s.light());
            s.pop();
        }
    }

    /** Rail de la scie : deux longerons d'acier sur traverses sombres. */
    private static void rail(TrapGeometry g, FxSolids s) {
        double mid = (g.start + g.end()) / 2;
        float len = (float) (g.end() - g.start);
        s.push(g.lineX(mid, 0), g.coreY, g.lineZ(mid, 0));
        if (g.fx != 0) {
            s.yaw(90);
        }
        s.box(0.18f, 0.05f, 0, 0.06f, 0.1f, len, FxSolids.IRON, 0xFFD8DEE8, s.light());
        s.box(-0.18f, 0.05f, 0, 0.06f, 0.1f, len, FxSolids.IRON, 0xFFD8DEE8, s.light());
        for (int k = 0; k < g.length; k++) {
            s.box(0, 0.015f, -len / 2 + 0.5f + k, 0.62f, 0.03f, 0.14f, DARK_STEEL, 0xFFFFFFFF, s.light());
        }
        s.pop();
    }

    // ---------------------------------------------------------------- engrenages, boulons

    /** Un engrenage par colonne de la zone : sort du sol au télégraphe, tourne à fond pendant le coup. */
    private static void gears(TrapGeometry g, float active, float warning, FxSolids s) {
        float rise = active >= 0 ? Math.max(0.55f, Math.min(1, 0.55f + active / 8f * 0.45f))
                : warning > 0 ? 0.55f * FxEmit.easeOut(warning) : 0;
        if (rise <= 0) {
            return;
        }
        int x0 = (int) Math.floor(g.coreX - g.sizeX / 2.0);
        int z0 = (int) Math.floor(g.coreZ - g.sizeZ / 2.0);
        float spin = active >= 0 ? active * 22 : warning * 90;
        int n = 0;
        for (int dx = 0; dx < g.sizeX && n < MAX_TILES; dx++) {
            for (int dz = 0; dz < g.sizeZ && n < MAX_TILES; dz++, n++) {
                boolean odd = (dx + dz) % 2 == 1;
                s.push(x0 + dx + 0.5, g.coreY - 0.45 + rise * 0.5, z0 + dz + 0.5);
                if (g.sizeX < g.sizeZ) {
                    s.yaw(90);
                }
                s.gear(0.42f, 0.14f, 10, odd ? -spin : spin + 18, odd ? FxSolids.COPPER : FxSolids.BRASS,
                        active >= 0 ? FxEmit.heated(0.25f) : 0xFFFFFFFF, s.light());
                s.pop();
            }
        }
    }

    /** Boulons chauffés au rouge qui tombent de la faille et se plantent dans le sol de la zone. */
    private static void bolts(FxInstance fx, TrapGeometry g, float age, FxSolids s) {
        int n = FxEmit.count(fx, BOLTS);
        for (int i = 0; i < n; i++) {
            float start = 6 + i * 1.3f;
            float t = age - start;
            if (t < 0) {
                continue;
            }
            double x = g.coreX + FxDraw.signed(fx.seed, i * 3) * (g.sizeX / 2.0 - 0.2);
            double z = g.coreZ + FxDraw.signed(fx.seed, i * 3 + 1) * (g.sizeZ / 2.0 - 0.2);
            float fallT = Math.min(1, t / 4f);
            double y = g.coreY + 4.2 - 4.25 * fallT * fallT;
            float heat = Math.max(0.2f, 1 - Math.max(0, t - 4) / 30f);
            s.push(x, y, z);
            s.yaw(FxDraw.unit(fx.seed, i * 3 + 2) * 360);
            s.pitch(FxDraw.signed(fx.seed, i * 5) * 12);
            s.box(0, 0.25f, 0, 0.09f, 0.5f, 0.09f, FxSolids.IRON, FxEmit.heated(heat), s.glow());
            s.box(0, 0.5f, 0, 0.2f, 0.06f, 0.2f, FxSolids.DARK, FxEmit.heated(heat * 0.8f), s.glow());
            s.pop();
        }
    }
}
