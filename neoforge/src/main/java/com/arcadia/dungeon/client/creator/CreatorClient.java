package com.arcadia.dungeon.client.creator;

import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.creator.CreatorAction;
import com.arcadia.dungeon.creator.CreatorPlan;
import com.arcadia.dungeon.creator.CreatorSetup;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Côté client du Créateur : brouillon des réglages (gardé entre deux ouvertures), dernier plan reçu, envoi des actions.
 * Les changements de réglage demandent un plan au serveur au tick suivant (au plus un toutes les {@link #PREVIEW_TICKS}),
 * ce qui suffit pour qu'une nouvelle seed redessine le plan aussitôt.
 */
public final class CreatorClient {

    /**
     * Le serveur refuse sans réponse un aperçu venu moins de {@link com.arcadia.dungeon.creator.CreatorService#PREVIEW_INTERVAL}
     * ticks après le précédent : le client attend un tick de plus (horloges du client et du serveur décalées).
     */
    static final int PREVIEW_TICKS = com.arcadia.dungeon.creator.CreatorService.PREVIEW_INTERVAL + 1;

    /** Brouillon des réglages. */
    public static String kit = "";
    public static CreatorSpec.Mode mode = CreatorSpec.Mode.SEED;
    public static long seed = 42;
    public static String seedText = "42";
    public static int minPieces;
    public static int maxPieces;
    public static int bossDepth;
    public static String startPiece = "";
    public static String bossPiece = "";
    public static final List<CreatorSpec.Step> STEPS = new ArrayList<>();
    public static String template = "";
    public static String name = "";
    public static int door = -1;
    public static boolean nearby;

    private static CreatorPlan plan;
    private static boolean started;
    private static boolean pending;
    private static int cooldown;
    /** Compteur des plans reçus : l'écran refait sa géométrie quand il change. */
    private static int version;

    private CreatorClient() {}

    public static void register() {
        CreatorSetup.useClientSink(CreatorClient::onPlan);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    public static CreatorPlan plan() {
        return plan;
    }

    public static int version() {
        return version;
    }

    public static CreatorSpec spec() {
        return new CreatorSpec(kit, mode, seed, minPieces, maxPieces, bossDepth, startPiece, bossPiece, STEPS);
    }

    /** Ouvre l'écran (bouton de l'éditeur) et demande l'état. */
    public static void openScreen() {
        Minecraft.getInstance().setScreen(new CreatorScreen());
        send(CreatorAction.OPEN);
    }

    /** Un réglage a changé : plan redemandé au prochain tick libre. */
    public static void changed() {
        pending = true;
    }

    public static void send(int op) {
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        if (op == CreatorAction.OPEN || op == CreatorAction.PREVIEW) {
            pending = false;
            cooldown = PREVIEW_TICKS;
        }
        PacketDistributor.sendToServer(new CreatorAction(op, spec(), name, template, door, nearby));
    }

    static void setSeedText(String text) {
        seedText = text;
        seed = text.isBlank() ? 0 : com.arcadia.dungeon.core.generation.Seeds.parse(text);
        changed();
    }

    static void addStep(CreatorPlan.Choice choice) {
        CreatorPlan p = plan;
        if (p == null || p.door() < 0 || p.door() >= p.doors().size() || choice.piece() >= p.pieces().size()
                || STEPS.size() >= CreatorSpec.MAX_STEPS) {
            return;
        }
        CreatorPlan.Door d = p.doors().get(p.door());
        STEPS.add(new CreatorSpec.Step(d.piece(), d.exit(), p.pieces().get(choice.piece()).id(), choice.rotation(),
                choice.entry()));
        door = -1;
        changed();
    }

    static void undo() {
        if (!STEPS.isEmpty()) {
            STEPS.removeLast();
            door = -1;
            changed();
        }
    }

    static Component message(String text) {
        return text.startsWith("arcadia_dungeon.") ? Component.translatable(text) : Component.literal(text);
    }

    private static void onPlan(CreatorPlan received) {
        plan = received;
        version++;
        if (!started || received.loaded()) {
            adopt(received);
        }
        if (received.answer() == CreatorPlan.OPEN_SCREEN && !(Minecraft.getInstance().screen instanceof CreatorScreen)) {
            Minecraft.getInstance().setScreen(new CreatorScreen());
            if (started) {
                changed();
            }
        }
        started = true;
        if (received.answer() == CreatorPlan.TEST_STARTED && Minecraft.getInstance().screen instanceof CreatorScreen) {
            Minecraft.getInstance().setScreen(null);
        }
    }

    /** Reprend les réglages relus par le serveur (première ouverture, donjon chargé). */
    private static void adopt(CreatorPlan p) {
        CreatorSpec s = p.spec();
        kit = s.kit();
        mode = s.mode();
        seed = s.seed();
        seedText = Long.toString(s.seed());
        minPieces = s.minPieces();
        maxPieces = s.maxPieces();
        bossDepth = s.bossDepth();
        startPiece = s.startPiece();
        bossPiece = s.bossPiece();
        STEPS.clear();
        STEPS.addAll(s.steps());
        template = p.template();
        if (p.loaded()) {
            name = p.name();
        }
        door = -1;
    }

    private static void tick() {
        if (cooldown > 0) {
            cooldown--;
        }
        if (pending && cooldown == 0 && Minecraft.getInstance().screen instanceof CreatorScreen) {
            send(CreatorAction.PREVIEW);
        }
    }
}
