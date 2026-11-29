package com.arcadia.dungeon.kit;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.KitParser;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** Kits chargés depuis les datapacks : {@code data/<namespace>/dungeon_kit/<nom>.json}. */
public final class KitRegistry extends SimpleJsonResourceReloadListener {

    private volatile Map<ResourceLocation, Kit> kits = Map.of();

    public KitRegistry() {
        super(new Gson(), "dungeon_kit");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Kit> loaded = new TreeMap<>();
        files.forEach((id, json) -> {
            try {
                loaded.put(id, KitParser.parse(json.toString()));
            } catch (KitException e) {
                ArcadiaDungeon.LOGGER.error("Kit {} ignoré : {}", id, e.getMessage());
            }
        });
        kits = loaded;
        ArcadiaDungeon.LOGGER.info("{} kit(s) de donjon chargé(s) : {}", loaded.size(), loaded.keySet());
    }

    public Optional<Kit> get(ResourceLocation id) {
        return Optional.ofNullable(kits.get(id));
    }

    public Set<ResourceLocation> ids() {
        return kits.keySet();
    }
}
