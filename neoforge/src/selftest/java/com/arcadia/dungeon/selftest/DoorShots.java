package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.mist.KeyDoor;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;

/**
 * Grande porte du sceptre clé posée seule ({@link KeyDoor#test}) : fermée, entrouverte, ouverte, chacune de face,
 * de trois quarts et de profil, puis vue de près au passage. Le joueur passe en spectateur le temps des vues et
 * retrouve ensuite sa place.
 */
final class DoorShots {

    private static final float[] OPEN = {0, 0.16f, 1};
    private static final String[] OPEN_NAMES = {"fermee", "entrouverte", "ouverte"};
    /** Vues : angle autour de la porte (0 = face, côté du lanceur), distance, hauteur de l'œil. */
    private static final float[][] VIEWS = {{0, 10, 1.7f}, {42, 9, 2.4f}, {88, 8.5f, 1.7f}, {150, 9, 2.0f},
            {180, 9, 1.7f}};
    private static final String[] VIEW_NAMES = {"face", "trois-quarts", "profil", "dos-trois-quarts", "dos"};

    private static double dx;
    private static double dy;
    private static double dz;
    private static float yaw;
    private static double px;
    private static double py;
    private static double pz;
    private static float pyaw;
    private static float ppitch;

    private DoorShots() {}

    static void add(Scenario s) {
        s.act("porte d'essai posée", () -> {
            var p = Scenarios.mc().player;
            px = p.getX();
            py = p.getY();
            pz = p.getZ();
            pyaw = p.getYRot();
            ppitch = p.getXRot();
            yaw = Math.round(pyaw / 90f) * 90f;
            double r = Math.toRadians(yaw);
            dx = Math.floor(px) + 0.5 - Math.sin(r) * 8;
            dy = Math.floor(py);
            dz = Math.floor(pz) + 0.5 + Math.cos(r) * 8;
            Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
            Scenarios.mc().options.hideGui = true;
            Scenarios.cmd("gamemode spectator");
        }).waitTicks(3);
        for (int o = 0; o < OPEN.length; o++) {
            float open = OPEN[o];
            for (int v = 0; v < VIEWS.length; v++) {
                float[] view = VIEWS[v];
                s.act("porte " + OPEN_NAMES[o] + " " + VIEW_NAMES[v], () -> {
                            KeyDoor.test(dx, dy, dz, (float) Math.toRadians(yaw), open);
                            look(yaw + 180 + view[0], view[1], view[2]);
                        })
                        .waitTicks(4)
                        .shot("porte-" + OPEN_NAMES[o] + "-" + VIEW_NAMES[v]);
            }
        }
        s.act("porte ouverte, au passage", () -> look(yaw + 180, 2.2f, 1.9f))
                .waitTicks(4)
                .shot("porte-ouverte-passage")
                .act("porte ouverte, de trois quarts tout près", () -> look(yaw + 180 + 50, 4.2f, 1.7f))
                .waitTicks(4)
                .shot("porte-ouverte-trois-quarts-pres")
                .act("porte ouverte, dans la brume", () -> look(yaw + 180, 0.9f, 1.9f))
                .waitTicks(4)
                .shot("porte-ouverte-traversee")
                .act("porte entrouverte, de près", () -> {
                    KeyDoor.test(dx, dy, dz, (float) Math.toRadians(yaw), 0.3f);
                    look(yaw + 180 + 20, 4.5f, 1.7f);
                })
                .waitTicks(4)
                .shot("porte-entrouverte-pres")
                .act("porte d'essai retirée", () -> {
                    KeyDoor.testOff();
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.cmd("gamemode creative");
                    teleport(px, py, pz, pyaw, ppitch);
                })
                .waitTicks(4);
    }

    /** Œil à {@code dist} du centre de la porte dans la direction {@code around} (degrés), regard sur la porte. */
    private static void look(float around, float dist, float eye) {
        double r = Math.toRadians(around);
        double cx = dx;
        double cy = dy + 2.4;
        double cz = dz;
        double ex = cx - Math.sin(r) * dist;
        double ez = cz + Math.cos(r) * dist;
        double ey = dy + eye;
        double lx = cx - ex;
        double lz = cz - ez;
        float lookYaw = (float) Math.toDegrees(Math.atan2(-lx, lz));
        float lookPitch = (float) -Math.toDegrees(Math.atan2(cy - ey, Math.sqrt(lx * lx + lz * lz)));
        teleport(ex, ey - 1.62, ez, lookYaw, lookPitch);
    }

    private static void teleport(double x, double y, double z, float yaw, float pitch) {
        var id = Scenarios.mc().player.getUUID();
        Scenarios.server(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) {
                p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch);
            }
            return null;
        });
    }
}
