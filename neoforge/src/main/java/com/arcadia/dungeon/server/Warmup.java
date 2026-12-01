package com.arcadia.dungeon.server;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.world.Planner;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Préchauffage après le démarrage du serveur, hors du chemin des joueurs : la première partie ne paie plus le
 * chargement des classes du mod, des gabarits des pièces ni le premier tirage de butin (47 ms mesurés au premier
 * départ d'une partie, 30 à 40 ms à la première pose d'un lieu ou d'un donjon).
 * <ul>
 *     <li>hors du thread serveur ({@link Planner}, fil de faible priorité) : chargement sans initialisation des classes
 *     du mod et des types de leurs signatures (lecture et transformation, sans code exécuté), puis des gabarits des
 *     pièces et du lieu central, comme le jeu le fait de ses propres fils de génération ;</li>
 *     <li>sur le thread serveur ensuite, un pas par tick : initialisation des classes du mod (2 ms par tick), un tirage
 *     de butin jeté (table de coffre vanilla sans carte), une entité du mod de chaque type créée et jetée.</li>
 * </ul>
 * Rien n'est écrit dans le monde ; l'échec d'un pas est seulement noté.
 */
public final class Warmup {

    /** Un pas : {@code work} rend vrai quand il est fini (sinon il reprend au tick suivant). */
    private record Step(String name, java.util.function.BooleanSupplier work) {}

    /** Temps par tick de l'initialisation étalée des classes. */
    private static final long CLASS_BUDGET = 2_000_000L;

    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();
    /** Au-delà, un pas est noté dans le journal. */
    private static final long SLOW_STEP = 10_000_000L;
    private static long serverNanos;
    private static long worstStep;
    private static int epoch;

    private Warmup() {}

    /**
     * Branche le préchauffage : démarrage, un pas par tick, gabarits rechargés après {@code /reload}, arrêt.
     *
     * @param structures gabarits à charger, demandés sur le thread serveur
     */
    public static void register(net.neoforged.bus.api.IEventBus bus,
                                java.util.function.Supplier<Collection<String>> structures) {
        bus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) ->
                start(event.getServer(), structures.get()));
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) -> tick());
        bus.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) {
                templates(event.getPlayerList().getServer(), structures.get());
            }
        });
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> clear());
    }

    /**
     * Démarrage du serveur (« Done ») : classes puis gabarits hors du thread, pas étalés ensuite.
     *
     * @param structures gabarits à charger ({@code namespace:chemin}), lus sur le thread serveur
     */
    public static void start(MinecraftServer server, Collection<String> structures) {
        int current = ++epoch;
        List<String> ids = List.copyOf(structures);
        Planner.compute(() -> {
            long t0 = System.nanoTime();
            List<Class<?>> classes = loadClasses();
            long t1 = System.nanoTime();
            int templates = loadTemplates(server, ids);
            ArcadiaDungeon.LOGGER.info("Préchauffage hors du thread serveur : {} classes en {} ms, {} gabarits en {} ms",
                    classes.size(), (t1 - t0) / 1_000_000, templates, (System.nanoTime() - t1) / 1_000_000);
            return classes;
        }, (classes, error) -> {
            if (error != null) {
                ArcadiaDungeon.LOGGER.warn("Préchauffage hors du thread serveur interrompu", error);
            }
            server.execute(() -> {
                if (current == epoch) {
                    queueServerSteps(server, classes == null ? List.of() : classes);
                }
            });
        });
    }

    /** Après un rechargement des datapacks : le cache des gabarits du jeu est vidé, il est rechargé hors du thread. */
    public static void templates(MinecraftServer server, Collection<String> structures) {
        List<String> ids = List.copyOf(structures);
        Planner.compute(() -> loadTemplates(server, ids), (count, error) -> {
            if (error != null) {
                ArcadiaDungeon.LOGGER.warn("Gabarits non préchargés", error);
            }
        });
    }

    /** Un pas par tick (thread serveur) ; un pas long (classes) reprend au tick suivant. */
    public static void tick() {
        Step step = STEPS.peek();
        if (step == null) {
            return;
        }
        int probe = Probe.enter(Probe.Site.WARMUP);
        long t0 = System.nanoTime();
        boolean done = true;
        try {
            done = step.work().getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            ArcadiaDungeon.LOGGER.debug("Pas de préchauffage ignoré", e);
        } finally {
            Probe.exit(probe);
        }
        if (done) {
            STEPS.poll();
        }
        long spent = System.nanoTime() - t0;
        if (spent > SLOW_STEP) {
            ArcadiaDungeon.LOGGER.info("Préchauffage : {} en {} ms", step.name(), spent / 1_000_000);
        }
        serverNanos += spent;
        worstStep = Math.max(worstStep, spent);
        if (STEPS.isEmpty()) {
            ArcadiaDungeon.LOGGER.info("Préchauffage sur le thread serveur fini : {} ms en tout, pire pas {} ms",
                    serverNanos / 1_000_000, worstStep / 1_000_000);
        }
    }

    /** Arrêt du serveur : rien n'est gardé. */
    public static void clear() {
        epoch++;
        STEPS.clear();
        serverNanos = 0;
        worstStep = 0;
    }

    /** Vrai tant que des pas restent à faire (tests). */
    public static boolean pending() {
        return !STEPS.isEmpty();
    }

    // ---------------------------------------------------------------- hors du thread serveur

    /**
     * Classes du mod chargées sans être initialisées (aucun code du mod n'est exécuté ici), avec les types de leurs
     * champs et signatures (classes du jeu qu'elles utilisent).
     */
    private static List<Class<?>> loadClasses() {
        IModFileInfo file = ModList.get().getModFileById(ArcadiaDungeon.MOD_ID);
        List<Class<?>> loaded = new ArrayList<>();
        if (file == null) {
            return loaded;
        }
        ClassLoader loader = ArcadiaDungeon.class.getClassLoader();
        for (var data : file.getFile().getScanResult().getClasses()) {
            String name = data.clazz().getClassName();
            if (!wanted(name)) {
                continue;
            }
            try {
                Class<?> type = Class.forName(name, false, loader);
                loaded.add(type);
                type.getDeclaredFields();
                type.getDeclaredMethods();
                type.getDeclaredConstructors();
            } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
                // Classe d'un autre côté (client) ou d'une dépendance absente : elle ne servira pas ici.
            }
        }
        return loaded;
    }

    /** Classes du serveur seulement : ni client, ni mixins, ni intégrations facultatives. */
    static boolean wanted(String name) {
        return name.startsWith("com.arcadia.dungeon.") && !name.contains(".client.") && !name.contains(".mixin.")
                && !name.contains(".integration.") && !name.contains(".selftest.") && !name.contains(".gametest.")
                && !name.endsWith("package-info");
    }

    private static int loadTemplates(MinecraftServer server, List<String> ids) {
        int loaded = 0;
        for (String id : ids) {
            ResourceLocation location = ResourceLocation.tryParse(id);
            if (location != null && server.getStructureManager().get(location).isPresent()) {
                loaded++;
            }
        }
        return loaded;
    }

    // ---------------------------------------------------------------- sur le thread serveur

    private static void queueServerSteps(MinecraftServer server, List<Class<?>> classes) {
        // Initialisation des classes (blocs static) sur le thread serveur, quelques-unes par tick dans le budget.
        int[] next = {0};
        STEPS.add(new Step("initialisation des classes", () -> {
            long end = System.nanoTime() + CLASS_BUDGET;
            while (next[0] < classes.size() && System.nanoTime() < end) {
                Class<?> type = classes.get(next[0]++);
                try {
                    Class.forName(type.getName(), true, type.getClassLoader());
                } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
                    // Échouerait de même au premier usage : rien à faire de plus ici.
                }
            }
            return next[0] >= classes.size();
        }));
        STEPS.add(new Step("tirage de butin", () -> {
            rollLoot(server);
            return true;
        }));
        List<EntityType<?>> types = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals(ArcadiaDungeon.MOD_ID)) {
                types.add(type);
            }
        }
        for (EntityType<?> type : types) {
            // Créée puis oubliée : jamais ajoutée au monde (constructeur, attributs, buts de l'IA chargés).
            STEPS.add(new Step("entité " + BuiltInRegistries.ENTITY_TYPE.getKey(type), () -> {
                type.create(server.overworld());
                return true;
            }));
        }
    }

    /** Tirage jeté dans une table de coffre vanilla sans carte au trésor (aucune recherche de structure). */
    private static void rollLoot(MinecraftServer server) {
        ServerLevel level = server.overworld();
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .create(LootContextParamSets.CHEST);
        server.reloadableRegistries().getLootTable(BuiltInLootTables.SIMPLE_DUNGEON).getRandomItems(params, 0L);
    }
}
