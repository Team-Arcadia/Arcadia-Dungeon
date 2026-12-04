package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.json.DataException;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Actions composées publiées par le serveur (lot FX3), reçues par le même chemin que les effets et relues avec toutes
 * leurs bornes. Le client ne les joue pas : le serveur les exécute et n'envoie que leurs effets et leurs sons. Elles
 * servent à l'éditeur (liste, ouverture). Thread client.
 */
public final class FxActions {

    private static final Map<String, FxAction> PUBLISHED = new TreeMap<>();

    private FxActions() {}

    /** Applique une action publiée sous {@code action.<nom>} ({@code json} nul : retrait). Faux si refusée. */
    public static boolean applyPublished(String id, byte[] json) {
        if (!FxEffectLimits.isAction(id)) {
            return false;
        }
        String name = id.substring(FxEffectLimits.ACTION_PREFIX.length());
        if (json == null) {
            PUBLISHED.remove(name);
            return true;
        }
        try {
            PUBLISHED.put(name, FxActionJson.parse(json));
            return true;
        } catch (DataException e) {
            ArcadiaDungeon.LOGGER.warn("fx event=action_refused id={} : {}", id, e.getMessage());
            return false;
        }
    }

    /** Action publiée de ce nom, {@code null} si inconnue. */
    public static FxAction get(String name) {
        return PUBLISHED.get(name);
    }

    /** Noms des actions publiées, triés. */
    public static List<String> names() {
        return List.copyOf(PUBLISHED.keySet());
    }

    public static void clear() {
        PUBLISHED.clear();
    }
}
