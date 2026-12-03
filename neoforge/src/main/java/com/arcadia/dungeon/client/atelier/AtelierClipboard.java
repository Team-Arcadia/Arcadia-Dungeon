package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelLimits;

import java.util.ArrayList;
import java.util.List;

/**
 * Presse-papiers de l'Atelier : cubes copiés depuis la sélection d'un document, collés dans l'os de l'élément
 * principal en une étape d'annulation.
 */
final class AtelierClipboard {

    private final List<Cube> copied = new ArrayList<>();

    /** Copie les cubes choisis (un os choisi : tous ses cubes) ; rend leur nombre. */
    int copy(AtelierDoc doc) {
        copied.clear();
        for (Sel sel : doc.selection) {
            Cube cube = doc.cube(sel);
            Bone bone = doc.model().bone(sel.bone());
            if (cube != null) {
                copied.add(cube);
            } else if (bone != null) {
                copied.addAll(bone.cubes());
            }
        }
        return copied.size();
    }

    /** Colle les cubes copiés dans l'os de l'élément principal (ou le premier os). */
    int paste(AtelierDoc doc) {
        Sel at = doc.primary();
        String into = at != null ? at.bone() : doc.model().bones().isEmpty() ? null : doc.model().bones().get(0).name();
        // Rien n'est gardé pour l'annulation tant que le collage n'est pas sûr : os présent, non verrouillé, place.
        if (copied.isEmpty() || into == null || doc.model().bone(into) == null || doc.locked.contains(into)
                || doc.model().cubeCount() + copied.size() > ModelLimits.MAX_CUBES) {
            return 0;
        }
        doc.push();
        List<Sel> created = new ArrayList<>();
        doc.mapBones(bone -> {
            if (!bone.name().equals(into)) {
                return bone;
            }
            List<Cube> cubes = new ArrayList<>(bone.cubes());
            for (Cube cube : copied) {
                cubes.add(cube);
                created.add(new Sel(into, cubes.size() - 1));
            }
            return AtelierDocOps.with(bone, cubes);
        });
        doc.selection.clear();
        doc.selection.addAll(created);
        return created.size();
    }
}
