package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.ModelUpload;
import com.arcadia.dungeon.net.PacketGuard;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Réception des paquets de publication pour {@link ModelService} : morceaux d'un modèle envoyés par l'Atelier,
 * recollés puis vérifiés hors du thread serveur, et demandes sur l'historique des versions (liste, restauration).
 * L'état (envois en cours, vérifications, gardes) reste celui du service ; thread serveur.
 */
final class ModelReception {

    private final ModelService service;

    ModelReception(ModelService service) {
        this.service = service;
    }

    void onUpload(ServerPlayer player, ModelUpload message) {
        MinecraftServer server = player.server;
        UUID uuid = player.getUUID();
        long now = server.getTickCount();
        PacketGuard.Verdict verdict = service.guard.check(player, service.mayEdit());
        if (verdict != PacketGuard.Verdict.PASS) {
            // Refusé : rien n'est gardé ni répondu. Limité en plein envoi : l'envoi est abandonné et le publieur
            // prévenu (une réponse par envoi au plus), sinon son écran attendrait sans fin.
            ModelService.Session dropped = service.uploads.remove(uuid);
            if (dropped != null && verdict == PacketGuard.Verdict.LIMITED) {
                service.reply(player, new ModelResult(dropped.id(), false,
                        Problem.of("upload_interrupted")));
            }
            return;
        }
        String id = message.id();
        if (!ModelLimits.usable(id)) {
            service.guard.denied(player, now);
            service.uploads.remove(uuid);
            service.reply(player, new ModelResult(ModelService.clip(id), message.total() == 0, Problem.of("model_unknown")));
            return;
        }
        if (message.total() == 0) {
            service.uploads.remove(uuid);
            // Modèle personnalisé : c'est une suppression, refusée tant qu'un ennemi le porte.
            String refusal = CustomModels.deleteProblem(id);
            boolean removed = refusal.isEmpty() && service.reset(server, player.getGameProfile().getName(), id);
            service.reply(player, new ModelResult(id, true, !refusal.isEmpty() ? refusal
                    : removed ? "" : Problem.of("model_not_modified"), ModelStore.fingerprint(id), false));
            return;
        }
        ModelService.Session session = service.uploads.get(uuid);
        if (session == null || !session.id().equals(id) || message.index() == 0 || now > session.deadline()
                || !session.assembly().matches(message.total(), message.jsonLength())) {
            if (message.index() != 0) {
                // Morceau d'un envoi inconnu : ignoré. Envoi périmé (échéance passée) : abandonné, et le publieur
                // prévenu une fois, sinon son écran attendrait sans fin.
                ModelService.Session late = service.uploads.remove(uuid);
                if (late != null && late.id().equals(id) && now > late.deadline()) {
                    service.reply(player, new ModelResult(id, false, Problem.of("upload_expired")));
                }
                return;
            }
            session = new ModelService.Session(id, new ModelChunk.Assembly(message.total(), message.jsonLength()),
                    now + ModelService.UPLOAD_TIMEOUT, message.base());
            service.uploads.put(uuid, session);
        }
        if (!session.assembly().add(message.index(), message.data())) {
            service.uploads.remove(uuid);
            service.guard.notice(player, com.arcadia.dungeon.net.GuardNotice.TOO_BIG);
            service.reply(player, new ModelResult(id, false, Problem.of("model_too_big")));
            return;
        }
        if (!session.assembly().complete()) {
            return;
        }
        service.uploads.remove(uuid);
        byte[][] done = session.assembly().finish();
        if (done == null) {
            service.reply(player, new ModelResult(id, false, Problem.of("sizes_mismatch")));
            return;
        }
        if (!service.checking.add(uuid)) {
            service.reply(player, new ModelResult(id, false, Problem.of("check_running")));
            return;
        }
        String by = player.getGameProfile().getName();
        long base = session.base();
        int asked = service.epoch();
        CompletableFuture.supplyAsync(() -> ModelStore.check(id, done[0], done[1]), Util.backgroundExecutor())
                .whenCompleteAsync((checked, error) -> {
                    if (asked != service.epoch()) {
                        // Le service a été arrêté entre-temps : rien n'est publié dans un magasin vidé.
                        return;
                    }
                    service.checking.remove(uuid);
                    String problem = error != null ? Problem.of("check_failed")
                            : checked.ok() ? "" : checked.problem();
                    boolean conflict = false;
                    if (problem.isEmpty() && base != ModelStore.fingerprint(id)) {
                        // Un autre a publié (ou remis au défaut) depuis que ce travail a commencé.
                        ModelStore.Entry other = ModelStore.get(id);
                        conflict = true;
                        problem = Problems.conflict(id, base, other);
                    }
                    if (problem.isEmpty()) {
                        problem = service.apply(server, by, id, done[0], done[1], checked);
                    }
                    if (!problem.isEmpty()) {
                        ArcadiaDungeon.LOGGER.info("models event=refused id={} by={} : {}", id, by, problem);
                    }
                    ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                    if (online == null && !player.hasDisconnected()) {
                        // Joueur factice des tests (hors de la liste du serveur) : la réponse lui revient quand même.
                        online = player;
                    }
                    if (online != null) {
                        service.reply(online, new ModelResult(id, false, problem, ModelStore.fingerprint(id), conflict));
                    }
                }, server);
    }

    void onHistory(ServerPlayer player, com.arcadia.dungeon.net.ModelHistoryAsk ask) {
        MinecraftServer server = player.server;
        if (service.historyGuard.check(player, service.mayEdit()) != PacketGuard.Verdict.PASS) {
            return;
        }
        String id = ask.id();
        String stamp = ask.stamp();
        if (!ModelLimits.usable(id) || !stamp.isEmpty() && !com.arcadia.dungeon.net.ModelHistoryAsk.validStamp(stamp)) {
            service.historyGuard.denied(player, server.getTickCount());
            return;
        }
        UUID uuid = player.getUUID();
        String by = player.getGameProfile().getName();
        if (stamp.isEmpty()) {
            CompletableFuture.supplyAsync(() -> ModelStore.history(id), Util.ioPool())
                    .whenCompleteAsync((stamps, error) -> {
                        ServerPlayer online = online(server, uuid, player);
                        if (online != null) {
                            service.send(online, new com.arcadia.dungeon.net.ModelHistoryList(id,
                                    error != null ? List.of() : stamps));
                        }
                    }, server);
            return;
        }
        if (!service.checking.add(uuid)) {
            service.reply(player, new ModelResult(id, false, Problem.of("check_running")));
            return;
        }
        int asked = service.epoch();
        CompletableFuture.supplyAsync(() -> {
            byte[][] files = ModelStore.historyRead(id, stamp);
            return files == null ? null : new Object[] {files, ModelStore.check(id, files[0], files[1])};
        }, Util.ioPool()).whenCompleteAsync((read, error) -> {
            if (asked != service.epoch()) {
                return;
            }
            service.checking.remove(uuid);
            String problem;
            if (error != null || read == null) {
                problem = Problem.of("version_missing");
            } else {
                byte[][] files = (byte[][]) read[0];
                ModelStore.Checked checked = (ModelStore.Checked) read[1];
                problem = checked.ok() ? service.apply(server, by, id, files[0], files[1], checked) : checked.problem();
            }
            ServerPlayer online = online(server, uuid, player);
            if (online != null) {
                service.reply(online, new ModelResult(id, false, problem, ModelStore.fingerprint(id), false));
            }
        }, server);
    }

    private static ServerPlayer online(MinecraftServer server, UUID uuid, ServerPlayer asked) {
        ServerPlayer online = server.getPlayerList().getPlayer(uuid);
        // Joueur factice des tests (hors de la liste du serveur) : la réponse lui revient quand même.
        return online == null && !asked.hasDisconnected() ? asked : online;
    }
}
