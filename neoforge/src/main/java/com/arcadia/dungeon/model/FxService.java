package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.ChangeLog;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.net.AnimSync;
import com.arcadia.dungeon.net.FxResult;
import com.arcadia.dungeon.net.FxSync;
import com.arcadia.dungeon.net.FxUpload;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntConsumer;

/**
 * Publication des effets en données, côté serveur : le pendant de {@link AnimService} pour les effets, dont il
 * reprend la permission ({@code arcadia_dungeon.models.edit}, celle de l'Atelier), le limiteur, l'envoi étalé, le
 * manifeste et les destinataires de {@link ModelService}. L'effet recollé est vérifié hors du thread serveur
 * ({@link FxStore#check}), gardé, noté dans l'historique d'administration (genre {@value #HISTORY_KIND}), puis
 * envoyé à tous. {@link #play} le fait jouer autour d'un joueur. Tout l'état vit sur le thread serveur.
 */
public final class FxService {

    public static final String HISTORY_KIND = "fx";
    /** Distance à laquelle un effet joué par la commande est envoyé. */
    public static final double PLAY_RANGE = 64;

    private record Session(String id, AnimSync.Assembly assembly, long deadline) {}

    /** Morceau à envoyer, découpé au dernier moment ; {@code entry} nul : retrait. */
    private record Pending(String id, FxStore.Entry entry, int index) {}

    private final ModelService models;
    private final PacketGuard guard = new PacketGuard("fx", 1, ModelService.UPLOAD_BURST);
    private final Map<UUID, Session> uploads = new HashMap<>();
    private final Set<UUID> checking = new HashSet<>();
    private final Map<UUID, ArrayDeque<Pending>> outgoing = new HashMap<>();
    private int changes;
    private int generation;
    private int epoch;

    FxService(ModelService models) {
        this.models = models;
    }

    void stop() {
        epoch++;
        generation++;
        uploads.clear();
        checking.clear();
        outgoing.clear();
        guard.clear();
        FxStore.clear();
    }

    /** Relit les effets du dossier du monde hors du thread serveur, puis remplace la mémoire et resynchronise. */
    public void reload(MinecraftServer server, IntConsumer done) {
        int asked = ++generation;
        Path dir = FxStore.dir(server);
        int seen = changes;
        CompletableFuture.supplyAsync(() -> {
            DeferredFiles.flush();
            return FxStore.read(dir);
        }, Util.ioPool()).whenCompleteAsync((loaded, error) -> {
            if (asked != generation) {
                return;
            }
            if (error == null && seen != changes) {
                reload(server, done);
                return;
            }
            if (error != null) {
                ArcadiaDungeon.LOGGER.error("fx event=load_failed : {}", error.toString());
                if (done != null) {
                    done.accept(-1);
                }
                return;
            }
            List<String> gone = FxStore.replace(loaded);
            for (ServerPlayer player : models.recipients(server)) {
                for (String id : gone) {
                    queue(player, id, null);
                }
                if (models.eager(player)) {
                    syncAll(player);
                } else {
                    models.sendManifest(player);
                }
            }
            if (!loaded.isEmpty()) {
                ArcadiaDungeon.LOGGER.info("fx event=loaded count={}", loaded.size());
            }
            if (done != null) {
                done.accept(loaded.size());
            }
        }, server);
    }

    void onLogout(UUID player) {
        uploads.remove(player);
        checking.remove(player);
        outgoing.remove(player);
        guard.forget(player);
    }

    // ---------------------------------------------------------------- réception

    public void onUpload(ServerPlayer player, FxUpload message) {
        MinecraftServer server = player.server;
        UUID uuid = player.getUUID();
        long now = server.getTickCount();
        PacketGuard.Verdict verdict = guard.check(player, models.mayEdit());
        String id = message.id();
        if (verdict != PacketGuard.Verdict.PASS) {
            Session dropped = uploads.remove(uuid);
            if (dropped != null && verdict == PacketGuard.Verdict.LIMITED && FxEffectLimits.validEntry(id)) {
                models.send(player, new FxResult(id, false, Problem.of("upload_interrupted")));
            }
            return;
        }
        boolean reset = message.total() == 0;
        if (!FxEffectLimits.validEntry(id)) {
            guard.denied(player, now);
            uploads.remove(uuid);
            models.send(player, new FxResult(id, reset, Problem.of("fx_id", FxEffectLimits.MAX_ID)));
            return;
        }
        String by = player.getGameProfile().getName();
        if (reset) {
            uploads.remove(uuid);
            boolean removed = reset(server, by, id);
            models.send(player, new FxResult(id, true, removed ? "" : Problem.of("fx_not_published", id)));
            return;
        }
        Session session = uploads.get(uuid);
        if (session == null || !session.id().equals(id) || message.index() == 0 || now > session.deadline()
                || !session.assembly().matches(message.total())) {
            if (message.index() != 0) {
                Session late = uploads.remove(uuid);
                if (late != null && late.id().equals(id) && now > late.deadline()) {
                    models.send(player, new FxResult(id, false, Problem.of("upload_expired")));
                }
                return;
            }
            session = new Session(id, new AnimSync.Assembly(message.total()), now + ModelService.UPLOAD_TIMEOUT);
            uploads.put(uuid, session);
        }
        if (!session.assembly().add(message.index(), message.data())) {
            uploads.remove(uuid);
            models.send(player, new FxResult(id, false, Problem.of("fx_size", FxEffectLimits.MAX_JSON_BYTES / 1024)));
            return;
        }
        if (!session.assembly().complete()) {
            return;
        }
        uploads.remove(uuid);
        byte[] json = session.assembly().finish();
        if (!checking.add(uuid)) {
            models.send(player, new FxResult(id, false, Problem.of("check_running")));
            return;
        }
        int asked = epoch;
        CompletableFuture.supplyAsync(() -> FxStore.check(id, json), Util.backgroundExecutor())
                .whenCompleteAsync((checked, error) -> {
                    if (asked != epoch) {
                        return;
                    }
                    checking.remove(uuid);
                    String problem = error != null ? Problem.of("check_failed") : checked;
                    if (problem.isEmpty()) {
                        problem = apply(server, by, id, json);
                    }
                    if (!problem.isEmpty()) {
                        ArcadiaDungeon.LOGGER.info("fx event=refused id={} by={} : {}", id, by, problem);
                    }
                    ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                    if (online == null && !player.hasDisconnected()) {
                        online = player;
                    }
                    if (online != null) {
                        models.send(online, new FxResult(id, false, problem));
                    }
                }, server);
    }

    // ---------------------------------------------------------------- actions (thread serveur)

    /** Publie un effet tout de suite (commande, tests) : vérifié sur le thread appelant. Rend le refus ou "". */
    public String publish(MinecraftServer server, String by, String id, byte[] json) {
        String checked = FxStore.check(id, json);
        return checked.isEmpty() ? apply(server, by, id, json) : checked;
    }

    private String apply(MinecraftServer server, String by, String id, byte[] json) {
        FxStore.Entry before = FxStore.get(id);
        if (before == null && FxStore.size() >= FxEffectLimits.MAX_PUBLISHED) {
            return Problem.of("fx_full", FxEffectLimits.MAX_PUBLISHED);
        }
        if (ModelService.overBudget(json.length, before == null ? 0 : before.json().length)) {
            return Problems.budget();
        }
        // Effets composés : cycles, profondeur, budget de l'arbre, effets lancés connus (thread serveur).
        String composed = FxStore.composition(id, json);
        if (!composed.isEmpty()) {
            return composed;
        }
        // Actions composées : effets nommés connus, crochet de liaison libre (thread serveur).
        if (FxEffectLimits.isAction(id)) {
            String action = com.arcadia.dungeon.skill.Actions.publishProblem(id, json);
            if (!action.isEmpty()) {
                return action;
            }
        }
        changes++;
        FxStore.Entry entry = FxStore.put(id, json, by);
        ChangeLog.note(HISTORY_KIND, id, "publish", by, describe(before), describe(entry));
        ArcadiaDungeon.LOGGER.info("fx event=published id={} by={} json={}", id, by, json.length);
        for (ServerPlayer player : models.recipients(server)) {
            queue(player, id, entry);
        }
        return "";
    }

    /** Retire un effet publié (l'effet livré revient s'il existe) ; faux s'il n'y en avait pas. */
    public boolean reset(MinecraftServer server, String by, String id) {
        FxStore.Entry before = FxStore.remove(id);
        if (before == null) {
            return false;
        }
        changes++;
        ChangeLog.note(HISTORY_KIND, id, "reset", by, describe(before), ModelService.DEFAULT);
        ArcadiaDungeon.LOGGER.info("fx event=reset id={} by={}", id, by);
        for (ServerPlayer player : models.recipients(server)) {
            queue(player, id, null);
        }
        return true;
    }

    private static String describe(FxStore.Entry entry) {
        return entry == null ? ModelService.DEFAULT : "json=" + entry.json().length;
    }

    /**
     * Joue un effet autour de {@code caster} : envoyé à lui et aux joueurs du même niveau à moins de
     * {@value #PLAY_RANGE} blocs. La phase porte la classe du lanceur (teinte). Rend le nombre de destinataires.
     */
    public int play(ServerPlayer caster, String id, String classId) {
        return play(caster, id, classId, 0, 0, 0);
    }

    /**
     * Joue l'effet avec un contexte d'action (rayon, portée en blocs, durée en ticks ; 0 : inconnu), bornés par
     * {@link SkillFx}. Rend le nombre de joueurs qui le reçoivent.
     */
    public int play(ServerPlayer caster, String id, String classId, float radius, float range, int duration) {
        SkillFx fx = new SkillFx(FxEffectLimits.effectId(id), FxEffectLimits.casterCode(classId), caster.getX(),
                caster.getY(), caster.getZ(), caster.getYRot(), ThreadLocalRandom.current().nextLong(),
                caster.getUUID(), caster.level().getGameTime(), radius, range, duration);
        int sent = 0;
        for (ServerPlayer viewer : models.recipients(caster.server)) {
            if (viewer == caster || viewer.level() == caster.level()
                    && viewer.distanceToSqr(caster) <= PLAY_RANGE * PLAY_RANGE) {
                models.send(viewer, fx);
                sent++;
            }
        }
        if (!models.recipients(caster.server).contains(caster)) {
            models.send(caster, fx);
            sent++;
        }
        return sent;
    }

    /**
     * Joue l'effet en données {@code id} en un point (actions composées) : envoyé aux joueurs du niveau à moins de
     * {@value #PLAY_RANGE} blocs du point, avec le contexte borné par {@link SkillFx}. Rend le nombre d'envois.
     */
    public int playAt(net.minecraft.server.level.ServerLevel level, String id, double x, double y, double z, float yaw,
                      UUID caster, float radius, float range, int duration) {
        return playAt(level, id, x, y, z, yaw, caster, radius, range, duration, null);
    }

    /** Comme ci-dessus, avec le point visé ({@code null} : aucun) suivi par les trajectoires côté client. */
    public int playAt(net.minecraft.server.level.ServerLevel level, String id, double x, double y, double z, float yaw,
                      UUID caster, float radius, float range, int duration, net.minecraft.world.phys.Vec3 target) {
        SkillFx fx = new SkillFx(FxEffectLimits.effectId(id), 0, x, y, z, yaw,
                ThreadLocalRandom.current().nextLong(), caster, level.getGameTime(), radius, range, duration);
        if (target != null) {
            fx = fx.withTarget(target.x, target.y, target.z);
        }
        java.util.function.Consumer<SkillFx> probe = playProbe;
        if (probe != null) {
            probe.accept(fx);
        }
        int sent = 0;
        for (ServerPlayer viewer : models.recipients(level.getServer())) {
            if (viewer.level() == level && viewer.distanceToSqr(x, y, z) <= PLAY_RANGE * PLAY_RANGE) {
                models.send(viewer, fx);
                sent++;
            }
        }
        return sent;
    }

    /** Réservé aux tests : reçoit chaque {@link SkillFx} de {@link #playAt}, avant l'envoi. */
    public static volatile java.util.function.Consumer<SkillFx> playProbe;

    // ---------------------------------------------------------------- envoi étalé

    /** Effet demandé par un client après un manifeste ; inconnu ou retiré entre-temps : ignoré. */
    void want(ServerPlayer player, String id) {
        FxStore.Entry entry = FxStore.get(id);
        if (entry != null) {
            queue(player, id, entry);
        }
    }

    void syncAll(ServerPlayer player) {
        for (FxStore.Entry entry : FxStore.all()) {
            queue(player, entry.id(), entry);
        }
    }

    private void queue(ServerPlayer player, String id, FxStore.Entry entry) {
        ArrayDeque<Pending> queue = outgoing.computeIfAbsent(player.getUUID(), key -> new ArrayDeque<>());
        queue.removeIf(chunk -> chunk.id().equals(id));
        int total = entry == null ? 1 : entry.chunkCount();
        for (int i = 0; i < total; i++) {
            queue.add(new Pending(id, entry, i));
        }
    }

    void tick(MinecraftServer server) {
        if (!uploads.isEmpty() && server.getTickCount() % 100 == 0) {
            long now = server.getTickCount();
            uploads.values().removeIf(session -> now > session.deadline());
        }
        if (outgoing.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, ArrayDeque<Pending>>> it = outgoing.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ArrayDeque<Pending>> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                player = models.offline(entry.getKey());
            }
            if (player == null) {
                it.remove();
                continue;
            }
            ArrayDeque<Pending> queue = entry.getValue();
            for (int n = 0; n < ModelService.CHUNKS_PER_TICK && !queue.isEmpty(); n++) {
                Pending next = queue.poll();
                models.send(player, next.entry() == null ? FxSync.removal(next.id())
                        : FxSync.piece(next.id(), next.entry().json(), next.entry().wire().packed(), next.index()));
            }
            if (queue.isEmpty()) {
                it.remove();
            }
        }
    }

    /** Tests : morceaux d'effets en attente pour ce joueur. */
    public int pending(UUID player) {
        ArrayDeque<Pending> queue = outgoing.get(player);
        return queue == null ? 0 : queue.size();
    }
}
