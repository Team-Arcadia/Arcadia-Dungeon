package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.generation.Seeds;
import com.arcadia.dungeon.core.talent.TalentAnswer;
import com.arcadia.dungeon.gear.GearService;
import com.arcadia.dungeon.talent.TalentService;
import com.arcadia.dungeon.gear.LootService;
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
import com.arcadia.dungeon.skill.Familiars;
import com.arcadia.dungeon.skill.SkillAnswer;
import com.arcadia.dungeon.skill.SkillService;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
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
    /** Ordres au familier : au plus un tous les 5 ticks. */
    public static final int FAMILIAR_INTERVAL = 5;
    public static final int ABANDON_INTERVAL = 20;
    public static final int GEAR_ACTION_INTERVAL = 4;
    public static final int TALENT_ACTION_INTERVAL = 4;
    public static final int SHOP_ACTION_INTERVAL = 4;
    /** Effet d'un achat ou d'une vente ; phase 0 : achat, 1 : vente. */
    public static final String TRADE_FX = ArcadiaDungeon.MOD_ID + ":trade";
    /** Effet visuel d'un butin trouvé ; sa phase est la rareté. */
    public static final String LOOT_FX = ArcadiaDungeon.MOD_ID + ":loot";

    private static final BiConsumer<ServerPlayer, CustomPacketPayload> NETWORK = (player, payload) -> {
        // Un FakePlayer n'a pas de connexion réelle.
        if (player.isFakePlayer()) {
            return;
        }
        if (StatePart.kindOf(payload) >= 0) {
            // États d'administration : découpés, aucun paquet au-delà de StatePart.MAX_PART.
            for (StatePart part : StatePart.split(payload)) {
                PacketDistributor.sendToPlayer(player, part);
            }
        } else {
            PacketDistributor.sendToPlayer(player, payload);
        }
    };

    private final RunManager runs;
    private final SkillService skills;
    private final HudSender hud;
    private final RateLimiter hubRequests = new RateLimiter(HUB_REQUEST_INTERVAL);
    private final RateLimiter hubActions = new RateLimiter(HUB_ACTION_INTERVAL);
    private final RateLimiter skillUses = new RateLimiter(USE_SKILL_INTERVAL);
    private final RateLimiter familiarOrders = new RateLimiter(FAMILIAR_INTERVAL);
    private final RateLimiter abandons = new RateLimiter(ABANDON_INTERVAL);
    private final RateLimiter gearActions = new RateLimiter(GEAR_ACTION_INTERVAL);
    private final RateLimiter talentActions = new RateLimiter(TALENT_ACTION_INTERVAL);
    private final RateLimiter shopActions = new RateLimiter(SHOP_ACTION_INTERVAL);
    private com.arcadia.dungeon.economy.EconomyService economy;
    private GearService gear;
    private TalentService talents;
    private LootService loot;
    private BiConsumer<ServerPlayer, CustomPacketPayload> sink = NETWORK;

    public NetServer(RunManager runs, SkillService skills, HudSender hud) {
        this.runs = runs;
        this.skills = skills;
        this.hud = hud;
    }

    /** Branche l'équipement de donjon et le butin (écran d'équipement, résultat, trouvailles). */
    public void useGear(GearService gear, LootService loot) {
        this.gear = gear;
        this.loot = loot;
        loot.useSink(new LootService.Sink() {
            @Override
            public void found(ServerPlayer player, GearPiece piece, Vec3 at) {
                sendGear(player);
                if (at != null) {
                    // Butin personnel : l'effet n'est montré qu'à qui l'a trouvé.
                    send(player, new SkillFx(LOOT_FX, piece.rarity().ordinal(), at.x, at.y, at.z, 0,
                            piece.id() * 31L + piece.itemLevel(), player.getUUID(), player.level().getGameTime()));
                }
                player.displayClientMessage(Component.translatable("arcadia_dungeon.gear.found",
                        Component.translatable(piece.nameKey()).withColor(piece.rarity().color() & 0xFFFFFF)), true);
            }

            @Override
            public void bagFull(ServerPlayer player) {
                player.displayClientMessage(Component.translatable("arcadia_dungeon.gear.bag_full"), true);
            }
        });
    }

    /** Branche l'économie (rouages, marchand). */
    public void useEconomy(com.arcadia.dungeon.economy.EconomyService economy) {
        this.economy = economy;
    }

    /** Branche les talents (onglet du hub). */
    public void useTalents(TalentService talents) {
        this.talents = talents;
    }

    public void sendTalents(ServerPlayer player) {
        if (talents != null) {
            send(player, talents.state(player));
        }
    }

    public void sendGear(ServerPlayer player) {
        if (gear != null) {
            send(player, gear.state(player));
        }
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
            // Un non-hôte reçoit le refus « pas l'hôte », même si quelqu'un n'est pas prêt.
            case HubAction.START -> answer = !isHost(player) || runs.everyoneReady(player) ? runs.start(player)
                    : RunAnswer.NOT_READY;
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

    public NetAnswer onFamiliarCommand(ServerPlayer player, FamiliarCommand message) {
        if (!familiarOrders.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        if (message.action() != FamiliarCommand.ATTACK && message.action() != FamiliarCommand.RECALL) {
            return invalid(player, "ordre au familier", Integer.toString(message.action()));
        }
        Familiars.Answer answer = skills.commandFamiliar(player, message.action() == FamiliarCommand.RECALL);
        if (answer != Familiars.Answer.OK) {
            player.displayClientMessage(Component.translatable(ArcadiaDungeon.MOD_ID + ".familiar.answer."
                    + answer.name().toLowerCase(java.util.Locale.ROOT)), true);
            return NetAnswer.REFUSED;
        }
        hud.markDirty(player.getUUID());
        return NetAnswer.ACCEPTED;
    }

    public NetAnswer onGearAction(ServerPlayer player, GearAction action) {
        if (!gearActions.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        if (gear == null) {
            return NetAnswer.REFUSED;
        }
        if (action.action() == GearAction.REQUEST) {
            sendGear(player);
            return NetAnswer.ACCEPTED;
        }
        GearService.Answer answer = gear.act(player, action);
        if (answer == GearService.Answer.INVALID) {
            return invalid(player, "demande d'équipement", action.toString());
        }
        if (!answer.ok()) {
            player.displayClientMessage(answer.message(), true);
        }
        sendGear(player);
        return answer.ok() ? NetAnswer.ACCEPTED : NetAnswer.REFUSED;
    }

    public NetAnswer onTalentAction(ServerPlayer player, TalentAction action) {
        if (!talentActions.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        if (talents == null) {
            return NetAnswer.REFUSED;
        }
        if (action.action() == TalentAction.REQUEST) {
            sendTalents(player);
            return NetAnswer.ACCEPTED;
        }
        int before = talents.state(player).points();
        TalentAnswer answer = talents.act(player, action);
        if (answer == null) {
            return invalid(player, "demande de talent", action.toString());
        }
        if (!answer.ok()) {
            player.displayClientMessage(Component.translatable(answer.key()), true);
        } else if (action.action() == TalentAction.RESET) {
            player.displayClientMessage(Component.translatable("arcadia_dungeon.talent.reset",
                    talents.state(player).points() - before), true);
        }
        sendTalents(player);
        // Fiche de classe et HUD lisent les compétences actives : le hub suit.
        send(player, HubStates.build(runs, player));
        return answer.ok() ? NetAnswer.ACCEPTED : NetAnswer.REFUSED;
    }

    public NetAnswer onShopAction(ServerPlayer player, ShopAction action) {
        if (!shopActions.tryAcquire(player.getUUID(), now(player))) {
            return NetAnswer.RATE_LIMITED;
        }
        if (economy == null) {
            return NetAnswer.REFUSED;
        }
        if (action.action() == ShopAction.REQUEST) {
            send(player, economy.state(player, false));
            return NetAnswer.ACCEPTED;
        }
        com.arcadia.dungeon.economy.EconomyService.Answer answer = economy.act(player, action);
        if (answer == com.arcadia.dungeon.economy.EconomyService.Answer.INVALID) {
            return invalid(player, "demande au marchand", action.toString());
        }
        if (answer.ok()) {
            boolean buy = action.action() == ShopAction.BUY;
            player.playNotifySound(com.arcadia.dungeon.sound.ModSounds.COINS.get(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, buy ? 1.0F : 1.2F);
            send(player, new SkillFx(TRADE_FX, buy ? 0 : 1, player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getUUID().getMostSignificantBits() ^ now(player), player.getUUID(),
                    player.level().getGameTime()));
        } else {
            player.displayClientMessage(answer.message(), true);
        }
        sendGear(player);
        send(player, economy.state(player, false));
        return answer.ok() ? NetAnswer.ACCEPTED : NetAnswer.REFUSED;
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
        // Le butin trouvé avant l'abandon reste gagné : il est déjà dans l'équipement du joueur.
        List<GearPiece> found = loot == null ? List.of() : loot.foundSoFar(run, player.getUUID());
        return new RunResultPayload(run.definition().id(), run.definition().nameKey(),
                Long.toString(run.run().seed()), Outcome.ABANDON.ordinal(), run.run().elapsedTicks(),
                run.run().roomsCleared(), run.run().roomsTotal(), classKey, 0, level, level,
                progress.record(run.definition().id()).orElse(-1), false, List.of(), found);
    }

    public void onLogout(UUID player) {
        hubRequests.forget(player);
        hubActions.forget(player);
        skillUses.forget(player);
        familiarOrders.forget(player);
        abandons.forget(player);
        gearActions.forget(player);
        talentActions.forget(player);
        shopActions.forget(player);
        INVALID.forget(player);
        if (economy != null) {
            economy.forget(player);
        }
        hud.forget(player);
    }

    public void clear() {
        hubRequests.clear();
        hubActions.clear();
        skillUses.clear();
        familiarOrders.clear();
        abandons.clear();
        gearActions.clear();
        talentActions.clear();
        shopActions.clear();
        INVALID.clear();
        if (economy != null) {
            economy.clear();
        }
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
                summary.levelAfter(), summary.previousBest().orElse(-1), summary.newRecord(), items,
                loot == null ? List.of() : loot.takeLastRun(player.getUUID()),
                economy == null ? 0 : economy.takeGain(player.getUUID())));
        sendGear(player);
        // Niveau gagné : de nouveaux points de talent.
        sendTalents(player);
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

    /** Messages mal formés : un avertissement agrégé par joueur et par minute, le détail en DEBUG. */
    private static final PacketGuard INVALID = new PacketGuard("net_invalid", 0);

    private static NetAnswer invalid(ServerPlayer player, String what, String value) {
        ArcadiaDungeon.LOGGER.debug("Message refusé : joueur={} {} invalide « {} »",
                player.getGameProfile().getName(), what, value);
        INVALID.denied(player, player.server.getTickCount());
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

    private boolean isHost(ServerPlayer player) {
        return runs.runOf(player.getUUID()).map(run -> run.run().host().equals(player.getUUID())).orElse(true);
    }
}
