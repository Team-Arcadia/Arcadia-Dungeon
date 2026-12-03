package com.arcadia.dungeon.core.model;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérification complète d'un PNG ({@link ModelLimits#pngSound}) : le corps compte, pas seulement l'en-tête. */
class PngSoundTest {

    private static byte[] chunk(String name, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] head = name.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        CRC32 crc = new CRC32();
        crc.update(head);
        crc.update(data);
        write32(out, data.length);
        out.writeBytes(head);
        out.writeBytes(data);
        write32(out, (int) crc.getValue());
        return out.toByteArray();
    }

    private static void write32(ByteArrayOutputStream out, int value) {
        out.write(value >>> 24);
        out.write(value >>> 16);
        out.write(value >>> 8);
        out.write(value);
    }

    private static byte[] deflate(byte[] raw) {
        Deflater deflater = new Deflater();
        deflater.setInput(raw);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        return out.toByteArray();
    }

    /** PNG RGBA 8 bits de {@code width} par {@code height}, dont les données d'image font {@code rawBytes} octets. */
    private static byte[] png(int width, int height, int rawBytes, int headerLength) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        write32(header, width);
        write32(header, height);
        header.writeBytes(new byte[] {8, 6, 0, 0, 0});
        header.writeBytes(new byte[headerLength - 13]);
        out.writeBytes(chunk("IHDR", header.toByteArray()));
        // Filtre 0 partout, pixels noirs transparents.
        out.writeBytes(chunk("IDAT", deflate(new byte[rawBytes])));
        out.writeBytes(chunk("IEND", new byte[0]));
        return out.toByteArray();
    }

    private static byte[] good() {
        return png(16, 16, 16 * (1 + 16 * 4), 13);
    }

    @Test
    void wholePngIsAccepted() {
        byte[] png = good();
        assertNotNull(ModelLimits.pngSize(png));
        assertTrue(ModelLimits.pngSound(png));
    }

    /** L'en-tête seul annonce 16×16 : avant la correction, ces fichiers passaient. */
    @Test
    void truncatedBodyIsRefused() {
        byte[] png = good();
        byte[] cut = java.util.Arrays.copyOf(png, 40);
        assertNotNull(ModelLimits.pngSize(cut), "l'en-tête reste lisible");
        assertFalse(ModelLimits.pngSound(cut));
        assertFalse(ModelLimits.pngSound(java.util.Arrays.copyOf(png, png.length - 12)), "sans bloc de fin");
    }

    @Test
    void corruptedBodyIsRefused() {
        byte[] png = good();
        byte[] broken = png.clone();
        broken[45] ^= 0x55;
        assertNotNull(ModelLimits.pngSize(broken));
        assertFalse(ModelLimits.pngSound(broken), "somme de contrôle fausse");
    }

    @Test
    void wrongAmountOfPixelsIsRefused() {
        assertFalse(ModelLimits.pngSound(png(16, 16, 15 * (1 + 16 * 4), 13)), "une ligne en moins");
        assertFalse(ModelLimits.pngSound(png(16, 16, 17 * (1 + 16 * 4), 13)), "une ligne en trop");
        byte[] raw = new byte[16 * 65];
        raw[65] = 9;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] ok = good();
        out.write(ok, 0, 33);
        out.writeBytes(chunk("IDAT", deflate(raw)));
        out.writeBytes(chunk("IEND", new byte[0]));
        assertFalse(ModelLimits.pngSound(out.toByteArray()), "filtre de ligne inconnu");
    }

    @Test
    void headerBlockLengthIsChecked() {
        assertNull(ModelLimits.pngSize(png(16, 16, 16 * 65, 20)));
    }

    /** Aucune texture livrée avec le mod n'est refusée par la vérification complète. */
    @Test
    void shippedTexturesAreSound() throws IOException {
        Path dir = Path.of("..", "neoforge", "src", "main", "resources", "assets", "arcadia_dungeon", "textures",
                "entity");
        if (!Files.isDirectory(dir)) {
            return;
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(dir)) {
            files = walk.filter(p -> p.toString().endsWith(".png")).toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            byte[] bytes = Files.readAllBytes(file);
            if (ModelLimits.pngSize(bytes) != null) {
                assertTrue(ModelLimits.pngSound(bytes), "refusé à tort : " + file);
            }
        }
    }
}
