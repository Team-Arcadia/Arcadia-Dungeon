package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Les mécanismes d'une instance, construits depuis ses marqueurs posés, liens résolus. Une erreur dans
 * un mécanisme le met hors service et la partie continue.
 */
public final class MarkerRuntime {

    /** Ticks entre deux examens de présence des joueurs (zones, pièges à marcher, leviers). */
    public static final int SCAN = 5;

    private final MarkerContext context;
    private final Mechanism[] mechanisms;
    private final boolean[] broken;
    private final Lever[] levers;
    private final Map<String, Mechanism> byKey;
    private int ticks;
    private boolean started;

    public MarkerRuntime(MarkerContext context, List<InstanceMarkers.Placed> markers) {
        this.context = context;
        Map<String, InstanceMarkers.Placed> placed = new HashMap<>();
        for (InstanceMarkers.Placed marker : markers) {
            placed.put(key(marker.room(), marker.id()), marker);
        }
        Map<String, Mechanism> built = new HashMap<>();
        // Cibles d'abord : portes, pièges et vagues, puis ce qui s'y lie.
        for (InstanceMarkers.Placed marker : markers) {
            Mechanism mechanism = switch (marker.type()) {
                case ARROW_TRAP -> new ArrowTrap(marker);
                case SPIKE_TRAP -> new SpikeTrap(marker);
                case FIRE_JET -> new FireJet(marker);
                case PIT -> new PitTrap(marker);
                case HIDDEN_DOOR -> new HiddenDoor(marker);
                case CHEST -> new ChestMarker(marker);
                case REST_POINT -> new RestPoint(marker);
                case WAVE_TRIGGER -> new WaveTrigger(marker, spawnsOf(marker, placed));
                case TRAP -> new ArcaneTrap(marker);
                case COLLAPSE -> new CollapseEvent(marker);
                case FRAGMENT -> new FragmentMarker(marker);
                default -> null;
            };
            if (mechanism != null) {
                built.put(key(marker.room(), marker.id()), mechanism);
            }
        }
        List<Lever> levers = new ArrayList<>();
        for (InstanceMarkers.Placed marker : markers) {
            if (marker.type() == MarkerType.LEVER) {
                List<HiddenDoor> doors = new ArrayList<>();
                List<Mechanism> traps = new ArrayList<>();
                for (Mechanism target : targets(marker, built)) {
                    if (target instanceof HiddenDoor door) {
                        doors.add(door);
                    } else if (target instanceof ArcaneTrap || target instanceof WaveTrigger
                            || target instanceof CollapseEvent) {
                        traps.add(target);
                    }
                }
                Lever lever = new Lever(marker, doors, traps);
                levers.add(lever);
                built.put(key(marker.room(), marker.id()), lever);
            } else if (marker.type() == MarkerType.TRIGGER_ZONE) {
                built.put(key(marker.room(), marker.id()), new TriggerZone(marker, targets(marker, built)));
            }
        }
        // Pièges liés entre eux (chaînage), aux portes et aux vagues.
        for (InstanceMarkers.Placed marker : markers) {
            Mechanism source = built.get(key(marker.room(), marker.id()));
            if (marker.type() == MarkerType.TRAP && source instanceof ArcaneTrap trap) {
                trap.links(targets(marker, built));
            } else if (source instanceof WaveTrigger wave) {
                // Vagues enchaînées : la suivante part quand tous les mobs de celle-ci sont morts.
                wave.links(targets(marker, built));
            }
        }
        List<Mechanism> ordered = new ArrayList<>();
        for (InstanceMarkers.Placed marker : markers) {
            Mechanism mechanism = built.get(key(marker.room(), marker.id()));
            if (mechanism != null) {
                ordered.add(mechanism);
            }
        }
        this.mechanisms = ordered.toArray(Mechanism[]::new);
        this.broken = new boolean[mechanisms.length];
        this.levers = levers.toArray(Lever[]::new);
        this.byKey = Map.copyOf(built);
    }

    /** Prépare le monde : blocs des portes et fosses mémorisés, coffres remplis, leviers en place. */
    public void start() {
        if (started) {
            return;
        }
        started = true;
        for (int i = 0; i < mechanisms.length; i++) {
            try {
                mechanisms[i].start(context);
            } catch (RuntimeException e) {
                fail(i, e);
            }
        }
    }

    /** Chaque tick de la partie active. Sans allocation tant que rien ne se déclenche. */
    public void tick() {
        if (!started) {
            return;
        }
        boolean scan = ++ticks % SCAN == 0;
        for (int i = 0; i < mechanisms.length; i++) {
            if (broken[i]) {
                continue;
            }
            try {
                if (scan) {
                    mechanisms[i].scan(context);
                }
                mechanisms[i].tick(context);
            } catch (RuntimeException e) {
                fail(i, e);
            }
        }
    }

    /** Fin de partie : flèches retirées ; les blocs partent avec le nettoyage de l'instance. */
    public void close() {
        for (int i = 0; i < mechanisms.length; i++) {
            try {
                mechanisms[i].close(context);
            } catch (RuntimeException e) {
                fail(i, e);
            }
        }
    }

    /** Vrai si un levier de cette instance est à cette position. */
    public boolean hasLeverAt(BlockPos pos) {
        for (Lever lever : levers) {
            if (lever.isAt(pos)) {
                return true;
            }
        }
        return false;
    }

    /** Pièges {@code trap} de l'instance (tests, essais de l'éditeur). */
    public List<ArcaneTrap> traps() {
        List<ArcaneTrap> traps = new ArrayList<>();
        for (Mechanism mechanism : mechanisms) {
            if (mechanism instanceof ArcaneTrap trap) {
                traps.add(trap);
            }
        }
        return traps;
    }

    /** Déclenche un piège ou une vague tout de suite (essai depuis l'éditeur). */
    public boolean force(int room, String id) {
        Mechanism mechanism = byKey.get(key(room, id));
        if (mechanism instanceof ArcaneTrap trap) {
            trap.force(context);
            return true;
        }
        if (mechanism instanceof WaveTrigger wave) {
            wave.force(context);
            return true;
        }
        if (mechanism instanceof CollapseEvent collapse) {
            collapse.trigger(context);
            return true;
        }
        return false;
    }

    /** Vagues {@code wave_trigger} de l'instance (essais de l'éditeur, tests). */
    public List<WaveTrigger> waves() {
        List<WaveTrigger> waves = new ArrayList<>();
        for (Mechanism mechanism : mechanisms) {
            if (mechanism instanceof WaveTrigger wave) {
                waves.add(wave);
            }
        }
        return waves;
    }

    /** Vrai si un coffre marqué de cette instance est à cette position (clic d'un joueur, jamais au tick). */
    public boolean hasChestAt(BlockPos pos) {
        return chestAt(pos) != null;
    }

    /** Coffre marqué de cette instance à cette position, {@code null} sinon (clic d'un joueur, jamais au tick). */
    public ChestMarker chestAt(BlockPos pos) {
        for (Mechanism mechanism : mechanisms) {
            if (mechanism instanceof ChestMarker chest && chest.pos().equals(pos)) {
                return chest;
            }
        }
        return null;
    }

    public int size() {
        return mechanisms.length;
    }

    /** Coffres marqués de l'instance (une liste neuve, lue au départ seulement). */
    public List<ChestMarker> chests() {
        List<ChestMarker> chests = new ArrayList<>();
        for (Mechanism mechanism : mechanisms) {
            if (mechanism instanceof ChestMarker chest) {
                chests.add(chest);
            }
        }
        return chests;
    }

    /** Mécanisme d'un marqueur, pour les tests et le diagnostic. */
    public <T extends Mechanism> Optional<T> mechanism(int room, String id, Class<T> type) {
        Mechanism mechanism = byKey.get(key(room, id));
        return type.isInstance(mechanism) ? Optional.of(type.cast(mechanism)) : Optional.empty();
    }

    private void fail(int index, RuntimeException e) {
        if (!broken[index]) {
            broken[index] = true;
            // Ce qu'il a ajouté au monde (gravats, noyau) est retiré : une panne ne bloque jamais la partie.
            try {
                mechanisms[index].close(context);
            } catch (RuntimeException ignored) {
                // déjà hors service
            }
            ArcadiaDungeon.LOGGER.error("Marqueur {} hors service (pièce {})", mechanisms[index].placed().id(),
                    mechanisms[index].placed().room(), e);
        }
    }

    private static List<Mechanism> targets(InstanceMarkers.Placed marker, Map<String, Mechanism> built) {
        List<Mechanism> targets = new ArrayList<>();
        for (String link : marker.marker().links()) {
            Mechanism target = built.get(key(marker.room(), link));
            if (target != null) {
                targets.add(target);
            }
        }
        return targets;
    }

    private static List<BlockPos> spawnsOf(InstanceMarkers.Placed marker, Map<String, InstanceMarkers.Placed> placed) {
        List<BlockPos> spawns = new ArrayList<>();
        for (String link : marker.marker().links()) {
            InstanceMarkers.Placed target = placed.get(key(marker.room(), link));
            if (target != null && target.type() == MarkerType.MOB_SPAWN) {
                spawns.add(target.min());
            }
        }
        return spawns;
    }

    private static String key(int room, String id) {
        return room + "/" + id;
    }
}
