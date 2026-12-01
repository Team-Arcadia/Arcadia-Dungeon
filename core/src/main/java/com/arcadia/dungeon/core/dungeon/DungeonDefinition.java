package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.generation.SeededRandom;
import com.arcadia.dungeon.core.json.DataException;

import java.util.List;
import java.util.Locale;

/**
 * Un donjon jouable : {@code data/<ns>/dungeon/<id>.json}.
 *
 * @param id              identifiant complet, par exemple {@code arcadia_dungeon:test}
 * @param kit             identifiant du kit de pièces
 * @param lives           vies partagées par le groupe
 * @param blockedCommands noms de commandes refusées pendant la partie, en minuscules, sans barre
 * @param perExtraPlayer  multiplicateurs ajoutés par joueur au-delà du premier
 * @param perDepth        multiplicateurs ajoutés par passage de porte depuis le départ
 * @param difficulty      multiplicateurs du donjon (vie, dégâts, butin)
 * @param rooms           nombre de salles et profondeur du boss, ou {@link RoomLimits#KIT}
 * @param enabled         faux : le donjon n'est ni proposé ni lancé
 * @param atmosphere      ciel, brouillard et ambiance propres au donjon, {@link Atmosphere#NONE} : rendu habituel
 */
public record DungeonDefinition(String id, String nameKey, String descriptionKey, String kit,
                                PlayerRange players, int lives, int respawnDelayTicks, int maxDurationTicks,
                                List<String> blockedCommands, List<MobGroup> mobGroups,
                                Scaling perExtraPlayer, Scaling perDepth,
                                BossDefinition boss, RewardDefinition rewards, Difficulty difficulty,
                                RoomLimits rooms, boolean enabled, Atmosphere atmosphere) {

    /** Maximum de l'attribut de vie dans Minecraft. */
    static final double MAX_HEALTH = 1024;

    public DungeonDefinition {
        blockedCommands = List.copyOf(blockedCommands);
        mobGroups = List.copyOf(mobGroups);
        List<String> problems = DungeonValidator.problems(id, nameKey, descriptionKey, kit, players, lives,
                respawnDelayTicks, maxDurationTicks, blockedCommands, mobGroups, perExtraPlayer, perDepth,
                boss, rewards);
        problems.addAll(DungeonValidator.extras(difficulty, rooms));
        if (atmosphere == null) {
            atmosphere = Atmosphere.NONE;
        }
        problems.addAll(DungeonValidator.atmosphere(atmosphere));
        if (!problems.isEmpty()) {
            throw new DataException(String.join(" ; ", problems));
        }
    }

    /** Donjon sans bloc {@code atmosphere}. */
    public DungeonDefinition(String id, String nameKey, String descriptionKey, String kit,
                             PlayerRange players, int lives, int respawnDelayTicks, int maxDurationTicks,
                             List<String> blockedCommands, List<MobGroup> mobGroups,
                             Scaling perExtraPlayer, Scaling perDepth,
                             BossDefinition boss, RewardDefinition rewards, Difficulty difficulty,
                             RoomLimits rooms, boolean enabled) {
        this(id, nameKey, descriptionKey, kit, players, lives, respawnDelayTicks, maxDurationTicks, blockedCommands,
                mobGroups, perExtraPlayer, perDepth, boss, rewards, difficulty, rooms, enabled, Atmosphere.NONE);
    }

    /** Groupe de mobs d'une salle : toujours le même pour une seed et une salle données. */
    public MobGroup mobGroup(long seed, int room) {
        int total = 0;
        for (MobGroup group : mobGroups) {
            total += group.weight();
        }
        int draw = SeededRandom.stream(seed, "room_mobs", room).nextInt(total);
        for (MobGroup group : mobGroups) {
            draw -= group.weight();
            if (draw < 0) {
                return group;
            }
        }
        throw new IllegalStateException("tirage hors des poids");
    }

    /** Nombre de mobs à faire apparaître pour un nombre de base {@code base}, au moins 1. */
    public int mobCount(int base, int playerCount, int depth) {
        double factor = 1 + perExtraPlayer.count() * extra(playerCount) + perDepth.count() * depth;
        return (int) Math.max(1, Math.round(base * factor));
    }

    /** Facteur appliqué aux points de vie des mobs. */
    public double healthMultiplier(int playerCount, int depth) {
        return (1 + perExtraPlayer.health() * extra(playerCount) + perDepth.health() * depth) * difficulty.health();
    }

    /** Facteur appliqué aux dégâts des mobs. */
    public double damageMultiplier(int playerCount, int depth) {
        return (1 + perExtraPlayer.damage() * extra(playerCount) + perDepth.damage() * depth) * difficulty.damage();
    }

    /** Points de vie du boss : seul le nombre de joueurs les change. */
    public double bossHealth(int playerCount) {
        return Math.min(MAX_HEALTH, boss.health() * healthMultiplier(playerCount, 0));
    }

    /** Dégâts du boss : seul le nombre de joueurs les change. */
    public double bossDamage(int playerCount) {
        return boss.damage() * damageMultiplier(playerCount, 0);
    }

    /** Récompenses de fin, expérience et nombre d'objets multipliés par la part de butin de la difficulté. */
    public RewardDefinition scaledRewards() {
        double loot = difficulty.loot();
        if (loot == 1) {
            return rewards;
        }
        List<ItemReward> items = new java.util.ArrayList<>(rewards.items().size());
        for (ItemReward item : rewards.items()) {
            items.add(new ItemReward(item.item(), (int) Math.max(1, Math.min(99, Math.round(item.count() * loot)))));
        }
        return new RewardDefinition(scale(rewards.xpPerRoom(), loot), scale(rewards.xpBoss(), loot),
                scale(rewards.xpVictory(), loot), rewards.defeatXpFraction(), items);
    }

    private static int scale(int xp, double factor) {
        return (int) Math.min(Integer.MAX_VALUE, Math.round(xp * factor));
    }

    /**
     * Vrai si la ligne de commande est interdite en partie. L'espace de noms est ignoré :
     * {@code /minecraft:tp} est refusée comme {@code /tp}.
     */
    public boolean blocksCommand(String commandLine) {
        String text = commandLine.strip();
        if (text.startsWith("/")) {
            text = text.substring(1);
        }
        int end = 0;
        while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
            end++;
        }
        String root = text.substring(0, end).toLowerCase(Locale.ROOT);
        return blockedCommands.contains(root.substring(root.indexOf(':') + 1));
    }

    private static int extra(int playerCount) {
        return Math.max(0, playerCount - 1);
    }
}
