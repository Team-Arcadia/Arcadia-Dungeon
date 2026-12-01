package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.archive.ArchiveNames;
import com.arcadia.dungeon.core.archive.HistoryEntry;
import com.arcadia.dungeon.core.archive.HistoryLog;
import com.arcadia.dungeon.net.ArchiveAction;
import com.arcadia.dungeon.net.ArchiveState;
import com.arcadia.dungeon.net.Wire;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Sections Export et Historique du menu d'administration, et commandes {@code export} / {@code import} : permission
 * revérifiée à chaque demande, une demande tous les {@value #INTERVAL} ticks, un seul export ou import à la fois,
 * écriture et lecture des fichiers hors du thread serveur (réponse en jeu à la fin).
 */
public final class ArchiveService {

    public static final int INTERVAL = 4;
    public static final String HISTORY = "arcadia_dungeon-history";
    /** Lignes par fichier de l'historique avant rotation (deux fichiers gardés). */
    public static final int HISTORY_PER_FILE = 500;

    /** Ce qu'un opérateur regarde dans l'historique. */
    private record View(String kind, String author, int page) {
        static final View ALL = new View("", "", 0);
    }

    private final com.arcadia.dungeon.net.PacketGuard guard = new com.arcadia.dungeon.net.PacketGuard("archive", INTERVAL);
    private volatile List<String> importable;
    private volatile long importableAt;
    private final AtomicBoolean busy = new AtomicBoolean();
    private final Map<UUID, View> views = new ConcurrentHashMap<>();
    private volatile HistoryLog log;

    // ---------------------------------------------------------------- cycle

    public void start(MinecraftServer server) {
        start(server, HISTORY_PER_FILE);
    }

    /** Relit l'historique du monde ; {@code perFile} réduit pour les tests de rotation. */
    public void start(MinecraftServer server, int perFile) {
        HistoryLog next = new HistoryLog(server.getWorldPath(LevelResource.ROOT).resolve("serverconfig"), HISTORY,
                perFile);
        try {
            int bad = next.load();
            if (bad > 0) {
                ArcadiaDungeon.LOGGER.warn("history event=lines_ignored count={}", bad);
            }
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("history event=read_failed file={} : {}", next.live(), e.getMessage());
        }
        log = next;
        ChangeLog.use(next);
    }

    public void stop() {
        // Écritures différées (historique, surcouches) vidées avant d'oublier quoi que ce soit.
        DeferredFiles.flush();
        ChangeLog.use(null);
        log = null;
        views.clear();
        guard.clear();
        importable = null;
        busy.set(false);
    }

    public void forget(UUID player) {
        views.remove(player);
        guard.forget(player);
    }

    public HistoryLog history() {
        return log;
    }

    public boolean busy() {
        return busy.get();
    }

    // ---------------------------------------------------------------- réseau

    /**
     * Fréquence, permission, puis action ; l'état (paginé, petit) revient à l'opérateur. {@code null} si limitée ou
     * refusée : rien n'est fait, envoyé ni journalisé par paquet.
     */
    public ArchiveState onAction(ServerPlayer player, ArchiveAction action) {
        if (guard.check(player, ArcadiaDungeon.admin()::mayAdmin) != com.arcadia.dungeon.net.PacketGuard.Verdict.PASS) {
            return null;
        }
        String by = player.getGameProfile().getName();
        ArchiveState state;
        {
            state = switch (action.op()) {
                case ArchiveAction.EXPORT -> {
                    String refused = export(player.server, by, action.name(), action.namespace(),
                            DatapackExport.Category.values()[action.category()], done -> reply(player, done));
                    yield refused == null ? state(player.server, player.getUUID(), ArchiveState.STARTED, "")
                            : state(player.server, player.getUUID(), ArchiveState.REFUSED, refused);
                }
                case ArchiveAction.IMPORT -> {
                    String refused = importPack(player.server, by, action.name(), done -> reply(player, done));
                    yield refused == null ? state(player.server, player.getUUID(), ArchiveState.STARTED, "")
                            : state(player.server, player.getUUID(), ArchiveState.REFUSED, refused);
                }
                case ArchiveAction.PAGE -> {
                    views.put(player.getUUID(), new View(clip(action.kind(), 32), clip(action.author(), 128),
                            action.page()));
                    yield state(player.server, player.getUUID(), ArchiveState.NONE, "");
                }
                case ArchiveAction.UNDO -> {
                    String refused = undo(player.server, by, action.entry());
                    yield state(player.server, player.getUUID(), refused == null ? ArchiveState.DONE
                            : ArchiveState.REFUSED, refused == null ? "" : refused);
                }
                default -> state(player.server, player.getUUID(), ArchiveState.NONE, "");
            };
        }
        ArcadiaDungeon.net().send(player, state);
        return state;
    }

    /** Réponse de fin d'un export ou d'un import, si l'opérateur est encore là. */
    private void reply(ServerPlayer player, Done done) {
        if (player.hasDisconnected()) {
            return;
        }
        ArcadiaDungeon.net().send(player, state(player.server, player.getUUID(),
                done.ok() ? ArchiveState.DONE : ArchiveState.FAILED, done.message()));
    }

    /** Fin d'un export ou d'un import. */
    public record Done(boolean ok, String message) {}

    // ---------------------------------------------------------------- export

    /**
     * Lance l'export : contenu préparé tout de suite (thread serveur), fichiers écrits ailleurs, {@code done} rappelé
     * sur le thread serveur. {@code null} si lancé, sinon la raison du refus (nom, espace de noms, déjà en cours).
     */
    public String export(MinecraftServer server, String by, String rawName, String rawNamespace,
                         DatapackExport.Category category, Consumer<Done> done) {
        String name = ArchiveNames.packName(rawName);
        if (name == null) {
            return "nom refusé (lettres, chiffres, _ et -, 48 au plus, pas de chemin)";
        }
        String namespace = rawNamespace == null || rawNamespace.isBlank() ? DatapackExport.DEFAULT_NAMESPACE
                : ArchiveNames.namespace(rawNamespace);
        if (namespace == null) {
            return "espace de noms refusé (a-z, 0-9, _ . -, 32 au plus, pas minecraft)";
        }
        if (!busy.compareAndSet(false, true)) {
            return "un export ou un import est déjà en cours";
        }
        DatapackExport.Plan plan;
        try {
            plan = DatapackExport.collect(server, name, namespace, category, by);
        } catch (RuntimeException e) {
            busy.set(false);
            ArcadiaDungeon.LOGGER.error("export event=collect_failed name={}", name, e);
            return "préparation impossible : " + e.getMessage();
        }
        Path datapacks = DatapackExport.datapacks(server);
        Path exports = DatapackExport.exports(server);
        Path work = server.getWorldPath(LevelResource.ROOT).resolve("arcadia_dungeon_export_tmp");
        CompletableFuture.supplyAsync(() -> {
            try {
                return DatapackExport.write(plan, datapacks, exports, work);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, Util.ioPool()).whenComplete((written, error) -> server.execute(() -> {
            busy.set(false);
            importable = null;
            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                ArcadiaDungeon.LOGGER.error("export event=failed name={} : {}", name, cause.getMessage());
                done.accept(new Done(false, "export impossible : " + cause.getMessage()));
                return;
            }
            String summary = plan.summary() + (plan.notes().isEmpty() ? "" : " ; " + String.join(" ; ", plan.notes()));
            ChangeLog.note(ChangeLog.EXPORT, name, "export", by, "", namespace + " · " + category.id + " · "
                    + summary);
            ArcadiaDungeon.LOGGER.info("export event=written name={} namespace={} category={} files={} by={} folder={}"
                    + " zip={}", name, namespace, category.id, written.files(), by, written.folder(), written.zip());
            done.accept(new Done(true, name + " : " + written.files() + " fichier(s), " + summary));
        }));
        return null;
    }

    // ---------------------------------------------------------------- import

    /** Lance l'import d'un pack exporté (lecture ailleurs, application sur le thread serveur). */
    public String importPack(MinecraftServer server, String by, String rawName, Consumer<Done> done) {
        String name = ArchiveNames.packName(rawName);
        if (name == null) {
            return "nom refusé (lettres, chiffres, _ et -, 48 au plus, pas de chemin)";
        }
        Path source;
        try {
            source = DatapackImport.locate(server, name);
        } catch (IOException | IllegalArgumentException e) {
            return e.getMessage();
        }
        if (!busy.compareAndSet(false, true)) {
            return "un export ou un import est déjà en cours";
        }
        CompletableFuture.supplyAsync(() -> {
            try {
                return DatapackImport.read(source);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, Util.ioPool()).whenComplete((files, error) -> server.execute(() -> {
            if (error != null) {
                busy.set(false);
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                done.accept(new Done(false, "import refusé : " + cause.getMessage()));
                return;
            }
            // Étalé sur plusieurs ticks ; une seule écriture par surcouche et une seule entrée d'historique.
            DatapackImport.applySpread(server, files, by, name, result -> {
                busy.set(false);
                importable = null;
                ArcadiaDungeon.LOGGER.info("import event=applied name={} applied={} refused={} by={}", name,
                        result.applied(), result.refused(), by);
                done.accept(new Done(result.refused() == 0, name + " : " + result.summary()));
            });
        }));
        return null;
    }

    // ---------------------------------------------------------------- annulation

    /**
     * Remet l'élément dans l'état d'avant la modification {@code id}, s'il n'a pas changé depuis. {@code null} si
     * fait, sinon la raison.
     */
    public String undo(MinecraftServer server, String by, long id) {
        HistoryLog current = log;
        HistoryEntry entry = current == null ? null : current.find(id).orElse(null);
        if (entry == null) {
            return "modification inconnue (trop ancienne ?)";
        }
        if (!entry.undoable()) {
            return "cette modification ne s'annule pas";
        }
        String now = Elements.read(entry.kind(), entry.target());
        if (!now.equals(entry.after())) {
            return "l'élément a été modifié depuis : annulation refusée";
        }
        String refused;
        try {
            refused = ChangeLog.during("undo", entry.id(), () -> Elements.restore(server, entry.kind(),
                    entry.target(), entry.before(), by));
        } catch (RuntimeException e) {
            refused = e.getMessage();
        }
        if (refused == null && !Elements.read(entry.kind(), entry.target()).equals(entry.before())) {
            refused = "état d'avant non retrouvé";
        }
        ArcadiaDungeon.LOGGER.info("history event=undo id={} by={} result={}", id, by, refused == null ? "ok" : refused);
        return refused;
    }

    // ---------------------------------------------------------------- état

    public ArchiveState state(MinecraftServer server, UUID player, int answer, String message) {
        View view = views.getOrDefault(player, View.ALL);
        HistoryLog current = log;
        List<ArchiveState.Row> rows = new ArrayList<>();
        HistoryLog.Page page = current == null ? new HistoryLog.Page(List.of(), 0, 1, 0)
                : current.page(view.kind(), view.author(), view.page(), ArchiveState.PER_PAGE);
        for (HistoryEntry e : page.entries()) {
            rows.add(new ArchiveState.Row(e.id(), e.time(), clip(e.author(), Wire.MAX_TEXT), clip(e.kind(), 32),
                    clip(e.target(), Wire.MAX_TEXT), clip(e.action(), 32), summary(e.before()), summary(e.after()),
                    e.undoable()));
        }
        List<String> kinds = current == null ? List.of() : limit(current.kinds(), 32);
        List<String> authors = current == null ? List.of() : limit(current.authors(), 128);
        return new ArchiveState(answer, clip(message, ArchiveState.MAX_MESSAGE - 1), busy.get(),
                importable(server), rows, page.page(), page.pages(), page.total(), kinds, authors,
                view.kind(), view.author());
    }

    /** Packs importables : liste des dossiers gardée {@value #IMPORTABLE_TTL} ticks, refaite après un export ou un import. */
    public static final int IMPORTABLE_TTL = 600;

    private List<String> importable(MinecraftServer server) {
        long now = server.getTickCount();
        if (importable == null || now - importableAt >= IMPORTABLE_TTL || now < importableAt) {
            importable = DatapackExport.importable(server);
            importableAt = now;
        }
        return importable;
    }

    private static List<String> limit(List<String> values, int max) {
        List<String> out = new ArrayList<>();
        for (String v : values) {
            if (out.size() < Wire.MAX_LIST) {
                out.add(clip(v, max));
            }
        }
        return out;
    }

    /** Résumé lisible d'un état : retiré, absent, ou le JSON tronqué. */
    static String summary(String state) {
        if (state.isEmpty()) {
            return "";
        }
        if (state.equals("{\"removed\":true}")) {
            return "⊘";
        }
        String shown = state.startsWith("{\"set\":") && state.endsWith("}")
                ? state.substring(7, state.length() - 1) : state;
        return clip(shown, ArchiveState.MAX_STATE);
    }

    private static String clip(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
