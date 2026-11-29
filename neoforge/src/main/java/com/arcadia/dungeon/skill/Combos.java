package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.AttackStyle;
import com.arcadia.dungeon.core.clazz.BasicAttack;
import com.arcadia.dungeon.core.combat.ComboTracker;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.net.RateLimiter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Enchaînements des armes de corps à corps : les dégâts restent ceux de l'attaque vanilla ; le serveur compte les
 * coups pleins portés à un mob de la partie et ajoute le bonus du dernier coup de la série. Chaque coup est annoncé
 * aux joueurs proches (pose et étincelles), au plus une fois tous les {@value #BROADCAST_INTERVAL} ticks.
 */
public final class Combos {

    /** Force d'attaque vanilla minimale pour qu'un coup compte dans la série. */
    static final float FULL_STRENGTH = 0.9f;
    static final int BROADCAST_INTERVAL = 3;
    /** Bit de phase : dernier coup de la série. */
    public static final int FINISHER = 4;

    private final Map<UUID, ComboTracker> trackers = new HashMap<>();
    /** Bonus en attente pour le coup en cours : joueur → (cible, bonus). */
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final RateLimiter broadcasts = new RateLimiter(BROADCAST_INTERVAL);
    private SkillFxSink fx = SkillFxSink.NONE;

    void useFx(SkillFxSink sink) {
        this.fx = sink;
    }

    /** Effet de l'arme tenue : {@code arcadia_dungeon:combo_hammer} ou {@code combo_wrench}, sinon {@code null}. */
    static String effectOf(ItemStack stack) {
        if (stack.is(ModItems.GUARDIAN_HAMMER.get())) {
            return ArcadiaDungeon.MOD_ID + ":combo_hammer";
        }
        if (stack.is(ModItems.ENGINEER_WRENCH.get())) {
            return ArcadiaDungeon.MOD_ID + ":combo_wrench";
        }
        return null;
    }

    /**
     * Un joueur en partie attaque {@code target} au corps à corps (avant le calcul des dégâts vanilla). Rend le
     * rang du coup dans la série, ou -1 s'il ne compte pas.
     */
    int hit(SkillState state, Entity target, float strength) {
        BasicAttack attack = state.definition.basicAttack().orElse(null);
        if (attack == null || attack.style() != AttackStyle.MELEE_COMBO || !SkillEffects.isEnemy(state.run, target)) {
            return -1;
        }
        ServerPlayer player = state.player;
        String effect = effectOf(player.getMainHandItem());
        if (effect == null) {
            return -1;
        }
        long now = player.level().getGameTime();
        int hits = attack.hits();
        int step = trackers.computeIfAbsent(player.getUUID(), id -> new ComboTracker())
                .hit(now, hits, attack.ticks("window_seconds"), strength >= FULL_STRENGTH);
        double bonus = attack.param("finisher_bonus");
        if (ComboTracker.isFinisher(step, hits) && bonus > 0) {
            pending.put(player.getUUID(), new Pending(target.getUUID(), now, (float) bonus));
        } else {
            pending.remove(player.getUUID());
        }
        if (broadcasts.tryAcquire(player.getUUID(), now)) {
            fx.attackFx(state.run, player, effect, phase(step, hits), target.getX(),
                    target.getY() + target.getBbHeight() * 0.6, target.getZ(), ThreadLocalRandom.current().nextLong(),
                    true);
        }
        return step;
    }

    /** Phase du message d'un coup : rang (0 à 3), plus {@value #FINISHER} pour le dernier coup de la série. */
    static int phase(int step, int hits) {
        return Math.min(step, 3) | (ComboTracker.isFinisher(step, hits) ? FINISHER : 0);
    }

    /** Bonus à ajouter aux dégâts de ce coup (consommé), 0 sinon. */
    float takeBonus(UUID player, UUID target, long now) {
        Pending value = pending.remove(player);
        return value != null && value.target.equals(target) && value.tick == now ? value.bonus : 0;
    }

    void forget(UUID player) {
        trackers.remove(player);
        pending.remove(player);
        broadcasts.forget(player);
    }

    void clear() {
        trackers.clear();
        pending.clear();
        broadcasts.clear();
    }

    private record Pending(UUID target, long tick, float bonus) {}
}
