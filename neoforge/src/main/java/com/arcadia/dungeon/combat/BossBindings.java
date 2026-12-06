package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxBinding;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.model.ClipHost;
import com.arcadia.dungeon.model.FxStore;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Liaisons {@code boss:<type>@<moment>} résolues par le serveur : un état de clip ({@code state}) joué par le boss
 * pendant {@code state_ticks}, synchronisé (donc vu par tous), et une pause d'attaque facultative
 * ({@code freeze_ticks}). La table vient de {@link FxStore}, relue quand elle change (comme les actions). Les effets
 * en données de ces liaisons restent l'affaire du client. Thread serveur.
 */
public final class BossBindings {

    private static FxBindings table = FxBindings.EMPTY;
    private static int seen = -1;
    private static final List<Running> RUNNING = new ArrayList<>();

    private BossBindings() {}

    private static final class Running {
        final Mob boss;
        final String state;
        int stateLeft;
        int freezeLeft;
        final boolean froze;

        Running(Mob boss, String state, int stateLeft, int freezeLeft, boolean froze) {
            this.boss = boss;
            this.state = state;
            this.stateLeft = stateLeft;
            this.freezeLeft = freezeLeft;
            this.froze = froze;
        }
    }

    /** Table courante (relue si {@link FxStore} a changé). */
    static FxBindings table() {
        if (seen != FxStore.version()) {
            seen = FxStore.version();
            table = FxBindings.EMPTY;
            FxStore.Entry entry = FxStore.get(FxEffectLimits.BINDINGS);
            if (entry != null) {
                try {
                    table = FxBindings.parse(entry.json());
                } catch (DataException e) {
                    ArcadiaDungeon.LOGGER.warn("fx event=bindings_unreadable : {}", e.getMessage());
                }
            }
        }
        return table;
    }

    /**
     * Moment {@code event} ({@code spawn}, {@code phase<N>}, {@code death}) du boss : joue l'état de la première
     * liaison qui en porte un. Rend l'état joué, ou chaîne vide.
     */
    public static String fire(Mob boss, String event) {
        FxBindings t = table();
        if (boss == null || !t.uses(FxBindings.BOSS)) {
            return "";
        }
        String type = com.arcadia.dungeon.entity.enemy.EnemyKey.of(boss);
        for (FxBinding binding : t.forHook(FxBindings.bossHook(type, event))) {
            if (binding.hasState() && boss instanceof ClipHost host) {
                host.playState(binding.state());
                RUNNING.removeIf(r -> r.boss == boss);
                boolean freeze = binding.freezeTicks() > 0 && !boss.isNoAi();
                if (freeze) {
                    boss.setNoAi(true);
                }
                RUNNING.add(new Running(boss, binding.state(), binding.stateTicks(), binding.freezeTicks(), freeze));
                return binding.state();
            }
        }
        return "";
    }

    /** Chaque tick serveur : rend les états échus et relâche les boss figés. */
    static void tick() {
        if (RUNNING.isEmpty()) {
            return;
        }
        for (Iterator<Running> it = RUNNING.iterator(); it.hasNext(); ) {
            Running r = it.next();
            if (r.stateLeft > 0 && --r.stateLeft == 0 && !r.boss.isRemoved() && r.boss instanceof ClipHost host
                    && r.state.equals(host.clipState())) {
                host.playState("");
            }
            if (r.freezeLeft > 0 && --r.freezeLeft == 0 && r.froze && !r.boss.isRemoved()) {
                r.boss.setNoAi(false);
            }
            if (r.boss.isRemoved() || r.stateLeft <= 0 && r.freezeLeft <= 0) {
                it.remove();
            }
        }
    }

    /** Arrêt du serveur ou tests : tout oublier. */
    public static void clear() {
        RUNNING.clear();
        seen = -1;
        table = FxBindings.EMPTY;
    }
}
