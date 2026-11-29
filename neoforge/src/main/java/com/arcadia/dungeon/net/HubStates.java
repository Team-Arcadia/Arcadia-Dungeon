package com.arcadia.dungeon.net;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Construit l'Ã©tat du hub d'un joueur Ã  partir des donnÃ©es du serveur. */
public final class HubStates {

    private HubStates() {}

    public static HubState build(RunManager runs, ServerPlayer player) {
        return build(runs, player, false);
    }

    public static HubState build(RunManager runs, ServerPlayer player, boolean open) {
        PlayerProgress progress = ProfileStore.get(player.server).get(player.getUUID());
        List<HubState.ClassEntry> classes = new ArrayList<>();
        runs.classes().all().stream().sorted(Comparator.comparing(ClassDefinition::id)).limit(Wire.MAX_LIST)
                .forEach(definition -> classes.add(classEntry(definition, progress.xp(definition.id()))));
        List<HubState.DungeonEntry> dungeons = new ArrayList<>();
        runs.dungeons().all().stream().sorted(Comparator.comparing(DungeonDefinition::id)).limit(Wire.MAX_LIST)
                .forEach(definition -> dungeons.add(new HubState.DungeonEntry(definition.id(),
                        definition.nameKey(), definition.descriptionKey(), definition.players().min(),
                        definition.players().max(), progress.record(definition.id()).orElse(-1))));
        List<HubState.LobbyEntry> lobbies = new ArrayList<>();
        int current = -1;
        UUID self = player.getUUID();
        for (RunInstance run : runs.runs()) {
            if (lobbies.size() == Wire.MAX_LIST) {
                break;
            }
            if (run.run().isMember(self)) {
                current = lobbies.size();
            }
            lobbies.add(lobby(runs, run));
        }
        return new HubState(progress.selected().orElse(""), classes, dungeons, lobbies, current, open);
    }

    static HubState.ClassEntry classEntry(ClassDefinition definition, int xp) {
        int level = Levels.levelFor(xp);
        List<HubState.SkillEntry> skills = new ArrayList<>();
        for (int slot = 0; slot < ClassDefinition.SKILL_SLOTS; slot++) {
            SkillDefinition skill = definition.skill(slot);
            skills.add(new HubState.SkillEntry(skill.nameKey(), skill.descriptionKey(),
                    (int) Math.round(skill.cost()), definition.cooldownTicks(slot)));
        }
        HubState.SkillEntry passive = new HubState.SkillEntry(definition.passive().nameKey(),
                definition.passive().descriptionKey(), 0, 0);
        return new HubState.ClassEntry(definition.id(), definition.nameKey(), definition.descriptionKey(), level,
                Levels.xpIntoLevel(xp), Levels.xpForNextLevel(xp),
                (int) Math.round(definition.stats().healthAt(level)),
                (int) Math.round(definition.stats().energyAt(level)), passive, skills);
    }

    private static HubState.LobbyEntry lobby(RunManager runs, RunInstance run) {
        List<HubState.Member> members = new ArrayList<>();
        // HÃ´te en premier.
        List<RunPlayer> players = new ArrayList<>(run.run().players());
        players.sort(Comparator.comparing((RunPlayer member) -> !member.id().equals(run.run().host())));
        for (RunPlayer member : players) {
            ServerPlayer online = runs.player(member.id());
            String name = online == null ? member.id().toString().substring(0, 8) : online.getGameProfile().getName();
            String classKey = runs.classes().get(member.classId()).map(ClassDefinition::nameKey).orElse("");
            members.add(new HubState.Member(name, classKey, run.isReady(member.id())));
        }
        return new HubState.LobbyEntry(run.run().host(), run.definition().nameKey(),
                Long.toString(run.run().seed()), run.phase().ordinal(), run.definition().players().max(), members);
    }
}
