package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Lance l'auto-test client de l'éditeur de donjon. Deux fois réservé au développement : ce source set n'entre jamais dans
 * le jar, et le pilote ne s'installe qu'avec {@code -Darcadia_dungeon.selftest=...} hors production (la run selfTest le
 * donne). Il faut ArcadiaBuild.
 */
@EventBusSubscriber(modid = ArcadiaDungeon.MOD_ID, value = Dist.CLIENT)
public final class SelfTestBoot {

    private SelfTestBoot() {}

    static boolean enabled() {
        String p = System.getProperty("arcadia_dungeon.selftest");
        return !FMLEnvironment.production && p != null && !p.isBlank() && !p.equals("false");
    }

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        if (!enabled()) {
            return;
        }
        if (!ModList.get().isLoaded("arcadiabuild")) {
            ArcadiaDungeon.LOGGER.error("[selftest] ArcadiaBuild absent : rien à tester");
            SelfTest.failWithoutRun("ArcadiaBuild absent");
            return;
        }
        // tutoriel d'ArcadiaBuild marqué fini : sa bulle « Bienvenue » masquerait les captures du manuel
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("config", "arcadiabuild-tutorial.json"), "{\"done\":true}");
        } catch (java.io.IOException e) {
            ArcadiaDungeon.LOGGER.warn("[selftest] tutoriel d'ArcadiaBuild non marqué fini", e);
        }
        ArcadiaDungeon.LOGGER.info("[selftest] actif ({})", System.getProperty("arcadia_dungeon.selftest"));
        SelfTest.install(System.getProperty("arcadia_dungeon.selftest"));
    }
}
