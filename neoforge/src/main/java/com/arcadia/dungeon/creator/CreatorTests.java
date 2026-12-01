package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.RewardDefinition;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Parties test du Créateur : une vraie partie (ennemis, pièges, boss) sur une définition hors du registre, sans
 * récompense, que l'opérateur lance en un clic et quitte par « retour à l'éditeur », qui le ramène à la position
 * exacte d'où il l'a lancée. La fin de la partie, quelle qu'elle soit, nettoie l'instance (nettoyage des parties).
 */
final class CreatorTests implements RunListener {

    static final String PREFIX = "arcadia_dungeon:creator_test/";
    /** Joueurs emmenés autour de l'opérateur, en blocs. */
    static final double NEARBY = 24;

    /** Partie test d'un opérateur : son donjon et sa position d'édition. */
    record Test(String dungeonId, String template, ResourceKey<Level> level, double x, double y, double z,
                float yaw, float pitch) {}

    private final RunManager runs;
    private final Runnable changed;
    private final Map<UUID, Test> tests = new ConcurrentHashMap<>();

    CreatorTests(RunManager runs, Runnable changed) {
        this.runs = runs;
        this.changed = changed;
    }

    boolean testing(UUID player) {
        return tests.containsKey(player);
    }

    /** Modèles des parties test en cours, par identifiant de donjon (butin du modèle). */
    Map<String, String> templates() {
        Map<String, String> out = new java.util.HashMap<>();
        tests.values().forEach(t -> out.put(t.dungeonId(), t.template()));
        return out;
    }

    /** @return {@code null} si la partie est lancée, sinon la clé de la raison */
    String start(ServerPlayer op, DungeonDefinition template, CreatorSpec spec, long seed, boolean nearby) {
        if (tests.containsKey(op.getUUID()) || runs.runOf(op.getUUID()).isPresent()) {
            return "arcadia_dungeon.creator.already_testing";
        }
        if (op.level().getDifficulty() == Difficulty.PEACEFUL) {
            return "arcadia_dungeon.creator.peaceful";
        }
        String id = PREFIX + op.getUUID().toString().substring(0, 8);
        DungeonDefinition definition = copy(template, id, "arcadia_dungeon.creator.test_name",
                spec.kit(), new RewardDefinition(0, 0, 0, 0, List.of()));
        CreatorLayouts.put(id, spec);
        tests.put(op.getUUID(), new Test(id, template.id(), op.level().dimension(), op.getX(), op.getY(), op.getZ(),
                op.getYRot(), op.getXRot()));
        changed.run();
        RunAnswer created = runs.create(op, definition, seed);
        if (created == RunAnswer.NO_CLASS && selectFirstClass(op)) {
            created = runs.create(op, definition, seed);
        }
        if (!created.ok()) {
            forget(op.getUUID());
            return answerKey(created);
        }
        if (nearby) {
            for (ServerPlayer other : op.serverLevel().players()) {
                if (other != op && other.distanceTo(op) <= NEARBY && runs.runOf(other.getUUID()).isEmpty()) {
                    runs.join(other, op.getUUID());
                }
            }
        }
        RunAnswer started = runs.start(op);
        if (!started.ok()) {
            runs.stop(op.getUUID());
            forget(op.getUUID());
            return answerKey(started);
        }
        return null;
    }

    /**
     * Fin de la partie test : arrêtée pour tous si l'opérateur l'a lancée (instance nettoyée), puis l'opérateur revient
     * à sa position d'édition.
     *
     * @return {@code null} si le retour a eu lieu, sinon la clé de la raison
     */
    String back(ServerPlayer op) {
        Test test = tests.get(op.getUUID());
        if (test == null) {
            return "arcadia_dungeon.creator.not_testing";
        }
        Optional<RunInstance> run = runs.runOf(op.getUUID());
        if (run.isPresent()) {
            if (op.getUUID().equals(run.get().run().host())) {
                runs.stop(op.getUUID());
            } else {
                runs.leave(op, LeaveReason.QUIT);
            }
        }
        forget(op.getUUID());
        ServerLevel level = op.server.getLevel(test.level());
        if (level != null) {
            runs.teleport(op, level, test.x(), test.y(), test.z(), test.yaw(), test.pitch());
        }
        return null;
    }

    void onLogout(UUID player) {
        forget(player);
    }

    void clear() {
        tests.values().forEach(t -> CreatorLayouts.remove(t.dungeonId()));
        tests.clear();
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        String id = run.definition().id();
        if (!id.startsWith(PREFIX)) {
            return;
        }
        // La position d'édition est gardée jusqu'au retour : seul le plan est oublié avec la partie.
        tests.values().stream().filter(t -> t.dungeonId().equals(id)).findFirst()
                .ifPresent(t -> ArcadiaDungeon.LOGGER.info("Créateur : partie test finie ({})", id));
    }

    private void forget(UUID player) {
        Test test = tests.remove(player);
        if (test != null) {
            CreatorLayouts.remove(test.dungeonId());
            changed.run();
        }
    }

    private boolean selectFirstClass(ServerPlayer op) {
        List<ClassDefinition> classes = runs.classes().all();
        return !classes.isEmpty() && runs.selectClass(op, classes.getFirst().id()).ok();
    }

    /** Copie d'un donjon modèle sous un autre identifiant, nom, kit et récompenses. */
    static DungeonDefinition copy(DungeonDefinition t, String id, String name, String kit, RewardDefinition rewards) {
        return new DungeonDefinition(id, name, t.descriptionKey(), kit, t.players(), t.lives(),
                t.respawnDelayTicks(), t.maxDurationTicks(), t.blockedCommands(), t.mobGroups(), t.perExtraPlayer(),
                t.perDepth(), t.boss(), rewards == null ? t.rewards() : rewards, t.difficulty(),
                // le plan vient du Créateur : nombre de salles du kit ; un donjon créé est toujours proposé
                com.arcadia.dungeon.core.dungeon.RoomLimits.KIT, true);
    }

    private static String answerKey(RunAnswer answer) {
        return ArcadiaDungeon.MOD_ID + ".run.answer." + answer.name().toLowerCase(java.util.Locale.ROOT);
    }
}
