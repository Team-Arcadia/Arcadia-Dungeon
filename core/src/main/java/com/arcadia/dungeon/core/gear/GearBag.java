package com.arcadia.dungeon.core.gear;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sac et pièces portées d'un joueur, séparés de l'inventaire vanilla. Les numéros de pièces ne sont jamais réutilisés.
 * Modifié seulement sur le thread serveur ; le serveur enregistre après chaque changement.
 */
public final class GearBag {

    /** Pièces gardées au plus, portées comprises (tient dans une liste réseau). */
    public static final int CAPACITY = 48;

    /** Réponse d'une demande sur le sac ; {@link #key()} est la fin de la clé de traduction. */
    public enum Answer {
        OK, UNKNOWN, FULL, WORN;

        public boolean ok() {
            return this == OK;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final Map<Integer, GearPiece> pieces = new LinkedHashMap<>();
    private final Map<GearSlot, Integer> worn = new EnumMap<>(GearSlot.class);
    private int nextId = 1;

    public GearBag() {}

    /** Reconstruit un sac enregistré ; les pièces portées absentes du sac ou du mauvais emplacement sont oubliées. */
    public static GearBag restore(int nextId, Collection<GearPiece> pieces, Map<GearSlot, Integer> worn) {
        GearBag bag = new GearBag();
        int highest = 0;
        for (GearPiece piece : pieces) {
            if (piece.id() > 0 && bag.pieces.size() < CAPACITY) {
                bag.pieces.put(piece.id(), piece);
                highest = Math.max(highest, piece.id());
            }
        }
        worn.forEach((slot, id) -> {
            GearPiece piece = bag.pieces.get(id);
            if (piece != null && piece.slot() == slot) {
                bag.worn.put(slot, id);
            }
        });
        bag.nextId = Math.max(nextId, highest + 1);
        return bag;
    }

    public int size() {
        return pieces.size();
    }

    public boolean isFull() {
        return pieces.size() >= CAPACITY;
    }

    public int nextId() {
        return nextId;
    }

    /** Dans l'ordre d'arrivée. */
    public List<GearPiece> pieces() {
        return List.copyOf(pieces.values());
    }

    public Optional<GearPiece> piece(int id) {
        return Optional.ofNullable(pieces.get(id));
    }

    public Optional<GearPiece> worn(GearSlot slot) {
        Integer id = worn.get(slot);
        return id == null ? Optional.empty() : Optional.ofNullable(pieces.get(id));
    }

    public Map<GearSlot, Integer> wornIds() {
        return Map.copyOf(worn);
    }

    public List<GearPiece> wornPieces() {
        List<GearPiece> result = new ArrayList<>(worn.size());
        for (GearSlot slot : GearSlot.values()) {
            worn(slot).ifPresent(result::add);
        }
        return result;
    }

    public boolean isWorn(int id) {
        return worn.containsValue(id);
    }

    /** Ajoute une pièce trouvée et lui donne son numéro ; vide si le sac est plein. */
    public Optional<GearPiece> add(GearPiece found) {
        if (isFull()) {
            return Optional.empty();
        }
        GearPiece piece = found.withId(nextId++);
        pieces.put(piece.id(), piece);
        return Optional.of(piece);
    }

    /** Porte la pièce à son emplacement, à la place de celle qui s'y trouvait (qui reste dans le sac). */
    public Answer equip(int id) {
        GearPiece piece = pieces.get(id);
        if (piece == null) {
            return Answer.UNKNOWN;
        }
        worn.put(piece.slot(), id);
        return Answer.OK;
    }

    public Answer unequip(GearSlot slot) {
        return slot != null && worn.remove(slot) != null ? Answer.OK : Answer.UNKNOWN;
    }

    /** Jette une pièce du sac ; une pièce portée doit d'abord être retirée. */
    public Answer discard(int id) {
        if (!pieces.containsKey(id)) {
            return Answer.UNKNOWN;
        }
        if (isWorn(id)) {
            return Answer.WORN;
        }
        pieces.remove(id);
        return Answer.OK;
    }

    /** Les pièces trouvées ne sont plus « nouvelles ». */
    public boolean markSeen() {
        boolean changed = false;
        for (Map.Entry<Integer, GearPiece> entry : pieces.entrySet()) {
            if (entry.getValue().fresh()) {
                entry.setValue(entry.getValue().seen());
                changed = true;
            }
        }
        return changed;
    }

    public GearBonuses bonuses(String classId) {
        return GearBonuses.of(wornPieces(), classId);
    }
}
