package com.arcadia.dungeon.model;

import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import net.minecraft.network.chat.Component;

/**
 * Refus des modèles et des clips côté jeu : le serveur n'envoie qu'un code et ses arguments ({@link Problem}), le
 * texte est choisi chez celui qui l'affiche par la clé {@code arcadia_dungeon.model.problem.<code>}. Un texte qui
 * n'est pas un refus codé (message d'un analyseur) est rendu tel quel.
 */
public final class Problems {

    public static final String KEY = "arcadia_dungeon.model.problem.";

    private Problems() {}

    /** Message traduisible d'un refus sous forme de chaîne ({@code code|arg|arg}) ; chaîne vide : message vide. */
    public static Component component(String problem) {
        if (problem == null || problem.isEmpty()) {
            return Component.empty();
        }
        if (coded(problem)) {
            return component(Problem.decode(problem));
        }
        // « contexte : code|arg » : le contexte (fichier, identifiant) reste tel quel, le refus est traduit.
        int colon = problem.lastIndexOf(" : ");
        if (colon > 0 && coded(problem.substring(colon + 3))) {
            return Component.empty().append(component(problem.substring(0, colon))).append(" : ")
                    .append(component(Problem.decode(problem.substring(colon + 3))));
        }
        return Component.literal(problem);
    }

    /** Vrai si le texte commence par un code de refus suivi de ses arguments (ou seul). */
    private static boolean coded(String text) {
        int cut = text.indexOf(Problem.SEPARATOR);
        return Problem.validCode(cut < 0 ? text : text.substring(0, cut)) && (cut >= 0 || text.indexOf('_') > 0);
    }

    /** Plusieurs refus joints par {@code " ; "} ; les clés de traduction entières sont reconnues aussi. */
    public static Component list(String joined) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        String[] parts = (joined == null ? "" : joined).split(" ; ");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                out.append(" ; ");
            }
            out.append(parts[i].startsWith("arcadia_dungeon.") ? Component.translatable(parts[i])
                    : component(parts[i]));
        }
        return out;
    }

    private static Component component(Problem problem) {
        if (DETAILED.contains(problem.code())) {
            // Détail d'un analyseur, découpé en arguments à l'envoi : recollé ici en un seul.
            return Component.translatableWithFallback(KEY + problem.code(), problem.encode(),
                    String.join("", problem.args()));
        }
        Problem inner = problem.inner();
        if (inner != null) {
            return Component.translatable(KEY + Problem.IN_CLIP, problem.args().get(0), component(inner));
        }
        // Code inconnu de ce client (version plus ancienne) : le refus codé reste lisible.
        return Component.translatableWithFallback(KEY + problem.code(), problem.encode(), problem.args().toArray());
    }

    /** Texte d'un refus dans la langue de ce client (thread client). */
    public static String text(String problem) {
        return component(problem).getString();
    }

    /** Refus dont l'unique argument affiché est le détail donné par un analyseur de core. */
    public static final String MODEL_INVALID = "model_invalid";
    public static final String CLIP_INVALID = "clip_invalid_detail";
    /** Le refus entier tient dans un {@code ModelResult} (256 caractères), même enveloppé par un nom de clip. */
    private static final int DETAIL_PARTS = 3;
    public static final String LOOK_INVALID = "look_invalid";
    public static final String FX_INVALID = "fx_invalid_detail";
    private static final java.util.Set<String> DETAILED = java.util.Set.of(MODEL_INVALID, CLIP_INVALID,
            LOOK_INVALID, FX_INVALID);

    /**
     * Refus codé à partir du message d'un analyseur de core ({@code DataException}) : le code est traduit chez celui
     * qui l'affiche, le message n'est plus qu'un détail (découpé en arguments courts, recollé à l'affichage). Les
     * analyseurs de core écrivent encore ce détail en français : le traduire demande de leur donner des codes.
     */
    public static String detailed(String code, String message) {
        String text = message == null ? "" : message.replace(Problem.SEPARATOR, '/');
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (int at = 0; at < text.length() && parts.size() < DETAIL_PARTS; at += Problem.MAX_ARG) {
            parts.add(text.substring(at, Math.min(text.length(), at + Problem.MAX_ARG)));
        }
        return new Problem(code, parts).encode();
    }

    /** Plafond global des modèles et clips publiés atteint. */
    static String budget() {
        return Problem.of("budget_full",
                com.arcadia.dungeon.server.ServerSettings.maxPublishedModelBytes() / (1024 * 1024));
    }

    /**
     * Publication refusée parce qu'un autre a changé le modèle entre-temps : identifiant personnalisé déjà pris
     * ({@code base} nul : le publieur croyait le créer), modèle supprimé, remis au défaut ou publié par un autre.
     */
    static String conflict(String id, long base, ModelStore.Entry other) {
        if (ModelLimits.custom(id) && base == 0 && other != null) {
            return other.by().isEmpty() ? Problem.of("id_taken", id) : Problem.of("id_taken_by", id, other.by());
        }
        if (other == null) {
            return Problem.of(ModelLimits.custom(id) ? "conflict_deleted" : "conflict_reset");
        }
        return other.by().isEmpty() ? Problem.of("conflict_published_server")
                : Problem.of("conflict_published", other.by());
    }
}
