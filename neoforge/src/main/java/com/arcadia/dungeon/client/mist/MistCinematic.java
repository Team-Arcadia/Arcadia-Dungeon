package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.item.ScepterStyle;
import com.arcadia.dungeon.mist.MistTravel;
import com.arcadia.dungeon.mist.OrbTint;
import com.arcadia.dungeon.net.MistScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Déroulé client du voyage dans la brume. Le serveur annonce chaque étape ({@link MistScene}) et téléporte seul ;
 * ici on ne fait que la mise en scène : brume qui monte et couvre l'écran ({@link Mode#COVER}, la téléportation a
 * lieu pendant que l'écran est couvert), vol de caméra au-dessus de la mer de nuages jusqu'à la boule
 * ({@link Mode#FLIGHT}), puis brume du départ ({@link Mode#LEAVE}) et redescente ({@link Mode#REVEAL}).
 * Pendant tout le voyage : interface masquée, bandes noires, déplacements et clics gelés, regard figé.
 * Option {@code spellCinematics} à zéro : pas de vol, simple fondu.
 */
public final class MistCinematic {

    public enum Mode { NONE, COVER, FLIGHT, LEAVE, REVEAL }

    /** Durée du vol ; la boule s'allume à {@link #IGNITE}, fondu au noir de {@link #DARK_IN} à {@link #CUT}. */
    public static final int FLIGHT_TICKS = 310;
    public static final int IGNITE = 228;
    public static final int DARK_IN = 268;
    public static final int CUT = 288;
    public static final int SHORT_FLIGHT = 40;
    public static final int REVEAL_TICKS = 56;
    /** Plus de nouvelles du serveur après ce délai (ticks) : la scène s'arrête d'elle-même. */
    private static final int STALL = 200;

    private static Mode mode = Mode.NONE;
    private static int age;
    private static int previousAge;
    private static boolean shortCut;
    private static OrbTint tint = OrbTint.BLUE;
    /** Allure du sceptre du voyage en cours (la clé passe par une porte de lumière). */
    private static ScepterStyle style = ScepterStyle.CLASSIC;
    /** Passage par une porte de lumière : départ après une clé tournée, retour de tout voyage fait à la clé. */
    private static boolean doorPath;
    private static float savedYaw;
    private static float savedPitch;
    private static float frozenAge = -1;
    private static final int SECTION_WAIT = 60;
    private static int sectionWait;

    private MistCinematic() {}

    // ---------------------------------------------------------------- réception

    static void receive(MistScene scene) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        tint = OrbTint.byIndex(scene.tint());
        shortCut = FxConfig.spellCinematics() < 0.05f;
        switch (scene.kind()) {
            case MistScene.DEPART -> begin(Mode.COVER, player);
            case MistScene.ARRIVE -> begin(Mode.FLIGHT, player);
            case MistScene.LEAVE -> begin(Mode.LEAVE, player);
            case MistScene.BACK -> begin(Mode.REVEAL, player);
            case MistScene.ABORT -> stop();
            default -> {
                // TINT : la boule change de teinte, rien d'autre.
            }
        }
        MistSounds.onScene(scene.kind(), tint);
    }

    private static void begin(Mode next, LocalPlayer player) {
        mode = next;
        age = 0;
        sectionWait = 0;
        previousAge = 0;
        savedYaw = player.getYRot();
        savedPitch = player.getXRot();
        if (player.getMainHandItem().is(com.arcadia.dungeon.item.ModItems.MIST_SCEPTER.get())) {
            style = ScepterStyle.of(player.getMainHandItem());
        }
        doorPath = switch (next) {
            case COVER, LEAVE -> style == ScepterStyle.KEY && keyTurned();
            case REVEAL -> style == ScepterStyle.KEY;
            default -> false;
        };
        if (next == Mode.REVEAL) {
            // Le joueur retrouve son regard d'origine : celui que le serveur vient de rendre.
            savedPitch = player.getXRot();
        }
    }

    public static void stop() {
        mode = Mode.NONE;
        age = 0;
        previousAge = 0;
        frozenAge = -1;
    }

    static void tick() {
        if (mode == Mode.NONE) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            stop();
            return;
        }
        previousAge = age;
        if (frozenAge < 0 && !waitingForSections(minecraft)) {
            age++;
        }
        player.setYRot(savedYaw);
        player.setXRot(savedPitch);
        player.yRotO = savedYaw;
        player.xRotO = savedPitch;
        int end = switch (mode) {
            case COVER, LEAVE -> MistTravel.COVER_TICKS + STALL;
            case FLIGHT -> shortCut ? SHORT_FLIGHT : FLIGHT_TICKS;
            case REVEAL -> REVEAL_TICKS;
            default -> 0;
        };
        if (age >= end) {
            stop();
        }
    }

    /**
     * Début du vol : la brume reste pleine tant que les sections de la salle ne sont pas compilées (au plus
     * {@link #SECTION_WAIT} ticks), pour que la caméra ne parte pas sur un monde en cours de chargement.
     */
    private static boolean waitingForSections(Minecraft minecraft) {
        if (mode != Mode.FLIGHT || age > 0 || shortCut || ++sectionWait > SECTION_WAIT) {
            return false;
        }
        return !minecraft.levelRenderer.hasRenderedAllSections();
    }

    // ---------------------------------------------------------------- lecture

    public static boolean active() {
        return mode != Mode.NONE;
    }

    public static Mode mode() {
        return mode;
    }

    public static OrbTint tint() {
        return tint;
    }

    public static ScepterStyle style() {
        return style;
    }

    /** La clé : départ et retour par une porte de lumière (sauf simple fondu). */
    static boolean door() {
        return doorPath && !shortCut;
    }

    /** Le joueur local vient de relâcher une clé chargée (la porte s'ouvre devant lui). */
    private static boolean keyTurned() {
        int slot = MistGesture.localSlot();
        return slot >= 0 && MistGesture.style(slot) == ScepterStyle.KEY
                && (MistGesture.phase(slot) == MistGesture.RELEASE || MistGesture.charge(slot, 0) >= 1);
    }

    static void setTint(OrbTint value) {
        tint = value;
    }

    public static boolean shortCut() {
        return shortCut;
    }

    /** Âge interpolé de l'étape en cours (ticks). */
    public static float age(float partial) {
        if (frozenAge >= 0) {
            return frozenAge;
        }
        return Mth.lerp(partial, previousAge, age);
    }

    /** Auto-test : fige le vol à l'âge donné (négatif : reprend). */
    public static void freezeAt(float value) {
        frozenAge = value;
        if (value >= 0) {
            age = (int) value;
            previousAge = age;
        }
    }

    /** Couverture de brume de 0 (rien) à 1 (écran couvert). */
    public static float cover(float partial) {
        float t = age(partial);
        return switch (mode) {
            // La brume laisse voir le sceptre planté quelques ticks avant de monter (couvert avant la téléportation).
            // La clé : la brume vient quand la caméra passe la porte.
            case COVER, LEAVE -> door() ? smooth((t - 21) / 13f) : smooth((t - 6) / (MistTravel.COVER_TICKS - 12f));
            case FLIGHT -> shortCut ? 1 - smooth(t / SHORT_FLIGHT) : 1 - smooth(t / 24f);
            case REVEAL -> door() ? 1 - smooth(t / 10f) : 1 - smooth(t / 34f);
            default -> 0;
        };
    }

    /** Fondu au noir de fin du vol (passage au siège). */
    public static float dark(float partial) {
        if (mode != Mode.FLIGHT || shortCut) {
            return 0;
        }
        float t = age(partial);
        if (t < DARK_IN) {
            return 0;
        }
        return t < CUT ? smooth((t - DARK_IN) / (CUT - DARK_IN)) : 1 - smooth((t - CUT) / (FLIGHT_TICKS - CUT));
    }

    /** Bandes de cinéma, 0 à 1. */
    public static float letterbox(float partial) {
        float t = age(partial);
        return switch (mode) {
            case COVER, LEAVE -> smooth(t / 14f);
            case FLIGHT -> shortCut ? 1 - smooth(t / SHORT_FLIGHT) : (t < CUT ? 1 : 1 - smooth((t - CUT) / 20f));
            case REVEAL -> 1 - smooth((t - 30) / 24f);
            default -> 0;
        };
    }

    /** Allumage de la boule (0 à 1) : éteinte pendant l'approche, puis pleine. */
    public static float ignite(float partial) {
        if (mode != Mode.FLIGHT || shortCut) {
            return 1;
        }
        float t = age(partial);
        return 0.12f + 0.88f * smooth((t - IGNITE) / 16f);
    }

    /** Caméra pilotée en ce moment (le vol jusqu'à la coupe, la montée de brume, la redescente). */
    static boolean drivesCamera() {
        return switch (mode) {
            case COVER, LEAVE, REVEAL -> true;
            case FLIGHT -> !shortCut && age < CUT;
            default -> false;
        };
    }

    static float savedYaw() {
        return savedYaw;
    }

    static float savedPitch() {
        return savedPitch;
    }

    static float smooth(float t) {
        float x = Mth.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
