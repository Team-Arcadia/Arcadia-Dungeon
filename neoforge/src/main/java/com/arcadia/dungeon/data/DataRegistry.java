package com.arcadia.dungeon.data;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.json.DataException;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Définitions lues dans {@code data/<namespace>/<dossier>/<nom>.json}. Un fichier invalide est ignoré,
 * avec la raison dans le journal.
 */
public final class DataRegistry<T> extends SimpleJsonResourceReloadListener {

    @FunctionalInterface
    public interface Parser<T> {
        T parse(String id, String json);
    }

    private final String folder;
    private final Parser<T> parser;
    /** Vérifications qui demandent les registres du jeu (objets, entités…). */
    private final Function<T, List<String>> check;
    /** Lu dans les datapacks. */
    private volatile Map<ResourceLocation, T> base = Map.of();
    /** Après la surcouche (réglages du monde, prioritaires). */
    private volatile Map<ResourceLocation, T> entries = Map.of();
    private UnaryOperator<Map<ResourceLocation, T>> overlay = UnaryOperator.identity();
    /** Couches ajoutées après la surcouche (donjons du Créateur…), dans l'ordre d'ajout. */
    private final List<UnaryOperator<Map<ResourceLocation, T>>> layers = new java.util.concurrent.CopyOnWriteArrayList<>();

    public DataRegistry(String folder, Parser<T> parser, Function<T, List<String>> check) {
        super(new Gson(), folder);
        this.folder = folder;
        this.parser = parser;
        this.check = check;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, T> loaded = new TreeMap<>();
        files.forEach((id, json) -> {
            try {
                T entry = parser.parse(id.toString(), json.toString());
                List<String> problems = check.apply(entry);
                if (problems.isEmpty()) {
                    loaded.put(id, entry);
                } else {
                    ArcadiaDungeon.LOGGER.error("{} {} ignoré : {}", folder, id, String.join(" ; ", problems));
                }
            } catch (DataException e) {
                ArcadiaDungeon.LOGGER.error("{} {} ignoré : {}", folder, id, e.getMessage());
            }
        });
        base = loaded;
        merge();
        ArcadiaDungeon.LOGGER.info("{} : {} fichier(s) chargé(s) : {}", folder, loaded.size(), loaded.keySet());
    }

    /**
     * Surcouche appliquée aux définitions du datapack (ajouts, remplacements, retraits) : rappelée à chaque
     * rechargement et par {@link #merge()}. Reçoit une copie modifiable, triée par identifiant.
     */
    public void useOverlay(UnaryOperator<Map<ResourceLocation, T>> value) {
        overlay = value == null ? UnaryOperator.identity() : value;
        merge();
    }

    /** Refait les définitions effectives (surcouche changée) : effet immédiat, sans recharger les datapacks. */
    /** Couche appliquée après la surcouche, à chaque {@link #merge()} ; ne remplace pas celle de {@link #useOverlay}. */
    public void addLayer(UnaryOperator<Map<ResourceLocation, T>> layer) {
        layers.add(layer);
        merge();
    }

    public void merge() {
        Map<ResourceLocation, T> merged = overlay.apply(new TreeMap<>(base));
        for (UnaryOperator<Map<ResourceLocation, T>> layer : layers) {
            merged = layer.apply(merged instanceof TreeMap<ResourceLocation, T> ? merged : new TreeMap<>(merged));
        }
        entries = merged instanceof TreeMap<ResourceLocation, T> sorted ? sorted : new TreeMap<>(merged);
    }

    /** Définition du datapack seul, sans la surcouche. */
    public Optional<T> base(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty() : Optional.ofNullable(base.get(location));
    }

    public Set<ResourceLocation> baseIds() {
        return base.keySet();
    }

    public Optional<T> get(ResourceLocation id) {
        return Optional.ofNullable(entries.get(id));
    }

    public Optional<T> get(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty() : get(location);
    }

    public Set<ResourceLocation> ids() {
        return entries.keySet();
    }

    /** Dans l'ordre des identifiants. */
    public List<T> all() {
        return List.copyOf(entries.values());
    }
}
