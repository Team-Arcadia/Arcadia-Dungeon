package com.arcadia.dungeon.core.anim;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sous-pistes des événements qui se chevauchent, aimantation, décalage borné, durée d'un Ogg Vorbis. */
class EventLanesTest {

    @Test
    void overlappingBlocksGetTheirOwnLane() {
        // 0-10 et 5-15 se chevauchent ; 10-12 reprend la première ; 20 seul.
        int[] lanes = EventLanes.lanes(new int[] {5, 0, 10, 20}, new int[] {15, 10, 12, 20});
        assertArrayEquals(new int[] {1, 0, 0, 0}, lanes);
        assertEquals(2, EventLanes.count(lanes));
        assertEquals(0, EventLanes.count(EventLanes.lanes(new int[0], new int[0])));
    }

    @Test
    void emptyBlocksAtTheSameTickStillSplit() {
        int[] lanes = EventLanes.lanes(new int[] {4, 4, 4}, new int[] {4, 4, 4});
        assertArrayEquals(new int[] {0, 1, 2}, lanes);
    }

    @Test
    void snapPrefersTheNearestMagnetInRange() {
        assertEquals(18, EventLanes.snap(16.6, new int[] {18, 30}, 2, 40));
        assertEquals(17, EventLanes.snap(16.6, new int[] {30}, 2, 40));
        assertEquals(15, EventLanes.snap(15.2, new int[] {14, 15}, 2, 40));
        assertEquals(40, EventLanes.snap(44, new int[0], 2, 40));
        assertEquals(0, EventLanes.snap(-3, new int[0], 2, 40));
    }

    @Test
    void groupShiftStaysInsideTheClip() {
        assertEquals(-2, EventLanes.clampShift(new int[] {2, 9}, -5, 40));
        assertEquals(31, EventLanes.clampShift(new int[] {2, 9}, 50, 40));
        assertEquals(3, EventLanes.clampShift(new int[] {2, 9}, 3, 40));
        assertEquals(0, EventLanes.clampShift(new int[0], 3, 40));
    }

    @Test
    void oggLengthReadsRateAndLastGranule() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] id = new byte[30];
        id[0] = 1;
        System.arraycopy("vorbis".getBytes(), 0, id, 1, 6);
        id[11] = 1;
        put(id, 12, 44100, 4);
        page(out, 0, id);
        page(out, -1, new byte[40]);
        page(out, 66150, new byte[12]);
        assertEquals(30, OggLength.ticks(out.toByteArray()));
        assertEquals(-1, OggLength.ticks(new byte[] {1, 2, 3}));
        assertEquals(-1, OggLength.ticks(null));
    }

    private static void page(ByteArrayOutputStream out, long granule, byte[] body) {
        byte[] head = new byte[28];
        System.arraycopy("OggS".getBytes(), 0, head, 0, 4);
        put(head, 6, granule, 8);
        head[26] = 1;
        head[27] = (byte) body.length;
        out.writeBytes(head);
        out.writeBytes(body);
    }

    private static void put(byte[] data, int at, long value, int bytes) {
        for (int b = 0; b < bytes; b++) {
            data[at + b] = (byte) (value >>> 8 * b);
        }
    }
}
