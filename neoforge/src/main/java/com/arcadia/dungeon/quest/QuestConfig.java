package com.arcadia.dungeon.quest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.quest.QuestBoard;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * Réglages serveur des quêtes (fichier {@code arcadia_dungeon-server.toml} du monde) : nombre de quêtes du jour,
 * heure et fuseau du renouvellement. L'heure et le nombre choisis au menu d'administration passent devant. Valeurs recopiées au chargement ; les défauts valent tant qu'aucun fichier
 * n'est lu.
 */
public final class QuestConfig {

    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue DAILY_COUNT;
    private static final ModConfigSpec.IntValue RESET_HOUR;
    private static final ModConfigSpec.ConfigValue<String> TIME_ZONE;

    private static volatile int dailyCount = 3;
    private static volatile int resetHour = 6;
    private static volatile ZoneId zone = ZoneId.systemDefault();
    /** Choix du menu d'administration (configuration du monde), prioritaires ; -1 : aucun. */
    private static volatile int resetHourOverride = -1;
    private static volatile int dailyCountOverride = -1;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("quests");
        DAILY_COUNT = builder.comment("Quêtes du jour tirées pour chaque joueur.")
                .defineInRange("dailyCount", 3, 1, QuestBoard.MAX_DAILY);
        RESET_HOUR = builder.comment("Heure (0 à 23) à laquelle les quêtes du jour se renouvellent.")
                .defineInRange("resetHour", 6, 0, 23);
        TIME_ZONE = builder.comment("Fuseau du renouvellement (ex. Europe/Paris, UTC) ; vide : celui du serveur.")
                .define("timeZone", "");
        builder.pop();
        com.arcadia.dungeon.mist.MistConfig.define(builder);
        com.arcadia.dungeon.server.ServerSettings.define(builder);
        SPEC = builder.build();
    }

    private QuestConfig() {}

    public static void onLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        dailyCount = DAILY_COUNT.get();
        com.arcadia.dungeon.mist.MistConfig.load();
        com.arcadia.dungeon.server.ServerSettings.load();
        resetHour = RESET_HOUR.get();
        String name = TIME_ZONE.get().trim();
        try {
            zone = name.isEmpty() ? ZoneId.systemDefault() : ZoneId.of(name);
        } catch (DateTimeException e) {
            ArcadiaDungeon.LOGGER.error("Fuseau des quêtes inconnu « {} », celui du serveur est pris", name);
            zone = ZoneId.systemDefault();
        }
    }

    public static int dailyCount() {
        int chosen = dailyCountOverride;
        return chosen > 0 ? chosen : dailyCount;
    }

    public static int resetHour() {
        int chosen = resetHourOverride;
        return chosen >= 0 ? chosen : resetHour;
    }

    /** Valeurs du fichier de réglages serveur, sans les choix du menu d'administration. */
    public static int fileResetHour() {
        return resetHour;
    }

    public static int fileDailyCount() {
        return dailyCount;
    }

    /** Choix du menu d'administration ({@code -1} : celui du fichier de réglages). */
    public static void useOverrides(int hour, int count) {
        resetHourOverride = hour;
        dailyCountOverride = count;
    }

    public static ZoneId zone() {
        return zone;
    }
}
