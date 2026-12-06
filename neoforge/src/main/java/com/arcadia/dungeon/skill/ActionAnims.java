package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.model.ClipHost;
import com.arcadia.dungeon.model.ModelSetup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

/**
 * Piste d'animation d'une action composée, jouée par le serveur (lot FX4). Un ennemi ou un boss joue un geste codé
 * pour {@code attackN} (ou {@code attack_N} : {@code attack3} sur un ennemi à deux gestes devient son dernier geste),
 * sinon l'état nommé est forcé ({@link ClipHost#playState}, son clip en données joue chez les clients, une fois depuis
 * le changement) ; tout autre porteur du mod (mannequin de l'Atelier, personnage) reçoit l'état nommé ; un joueur
 * balance le bras (seule animation d'un joueur). À la fin de l'action, l'état d'avant revient. Thread serveur.
 */
final class ActionAnims {

    private ActionAnims() {}

    /** Ce que l'action a posé sur son lanceur, pour le rendre à la fin. */
    static final class Applied {
        /** État forcé avant l'action ; {@code null} : rien de forcé par l'action. */
        String before;
        /** Dernier état forcé par l'action. */
        String forced;
        /** Geste codé posé par l'action (0 : aucun). */
        int move;
    }

    /** Numéro de geste d'un état {@code attackN} ou {@code attack_N} (1 à 16), 0 sinon. */
    static int attack(String state) {
        String s = state.startsWith("attack_") ? "attack" + state.substring(7) : state;
        if (!s.startsWith("attack") || s.length() < 7 || s.length() > 8) {
            return 0;
        }
        for (int i = 6; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return 0;
            }
        }
        int n = Integer.parseInt(s.substring(6));
        return n >= 1 && n <= 16 ? n : 0;
    }

    /** Joue l'entrée {@code anim} sur le lanceur. */
    static void play(LivingEntity caster, FxAction.Anim anim, Applied applied) {
        String state = anim.state();
        if (caster instanceof ServerPlayer player) {
            player.swing(InteractionHand.MAIN_HAND, true);
            return;
        }
        int move = attack(state);
        if (caster instanceof EnemyEntity enemy && move > 0 && enemy.moveCount() > 0) {
            int slot = Math.min(move, enemy.moveCount());
            if (enemy.actionMove(slot)) {
                applied.move = slot;
                if (!enemy.clipState().isEmpty() && applied.forced != null) {
                    // Un état forcé plus tôt par l'action laisserait le geste invisible : rendu tout de suite.
                    enemy.playState(applied.before);
                    applied.forced = null;
                }
                return;
            }
        }
        if (caster instanceof ClipHost host && AnimJson.validState(state)) {
            if (applied.before == null) {
                applied.before = host.clipState();
            }
            host.playState(state);
            applied.forced = state;
        }
    }

    /** Fin de l'action : l'état forcé d'avant revient et le geste codé posé s'arrête. */
    static void restore(LivingEntity caster, Applied applied) {
        if (caster instanceof EnemyEntity enemy && applied.move > 0 && enemy.move() == applied.move) {
            enemy.actionMove(0);
        }
        if (caster instanceof ClipHost host && applied.forced != null && applied.forced.equals(host.clipState())) {
            host.playState(applied.before == null ? "" : applied.before);
        }
    }

    /** Vrai si l'entité est un mannequin de l'Atelier (lanceur permis pour un essai). */
    static boolean dummy(LivingEntity entity) {
        return entity instanceof EnemyEntity enemy && enemy.isDummy()
                || ModelSetup.dummies().isDummy(entity.getUUID());
    }
}
