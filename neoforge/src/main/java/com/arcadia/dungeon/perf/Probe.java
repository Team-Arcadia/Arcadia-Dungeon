package com.arcadia.dungeon.perf;

import java.util.function.Consumer;

/**
 * Sonde de mesure du banc de charge ({@code -Pgametests=bench}) : temps et allocations du mod sur le thread serveur,
 * par point d'entrée. Éteinte par défaut ({@code -Darcadia_dungeon.probe=true} l'allume) : {@link #ON} est une
 * constante, {@link #enter} rend 0 et {@link #timed} rend l'écouteur tel quel, rien n'est compté ni alloué. Allumée,
 * elle ne compte que sur le thread donné par {@link #arm} ; temps et allocations sont exclusifs (un appel imbriqué
 * est retiré de son parent). Ne change jamais ce que fait le code mesuré.
 */
public final class Probe {

    /** Propriété système (pas une clé de traduction : écrite en deux morceaux pour le contrôle des traductions). */
    static final String PROPERTY = "arcadia_dungeon" + ".probe";
    public static final boolean ON = Boolean.getBoolean(PROPERTY);

    /** Sous-systèmes du rapport. */
    public enum Part {
        RUNS, BUILD, CLEANUP, COMBAT, ENEMY_AI, ENEMY_GOAL, MARKERS, FAMILIAR, SKILLS, QUESTS, SANCTUARY, MIST, NET,
        LOOT, OTHER, COMMAND
    }

    /** Points d'entrée mesurés, chacun rangé dans un sous-système. */
    public enum Site {
        BUILDER_TICK(Part.BUILD, "DungeonBuilder.tick (file WorldWork : pose, nettoyage, salles, tickets rendus)"),
        RUNS_TICK(Part.RUNS, "RunManager.tick (hors écouteurs)"),
        CLEANER_TICK(Part.CLEANUP, "InstanceCleaner.tick"),
        QUESTS_TICK(Part.QUESTS, "QuestService.tick"),
        CONTENT_TICK(Part.OTHER, "ContentService.tick"),
        TRAP_PREVIEWS(Part.MARKERS, "TrapPreviews.tick"),
        L_COMBAT(Part.COMBAT, "CombatTracker (écouteur de partie)"),
        L_MARKERS(Part.MARKERS, "MarkerService (écouteur de partie)"),
        L_SKILLS(Part.SKILLS, "SkillService (écouteur de partie)"),
        L_HUD(Part.NET, "HudSender (écouteur de partie)"),
        L_NET(Part.NET, "NetServer (écouteur de partie)"),
        L_QUESTS(Part.QUESTS, "QuestService (écouteur de partie)"),
        L_LOOT(Part.LOOT, "butin, coffres, économie (écouteurs de partie)"),
        L_OTHER(Part.OTHER, "autres écouteurs de partie"),
        FAMILIARS(Part.FAMILIAR, "Familiars.tick"),
        COMBAT_EVENT(Part.COMBAT, "CombatEvents (événements)"),
        COMBAT_LEFTOVERS(Part.COMBAT, "CombatTracker.tickLeftovers"),
        SKILL_EVENT(Part.SKILLS, "SkillEvents (événements)"),
        SKILL_TICK(Part.SKILLS, "SkillEvents (tick serveur)"),
        SPAWN_PREVIEWS(Part.MARKERS, "SpawnPreviews (tick et événements)"),
        MIST_TICK(Part.MIST, "MistTravel.tick"),
        MIST_EVENT(Part.MIST, "MistTravel (événements)"),
        SPELLLAB_TICK(Part.OTHER, "SpellLab.tick"),
        RUN_EVENT(Part.RUNS, "RunEvents (événements)"),
        QUEST_KILL(Part.QUESTS, "QuestService.onKill"),
        GEAR_EVENT(Part.LOOT, "GearEvents (événements)"),
        ENTITY_ENEMY(Part.ENEMY_AI, "tick des ennemis du mod (EnemyEntity, vanilla compris)"),
        ENEMY_GOAL(Part.ENEMY_GOAL, "EnemyCombatGoal.tick"),
        ENTITY_PROJECTILE(Part.ENEMY_AI, "tick des projectiles et zones (BoltEntity, HazardEntity)"),
        ENTITY_FAMILIAR(Part.FAMILIAR, "tick de FamiliarEntity (vanilla compris)"),
        ENTITY_TRAP(Part.MARKERS, "tick de TrapCoreEntity"),
        ENTITY_TURRET(Part.SKILLS, "tick de TurretEntity"),
        ENTITY_NPC(Part.SANCTUARY, "tick de SanctuaryNpc (vanilla compris)"),
        ENTITY_OTHER(Part.OTHER, "tick des autres entités du mod"),
        CMD_RUN(Part.COMMAND, "commande : partie (créer, rejoindre, lancer, arrêter)"),
        CMD_SANCTUARY_PLACE(Part.COMMAND, "commande : sanctuary place"),
        CMD_SANCTUARY_REBUILD(Part.COMMAND, "commande : sanctuary rebuild"),
        CMD_MIST_BUILD(Part.COMMAND, "MistHallBuilder.build"),
        BUILD_PREPARE(Part.BUILD, "RunApplier.planned : PreparedDungeon.prepare (gabarits ; plan calculé hors thread par Planner)"),
        BUILD_FORCE(Part.BUILD, "RunApplier.planned : InstanceChunks.hold (tickets asynchrones des chunks des pièces)"),
        RUN_ENTER(Part.RUNS, "démarrage de partie : isolation et téléportation d'un joueur (RunApplier.enterAll)"),
        RUN_FINISH(Part.RUNS, "fin de partie : restauration et récompenses d'un joueur (RunApplier.finish)"),
        WARMUP(Part.OTHER, "préchauffage après le démarrage (Warmup, un pas par tick)");

        public final Part part;
        public final String label;

        Site(Part part, String label) {
            this.part = part;
            this.label = label;
        }
    }

    private static final int PARTS = Part.values().length;
    private static final int SITES = Site.values().length;
    private static final int DEPTH = 64;
    private static final Site[] SITE_VALUES = Site.values();

    private static volatile Thread thread;
    private static final int[] stackSite = new int[DEPTH];
    private static final long[] stackStart = new long[DEPTH];
    private static final long[] stackChild = new long[DEPTH];
    private static final long[] stackAlloc = new long[DEPTH];
    private static final long[] stackChildAlloc = new long[DEPTH];
    private static int depth;

    private static final long[] tickNanos = new long[PARTS];
    private static final long[] tickAlloc = new long[PARTS];
    private static final long[] siteNanos = new long[SITES];
    private static final long[] siteCalls = new long[SITES];
    private static final long[] siteMax = new long[SITES];
    private static long topMax;
    private static int topSite = -1;
    private static int topOuter = -1;
    private static long tickTop;
    private static int tickTopSite = -1;
    /** Dans le blocage de premier niveau en cours : site au plus long temps exclusif (la cause). */
    private static int spanHeavy = -1;
    private static long spanHeavyNanos;

    private static final com.sun.management.ThreadMXBean MX = mx();

    private Probe() {}

    private static com.sun.management.ThreadMXBean mx() {
        if (!ON) {
            return null;
        }
        java.lang.management.ThreadMXBean bean = java.lang.management.ManagementFactory.getThreadMXBean();
        return bean instanceof com.sun.management.ThreadMXBean sun && sun.isThreadAllocatedMemorySupported() ? sun : null;
    }

    /** Thread compté (le thread serveur) ; null arrête la mesure. */
    public static void arm(Thread serverThread) {
        thread = serverThread;
        depth = 0;
    }

    /** @return jeton à rendre à {@link #exit} ; 0 si rien n'est compté */
    public static int enter(Site site) {
        if (!ON || Thread.currentThread() != thread || depth >= DEPTH) {
            return 0;
        }
        int d = depth++;
        if (d == 0) {
            spanHeavy = -1;
            spanHeavyNanos = 0;
        }
        stackSite[d] = site.ordinal();
        stackChild[d] = 0;
        stackChildAlloc[d] = 0;
        stackAlloc[d] = allocated();
        stackStart[d] = System.nanoTime();
        return d + 1;
    }

    public static void exit(int token) {
        if (token == 0 || Thread.currentThread() != thread) {
            return;
        }
        long now = System.nanoTime();
        long bytes = allocated();
        while (depth >= token) {
            int d = --depth;
            long spent = now - stackStart[d];
            long alloc = Math.max(0, bytes - stackAlloc[d]);
            int site = stackSite[d];
            int part = SITE_VALUES[site].part.ordinal();
            tickNanos[part] += Math.max(0, spent - stackChild[d]);
            tickAlloc[part] += Math.max(0, alloc - stackChildAlloc[d]);
            siteNanos[site] += Math.max(0, spent - stackChild[d]);
            siteCalls[site]++;
            siteMax[site] = Math.max(siteMax[site], spent);
            if (spent - stackChild[d] > spanHeavyNanos) {
                spanHeavyNanos = spent - stackChild[d];
                spanHeavy = site;
            }
            if (d > 0) {
                stackChild[d - 1] += spent;
                stackChildAlloc[d - 1] += alloc;
            } else {
                if (spent > topMax) {
                    topMax = spent;
                    topSite = spanHeavy;
                    topOuter = site;
                }
                if (spent > tickTop) {
                    tickTop = spent;
                    tickTopSite = spanHeavy;
                }
            }
        }
    }

    /** Écouteur mesuré quand la sonde est allumée ; l'écouteur lui-même sinon. */
    public static <E> Consumer<E> timed(Site site, Consumer<E> body) {
        if (!ON) {
            return body;
        }
        return event -> {
            int token = enter(site);
            try {
                body.accept(event);
            } finally {
                exit(token);
            }
        };
    }

    /** Site de mesure d'un écouteur de partie, d'après sa classe. */
    public static Site listenerSite(Object listener) {
        return switch (listener.getClass().getSimpleName()) {
            case "CombatTracker" -> Site.L_COMBAT;
            case "MarkerService" -> Site.L_MARKERS;
            case "SkillService" -> Site.L_SKILLS;
            case "HudSender" -> Site.L_HUD;
            case "NetServer" -> Site.L_NET;
            case "QuestService" -> Site.L_QUESTS;
            case "LootService", "ChestLootService", "ChestReveal", "EconomyService" -> Site.L_LOOT;
            default -> Site.L_OTHER;
        };
    }

    private static long allocated() {
        return MX == null ? 0 : MX.getCurrentThreadAllocatedBytes();
    }

    // ---------------------------------------------------------------- lecture (banc)

    /**
     * Copie le temps (ns) et les octets du tick écoulé par sous-système, puis les remet à zéro.
     *
     * @return la cause (site au plus long temps exclusif) du plus long blocage continu du tick (null si aucun),
     * blocage dont la durée est rendue par
     * {@link #lastTickBlock}
     */
    public static Site drainTick(long[] nanos, long[] bytes) {
        System.arraycopy(tickNanos, 0, nanos, 0, PARTS);
        System.arraycopy(tickAlloc, 0, bytes, 0, PARTS);
        java.util.Arrays.fill(tickNanos, 0);
        java.util.Arrays.fill(tickAlloc, 0);
        Site site = tickTopSite < 0 ? null : SITE_VALUES[tickTopSite];
        lastTickBlock = tickTop;
        tickTop = 0;
        tickTopSite = -1;
        return site;
    }

    private static long lastTickBlock;

    /** Plus long blocage continu (ns) du tick rendu par le dernier {@link #drainTick}. */
    public static long lastTickBlock() {
        return lastTickBlock;
    }

    public static long siteNanos(Site site) {
        return siteNanos[site.ordinal()];
    }

    public static long siteCalls(Site site) {
        return siteCalls[site.ordinal()];
    }

    /** Plus long appel du site (ns, appels imbriqués compris). */
    public static long siteMax(Site site) {
        return siteMax[site.ordinal()];
    }

    /** Plus long blocage continu du thread serveur par le mod (ns) depuis la dernière remise à zéro. */
    public static long longestBlock() {
        return topMax;
    }

    /** Cause du plus long blocage : le site au plus long temps exclusif dans ce blocage. */
    public static Site longestBlockSite() {
        return topSite < 0 ? null : SITE_VALUES[topSite];
    }

    /** Point d'entrée de premier niveau du plus long blocage. */
    public static Site longestBlockOuter() {
        return topOuter < 0 ? null : SITE_VALUES[topOuter];
    }

    public static void resetSites() {
        java.util.Arrays.fill(siteNanos, 0);
        java.util.Arrays.fill(siteCalls, 0);
        java.util.Arrays.fill(siteMax, 0);
        topMax = 0;
        topSite = -1;
        topOuter = -1;
    }
}
