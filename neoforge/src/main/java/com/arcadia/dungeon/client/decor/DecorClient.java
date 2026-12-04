package com.arcadia.dungeon.client.decor;

import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.core.dungeon.Atmosphere;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.net.DecorState;
import com.arcadia.dungeon.world.DungeonDimension;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * Côté client des décors en volume (marqueurs {@code decor}) et de l'atmosphère d'une instance : garde la liste reçue
 * du serveur ({@link DecorState}, une fois à l'entrée), l'oublie à la sortie ou hors de la dimension des donjons, et
 * choisit à chaque image les décors proches et devant la caméra ({@value #RANGE} blocs, {@link #budget()} au plus, les
 * plus proches d'abord). Les pièces pleines sont dessinées après les entités ({@link DecorMesh}), les lueurs par le
 * moteur d'effets ({@link DecorGlow}). Dans l'éditeur de salles, les décors de la pièce ouverte sont montrés de même.
 * Aucune allocation par image.
 */
public final class DecorClient {

    static final double RANGE = 64;
    static final int MAX_DRAWN = 48;

    /** Liste de la partie (reçue du serveur) et liste de l'éditeur (pièce ouverte). */
    static final DecorStore RUN = new DecorStore(DecorState.MAX_TOTAL);
    static final DecorStore PREVIEW = new DecorStore(256);

    /** Décors retenus pour l'image en cours : magasin et index. */
    static final DecorStore[] DRAWN_STORE = new DecorStore[MAX_DRAWN];
    static final int[] DRAWN = new int[MAX_DRAWN];
    static int drawn;
    private static final double[] DIST = new double[MAX_DRAWN];
    private static final Vector3f LOOK = new Vector3f();

    static long instance;
    static Atmosphere atmosphere = Atmosphere.NONE;
    private static int editorRevision = -1;
    private static DecorMesh mesh;

    private DecorClient() {}

    public static void register(IEventBus modBus) {
        DecorState.handler = DecorClient::receive;
        FxEngine.ambient(new DecorGlow());
        NeoForge.EVENT_BUS.addListener(DecorClient::render);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        PeaksSky.register(modBus);
        DecorSounds.register();
    }

    /** Message du serveur (thread client). */
    static void receive(DecorState state) {
        switch (state.op()) {
            case DecorState.RESET -> clear();
            case DecorState.BEGIN -> {
                RUN.clear();
                instance = state.instance();
                atmosphere = state.atmosphere();
                RUN.addAll(state.decors());
            }
            default -> {
                if (state.instance() == instance) {
                    RUN.addAll(state.decors());
                }
            }
        }
    }

    static void clear() {
        RUN.clear();
        instance = 0;
        atmosphere = Atmosphere.NONE;
    }

    /** Atmosphère en cours ({@link Atmosphere#NONE} hors d'une instance qui en a une). */
    public static Atmosphere atmosphere() {
        return atmosphere;
    }

    /** Décors reçus de la partie (auto-test). */
    public static int count() {
        return RUN.count;
    }

    /** Décors dessinés à la dernière image (auto-test). */
    public static int drawnCount() {
        return drawn;
    }

    /** Reçoit un décor proche : sorte ({@link DecorState#KINDS}), centre et clé stable de sa place. */
    public interface Visitor {
        void visit(String kind, double x, double y, double z, long key);
    }

    /** Décors (partie et aperçu de l'éditeur) à moins de {@code range} blocs du point ; rend leur nombre. */
    public static int near(double x, double y, double z, double range, Visitor visitor) {
        return near(RUN, x, y, z, range, visitor) + near(PREVIEW, x, y, z, range, visitor);
    }

    private static int near(DecorStore s, double x, double y, double z, double range, Visitor visitor) {
        int n = 0;
        for (int i = 0; i < s.count; i++) {
            double cx = (s.x0[i] + s.x1[i] + 1) * 0.5;
            double cy = (s.y0[i] + s.y1[i] + 1) * 0.5 - (s.hangs(i) ? s.length[i] * 0.5 : 0);
            double cz = (s.z0[i] + s.z1[i] + 1) * 0.5;
            double dx = cx - x, dy = cy - y, dz = cz - z;
            if (dx * dx + dy * dy + dz * dz <= range * range && s.kind[i] < DecorState.KINDS.length) {
                visitor.visit(DecorState.KINDS[s.kind[i]], cx, cy, cz,
                        BlockPos.asLong(s.x0[i], s.y0[i], s.z0[i]) * 31 + s.kind[i]);
                n++;
            }
        }
        return n;
    }

    /** Hauteur du joueur dans l'instance, 0 (pied) à 1 ({@value PeaksSky#ALTITUDE_SPAN} blocs au-dessus). */
    static float altitude(double y) {
        double base = BlockPos.of(instance).getY();
        return (float) Math.max(0, Math.min(1, (y - base) / PeaksSky.ALTITUDE_SPAN));
    }

    /** Décors dessinés au plus selon l'option « Particules ». */
    static int budget() {
        ParticleStatus status = Minecraft.getInstance().options.particles().get();
        return status == ParticleStatus.MINIMAL ? 12 : status == ParticleStatus.DECREASED ? 28 : MAX_DRAWN;
    }

    /** Part de densité des braises, brumes et particules selon l'option « Particules ». */
    static float density() {
        ParticleStatus status = Minecraft.getInstance().options.particles().get();
        return status == ParticleStatus.MINIMAL ? 0.25f : status == ParticleStatus.DECREASED ? 0.55f : 1f;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (RUN.count > 0 || !atmosphere.isNone()) {
            if (mc.level == null || mc.level.dimension() != DungeonDimension.KEY) {
                clear();
            }
        }
        if (EditorClientState.revision() != editorRevision) {
            editorRevision = EditorClientState.revision();
            PREVIEW.clear();
            if (EditorClientState.active()) {
                BlockPos o = EditorClientState.state().origin();
                List<Marker> markers = EditorClientState.markers();
                for (Marker m : markers) {
                    if (m.type() == MarkerType.DECOR) {
                        PREVIEW.add(m, o.getX(), o.getY(), o.getZ());
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- choix des décors

    /** Retient les décors proches et devant la caméra, les plus proches d'abord (tri par insertion, sans allocation). */
    static void select(Camera camera) {
        drawn = 0;
        if (RUN.count == 0 && PREVIEW.count == 0) {
            return;
        }
        Vec3 cam = camera.getPosition();
        LOOK.set(camera.getLookVector());
        int budget = budget();
        consider(RUN, cam, budget);
        consider(PREVIEW, cam, budget);
    }

    private static void consider(DecorStore s, Vec3 cam, int budget) {
        for (int i = 0; i < s.count; i++) {
            double cx = (s.x0[i] + s.x1[i] + 1) * 0.5;
            double cy = (s.y0[i] + s.y1[i] + 1) * 0.5 - (s.hangs(i) ? s.length[i] * 0.5 : 0);
            double cz = (s.z0[i] + s.z1[i] + 1) * 0.5;
            double radius = s.radius(i);
            double dx = cx - cam.x;
            double dy = cy - cam.y;
            double dz = cz - cam.z;
            double d2 = dx * dx + dy * dy + dz * dz;
            double reach = RANGE + radius;
            if (d2 > reach * reach) {
                continue;
            }
            double d = Math.sqrt(d2);
            if (d > radius + 2 && (dx * LOOK.x + dy * LOOK.y + dz * LOOK.z) < -radius) {
                continue;
            }
            double key = Math.max(0, d - radius);
            if (drawn == budget && key >= DIST[drawn - 1]) {
                continue;
            }
            int at = drawn < budget ? drawn++ : budget - 1;
            while (at > 0 && DIST[at - 1] > key) {
                DIST[at] = DIST[at - 1];
                DRAWN[at] = DRAWN[at - 1];
                DRAWN_STORE[at] = DRAWN_STORE[at - 1];
                at--;
            }
            DIST[at] = key;
            DRAWN[at] = i;
            DRAWN_STORE[at] = s;
        }
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || RUN.count == 0 && PREVIEW.count == 0) {
            drawn = 0;
            return;
        }
        select(event.getCamera());
        if (drawn == 0) {
            return;
        }
        if (mesh == null) {
            mesh = new DecorMesh();
        }
        float time = (mc.level.getGameTime() % 240000L) + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        mesh.begin(event.getPoseStack(), mc.level, cam.x, cam.y, cam.z);
        for (int k = 0; k < drawn; k++) {
            mesh.draw(DRAWN_STORE[k], DRAWN[k], time);
        }
        mesh.end();
    }

    // ---------------------------------------------------------------- liste

    /** Décors en tableaux (aucun objet par décor). */
    static final class DecorStore {
        final int[] kind;
        final int[] facing;
        final int[] length;
        final int[] variant;
        final float[] scale;
        final int[] x0;
        final int[] y0;
        final int[] z0;
        final int[] x1;
        final int[] y1;
        final int[] z1;
        int count;

        DecorStore(int capacity) {
            kind = new int[capacity];
            facing = new int[capacity];
            length = new int[capacity];
            variant = new int[capacity];
            scale = new float[capacity];
            x0 = new int[capacity];
            y0 = new int[capacity];
            z0 = new int[capacity];
            x1 = new int[capacity];
            y1 = new int[capacity];
            z1 = new int[capacity];
        }

        void clear() {
            count = 0;
        }

        void addAll(List<DecorState.Decor> decors) {
            for (DecorState.Decor d : decors) {
                put(d.kind(), d.facing(), d.length(), d.scale(), d.variant(), d.x0(), d.y0(), d.z0(), d.x1(), d.y1(),
                        d.z1());
            }
        }

        void add(Marker m, int ox, int oy, int oz) {
            int k = Arrays.asList(DecorState.KINDS).indexOf(m.params().text("kind"));
            if (k < 0) {
                return;
            }
            Facing f = m.facing();
            int facing = f == Facing.NORTH ? 0 : f == Facing.EAST ? 1 : f == Facing.WEST ? 3 : 2;
            put(k, facing, m.params().integer("length"), (float) m.params().number("scale"), m.params().integer("variant"),
                    ox + m.min().x(), oy + m.min().y(), oz + m.min().z(), ox + m.max().x(), oy + m.max().y(),
                    oz + m.max().z());
        }

        private void put(int k, int f, int len, float sc, int v, int ax, int ay, int az, int bx, int by, int bz) {
            if (count >= kind.length) {
                return;
            }
            int i = count++;
            kind[i] = k;
            facing[i] = f;
            length[i] = len;
            scale[i] = sc;
            variant[i] = v;
            x0[i] = Math.min(ax, bx);
            y0[i] = Math.min(ay, by);
            z0[i] = Math.min(az, bz);
            x1[i] = Math.max(ax, bx);
            y1[i] = Math.max(ay, by);
            z1[i] = Math.max(az, bz);
        }

        /** Chaîne ou bannière : pendue sous le point. */
        boolean hangs(int i) {
            return kind[i] <= DecorMesh.BANNER;
        }

        double radius(int i) {
            double sx = x1[i] - x0[i] + 1;
            double sy = y1[i] - y0[i] + 1 + (hangs(i) ? length[i] : 0);
            double sz = z1[i] - z0[i] + 1;
            return 0.5 * Math.sqrt(sx * sx + sy * sy + sz * sz) + scale[i];
        }

        /** Normale horizontale du décor (x, z) : nord, est, sud, ouest. */
        int nx(int i) {
            return facing[i] == 1 ? 1 : facing[i] == 3 ? -1 : 0;
        }

        int nz(int i) {
            return facing[i] == 0 ? -1 : facing[i] == 2 ? 1 : 0;
        }
    }
}
