package com.arcadia.dungeon.server;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Réglages d'un serveur public dans {@code arcadia_dungeon-server.toml} (sections {@code performance},
 * {@code commands}, {@code protection}, {@code compat}, {@code debug}). Les valeurs sont recopiées au chargement dans des champs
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
    private static ModConfigSpec.IntValue maxCustomValue;
    private static volatile int maxCustom = 8;
    private static ModConfigSpec.IntValue maxModelsMbValue;
    private static ModConfigSpec.BooleanValue faceUvValue;
    private static ModConfigSpec.EnumValue<CommandMode> commandModeValue;
    private static ModConfigSpec.ConfigValue<List<? extends String>> allowedValue;
    private static ModConfigSpec.BooleanValue protectValue;
    private static ModConfigSpec.ConfigValue<List<? extends String>> mobNamespacesValue;
    private static ModConfigSpec.BooleanValue debugCommandsValue;
    private static ModConfigSpec.BooleanValue debugLootValue;

    private static volatile int maxRuns = 8;
    private static volatile int queueSize = 16;
    private static volatile int buildBudgetMs = 3;
    private static volatile int cleanBudgetMs = 2;
    private static volatile int aiIntervalTicks = 2;
    private static volatile int fxRange = 64;
    private static volatile int maxEnemies = 48;
    private static volatile int maxPreviews = 8;
    private static volatile int maxModelsMb = 24;
    private static volatile boolean faceUv;
    private static volatile CommandMode commandMode = CommandMode.DENYLIST;
    private static volatile Set<String> allowed = Set.copyOf(DEFAULT_ALLOWED);
    private static volatile boolean protect = true;
    private static volatile Set<String> mobNamespaces = Set.of();
    private static volatile boolean debugCommands;
    private static volatile boolean debugLoot;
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
        maxCustomValue = builder.comment("Ennemis génériques (custom_enemy, définis en données) vivants au plus par"
                + " partie, boss compris ; ils comptent aussi dans maxLiveEnemiesPerRun.")
                .defineInRange("maxLiveCustomEnemiesPerRun", 8, 1, 64);
        maxPreviewsValue = builder.comment("Essais de vagues de l'éditeur en même temps au plus.")
                .defineInRange("maxSpawnPreviews", 8, 1, 64);
        maxModelsMbValue = builder.comment("Mémoire (Mio) au plus pour tous les modèles et clips d'animation publiés"
                + " par l'Atelier ; au-delà, une publication est refusée. Tout est renvoyé à chaque connexion.")
                .defineInRange("maxPublishedModelsMb", 24, 1, 256);
        faceUvValue = builder.comment("Accepte la publication de modèles en UV par face. Leur rendu passe par un accès"
                + " interne au jeu que les mods d'optimisation du rendu des entités (Sodium, Embeddium) peuvent"
                + " ignorer : les textures seraient fausses chez leurs joueurs. À n'activer qu'après essai avec le"
                + " pack de mods du serveur ; sinon, garder les modèles en UV boîte.")
                .define("allowFaceUvModels", false);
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
        builder.push("debug");
        debugCommandsValue = builder.comment("Commandes de débogage /arcadia_dungeon debug (téléportation dans une salle,"
                + " apparition d'ennemis, intro, phase et mort du boss, état) pour qui a la permission"
                + " arcadia_dungeon.debug. Elles faussent une partie : à laisser éteint sur un serveur de production."
                + " Les joueurs connectés voient le changement à leur reconnexion.")
                .define("debugCommands", false);
        debugLootValue = builder.comment("Faux (par défaut) : un ennemi apparu par /arcadia_dungeon debug spawn ne donne"
                + " ni butin ni progression de quête, et une partie dont le boss a été tué par /arcadia_dungeon debug"
                + " boss kill finit en victoire sans butin, expérience, record ni quête. Vrai : butin et progression"
                + " réels (pour essayer le butin en développement).")
                .define("debugLoot", false);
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
        maxCustom = maxCustomValue.get();
        maxModelsMb = maxModelsMbValue.get();
        faceUv = faceUvValue.get();
        commandMode = commandModeValue.get();
        allowed = lower(allowedValue.get());
        protect = protectValue.get();
        mobNamespaces = lower(mobNamespacesValue.get());
        debugCommands = debugCommandsValue.get();
        debugLoot = debugLootValue.get();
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

    /** Ennemis génériques vivants au plus par partie. */
    public static int maxLiveCustomEnemiesPerRun() {
        return maxCustom;
    }

    public static int maxSpawnPreviews() {
        return maxPreviews;
    }

    /** Vrai si un modèle en UV par face peut être publié (rendu non garanti avec les mods d'optimisation). */
    public static boolean allowFaceUvModels() {
        return faceUv;
    }

    /** Octets au plus pour tous les modèles et clips publiés par l'Atelier. */
    public static long maxPublishedModelBytes() {
        return maxModelsMb * 1024L * 1024L;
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

    /** Commandes {@code /arcadia_dungeon debug} permises (éteint par défaut). */
    public static boolean debugCommands() {
        return debugCommands;
    }

    /** Butin et progression réels pour ce que les commandes de débogage forcent (éteint par défaut). */
    public static boolean debugLoot() {
        return debugLoot;
    }

    // ---------------------------------------------------------------- tests

    /** GameTests : butin des commandes de débogage. */
    public static void testDebugLoot(boolean value) {
        debugLoot = value;
    }

    /** GameTests et auto-test : commandes de débogage allumées ou éteintes. */
    public static void testDebugCommands(boolean value) {
        debugCommands = value;
    }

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
