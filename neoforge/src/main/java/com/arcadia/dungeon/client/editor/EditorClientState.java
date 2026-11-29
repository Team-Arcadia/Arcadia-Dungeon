package com.arcadia.dungeon.client.editor;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.net.EditorState;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que le client sait de sa session d'édition de salle : le dernier état envoyé par le serveur,
 * marqueurs relus avec le même lecteur que les kits. Reçu et lu sur le thread client. Ne dépend pas
 * d'ArcadiaBuild : l'intégration le lit pour ses surimpressions et ses fenêtres.
 */
public final class EditorClientState {

    private static EditorState state;
    private static List<Marker> markers = List.of();
    private static List<Exit> exits = List.of();
    private static List<String> catalog = List.of();
    /** Change à chaque état reçu : les caches des surimpressions se recalculent. */
    private static int revision;

    private EditorClientState() {}

    public static void receive(EditorState received) {
        state = received;
        if (!received.catalog().isEmpty()) {
            catalog = received.catalog();
        }
        List<Marker> parsed = List.of();
        if (received.active()) {
            try {
                parsed = MarkerParser.parse(JsonParser.parseString(received.markers()), received.piece());
            } catch (KitException | JsonParseException | IllegalStateException e) {
                ArcadiaDungeon.LOGGER.warn("Éditeur : marqueurs illisibles reçus du serveur : {}", e.getMessage());
            }
        }
        markers = parsed;
        List<Exit> list = new ArrayList<>();
        List<Integer> raw = received.exits();
        Side[] sides = Side.values();
        for (int i = 0; i + 3 < raw.size(); i += 4) {
            int side = raw.get(i);
            if (side >= 0 && side < sides.length) {
                list.add(new Exit(sides[side], new Cell(raw.get(i + 1), raw.get(i + 2), raw.get(i + 3))));
            }
        }
        exits = List.copyOf(list);
        revision++;
    }

    public static void clear() {
        state = null;
        markers = List.of();
        exits = List.of();
        catalog = List.of();
        revision++;
    }

    public static boolean active() {
        return state != null && state.active();
    }

    /** Dernier état reçu, {@code null} si aucun. */
    public static EditorState state() {
        return state;
    }

    public static List<Marker> markers() {
        return markers;
    }

    public static Marker marker(String id) {
        for (Marker marker : markers) {
            if (marker.id().equals(id)) {
                return marker;
            }
        }
        return null;
    }

    public static List<Exit> exits() {
        return exits;
    }

    public static List<String> catalog() {
        return catalog;
    }

    public static int revision() {
        return revision;
    }
}
