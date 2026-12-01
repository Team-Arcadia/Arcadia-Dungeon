package com.arcadia.dungeon.core.creator;

import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.PieceKind;

import java.util.ArrayList;
import java.util.List;

/**
 * Plan d'un donjon du Créateur : le vrai assembleur par seed sur un kit dérivé (limites changées, départ et boss
 * imposés), ou l'assemblage manuel.
 */
public final class CreatorAssembly {

    private CreatorAssembly() {}

    /**
     * @param runSeed seed de la partie, utilisée en mode {@link CreatorSpec.Mode#RANDOM}
     * @throws GenerationException réglages refusés ou aucun plan
     */
    public static Layout layout(Kit kit, CreatorSpec spec, long runSeed) {
        List<String> problems = spec.problems(kit);
        if (!problems.isEmpty()) {
            throw new GenerationException(String.join(" ; ", problems));
        }
        if (spec.mode() == CreatorSpec.Mode.MANUAL) {
            return ManualAssembler.layout(kit, spec);
        }
        long seed = spec.mode() == CreatorSpec.Mode.RANDOM ? runSeed : spec.seed();
        return DungeonAssembler.assemble(derive(kit, spec), seed);
    }

    /**
     * Kit aux limites du Créateur, réduit au départ et au boss imposés. L'ordre des pièces est gardé : sans réglage,
     * le kit dérivé donne exactement les donjons du kit.
     */
    public static Kit derive(Kit kit, CreatorSpec spec) {
        List<PieceDefinition> pieces = new ArrayList<>(kit.pieces().size());
        for (PieceDefinition piece : kit.pieces()) {
            if (keep(piece, PieceKind.START, spec.startPiece()) && keep(piece, PieceKind.BOSS, spec.bossPiece())) {
                pieces.add(piece);
            }
        }
        try {
            return new Kit(kit.version(), spec.settings(kit), pieces);
        } catch (KitException e) {
            throw new GenerationException(e.getMessage());
        }
    }

    private static boolean keep(PieceDefinition piece, PieceKind kind, String imposed) {
        return piece.kind() != kind || imposed.isEmpty() || imposed.equals(piece.id());
    }
}
