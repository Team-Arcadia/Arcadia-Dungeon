package com.arcadia.dungeon.client.fx;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Options client des effets (fichier {@code arcadia_dungeon-client.toml}). Les valeurs sont recopiées
 * dans des champs au chargement : rien n'est lu dans le fichier pendant le rendu.
 */
public final class FxConfig {

    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.DoubleValue SHAKE;
    private static final ModConfigSpec.BooleanValue REDUCED_FLASHES;
    private static final ModConfigSpec.BooleanValue POST_EFFECTS;
    private static final ModConfigSpec.DoubleValue DISTORTION;
    private static volatile float distortion = 1;
    private static final ModConfigSpec.DoubleValue GLOW;
    private static volatile float glow = 1;
    private static final ModConfigSpec.BooleanValue BOSS_INTRO;
    private static volatile boolean bossIntro = true;
    private static final ModConfigSpec.BooleanValue NPC_VOICES;
    private static volatile boolean npcVoices = true;
    private static final ModConfigSpec.DoubleValue SPELL_CINEMATICS;
    private static volatile float spellCinematics = 1;
    private static final ModConfigSpec.BooleanValue MCP_ENABLED;
    private static final ModConfigSpec.IntValue MCP_PORT;
    private static volatile boolean mcpEnabled = false;
    private static volatile int mcpPort = 24484;

    /** Facteur appliqué aux flashs quand ils sont réduits. */
    public static final float REDUCED_FLASH_FACTOR = 0.3f;

    private static volatile float shake = 1;
    private static volatile boolean reducedFlashes = false;
    private static volatile boolean postEffects = true;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("effects");
        SHAKE = builder.comment("Intensité du tremblement de caméra (0 = aucun, 1 = plein).")
                .defineInRange("shakeIntensity", 1.0, 0.0, 1.0);
        REDUCED_FLASHES = builder.comment("Flashs réduits : opacité x0,3 et durée plafonnée.")
                .define("reducedFlashes", false);
        POST_EFFECTS = builder.comment("Effets d'écran (vignette, coup de FOV, lueurs, déformation, images d'impact).")
                .define("postEffects", true);
        DISTORTION = builder.comment("Déformation d'écran des effets (ondes de choc, air qui tremble) : 0 = coupée,"
                        + " 1 = pleine. Coupée aussi sans effets d'écran ou avec un pack de shaders.")
                .defineInRange("screenDistortion", 1.0, 0.0, 1.0);
        GLOW = builder.comment("Force des lueurs des effets (halo autour de la lumière) : 0 = aucune, 1 = pleine.")
                .defineInRange("glowIntensity", 1.0, 0.0, 1.0);
        BOSS_INTRO = builder.comment("Courte caméra d'intro à l'apparition d'un boss (3 s, Échap la passe).")
                .define("bossIntro", true);
        SPELL_CINEMATICS = builder.comment("Mise en scène des sorts spectaculaires (assombrissement, bandes, flash,"
                        + " secousse, ralenti, FOV) : 0 = aucune, 1 = pleine. Accessibilité : baisser pour réduire"
                        + " flashs et secousses.")
                .defineInRange("spellCinematics", 1.0, 0.0, 1.0);
        builder.pop();
        builder.push("sound");
        NPC_VOICES = builder.comment("Voix de baragouin des personnages pendant les dialogues (catégorie Voix).")
                .define("npcVoices", true);
        builder.pop();
        builder.push("mcp");
        MCP_ENABLED = builder.comment("Serveur de pilotage MCP (docs/MCP.md) : un assistant local commande ce client."
                        + " Éteint par défaut ; écoute sur 127.0.0.1 seulement, jeton exigé.")
                .define("enabled", false);
        MCP_PORT = builder.comment("Port d'écoute du serveur MCP sur 127.0.0.1.")
                .defineInRange("port", 24484, 1024, 65535);
        builder.pop();
        SPEC = builder.build();
    }

    private FxConfig() {}

    static void onLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SPEC) {
            shake = (float) (double) SHAKE.get();
            reducedFlashes = REDUCED_FLASHES.get();
            postEffects = POST_EFFECTS.get();
            distortion = clamp01(DISTORTION.get());
            glow = clamp01(GLOW.get());
            bossIntro = BOSS_INTRO.get();
            npcVoices = NPC_VOICES.get();
            spellCinematics = (float) (double) SPELL_CINEMATICS.get();
            mcpEnabled = MCP_ENABLED.get();
            mcpPort = MCP_PORT.get();
        }
    }

    public static boolean bossIntro() {
        return bossIntro;
    }

    public static boolean npcVoices() {
        return npcVoices;
    }

    /** Intensité de la mise en scène des sorts (0 à 1), en plus du tremblement et des flashs réduits. */
    public static float spellCinematics() {
        return spellCinematics;
    }

    public static float shakeIntensity() {
        return shake;
    }

    public static boolean reducedFlashes() {
        return reducedFlashes;
    }

    public static boolean postEffects() {
        return postEffects;
    }

    /** Force de la déformation d'écran (0 : coupée). */
    public static float distortion() {
        return distortion;
    }

    /** Force des lueurs (0 : aucune). */
    public static float glow() {
        return glow;
    }

    private static float clamp01(double value) {
        return Double.isFinite(value) ? (float) Math.max(0, Math.min(1, value)) : 1;
    }

    public static void setDistortion(float value) {
        distortion = clamp01(value);
        if (SPEC.isLoaded()) {
            DISTORTION.set((double) distortion);
        }
    }

    public static void setGlow(float value) {
        glow = clamp01(value);
        if (SPEC.isLoaded()) {
            GLOW.set((double) glow);
        }
    }

    // ---------------------------------------------------------------- réglages depuis l'écran Options

    public static void setSpellCinematics(float value) {
        spellCinematics = Math.max(0, Math.min(1, value));
        if (SPEC.isLoaded()) {
            SPELL_CINEMATICS.set((double) spellCinematics);
        }
    }

    public static void setShakeIntensity(float value) {
        shake = Math.max(0, Math.min(1, value));
        if (SPEC.isLoaded()) {
            SHAKE.set((double) shake);
        }
    }

    public static void setReducedFlashes(boolean value) {
        reducedFlashes = value;
        if (SPEC.isLoaded()) {
            REDUCED_FLASHES.set(value);
        }
    }

    public static void setPostEffects(boolean value) {
        postEffects = value;
        if (SPEC.isLoaded()) {
            POST_EFFECTS.set(value);
        }
    }

    public static void setBossIntro(boolean value) {
        bossIntro = value;
        if (SPEC.isLoaded()) {
            BOSS_INTRO.set(value);
        }
    }

    public static void setNpcVoices(boolean value) {
        npcVoices = value;
        if (SPEC.isLoaded()) {
            NPC_VOICES.set(value);
        }
    }

    /** Serveur de pilotage MCP voulu allumé (éteint par défaut). */
    public static boolean mcpEnabled() {
        return mcpEnabled;
    }

    public static int mcpPort() {
        return mcpPort;
    }

    public static void setMcpEnabled(boolean value) {
        mcpEnabled = value;
        if (SPEC.isLoaded()) {
            MCP_ENABLED.set(value);
        }
    }

    /** Écrit le fichier ; appelé une fois à la fermeture de l'écran, pas à chaque mouvement du curseur. */
    public static void save() {
        if (SPEC.isLoaded()) {
            SPEC.save();
        }
    }
}
