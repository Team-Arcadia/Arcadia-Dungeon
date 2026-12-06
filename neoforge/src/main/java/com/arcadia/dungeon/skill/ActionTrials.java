package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.model.FxStore;
import com.arcadia.dungeon.model.Problems;
import com.arcadia.dungeon.net.ActionTry;
import com.arcadia.dungeon.net.CommandResult;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.server.ModPermissions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * Essai en jeu d'une action en brouillon envoyée par le compositeur de l'Atelier (lot FX3). Le client n'est pas cru :
 * débit (un essai par seconde, deux d'avance), permission {@code arcadia_dungeon.models.edit}, taille bornée au
 * décodage, relecture complète du format, effets connus du serveur ; les liaisons sont retirées (un essai ne lie
 * rien) et l'action part par {@link ActionRunner}, avec les mêmes cibles, budgets et dégâts qu'une action publiée,
 * depuis le mannequin de l'Atelier que le joueur regarde (tourné vers lui, il joue l'animation de l'action), sinon
 * depuis le joueur. Le joueur reçoit le refus ou la confirmation dans le chat. Thread serveur.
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
        LivingEntity caster = caster(player, message.caster());
        String problem = caster == null ? Problem.of("fx_action_caster") : play(player, message.json(), caster);
        if (problem.isEmpty()) {
            player.sendSystemMessage(Component.translatable("arcadia_dungeon.fx.action.tried"));
            // Réponse structurée : qui a lancé (« player » ou « dummy »), lue par l'outil MCP de l'Atelier.
            PacketDistributor.sendToPlayer(player, new CommandResult(true, "arcadia_dungeon.fx.action.tried",
                    List.of(caster == player ? "player" : "dummy")));
        } else {
            GUARD.denied(player, player.server.getTickCount());
            player.sendSystemMessage(Problems.component(problem));
        }
    }

    /** Relit et joue l'essai depuis le joueur ; rend le refus ou une chaîne vide (aussi pour les GameTests). */
    public static String play(ServerPlayer player, byte[] json) {
        return play(player, json, player);
    }

    /**
     * Lanceur d'un essai (lot FX4) : le mannequin de l'Atelier vivant que le joueur regarde à 24 blocs au plus,
     * tourné vers lui ; sinon le joueur. Jamais un vrai ennemi ni un autre joueur.
     */
    public static net.minecraft.world.entity.LivingEntity caster(ServerPlayer player) {
        if (com.arcadia.dungeon.model.ClipHosts.looked(player, ActionTry.REACH)
                instanceof net.minecraft.world.entity.LivingEntity living && living.isAlive()
                && ActionAnims.dummy(living)) {
            return face(living, player);
        }
        return player;
    }

    /**
     * Lanceur désigné par le client ({@link ActionTry#caster()}) : vide ou {@code looked} comme {@link #caster(
     * ServerPlayer)} ; {@code nearest_dummy} le mannequin vivant le plus proche ; sinon l'UUID d'une entité, qui doit
     * être un mannequin vivant de la même dimension, à 24 blocs au plus. Rend {@code null} pour tout refus (jamais un
     * vrai ennemi, jamais un autre joueur, jamais un mannequin trop loin).
     */
    public static LivingEntity caster(ServerPlayer player, String spec) {
        if (spec == null || spec.isEmpty() || spec.equals(ActionTry.LOOKED)) {
            return caster(player);
        }
        if (spec.equals(ActionTry.NEAREST_DUMMY)) {
            LivingEntity best = null;
            for (LivingEntity living : player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(ActionTry.REACH),
                    found -> found != player && found.isAlive() && ActionAnims.dummy(found))) {
                if (living.distanceToSqr(player) <= ActionTry.REACH * ActionTry.REACH
                        && (best == null || living.distanceToSqr(player) < best.distanceToSqr(player))) {
                    best = living;
                }
            }
            return best == null ? null : face(best, player);
        }
        UUID id;
        try {
            id = UUID.fromString(spec);
        } catch (IllegalArgumentException e) {
            return null;
        }
        // getEntity ne cherche que dans la dimension du joueur : « même dimension » vient avec.
        if (player.serverLevel().getEntity(id) instanceof LivingEntity living && living != player && living.isAlive()
                && ActionAnims.dummy(living) && living.distanceToSqr(player) <= ActionTry.REACH * ActionTry.REACH) {
            return face(living, player);
        }
        return null;
    }

    private static LivingEntity face(LivingEntity living, ServerPlayer player) {
        float yaw = (float) (Math.atan2(player.getZ() - living.getZ(), player.getX() - living.getX())
                * 180 / Math.PI) - 90F;
        living.setYRot(yaw);
        living.yRotO = yaw;
        living.setYBodyRot(yaw);
        living.setYHeadRot(yaw);
        return living;
    }

    /** Relit et joue l'essai depuis {@code caster} (le joueur ou un mannequin de l'Atelier). */
    public static String play(ServerPlayer player, byte[] json, net.minecraft.world.entity.LivingEntity caster) {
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
        String problem = ActionRunner.start(caster, caster == player
                ? ArcadiaDungeon.runs().runOf(player.getUUID()).orElse(null) : null, NAME, action, "", false);
        if (problem.isEmpty()) {
            ArcadiaDungeon.LOGGER.info("fx event=action_try player={} caster={} length={} hits={}",
                    player.getGameProfile().getName(), caster == player ? "player" : caster.getType(),
                    action.length(), action.hits().size());
        }
        return problem;
    }

    /** Déconnexion : le débit du joueur est oublié. */
    public static void forget(UUID player) {
        GUARD.forget(player);
    }
}
