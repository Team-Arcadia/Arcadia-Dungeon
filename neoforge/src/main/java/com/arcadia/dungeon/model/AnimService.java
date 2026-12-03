package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.ChangeLog;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.net.AnimSync;
import com.arcadia.dungeon.net.AnimUpload;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.PacketGuard;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

/**
 * Publication des clips d'animation de l'atelier, côté serveur : le pendant de {@link ModelService} pour les clips,
 * dont il reprend la permission, l'envoi et les destinataires. Un morceau reçu passe par la garde (limiteur d'un
 * morceau par tick et par joueur, puis permission {@code arcadia_dungeon.models.edit}) ; le clip recollé est vérifié
 * hors du thread serveur ({@link AnimStore#check}), gardé, noté dans l'historique d'administration (genre
 * {@value #HISTORY_KIND}), puis envoyé à tous. Les envois sont étalés : {@value ModelService#CHUNKS_PER_TICK}
 * morceaux par joueur et par tick au plus, à la connexion comme après une publication. Tout l'état vit sur le thread
 * serveur. La réponse au publieur est un {@link ModelResult} dont l'identifiant est celui du modèle.
 */
public final class AnimService {

    public static final String HISTORY_KIND = "anim";

    private record Session(String key, AnimSync.Assembly assembly, long deadline) {}

    private final ModelService models;
    /** Morceau à envoyer, découpé au dernier moment ; {@code entry} nul : retrait du clip. */
    private record Pending(String model, String state, AnimStore.Entry entry, int index) {}

    private final PacketGuard guard = new PacketGuard("anims", 1, ModelService.UPLOAD_BURST);
    private final Map<UUID, Session> uploads = new HashMap<>();
    private final Set<UUID> checking = new HashSet<>();
    private final Map<UUID, ArrayDeque<Pending>> outgoing = new HashMap<>();
    /** Change à chaque publication ou retrait : une relecture croisée par l'un d'eux est refaite. */
    private int changes;
    /** Relectures demandées : seule la dernière remplace la mémoire, puis prévient tous ceux qui attendent. */
    private final List<IntConsumer> waiting = new ArrayList<>();
    private int generation;
    /** Change à chaque arrêt : une vérification lancée avant l'arrêt ne publie plus rien. */
    private int epoch;

    AnimService(ModelService models) {
        this.models = models;
    }

    // ---------------------------------------------------------------- cycle de vie

    void stop() {
        epoch++;
        uploads.clear();
        checking.clear();
        outgoing.clear();
        waiting.clear();
        generation++;
        guard.clear();
        AnimStore.clear();
    }

    /**
     * Relit les clips du dossier du monde hors du thread serveur, puis remplace la mémoire et renvoie tout aux
     * joueurs présents. {@code done} reçoit le nombre de clips relus, sur le thread serveur.
     */
    public void reload(MinecraftServer server, IntConsumer done) {
        if (done != null) {
            waiting.add(done);
        }
        int asked = ++generation;
        Path dir = ModelStore.dir(server);
        int seen = changes;
        CompletableFuture.supplyAsync(() -> {
            // Les publications encore en attente d'écriture sont posées d'abord : le disque lu est à jour.
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            return AnimStore.read(dir);
        }, Util.ioPool()).whenCompleteAsync((loaded, error) -> {
            if (asked != generation) {
                // Une relecture plus récente est en route : c'est elle qui fait foi.
                return;
            }
            if (error == null && seen != changes) {
                // Un clip a été publié pendant la lecture : ce qui a été lu est périmé, on relit.
                reload(server, null);
                return;
            }
            List<IntConsumer> told = List.copyOf(waiting);
            waiting.clear();
            if (error != null) {
                ArcadiaDungeon.LOGGER.error("anims event=load_failed : {}", error.toString());
                // Ceux qui attendent sont prévenus de l'échec (nombre négatif), jamais laissés sans réponse.
                for (IntConsumer each : told) {
                    each.accept(-1);
                }
                return;
            }
            List<AnimStore.Entry> gone = AnimStore.replace(loaded);
            for (ServerPlayer player : models.recipients(server)) {
                for (AnimStore.Entry entry : gone) {
                    queue(player, entry.model(), entry.state(), null);
                }
                models.resync(player, false);
            }
            if (!loaded.isEmpty()) {
                ArcadiaDungeon.LOGGER.info("anims event=loaded count={}", loaded.size());
            }
            for (IntConsumer each : told) {
                each.accept(loaded.size());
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

    public void onUpload(ServerPlayer player, AnimUpload message) {
        MinecraftServer server = player.server;
        UUID uuid = player.getUUID();
        long now = server.getTickCount();
        PacketGuard.Verdict verdict = guard.check(player, models.mayEdit());
        if (verdict != PacketGuard.Verdict.PASS) {
            // Refusé : rien n'est gardé ni répondu. Limité en plein envoi : abandon, et le publieur est prévenu.
            Session dropped = uploads.remove(uuid);
            if (dropped != null && verdict == PacketGuard.Verdict.LIMITED && ModelLimits.usable(message.model())) {
                models.send(player, new ModelResult(message.model(), false,
                        Problem.of("upload_interrupted_clip")));
            }
            return;
        }
        String model = message.model();
        String state = message.state();
        boolean reset = message.total() == 0;
        if (!ModelLimits.usable(model) || ModelLimits.custom(model) && ModelStore.get(model) == null) {
            // Modèle personnalisé : ses clips ne vivent qu'avec lui (il doit être publié d'abord).
            guard.denied(player, now);
            uploads.remove(uuid);
            models.send(player, new ModelResult(model, reset, Problem.of("model_unknown")));
            return;
        }
        if (!AnimJson.validState(state)) {
            guard.denied(player, now);
            uploads.remove(uuid);
            models.send(player, new ModelResult(model, reset, Problem.of("state_invalid", AnimJson.MAX_STATE_NAME)));
            return;
        }
        String by = player.getGameProfile().getName();
        if (reset) {
            uploads.remove(uuid);
            boolean removed = reset(server, by, model, state);
            models.send(player, new ModelResult(model, true, removed ? "" : Problem.of("clip_not_published", state)));
            return;
        }
        String key = AnimStore.key(model, state);
        Session session = uploads.get(uuid);
        if (session == null || !session.key().equals(key) || message.index() == 0 || now > session.deadline()
                || !session.assembly().matches(message.total())) {
            if (message.index() != 0) {
                // Morceau d'un envoi inconnu : ignoré. Envoi périmé (échéance passée) : abandonné, et le publieur
                // prévenu une fois, sinon son écran attendrait sans fin.
                Session late = uploads.remove(uuid);
                if (late != null && late.key().equals(key) && now > late.deadline()) {
                    models.send(player, new ModelResult(model, false,
                            Problem.inClip(state, Problem.of("upload_expired"))));
                }
                return;
            }
            session = new Session(key, new AnimSync.Assembly(message.total()), now + ModelService.UPLOAD_TIMEOUT);
            uploads.put(uuid, session);
        }
        if (!session.assembly().add(message.index(), message.data())) {
            uploads.remove(uuid);
            models.send(player, new ModelResult(model, false, Problem.of("clip_too_big", state)));
            return;
        }
        if (!session.assembly().complete()) {
            return;
        }
        uploads.remove(uuid);
        byte[] json = session.assembly().finish();
        if (!checking.add(uuid)) {
            models.send(player, new ModelResult(model, false, Problem.of("check_running")));
            return;
        }
        int asked = epoch;
        CompletableFuture.supplyAsync(() -> AnimStore.check(model, state, json), Util.backgroundExecutor())
                .whenCompleteAsync((checked, error) -> {
                    if (asked != epoch) {
                        // Le service a été arrêté entre-temps : rien n'est publié dans un magasin vidé.
                        return;
                    }
                    checking.remove(uuid);
                    String problem = error != null ? Problem.of("check_failed") : checked;
                    if (problem.isEmpty()) {
                        problem = apply(server, by, model, state, json);
                    }
                    if (!problem.isEmpty()) {
                        ArcadiaDungeon.LOGGER.info("anims event=refused model={} state={} by={} : {}", model, state,
                                by, problem);
                    }
                    ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                    if (online == null && !player.hasDisconnected()) {
                        // Joueur factice des tests (hors de la liste du serveur) : la réponse lui revient quand même.
                        online = player;
                    }
                    if (online != null) {
                        models.send(online, new ModelResult(model, false,
                                Problem.inClip(state, problem)));
                    }
                }, server);
    }

    // ---------------------------------------------------------------- actions (thread serveur)

    /**
     * Publie un clip tout de suite (tests) : vérifié sur le thread appelant. Rend le problème, ou une chaîne vide si
     * le clip est en place et envoyé.
     */
    public String publish(MinecraftServer server, String by, String model, String state, byte[] json) {
        return publish(server, by, model, state, json, AnimStore.check(model, state, json));
    }

    /** Publie un clip déjà vérifié par {@link AnimStore#check} hors du thread serveur ({@code checked} : son refus). */
    public String publish(MinecraftServer server, String by, String model, String state, byte[] json,
                          String checked) {
        return checked.isEmpty() ? apply(server, by, model, state, json) : checked;
    }

    /** Garde et diffuse un clip déjà vérifié, sauf si le modèle a déjà tous ses clips. */
    private String apply(MinecraftServer server, String by, String model, String state, byte[] json) {
        if (ModelLimits.custom(model) && ModelStore.get(model) == null) {
            return Problem.of("model_before_clips");
        }
        if (AnimStore.full(model, state)) {
            return Problem.of("clips_full", AnimJson.MAX_STATES);
        }
        AnimStore.Entry before = AnimStore.get(model, state);
        if (ModelService.overBudget(json.length, before == null ? 0 : before.json().length)) {
            return Problems.budget();
        }
        changes++;
        AnimStore.Entry entry = AnimStore.put(model, state, json, by);
        ChangeLog.note(HISTORY_KIND, entry.key(), "publish", by, describe(before), describe(entry));
        ArcadiaDungeon.LOGGER.info("anims event=published model={} state={} by={} json={}", model, state, by,
                json.length);
        for (ServerPlayer player : models.recipients(server)) {
            queue(player, model, state, entry);
        }
        return "";
    }

    /** Retire un clip publié (l'état revient au clip par défaut ou au code) ; faux s'il n'y en avait pas. */
    public boolean reset(MinecraftServer server, String by, String model, String state) {
        AnimStore.Entry before = AnimStore.remove(model, state);
        if (before == null) {
            return false;
        }
        changes++;
        ChangeLog.note(HISTORY_KIND, before.key(), "reset", by, describe(before), ModelService.DEFAULT);
        ArcadiaDungeon.LOGGER.info("anims event=reset model={} state={} by={}", model, state, by);
        for (ServerPlayer player : models.recipients(server)) {
            queue(player, model, state, null);
        }
        return true;
    }

    /** Retire tous les clips publiés d'un modèle ; rend leur nombre. */
    public int resetAll(MinecraftServer server, String by, String model) {
        int removed = 0;
        for (AnimStore.Entry entry : AnimStore.of(model)) {
            if (reset(server, by, model, entry.state())) {
                removed++;
            }
        }
        return removed;
    }

    private static String describe(AnimStore.Entry entry) {
        return entry == null ? ModelService.DEFAULT : "json=" + entry.json().length;
    }

    // ---------------------------------------------------------------- envoi étalé

    /** Clip demandé par un client après un manifeste ; inconnu ou retiré entre-temps : ignoré. */
    void want(ServerPlayer player, String model, String state) {
        AnimStore.Entry entry = AnimStore.get(model, state);
        if (entry != null) {
            queue(player, model, state, entry);
        }
    }

    void syncAll(ServerPlayer player) {
        for (AnimStore.Entry entry : AnimStore.all()) {
            queue(player, entry.model(), entry.state(), entry);
        }
    }

    /**
     * Met en file les morceaux d'un clip ({@code entry} nul : son retrait) ; ceux d'une version précédente encore en
     * attente sont retirés.
     */
    private void queue(ServerPlayer player, String model, String state, AnimStore.Entry entry) {
        ArrayDeque<Pending> queue = outgoing.computeIfAbsent(player.getUUID(), key -> new ArrayDeque<>());
        queue.removeIf(chunk -> chunk.model().equals(model) && chunk.state().equals(state));
        int total = entry == null ? 1 : entry.chunkCount();
        for (int i = 0; i < total; i++) {
            queue.add(new Pending(model, state, entry, i));
        }
    }

    /** Fin de tick serveur : quelques morceaux par joueur, et les envois abandonnés sont oubliés. */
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
                models.send(player, next.entry() == null ? AnimSync.removal(next.model(), next.state())
                        : AnimSync.piece(next.model(), next.state(), next.entry().json(),
                        next.entry().wire().packed(), next.index()));
            }
            if (queue.isEmpty()) {
                it.remove();
            }
        }
    }

    /** Tests : morceaux de clips en attente pour ce joueur. */
    public int pending(UUID player) {
        ArrayDeque<Pending> queue = outgoing.get(player);
        return queue == null ? 0 : queue.size();
    }
}
