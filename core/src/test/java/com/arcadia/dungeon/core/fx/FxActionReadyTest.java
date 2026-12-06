package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lot FX4 : attaques prêtes, effets et annonces livrés pour elles, annonce tirée d'un coup. Avec la propriété
 * {@code arcadia.writeFx=true}, réécrit les JSON livrés depuis le code ({@code ./gradlew :core:test
 * -Darcadia.writeFx=true}, voir {@code core/build.gradle}).
 */
class FxActionReadyTest {

    private static List<String> shippedHere() {
        List<String> out = new ArrayList<>(FxAnnounces.SHIPPED);
        out.addAll(FxReadyEffects.NAMES);
        return out;
    }

    private static FxEffect build(String id) {
        FxEffect e = FxAnnounces.SHIPPED.contains(id) ? FxAnnounces.of(id) : FxReadyEffects.of(id);
        assertNotNull(e, id);
        return e;
    }

    @Test
    void shippedFilesAreTheOnesBuiltHere() throws IOException {
        Path dir = Path.of(System.getProperty("arcadia.testFx"));
        boolean write = Boolean.getBoolean("arcadia.writeFx");
        for (String id : shippedHere()) {
            FxEffect e = build(id);
            assertEquals("", FxEffectLimits.budget(e), id);
            assertTrue(FxEffectLimits.BUILTIN.contains(id), id);
            Path file = dir.resolve(id + ".json");
            if (write) {
                Files.write(file, FxEffectWriter.bytes(e));
            }
            assertTrue(Files.exists(file), "fichier livré absent : " + file);
            assertEquals(FxEffectJson.parse(FxEffectWriter.bytes(e)), FxEffectJson.parse(Files.readAllBytes(file)),
                    id + " : relancer avec -Darcadia.writeFx=true");
        }
    }

    @Test
    void readyAttacksAreValidAndAnnounceTheirHits() {
        for (String name : FxActionReady.NAMES) {
            FxAction a = FxActionReady.of(name, name);
            assertNotNull(a, name);
            String problem = FxActionJson.check(FxActionJson.write(a));
            assertTrue(problem.isEmpty(), name + " : " + problem);
            assertTrue(FxActionEdit.TEMPLATES.contains(name), name);
            assertEquals(a, FxActionEdit.template(name, name));
            assertTrue(!a.anims().isEmpty() && !a.sounds().isEmpty() && !a.effects().isEmpty(), name);
            for (String fx : FxActionJson.effects(a)) {
                assertTrue(FxEffectLimits.BUILTIN.contains(fx), name + " : " + fx);
            }
            for (int i = 0; i < a.hits().size(); i++) {
                assertTrue(a.hits().get(i).amount() > 0, name);
            }
            // Le premier coup (et chaque coup de la pluie) a son annonce d'accord avec lui.
            assertEquals(FxActionAnnounce.SYNCED, FxActionAnnounce.state(a, 0), name);
        }
        FxAction rain = FxActionReady.of("bolt_rain", "");
        for (int i = 0; i < rain.hits().size(); i++) {
            assertEquals(FxActionAnnounce.SYNCED, FxActionAnnounce.state(rain, i));
        }
    }

    @Test
    void announceIsCreatedFromTheHitAndFollowsIt() {
        FxAction a = FxActionEdit.add(FxActionEdit.template("empty", ""), FxActionEdit.HITS, 12);
        assertEquals(FxActionAnnounce.NONE, FxActionAnnounce.state(a, 0));
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "form", "cone");
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "angle", "90");
        a = FxActionAnnounce.sync(a, 0);
        FxAction.Cue c = a.announces().get(0);
        assertEquals("zone_cone_90", c.fx());
        assertEquals(FxAction.AT_CASTER, c.at());
        assertEquals(0, c.hit());
        assertEquals(Math.max(0, a.hits().get(0).t() - FxActionAnnounce.LEAD), c.t());
        assertEquals(FxActionAnnounce.SYNCED, FxActionAnnounce.state(a, 0));
        assertTrue(FxActionAnnounce.exact(a.hits().get(0)));
        // Le coup change de forme : l'annonce suit (cercle au centre du coup).
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "form", "circle");
        assertEquals("zone_circle", a.announces().get(0).fx());
        assertEquals(FxAction.AT_HIT, a.announces().get(0).at());
        // Ligne fine : la ligne fine livrée.
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "form", "line");
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "width", "1");
        assertEquals("zone_line_thin", a.announces().get(0).fx());
        // Annonce changée à la main : plus suivie, à remettre d'accord.
        a = FxActionEdit.set(a, FxActionEdit.ANNOUNCES, 0, "fx", "magic_circle");
        assertEquals(FxActionAnnounce.STALE, FxActionAnnounce.state(a, 0));
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "form", "cone");
        assertEquals("magic_circle", a.announces().get(0).fx());
        a = FxActionAnnounce.sync(a, 0);
        assertEquals(1, a.announces().size());
        assertEquals(FxActionAnnounce.SYNCED, FxActionAnnounce.state(a, 0));
        assertTrue(FxActionJson.check(FxActionJson.write(a)).isEmpty());
        // Cône de 75° : le plus proche (60 ou 90), annoncé comme approché.
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "angle", "75");
        assertTrue(!FxActionAnnounce.exact(a.hits().get(0)));
        assertThrows(IllegalArgumentException.class, () -> FxActionAnnounce.sync(FxActionEdit.template("empty", ""),
                0));
    }

    @Test
    void syncAllStopsWhenTheTrackIsFull() {
        FxAction a = FxActionEdit.template("empty", "");
        for (int i = 0; i < FxAction.MAX_CUES; i++) {
            a = FxActionEdit.add(a, FxActionEdit.ANNOUNCES, 0);
        }
        a = FxActionEdit.add(a, FxActionEdit.HITS, 10);
        FxAction full = a;
        assertThrows(IllegalArgumentException.class, () -> FxActionAnnounce.sync(full, 0));
        assertEquals(FxAction.MAX_CUES, FxActionAnnounce.syncAll(full).announces().size());
    }
}
