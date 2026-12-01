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
    /** Retraits portés par les datapacks ({@code dungeon_removed}), ôtés des définitions lues avant la surcouche. */
    private volatile java.util.function.Supplier<Set<ResourceLocation>> removals = Set::of;
    /** Définitions lues, retraits des datapacks ôtés : ce que {@link #base} montre. */
    private volatile Map<ResourceLocation, T> packBase = Map.of();
    /** Rappelés après chaque lecture des datapacks (registres qui dépendent de celui-ci). */
    private final List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    public DataRegistry(String folder, Parser<T> parser, Function<T, List<String>> check) {
        super(new Gson(), folder);
        this.folder = folder;
        this.parser = parser;
        this.check = check;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        load(files);
    }

    /** Lit des fichiers comme le ferait un rechargement des datapacks (tests de l'export : pack relu seul). */
    public void load(Map<ResourceLocation, JsonElement> files) {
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
        ArcadiaDungeon.LOGGER.info("{} : {} fichier(s) chargé(s)", folder, loaded.size());
        ArcadiaDungeon.LOGGER.debug("{} : {}", folder, loaded.keySet());
        listeners.forEach(Runnable::run);
    }

    public String folder() {
        return folder;
    }

    /** Lecture d'une définition au format du dossier, avec les vérifications du registre (import). */
    public T parse(String id, String json) {
        T entry = parser.parse(id, json);
        List<String> problems = check.apply(entry);
        if (!problems.isEmpty()) {
            throw new DataException(String.join(" ; ", problems));
        }
        return entry;
    }

    /** Fichiers {@code data/<ns>/<dossier>/*.json} des datapacks chargés, par identifiant. */
    public static Map<ResourceLocation, JsonElement> scan(ResourceManager manager, String folder) {
        Map<ResourceLocation, JsonElement> files = new java.util.HashMap<>();
        SimpleJsonResourceReloadListener.scanDirectory(manager, folder, new Gson(), files);
        return files;
    }

    /** Retraits portés par les datapacks, ôtés avant la surcouche. */
    public void useRemovals(java.util.function.Supplier<Set<ResourceLocation>> value) {
        removals = value == null ? Set::of : value;
        merge();
    }

    /** Rappelé après chaque lecture des datapacks. */
    public void onLoad(Runnable listener) {
        listeners.add(listener);
    }

    /**
     * Surcouche appliquée aux définitions du datapack (ajouts, remplacements, retraits) : rappelée à chaque
     * rechargement et par {@link #merge()}. Reçoit une copie modifiable, triée par identifiant.
     */
    public void useOverlay(UnaryOperator<Map<ResourceLocation, T>> value) {
        overlay = value == null ? UnaryOperator.identity() : value;
        merge();
    }

    /** Couche appliquée après la surcouche, à chaque {@link #merge()} ; ne remplace pas celle de {@link #useOverlay}. */
    public void addLayer(UnaryOperator<Map<ResourceLocation, T>> layer) {
        layers.add(layer);
        merge();
    }

    /** Refait les définitions effectives (surcouche changée) : effet immédiat, sans recharger les datapacks. */
    public void merge() {
        Map<ResourceLocation, T> pack = new TreeMap<>(base);
        pack.keySet().removeAll(removals.get());
        packBase = pack;
        Map<ResourceLocation, T> merged = overlay.apply(new TreeMap<>(pack));
        for (UnaryOperator<Map<ResourceLocation, T>> layer : layers) {
            merged = layer.apply(merged instanceof TreeMap<ResourceLocation, T> ? merged : new TreeMap<>(merged));
        }
        entries = merged instanceof TreeMap<ResourceLocation, T> sorted ? sorted : new TreeMap<>(merged);
    }

    /** Change (autre objet) à chaque fusion : clé de cache des états construits depuis ce registre. */
    public Object revision() {
        return entries;
    }

    /** Toutes les définitions en vigueur, par identifiant (copie). */
    public Map<ResourceLocation, T> snapshot() {
        return new TreeMap<>(entries);
    }

    /** Définition du datapack seul, sans la surcouche. */
    public Optional<T> base(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty() : Optional.ofNullable(packBase.get(location));
    }

    public Set<ResourceLocation> baseIds() {
        return packBase.keySet();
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
