package com.arcadia.dungeon.server;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Réglages d'un serveur public dans {@code arcadia_dungeon-server.toml} (sections {@code performance},
 * {@code commands}, {@code protection}, {@code compat}). Les valeurs sont recopiées au chargement dans des champs
 * {@code volatile} : la lecture ne coûte qu'un accès mémoire. Les défauts valent tant qu'aucun fichier n'est lu
 * (GameTests, démarrage).
 */
public final class ServerSettings {

    /** Mode du filtre des commandes en donjon. */
    public enum CommandMode {
        /** Seules les commandes du donjon ({@code blocked_commands}) sont refusées : comportement historique. */
        DENYLIST,
        /** Seules les commandes de {@code allowedCommands} passent (plus celles du mod pour les opérateurs). */
        ALLOWLIST
    }

    /** Commandes permises en mode liste blanche, par défaut : sortie du donjon, discussion, aide. */
    public static final List<String> DEFAULT_ALLOWED = List.of("arcadia_dungeon", "msg", "tell", "w", "r", "me",
            "teammsg", "tm", "list", "help");

    private static ModConfigSpec.IntValue maxRunsValue;
    private static ModConfigSpec.IntValue queueValue;
    private static ModConfigSpec.IntValue buildBudgetValue;
    private static ModConfigSpec.IntValue cleanBudgetValue;
    private static ModConfigSpec.IntValue aiIntervalValue;
    private static ModConfigSpec.IntValue fxRangeValue;
    private static ModConfigSpec.IntValue maxEnemiesValue;
    private static ModConfigSpec.IntValue maxPreviewsValue;
    private static ModConfigSpec.EnumValue<CommandMode> commandModeValue;
    private static ModConfigSpec.ConfigValue<List<? extends String>> allowedValue;
    private static ModConfigSpec.BooleanValue protectValue;
    private static ModConfigSpec.ConfigValue<List<? extends String>> mobNamespacesValue;

    private static volatile int maxRuns = 8;
    private static volatile int queueSize = 16;
    private static volatile int buildBudgetMs = 3;
    private static volatile int cleanBudgetMs = 2;
    private static volatile int aiIntervalTicks = 2;
    private static volatile int fxRange = 64;
    private static volatile int maxEnemies = 48;
    private static volatile int maxPreviews = 8;
    private static volatile CommandMode commandMode = CommandMode.DENYLIST;
    private static volatile Set<String> allowed = Set.copyOf(DEFAULT_ALLOWED);
    private static volatile boolean protect = true;
    private static volatile Set<String> mobNamespaces = Set.of();
    /** GameTests : plafond imposé ({@code -1} : aucun). */
    private static volatile int testMaxRuns = -1;

    private ServerSettings() {}

    /** Appelé pendant la construction de la spécification serveur commune. */
    public static void define(ModConfigSpec.Builder builder) {
        builder.push("performance");
        maxRunsValue = builder.comment("Parties lancées en même temps au plus (construction, compte à rebours, jeu) ;"
                + " au-delà, le groupe attend dans une file.").defineInRange("maxConcurrentRuns", 8, 1, 256);
        queueValue = builder.comment("Groupes en attente au plus quand toutes les parties sont prises ; au-delà, refus.")
                .defineInRange("runQueueSize", 16, 0, 256);
        buildBudgetValue = builder.comment("Temps (millisecondes) donné à la construction d'un donjon par tick serveur.")
                .defineInRange("buildBudgetMs", 3, 1, 50);
        cleanBudgetValue = builder.comment("Temps (millisecondes) donné au nettoyage des instances par tick serveur.")
                .defineInRange("cleanBudgetMs", 2, 1, 50);
        aiIntervalValue = builder.comment("Ticks entre deux décisions de l'IA des ennemis du mod (1 : chaque tick).")
                .defineInRange("aiIntervalTicks", 2, 1, 20);
        fxRangeValue = builder.comment("Distance (blocs) d'envoi des effets de compétence aux joueurs de la partie.")
                .defineInRange("fxRange", 64, 16, 256);
        maxEnemiesValue = builder.comment("Ennemis vivants au plus par partie (vagues et renforts compris).")
                .defineInRange("maxLiveEnemiesPerRun", 48, 4, 512);
        maxPreviewsValue = builder.comment("Essais de vagues de l'éditeur en même temps au plus.")
                .defineInRange("maxSpawnPreviews", 8, 1, 64);
        builder.pop();
        builder.push("commands");
        commandModeValue = builder.comment("Commandes des joueurs en donjon : DENYLIST refuse seulement les"
                        + " blocked_commands du donjon ; ALLOWLIST ne laisse passer que allowedCommands (conseillé avec"
                        + " beaucoup de mods). Les commandes du mod restent permises aux opérateurs.")
                .defineEnum("commandMode", CommandMode.DENYLIST);
        allowedValue = builder.comment("Racines de commande permises en mode ALLOWLIST (sans barre, en minuscules).")
                .defineListAllowEmpty("allowedCommands", DEFAULT_ALLOWED, () -> "help",
                        o -> o instanceof String s && !s.isBlank() && s.length() <= 64);
        builder.pop();
        builder.push("protection");
        protectValue = builder.comment("Protège les dimensions du mod (donjons, salle de la brume) : explosions,"
                + " griefing des mobs, fluides, pistons, blocs et outils, téléportations d'autres mods.")
                .define("protectDimensions", true);
        builder.pop();
        builder.push("compat");
        mobNamespacesValue = builder.comment("Mods (namespaces) dont les monstres sont acceptés dans les vagues, en plus"
                + " de minecraft et arcadia_dungeon.").defineListAllowEmpty("extraMobNamespaces", List.of(),
                () -> "examplemod", o -> o instanceof String s && !s.isBlank() && s.length() <= 64);
        builder.pop();
    }

    public static void load() {
        if (maxRunsValue == null) {
            return;
        }
        maxRuns = maxRunsValue.get();
        queueSize = queueValue.get();
        buildBudgetMs = buildBudgetValue.get();
        cleanBudgetMs = cleanBudgetValue.get();
        aiIntervalTicks = aiIntervalValue.get();
        fxRange = fxRangeValue.get();
        maxEnemies = maxEnemiesValue.get();
        maxPreviews = maxPreviewsValue.get();
        commandMode = commandModeValue.get();
        allowed = lower(allowedValue.get());
        protect = protectValue.get();
        mobNamespaces = lower(mobNamespacesValue.get());
    }

    private static Set<String> lower(List<? extends String> values) {
        return Set.copyOf(values.stream().map(s -> s.strip().toLowerCase(Locale.ROOT)).toList());
    }

    // ---------------------------------------------------------------- lecture

    /** Parties lancées en même temps au plus. */
    public static int maxConcurrentRuns() {
        int forced = testMaxRuns;
        return forced > 0 ? forced : maxRuns;
    }

    /** Vrai si un test impose son plafond de parties (sinon le serveur de GameTests n'en a pas). */
    public static boolean testCapSet() {
        return testMaxRuns > 0;
    }

    public static int runQueueSize() {
        return queueSize;
    }

    /** Budget de construction d'un donjon par tick, en millisecondes (lié par la construction). */
    public static int buildBudgetMs() {
        return buildBudgetMs;
    }

    /** Budget de nettoyage des instances par tick, en millisecondes. */
    public static int cleanBudgetMs() {
        return cleanBudgetMs;
    }

    /** Ticks entre deux décisions de l'IA des ennemis du mod. */
    public static int aiIntervalTicks() {
        return aiIntervalTicks;
    }

    /** Distance d'envoi des effets de compétence, en blocs. */
    public static int fxRange() {
        return fxRange;
    }

    public static int maxLiveEnemiesPerRun() {
        return maxEnemies;
    }

    public static int maxSpawnPreviews() {
        return maxPreviews;
    }

    public static CommandMode commandMode() {
        return commandMode;
    }

    /** Racines permises en mode liste blanche, en minuscules. */
    public static Set<String> allowedCommands() {
        return allowed;
    }

    public static boolean protectDimensions() {
        return protect;
    }

    /** Namespaces de monstres acceptés en plus de minecraft et du mod. */
    public static Set<String> extraMobNamespaces() {
        return mobNamespaces;
    }

    // ---------------------------------------------------------------- tests

    /** GameTests : plafond de parties ({@code -1} : celui du fichier ; le serveur de tests n'en a alors aucun). */
    public static void testMaxConcurrentRuns(int value) {
        testMaxRuns = value;
    }

    public static void testCommandMode(CommandMode mode, Set<String> roots) {
        commandMode = mode;
        allowed = roots == null ? Set.copyOf(DEFAULT_ALLOWED) : Set.copyOf(roots);
    }

    public static void testProtectDimensions(boolean value) {
        protect = value;
    }
}
