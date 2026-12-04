package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Effets composés : un calque effet ({@link FxSpawn}) lance un autre effet. Chaque effet se résume en un
 * {@link Node} (son coût, ses particules, ses sons, les effets qu'il lance et combien de fois) ; une bibliothèque de
 * nœuds se vérifie sans relire les JSON : aucun cycle, au plus {@value #MAX_DEPTH} niveaux d'effets lancés sous la
 * racine, {@value #MAX_SPAWNS} lancements dans l'arbre, et le budget de l'arbre entier (coût, particules, sons) dans les plafonds d'un effet seul
 * ({@link FxEffectLimits}). Fonctions pures, appelées par le serveur à la publication et par l'éditeur.
 */
public final class FxCompose {

    /** Niveaux d'effets lancés sous l'effet joué au plus (racine, puis trois générations). */
    public static final int MAX_DEPTH = 3;
    /** Effets lancés au plus dans tout l'arbre (copies comprises), même vides : borne le travail par image. */
    public static final int MAX_SPAWNS = 32;

    /** Un effet lancé {@code count} fois au plus par l'effet qui le porte (exemplaires du calque). */
    public record Ref(String id, int count) {}

    /** Résumé d'un effet pour la composition. */
    public record Node(int cost, int particles, int sounds, List<Ref> refs) {
        public Node {
            refs = List.copyOf(refs);
        }
    }

    private FxCompose() {}

    /** Résumé d'un effet lu. */
    public static Node node(FxEffect effect) {
        int sounds = 0;
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (FxLayer layer : effect.layers()) {
            if (layer.type == FxLayerType.SOUND) {
                sounds++;
            } else if (layer.type == FxLayerType.EFFECT) {
                counts.merge(layer.spawn.fx(), layer.repeat, Integer::sum);
            }
        }
        List<Ref> refs = new ArrayList<>();
        counts.forEach((id, n) -> refs.add(new Ref(id, n)));
        return new Node(effect.cost(), effect.particles(), sounds, refs);
    }

    /** Identifiants des effets lancés directement par cet effet, sans doublon. */
    public static List<String> children(FxEffect effect) {
        return node(effect).refs().stream().map(Ref::id).toList();
    }

    /**
     * Vérifie l'arbre de l'effet {@code root} dans la bibliothèque ({@code null} : absent, rien à vérifier). Un effet
     * lancé inconnu ne compte pour rien (repli silencieux en jeu) ; avec {@code refuseUnknown}, un enfant direct
     * inconnu de la racine est refusé. Rend le refus codé, ou une chaîne vide.
     */
    public static String check(Map<String, Node> library, String root, boolean refuseUnknown) {
        Node node = library.get(root);
        if (node == null) {
            return "";
        }
        if (refuseUnknown) {
            for (Ref ref : node.refs()) {
                if (!library.containsKey(ref.id())) {
                    return Problem.of("fx_spawn_unknown", ref.id());
                }
            }
        }
        Walk walk = new Walk(library);
        long[] total = walk.total(root);
        if (walk.problem != null) {
            return walk.problem;
        }
        if (total[3] > MAX_DEPTH) {
            return Problem.of("fx_spawn_depth", MAX_DEPTH);
        }
        if (total[4] > MAX_SPAWNS) {
            return Problem.of("fx_spawn_many", total[4], MAX_SPAWNS);
        }
        if (total[0] > FxEffectLimits.MAX_COST) {
            return Problem.of("fx_spawn_cost", total[0], FxEffectLimits.MAX_COST);
        }
        if (total[1] > FxEffectLimits.MAX_PARTICLES) {
            return Problem.of("fx_spawn_particles", total[1], FxEffectLimits.MAX_PARTICLES);
        }
        if (total[2] > FxEffectLimits.MAX_SOUND_LAYERS) {
            return Problem.of("fx_spawn_sounds", FxEffectLimits.MAX_SOUND_LAYERS);
        }
        return "";
    }

    /**
     * Publication de {@code changed} dans la bibliothèque (déjà mise à jour) : son arbre est vérifié (enfants
     * directs inconnus refusés), puis celui de chaque autre effet, qui peut le lancer.
     */
    public static String checkLibrary(Map<String, Node> library, String changed) {
        String problem = check(library, changed, true);
        if (!problem.isEmpty()) {
            return problem;
        }
        for (String id : library.keySet()) {
            if (!id.equals(changed) && !check(library, id, false).isEmpty()) {
                return Problem.of("fx_spawn_breaks", id);
            }
        }
        return "";
    }

    /** Parcours mémorisé : coût, particules, sons de l'arbre, et profondeur ; un cycle est noté. */
    private static final class Walk {
        private final Map<String, Node> library;
        private final Map<String, long[]> done = new HashMap<>();
        private final Set<String> visiting = new HashSet<>();
        String problem;

        Walk(Map<String, Node> library) {
            this.library = library;
        }

        long[] total(String id) {
            long[] known = done.get(id);
            if (known != null) {
                return known;
            }
            if (!visiting.add(id)) {
                if (problem == null) {
                    problem = Problem.of("fx_spawn_cycle", id);
                }
                return new long[5];
            }
            Node node = library.get(id);
            long[] t = new long[5];
            if (node != null) {
                t[0] = node.cost();
                t[1] = node.particles();
                t[2] = node.sounds();
                for (Ref ref : node.refs()) {
                    if (!library.containsKey(ref.id())) {
                        // Inconnu : rien n'est dessiné, mais le lancement compte.
                        t[4] = Math.min(1L << 40, t[4] + ref.count());
                        continue;
                    }
                    long[] child = total(ref.id());
                    for (int i = 0; i < 3; i++) {
                        // Saturé : une longue chaîne de copies ne déborde jamais.
                        t[i] = Math.min(1L << 40, t[i] + child[i] * ref.count());
                    }
                    t[3] = Math.max(t[3], child[3] + 1);
                    t[4] = Math.min(1L << 40, t[4] + (child[4] + 1) * ref.count());
                }
            }
            visiting.remove(id);
            done.put(id, t);
            return t;
        }
    }
}
