package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.model.FxStore;
import com.arcadia.dungeon.model.Problems;
import com.arcadia.dungeon.net.ActionTry;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.server.ModPermissions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

/**
 * Essai en jeu d'une action en brouillon envoyée par le compositeur de l'Atelier (lot FX3). Le client n'est pas cru :
 * débit (un essai par seconde, deux d'avance), permission {@code arcadia_dungeon.models.edit}, taille bornée au
 * décodage, relecture complète du format, effets connus du serveur ; les liaisons sont retirées (un essai ne lie
 * rien) et l'action part depuis le joueur par {@link ActionRunner}, avec les mêmes cibles, budgets et dégâts qu'une
 * action publiée. Le joueur reçoit le refus ou la confirmation dans le chat. Thread serveur.
 */
public final class ActionTrials {

    /** Nom de l'action jouée en essai (journal du lanceur, jamais publié). */
    public static final String NAME = "essai";
    private static final PacketGuard GUARD = new PacketGuard("action_try", 20, 2);

    private ActionTrials() {}

    public static void onTry(ServerPlayer player, ActionTry message) {
        if (GUARD.check(player, ModPermissions.player(ModPermissions.MODELS_EDIT)) != PacketGuard.Verdict.PASS) {
            return;
        }
        String problem = play(player, message.json());
        if (problem.isEmpty()) {
            player.sendSystemMessage(Component.translatable("arcadia_dungeon.fx.action.tried"));
        } else {
            GUARD.denied(player, player.server.getTickCount());
            player.sendSystemMessage(Problems.component(problem));
        }
    }

    /** Relit et joue l'essai ; rend le refus ou une chaîne vide (aussi pour les GameTests). */
    public static String play(ServerPlayer player, byte[] json) {
        FxAction parsed;
        try {
            parsed = FxActionJson.parse(json);
        } catch (DataException e) {
            return e.getMessage() == null ? Problem.of("fx_invalid") : e.getMessage();
        }
        for (String fx : FxActionJson.effects(parsed)) {
            if (!FxStore.known(fx)) {
                return Problem.of("fx_action_unknown_fx", fx);
            }
        }
        FxAction action = new FxAction(parsed.label(), parsed.length(), parsed.anims(), parsed.effects(),
                parsed.sounds(), parsed.announces(), parsed.hits(), List.of());
        String problem = ActionRunner.start(player, ArcadiaDungeon.runs().runOf(player.getUUID()).orElse(null), NAME,
                action, "", false);
        if (problem.isEmpty()) {
            ArcadiaDungeon.LOGGER.info("fx event=action_try player={} length={} hits={}",
                    player.getGameProfile().getName(), action.length(), action.hits().size());
        }
        return problem;
    }

    /** Déconnexion : le débit du joueur est oublié. */
    public static void forget(UUID player) {
        GUARD.forget(player);
    }
}
