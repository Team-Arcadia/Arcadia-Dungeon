package com.arcadia.dungeon.core.creator;

import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.PieceKind;

import java.util.ArrayList;
import java.util.List;

/**
 * Réglages d'un donjon du Créateur : un kit, et soit une seed (fixée ou tirée à chaque partie) avec des limites, soit un
 * assemblage manuel (la pièce posée à chaque porte).
 *
 * @param minPieces  nombre minimal de pièces, 0 pour celui du kit
 * @param maxPieces  nombre maximal de pièces, 0 pour celui du kit
 * @param bossDepth  passages de porte minimaux jusqu'au boss, 0 pour celui du kit
 * @param startPiece pièce de départ imposée, vide pour le choix du kit
 * @param bossPiece  salle de boss imposée, vide pour le choix du kit
 * @param steps      assemblage manuel, dans l'ordre de pose (mode {@link Mode#MANUAL})
 */
public record CreatorSpec(String kit, Mode mode, long seed, int minPieces, int maxPieces, int bossDepth,
                          String startPiece, String bossPiece, List<Step> steps) {

    /** Pièces posées à la main au plus (les culs-de-sac de fermeture en plus). */
    public static final int MAX_STEPS = 96;
    public static final int MAX_ID = 64;

    public enum Mode {
        /** Seed fixée : toujours le même donjon. */
        SEED,
        /** Seed de la partie : un donjon différent à chaque fois, aux mêmes réglages. */
        RANDOM,
        /** Pièces choisies à la main, porte par porte. */
        MANUAL;

        public static Mode of(int ordinal) {
            Mode[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : SEED;
        }
    }

    /**
     * Une pièce posée à la main.
     *
     * @param parent   index de la pièce posée d'où part la porte (0 : départ)
     * @param exit     index de la sortie dans {@code worldExits()} de la pièce parente
     * @param piece    identifiant de la pièce du kit
     * @param rotation quarts de tour horaires
     * @param entry    index de la sortie de la pièce qui sert d'entrée
     */
    public record Step(int parent, int exit, String piece, int rotation, int entry) {}

    public CreatorSpec {
        kit = kit == null ? "" : kit;
        mode = mode == null ? Mode.SEED : mode;
        startPiece = startPiece == null ? "" : startPiece;
        bossPiece = bossPiece == null ? "" : bossPiece;
        steps = List.copyOf(steps == null ? List.of() : steps);
    }

    public static CreatorSpec of(String kit, long seed) {
        return new CreatorSpec(kit, Mode.SEED, seed, 0, 0, 0, "", "", List.of());
    }

    public CreatorSpec withSeed(long value) {
        return new CreatorSpec(kit, mode, value, minPieces, maxPieces, bossDepth, startPiece, bossPiece, steps);
    }

    public CreatorSpec withSteps(List<Step> value) {
        return new CreatorSpec(kit, mode, seed, minPieces, maxPieces, bossDepth, startPiece, bossPiece, value);
    }

    /** Limites effectives : celles du kit, remplacées par les valeurs non nulles. */
    public GenerationSettings settings(Kit base) {
        GenerationSettings k = base.settings();
        return new GenerationSettings(minPieces > 0 ? minPieces : k.minPieces(),
                maxPieces > 0 ? maxPieces : k.maxPieces(), bossDepth > 0 ? bossDepth : k.minBossDepth(),
                k.minLevel(), k.maxLevel(), k.maxRadius());
    }

    /** Raisons de refus avec ce kit ; vide si les réglages sont jouables (le plan peut encore échouer). */
    public List<String> problems(Kit base) {
        List<String> problems = new ArrayList<>();
        if (minPieces < 0 || maxPieces < 0 || bossDepth < 0) {
            problems.add("valeurs négatives");
        }
        if (mode != Mode.MANUAL) {
            problems.addAll(settings(base).problems());
        } else if (!base.acts().isEmpty()) {
            problems.add("assemblage manuel non pris en charge pour un kit à actes : choisir une seed");
        }
        checkPiece(base, startPiece, PieceKind.START, "départ", problems);
        checkPiece(base, bossPiece, PieceKind.BOSS, "boss", problems);
        if (steps.size() > MAX_STEPS) {
            problems.add("plus de " + MAX_STEPS + " pièces posées à la main");
        }
        for (Step step : steps) {
            if (step.piece() == null || step.piece().length() > MAX_ID || step.rotation() < 0 || step.rotation() > 3
                    || step.parent() < 0 || step.exit() < 0 || step.entry() < 0) {
                problems.add("pièce posée à la main mal formée");
                break;
            }
        }
        return problems;
    }

    private static void checkPiece(Kit kit, String id, PieceKind kind, String what, List<String> problems) {
        if (id.isEmpty()) {
            return;
        }
        PieceDefinition piece = find(kit, id);
        if (piece == null) {
            problems.add(what + " : pièce inconnue " + id);
        } else if (piece.kind() != kind) {
            problems.add(what + " : " + id + " n'est pas une pièce de type " + kind.name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    static PieceDefinition find(Kit kit, String id) {
        for (PieceDefinition piece : kit.pieces()) {
            if (piece.id().equals(id)) {
                return piece;
            }
        }
        return null;
    }
}
