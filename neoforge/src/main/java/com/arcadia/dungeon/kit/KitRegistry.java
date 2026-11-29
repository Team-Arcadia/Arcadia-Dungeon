package com.arcadia.dungeon.kit;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.KitParser;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** Kits chargés depuis les datapacks : {@code data/<namespace>/dungeon_kit/<nom>.json}. */
public final class KitRegistry extends SimpleJsonResourceReloadListener {

    private volatile Map<ResourceLocation, Kit> kits = Map.of();
    /** Manifestes lus, pour que l'éditeur de salles les réécrive sans rien perdre. */
    private volatile Map<ResourceLocation, JsonObject> sources = Map.of();

    public KitRegistry() {
        super(new Gson(), "dungeon_kit");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Kit> loaded = new TreeMap<>();
        Map<ResourceLocation, JsonObject> read = new HashMap<>();
        files.forEach((id, json) -> {
            try {
                loaded.put(id, KitParser.parse(json.toString()));
                read.put(id, json.getAsJsonObject().deepCopy());
            } catch (KitException e) {
                ArcadiaDungeon.LOGGER.error("Kit {} ignoré : {}", id, e.getMessage());
            }
        });
        kits = loaded;
        sources = read;
        ArcadiaDungeon.LOGGER.info("{} kit(s) de donjon chargé(s) : {}", loaded.size(), loaded.keySet());
    }

    public Optional<Kit> get(ResourceLocation id) {
        return Optional.ofNullable(kits.get(id));
    }

    /** Copie du manifeste d'un kit chargé. */
    public Optional<JsonObject> source(ResourceLocation id) {
        JsonObject json = sources.get(id);
        return json == null ? Optional.empty() : Optional.of(json.deepCopy());
    }

    /**
     * Remplace un kit sans attendre un rechargement des datapacks (éditeur de salles) : la
     * génération suivante l'utilise. Le prochain rechargement relit les fichiers.
     */
    public synchronized void replace(ResourceLocation id, Kit kit, JsonObject manifest) {
        Map<ResourceLocation, Kit> nextKits = new TreeMap<>(kits);
        nextKits.put(id, kit);
        Map<ResourceLocation, JsonObject> nextSources = new HashMap<>(sources);
        nextSources.put(id, manifest.deepCopy());
        kits = nextKits;
        sources = nextSources;
    }

    public Set<ResourceLocation> ids() {
        return kits.keySet();
    }
}
