package com.arcadia.dungeon.core.sync;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Synchronisation par manifeste : empreinte, compression bornée, manifeste, cache disque. */
class SyncTest {

    private static byte[] text(int size) {
        StringBuilder out = new StringBuilder();
        while (out.length() < size) {
            out.append("{\"bone\":\"arm_r\",\"pivot\":[1.5,2.0,-3.25],\"cubes\":[]},");
        }
        return out.substring(0, size).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] noise(int size, long seed) {
        byte[] out = new byte[size];
        new Random(seed).nextBytes(out);
        return out;
    }

    // ---------------------------------------------------------------- empreinte

    @Test
    void shaIsTheKnownSha256() {
        // Vecteur d'essai public de SHA-256 pour « abc ».
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                SyncPack.hex(SyncPack.sha("abc".getBytes(StandardCharsets.US_ASCII))));
        assertEquals(SyncPack.hex(SyncPack.sha("abc".getBytes(StandardCharsets.US_ASCII))),
                SyncPack.hex(SyncPack.sha("a".getBytes(StandardCharsets.US_ASCII),
                        "bc".getBytes(StandardCharsets.US_ASCII))));
        assertTrue(SyncPack.validHex(SyncPack.hex(SyncPack.sha(new byte[0]))));
        assertFalse(SyncPack.validHex("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"));
        assertFalse(SyncPack.validHex("../../etc"));
        assertFalse(SyncPack.validHex(null));
    }

    @Test
    void modelShaIsItsContainerSha() {
        byte[] json = text(500);
        byte[] png = noise(300, 1);
        byte[] container = SyncPack.container(json, png);
        assertEquals(SyncPack.hex(SyncPack.sha(container)), SyncPack.hex(SyncPack.modelSha(json, png)));
        byte[][] back = SyncPack.open(container, 1000, 1000);
        assertNotNull(back);
        assertArrayEquals(json, back[0]);
        assertArrayEquals(png, back[1]);
        // La coupure entre JSON et PNG fait partie de l'empreinte.
        byte[] moved = SyncPack.modelSha(Arrays.copyOf(json, 499), concat(new byte[] {json[499]}, png));
        assertFalse(Arrays.equals(moved, SyncPack.modelSha(json, png)));
        assertNull(SyncPack.open(container, 499, 1000), "JSON au-delà du plafond");
        assertNull(SyncPack.open(container, 1000, 299), "PNG au-delà du plafond");
        assertNull(SyncPack.open(new byte[] {0, 0, 1, 0, 5}, 1000, 1000), "longueur annoncée plus grande que le reste");
        assertNull(SyncPack.open(new byte[] {(byte) 0xff, 0, 0, 0, 5}, 1000, 1000), "longueur négative");
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    // ---------------------------------------------------------------- compression

    @Test
    void packRoundTripsAndShrinksText() {
        byte[] json = text(200_000);
        byte[] png = noise(4_000, 2);
        byte[] packed = SyncPack.pack(json, png);
        assertNotNull(packed);
        assertTrue(packed.length < (json.length + png.length) / 4, "taille compressée : " + packed.length);
        byte[] raw = SyncPack.unpack(packed, json.length + png.length, 1 << 20);
        assertArrayEquals(concat(json, png), raw);
    }

    @Test
    void packGivesUpWhenNothingIsGained() {
        assertNull(SyncPack.pack(noise(50_000, 3)), "du bruit ne se compresse pas : envoi tel quel");
        assertNull(SyncPack.pack(text(20)), "trop petit pour valoir un en-tête");
    }

    @Test
    void unpackRefusesLiesAndDamage() {
        byte[] raw = text(10_000);
        byte[] packed = SyncPack.pack(raw);
        assertNotNull(packed);
        assertNull(SyncPack.unpack(packed, raw.length, raw.length - 1), "annonce au-delà du plafond");
        assertNull(SyncPack.unpack(packed, raw.length - 1, 1 << 20), "flux plus long que l'annonce");
        assertNull(SyncPack.unpack(packed, raw.length + 1, 1 << 20), "flux plus court que l'annonce");
        assertNull(SyncPack.unpack(Arrays.copyOf(packed, packed.length / 2), raw.length, 1 << 20), "flux tronqué");
        byte[] broken = packed.clone();
        broken[0] ^= 0x55;
        assertNull(SyncPack.unpack(broken, raw.length, 1 << 20), "en-tête abîmé");
        assertNull(SyncPack.unpack(packed, 0, 1 << 20));
        assertNull(SyncPack.unpack(null, 10, 1 << 20));
    }

    @Test
    void unpackNeverAllocatesBeyondTheAnnouncedSize() {
        // Bombe : 64 Mio de zéros tiennent en quelques dizaines de Kio ; l'annonce (fausse) borne tout.
        byte[] bomb = SyncPack.pack(new byte[64 << 20]);
        assertNotNull(bomb);
        assertTrue(bomb.length < 100_000);
        assertNull(SyncPack.unpack(bomb, 1 << 20, 1 << 20), "le flux contient plus que l'annonce");
        assertNull(SyncPack.unpack(bomb, 64 << 20, 2 << 20), "l'annonce dépasse le plafond");
    }

    // ---------------------------------------------------------------- manifeste

    @Test
    void manifestKeysAndItems() {
        assertTrue(SyncManifest.validKey("peaks_champion"));
        assertTrue(SyncManifest.validKey("peaks_champion/idle"));
        assertTrue(SyncManifest.validKey("fx/action.bolt_rain"));
        assertTrue(SyncManifest.validKey("fx/action." + "a".repeat(32)));
        assertFalse(SyncManifest.validKey("fx/action."));
        assertFalse(SyncManifest.validKey("fx/action.a.b"));
        assertFalse(SyncManifest.validKey("fx/other.name"));
        assertFalse(SyncManifest.validKey("peaks_champion/"));
        assertFalse(SyncManifest.validKey("/idle"));
        assertFalse(SyncManifest.validKey("a/b/c"));
        assertFalse(SyncManifest.validKey("../models"));
        assertFalse(SyncManifest.validKey("Model"));
        assertFalse(SyncManifest.validKey(""));
        assertFalse(SyncManifest.validKey("a".repeat(SyncManifest.MAX_KEY + 1)));
        SyncManifest.Item clip = new SyncManifest.Item(SyncManifest.clipKey("squire", "walk"), "00", 10);
        assertTrue(clip.clip());
        assertEquals("squire", clip.model());
        assertEquals("walk", clip.state());
        SyncManifest.Item model = new SyncManifest.Item("squire", "00", 10);
        assertFalse(model.clip());
        assertEquals("squire", model.model());
    }

    @Test
    void missingIsOnlyWhatChanged() {
        List<SyncManifest.Item> manifest = List.of(new SyncManifest.Item("a", "s1", 1),
                new SyncManifest.Item("b", "s2", 1), new SyncManifest.Item("a/idle", "s3", 1));
        Map<String, String> have = new HashMap<>();
        assertEquals(3, SyncManifest.missing(manifest, have).size(), "premier passage : tout manque");
        have.put("a", "s1");
        have.put("b", "s2");
        have.put("a/idle", "s3");
        assertTrue(SyncManifest.missing(manifest, have).isEmpty(), "second passage : rien à redemander");
        have.put("b", "ancienne");
        List<SyncManifest.Item> changed = SyncManifest.missing(manifest, have);
        assertEquals(1, changed.size());
        assertEquals("b", changed.get(0).key(), "seul le contenu changé est redemandé");
    }

    @Test
    void pagesAreBounded() {
        assertEquals(1, SyncManifest.pages(List.of()).size(), "une page même vide");
        List<SyncManifest.Item> many = new ArrayList<>();
        for (int i = 0; i < SyncManifest.PAGE * 2 + 1; i++) {
            many.add(new SyncManifest.Item("m" + i, "s", 1));
        }
        List<List<SyncManifest.Item>> pages = SyncManifest.pages(many);
        assertEquals(3, pages.size());
        assertEquals(SyncManifest.PAGE, pages.get(0).size());
        assertEquals(1, pages.get(2).size());
        for (int i = 0; i < SyncManifest.PAGE * SyncManifest.MAX_PAGES; i++) {
            many.add(new SyncManifest.Item("n" + i, "s", 1));
        }
        assertEquals(SyncManifest.MAX_PAGES, SyncManifest.pages(many).size(), "jamais plus de pages que le plafond");
        // Le pire cas réel (98 modèles et 24 clips chacun) tient sous le plafond.
        assertTrue((34 + 64) * (1 + 24) <= SyncManifest.PAGE * SyncManifest.MAX_PAGES);
    }

    // ---------------------------------------------------------------- cache disque

    @Test
    void cacheKeepsReadsAndVerifies(@TempDir Path dir) throws IOException {
        SyncCache cache = new SyncCache(dir.resolve("sync"), 1 << 20, 16);
        byte[] content = text(5_000);
        String sha = SyncPack.hex(SyncPack.sha(content));
        assertNull(cache.read(sha, 1 << 20), "cache vide");
        assertTrue(cache.write(content));
        assertArrayEquals(content, cache.read(sha, 1 << 20));
        assertNull(cache.read(sha, 100), "plus gros que ce que l'appelant accepte");
        assertNull(cache.read(sha, 1 << 20), "un fichier trop gros est supprimé");
        assertTrue(cache.write(content));
        // Fichier abîmé sur le disque : refusé et supprimé, jamais rendu.
        Path file = dir.resolve("sync").resolve(sha + ".bin");
        byte[] damaged = content.clone();
        damaged[10] ^= 1;
        Files.write(file, damaged);
        assertNull(cache.read(sha, 1 << 20));
        assertFalse(Files.exists(file));
        assertNull(cache.read("../" + sha, 1 << 20), "nom qui n'est pas une empreinte");
        assertFalse(cache.write(new byte[0]));
        assertFalse(cache.write(new byte[(1 << 20) + 1]), "plus gros que le cache entier");
    }

    @Test
    void cacheCleanIsBoundedAndDropsStrangers(@TempDir Path dir) throws IOException {
        Path folder = dir.resolve("sync");
        SyncCache cache = new SyncCache(folder, 10_000, 3);
        List<String> shas = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            byte[] content = noise(1_000, 100 + i);
            assertTrue(cache.write(content));
            String sha = SyncPack.hex(SyncPack.sha(content));
            shas.add(sha);
            // Dates de dernier usage espacées : le plus ancien est le premier écrit.
            Files.setLastModifiedTime(folder.resolve(sha + ".bin"), FileTime.fromMillis(1_000_000L + i * 10_000L));
        }
        Files.writeString(folder.resolve("notes.txt"), "étranger");
        Files.write(folder.resolve(shas.get(0) + ".tmp"), new byte[10]);
        Files.createDirectories(folder.resolve("sous-dossier"));
        SyncCache.Cleaned cleaned = cache.clean();
        assertEquals(3, cleaned.kept(), "borne en nombre de fichiers");
        assertEquals(3_000, cleaned.keptBytes());
        assertEquals(4, cleaned.removed(), "deux anciens, le fichier étranger et l'écriture interrompue");
        assertFalse(Files.exists(folder.resolve(shas.get(0) + ".bin")));
        assertFalse(Files.exists(folder.resolve(shas.get(1) + ".bin")));
        assertTrue(Files.exists(folder.resolve(shas.get(4) + ".bin")));
        assertFalse(Files.exists(folder.resolve("notes.txt")));
        assertTrue(Files.isDirectory(folder.resolve("sous-dossier")), "un sous-dossier n'est jamais touché");

        // Borne en octets : 2 500 octets ne gardent que les deux plus récents.
        SyncCache small = new SyncCache(folder, 2_500, 100);
        SyncCache.Cleaned again = small.clean();
        assertEquals(2, again.kept());
        assertTrue(Files.exists(folder.resolve(shas.get(4) + ".bin")));
        assertTrue(Files.exists(folder.resolve(shas.get(3) + ".bin")));
        // Une lecture rafraîchit l'usage : le contenu lu survit au nettoyage suivant.
        Files.setLastModifiedTime(folder.resolve(shas.get(4) + ".bin"), FileTime.fromMillis(1_000L));
        assertNotNull(small.read(shas.get(4), 1 << 20));
        SyncCache one = new SyncCache(folder, 1_500, 100);
        assertEquals(1, one.clean().kept());
        assertTrue(Files.exists(folder.resolve(shas.get(4) + ".bin")));
        assertEquals(0, new SyncCache(dir.resolve("absent"), 10, 10).clean().kept());
    }
}
