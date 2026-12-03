package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.ChangeLog;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.ModelUpload;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.server.ModPermissions;
import net.minecraft.Util;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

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
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Publication des modèles de l'atelier, côté serveur. Un morceau reçu passe par la garde (seau de jetons par joueur :
 * {@value #UPLOAD_BURST} morceaux d'avance, un rendu par tick ; puis permission {@code arcadia_dungeon.models.edit}) ; le modèle recollé est vérifié hors du
 * thread serveur, gardé ({@link ModelStore}), noté dans l'historique, puis envoyé à tous les joueurs. Les envois
 * sont étalés : {@value #CHUNKS_PER_TICK} morceaux par joueur et par tick au plus, à la connexion comme après une
 * publication. Tout l'état vit sur le thread serveur.
 */
public final class ModelService {

    public static final int CHUNKS_PER_TICK = 2;
    /** Ticks laissés à un envoi en morceaux pour se terminer. */
    public static final int UPLOAD_TIMEOUT = 600;
    public static final String HISTORY_KIND = "model";
    /** Historique d'administration : états écrits en jetons neutres ({@code clé=valeur}), jamais en phrases. */
    static final String DEFAULT = "default";
    static final String DELETED = "deleted";

    /** Morceaux d'avance du limiteur : des paquets groupés par le réseau ou un tick long ne perdent pas l'envoi. */
    public static final int UPLOAD_BURST = 8;
    /** Ticks entre deux alertes d'échec d'écriture au staff. */
    private static final int WRITE_ALERT_EVERY = 1200;

    record Session(String id, ModelChunk.Assembly assembly, long deadline, long base) {}

    /** Morceau à envoyer, découpé au dernier moment ; {@code entry} nul : retrait du modèle. */
    private record Pending(String id, ModelStore.Entry entry, int revision, int index) {}

    final PacketGuard guard = new PacketGuard("models", 1, UPLOAD_BURST);
    /** Historique : une demande toutes les dix ticks par joueur. */
    final PacketGuard historyGuard = new PacketGuard("models_history", 10);
    private final PacketGuard openGuard = new PacketGuard("models_open", 10);
    /** Demandes de contenus après un manifeste : une page par message, {@code MAX_PAGES} d'avance. */
    private final PacketGuard wantGuard = new PacketGuard("models_want", 2,
            com.arcadia.dungeon.core.sync.SyncManifest.MAX_PAGES).quiet();
    /** Connexions factices des tests qui veulent tout, comme un client au cache vide. */
    private final Set<UUID> eager = new HashSet<>();
    final Map<UUID, Session> uploads = new HashMap<>();
    final Set<UUID> checking = new HashSet<>();
    private final Map<UUID, ArrayDeque<Pending>> outgoing = new HashMap<>();
    /** Relectures demandées pendant une relecture : prévenues à la fin. */
    private final List<java.util.function.IntConsumer> waiting = new java.util.ArrayList<>();
    /** Change à chaque arrêt : une relecture d'avant l'arrêt est ignorée. */
    private int epoch;
    /** Change à chaque publication ou retrait : une relecture croisée par l'un d'eux est refaite. */
    private int changes;
    private long lastWriteAlert = Long.MIN_VALUE / 2;
    private Predicate<ServerPlayer> mayEdit = ModPermissions.player(ModPermissions.MODELS_EDIT);
    private BiConsumer<ServerPlayer, CustomPacketPayload> sender = ModelService::sendIfHeard;
    private boolean loading;
    /** Clips d'animation : même permission, même envoi, mêmes destinataires. */
    private final AnimService anims = new AnimService(this);
    /** Paquets de publication et d'historique reçus des joueurs. */
    private final ModelReception reception = new ModelReception(this);

    public AnimService anims() {
        return anims;
    }

    /** Change à chaque arrêt : un rappel asynchrone lancé avant l'arrêt se tait. */
    int epoch() {
        return epoch;
    }

    Predicate<ServerPlayer> mayEdit() {
        return mayEdit;
    }

    void send(ServerPlayer player, CustomPacketPayload payload) {
        sender.accept(player, payload);
    }

    /** Tests : règle de permission et envoi remplacés. */
    public void mayEdit(Predicate<ServerPlayer> rule) {
        this.mayEdit = rule == null ? ModPermissions.player(ModPermissions.MODELS_EDIT) : rule;
    }

    public void sender(BiConsumer<ServerPlayer, CustomPacketPayload> value) {
        this.sender = value == null ? ModelService::sendIfHeard : value;
    }

    /**
     * Envoi par défaut : rien pour un joueur factice ni pour une connexion qui n'a pas négocié le canal (joueurs
     * d'essai des GameTests, client sans le mod). Sans ce filtre, NeoForge lève une exception au milieu de
     * l'événement de connexion et fait échouer qui a créé le joueur.
     */
    static void sendIfHeard(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)
                && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    // ---------------------------------------------------------------- cycle de vie

    void start(MinecraftServer server) {
        Path dir = ModelStore.dir(server);
        ModelStore.use(dir);
        // Échec d'écriture d'un fichier de modèle ou de clip : le staff connecté est prévenu (thread serveur).
        com.arcadia.dungeon.archive.DeferredFiles.onFailure(file -> {
            if (file.startsWith(dir)) {
                server.execute(() -> writeFailed(server, dir.relativize(file).toString()));
            }
        });
        reload(server, null);
    }

    private void writeFailed(MinecraftServer server, String file) {
        long now = server.getTickCount();
        if (now - lastWriteAlert < WRITE_ALERT_EVERY) {
            return;
        }
        lastWriteAlert = now;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (mayEdit.test(player)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                        "arcadia_dungeon.model.write_failed", file).withStyle(net.minecraft.ChatFormatting.RED));
            }
        }
    }

    void stop() {
        com.arcadia.dungeon.archive.DeferredFiles.onFailure(null);
        loading = false;
        epoch++;
        waiting.clear();
        uploads.clear();
        checking.clear();
        outgoing.clear();
        guard.clear();
        historyGuard.clear();
        openGuard.clear();
        wantGuard.clear();
        anims.stop();
        ModelStore.clear();
    }

    /**
     * Relit le dossier du monde hors du thread serveur, puis remplace la mémoire et renvoie tout aux joueurs
     * présents. {@code done} reçoit le nombre de modèles relus, sur le thread serveur.
     */
    public void reload(MinecraftServer server, java.util.function.IntConsumer done) {
        if (done != null) {
            waiting.add(done);
        }
        if (loading) {
            return;
        }
        loading = true;
        anims.reload(server, null);
        Path dir = ModelStore.dir(server);
        int asked = epoch;
        int seen = changes;
        CompletableFuture.supplyAsync(() -> {
            // Les publications encore en attente d'écriture sont posées d'abord : le disque lu est à jour.
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            return ModelStore.read(dir);
        }, Util.ioPool()).whenCompleteAsync((loaded, error) -> {
            if (asked != epoch) {
                return;
            }
            loading = false;
            if (error == null && seen != changes) {
                // Une publication est arrivée pendant la lecture : ce qui a été lu est périmé, on relit.
                reload(server, null);
                return;
            }
            List<java.util.function.IntConsumer> told = List.copyOf(waiting);
            waiting.clear();
            if (error != null) {
                ArcadiaDungeon.LOGGER.error("models event=load_failed : {}", error.toString());
                // Ceux qui attendent sont prévenus de l'échec (nombre négatif), jamais laissés sans réponse.
                for (java.util.function.IntConsumer each : told) {
                    each.accept(-1);
                }
                return;
            }
            List<String> gone = ModelStore.replace(loaded);
            for (ServerPlayer player : recipients(server)) {
                for (String id : gone) {
                    queueRemoval(player, id, ModelStore.nextRevision());
                }
                resync(player, true);
            }
            if (!loaded.isEmpty()) {
                ArcadiaDungeon.LOGGER.info("models event=loaded count={}", loaded.size());
            }
            for (java.util.function.IntConsumer each : told) {
                each.accept(loaded.size());
            }
        }, server);
    }

    /** Connexion : le manifeste seul. Le client demande ensuite ce qui manque à son cache ({@link #onWant}). */
    void onLogin(ServerPlayer player) {
        sendManifest(player);
    }

    /** Manifeste de tout ce qui est publié (modèles puis clips), en pages bornées. Thread serveur. */
    void sendManifest(ServerPlayer player) {
        List<com.arcadia.dungeon.core.sync.SyncManifest.Item> items = new java.util.ArrayList<>();
        for (ModelStore.Entry entry : ModelStore.all()) {
            items.add(new com.arcadia.dungeon.core.sync.SyncManifest.Item(entry.id(), entry.wire().sha(),
                    entry.wire().size()));
        }
        for (AnimStore.Entry entry : AnimStore.all()) {
            items.add(new com.arcadia.dungeon.core.sync.SyncManifest.Item(
                    com.arcadia.dungeon.core.sync.SyncManifest.clipKey(entry.model(), entry.state()),
                    entry.wire().sha(), entry.wire().size()));
        }
        for (com.arcadia.dungeon.net.ModelManifest page : com.arcadia.dungeon.net.ModelManifest.pages(items)) {
            sender.accept(player, page);
        }
    }

    /**
     * Après une relecture : manifeste pour un vrai joueur (il ne redemande que ce qui a changé), tout pour une
     * connexion factice « au cache vide ». {@code models} : faux pour la relecture des clips seuls.
     */
    void resync(ServerPlayer player, boolean models) {
        if (!eager.contains(player.getUUID())) {
            sendManifest(player);
        } else if (models) {
            syncAll(player);
        } else {
            anims.syncAll(player);
        }
    }

    /**
     * Le client demande les contenus d'une page de manifeste qu'il n'a pas. Aucune permission (tout le monde reçoit
     * les modèles) ; limiteur par joueur ; une clé inconnue ou retirée entre-temps est ignorée. Une clé redemandée
     * remplace son envoi en attente : la file d'un joueur ne dépasse jamais un exemplaire de chaque contenu.
     */
    public void onWant(ServerPlayer player, com.arcadia.dungeon.net.ModelWant message) {
        if (wantGuard.check(player, null) != PacketGuard.Verdict.PASS) {
            return;
        }
        for (String key : message.keys()) {
            int slash = key.indexOf('/');
            if (slash < 0) {
                ModelStore.Entry entry = ModelStore.get(key);
                if (entry != null) {
                    queue(player, entry);
                }
            } else {
                anims.want(player, key.substring(0, slash), key.substring(slash + 1));
            }
        }
    }

    void onLogout(UUID player) {
        uploads.remove(player);
        checking.remove(player);
        outgoing.remove(player);
        guard.forget(player);
        historyGuard.forget(player);
        openGuard.forget(player);
        wantGuard.forget(player);
        anims.onLogout(player);
    }

    // ---------------------------------------------------------------- réception

    public void onUpload(ServerPlayer player, ModelUpload message) {
        reception.onUpload(player, message);
    }

    /**
     * Demande d'ouverture de l'Atelier (outil d'ArcadiaBuild) : limiteur, permission, identifiant connu ou vide (la
     * liste) ; la réponse {@code AtelierOpen} ouvre l'écran chez le joueur. Rend vrai si l'ouverture est envoyée.
     */
    public boolean onAtelierOpen(ServerPlayer player, String id) {
        if (openGuard.check(player, mayEdit) != PacketGuard.Verdict.PASS) {
            return false;
        }
        if (id == null || id.length() > ModelLimits.MAX_NAME || !id.isEmpty() && !ModelLimits.usable(id)
                || ModelLimits.custom(id) && ModelStore.get(id) == null) {
            openGuard.denied(player, player.server.getTickCount());
            return false;
        }
        sender.accept(player, new com.arcadia.dungeon.net.AtelierOpen(id));
        return true;
    }

    public void onHistory(ServerPlayer player, com.arcadia.dungeon.net.ModelHistoryAsk ask) {
        reception.onHistory(player, ask);
    }

    // ---------------------------------------------------------------- actions (thread serveur)

    /**
     * Publie un modèle tout de suite (commande, tests) : vérifié sur le thread appelant. Rend le problème, ou une
     * chaîne vide si le modèle est en place et envoyé.
     */
    public String publish(MinecraftServer server, String by, String id, byte[] json, byte[] png) {
        return publish(server, by, id, json, png, ModelStore.check(id, json, png));
    }

    /** Publie un modèle déjà vérifié par {@link ModelStore#check} hors du thread serveur (import d'un pack). */
    public String publish(MinecraftServer server, String by, String id, byte[] json, byte[] png,
                          ModelStore.Checked checked) {
        return checked.ok() ? apply(server, by, id, json, png, checked) : checked.problem();
    }

    /** Vrai si {@code added} octets de plus (en remplaçant {@code replaced}) dépassent le plafond global publié. */
    static boolean overBudget(long added, long replaced) {
        return ModelStore.bytes() + AnimStore.bytes() - replaced + added
                > com.arcadia.dungeon.server.ServerSettings.maxPublishedModelBytes();
    }

    /** Garde et diffuse un modèle déjà vérifié ; rend le problème (plafond global), ou une chaîne vide. */
    String apply(MinecraftServer server, String by, String id, byte[] json, byte[] png,
                         ModelStore.Checked checked) {
        ModelStore.Entry before = ModelStore.get(id);
        if (overBudget(json.length + png.length, before == null ? 0 : before.json().length + before.png().length)) {
            return Problems.budget();
        }
        if (before == null && ModelLimits.custom(id) && CustomModels.count() >= ModelLimits.MAX_CUSTOM) {
            return Problem.of("custom_full", ModelLimits.MAX_CUSTOM);
        }
        changes++;
        ModelStore.Entry entry = ModelStore.put(id, json, png, checked.model(), by, checked.wire());
        ChangeLog.note(HISTORY_KIND, id, before == null && ModelLimits.custom(id) ? "create" : "publish", by,
                describe(before), describe(entry));
        ArcadiaDungeon.LOGGER.info("models event=published id={} by={} bones={} cubes={} json={} png={}", id, by,
                entry.bones(), entry.cubes(), json.length, png.length);
        for (ServerPlayer player : recipients(server)) {
            queue(player, entry);
        }
        return "";
    }

    /** Retour au modèle par défaut ; faux si le modèle n'était pas modifié. */
    public boolean reset(MinecraftServer server, String by, String id) {
        ModelStore.Entry before = ModelStore.get(id);
        int revision = ModelStore.remove(id);
        if (revision < 0) {
            return false;
        }
        changes++;
        boolean custom = ModelLimits.custom(id);
        ChangeLog.note(HISTORY_KIND, id, custom ? "delete" : "reset", by, describe(before),
                custom ? DELETED : DEFAULT);
        ArcadiaDungeon.LOGGER.info("models event={} id={} by={}", custom ? "deleted" : "reset", id, by);
        if (custom) {
            // Ses clips n'ont plus de modèle : ils partent avec lui.
            anims.resetAll(server, by, id);
        }
        for (ServerPlayer player : recipients(server)) {
            queueRemoval(player, id, revision);
        }
        return true;
    }

    private static String describe(ModelStore.Entry entry) {
        return entry == null ? DEFAULT : "bones=" + entry.bones() + " cubes=" + entry.cubes() + " json="
                + entry.json().length + " png=" + entry.png().length;
    }

    // ---------------------------------------------------------------- envoi étalé

    private void syncAll(ServerPlayer player) {
        for (ModelStore.Entry entry : ModelStore.all()) {
            queue(player, entry);
        }
    }

    /** Met en file les morceaux d'un modèle ; ceux d'une version précédente encore en attente sont retirés. */
    private void queue(ServerPlayer player, ModelStore.Entry entry) {
        ArrayDeque<Pending> queue = outgoing.computeIfAbsent(player.getUUID(), key -> new ArrayDeque<>());
        queue.removeIf(pending -> pending.id().equals(entry.id()));
        int total = entry.chunkCount();
        for (int i = 0; i < total; i++) {
            queue.add(new Pending(entry.id(), entry, entry.revision(), i));
        }
    }

    private void queueRemoval(ServerPlayer player, String id, int revision) {
        ArrayDeque<Pending> queue = outgoing.computeIfAbsent(player.getUUID(), key -> new ArrayDeque<>());
        queue.removeIf(pending -> pending.id().equals(id));
        queue.add(new Pending(id, null, revision, 0));
    }

    /** Fin de tick serveur : quelques morceaux par joueur, et les envois abandonnés sont oubliés. */
    void tick(MinecraftServer server) {
        anims.tick(server);
        if (!uploads.isEmpty() && server.getTickCount() % 100 == 0) {
            // Envoi commencé puis abandonné (écran fermé) : sa mémoire est rendue à l'échéance, pas à la déconnexion.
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
            ArrayDeque<Pending> queue = entry.getValue();
            if (player == null) {
                player = offline(entry.getKey());
            }
            if (player == null) {
                it.remove();
                continue;
            }
            for (int n = 0; n < CHUNKS_PER_TICK && !queue.isEmpty(); n++) {
                Pending next = queue.poll();
                sender.accept(player, next.entry() == null ? ModelChunk.removal(next.id(), next.revision())
                        : ModelChunk.piece(next.id(), next.revision(), next.entry().json(), next.entry().png(),
                        next.entry().wire().packed(), next.index()));
            }
            if (queue.isEmpty()) {
                it.remove();
            }
        }
    }

    /** Joueurs hors de la liste du serveur à qui écrire quand même (tests). */
    private final Map<UUID, ServerPlayer> extras = new HashMap<>();

    ServerPlayer offline(UUID uuid) {
        return extras.get(uuid);
    }

    /** Tous les destinataires : joueurs connectés et connexions factices des tests. */
    List<ServerPlayer> recipients(MinecraftServer server) {
        if (extras.isEmpty()) {
            return server.getPlayerList().getPlayers();
        }
        List<ServerPlayer> all = new java.util.ArrayList<>(server.getPlayerList().getPlayers());
        all.addAll(extras.values());
        return all;
    }

    /** Tests : synchronise un joueur factice comme un client au cache vide (il reçoit tout). */
    public void connect(ServerPlayer player) {
        extras.put(player.getUUID(), player);
        eager.add(player.getUUID());
        syncAll(player);
        anims.syncAll(player);
    }

    /** Tests : connexion factice traitée comme une vraie (manifeste seul ; le test répond par {@link #onWant}). */
    public void login(ServerPlayer player) {
        extras.put(player.getUUID(), player);
        onLogin(player);
    }

    /** Tests : fin de la connexion factice. */
    public void disconnect(ServerPlayer player) {
        extras.remove(player.getUUID());
        eager.remove(player.getUUID());
        onLogout(player.getUUID());
    }

    /** Tests : morceaux en attente pour ce joueur. */
    public int pending(UUID player) {
        ArrayDeque<Pending> queue = outgoing.get(player);
        return queue == null ? 0 : queue.size();
    }

    void reply(ServerPlayer player, ModelResult result) {
        sender.accept(player, result);
    }

    static String clip(String id) {
        return id.length() > ModelLimits.MAX_NAME ? id.substring(0, ModelLimits.MAX_NAME) : id;
    }
}
