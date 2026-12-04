package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxEffectWriter;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.json.DataException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Effets ouverts dans le mode Effets de l'Atelier, gardés d'un écran à l'autre (onglets, peinture d'un motif, essai
 * en jeu) : pour chacun l'effet en cours, l'état des calques (masqué, verrouillé), la sélection, l'annulation (une
 * pile d'états immuables) et le brouillon sur disque ({@code config/arcadia_dungeon/atelier/fx/<id>.json}, écrit hors
 * du fil de rendu). Thread client seulement.
 */
public final class AtelierFxSession {

    static final int HIDDEN = 1, LOCKED = 2;
    private static final int MAX_UNDO = 100;

    /** Un état annulable : l'effet et les drapeaux de ses calques. */
    record Snap(FxEffect effect, int[] flags, String label) {}

    /** Un effet en cours d'édition. */
    public static final class Draft {
        public final String id;
        FxEffect effect;
        int[] flags;
        final ArrayDeque<Snap> undo = new ArrayDeque<>();
        final ArrayDeque<Snap> redo = new ArrayDeque<>();
        /** Modifié depuis la dernière publication ; à écrire sur disque. */
        boolean dirty;
        boolean unsaved;
        /** Clé de fusion du dernier changement (glisser un curseur = un seul pas d'annulation). */
        String merge = "";
        int version;
        /** Calque choisi (-1 : aucun) et propriété suivie par la ligne de temps ({@code null} : couleur). */
        int layer;
        FxProp prop = FxProp.SIZE;
        int key = -1;
        String problem = "";
        private FxLibrary.Compiled compiled;
        private int compiledVersion = -1;

        Draft(String id, FxEffect effect) {
            this.id = id;
            this.effect = effect;
            this.flags = new int[effect.layers().size()];
            check();
        }

        public FxEffect effect() {
            return effect;
        }

        public int layer() {
            return layer;
        }

        public boolean flag(int layer, int bit) {
            return layer >= 0 && layer < flags.length && (flags[layer] & bit) != 0;
        }

        FxLayer selected() {
            return layer >= 0 && layer < effect.layers().size() ? effect.layers().get(layer) : null;
        }

        /** Effet tel que l'aperçu le joue : sans les calques masqués. */
        FxLibrary.Compiled compiled() {
            if (compiledVersion != version || compiled == null) {
                List<FxLayer> shown = new ArrayList<>();
                for (int i = 0; i < effect.layers().size(); i++) {
                    if (!flag(i, HIDDEN)) {
                        shown.add(effect.layers().get(i));
                    }
                }
                compiled = FxLibrary.draft(compiled, id, FxEdit.layers(effect, shown));
                compiledVersion = version;
            }
            return compiled;
        }

        /** Change l'effet en un pas annulable ; même clé de fusion que le pas précédent : pas fondu. */
        void change(String label, String mergeKey, UnaryOperator<FxEffect> edit) {
            FxEffect next = edit.apply(effect);
            if (next == null || next.equals(effect)) {
                return;
            }
            if (mergeKey.isEmpty() || !mergeKey.equals(merge)) {
                push(label);
            }
            merge = mergeKey;
            set(next, flags);
        }

        /** Change l'effet et ses drapeaux ensemble (calques ajoutés, retirés, déplacés). */
        void changeLayers(String label, FxEffect next, int[] nextFlags, int select) {
            if (next == effect) {
                return;
            }
            push(label);
            merge = "";
            set(next, nextFlags);
            layer = Math.max(-1, Math.min(select, next.layers().size() - 1));
            key = -1;
        }

        void push(String label) {
            undo.push(new Snap(effect, flags.clone(), label));
            while (undo.size() > MAX_UNDO) {
                undo.removeLast();
            }
            redo.clear();
        }

        private void set(FxEffect next, int[] nextFlags) {
            effect = next;
            flags = Arrays.copyOf(nextFlags, next.layers().size());
            dirty = true;
            unsaved = true;
            version++;
            if (layer >= next.layers().size()) {
                layer = next.layers().size() - 1;
            }
            check();
        }

        boolean undo() {
            return swap(undo, redo);
        }

        boolean redo() {
            return swap(redo, undo);
        }

        private boolean swap(ArrayDeque<Snap> from, ArrayDeque<Snap> to) {
            Snap snap = from.poll();
            if (snap == null) {
                return false;
            }
            to.push(new Snap(effect, flags.clone(), snap.label()));
            merge = "";
            set(snap.effect(), snap.flags());
            key = -1;
            return true;
        }

        /** Coupe la fusion en cours (fin d'un glisser). */
        void endMerge() {
            merge = "";
        }

        private void check() {
            problem = FxEffectLimits.budget(effect);
            if (problem.isEmpty()) {
                // Effets lancés : cycles, profondeur, budget de l'arbre, d'après les effets connus du client.
                problem = AtelierFxCompose.composition(id, effect);
            }
        }

        void release() {
            if (compiled != null) {
                compiled.release();
                compiled = null;
            }
        }
    }

    private static final Map<String, Draft> DRAFTS = new LinkedHashMap<>();
    /** Brouillons trouvés sur disque (identifiants), relus à la demande. */
    private static final TreeSet<String> ON_DISK = new TreeSet<>();
    private static String current;
    private static boolean scanned;

    private AtelierFxSession() {}

    static Path dir() {
        return AtelierClient.dir("fx");
    }

    /** Effet en cours d'édition, {@code null} si aucun. */
    public static Draft current() {
        return current == null ? null : DRAFTS.get(current);
    }

    /** Identifiants proposés : brouillons, effets publiés et livrés. */
    static List<String> ids() {
        if (!scanned) {
            scanned = true;
            rescan();
        }
        TreeSet<String> all = new TreeSet<>(FxLibrary.ids());
        all.addAll(ON_DISK);
        all.addAll(DRAFTS.keySet());
        return List.copyOf(all);
    }

    /** Relit la liste des brouillons sur disque (hors du fil de rendu). */
    static void rescan() {
        AtelierIo.ask(() -> {
            List<String> found = new ArrayList<>();
            try (Stream<Path> files = Files.list(dir())) {
                files.forEach(f -> {
                    String name = f.getFileName().toString();
                    if (name.endsWith(".json") && FxEffectLimits.validId(name.substring(0, name.length() - 5))) {
                        found.add(name.substring(0, name.length() - 5));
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

    /**
     * Effet joué par l'aperçu d'un clip : brouillon (en mémoire, sinon relu du disque et gardé), sinon publié ou
     * livré ; {@code null} s'il n'existe pas. Ne change pas l'effet courant.
     */
    static FxLibrary.Compiled preview(String id) {
        Draft d = DRAFTS.get(id);
        if (d == null && ON_DISK.contains(id)) {
            FxEffect effect = readDraft(id);
            if (effect != null) {
                d = new Draft(id, effect);
                d.dirty = true;
                DRAFTS.put(id, d);
            } else {
                ON_DISK.remove(id);
            }
        }
        return d != null ? d.compiled() : FxLibrary.get(id);
    }

    /** Effet déjà en mémoire (brouillon ouvert, sinon publié ou livré) sans lecture du disque ; {@code null} sinon. */
    static FxEffect peek(String id) {
        Draft d = DRAFTS.get(id);
        if (d != null) {
            return d.effect();
        }
        FxLibrary.Compiled known = FxLibrary.get(id);
        return known == null ? null : known.effect;
    }

    /** Vrai si l'effet a un brouillon non publié (en mémoire ou sur disque). */
    static boolean drafted(String id) {
        Draft d = DRAFTS.get(id);
        return d != null ? d.dirty : ON_DISK.contains(id);
    }

    /**
     * Ouvre un effet : brouillon en mémoire, sinon sur disque, sinon celui de la bibliothèque (publié ou livré),
     * sinon un effet vide. Le rend courant.
     */
    public static Draft open(String id) {
        Draft d = DRAFTS.get(id);
        if (d == null) {
            FxEffect effect = readDraft(id);
            boolean dirty = effect != null;
            if (effect == null) {
                FxLibrary.Compiled known = FxLibrary.get(id);
                effect = known != null ? known.effect : FxPresets.template("empty", "");
            }
            d = new Draft(id, effect);
            d.dirty = dirty;
            d.layer = 0;
            DRAFTS.put(id, d);
        }
        if (!id.equals(current)) {
            // Les particules lancées par l'effet précédent ne doivent pas rester dans l'aperçu du suivant.
            com.arcadia.dungeon.client.fx.FxPreview.clearParticles();
        }
        current = id;
        return d;
    }

    /** Nouvel effet à partir d'un état ; remplace un brouillon du même nom. */
    public static Draft create(String id, FxEffect from) {
        Draft old = DRAFTS.remove(id);
        if (old != null) {
            old.release();
        }
        Draft d = new Draft(id, from);
        d.dirty = true;
        d.unsaved = true;
        d.layer = 0;
        DRAFTS.put(id, d);
        current = id;
        return d;
    }

    /** Oublie le brouillon (mémoire et disque) ; l'effet publié ou livré reste. */
    static void dropDraft(String id) {
        Draft d = DRAFTS.remove(id);
        if (d != null) {
            d.release();
        }
        ON_DISK.remove(id);
        if (id.equals(current)) {
            current = null;
        }
        Path file = dir().resolve(id + ".json");
        AtelierIo.later(() -> {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                ArcadiaDungeon.LOGGER.warn("atelier fx event=draft_delete_failed id={} : {}", id, e.getMessage());
            }
        });
    }

    /**
     * Restauration : oublie le brouillon et rouvre la version de la bibliothèque (publiée, sinon livrée) sans relire
     * le disque (le fichier du brouillon s'efface en arrière-plan). {@code null} si la bibliothèque ne la connaît pas.
     */
    static Draft revert(String id) {
        FxLibrary.Compiled known = FxLibrary.get(id);
        if (known == null) {
            return null;
        }
        dropDraft(id);
        Draft d = new Draft(id, known.effect);
        d.layer = 0;
        DRAFTS.put(id, d);
        current = id;
        return d;
    }

    /** Publication acceptée : le brouillon n'a plus lieu d'être. */
    static void published(String id) {
        Draft d = DRAFTS.get(id);
        if (d != null) {
            d.dirty = false;
            d.unsaved = false;
        }
        ON_DISK.remove(id);
        Path file = dir().resolve(id + ".json");
        AtelierIo.later(() -> {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                ArcadiaDungeon.LOGGER.warn("atelier fx event=draft_delete_failed id={} : {}", id, e.getMessage());
            }
        });
    }

    /** Écrit les brouillons changés (appelé de temps en temps, écriture hors du fil de rendu). */
    static void save() {
        for (Draft d : DRAFTS.values()) {
            if (d.unsaved && d.dirty) {
                d.unsaved = false;
                byte[] json = FxEffectWriter.bytes(d.effect);
                Path file = dir().resolve(d.id + ".json");
                ON_DISK.add(d.id);
                AtelierIo.later(() -> {
                    try {
                        Files.createDirectories(file.getParent());
                        AtelierIo.write(file, json);
                    } catch (IOException e) {
                        ArcadiaDungeon.LOGGER.warn("atelier fx event=draft_write_failed id={} : {}", d.id,
                                e.getMessage());
                    }
                });
            }
        }
    }

    private static FxEffect readDraft(String id) {
        if (!FxEffectLimits.validId(id)) {
            return null;
        }
        Path file = dir().resolve(id + ".json");
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > FxEffectLimits.MAX_JSON_BYTES) {
                return null;
            }
            // Petit fichier local, lu une fois à l'ouverture de l'effet.
            return FxEffectJson.parse(Files.readAllBytes(file));
        } catch (IOException | DataException e) {
            ArcadiaDungeon.LOGGER.warn("atelier fx event=draft_unreadable id={} : {}", id, e.getMessage());
            return null;
        }
    }
}
