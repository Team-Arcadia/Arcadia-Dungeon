package com.arcadia.dungeon.core.archive;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Une modification du monde gardée dans l'historique : qui, quand, quel élément, son état avant et après.
 *
 * @param id       numéro croissant, jamais réutilisé dans un monde
 * @param time     instant, en millisecondes depuis l'époque Unix
 * @param author   nom de l'opérateur (ou de la source : commande, import)
 * @param kind     genre de l'élément ({@code quest}, {@code line}, {@code loot}, {@code enemy}…)
 * @param target   identifiant de l'élément
 * @param action   ce qui a été fait ({@code save}, {@code delete}, {@code undo}…)
 * @param before   état de l'élément avant (texte canonique, vide : absent du monde)
 * @param after    état après
 * @param undoable vrai si l'état d'avant peut être remis
 * @param undoOf   numéro de la modification annulée par celle-ci (0 : aucune)
 */
public record HistoryEntry(long id, long time, String author, String kind, String target, String action,
                           String before, String after, boolean undoable, long undoOf) {

    public HistoryEntry {
        author = author == null ? "" : author;
        kind = kind == null ? "" : kind;
        target = target == null ? "" : target;
        action = action == null ? "" : action;
        before = before == null ? "" : before;
        after = after == null ? "" : after;
    }

    public String toLine() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("time", time);
        o.addProperty("author", author);
        o.addProperty("kind", kind);
        o.addProperty("target", target);
        o.addProperty("action", action);
        o.addProperty("before", before);
        o.addProperty("after", after);
        o.addProperty("undoable", undoable);
        if (undoOf > 0) {
            o.addProperty("undo_of", undoOf);
        }
        return o.toString();
    }

    /** Relit une ligne du journal ; {@code null} si elle est illisible (ligne écartée). */
    public static HistoryEntry fromLine(String line) {
        try {
            JsonElement element = JsonParser.parseString(line);
            if (!element.isJsonObject()) {
                return null;
            }
            JsonObject o = element.getAsJsonObject();
            long id = o.get("id").getAsLong();
            if (id <= 0) {
                return null;
            }
            return new HistoryEntry(id, o.get("time").getAsLong(), text(o, "author"), text(o, "kind"),
                    text(o, "target"), text(o, "action"), text(o, "before"), text(o, "after"),
                    o.has("undoable") && o.get("undoable").getAsBoolean(),
                    o.has("undo_of") ? o.get("undo_of").getAsLong() : 0);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }
}
