package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableRoller;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.LootTable;
import com.arcadia.dungeon.net.LootAdminState;
import net.minecraft.Util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Simulateur de butin hors du thread serveur. Les entrées (table, modèles de pièces) sont copiées sur le thread
 * serveur ; le tirage, pur, tourne sur l'exécuteur de fond ; le résultat revient par {@code server.execute}. Une
 * simulation à la fois par opérateur ; résultats gardés ({@value #CACHE} au plus) tant que les tables et les modèles
 * ne changent pas : la même demande ne recalcule rien.
 */
public final class LootSimulator {

    public static final int CACHE = 32;

    /** Demande : mêmes paramètres et mêmes données ⇒ même résultat gardé. */
    record Key(String id, String json, int style, int depth, int players, String dungeon, int count,
               Object tables, Object bases, Object overrides) {}

    private final Map<Key, LootAdminState.Simulation> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, LootAdminState.Simulation> eldest) {
            return size() > CACHE;
        }
    };
    private final Set<UUID> running = ConcurrentHashMap.newKeySet();
    private volatile int computed;

    /** Résultat déjà calculé, ou {@code null}. Thread serveur. */
    LootAdminState.Simulation cached(Key key) {
        return cache.get(key);
    }

    boolean busy(UUID player) {
        return running.contains(player);
    }

    /** Nombre de simulations réellement calculées (tests). */
    public int computed() {
        return computed;
    }

    public int cacheSize() {
        return cache.size();
    }

    void clear() {
        cache.clear();
        running.clear();
    }

    /**
     * Lance le calcul ailleurs ; {@code done} est rappelé sur le thread serveur (résultat mis en cache avant). Faux si
     * l'opérateur a déjà une simulation en cours.
     */
    boolean start(net.minecraft.server.MinecraftServer server, UUID player, Key key, ChestTable table,
                  LootTable dungeon, ChestTable.Context context, List<GearBase> bases,
                  Consumer<LootAdminState.Simulation> done) {
        if (!running.add(player)) {
            return false;
        }
        // Copies immuables prises sur le thread serveur.
        Map<String, GearBase> byId = new HashMap<>();
        Map<GearSlot, List<GearBase>> bySlot = new EnumMap<>(GearSlot.class);
        for (GearBase base : bases) {
            byId.put(base.id(), base);
            bySlot.computeIfAbsent(base.slot(), slot -> new ArrayList<>()).add(base);
        }
        bySlot.values().forEach(list -> list.sort(Comparator.comparing(GearBase::id)));
        long seed = System.nanoTime();
        CompletableFuture.supplyAsync(() -> {
            ChestTableRoller.Distribution d = ChestTableRoller.simulate(table, dungeon, context, key.count(), seed,
                    id -> Optional.ofNullable(byId.get(id)), slot -> bySlot.getOrDefault(slot, List.of()),
                    "arcadia_dungeon:guardian", 10);
            return LootAdminState.Simulation.of(key.id(), key.style(), key.depth(), key.players(), key.dungeon(), d);
        }, Util.backgroundExecutor()).whenComplete((simulation, error) -> server.execute(() -> {
            running.remove(player);
            if (error != null) {
                ArcadiaDungeon.LOGGER.error("loot_admin event=simulation_failed table={} : {}", key.id(),
                        error.getMessage());
                return;
            }
            computed++;
            cache.put(key, simulation);
            done.accept(simulation);
        }));
        return true;
    }
}
