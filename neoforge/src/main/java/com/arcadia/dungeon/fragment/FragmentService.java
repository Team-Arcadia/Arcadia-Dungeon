package com.arcadia.dungeon.fragment;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.block.FragmentSteleBlockEntity;
import com.arcadia.dungeon.core.fragment.FragmentDefinition;
import com.arcadia.dungeon.core.fragment.FragmentParser;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.net.FragmentState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Fragments de récit : données ({@code dungeon_fragment}), lecture d'une stèle au clic (serveur autoritaire), codex de
 * chaque joueur envoyé à la connexion, au rechargement et à chaque lecture. Le titre et le texte d'un fragment ne
 * partent vers un joueur qu'une fois qu'il l'a découvert. Aucun travail au tick.
 */
public final class FragmentService {

    /** Distance de lecture au plus (blocs, depuis les yeux). */
    static final double REACH = 6;
    /** Ticks de jeu entre deux lectures d'un même joueur. */
    static final int INTERVAL = 10;

    private final DataRegistry<FragmentDefinition> definitions = new DataRegistry<>("dungeon_fragment",
            FragmentParser::parse, fragment -> java.util.List.of());
    private final Map<UUID, Long> lastUse = new HashMap<>();
    private BiConsumer<ServerPlayer, FragmentState> out = (player, state) -> {};

    public DataRegistry<FragmentDefinition> definitions() {
        return definitions;
    }

    public void use(BiConsumer<ServerPlayer, FragmentState> out) {
        this.out = out == null ? (player, state) -> {} : out;
    }

    /**
     * Clic droit d'un joueur sur un bloc : stèle de fragment, lue pour lui.
     *
     * @return vrai si le clic est pris
     */
    public boolean onUse(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR
                || !(player.level().getBlockState(pos).getBlock() instanceof FragmentSteleBlock)) {
            return false;
        }
        if (!(player.level().getBlockEntity(pos) instanceof FragmentSteleBlockEntity stele)) {
            return true;
        }
        if (player.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH) {
            return true;
        }
        long now = player.serverLevel().getGameTime();
        Long last = lastUse.get(player.getUUID());
        if (last != null && now - last < INTERVAL && now >= last) {
            return true;
        }
        lastUse.put(player.getUUID(), now);
        read(player, stele.fragment());
        return true;
    }

    /**
     * Lit un fragment pour ce joueur : découvert s'il ne l'était pas (expérience donnée une fois), puis écran de lecture.
     *
     * @return l'expérience gagnée (0 : déjà lu, ou fragment inconnu)
     */
    public int read(ServerPlayer player, String id) {
        FragmentDefinition fragment = definitions.get(id).orElse(null);
        if (fragment == null) {
            player.displayClientMessage(Component.translatable("arcadia_dungeon.fragment.unknown"), true);
            ArcadiaDungeon.LOGGER.warn("fragment event=unknown player={} id={}", player.getUUID(), id);
            return 0;
        }
        int xp = discover(player, fragment);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.FRAGMENT_READ.get(), SoundSource.BLOCKS, 0.7F, xp > 0 ? 1.0F : 1.15F);
        out.accept(player, state(player.getUUID(), fragment.id(), xp));
        return xp;
    }

    /** @return l'expérience gagnée (0 si le fragment était déjà connu du joueur) */
    int discover(ServerPlayer player, FragmentDefinition fragment) {
        UUID id = player.getUUID();
        if (!FragmentStore.get(player.server).add(id, fragment.id())) {
            return 0;
        }
        ProfileStore profiles = ProfileStore.get(player.server);
        profiles.get(id).selected().ifPresent(classId -> {
            if (fragment.xp() > 0) {
                profiles.update(id, progress -> progress.addXp(classId, fragment.xp()));
            }
        });
        ArcadiaDungeon.LOGGER.info("fragment event=discovered player={} id={} xp={}", id, fragment.id(), fragment.xp());
        return fragment.xp();
    }

    /** Envoie son codex au joueur (connexion, rechargement des données). */
    public void sync(ServerPlayer player) {
        out.accept(player, state(player.getUUID(), "", 0));
    }

    /** Codex du joueur : comptes de tous les donjons, titres et textes de ses seuls fragments découverts. */
    public FragmentState state(UUID player, String open, int xp) {
        Map<String, Integer> totals = new TreeMap<>();
        List<FragmentState.Entry> entries = new ArrayList<>();
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        java.util.Set<String> found = server == null ? java.util.Set.of() : FragmentStore.get(server).discovered(player);
        for (FragmentDefinition fragment : definitions.all()) {
            totals.merge(fragment.dungeon(), 1, Integer::sum);
            if (found.contains(fragment.id())) {
                entries.add(new FragmentState.Entry(fragment.id(), fragment.dungeon(), fragment.order(), fragment.title(),
                        fragment.text()));
            }
        }
        entries.sort(Comparator.comparing(FragmentState.Entry::dungeon).thenComparingInt(FragmentState.Entry::order));
        List<FragmentState.Dungeon> dungeons = new ArrayList<>();
        totals.forEach((dungeon, total) -> dungeons.add(new FragmentState.Dungeon(dungeon, total)));
        return new FragmentState(List.copyOf(dungeons), List.copyOf(entries), open == null ? "" : open, xp);
    }

    public void forget(UUID player) {
        lastUse.remove(player);
    }

    public void clear() {
        lastUse.clear();
    }
}
