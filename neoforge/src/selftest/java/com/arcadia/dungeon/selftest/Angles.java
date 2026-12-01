package com.arcadia.dungeon.selftest;

import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/**
 * Trois vues d'un effet pour vérifier qu'il garde du volume sous tous les angles (docs/FX-VOLUME.md) : rasante (œil à
 * ras du sol, dans le plan des cercles et des marques), de côté à la hauteur de l'effet (dans le plan des disques
 * couchés en l'air), de dessus. Le joueur passe en spectateur le temps des vues (il traverse le sol sans être
 * repoussé), puis retrouve sa place, son regard et le mode créatif.
 */
final class Angles {

    /** Ticks pris par {@link #around} (pour garder le rythme des captures suivantes). */
    static final int TICKS = 18;
    private static final float EYE = 1.62f;

    private static double sx;
    private static double sy;
    private static double sz;
    private static float syaw;
    private static float spitch;

    private Angles() {}

    /**
     * Ajoute les trois vues de {@code target} (centre de l'effet) au scénario ; {@code above} : hauteur de la cible
     * au-dessus du dessus du sol (lu à l'exécution, pas à la construction), {@code dist} : distance horizontale.
     */
    static void around(Scenario s, String id, Supplier<Vec3> target, double above, double dist) {
        s.act(id + " : vue rasante", () -> {
                    var p = Scenarios.mc().player;
                    sx = p.getX();
                    sy = p.getY();
                    sz = p.getZ();
                    syaw = p.getYRot();
                    spitch = p.getXRot();
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.cmd("gamemode spectator");
                })
                // Spectateur d'abord : téléporté dans le sol en créatif, le joueur y tomberait.
                .waitTicks(3)
                .act(id + " : place rasante", () -> place(target.get(), syaw, dist, target.get().y - above + 0.35))
                .waitTicks(3)
                .shot(id + "-angle-rasant")
                .act(id + " : vue de côté", () -> {
                    Vec3 t = target.get();
                    place(t, syaw + 90, dist, t.y);
                })
                .waitTicks(3)
                .shot(id + "-angle-cote")
                .act(id + " : vue de dessus", () -> {
                    Vec3 t = target.get();
                    place(t, syaw + 20, dist * 0.45, t.y + dist * 0.95);
                })
                .waitTicks(3)
                .shot(id + "-angle-dessus")
                .act(id + " : retour", () -> {
                    Scenarios.cmd("gamemode creative");
                    teleport(sx, sy, sz, syaw, spitch);
                });
    }

    /**
     * Vue du joueur (effet porté par lui : sceptre, geste) sous un autre regard : caméra {@code type}, tangage
     * {@code pitch} (en 3e personne, regard levé = caméra au ras du sol, regard baissé = caméra au-dessus), puis
     * tangage rendu.
     */
    static void pitch(Scenario s, String id, CameraType type, float pitch) {
        s.act(id + " : regard " + pitch, () -> {
                    var p = Scenarios.mc().player;
                    savedPitch = p.getXRot();
                    Scenarios.mc().options.setCameraType(type);
                    p.setXRot(pitch);
                    p.xRotO = pitch;
                })
                .waitTicks(2)
                .shot(id)
                .act(id + " : regard rendu", () -> {
                    var p = Scenarios.mc().player;
                    p.setXRot(savedPitch);
                    p.xRotO = savedPitch;
                });
    }

    private static float savedPitch;

    /** Œil à {@code eyeY}, à {@code dist} de la cible dans la direction du regard {@code yaw}, regard sur la cible. */
    private static void place(Vec3 t, float yaw, double dist, double eyeY) {
        double r = Math.toRadians(yaw);
        double ex = t.x + Math.sin(r) * dist;
        double ez = t.z - Math.cos(r) * dist;
        double dx = t.x - ex;
        double dz = t.z - ez;
        double dy = t.y - eyeY;
        float lookYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float lookPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        teleport(ex, eyeY - EYE, ez, lookYaw, lookPitch);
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
