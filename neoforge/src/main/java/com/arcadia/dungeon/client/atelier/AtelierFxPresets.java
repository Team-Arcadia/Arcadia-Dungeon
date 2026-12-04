package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxEffectWriter;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerPresets;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.model.Problems;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Préréglages personnels d'un calque : un calque enregistré par le joueur, gardé comme un effet d'un seul calque
 * (avec son motif peint s'il en a un) dans {@code config/arcadia_dungeon/atelier/fx_presets/<nom>.json}. Nom
 * contrôlé (celui d'un effet : pas de chemin libre), relu avec toutes les bornes du format. Côté client seulement.
 */
final class AtelierFxPresets {

    /** Préfixe d'un préréglage personnel dans les menus et le MCP. */
    static final String MINE = "my:";
    /** Préréglages personnels au plus. */
    static final int MAX = 64;

    /** Calque d'un préréglage personnel et les motifs de son effet. */
    record Preset(FxLayer layer, List<byte[]> motifs) {}

    private AtelierFxPresets() {}

    static Path dir() {
        return AtelierClient.dir("fx_presets");
    }

    /** Noms des préréglages personnels, triés. */
    static List<String> names() {
        List<String> out = new ArrayList<>();
        Path dir = dir();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> files = Files.list(dir)) {
            files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5)).filter(FxEffectLimits::validId).sorted()
                    .limit(MAX).forEach(out::add);
        } catch (IOException e) {
            return out;
        }
        return out;
    }

    /** Préréglage relu et vérifié, {@code null} s'il manque ou ne passe pas la lecture. */
    static Preset load(String name) {
        if (!FxEffectLimits.validId(name)) {
            return null;
        }
        Path file = dir().resolve(name + ".json");
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > FxEffectLimits.MAX_JSON_BYTES) {
                return null;
            }
            FxEffect e = FxEffectJson.parse(Files.readAllBytes(file));
            return new Preset(e.layers().get(0), e.motifs());
        } catch (IOException | DataException e) {
            return null;
        }
    }

    /**
     * Enregistre le calque {@code index} de l'effet sous {@code name} (remplace un préréglage du même nom). Rend un
     * refus en texte court, ou une chaîne vide.
     */
    static String save(String name, FxEffect effect, int index) {
        if (!FxEffectLimits.validId(name)) {
            return "bad preset name: " + name + " (a-z 0-9 _, " + FxEffectLimits.MAX_ID + " at most)";
        }
        if (index < 0 || index >= effect.layers().size()) {
            return "no layer selected";
        }
        if (!names().contains(name) && names().size() >= MAX) {
            return MAX + " personal presets at most";
        }
        FxLayer layer = effect.layers().get(index);
        List<byte[]> motifs = new ArrayList<>();
        int used = FxLayerPresets.usedMotif(layer);
        if (used >= 0 && used < effect.motifs().size()) {
            motifs.add(effect.motifs().get(used));
            if (layer.type == FxLayerType.MOTIF) {
                layer = FxEdit.params(layer, FxPresets.param(layer.params, layer.type, "motif", 0));
            }
            if (layer.image != null && layer.image.motif() >= 0) {
                layer = FxEdit.image(layer, layer.image.with("motif", 0f));
            }
        } else if (used >= 0 && layer.image != null) {
            layer = FxEdit.image(layer, FxImage.DEFAULT);
        }
        int span = Math.max(1, layer.span());
        int length = Math.max(span, layer.startOf(layer.repeat - 1) - layer.start + span);
        layer = FxEdit.timing(layer, length, 0, span, layer.repeat, layer.every);
        FxEffect one = new FxEffect(name, length, false, length, effect.seed(), effect.caster(), motifs,
                List.of(layer));
        byte[] json = FxEffectWriter.bytes(one);
        String problem = FxEffectJson.check(json);
        if (!problem.isEmpty()) {
            return Problems.text(problem);
        }
        try {
            Files.createDirectories(dir());
            Files.write(dir().resolve(name + ".json"), json);
        } catch (IOException e) {
            return "write failed: " + e.getMessage();
        }
        return "";
    }

    /** Oublie un préréglage personnel ; faux s'il n'existait pas. */
    static boolean delete(String name) {
        if (!FxEffectLimits.validId(name)) {
            return false;
        }
        try {
            return Files.deleteIfExists(dir().resolve(name + ".json"));
        } catch (IOException e) {
            return false;
        }
    }
}
