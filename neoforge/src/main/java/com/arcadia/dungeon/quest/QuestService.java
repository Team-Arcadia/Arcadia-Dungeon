package com.arcadia.dungeon.quest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.quest.QuestBoard;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestEvent;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.dialogue.DialogueQuests;
import com.arcadia.dungeon.net.QuestAction;
import com.arcadia.dungeon.net.QuestState;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Quêtes : tirage du jour, avancée sur les événements du jeu (ennemis vaincus, fins de partie, butin, compétences),
 * réclamation des récompenses. Le serveur seul juge ; le client reçoit le journal ({@link QuestState}) à la demande
 * et à chaque changement. Sert aussi les conditions et actions de quête des dialogues ({@link DialogueQuests} ;
 * {@value QuestLog#DAILY} désigne l'ensemble des quêtes du jour).
 */
public final class QuestService implements RunListener, DialogueQuests {

    public static final int ACTION_INTERVAL = 4;
    /** Envoi groupé des simples avancées. */
    static final int FLUSH_TICKS = 10;
    /** Contrôle du changement de jour. */
    static final int DAY_CHECK_TICKS = 100;

    public enum Answer { OK, LIMITED, INVALID, IN_RUN, NO_CLASS }

    private final RunManager runs;
    private final DataRegistry<QuestDefinition> definitions;
    private final Function<String, Optional<QuestDefinition>> lookup;
    private final RateLimiter actions = new RateLimiter(ACTION_INTERVAL);
    private final Set<UUID> pending = new LinkedHashSet<>();
    private final Map<RunInstance, Set<UUID>> downed = new HashMap<>();
    private BiConsumer<ServerPlayer, CustomPacketPayload> send = (player, payload) -> {};
    private LongSupplier clock = System::currentTimeMillis;
    /** Génération du tirage : un renouvellement forcé l'augmente (configuration du monde). */
    private java.util.function.IntSupplier generation = () -> 0;
    private long checkedDay = Long.MIN_VALUE;

    public QuestService(RunManager runs, DataRegistry<QuestDefinition> definitions) {
        this.runs = runs;
        this.definitions = definitions;
        this.lookup = definitions::get;
    }

    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> sender) {
        this.send = sender;
    }

    /** Horloge réelle (millisecondes) ; les tests la remplacent, {@code null} la rétablit. */
    public void useClock(LongSupplier value) {
        this.clock = value == null ? System::currentTimeMillis : value;
    }

    public DataRegistry<QuestDefinition> definitions() {
        return definitions;
    }

    public Optional<QuestDefinition> definition(String id) {
        return lookup.apply(id);
    }

    /** Jour des quêtes en cours. */
    public long today() {
        return QuestBoard.day(clock.getAsLong(), QuestConfig.zone(), QuestConfig.resetHour());
    }

    /** Secondes avant le prochain renouvellement. */
    public long secondsToReset() {
        long now = clock.getAsLong();
        return Math.max(0, (QuestBoard.nextReset(now, QuestConfig.zone(), QuestConfig.resetHour()) - now) / 1000);
    }

    public void useGeneration(java.util.function.IntSupplier value) {
        this.generation = value == null ? () -> 0 : value;
    }

    /** Tirage du jour d'un joueur (déterministe : jour, joueur, pool, génération). */
    public List<String> draw(long day, UUID player) {
        int salt = generation.getAsInt();
        long seed = salt == 0 ? day : day ^ (salt * 0x9E3779B97F4A7C15L);
        return QuestBoard.draw(definitions.all(), seed, player, QuestConfig.dailyCount());
    }

    /**
     * Renouvellement forcé (la génération vient d'augmenter) : nouveau tirage pour les journaux en mémoire, à
     * accepter de nouveau ; les joueurs hors ligne l'ont à leur prochaine lecture (génération gardée dans le
     * journal, voir {@link #log}). Les joueurs en ligne reçoivent leur journal.
     *
     * @return journaux renouvelés tout de suite (en mémoire)
     */
    public int renewAll(MinecraftServer server) {
        QuestStore store = QuestStore.get(server);
        long day = today();
        int current = generation.getAsInt();
        int count = 0;
        for (Map.Entry<UUID, QuestLog> entry : store.logs().entrySet()) {
            UUID id = entry.getKey();
            entry.getValue().redraw(day, () -> draw(day, id));
            store.setGeneration(id, current);
            store.setDirty(id);
            count++;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            send(player, QuestState.RENEWED, -1);
        }
        ArcadiaDungeon.LOGGER.info("quest event=renewed logs={}", count);
        return count;
    }

    /** Journal oublié (menu d'administration) ; le joueur en ligne reçoit le nouveau. */
    public void resetLog(MinecraftServer server, UUID player) {
        QuestStore.get(server).reset(player);
        pending.remove(player);
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            send(online, QuestState.NONE, -1);
        }
    }

    /** Mène au but toutes les quêtes non réclamées du joueur (menu d'administration) ; renvoie le nombre changé. */
    public int finishAll(MinecraftServer server, UUID player) {
        int changed = log(server, player).finishAll(lookup);
        if (changed > 0) {
            QuestStore.get(server).setDirty(player);
        }
        pending.remove(player);
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online == null) {
            online = runs.player(player);
        }
        if (online != null) {
            send(online, QuestState.NONE, -1);
        }
        return changed;
    }

    /** Les définitions ont changé (menu d'administration) : journal renvoyé aux joueurs en ligne. */
    public void definitionsChanged(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            send(player, QuestState.NONE, -1);
        }
    }

    /**
     * Journal du joueur, renouvelé si le jour a changé, ou retiré si un renouvellement forcé a eu lieu depuis son
     * tirage (joueur hors ligne au moment du renouvellement).
     */
    public QuestLog log(MinecraftServer server, UUID player) {
        QuestStore store = QuestStore.get(server);
        QuestLog log = store.log(player);
        long day = today();
        int current = generation.getAsInt();
        int stored = store.generation(player);
        boolean changed = false;
        if (stored != current) {
            if (stored != QuestStore.UNKNOWN && !log.empty()) {
                log.redraw(day, () -> draw(day, player));
                changed = true;
            }
            store.setGeneration(player, current);
        }
        changed |= log.renew(day, () -> draw(day, player));
        if (changed) {
            store.setDirty(player);
        }
        return log;
    }

    /** Joueurs dont des chutes sont retenues, par partie (diagnostic). */
    public int trackedRuns() {
        return downed.size();
    }

    public int pendingCount() {
        return pending.size();
    }

    /** Parties finies sans passer par {@link #ended} : leurs chutes sont oubliées. */
    public void retainRuns(java.util.function.Predicate<RunInstance> live) {
        downed.keySet().removeIf(run -> !live.test(run));
    }

    // ---------------------------------------------------------------- dialogues

    @Override
    public boolean active(ServerPlayer player, String quest) {
        QuestLog log = log(player.server, player.getUUID());
        if (QuestLog.DAILY.equals(quest)) {
            return log.accepted() && log.dailies().stream().anyMatch(entry -> !entry.claimed());
        }
        return log.entry(quest).filter(entry -> !entry.claimed() && log.permanents().contains(entry)).isPresent();
    }

    @Override
    public boolean ready(ServerPlayer player, String quest) {
        QuestLog log = log(player.server, player.getUUID());
        if (QuestLog.DAILY.equals(quest)) {
            return log.accepted() && log.dailies().stream().anyMatch(entry -> isReady(log, entry));
        }
        return log.entry(quest).filter(entry -> isReady(log, entry)).isPresent();
    }

    @Override
    public boolean done(ServerPlayer player, String quest) {
        QuestLog log = log(player.server, player.getUUID());
        if (QuestLog.DAILY.equals(quest)) {
            return log.accepted() && log.dailies().stream().allMatch(QuestLog.Entry::claimed);
        }
        return log.entry(quest).filter(QuestLog.Entry::claimed).isPresent();
    }

    /** Accepte les quêtes du jour ({@value QuestLog#DAILY}) ou donne une quête permanente. */
    @Override
    public boolean give(ServerPlayer player, String quest) {
        QuestLog log = log(player.server, player.getUUID());
        boolean given;
        if (QuestLog.DAILY.equals(quest)) {
            given = log.acceptDailies();
        } else {
            given = definition(quest).filter(definition -> !definition.daily()).isPresent() && log.give(quest);
        }
        if (given) {
            QuestStore.get(player.server).setDirty(player.getUUID());
            ArcadiaDungeon.LOGGER.info("quest event=given player={} quest={}", player.getUUID(), quest);
            send(player, QuestState.ACCEPTED, QuestLog.DAILY.equals(quest) ? -1 : 0, quest);
        }
        return given;
    }

    /** Réclame une quête finie (toutes les quêtes du jour finies pour {@value QuestLog#DAILY}). */
    @Override
    public boolean complete(ServerPlayer player, String quest) {
        if (!QuestLog.DAILY.equals(quest)) {
            return claim(player, quest) == Answer.OK;
        }
        boolean any = false;
        for (QuestLog.Entry entry : List.copyOf(log(player.server, player.getUUID()).dailies())) {
            any |= claim(player, entry.id()) == Answer.OK;
        }
        return any;
    }

    private boolean isReady(QuestLog log, QuestLog.Entry entry) {
        return definition(entry.id()).map(definition -> log.status(entry, definition) == QuestLog.Status.READY)
                .orElse(false);
    }

    // ---------------------------------------------------------------- événements

    /** Fait avancer les quêtes du joueur ; une quête qui atteint son but est notifiée tout de suite. */
    public void record(MinecraftServer server, UUID player, QuestEvent event) {
        QuestLog log = log(server, player);
        List<QuestLog.Entry> changed = log.record(event, lookup);
        if (changed.isEmpty()) {
            return;
        }
        QuestStore.get(server).setDirty(player);
        ServerPlayer online = runs.player(player);
        for (QuestLog.Entry entry : changed) {
            if (isReady(log, entry)) {
                ArcadiaDungeon.LOGGER.info("quest event=complete player={} quest={}", player, entry.id());
                if (online != null) {
                    send(online, QuestState.COMPLETE, 0, entry.id());
                }
                pending.remove(player);
                return;
            }
        }
        pending.add(player);
    }

    /** Un ennemi de donjon tombe sous les coups d'un joueur : compté pour chaque joueur entré de sa partie. */
    public void onKill(LivingEntity dead, DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer killer) || MobSpawner.tokenOf(dead) == null
                || com.arcadia.dungeon.server.EntityMarks.debugSpawned(dead)) {
            return;
        }
        RunInstance run = runs.runOf(killer.getUUID()).orElse(null);
        if (run == null || run.phase() != RunPhase.ACTIVE || !run.hasEntered(killer.getUUID())) {
            return;
        }
        QuestEvent kill = new QuestEvent.Kill(BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString());
        for (RunPlayer member : run.run().players()) {
            if (run.hasEntered(member.id())) {
                record(killer.server, member.id(), kill);
            }
        }
    }

    public void onLoot(MinecraftServer server, UUID player, Rarity rarity) {
        record(server, player, new QuestEvent.Loot(rarity));
    }

    public void onSkill(ServerPlayer player, String skill) {
        record(player.server, player.getUUID(), new QuestEvent.Skill(skill));
    }

    @Override
    public void playerDowned(RunInstance run, UUID player) {
        downed.computeIfAbsent(run, key -> new HashSet<>()).add(player);
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        Set<UUID> fell = downed.remove(run);
        MinecraftServer server = run.level().map(level -> level.getServer()).orElse(null);
        if (server == null || run.debugForced()) {
            // Fin forcée par une commande de débogage : aucune progression de quête.
            return;
        }
        for (UUID id : result.rewards().keySet()) {
            record(server, id, new QuestEvent.DungeonEnd(result.dungeonId(), result.outcome() == Outcome.VICTORY,
                    result.durationTicks(), fell != null && fell.contains(id), result.rewards().size()));
        }
    }

    /**
     * Préchargement hors du chemin des morts : journal des quêtes, fuseau et tirage du jour de chaque joueur entré. Sans
     * lui, le premier ennemi vaincu d'une partie lisait le fichier du journal et les règles du fuseau (pic mesuré de
     * 12,7 ms sur le thread serveur).
     */
    @Override
    public void started(RunInstance run) {
        MinecraftServer server = run.level().map(level -> level.getServer()).orElse(null);
        if (server == null) {
            return;
        }
        for (RunPlayer member : run.run().players()) {
            log(server, member.id());
        }
    }

    /** Démarrage du serveur : journal des quêtes et règles du fuseau chargés avant la première partie. */
    public void warm(MinecraftServer server) {
        QuestStore.get(server);
        checkedDay = today();
    }

    /** Envois groupés et changement de jour ; sort tout de suite sans envoi en attente ni joueur connecté. */
    public void tick(MinecraftServer server) {
        int tick = server.getTickCount();
        if (pending.isEmpty() && (tick % DAY_CHECK_TICKS != 0 || server.getPlayerCount() == 0)) {
            return;
        }
        if (tick % FLUSH_TICKS == 0 && !pending.isEmpty()) {
            for (UUID id : List.copyOf(pending)) {
                ServerPlayer player = runs.player(id);
                if (player != null) {
                    send(player, QuestState.NONE, -1);
                }
            }
            pending.clear();
        }
        if (tick % DAY_CHECK_TICKS == 0) {
            long day = today();
            if (checkedDay != Long.MIN_VALUE && day != checkedDay) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    log(player.server, player.getUUID());
                    send(player, QuestState.RENEWED, -1);
                }
            }
            checkedDay = day;
        }
    }

    // ---------------------------------------------------------------- journal

    public Answer onAction(ServerPlayer player, QuestAction action) {
        if (!actions.tryAcquire(player.getUUID(), player.server.getTickCount())) {
            return Answer.LIMITED;
        }
        return switch (action.action()) {
            case QuestAction.REQUEST -> {
                send(player, QuestState.NONE, -1);
                yield Answer.OK;
            }
            case QuestAction.CLAIM -> claim(player, action.value());
            case QuestAction.TITLE -> {
                if (!log(player.server, player.getUUID()).wear(action.value())) {
                    yield Answer.INVALID;
                }
                QuestStore.get(player.server).setDirty(player.getUUID());
                send(player, QuestState.NONE, -1);
                yield Answer.OK;
            }
            default -> Answer.INVALID;
        };
    }

    /** Réclame une quête finie : récompense donnée une seule fois, hors partie. */
    public Answer claim(ServerPlayer player, String quest) {
        if (runs.isInside(player)) {
            return Answer.IN_RUN;
        }
        QuestLog log = log(player.server, player.getUUID());
        QuestLog.Entry entry = log.entry(quest).orElse(null);
        QuestDefinition definition = definition(quest).orElse(null);
        if (entry == null || definition == null || log.status(entry, definition) != QuestLog.Status.READY) {
            return Answer.INVALID;
        }
        if (definition.reward().xp() > 0 && !QuestRewards.hasClass(player)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "arcadia_dungeon.quest.answer.no_class"), true);
            return Answer.NO_CLASS;
        }
        if (log.claim(quest, lookup).isEmpty()) {
            return Answer.INVALID;
        }
        QuestStore.get(player.server).setDirty(player.getUUID());
        QuestRewards.give(player, definition);
        ArcadiaDungeon.LOGGER.info("quest event=claimed player={} quest={}", player.getUUID(), quest);
        send(player, QuestState.CLAIMED, 0, quest);
        return Answer.OK;
    }

    /** Envoie le journal ; {@code toastIndex} 0 avec une quête nommée la retrouve dans la liste. */
    public void send(ServerPlayer player, int toast, int toastIndex) {
        send(player, toast, toastIndex, null);
    }

    private void send(ServerPlayer player, int toast, int toastIndex, String quest) {
        send.accept(player, QuestStates.build(this, log(player.server, player.getUUID()), toast, quest,
                toastIndex));
    }

    public void forget(UUID player) {
        actions.forget(player);
        pending.remove(player);
    }

    public void clear() {
        actions.clear();
        pending.clear();
        downed.clear();
        checkedDay = Long.MIN_VALUE;
    }
}
