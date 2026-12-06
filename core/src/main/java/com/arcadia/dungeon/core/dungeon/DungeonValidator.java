package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;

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
        checkId("dungeon_id_invalid", id, problems);
        checkId("dungeon_kit_id_invalid", kit, problems);
        if (nameKey.isBlank() || descriptionKey.isBlank()) {
            problems.add(Problem.of("dungeon_name_keys"));
        }
        if (players.min() < 1 || players.max() > PlayerRange.LIMIT || players.min() > players.max()) {
            problems.add(Problem.of("dungeon_players_range", PlayerRange.LIMIT));
        }
        if (lives < 1 || lives > MAX_LIVES) {
            problems.add(Problem.of("dungeon_lives_range", MAX_LIVES));
        }
        if (respawnDelayTicks < 0) {
            problems.add(Problem.of("dungeon_respawn_delay_seconds_negative"));
        }
        if (maxDurationTicks < 1) {
            problems.add(Problem.of("dungeon_max_duration_seconds_positive"));
        }
        for (String command : blockedCommands) {
            if (!COMMAND.matcher(command).matches()) {
                problems.add(Problem.of("dungeon_blocked_commands_name", command));
            }
        }
        if (mobGroups.isEmpty()) {
            problems.add(Problem.of("dungeon_mob_groups_empty"));
        }
        for (MobGroup group : mobGroups) {
            checkMobs(group.entity(), group.count(), problems);
            if (group.weight() < 1 || group.weight() > MAX_WEIGHT) {
                problems.add(group.entity() + " : " + Problem.of("dungeon_weight_range", MAX_WEIGHT));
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
                problems.add(Problem.of("dungeon_difficulty_range"));
                break;
            }
        }
        if (!rooms.isKit()) {
            if (rooms.minPieces() < 3 || rooms.maxPieces() < rooms.minPieces()
                    || rooms.maxPieces() > RoomLimits.MAX_PIECES) {
                problems.add(Problem.of("dungeon_rooms_range", RoomLimits.MAX_PIECES));
            }
            if (rooms.minBossDepth() < 2 || rooms.minBossDepth() >= rooms.maxPieces()) {
                problems.add(Problem.of("dungeon_rooms_boss_depth"));
            }
        }
        return problems;
    }

    /** Bornes du bloc {@code atmosphere} (facultatif). */
    static List<String> atmosphere(Atmosphere atmosphere) {
        return atmosphere.problems();
    }

    private static void checkBoss(BossDefinition boss, List<String> problems) {
        checkEnemy("dungeon_boss_id_invalid", boss.entity(), problems);
        if (boss.nameKey().isBlank()) {
            problems.add(Problem.of("dungeon_boss_name_empty"));
        }
        if (!(boss.health() >= 1 && boss.health() <= DungeonDefinition.MAX_HEALTH)) {
            problems.add(Problem.of("dungeon_boss_health_range"));
        }
        if (!(boss.damage() >= 0 && boss.damage() <= MAX_DAMAGE)) {
            problems.add(Problem.of("dungeon_boss_damage_range"));
        }
        // Bornes de l'attribut de taille de Minecraft.
        if (!(boss.scale() >= 0.0625 && boss.scale() <= 16)) {
            problems.add(Problem.of("dungeon_boss_scale_range"));
        }
        PhaseTwo phase = boss.phaseTwo();
        if (!(phase.healthThreshold() > 0 && phase.healthThreshold() < 1)) {
            problems.add(Problem.of("dungeon_boss_health_threshold"));
        }
        for (EffectSpec effect : phase.effects()) {
            checkId("dungeon_effect_id_invalid", effect.effect(), problems);
            if (effect.amplifier() < 0 || effect.amplifier() > 255) {
                problems.add(effect.effect() + " : " + Problem.of("dungeon_amplifier_range"));
            }
        }
        for (Reinforcement reinforcement : phase.reinforcements()) {
            checkMobs(reinforcement.entity(), reinforcement.count(), problems);
        }
    }

    private static void checkRewards(RewardDefinition rewards, List<String> problems) {
        for (int xp : new int[] {rewards.xpPerRoom(), rewards.xpBoss(), rewards.xpVictory()}) {
            if (xp < 0 || xp > MAX_XP) {
                problems.add(Problem.of("dungeon_rewards_xp_range", MAX_XP));
                break;
            }
        }
        if (!(rewards.defeatXpFraction() >= 0 && rewards.defeatXpFraction() <= 1)) {
            problems.add(Problem.of("dungeon_defeat_xp_fraction"));
        }
        for (ItemReward item : rewards.items()) {
            checkId("dungeon_item_id_invalid", item.item(), problems);
            if (item.count() < 1 || item.count() > MAX_ITEMS) {
                problems.add(item.item() + " : " + Problem.of("dungeon_item_count_range", MAX_ITEMS));
            }
        }
    }

    private static void checkMobs(String entity, int count, List<String> problems) {
        checkEnemy("dungeon_entity_id_invalid", entity, problems);
        if (count < 1 || count > MAX_MOBS) {
            problems.add(entity + " : " + Problem.of("dungeon_mob_count_range", MAX_MOBS));
        }
    }

    private static void checkScaling(String name, Scaling scaling, List<String> problems) {
        for (double value : new double[] {scaling.count(), scaling.health(), scaling.damage()}) {
            if (!(value >= 0 && value <= MAX_SCALING)) {
                problems.add(name + " : " + Problem.of("dungeon_scaling_range"));
                break;
            }
        }
    }

    /** Clé d'ennemi : id d'entité ({@code ns:chemin}) ou ennemi générique ({@code custom:ns:chemin}). */
    private static void checkEnemy(String code, String id, List<String> problems) {
        String prefix = com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition.KEY_PREFIX;
        if (!Identifiers.isNamespaced(id != null && id.startsWith(prefix) ? id.substring(prefix.length()) : id)) {
            problems.add(Problem.of(code, id));
        }
    }

    private static void checkId(String code, String id, List<String> problems) {
        if (!Identifiers.isNamespaced(id)) {
            problems.add(Problem.of(code, id));
        }
    }
}
