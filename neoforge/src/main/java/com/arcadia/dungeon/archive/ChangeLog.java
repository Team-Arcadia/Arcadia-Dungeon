package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.archive.HistoryEntry;
import com.arcadia.dungeon.core.archive.HistoryLog;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.util.function.Supplier;

/**
 * Point d'entrée de l'historique pour les services qui modifient le monde (administration, configurateur, butin,
 * Créateur, éditeur) : {@link #begin} lit l'état de l'élément avant la modification, {@link Pending#done} celui
 * d'après et garde la modification si l'état a changé. Sans historique branché (tests, client), rien n'est gardé.
 */
public final class ChangeLog {

    public static final String QUEST = "quest";
    public static final String LINE = "line";
    public static final String SETTING = "setting";
    public static final String LOOT = "loot";
    public static final String ENEMY = "enemy";
    public static final String DUNGEON = "dungeon";
    /** Ennemi générique réglé ou créé dans le monde ({@code custom_enemies}). */
    public static final String CUSTOM_ENEMY = "custom_enemy";
    public static final String CREATED = "created";
    /** Allure d'un personnage du lieu central (cible : identifiant du rôle). */
    public static final String NPC = "npc";
    /** Action sur un modèle de l'Atelier gardée pour mémoire (détachement de tous ses porteurs). */
    public static final String MODEL = "model";
    public static final String PIECE = "piece";
    public static final String CHEAT = "cheat";
    public static final String PLAYER = "player";
    public static final String EXPORT = "export";
    public static final String IMPORT = "import";

    /** Libellé d'action et modification annulée imposés le temps d'une annulation ou d'un import. */
    private record Context(String action, long undoOf, boolean batch) {}

    private static final ThreadLocal<Context> CONTEXT = new ThreadLocal<>();
    private static volatile HistoryLog log;

    private ChangeLog() {}

    static void use(HistoryLog value) {
        log = value;
    }

    static HistoryLog log() {
        return log;
    }

    /** Une modification commencée : l'état d'avant est lu. */
    public record Pending(String kind, String target, String before) {
        /** Modification faite : gardée si l'état de l'élément a changé. */
        public void done(MinecraftServer server, String by, String action) {
            if (batching()) {
                return;
            }
            String after = Elements.read(kind, target);
            if (!after.equals(before)) {
                record(by, kind, target, action, before, after, Elements.undoable(kind, target), 0);
            }
        }
    }

    public static Pending begin(String kind, String target) {
        return new Pending(kind, target == null ? "" : target, log == null || batching() ? ""
                : Elements.read(kind, target));
    }

    /** Modification gardée pour mémoire, sans annulation possible (triche, pièce de l'éditeur, export). */
    public static void note(String kind, String target, String action, String by, String before, String after) {
        record(by, kind, target, action, before, after, false, 0);
    }

    /** Exécute {@code body} : les modifications gardées pendant ce temps portent {@code action} (annulation, import). */
    static <T> T during(String action, long undoOf, Supplier<T> body) {
        return during(action, undoOf, false, body);
    }

    /**
     * Lot (import) : les modifications faites pendant {@code body} ne sont pas gardées une à une ; l'appelant garde une
     * seule entrée récapitulative.
     */
    static <T> T batch(String action, Supplier<T> body) {
        return during(action, 0, true, body);
    }

    static boolean batching() {
        Context context = CONTEXT.get();
        return context != null && context.batch();
    }

    private static <T> T during(String action, long undoOf, boolean batch, Supplier<T> body) {
        Context previous = CONTEXT.get();
        CONTEXT.set(new Context(action, undoOf, batch));
        try {
            return body.get();
        } finally {
            if (previous == null) {
                CONTEXT.remove();
            } else {
                CONTEXT.set(previous);
            }
        }
    }

    private static void record(String by, String kind, String target, String action, String before, String after,
                               boolean undoable, long undoOf) {
        HistoryLog current = log;
        if (current == null) {
            return;
        }
        Context context = CONTEXT.get();
        if (context != null && context.batch()) {
            return;
        }
        String shown = context == null ? action : context.action();
        long undone = context == null ? undoOf : context.undoOf();
        try {
            HistoryEntry entry = current.append(System.currentTimeMillis(), by, kind, target, shown, before, after,
                    undoable, undone);
            DeferredFiles.flushLater(current);
            ArcadiaDungeon.LOGGER.debug("history event=recorded id={} kind={} target={} action={} by={}", entry.id(),
                    kind, target, shown, by);
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("history event=write_failed file={} : {}", current.live(), e.getMessage());
        }
    }
}
