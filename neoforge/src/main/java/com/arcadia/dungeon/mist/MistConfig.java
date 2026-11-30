package com.arcadia.dungeon.mist;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Réglages serveur du sceptre de brume, dans {@code arcadia_dungeon-server.toml} (section {@code mist}) : rayon dans
 * lequel les joueurs proches sont emmenés avec celui qui lance le sort (0 : seul).
 */
public final class MistConfig {

    public static final int MAX_RADIUS = 64;
    private static ModConfigSpec.IntValue companionRadius;
    private static volatile int radius;

    private MistConfig() {}

    /** Appelé pendant la construction de la spécification serveur commune. */
    public static void define(ModConfigSpec.Builder builder) {
        builder.push("mist");
        companionRadius = builder.comment("Rayon (blocs) des joueurs emmenés avec celui qui lève le sceptre ; 0 : seul.")
                .defineInRange("companionRadius", 0, 0, MAX_RADIUS);
        builder.pop();
    }

    public static void load() {
        radius = companionRadius == null ? 0 : companionRadius.get();
    }

    public static int companionRadius() {
        return radius;
    }

    /** Pour les tests. */
    public static void setCompanionRadius(int value) {
        radius = Math.max(0, Math.min(MAX_RADIUS, value));
    }
}
