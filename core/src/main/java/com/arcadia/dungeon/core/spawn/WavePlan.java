package com.arcadia.dungeon.core.spawn;

import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.core.kit.marker.ParamSpec;

import java.util.List;
import java.util.Locale;

/**
 * Règles d'un marqueur {@code wave_trigger} (docs/EDITEUR.md, « Apparition des ennemis ») : quoi faire apparaître,
 * selon quel rythme (immédiat, par vagues, continu) et à quelle échelle. Pur calcul, sans Minecraft : le mécanisme du
 * mod lit ces décisions à chaque examen, sans allocation.
 *
 * <p>Sans aucun paramètre nouveau, le plan est {@linkplain #legacy() l'ancien} : une seule vague de {@code count}
 * mobs {@code group}, tout de suite, au déclenchement.
 */
public final class WavePlan {

    /** Rythme d'apparition. */
    public enum Mode {
        /** Tout d'un coup au déclenchement (comportement d'origine). */
        IMMEDIATE,
        /** {@code waves} vagues ; la suivante quand {@code next_at_percent} % de la précédente est mort ou au délai. */
        WAVES,
        /** Un mob tous les {@code interval_seconds}, plafonné, jusqu'à la durée ou au total. */
        CONTINUOUS;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static String[] ids() {
            return new String[] {"immediate", "waves", "continuous"};
        }

        static Mode parse(String id) {
            for (Mode mode : values()) {
                if (mode.id().equals(id)) {
                    return mode;
                }
            }
            return IMMEDIATE;
        }
    }

    /** Déclencheur, repris des pièges ({@code core.trap.TrapTrigger}) : tous acceptent aussi un lien. */
    public enum Start {
        /** Par un lien : zone, piège, autre vague (comportement d'origine). */
        LINKED,
        /** Un joueur entre dans la salle. */
        ROOM,
        /** Un levier lié bascule. */
        LEVER,
        /** Les ennemis de la salle sont tous morts (ou ceux des vagues qui la visent). */
        CLEARED;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static String[] ids() {
            return new String[] {"linked", "room", "lever", "cleared"};
        }

        static Start parse(String id) {
            for (Start start : values()) {
                if (start.id().equals(id)) {
                    return start;
                }
            }
            return LINKED;
        }
    }

    /** Mobs d'une vague au plus, mise à l'échelle comprise. */
    public static final int MAX_PER_WAVE = 40;
    /** Plafond absolu des mobs vivants d'un marqueur. */
    public static final int MAX_ALIVE = 60;

    private final Mode mode;
    private final Start start;
    /** Entrées ; un {@code entity} nul : le type tiré pour la salle. */
    private final List<ParamSpec.SpawnEntry> entries;
    private final boolean explicitEntries;
    private final int waves;
    private final int waveDelay;
    private final int nextAtPercent;
    private final int interval;
    private final int maxAlive;
    private final int duration;
    private final int total;
    private final double radius;
    private final double perPlayer;
    private final boolean depthScaling;

    private WavePlan(MarkerParams p) {
        this.mode = Mode.parse(p.text("mode"));
        this.start = Start.parse(p.text("trigger"));
        List<ParamSpec.SpawnEntry> list = p.spawns("entries");
        this.explicitEntries = !list.isEmpty();
        this.entries = explicitEntries ? list
                : List.of(new ParamSpec.SpawnEntry(p.text("group"), p.integer("count"), 1));
        this.waves = p.integer("waves");
        this.waveDelay = p.ticks("wave_delay_seconds");
        this.nextAtPercent = p.integer("next_at_percent");
        this.interval = Math.max(1, p.ticks("interval_seconds"));
        this.maxAlive = p.integer("max_alive");
        this.duration = p.ticks("duration_seconds");
        this.total = p.integer("total");
        this.radius = p.number("radius");
        this.perPlayer = p.number("per_player");
        this.depthScaling = p.bool("depth_scaling");
    }

    /** Plan d'un marqueur {@code wave_trigger} lu (défauts compris). */
    public static WavePlan of(MarkerParams params) {
        return new WavePlan(params);
    }

    public Mode mode() {
        return mode;
    }

    public Start start() {
        return start;
    }

    public List<ParamSpec.SpawnEntry> entries() {
        return entries;
    }

    public int waves() {
        return mode == Mode.WAVES ? waves : 1;
    }

    public double radius() {
        return radius;
    }

    public boolean depthScaling() {
        return depthScaling;
    }

    /** Durée d'un essai depuis l'éditeur au-delà de laquelle le mode continu s'arrête (ticks). */
    public int duration() {
        return duration;
    }

    /**
     * Vrai si le plan est l'ancien (une vague de {@code group} x {@code count}, aucune échelle) : le mécanisme passe
     * alors par l'ancien chemin, à l'identique.
     */
    public boolean legacy() {
        return !explicitEntries && mode == Mode.IMMEDIATE && start == Start.LINKED && radius == 0 && perPlayer == 0
                && !depthScaling;
    }

    // ---------------------------------------------------------------- échelle

    /** Nombre d'une entrée pour {@code players} joueurs : {@code count x (1 + per_player x (joueurs - 1))}, 1 au moins. */
    public int scaled(int count, int players) {
        double factor = 1 + perPlayer * Math.max(0, players - 1);
        return Math.max(1, (int) Math.round(count * factor));
    }

    /** Taille d'une vague pour {@code players} joueurs, {@value #MAX_PER_WAVE} au plus. */
    public int waveSize(int players) {
        int size = 0;
        for (int i = 0; i < entries.size(); i++) {
            size += scaled(entries.get(i).count(), players);
        }
        return Math.min(MAX_PER_WAVE, size);
    }

    /**
     * Entrée du {@code index}-ième mob d'une vague (ou du flux continu, qui reprend la même suite en boucle) : les
     * entrées dans l'ordre, chacune répétée son nombre mis à l'échelle.
     */
    public ParamSpec.SpawnEntry entryAt(int index, int players) {
        int cycle = 0;
        for (int i = 0; i < entries.size(); i++) {
            cycle += scaled(entries.get(i).count(), players);
        }
        int at = Math.floorMod(index, Math.max(1, cycle));
        for (int i = 0; i < entries.size(); i++) {
            int n = scaled(entries.get(i).count(), players);
            if (at < n) {
                return entries.get(i);
            }
            at -= n;
        }
        return entries.getFirst();
    }

    /** Plafond des vivants du mode continu, mis à l'échelle comme les nombres, {@value #MAX_ALIVE} au plus. */
    public int maxAlive(int players) {
        return Math.min(MAX_ALIVE, scaled(maxAlive, players));
    }

    /** Multiplicateur de vie d'un niveau : + 25 % par niveau au-dessus de 1. */
    public static double levelHealth(int level) {
        return 1 + 0.25 * (Math.max(1, level) - 1);
    }

    /** Multiplicateur de dégâts d'un niveau : + 15 % par niveau au-dessus de 1. */
    public static double levelDamage(int level) {
        return 1 + 0.15 * (Math.max(1, level) - 1);
    }

    // ---------------------------------------------------------------- rythme

    /**
     * Mode vagues : la vague suivante peut partir.
     *
     * @param since   ticks depuis la vague en cours
     * @param spawned mobs apparus dans la vague en cours
     * @param dead    mobs de cette vague morts (ou retirés)
     */
    public boolean nextWaveDue(int since, int spawned, int dead) {
        if (spawned <= 0) {
            return true;
        }
        if (nextAtPercent > 0 && dead * 100 >= nextAtPercent * spawned) {
            return true;
        }
        return waveDelay > 0 && since >= waveDelay;
    }

    /** Mode continu : l'apparition est finie (durée écoulée ou total atteint ; ni l'un ni l'autre : jamais). */
    public boolean continuousOver(int elapsed, int spawnedTotal) {
        return duration > 0 && elapsed >= duration || total > 0 && spawnedTotal >= total;
    }

    /** Mode continu : un mob peut apparaître maintenant. */
    public boolean continuousMaySpawn(int elapsed, int sinceLast, int alive, int spawnedTotal, int players) {
        return !continuousOver(elapsed, spawnedTotal) && sinceLast >= interval && alive < maxAlive(players);
    }
}
