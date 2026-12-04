package com.arcadia.dungeon.client.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.sync.SyncCache;
import com.arcadia.dungeon.core.sync.SyncManifest;
import com.arcadia.dungeon.core.sync.SyncPack;
import com.arcadia.dungeon.net.ModelManifest;
import com.arcadia.dungeon.net.ModelWant;
import com.arcadia.dungeon.net.AnimSync;
import com.arcadia.dungeon.net.FxSync;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.net.AnimUpload;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.ModelUpload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Côté client des modèles publiés : recolle les morceaux reçus du serveur et applique le modèle à chaud
 * ({@link ModelLibrary}), envoie une publication du staff un morceau tous les deux ticks (sous le limiteur du
 * serveur), garde la dernière réponse du serveur pour l'écran qui a publié. Les clips d'animation suivent le même
 * chemin ({@link AnimSync}, {@link AnimUpload}) et sont appliqués par {@link ClipLibrary}. Thread client seulement.
 *
 * <p>Synchronisation par manifeste : à la connexion le serveur n'envoie que la liste des contenus et leurs
 * empreintes SHA-256 ({@link ModelManifest}). Ce qui est déjà appliqué sous la même empreinte est laissé ; ce qui est
 * dans le cache disque ({@code <dossier du jeu>/arcadia_dungeon/cache/sync}, lu hors du thread client, empreinte
 * revérifiée) est appliqué sans réseau ; le reste est demandé ({@link ModelWant}). Tout contenu reçu est rangé dans
 * le cache, borné à {@value #CACHE_MB} Mio et {@value #CACHE_FILES} fichiers, nettoyé à chaque connexion.
 */
public final class ModelClient {

    private record Incoming(int revision, ModelChunk.Assembly assembly) {}

    /** Assemblages en cours, par modèle (au plus un par modèle remplaçable). */
    private static final Map<String, Incoming> INCOMING = new HashMap<>();
    /** Clips en cours d'assemblage, par « modèle/état » (bornés par les identifiants et états admis). */
    private static final Map<String, AnimSync.Assembly> INCOMING_CLIPS = new HashMap<>();
    /** Morceaux de modèles et de clips à envoyer, dans l'ordre des demandes. */
    private static final ArrayDeque<CustomPacketPayload> OUTGOING = new ArrayDeque<>();
    private static int pause;

    static final int CACHE_MB = 64;
    static final int CACHE_FILES = 1024;
    /** Écritures de cache entre deux nettoyages en cours de session. */
    private static final int CLEAN_EVERY = 32;
    /** Empreinte de ce qui est appliqué, par clé de manifeste (modèle, ou modèle/état). */
    private static final Map<String, String> APPLIED = new HashMap<>();
    /** Change à chaque déconnexion : une lecture de cache finie après coup est jetée. */
    private static int session;
    private static SyncCache cache;
    private static final java.util.concurrent.atomic.AtomicInteger WRITES = new java.util.concurrent.atomic.AtomicInteger();
    /** Compteurs de la session (diagnostic, auto-tests) : contenus pris au cache, demandés au serveur. */
    private static int fromCache;
    private static int asked;
    private static int manifests;

    private static SyncCache cache() {
        if (cache == null) {
            cache = new SyncCache(net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath()
                    .resolve("arcadia_dungeon").resolve("cache").resolve("sync"), CACHE_MB * 1024L * 1024L,
                    CACHE_FILES);
        }
        return cache;
    }

    /** Tests : cache remplacé ({@code null} : celui du dossier du jeu). */
    public static void cache(SyncCache value) {
        cache = value;
    }

    /** Tests : oublie ce qui est appliqué, comme un client qui vient de se connecter avec son cache disque. */
    public static void forgetApplied() {
        APPLIED.clear();
    }

    public static int fromCache() {
        return fromCache;
    }

    public static int asked() {
        return asked;
    }

    public static int manifests() {
        return manifests;
    }

    /** Contenu pris au cache, prêt à être appliqué sur le thread client. */
    private record Hit(SyncManifest.Item item, byte[] bytes) {}

    private record Lookup(List<Hit> hits, List<String> wants) {}

    /**
     * Page de manifeste : ce qui est déjà appliqué sous la même empreinte est laissé, le cache disque est consulté
     * hors du thread client, le reste est demandé au serveur. Une page vide ne déclenche rien d'autre que le
     * nettoyage du cache.
     */
    public static void receive(ModelManifest manifest) {
        manifests++;
        List<SyncManifest.Item> missing = new ArrayList<>();
        for (SyncManifest.Item item : SyncManifest.missing(manifest.items(), APPLIED)) {
            if (FxEffectLimits.fromKey(item.key()) != null
                    || ModelLimits.usable(item.model()) && (!item.clip() || AnimJson.validState(item.state()))) {
                missing.add(item);
            }
        }
        SyncCache store = cache();
        boolean clean = manifest.page() == manifest.pages() - 1;
        int mine = session;
        CompletableFuture.supplyAsync(() -> {
            List<Hit> hits = new ArrayList<>();
            List<String> wants = new ArrayList<>();
            for (SyncManifest.Item item : missing) {
                byte[] bytes = store.read(item.sha(), FxEffectLimits.fromKey(item.key()) != null
                        ? FxEffectLimits.MAX_JSON_BYTES : item.clip() ? AnimJson.MAX_JSON_BYTES : 4 + ModelChunk.MAX_RAW);
                if (bytes == null) {
                    wants.add(item.key());
                } else {
                    hits.add(new Hit(item, bytes));
                }
            }
            if (clean) {
                store.clean();
            }
            return new Lookup(hits, wants);
        }, net.minecraft.Util.ioPool()).thenAcceptAsync(found -> {
            if (mine != session) {
                return;
            }
            List<String> wants = new ArrayList<>(found.wants());
            for (Hit hit : found.hits()) {
                if (!applyCached(hit)) {
                    wants.add(hit.item().key());
                }
            }
            if (!wants.isEmpty() && net.minecraft.client.Minecraft.getInstance().getConnection() != null) {
                asked += wants.size();
                PacketDistributor.sendToServer(new ModelWant(List.copyOf(wants)));
            }
        }, net.minecraft.client.Minecraft.getInstance());
    }

    /** Applique un contenu du cache ; faux s'il est refusé (il est alors redemandé au serveur). */
    private static boolean applyCached(Hit hit) {
        SyncManifest.Item item = hit.item();
        boolean ok;
        String effect = FxEffectLimits.fromKey(item.key());
        if (effect != null) {
            ok = com.arcadia.dungeon.client.fx.FxLibrary.applyPublished(effect, hit.bytes());
        } else if (item.clip()) {
            ok = ClipLibrary.applyPublished(item.model(), item.state(), hit.bytes());
        } else {
            byte[][] parts = SyncPack.open(hit.bytes(), ModelLimits.MAX_JSON_BYTES, ModelLimits.MAX_PNG_BYTES);
            ok = parts != null && ModelLibrary.applyOverride(item.key(), parts[0], parts[1]);
        }
        if (ok) {
            APPLIED.put(item.key(), item.sha());
            fromCache++;
        }
        return ok;
    }

    /** Contenu reçu du réseau et appliqué : empreinte notée, contenu rangé dans le cache hors du thread client. */
    private static void remember(String key, byte[] container) {
        SyncCache store = cache();
        APPLIED.put(key, SyncPack.hex(SyncPack.sha(container)));
        net.minecraft.Util.ioPool().execute(() -> {
            store.write(container);
            if (WRITES.incrementAndGet() % CLEAN_EVERY == 0) {
                store.clean();
            }
        });
    }
    private static ModelResult lastResult;
    private static Consumer<ModelResult> listener;

    /**
     * Envoi de clip dont la réponse du serveur est attendue : publication ({@code json} envoyé) ou retrait
     * ({@code reset}). La file appartient au client, pas à un écran : elle survit au changement d'onglet et à la
     * réouverture de l'Atelier, et une réponse de clip n'est jamais prise pour celle d'un modèle.
     */
    public record ClipAwait(String model, String state, boolean reset, byte[] json) {}

    /** Réponses de clips attendues, dans l'ordre d'envoi. */
    private static final ArrayDeque<ClipAwait> CLIP_AWAITED = new ArrayDeque<>();
    /** Ticks passés depuis que l'envoi en tête de {@link #CLIP_AWAITED} a quitté la file sans réponse. */
    private static int clipIdle;
    /** Au-delà, la réponse en tête n'est plus attendue (envoi perdu ou ignoré, aucun écran pour le constater). */
    private static final int CLIP_ANSWER_TICKS = 400;
    private static ClipAwait answeredClip;

    private ModelClient() {}

    /** Morceau reçu du serveur : modèle appliqué quand il est complet, retiré si {@code total} vaut 0. */
    public static void receive(ModelChunk chunk) {
        String id = chunk.id();
        if (!ModelLimits.usable(id)) {
            return;
        }
        if (chunk.total() == 0) {
            INCOMING.remove(id);
            APPLIED.remove(id);
            ModelLibrary.removeOverride(id);
            return;
        }
        Incoming incoming = INCOMING.get(id);
        if (incoming == null || incoming.revision() != chunk.revision()
                || !incoming.assembly().matches(chunk.total(), chunk.jsonLength(), chunk.rawLength())) {
            incoming = new Incoming(chunk.revision(), new ModelChunk.Assembly(chunk.total(), chunk.jsonLength(),
                    chunk.rawLength()));
            INCOMING.put(id, incoming);
        }
        if (!incoming.assembly().add(chunk.index(), chunk.data())) {
            INCOMING.remove(id);
            ArcadiaDungeon.LOGGER.warn("models event=chunks_refused id={} (plafonds dépassés)", id);
            return;
        }
        if (incoming.assembly().complete()) {
            INCOMING.remove(id);
            byte[][] done = incoming.assembly().finish();
            if (done == null) {
                ArcadiaDungeon.LOGGER.warn("models event=chunks_refused id={} (flux abîmé ou tailles fausses)", id);
            } else if (ModelLibrary.applyOverride(id, done[0], done[1])) {
                remember(id, SyncPack.container(done[0], done[1]));
            }
        }
    }

    /** Morceau d'un clip reçu du serveur : appliqué quand il est complet, retiré si {@code total} vaut 0. */
    public static void receive(AnimSync chunk) {
        String model = chunk.model();
        String state = chunk.state();
        if (!ModelLimits.usable(model) || !AnimJson.validState(state)) {
            return;
        }
        String key = model + "/" + state;
        if (chunk.total() == 0) {
            INCOMING_CLIPS.remove(key);
            APPLIED.remove(key);
            ClipLibrary.applyPublished(model, state, null);
            return;
        }
        AnimSync.Assembly assembly = INCOMING_CLIPS.get(key);
        if (assembly == null || chunk.index() == 0 || !assembly.matches(chunk.total(), chunk.rawLength())) {
            if (chunk.index() != 0) {
                // Suite d'un envoi dont le début manque : ignorée.
                INCOMING_CLIPS.remove(key);
                return;
            }
            assembly = new AnimSync.Assembly(chunk.total(), chunk.rawLength());
            INCOMING_CLIPS.put(key, assembly);
        }
        if (!assembly.add(chunk.index(), chunk.data())) {
            INCOMING_CLIPS.remove(key);
            ArcadiaDungeon.LOGGER.warn("anims event=chunks_refused model={} state={} (plafond dépassé)", model, state);
            return;
        }
        if (assembly.complete()) {
            INCOMING_CLIPS.remove(key);
            byte[] json = assembly.finish();
            if (json == null) {
                ArcadiaDungeon.LOGGER.warn("anims event=chunks_refused model={} state={} (flux abîmé)", model, state);
            } else if (ClipLibrary.applyPublished(model, state, json)) {
                remember(key, json);
            }
        }
    }

    /** Morceau d'un effet publié : appliqué quand il est complet, retiré si {@code total} vaut 0. */
    public static void receive(FxSync chunk) {
        String id = chunk.id();
        if (!FxEffectLimits.validEntry(id)) {
            return;
        }
        String key = FxEffectLimits.key(id);
        if (chunk.total() == 0) {
            INCOMING_CLIPS.remove(key);
            APPLIED.remove(key);
            com.arcadia.dungeon.client.fx.FxLibrary.applyPublished(id, null);
            return;
        }
        AnimSync.Assembly assembly = INCOMING_CLIPS.get(key);
        if (assembly == null || chunk.index() == 0 || !assembly.matches(chunk.total(), chunk.rawLength())) {
            INCOMING_CLIPS.remove(key);
            if (chunk.index() != 0) {
                return;
            }
            assembly = new AnimSync.Assembly(chunk.total(), chunk.rawLength());
            INCOMING_CLIPS.put(key, assembly);
        }
        if (!assembly.add(chunk.index(), chunk.data())) {
            INCOMING_CLIPS.remove(key);
            return;
        }
        if (assembly.complete()) {
            INCOMING_CLIPS.remove(key);
            byte[] json = assembly.finish();
            if (json != null && com.arcadia.dungeon.client.fx.FxLibrary.applyPublished(id, json)) {
                remember(key, json);
            }
        }
    }

    /** Réponse du serveur à une publication ou à un retour au défaut. */
    public static void result(ModelResult received) {
        // Le serveur envoie un code de refus : le texte est choisi ici, dans la langue de ce client.
        ModelResult result = received.ok() ? received : new ModelResult(received.id(), received.reset(),
                com.arcadia.dungeon.model.Problems.text(received.problem()), received.current(), received.conflict());
        lastResult = result;
        // Les réponses suivent l'ordre des envois : celle-ci répond au clip en tête s'il vise ce modèle.
        ClipAwait head = CLIP_AWAITED.peek();
        answeredClip = head != null && head.model().equals(result.id()) ? CLIP_AWAITED.poll() : null;
        if (answeredClip != null) {
            clipIdle = 0;
        }
        try {
            if (listener != null) {
                listener.accept(result);
            }
        } finally {
            answeredClip = null;
        }
    }

    /**
     * Pendant l'appel de l'écouteur de {@link #onResult} : l'envoi de clip auquel la réponse en cours répond,
     * {@code null} si elle répond à un envoi de modèle.
     */
    public static ClipAwait answeredClip() {
        return answeredClip;
    }

    /** Vrai tant qu'une réponse à un envoi de clip est attendue. */
    public static boolean clipAwaited() {
        return !CLIP_AWAITED.isEmpty();
    }

    /** Envoi de clip ignoré par le serveur (aucune réponse ne viendra) : son attente est levée ; faux si rien n'attendait. */
    public static boolean dropClipAwait() {
        clipIdle = 0;
        return CLIP_AWAITED.poll() != null;
    }

    public static ModelResult lastResult() {
        return lastResult;
    }

    /** Écran qui veut les réponses du serveur ({@code null} pour se retirer). */
    public static void onResult(Consumer<ModelResult> value) {
        listener = value;
    }

    /** Publie un modèle : les morceaux partent un par un ; une publication en cours est remplacée. */
    public static void publish(String id, byte[] json, byte[] png) {
        publish(id, json, png, ModelLibrary.fingerprint(id));
    }

    /**
     * Publie un modèle parti de la version publiée d'empreinte {@code base} (0 : modèle par défaut) : le serveur
     * refuse si un autre a publié entre-temps.
     */
    public static void publish(String id, byte[] json, byte[] png, long base) {
        OUTGOING.removeIf(payload -> payload instanceof ModelUpload);
        OUTGOING.addAll(ModelUpload.split(id, json, png, base));
    }

    /** Demande le retour au modèle par défaut. */
    public static void reset(String id) {
        OUTGOING.removeIf(payload -> payload instanceof ModelUpload);
        OUTGOING.add(ModelUpload.reset(id));
    }

    /**
     * Publie un clip d'animation (JSON du clip) : les morceaux partent un par un, à la suite de ce qui attend déjà ;
     * une publication du même clip encore en attente est remplacée. La réponse arrive par {@link #onResult}.
     */
    public static void publishClip(String model, String state, byte[] json) {
        dropClip(model, state);
        OUTGOING.addAll(AnimUpload.split(model, state, json));
        CLIP_AWAITED.add(new ClipAwait(model, state, false, json));
    }

    /** Demande le retrait du clip publié : l'état revient au clip par défaut ou au code. */
    public static void resetClip(String model, String state) {
        dropClip(model, state);
        OUTGOING.add(AnimUpload.reset(model, state));
        CLIP_AWAITED.add(new ClipAwait(model, state, true, null));
    }

    /**
     * Retire de la file l'envoi du même clip qui n'est pas encore parti en entier. Le serveur n'y répondra pas (le
     * nouvel envoi remplace la session entamée) : son attente est retirée avec lui, pour qu'une seule réponse soit
     * attendue.
     */
    private static void dropClip(String model, String state) {
        boolean queued = OUTGOING.removeIf(payload -> payload instanceof AnimUpload clip
                && clip.model().equals(model) && clip.state().equals(state));
        if (queued) {
            java.util.Iterator<ClipAwait> it = CLIP_AWAITED.descendingIterator();
            while (it.hasNext()) {
                ClipAwait await = it.next();
                if (await.model().equals(model) && await.state().equals(state)) {
                    it.remove();
                    break;
                }
            }
        }
    }

    /** Vrai tant que des morceaux attendent leur envoi. */
    public static boolean sending() {
        return !OUTGOING.isEmpty();
    }

    /** Fin de tick client : un morceau tous les deux ticks, puis rendus reconstruits si un modèle a changé. */
    public static void tick() {
        if (!OUTGOING.isEmpty() && --pause <= 0) {
            PacketDistributor.sendToServer(OUTGOING.poll());
            pause = 2;
        }
        ClipAwait head = CLIP_AWAITED.peek();
        if (head == null) {
            clipIdle = 0;
        } else {
            boolean queued = false;
            for (CustomPacketPayload payload : OUTGOING) {
                if (payload instanceof AnimUpload clip && clip.model().equals(head.model())
                        && clip.state().equals(head.state())) {
                    queued = true;
                    break;
                }
            }
            if (queued) {
                clipIdle = 0;
            } else if (++clipIdle > CLIP_ANSWER_TICKS) {
                // Parti depuis longtemps, sans réponse : l'attente ne doit pas décaler les réponses suivantes.
                CLIP_AWAITED.poll();
                clipIdle = 0;
            }
        }
        ModelLibrary.tick();
    }

    /** Déconnexion : plus de surcouche, plus rien en cours. */
    public static void clear() {
        INCOMING.clear();
        INCOMING_CLIPS.clear();
        OUTGOING.clear();
        CLIP_AWAITED.clear();
        clipIdle = 0;
        APPLIED.clear();
        session++;
        fromCache = 0;
        asked = 0;
        manifests = 0;
        lastResult = null;
        ClipLibrary.clearPublished();
        com.arcadia.dungeon.client.fx.FxLibrary.clearPublished();
        ModelLibrary.clearOverrides();
        ModelLibrary.tick();
    }
}
