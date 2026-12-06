package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.net.ActionTry;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Essai en jeu d'une action du compositeur (lot FX3) : l'Atelier se ferme, le brouillon part au serveur
 * ({@link ActionTry}) qui le revérifie et le joue depuis le joueur (vraies cibles, vrais dégâts, liaisons ignorées),
 * puis l'Atelier revient sur le volet Actions une fois l'action finie. Thread client.
 */
final class AtelierActTry {

    private static boolean listening;
    private static long until = -1;
    private static AtelierDoc back;

    private AtelierActTry() {}

    /** Lance l'essai ; rend le refus local (hors partie, trop gros) ou une chaîne vide. */
    static String start(AtelierScreen s, FxAction action) {
        return start(s, action, "");
    }

    /** Comme {@link #start(AtelierScreen, FxAction)} avec le lanceur voulu (voir {@link ActionTry#caster()}). */
    static String start(AtelierScreen s, FxAction action, String caster) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getConnection() == null) {
            return Problem.of("fx_action_caster");
        }
        byte[] json = FxActionJson.write(action);
        if (json.length > ActionTry.MAX_BYTES) {
            return Problem.of("fx_size", ActionTry.MAX_BYTES / 1024);
        }
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        }
        until = mc.level.getGameTime() + action.span() + 30;
        back = s.doc;
        mc.setScreen(null);
        PacketDistributor.sendToServer(new ActionTry(json, caster));
        return "";
    }

    /** Vrai pendant un essai (l'Atelier reviendra seul). */
    static boolean trying() {
        return until >= 0;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (until < 0 || mc.level != null && mc.level.getGameTime() < until) {
            return;
        }
        until = -1;
        AtelierDoc doc = back;
        back = null;
        if (mc.level != null && mc.screen == null && doc != null) {
            AtelierScreen screen = new AtelierScreen(doc);
            screen.tab(AtelierFx.TAB);
            AtelierAct.on = true;
            mc.setScreen(screen);
        }
    }
}
