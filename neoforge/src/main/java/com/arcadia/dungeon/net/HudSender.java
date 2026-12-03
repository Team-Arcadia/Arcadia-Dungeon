package com.arcadia.dungeon.net;

import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.run.Run;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.skill.Familiars;
import com.arcadia.dungeon.skill.SkillService;
import com.arcadia.dungeon.skill.SkillState;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerBossEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Envoie {@link RunHud} : toutes les {@value #INTERVAL} ticks, et aussitôt qu'un état discret change
 * (vies, salles, chute, boss, compétence lancée). Entre deux envois, la comparaison se fait sur des
 * entiers déjà alloués : rien n'est construit tant que rien n'est envoyé.
 */
public final class HudSender implements RunListener {

    public static final int INTERVAL = 10;
    /** lives, roomsCleared, downed, bossStarted, phaseTwo, cooldown 0, cooldown 1, dernier envoi. */
    private static final int FIELDS = 8;
    private static final int LAST_SENT = 7;

    private final RunManager runs;
    private final SkillService skills;
    private final CombatTracker combat;
    private final Map<UUID, long[]> sent = new HashMap<>();
    /** Zones des actes par partie, pour l'acte du joueur ; oubliées avec la partie. */
    private final Map<RunInstance, ActZones> acts = new java.util.WeakHashMap<>();
    private BiConsumer<ServerPlayer, CustomPacketPayload> sink;

    public HudSender(RunManager runs, SkillService skills, CombatTracker combat) {
        this.runs = runs;
        this.skills = skills;
        this.combat = combat;
    }

    void useSink(BiConsumer<ServerPlayer, CustomPacketPayload> sink) {
        this.sink = sink;
    }

    @Override
    public void playerEntered(RunInstance run, ServerPlayer player) {
        markDirty(player.getUUID());
    }

    @Override
    public void playerLeaving(RunInstance run, ServerPlayer player) {
        forget(player.getUUID());
    }

    @Override
    public void tick(RunInstance run) {
        Run state = run.run();
        List<RunPlayer> members = state.players();
        for (int i = 0; i < members.size(); i++) {
            RunPlayer member = members.get(i);
            if (!run.hasEntered(member.id())) {
                continue;
            }
            ServerPlayer player = runs.player(member.id());
            if (player == null) {
                continue;
            }
            long now = player.server.getTickCount();
            long[] last = sent.computeIfAbsent(member.id(), id -> new long[FIELDS]);
            SkillState skill = skills.state(member.id()).orElse(null);
            int cooldown0 = skill == null ? 0 : skill.cooldown(0);
            int cooldown1 = skill == null ? 0 : skill.cooldown(1);
            boolean changed = last[0] != state.livesLeft() || last[1] != state.roomsCleared()
                    || last[2] != (member.downed() ? 1 : 0) || last[3] != (state.bossStarted() ? 1 : 0)
                    || last[4] != (state.bossInPhaseTwo() ? 1 : 0)
                    // Une recharge qui remonte : la compétence vient d'être lancée.
                    || cooldown0 > last[5] || cooldown1 > last[6];
            last[5] = cooldown0;
            last[6] = cooldown1;
            if (!changed && now - last[LAST_SENT] < INTERVAL && now >= last[LAST_SENT]) {
                continue;
            }
            last[0] = state.livesLeft();
            last[1] = state.roomsCleared();
            last[2] = member.downed() ? 1 : 0;
            last[3] = state.bossStarted() ? 1 : 0;
            last[4] = state.bossInPhaseTwo() ? 1 : 0;
            last[LAST_SENT] = now;
            sink.accept(player, build(run, member, skill));
        }
    }

    /** Le prochain tick enverra le HUD de ce joueur. */
    public void markDirty(UUID player) {
        long[] last = sent.get(player);
        if (last != null) {
            last[LAST_SENT] = Long.MIN_VALUE / 2;
            last[0] = -1;
        }
    }

    public void forget(UUID player) {
        sent.remove(player);
    }

    public void clear() {
        sent.clear();
    }

    /** L'état de la partie vu par un joueur. */
    public RunHud build(RunInstance run, RunPlayer self, SkillState skill) {
        Run state = run.run();
        List<String> keys = new ArrayList<>(ClassDefinition.SKILL_SLOTS);
        List<Integer> cooldowns = new ArrayList<>(ClassDefinition.SKILL_SLOTS);
        List<Integer> cooldownMax = new ArrayList<>(ClassDefinition.SKILL_SLOTS);
        if (skill != null) {
            for (int slot = 0; slot < ClassDefinition.SKILL_SLOTS; slot++) {
                keys.add(skill.skill(slot).nameKey());
                cooldowns.add(skill.cooldown(slot));
                cooldownMax.add(skill.cooldownMax(slot));
            }
        }
        List<RunHud.Mate> party = new ArrayList<>();
        for (RunPlayer member : state.players()) {
            ServerPlayer player = runs.player(member.id());
            String name = player == null ? member.id().toString().substring(0, 8) : player.getGameProfile().getName();
            float health = player == null ? 0 : player.getHealth();
            float maxHealth = player == null ? 1 : player.getMaxHealth();
            party.add(new RunHud.Mate(name, health, maxHealth, member.downed()));
        }
        float bossProgress = -1;
        if (state.bossStarted()) {
            Optional<ServerBossEvent> bar = combat.bossBar(run);
            bossProgress = bar.map(ServerBossEvent::getProgress).orElse(1f);
        }
        return new RunHud(state.livesLeft(), run.definition().lives(), state.elapsedTicks(), state.remainingTicks(),
                state.roomsCleared(), state.roomsTotal(), skill == null ? 0 : (float) skill.energy(),
                skill == null ? 0 : (float) skill.maxEnergy(), keys, cooldowns, cooldownMax,
                self.downed() ? self.respawnTicks() : 0, party, run.definition().boss().nameKey(), bossProgress,
                state.bossInPhaseTwo(), familiar(self.id()), act(run, runs.player(self.id())));
    }

    /** Acte de la pièce où se tient le joueur (zones de la partie calculées une fois), vide sinon. */
    private String act(RunInstance run, ServerPlayer player) {
        if (player == null) {
            return "";
        }
        ActZones zones = acts.computeIfAbsent(run, com.arcadia.dungeon.marker.DecorSync::zones);
        List<ActZones.Zone> list = zones.zones();
        for (int i = 0; i < list.size(); i++) {
            ActZones.Zone zone = list.get(i);
            if (zone.holds(player.getX(), player.getY(), player.getZ())) {
                return zone.act().length() > RunHud.MAX_ACT ? zone.act().substring(0, RunHud.MAX_ACT) : zone.act();
            }
        }
        return "";
    }

    private RunHud.Familiar familiar(UUID owner) {
        Familiars familiars = skills.familiars();
        if (!familiars.has(owner)) {
            return RunHud.Familiar.NONE;
        }
        FamiliarEntity entity = familiars.of(owner);
        if (entity == null) {
            return new RunHud.Familiar(0, 1, familiars.respawnLeft(owner), familiars.respawnTotal(owner), false);
        }
        return new RunHud.Familiar(entity.getHealth(), entity.getMaxHealth(), 0, familiars.respawnTotal(owner),
                entity.isRecalled());
    }
}
