package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.FxActions;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Actions ouvertes dans le compositeur de l'Atelier (lot FX3), gardées d'un écran à l'autre : pour chacune l'action
 * en cours, l'entrée choisie (piste, rang), l'annulation (pile d'états immuables) et le brouillon sur disque
 * ({@code config/arcadia_dungeon/atelier/actions/<nom>.json}, écrit hors du fil de rendu). Thread client seulement.
 */
public final class AtelierActSession {

    private static final int MAX_UNDO = 100;

    /** Une action en cours d'édition ({@code name} : sans le préfixe {@code action.}). */
    public static final class Draft {
        public final String name;
        FxAction action;
        final ArrayDeque<FxAction> undo = new ArrayDeque<>();
        final ArrayDeque<FxAction> redo = new ArrayDeque<>();
        boolean dirty;
        boolean unsaved;
        String merge = "";
        /** Entrée choisie : piste ({@link FxActionEdit#TRACKS}) et rang, -1 : aucune. */
        String track = FxActionEdit.HITS;
        int index = -1;
        String problem = "";

        Draft(String name, FxAction action) {
            this.name = name;
            this.action = action;
            check();
        }

        public FxAction action() {
            return action;
        }

        /** Coup choisi, {@code null} si l'entrée choisie n'est pas un coup. */
        FxAction.Hit hit() {
            return track.equals(FxActionEdit.HITS) && index >= 0 && index < action.hits().size()
                    ? action.hits().get(index) : null;
        }

        /**
         * Change l'action en un pas annulable ; même clé de fusion que le pas précédent : pas fondu. Rend le refus du
         * geste (texte refusé), ou une chaîne vide.
         */
        String change(String mergeKey, UnaryOperator<FxAction> edit) {
            FxAction next;
            try {
                next = edit.apply(action);
            } catch (IllegalArgumentException e) {
                return e.getMessage() == null ? Problem.of("fx_invalid") : e.getMessage();
            }
            if (next == null || next.equals(action)) {
                return "";
            }
            if (mergeKey.isEmpty() || !mergeKey.equals(merge)) {
                undo.push(action);
                while (undo.size() > MAX_UNDO) {
                    undo.removeLast();
                }
                redo.clear();
            }
            merge = mergeKey;
            set(next);
            return "";
        }

        private void set(FxAction next) {
            action = next;
            dirty = true;
            unsaved = true;
            if (index >= FxActionEdit.count(next, track)) {
                index = FxActionEdit.count(next, track) - 1;
            }
            check();
        }

        boolean undo() {
            return swap(undo, redo);
        }

        boolean redo() {
            return swap(redo, undo);
        }

        private boolean swap(ArrayDeque<FxAction> from, ArrayDeque<FxAction> to) {
            FxAction prev = from.poll();
            if (prev == null) {
                return false;
            }
            to.push(action);
            merge = "";
            set(prev);
            return true;
        }

        void endMerge() {
            merge = "";
        }

        int undoSteps() {
            return undo.size();
        }

        /** Relecture complète (bornes du format), effets inconnus du client, liaisons déjà prises. */
        void check() {
            problem = FxActionJson.check(FxActionJson.write(action));
            if (!problem.isEmpty()) {
                return;
            }
            List<String> known = FxLibrary.ids();
            for (String fx : FxActionJson.effects(action)) {
                if (!known.contains(fx)) {
                    problem = Problem.of("fx_action_unknown_fx", fx);
                    return;
                }
            }
            for (FxAction.Bind bind : action.binds()) {
                String other = owner(bind.hook());
                if (other != null && !other.equals(name)) {
                    problem = Problem.of("fx_action_hook_taken", bind.hook(), other);
                    return;
                }
            }
        }
    }

    private static final Map<String, Draft> DRAFTS = new LinkedHashMap<>();
    private static final TreeSet<String> ON_DISK = new TreeSet<>();
    private static String current;
    private static boolean scanned;

    private AtelierActSession() {}

    static Path dir() {
        return AtelierClient.dir("actions");
    }

    /** Action publiée qui tient déjà ce crochet, {@code null} sinon. */
    static String owner(String hook) {
        for (String name : FxActions.names()) {
            FxAction a = FxActions.get(name);
            for (FxAction.Bind b : a.binds()) {
                if (b.hook().equals(hook)) {
                    return name;
                }
            }
        }
        return null;
    }

    public static Draft current() {
        return current == null ? null : DRAFTS.get(current);
    }

    /** Noms proposés : brouillons et actions publiées. */
    static List<String> names() {
        if (!scanned) {
            scanned = true;
            rescan();
        }
        TreeSet<String> all = new TreeSet<>(FxActions.names());
        all.addAll(ON_DISK);
        all.addAll(DRAFTS.keySet());
        return List.copyOf(all);
    }

    static boolean drafted(String name) {
        Draft d = DRAFTS.get(name);
        return d != null ? d.dirty : ON_DISK.contains(name);
    }

    static void rescan() {
        AtelierIo.ask(() -> {
            List<String> found = new ArrayList<>();
            try (Stream<Path> files = Files.list(dir())) {
                files.forEach(f -> {
                    String n = f.getFileName().toString();
                    if (n.endsWith(".json") && FxEffectLimits.validId(n.substring(0, n.length() - 5))) {
                        found.add(n.substring(0, n.length() - 5));
                    }
                });
            } catch (IOException e) {
                // Dossier absent : aucun brouillon.
            }
            return found;
        }, found -> {
            ON_DISK.clear();
            if (found != null) {
                ON_DISK.addAll(found);
            }
        });
    }

    /** Ouvre une action : brouillon en mémoire, sinon sur disque, sinon publiée, sinon une action vide. */
    public static Draft open(String name) {
        Draft d = DRAFTS.get(name);
        if (d == null) {
            FxAction action = readDraft(name);
            boolean dirty = action != null;
            if (action == null) {
                FxAction known = FxActions.get(name);
                action = known != null ? known : FxActionEdit.template("empty", "");
            }
            d = new Draft(name, action);
            d.dirty = dirty;
            d.index = action.hits().isEmpty() ? -1 : 0;
            DRAFTS.put(name, d);
        }
        current = name;
        return d;
    }

    /** Nouvelle action à partir d'un état ; remplace un brouillon du même nom. */
    public static Draft create(String name, FxAction from) {
        DRAFTS.remove(name);
        Draft d = new Draft(name, from);
        d.dirty = true;
        d.unsaved = true;
        d.index = from.hits().isEmpty() ? -1 : 0;
        DRAFTS.put(name, d);
        current = name;
        return d;
    }

    /** Oublie le brouillon (mémoire et disque) ; l'action publiée reste. */
    public static void dropDraft(String name) {
        DRAFTS.remove(name);
        ON_DISK.remove(name);
        if (name.equals(current)) {
            current = null;
        }
        delete(name);
    }

    /** Publication acceptée ({@code id} : {@code action.<nom>}) : le brouillon n'a plus lieu d'être. */
    static void published(String id) {
        if (!FxEffectLimits.isAction(id)) {
            return;
        }
        String name = id.substring(FxEffectLimits.ACTION_PREFIX.length());
        Draft d = DRAFTS.get(name);
        if (d != null) {
            d.dirty = false;
            d.unsaved = false;
            d.check();
        }
        ON_DISK.remove(name);
        delete(name);
    }

    private static void delete(String name) {
        Path file = dir().resolve(name + ".json");
        AtelierIo.later(() -> {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                ArcadiaDungeon.LOGGER.warn("atelier action event=draft_delete_failed name={} : {}", name,
                        e.getMessage());
            }
        });
    }

    /** Écrit les brouillons changés (de temps en temps, hors du fil de rendu). */
    static void save() {
        for (Draft d : DRAFTS.values()) {
            if (d.unsaved && d.dirty) {
                d.unsaved = false;
                byte[] json = FxActionJson.write(d.action);
                Path file = dir().resolve(d.name + ".json");
                ON_DISK.add(d.name);
                AtelierIo.later(() -> {
                    try {
                        AtelierIo.write(file, json);
                    } catch (IOException e) {
                        ArcadiaDungeon.LOGGER.warn("atelier action event=draft_write_failed name={} : {}", d.name,
                                e.getMessage());
                    }
                });
            }
        }
    }

    private static FxAction readDraft(String name) {
        if (!FxEffectLimits.validId(name)) {
            return null;
        }
        Path file = dir().resolve(name + ".json");
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > FxEffectLimits.MAX_JSON_BYTES) {
                return null;
            }
            return FxActionJson.parse(Files.readAllBytes(file));
        } catch (IOException | DataException e) {
            ArcadiaDungeon.LOGGER.warn("atelier action event=draft_unreadable name={} : {}", name, e.getMessage());
            return null;
        }
    }
}
