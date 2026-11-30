package com.arcadia.dungeon.mist;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Sièges de la salle : un présentoir invisible (sans gravité ni boîte) sous chaque joueur assis. Le siège 0 est celui
 * du haut, 1 à 6 les sièges latéraux ; au-delà, le joueur est posé debout près de la table. Un siège sans passager
 * (joueur levé, parti, déconnecté) est retiré ; un siège orphelin (arrêt brutal) aussi, au balayage suivant.
 */
final class MistSeats {

    static final String TAG = "arcadia_dungeon_mist_seat";
    static final int COUNT = 1 + MistHall.SIDE_SEATS.length * 2;
    /** Hauteur du présentoir au-dessus du bloc d'assise : hanches du joueur assis sur la marche. */
    private static final double RIDE = 0.35;

    private final Map<UUID, Display.ItemDisplay> byPlayer = new HashMap<>();

    static Vec3 position(int seat) {
        if (seat <= 0) {
            return new Vec3(MistHall.SEAT_X, MistHall.HIGH_Y + RIDE, MistHall.SEAT_Z);
        }
        if (seat < COUNT) {
            int i = seat - 1;
            int x = MistHall.SIDE_SEATS[i % MistHall.SIDE_SEATS.length];
            int z = i < MistHall.SIDE_SEATS.length ? -MistHall.SIDE_Z : MistHall.SIDE_Z;
            return new Vec3(x + 0.5, MistHall.FLOOR + 1 + RIDE, z + 0.5);
        }
        return new Vec3(-12.5 + (seat - COUNT) % 8 * 3, MistHall.FLOOR + 1, seat % 2 == 0 ? -2.5 : 3.5);
    }

    static float yaw(int seat) {
        if (seat <= 0) {
            return MistHall.SEAT_YAW;
        }
        if (seat < COUNT) {
            return seat - 1 < MistHall.SIDE_SEATS.length ? 0 : 180;
        }
        return seat % 2 == 0 ? 0 : 180;
    }

    void seat(ServerLevel hall, ServerPlayer player, int seat) {
        release(player);
        if (seat >= COUNT) {
            return;
        }
        Vec3 at = position(seat);
        Display.ItemDisplay display = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, hall);
        display.setPos(at.x, at.y, at.z);
        display.setYRot(yaw(seat));
        display.addTag(TAG);
        display.setNoGravity(true);
        if (hall.addFreshEntity(display)) {
            player.startRiding(display, true);
            byPlayer.put(player.getUUID(), display);
        }
    }

    void release(ServerPlayer player) {
        Display.ItemDisplay display = byPlayer.remove(player.getUUID());
        if (display != null) {
            display.ejectPassengers();
            display.discard();
        }
    }

    /** Retire les sièges vides et les orphelins. */
    void sweep(ServerLevel hall) {
        Iterator<Map.Entry<UUID, Display.ItemDisplay>> it = byPlayer.entrySet().iterator();
        while (it.hasNext()) {
            Display.ItemDisplay display = it.next().getValue();
            if (!display.isAlive() || display.getPassengers().isEmpty()) {
                display.discard();
                it.remove();
            }
        }
        for (Entity e : hall.getEntities(EntityTypeTest.forClass(Display.ItemDisplay.class),
                e -> e.getTags().contains(TAG))) {
            if (!byPlayer.containsValue(e)) {
                e.discard();
            }
        }
    }

    int count() {
        return byPlayer.size();
    }

    void clear() {
        for (Display.ItemDisplay display : byPlayer.values()) {
            display.discard();
        }
        byPlayer.clear();
    }
}
