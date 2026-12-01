package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.json.Identifiers;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Règles qu'un donjon doit respecter pour être jouable. */
final class DungeonValidator {

    private static final Pattern COMMAND = Pattern.compile("[a-z0-9_.-]+");
    private static final int MAX_LIVES = 99;
    private static final int MAX_MOBS = 32;
    private static final int MAX_WEIGHT = 10_000;
    private static final int MAX_XP = 100_000;
    private static final int MAX_ITEMS = 99;
    private static final double MAX_SCALING = 10;
    private static final double MAX_DAMAGE = 2048;

    private DungeonValidator() {}

    static List<String> problems(String id, String nameKey, String descriptionKey, String kit,
                                 PlayerRange players, int lives, int respawnDelayTicks, int maxDurationTicks,
                                 List<String> blockedCommands, List<MobGroup> mobGroups,
                                 Scaling perExtraPlayer, Scaling perDepth,
                                 BossDefinition boss, RewardDefinition rewards) {
        List<String> problems = new ArrayList<>();
        checkId("donjon", id, problems);
        checkId("kit", kit, problems);
        if (nameKey.isBlank() || descriptionKey.isBlank()) {
            problems.add("name et description sont des clés de traduction non vides");
        }
        if (players.min() < 1 || players.max() > PlayerRange.LIMIT || players.min() > players.max()) {
            problems.add("players : il faut 1 <= min <= max <= " + PlayerRange.LIMIT);
        }
        if (lives < 1 || lives > MAX_LIVES) {
            problems.add("lives doit être entre 1 et " + MAX_LIVES);
        }
        if (respawnDelayTicks < 0) {
            problems.add("respawn_delay_seconds négatif");
        }
        if (maxDurationTicks < 1) {
            problems.add("max_duration_seconds doit être positif");
        }
        for (String command : blockedCommands) {
            if (!COMMAND.matcher(command).matches()) {
                problems.add("blocked_commands : nom en minuscules sans barre attendu, reçu « " + command + " »");
            }
        }
        if (mobGroups.isEmpty()) {
            problems.add("mob_groups est vide");
        }
        for (MobGroup group : mobGroups) {
            checkMobs(group.entity(), group.count(), problems);
            if (group.weight() < 1 || group.weight() > MAX_WEIGHT) {
                problems.add(group.entity() + " : weight doit être entre 1 et " + MAX_WEIGHT);
            }
        }
        checkScaling("per_extra_player", perExtraPlayer, problems);
        checkScaling("per_depth", perDepth, problems);
        checkBoss(boss, problems);
        checkRewards(rewards, problems);
        return problems;
    }

    /** Difficulté et nombre de salles. */
    static List<String> extras(Difficulty difficulty, RoomLimits rooms) {
        List<String> problems = new ArrayList<>();
        for (double value : new double[] {difficulty.health(), difficulty.damage(), difficulty.loot()}) {
            if (!(value >= Difficulty.MIN && value <= Difficulty.MAX)) {
                problems.add("difficulty : les multiplicateurs doivent être entre 0,1 et 10");
                break;
            }
        }
        if (!rooms.isKit()) {
            if (rooms.minPieces() < 3 || rooms.maxPieces() < rooms.minPieces()
                    || rooms.maxPieces() > RoomLimits.MAX_PIECES) {
                problems.add("rooms : il faut 3 <= min <= max <= " + RoomLimits.MAX_PIECES);
            }
            if (rooms.minBossDepth() < 2 || rooms.minBossDepth() >= rooms.maxPieces()) {
                problems.add("rooms : il faut 2 <= boss_depth < max");
            }
        }
        return problems;
    }

    /** Bornes du bloc {@code atmosphere} (facultatif). */
    static List<String> atmosphere(Atmosphere atmosphere) {
        return atmosphere.problems();
    }

    private static void checkBoss(BossDefinition boss, List<String> problems) {
        checkId("boss", boss.entity(), problems);
        if (boss.nameKey().isBlank()) {
            problems.add("boss : name est vide");
        }
        if (!(boss.health() >= 1 && boss.health() <= DungeonDefinition.MAX_HEALTH)) {
            problems.add("boss : health doit être entre 1 et 1024");
        }
        if (!(boss.damage() >= 0 && boss.damage() <= MAX_DAMAGE)) {
            problems.add("boss : damage doit être entre 0 et 2048");
        }
        // Bornes de l'attribut de taille de Minecraft.
        if (!(boss.scale() >= 0.0625 && boss.scale() <= 16)) {
            problems.add("boss : scale doit être entre 0,0625 et 16");
        }
        PhaseTwo phase = boss.phaseTwo();
        if (!(phase.healthThreshold() > 0 && phase.healthThreshold() < 1)) {
            problems.add("boss : health_threshold doit être entre 0 et 1, exclus");
        }
        for (EffectSpec effect : phase.effects()) {
            checkId("effet", effect.effect(), problems);
            if (effect.amplifier() < 0 || effect.amplifier() > 255) {
                problems.add(effect.effect() + " : amplifier doit être entre 0 et 255");
            }
        }
        for (Reinforcement reinforcement : phase.reinforcements()) {
            checkMobs(reinforcement.entity(), reinforcement.count(), problems);
        }
    }

    private static void checkRewards(RewardDefinition rewards, List<String> problems) {
        for (int xp : new int[] {rewards.xpPerRoom(), rewards.xpBoss(), rewards.xpVictory()}) {
            if (xp < 0 || xp > MAX_XP) {
                problems.add("rewards : l'expérience doit être entre 0 et " + MAX_XP);
                break;
            }
        }
        if (!(rewards.defeatXpFraction() >= 0 && rewards.defeatXpFraction() <= 1)) {
            problems.add("rewards : defeat_xp_fraction doit être entre 0 et 1");
        }
        for (ItemReward item : rewards.items()) {
            checkId("objet", item.item(), problems);
            if (item.count() < 1 || item.count() > MAX_ITEMS) {
                problems.add(item.item() + " : count doit être entre 1 et " + MAX_ITEMS);
            }
        }
    }

    private static void checkMobs(String entity, int count, List<String> problems) {
        checkId("entité", entity, problems);
        if (count < 1 || count > MAX_MOBS) {
            problems.add(entity + " : count doit être entre 1 et " + MAX_MOBS);
        }
    }

    private static void checkScaling(String name, Scaling scaling, List<String> problems) {
        for (double value : new double[] {scaling.count(), scaling.health(), scaling.damage()}) {
            if (!(value >= 0 && value <= MAX_SCALING)) {
                problems.add(name + " : les parts doivent être entre 0 et 10");
                break;
            }
        }
    }

    private static void checkId(String kind, String id, List<String> problems) {
        if (!Identifiers.isNamespaced(id)) {
            problems.add("identifiant de " + kind + " invalide : " + id);
        }
    }
}
