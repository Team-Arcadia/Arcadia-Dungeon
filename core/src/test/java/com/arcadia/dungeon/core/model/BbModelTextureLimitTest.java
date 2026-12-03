package com.arcadia.dungeon.core.model;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Texture embarquée dans un {@code .bbmodel} : ses dimensions sont jugées sur l'en-tête PNG, avant tout décodage. */
class BbModelTextureLimitTest {

    /** En-tête PNG seul (signature et bloc IHDR), aux dimensions données : assez pour {@link ModelLimits#pngSize}. */
    private static byte[] header(int width, int height) {
        byte[] png = new byte[64];
        long signature = 0x89504E470D0A1A0AL;
        for (int i = 0; i < 8; i++) {
            png[i] = (byte) (signature >>> (56 - 8 * i));
        }
        png[11] = 13;
        png[12] = 'I';
        png[13] = 'H';
        png[14] = 'D';
        png[15] = 'R';
        for (int i = 0; i < 4; i++) {
            png[16 + i] = (byte) (width >>> (24 - 8 * i));
            png[20 + i] = (byte) (height >>> (24 - 8 * i));
        }
        png[24] = 1;
        return png;
    }

    private static BbModel.Imported read(String source) {
        return BbModel.read("{\"meta\":{},\"resolution\":{\"width\":16,\"height\":16},\"elements\":[],"
                + "\"textures\":[{\"source\":\"" + source + "\"}]}");
    }

    @Test
    void aHugeEmbeddedTextureIsLeftAside() {
        String prefix = "data:image/png;base64,";
        // 20 000 pixels de côté en quelques octets : jamais rendue à l'appelant, donc jamais décodée.
        assertNull(read(prefix + Base64.getEncoder().encodeToString(header(20_000, 20_000))).texture());
        assertNull(read(prefix + Base64.getEncoder().encodeToString(new byte[64])).texture(), "pas un PNG");
        // Plus gros que le plus gros PNG admis : même pas décodé de sa base64.
        assertNull(read(prefix + "A".repeat((ModelLimits.MAX_PNG_BYTES + 2) / 3 * 4 + 4)).texture());
        byte[] kept = read(prefix + Base64.getEncoder().encodeToString(header(16, 32))).texture();
        assertNotNull(kept);
        assertEquals(32, ModelLimits.pngSize(kept)[1]);
    }
}
