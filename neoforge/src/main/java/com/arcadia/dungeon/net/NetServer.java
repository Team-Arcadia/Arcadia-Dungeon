package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.generation.Seeds;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.run.RewardSummary;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.skill.SkillAnswer;
import com.arcadia.dungeon.skill.SkillService;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;

/**
 * Côté serveur du réseau : valide et limite chaque message entrant, puis passe par les services
 * ({@link RunManager}, {@link SkillService}) ; envoie l'état du hub, le HUD et le résultat.
 */
public final class NetServer implements RunListener {

    /** Intervalles minimaux entre deux messages d'un joueur, en ticks. */
    public static final int HUB_REQUEST_INTERVAL = 10;
    public static final int HUB_ACTION_INTERVAL = 5;
    public static final int USE_SKILL_INTERVAL = 4;
    public static final int ABANDON_INTERVAL = 20;

    private static final BiConsumer<ServerPlayer, CustomPacketPayload> NETWORK = (player, payload) -> {
        // Un FakePlayer n'a pas de connexion réelle.
        if (!player.isFakePlayer()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    };

    private final RunManager runs;
    private final SkillService skills;
    private final HudSender hud;
    private final RateLimiter hubRequests = new RateLimiter(HUB_REQUEST_INTERVAL);
    private final RateLimiter hubActions = new RateLimiter(HUB_ACTION_INTERVAL);
    private final RateLimiter skillUses = new RateLimiter(USE_SKILL_INTERVAL);
    private final RateLimiter abandons = new RateLimiter(ABANDON_INTERVAL);
    private BiConsumer<ServerPlayer, CustomPacketPayload> sink = NETWORK;

    public NetServer(RunManager runs, SkillService skills, HudSender hud) {
        this.runs = runs;
        this.skills = skills;
        this.hud = hud;
    }

    /** Les tests remplacent l'envoi réseau par un enregistreur ; {@code null} rétablit le réseau. */
    public void useSink(BiConsumer<ServerPlayer, CustomPacketPayload> sink) {
        this.sink = sink == null ? NETWORK : sink;
        hud.useSink(this.sink);
    }

    public void send(ServerPlayer player, CustomPacketPayload payload) {
        sink.accept(player, payload);
    }

    // ---------------------------------------------------------------- messages entrants

    public NetAnswer onHubRequest(ServerPlayer player) {
        if (!hubRequests.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        send(player, HubStates.build(runs, player));
        return NetAnswer.ACCEPTED;
    }

    public NetAnswer onHubAction(ServerPlayer player, HubAction action) {
        if (!hubActions.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        RunAnswer answer;
        switch (action.action()) {
            case HubAction.SELECT_CLASS -> {
                if (!isId(action.argument())) {
                    return invalid(player, "classe", action.argument());
                }
                answer = runs.selectClass(player, action.argument());
            }
            case HubAction.CREATE -> {
                if (!isId(action.argument())) {
                    return invalid(player, "donjon", action.argument());
                }
                long seed = action.seed().isBlank()
                        ? ThreadLocalRandom.current().nextLong() : Seeds.parse(action.seed());
                answer = runs.create(player, action.argument(), seed);
            }
            case HubAction.JOIN -> {
                UUID target = uuid(action.argument());
                if (target == null) {
                    return invalid(player, "membre", action.argument());
                }
                answer = runs.join(player, target);
            }
            case HubAction.LEAVE -> answer = runs.leave(player, LeaveReason.QUIT);
            case HubAction.START -> answer = runs.everyoneReady(player) ? runs.start(player) : RunAnswer.NOT_READY;
            case HubAction.READY -> answer = runs.toggleReady(player);
            default -> {
                return invalid(player, "action", Integer.toString(action.action()));
            }
        }
        if (!answer.ok()) {
            player.sendSystemMessage(answer.message());
        }
        send(player, HubStates.build(runs, player));
        return answer.ok() ? NetAnswer.ACCEPTED : NetAnswer.REFUSED;
    }

    public NetAnswer onUseSkill(ServerPlayer player, UseSkill message) {
        if (!skillUses.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        if (message.slot() < 0 || message.slot() >= ClassDefinition.SKILL_SLOTS) {
            return invalid(player, "emplacement", Integer.toString(message.slot()));
        }
        SkillAnswer answer = skills.use(player, message.slot());
        if (!answer.ok()) {
            player.displayClientMessage(answer.message(), true);
            return NetAnswer.REFUSED;
        }
        hud.markDirty(player.getUUID());
        return NetAnswer.ACCEPTED;
    }

    public NetAnswer onAbandon(ServerPlayer player) {
        if (!abandons.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        if (!runs.isInside(player)) {
            player.sendSystemMessage(RunAnswer.NOT_IN_RUN.message());
            return NetAnswer.REFUSED;
        }
        ArcadiaDungeon.LOGGER.info("Abandon demandé : joueur={}", player.getGameProfile().getName());
        RunInstance run = runs.runOf(player.getUUID()).orElseThrow();
        RunResultPayload result = abandonResult(run, player);
        if (!runs.leave(player, LeaveReason.QUIT).ok()) {
            return NetAnswer.REFUSED;
        }
        // Qui part ne figure pas dans le bilan de la partie : son écran de fin est fait ici, sans récompense.
        send(player, result);
        return NetAnswer.ACCEPTED;
    }

    private RunResultPayload abandonResult(RunInstance run, ServerPlayer player) {
        String classId = run.run().player(player.getUUID()).map(member -> member.classId()).orElse("");
        String classKey = runs.classes().get(classId).map(ClassDefinition::nameKey).orElse("");
        PlayerProgress progress = ProfileStore.get(player.server).get(player.getUUID());
        int level = progress.level(classId);
        return new RunResultPayload(run.definition().id(), run.definition().nameKey(),
                Long.toString(run.run().seed()), Outcome.ABANDON.ordinal(), run.run().elapsedTicks(),
                run.run().roomsCleared(), run.run().roomsTotal(), classKey, 0, level, level,
                progress.record(run.definition().id()).orElse(-1), false, List.of());
    }

    public void onLogout(UUID player) {
        hubRequests.forget(player);
        hubActions.forget(player);
        skillUses.forget(player);
        abandons.forget(player);
        hud.forget(player);
    }

    public void clear() {
        hubRequests.clear();
        hubActions.clear();
        skillUses.clear();
        abandons.clear();
        hud.clear();
    }

    // ---------------------------------------------------------------- envois

    @Override
    public void lobbyChanged(RunInstance run) {
        for (UUID member : List.copyOf(memberIds(run))) {
            ServerPlayer player = runs.player(member);
            if (player != null) {
                send(player, HubStates.build(runs, player));
            }
        }
    }

    @Override
    public void rewarded(RunInstance run, ServerPlayer player, RunResult result, RewardSummary summary) {
        String classKey = runs.classes().get(summary.classId()).map(ClassDefinition::nameKey).orElse("");
        List<RunResultPayload.Item> items = new ArrayList<>();
        summary.items().stream().limit(Wire.MAX_LIST)
                .forEach(item -> items.add(new RunResultPayload.Item(item.item(), item.count())));
        send(player, new RunResultPayload(result.dungeonId(), run.definition().nameKey(),
                Long.toString(result.seed()), result.outcome().ordinal(), result.durationTicks(),
                result.roomsCleared(), result.roomsTotal(), classKey, summary.xp(), summary.levelBefore(),
                summary.levelAfter(), summary.previousBest().orElse(-1), summary.newRecord(), items));
        hud.forget(player.getUUID());
    }

    // ---------------------------------------------------------------- outils

    private static List<UUID> memberIds(RunInstance run) {
        List<UUID> ids = new ArrayList<>();
        run.run().players().forEach(member -> ids.add(member.id()));
        return ids;
    }

    private static long now(ServerPlayer player) {
        return player.server.getTickCount();
    }

    private static NetAnswer invalid(ServerPlayer player, String what, String value) {
        ArcadiaDungeon.LOGGER.warn("Message refusé : joueur={} {} invalide « {} »",
                player.getGameProfile().getName(), what, value);
        return NetAnswer.INVALID;
    }

    private static boolean isId(String text) {
        return !text.isEmpty() && ResourceLocation.tryParse(text) != null;
    }

    private static UUID uuid(String text) {
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Sort d'un message entrant. */
    public enum NetAnswer {
        /** Passé au service, qui l'a accepté. */
        ACCEPTED,
        /** Bien formé, refusé par le jeu (message traduit envoyé au joueur). */
        REFUSED,
        RATE_LIMITED,
        /** Mal formé : ignoré et journalisé. */
        INVALID
    }
}
