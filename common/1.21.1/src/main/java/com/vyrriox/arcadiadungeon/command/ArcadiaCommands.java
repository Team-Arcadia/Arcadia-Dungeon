package com.vyrriox.arcadiadungeon.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.vyrriox.arcadiadungeon.config.Messages;
import com.vyrriox.arcadiadungeon.boss.BossInstance;
import com.vyrriox.arcadiadungeon.boss.BossManager;
import com.vyrriox.arcadiadungeon.config.*;
import com.vyrriox.arcadiadungeon.dungeon.CombatTuning;
import com.vyrriox.arcadiadungeon.dungeon.*;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class ArcadiaCommands {

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_DUNGEONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    ConfigManager.getInstance().getDungeonConfigs().keySet(), builder
            );

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_BOSS_IDS = (ctx, builder) -> {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config != null) {
            return SharedSuggestionProvider.suggest(
                    config.bosses.stream().map(b -> b.id), builder
            );
        }
        return builder.buildFuture();
    };

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_OPTIONAL_BOSS_IDS = (ctx, builder) -> {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config != null) {
            return SharedSuggestionProvider.suggest(
                    config.bosses.stream().filter(b -> b.optional).map(b -> b.id), builder
            );
        }
        return builder.buildFuture();
    };

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_BOSS_BAR_COLORS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    new String[]{"RED", "BLUE", "GREEN", "YELLOW", "PURPLE", "WHITE", "PINK"}, builder
            );

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_REQUIRED_ACTIONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    new String[]{"NONE", "KILL_SUMMONS", "DESTROY_BLOCK", "INTERACT"}, builder
            );

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_EQUIP_SLOTS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    new String[]{"mainhand", "offhand", "helmet", "chestplate", "leggings", "boots"}, builder
            );

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_ONLINE_PLAYERS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    ctx.getSource().getServer().getPlayerList().getPlayers().stream().map(p -> p.getName().getString()), builder
            );

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_ATTRIBUTES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    java.util.stream.Stream.concat(
                            net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.keySet().stream().map(net.minecraft.resources.ResourceLocation::toString),
                            CombatTuning.getSpecialKeys().stream()
                    ),
                    builder
            );

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("arcadia_dungeon")
                .then(Commands.literal("admin")
                .requires(source -> source.hasPermission(2))

                // === CREATE ===
                .then(Commands.literal("create")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ArcadiaCommands::createDungeon)
                                )
                        )
                )

                // === DELETE ===
                .then(Commands.literal("delete")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::deleteDungeon)
                        )
                )

                // === LIST ===
                .then(Commands.literal("list")
                        .executes(ArcadiaCommands::listDungeons)
                )

                // === INFO ===
                .then(Commands.literal("info")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::dungeonInfo)
                        )
                )

                // === SETSPAWN ===
                .then(Commands.literal("setspawn")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::setSpawn)
                        )
                )



                // === SETDUNGEONAREA ===
                .then(Commands.literal("setdungeonarea")
                        .then(Commands.literal("pos1")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ctx -> setDungeonArea(ctx, 1))
                                )
                        )
                        .then(Commands.literal("pos2")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ctx -> setDungeonArea(ctx, 2))
                                )
                        )
                        .then(Commands.literal("clear")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ArcadiaCommands::clearDungeonArea)
                                )
                        )
                )

                // === HOLES OFF THE COURSE ===
                .then(Commands.literal("holes")
                        .then(Commands.literal("scan")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ctx -> holes(ctx, HolesAction.SCAN))
                                )
                        )
                        .then(Commands.literal("fill")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ctx -> holes(ctx, HolesAction.FILL))
                                )
                        )
                        .then(Commands.literal("undo")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ctx -> holes(ctx, HolesAction.UNDO))
                                )
                        )
                )

                // === COOLDOWN ===
                .then(Commands.literal("cooldown")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                                        .executes(ArcadiaCommands::setCooldown)
                                )
                        )
                )

                // === AVAILABILITY ===
                .then(Commands.literal("availability")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                                        .executes(ArcadiaCommands::setAvailability)
                                )
                        )
                )

                // === ANNOUNCE ===
                .then(Commands.literal("announce")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.literal("start")
                                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                .executes(ctx -> setAnnounce(ctx, "start"))
                                        )
                                )
                                .then(Commands.literal("completion")
                                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                .executes(ctx -> setAnnounce(ctx, "completion"))
                                        )
                                )
                                .then(Commands.literal("availability")
                                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                .executes(ctx -> setAnnounce(ctx, "availability"))
                                        )
                                )
                                .then(Commands.literal("availabilitymessage")
                                        .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                .executes(ArcadiaCommands::setAvailabilityMessage)
                                        )
                                )
                        )
                )

                // === SETTINGS ===
                .then(Commands.literal("settings")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.literal("maxplayers")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(1, 100))
                                                .executes(ctx -> setSetting(ctx, "maxplayers"))
                                        )
                                )
                                .then(Commands.literal("minplayers")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(1, 100))
                                                .executes(ctx -> setSetting(ctx, "minplayers"))
                                        )
                                )
                                .then(Commands.literal("recruitment")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                .executes(ctx -> setSetting(ctx, "recruitment"))
                                        )
                                )
                                .then(Commands.literal("timelimit")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                .executes(ctx -> setSetting(ctx, "timelimit"))
                                        )
                                )
                                .then(Commands.literal("pvp")
                                        .then(Commands.argument("value", BoolArgumentType.bool())
                                                .executes(ctx -> setSetting(ctx, "pvp"))
                                        )
                                )
                                .then(Commands.literal("maxdeaths")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                .executes(ctx -> setSetting(ctx, "maxdeaths"))
                                        )
                                )
                                .then(Commands.literal("teleportback")
                                        .then(Commands.argument("value", BoolArgumentType.bool())
                                                .executes(ctx -> setSetting(ctx, "teleportback"))
                                        )
                                )
                                .then(Commands.literal("wavehealthmultiplier")
                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> setSettingDouble(ctx, "wavehealthmultiplier"))
                                        )
                                )
                                .then(Commands.literal("wavedamagemultiplier")
                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> setSettingDouble(ctx, "wavedamagemultiplier"))
                                        )
                                )
                                .then(Commands.literal("wavecountmultiplier")
                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> setSettingDouble(ctx, "wavecountmultiplier"))
                                        )
                                )
                                .then(Commands.literal("difficultyscaling")
                                        .then(Commands.argument("value", BoolArgumentType.bool())
                                                .executes(ctx -> setSetting(ctx, "difficultyscaling"))
                                        )
                                )
                                .then(Commands.literal("antimonopole")
                                        .then(Commands.argument("value", BoolArgumentType.bool())
                                                .executes(ctx -> setSetting(ctx, "antimonopole"))
                                        )
                                )
                                .then(Commands.literal("antimonopolethreshold")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(1))
                                                .executes(ctx -> setSetting(ctx, "antimonopolethreshold"))
                                        )
                                )
                                .then(Commands.literal("blockteleport")
                                        .then(Commands.argument("value", BoolArgumentType.bool())
                                                .executes(ctx -> setSetting(ctx, "blockteleport"))
                                        )
                                )
                        )
                )

                // === MESSAGES ===
                .then(Commands.literal("setmessage")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.literal("start")
                                        .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                .executes(ctx -> setDungeonMessage(ctx, "start"))
                                        )
                                )
                                .then(Commands.literal("completion")
                                        .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                .executes(ctx -> setDungeonMessage(ctx, "completion"))
                                        )
                                )
                                .then(Commands.literal("fail")
                                        .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                .executes(ctx -> setDungeonMessage(ctx, "fail"))
                                        )
                                )
                                .then(Commands.literal("recruitment")
                                        .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                .executes(ctx -> setDungeonMessage(ctx, "recruitment"))
                                        )
                                )
                        )
                )

                // === RENAME ===
                .then(Commands.literal("rename")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ArcadiaCommands::renameDungeon)
                                )
                        )
                )

                // === BOSS ===
                .then(Commands.literal("boss")
                        .then(Commands.literal("add")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .then(Commands.argument("entityType", ResourceLocationArgument.id())
                                                        .then(Commands.argument("health", DoubleArgumentType.doubleArg(1))
                                                                .then(Commands.argument("damage", DoubleArgumentType.doubleArg(0))
                                                                        .executes(ArcadiaCommands::addBoss)
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("remove")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .executes(ArcadiaCommands::removeBoss)
                                        )
                                )
                        )
                        .then(Commands.literal("setname")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                                        .executes(ArcadiaCommands::setBossName)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("setspawn")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .executes(ArcadiaCommands::setBossSpawn)
                                        )
                                )
                        )
                        .then(Commands.literal("adaptive")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                        .then(Commands.argument("healthMult", DoubleArgumentType.doubleArg(0))
                                                                .then(Commands.argument("damageMult", DoubleArgumentType.doubleArg(0))
                                                                        .executes(ArcadiaCommands::setBossAdaptive)
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("bossbar")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("color", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_BAR_COLORS)
                                                        .executes(ArcadiaCommands::setBossBar)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("spawnafterwave")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(0))
                                                        .executes(ArcadiaCommands::setBossSpawnAfterWave)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("optional")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                        .executes(ArcadiaCommands::setBossOptional)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("spawnchance")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_OPTIONAL_BOSS_IDS)
                                                .then(Commands.argument("chance", DoubleArgumentType.doubleArg(0, 1))
                                                        .executes(ArcadiaCommands::setBossSpawnChance)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("spawnmessage")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                        .executes(ArcadiaCommands::setBossSpawnMessage)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("skipmessage")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_OPTIONAL_BOSS_IDS)
                                                .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                        .executes(ArcadiaCommands::setBossSkipMessage)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("spawnatstart")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                        .executes(ArcadiaCommands::setBossSpawnAtStart)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("requiredkill")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                        .executes(ArcadiaCommands::setBossRequiredKill)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("sethealth")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("health", DoubleArgumentType.doubleArg(1))
                                                        .executes(ArcadiaCommands::setBossHealth)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("setdamage")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("damage", DoubleArgumentType.doubleArg(0))
                                                        .executes(ArcadiaCommands::setBossDamage)
                                                )
                                        )
                                )
                        )

                        // === BOSS EQUIP ===
                        .then(Commands.literal("equip")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("slot", StringArgumentType.word())
                                                        .suggests(SUGGEST_EQUIP_SLOTS)
                                                        .then(Commands.argument("item", ResourceLocationArgument.id())
                                                                .executes(ArcadiaCommands::setBossEquip)
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("copyequip")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .executes(ArcadiaCommands::copyEquipToBoss)
                                        )
                                )
                        )

                        // === BOSS ATTRIBUTE ===
                        .then(Commands.literal("attribute")
                                .then(Commands.literal("set")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("attribute", ResourceLocationArgument.id())
                                                                .suggests(SUGGEST_ATTRIBUTES)
                                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg())
                                                                        .executes(ArcadiaCommands::setBossAttribute)
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("attribute", ResourceLocationArgument.id())
                                                                .suggests(SUGGEST_ATTRIBUTES)
                                                                .executes(ArcadiaCommands::removeBossAttribute)
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("list")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .executes(ArcadiaCommands::listBossAttributes)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("combat")
                                .then(Commands.literal("attackrange")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                .executes(ctx -> setBossCombatValue(ctx, CombatTuning.KEY_ATTACK_RANGE))
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("attackcooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                .executes(ctx -> setBossCombatValue(ctx, CombatTuning.KEY_ATTACK_COOLDOWN_MS))
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("aggrorange")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                .executes(ctx -> setBossCombatValue(ctx, CombatTuning.KEY_AGGRO_RANGE))
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("projectilecooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                .executes(ctx -> setBossCombatValue(ctx, CombatTuning.KEY_PROJECTILE_COOLDOWN_MS))
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgechance")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0, 1))
                                                                .executes(ctx -> setBossCombatValue(ctx, CombatTuning.KEY_DODGE_CHANCE))
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgecooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                .executes(ctx -> setBossCombatValue(ctx, CombatTuning.KEY_DODGE_COOLDOWN_MS))
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgeprojectilesonly")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("value", BoolArgumentType.bool())
                                                                .executes(ctx -> setBossCombatBool(ctx, CombatTuning.KEY_DODGE_PROJECTILES_ONLY))
                                                        )
                                                )
                                        )
                                )
                        )

                        // === BOSS PHASE ===
                        .then(Commands.literal("phase")
                                .then(Commands.literal("add")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("healthThreshold", DoubleArgumentType.doubleArg(0, 1))
                                                                        .executes(ArcadiaCommands::addPhase)
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .executes(ArcadiaCommands::removePhase)
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("set")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.literal("damage")
                                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                                .executes(ctx -> setPhaseProperty(ctx, "damage"))
                                                                        )
                                                                )
                                                                .then(Commands.literal("speed")
                                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                                .executes(ctx -> setPhaseProperty(ctx, "speed"))
                                                                        )
                                                                )
                                                                .then(Commands.literal("action")
                                                                        .then(Commands.argument("action", StringArgumentType.word())
                                                                                .suggests(SUGGEST_REQUIRED_ACTIONS)
                                                                                .executes(ctx -> setPhaseProperty(ctx, "action"))
                                                                        )
                                                                )
                                                                .then(Commands.literal("message")
                                                                        .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                                                .executes(ctx -> setPhaseProperty(ctx, "message"))
                                                                        )
                                                                )
                                                                .then(Commands.literal("invulnerable")
                                                                        .then(Commands.argument("ticks", IntegerArgumentType.integer(0))
                                                                                .executes(ctx -> setPhaseProperty(ctx, "invulnerable"))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("summon")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("entityType", ResourceLocationArgument.id())
                                                                        .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                                                .executes(ArcadiaCommands::addPhaseSummon)
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("summonequip")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("slot", StringArgumentType.word())
                                                                                .suggests(SUGGEST_EQUIP_SLOTS)
                                                                                .then(Commands.argument("item", ResourceLocationArgument.id())
                                                                                        .executes(ArcadiaCommands::setSummonEquip)
                                                                                )
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                        .then(Commands.literal("summonattribute")
                                .then(Commands.literal("set")
                                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                                        .suggests(SUGGEST_DUNGEONS)
                                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                                .suggests(SUGGEST_BOSS_IDS)
                                                                .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                        .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                                .then(Commands.argument("attribute", ResourceLocationArgument.id())
                                                                                        .suggests(SUGGEST_ATTRIBUTES)
                                                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg())
                                                                                                .executes(ArcadiaCommands::setSummonAttribute)
                                                                                        )
                                                                                )
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                        .then(Commands.literal("remove")
                                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                                        .suggests(SUGGEST_DUNGEONS)
                                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                                .suggests(SUGGEST_BOSS_IDS)
                                                                .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                        .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                                .then(Commands.argument("attribute", ResourceLocationArgument.id())
                                                                                        .suggests(SUGGEST_ATTRIBUTES)
                                                                                        .executes(ArcadiaCommands::removeSummonAttribute)
                                                                                )
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                        .then(Commands.literal("list")
                                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                                        .suggests(SUGGEST_DUNGEONS)
                                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                                .suggests(SUGGEST_BOSS_IDS)
                                                                .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                        .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                                .executes(ArcadiaCommands::listSummonAttributes)
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("combat")
                                .then(Commands.literal("attackrange")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                                .executes(ctx -> setSummonCombatValue(ctx, CombatTuning.KEY_ATTACK_RANGE))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("attackcooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                                .executes(ctx -> setSummonCombatValue(ctx, CombatTuning.KEY_ATTACK_COOLDOWN_MS))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("aggrorange")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                                .executes(ctx -> setSummonCombatValue(ctx, CombatTuning.KEY_AGGRO_RANGE))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("projectilecooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                                .executes(ctx -> setSummonCombatValue(ctx, CombatTuning.KEY_PROJECTILE_COOLDOWN_MS))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgechance")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0, 1))
                                                                                .executes(ctx -> setSummonCombatValue(ctx, CombatTuning.KEY_DODGE_CHANCE))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgecooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                                .executes(ctx -> setSummonCombatValue(ctx, CombatTuning.KEY_DODGE_COOLDOWN_MS))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgeprojectilesonly")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("bossId", StringArgumentType.word())
                                                        .suggests(SUGGEST_BOSS_IDS)
                                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("summonIndex", IntegerArgumentType.integer(0))
                                                                        .then(Commands.argument("value", BoolArgumentType.bool())
                                                                                .executes(ctx -> setSummonCombatBool(ctx, CombatTuning.KEY_DODGE_PROJECTILES_ONLY))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                )

                // === PHASE EFFECT + COMMAND ===
                .then(Commands.literal("phaseeffect")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.argument("bossId", StringArgumentType.word())
                                        .suggests(SUGGEST_BOSS_IDS)
                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("effect", ResourceLocationArgument.id())
                                                        .then(Commands.argument("duration", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("amplifier", IntegerArgumentType.integer(0))
                                                                        .executes(ArcadiaCommands::addPhaseEffect)
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                )
                .then(Commands.literal("phasecommand")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.argument("bossId", StringArgumentType.word())
                                        .suggests(SUGGEST_BOSS_IDS)
                                        .then(Commands.argument("phaseNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("cmd", StringArgumentType.greedyString())
                                                        .executes(ArcadiaCommands::addPhaseCommand)
                                                )
                                        )
                                )
                        )
                )

                // === REWARD ===
                .then(Commands.literal("reward")
                        .then(Commands.literal("add")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .then(Commands.argument("item", ResourceLocationArgument.id())
                                                        .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("chance", DoubleArgumentType.doubleArg(0, 1))
                                                                        .executes(ArcadiaCommands::addReward)
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("completion")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("item", ResourceLocationArgument.id())
                                                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("chance", DoubleArgumentType.doubleArg(0, 1))
                                                                .executes(ArcadiaCommands::addCompletionReward)
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("clear")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("bossId", StringArgumentType.word())
                                                .suggests(SUGGEST_BOSS_IDS)
                                                .executes(ArcadiaCommands::clearRewards)
                                        )
                                )
                        )
                )

                // === STOP ===
                .then(Commands.literal("stop")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::stopDungeon)
                        )
                )

                // === TP ===
                .then(Commands.literal("tp")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::teleportToDungeon)
                        )
                )

                // === FORCERESET ===
                .then(Commands.literal("forcereset")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::forceReset)
                        )
                )

                // === PROGRESS MANAGEMENT ===
                .then(Commands.literal("progress")
                        .then(Commands.literal("reset")
                                .then(Commands.argument("player", StringArgumentType.word()).suggests(SUGGEST_ONLINE_PLAYERS)
                                        .executes(ArcadiaCommands::resetPlayerProgress)
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .executes(ArcadiaCommands::resetPlayerDungeonProgress)
                                        )
                                )
                        )
                        .then(Commands.literal("set")
                                .then(Commands.argument("player", StringArgumentType.word()).suggests(SUGGEST_ONLINE_PLAYERS)
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("completions", IntegerArgumentType.integer(0))
                                                        .then(Commands.argument("bestTime", IntegerArgumentType.integer(0))
                                                                .executes(ArcadiaCommands::setPlayerProgress)
                                                        )
                                                )
                                        )
                                )
                        )
                )

                // === WAND ===
                .then(Commands.literal("wand")
                        .executes(ArcadiaCommands::giveAreaWand)
                )
                .then(Commands.literal("wallwand")
                        .executes(ArcadiaCommands::giveWallWand)
                )
                .then(Commands.literal("wand_select")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::wandSelect)
                        )
                )
                .then(Commands.literal("wall_select")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.argument("wallId", StringArgumentType.word())
                                        .executes(ArcadiaCommands::wallSelect)
                                )
                        )
                )

                // === WEEKLY ===
                .then(Commands.literal("weekly")
                        .then(Commands.literal("reward")
                                .then(Commands.argument("top", IntegerArgumentType.integer(1, 3))
                                        .then(Commands.argument("item", ResourceLocationArgument.id())
                                                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                        .executes(ArcadiaCommands::setWeeklyReward)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("resetday")
                                .then(Commands.argument("day", StringArgumentType.word())
                                        .executes(ArcadiaCommands::setWeeklyResetDay)
                                )
                        )
                        .then(Commands.literal("hour")
                                .then(Commands.argument("hour", IntegerArgumentType.integer(0, 23))
                                        .executes(ArcadiaCommands::setWeeklyHour)
                                )
                        )
                        .then(Commands.literal("info")
                                .executes(ArcadiaCommands::weeklyInfo)
                        )
                        .then(Commands.literal("reset")
                                .executes(ArcadiaCommands::weeklyForceReset)
                        )
                )

                // === TIMER WARNINGS ===
                .then(Commands.literal("timerwarnings")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.literal("add")
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1))
                                                .executes(ArcadiaCommands::addTimerWarning)
                                        )
                                )
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1))
                                                .executes(ArcadiaCommands::removeTimerWarning)
                                        )
                                )
                                .then(Commands.literal("list")
                                        .executes(ArcadiaCommands::listTimerWarnings)
                                )
                        )
                )

                // === DEBUG ===
                .then(Commands.literal("debug")
                        .then(Commands.literal("reload")
                                .executes(ArcadiaCommands::debugReload)
                        )
                        .then(Commands.literal("info")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ArcadiaCommands::debugInfo)
                                )
                        )
                        .then(Commands.literal("active")
                                .executes(ArcadiaCommands::debugActive)
                        )
                        .then(Commands.literal("validate")
                                .executes(ArcadiaCommands::debugValidate)
                        )
                        .then(Commands.literal("spawnboss")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ArcadiaCommands::debugSpawnBoss)
                                )
                        )
                        .then(Commands.literal("skipboss")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ArcadiaCommands::debugSkipBoss)
                                )
                        )
                        .then(Commands.literal("complete")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ArcadiaCommands::debugComplete)
                                )
                        )
                        .then(Commands.literal("resetcooldown")
                                .executes(ArcadiaCommands::debugResetCooldown)
                        )
                )

                // === ENABLE / DISABLE ===
                .then(Commands.literal("enable")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ctx -> toggleDungeon(ctx, true))
                        )
                )
                .then(Commands.literal("disable")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ctx -> toggleDungeon(ctx, false))
                        )
                )

                // === PROGRESSION ===
                .then(Commands.literal("progression")
                        .executes(ArcadiaCommands::showProgression)
                )

                // === TOP ===
                .then(Commands.literal("top")
                        .executes(ctx -> showTop(ctx, null))
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ctx -> showTop(ctx, StringArgumentType.getString(ctx, "dungeon")))
                        )
                )

                // === STATS ===
                .then(Commands.literal("stats")
                        .executes(ctx -> showStats(ctx, null))
                        .then(Commands.argument("player", StringArgumentType.word()).suggests(SUGGEST_ONLINE_PLAYERS)
                                .executes(ctx -> showStats(ctx, StringArgumentType.getString(ctx, "player")))
                        )
                )

                // === ORDER ===
                .then(Commands.literal("order")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.argument("number", IntegerArgumentType.integer(1))
                                        .executes(ArcadiaCommands::setOrder)
                                )
                        )
                )

                // === REQUIRE ===
                .then(Commands.literal("require")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .then(Commands.literal("none")
                                        .executes(ArcadiaCommands::clearRequirement)
                                )
                                .then(Commands.argument("required", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ArcadiaCommands::setRequirement)
                                )
                        )
                )

                // === WAVE ===
                .then(Commands.literal("wave")
                        .then(Commands.literal("add")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .executes(ArcadiaCommands::addWave)
                                        )
                                )
                        )
                        .then(Commands.literal("remove")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .executes(ArcadiaCommands::removeWave)
                                        )
                                )
                        )
                        .then(Commands.literal("mob")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("entityType", ResourceLocationArgument.id())
                                                        .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                                .executes(ArcadiaCommands::addWaveMob)
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("setmobpos")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                        .executes(ArcadiaCommands::setWaveMobPos)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("delay")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                                                        .executes(ArcadiaCommands::setWaveDelay)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("glowing")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                        .then(Commands.argument("delaySeconds", IntegerArgumentType.integer(0))
                                                                .executes(ArcadiaCommands::setWaveGlowing)
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("setmob")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                        .then(Commands.literal("health")
                                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(1))
                                                                        .executes(ctx -> setWaveMobProp(ctx, "health"))
                                                                )
                                                        )
                                                        .then(Commands.literal("damage")
                                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                        .executes(ctx -> setWaveMobProp(ctx, "damage"))
                                                                )
                                                        )
                                                        .then(Commands.literal("speed")
                                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                        .executes(ctx -> setWaveMobProp(ctx, "speed"))
                                                                )
                                                        )
                                                        .then(Commands.literal("count")
                                                                .then(Commands.argument("value", IntegerArgumentType.integer(1))
                                                                        .executes(ctx -> setWaveMobProp(ctx, "count"))
                                                                )
                                                        )
                                                        .then(Commands.literal("name")
                                                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                                                        .executes(ctx -> setWaveMobProp(ctx, "name"))
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("message")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("msg", StringArgumentType.greedyString())
                                                        .executes(ArcadiaCommands::setWaveMessage)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("list")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .executes(ArcadiaCommands::listWaves)
                                )
                        )
                        .then(Commands.literal("equip")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                        .then(Commands.argument("slot", StringArgumentType.word())
                                                                .suggests(SUGGEST_EQUIP_SLOTS)
                                                                .then(Commands.argument("item", ResourceLocationArgument.id())
                                                                        .executes(ArcadiaCommands::setWaveMobEquip)
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("copyequip")
                                .then(Commands.argument("dungeon", StringArgumentType.word())
                                        .suggests(SUGGEST_DUNGEONS)
                                        .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                        .executes(ArcadiaCommands::copyEquipToWaveMob)
                                                )
                                        )
                                )
                        )
                        // === WAVE MOB ATTRIBUTE ===
                        .then(Commands.literal("attribute")
                                .then(Commands.literal("set")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("attribute", ResourceLocationArgument.id())
                                                                        .suggests(SUGGEST_ATTRIBUTES)
                                                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg())
                                                                                .executes(ArcadiaCommands::setWaveMobAttribute)
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("attribute", ResourceLocationArgument.id())
                                                                        .suggests(SUGGEST_ATTRIBUTES)
                                                                        .executes(ArcadiaCommands::removeWaveMobAttribute)
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("list")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .executes(ArcadiaCommands::listWaveMobAttributes)
                                                        )
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("combat")
                                .then(Commands.literal("attackrange")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                        .executes(ctx -> setWaveCombatValue(ctx, CombatTuning.KEY_ATTACK_RANGE))
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("attackcooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                        .executes(ctx -> setWaveCombatValue(ctx, CombatTuning.KEY_ATTACK_COOLDOWN_MS))
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("aggrorange")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                                        .executes(ctx -> setWaveCombatValue(ctx, CombatTuning.KEY_AGGRO_RANGE))
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("projectilecooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                        .executes(ctx -> setWaveCombatValue(ctx, CombatTuning.KEY_PROJECTILE_COOLDOWN_MS))
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgechance")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0, 1))
                                                                        .executes(ctx -> setWaveCombatValue(ctx, CombatTuning.KEY_DODGE_CHANCE))
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgecooldown")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                                                        .executes(ctx -> setWaveCombatValue(ctx, CombatTuning.KEY_DODGE_COOLDOWN_MS))
                                                                )
                                                        )
                                                )
                                        )
                                )
                                .then(Commands.literal("dodgeprojectilesonly")
                                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                                .suggests(SUGGEST_DUNGEONS)
                                                .then(Commands.argument("waveNum", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("mobIndex", IntegerArgumentType.integer(0))
                                                                .then(Commands.argument("value", BoolArgumentType.bool())
                                                                        .executes(ctx -> setWaveCombatBool(ctx, CombatTuning.KEY_DODGE_PROJECTILES_ONLY))
                                                                )
                                                        )
                                                )
                                        )
                                )
                        )
                )
        ));

        // === PLAYER COMMANDS (no permission required) ===
        dispatcher.register(Commands.literal("arcadia_dungeon")
                .then(Commands.literal("start")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::startDungeon)
                        )
                )
                .then(Commands.literal("join")
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ArcadiaCommands::joinDungeon)
                        )
                )
                .then(Commands.literal("leave")
                        .executes(ArcadiaCommands::leaveDungeon)
                )
                .then(Commands.literal("abandon")
                        .executes(ArcadiaCommands::abandonDungeon)
                )
                .then(Commands.literal("progression")
                        .executes(ArcadiaCommands::showProgression)
                )
                .then(Commands.literal("top")
                        .executes(ctx -> showTop(ctx, null))
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests(SUGGEST_DUNGEONS)
                                .executes(ctx -> showTop(ctx, StringArgumentType.getString(ctx, "dungeon")))
                        )
                )
                .then(Commands.literal("stats")
                        .executes(ctx -> showStats(ctx, null))
                        .then(Commands.argument("player", StringArgumentType.word()).suggests(SUGGEST_ONLINE_PLAYERS)
                                .executes(ctx -> showStats(ctx, StringArgumentType.getString(ctx, "player")))
                        )
                )
                .then(Commands.literal("status")
                        .executes(ArcadiaCommands::showStatus)
                )
        );
    }

    // === COMMAND IMPLEMENTATIONS ===

    private static int createDungeon(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "id");
        String name = StringArgumentType.getString(ctx, "name");

        if (ConfigManager.getInstance().getDungeon(id) != null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.dungeon.exists", "id", id));
            return 0;
        }

        DungeonConfig config = new DungeonConfig(id, name);

        // Set spawn to player position if available
        if (ctx.getSource().getPlayer() != null) {
            ServerPlayer player = ctx.getSource().getPlayer();
            config.spawnPoint = new SpawnPointConfig(
                    player.level().dimension().location().toString(),
                    player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getXRot()
            );
        }

        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.created", "name", name, "id", id)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int deleteDungeon(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        if (ConfigManager.getInstance().deleteDungeon(id)) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.deleted", "id", id)
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }
        ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
        return 0;
    }

    private static int listDungeons(CommandContext<CommandSourceStack> ctx) {
        Map<String, DungeonConfig> configs = ConfigManager.getInstance().getDungeonConfigs();
        if (configs.isEmpty()) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.none")
                    .withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.list.title").withStyle(ChatFormatting.GOLD), false);
        for (DungeonConfig config : configs.values()) {
            String status = Messages.text(ctx.getSource().getPlayer(), config.enabled ? "admin.list.enabled" : "admin.list.disabled");
            DungeonInstance active = DungeonManager.getInstance().getInstance(config.id);
            String running = active != null ? Messages.text(ctx.getSource().getPlayer(), "admin.list.running") : "";
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.list.line",
                    "name", config.name, "id", config.id, "status", status, "running", running
            ), false);
        }
        return 1;
    }

    private static int dungeonInfo(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }

        ctx.getSource().sendSuccess(() -> Component.literal("=== " + config.name + " ===").withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.id", "id", config.id).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.cooldown", "seconds", config.cooldownSeconds).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> (config.availableEverySeconds > 0
                        ? text(ctx.getSource(), "admin.info.available_every", "seconds", config.availableEverySeconds)
                        : text(ctx.getSource(), "admin.info.available_always")).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.teleport_back",
                        "state", Messages.text(ctx.getSource().getPlayer(), config.teleportBackOnComplete ? "admin.yes" : "admin.no")).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.announce_start",
                        "state", Messages.text(ctx.getSource().getPlayer(), config.announceStart ? "admin.yes" : "admin.no")).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.announce_end",
                        "state", Messages.text(ctx.getSource().getPlayer(), config.announceCompletion ? "admin.yes" : "admin.no")).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.max_players", "count", config.settings.maxPlayers).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.time_limit", "seconds", config.settings.timeLimitSeconds).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.spawn",
                        "dimension", config.spawnPoint.dimension, "x", (int) config.spawnPoint.x, "y", (int) config.spawnPoint.y,
                        "z", (int) config.spawnPoint.z).withStyle(ChatFormatting.GRAY), false);

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.bosses", "count", config.bosses.size()).withStyle(ChatFormatting.YELLOW), false);
        for (BossConfig boss : config.bosses) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.info.boss_line",
                            "name", boss.customName, "type", boss.entityType, "health", boss.baseHealth, "damage", boss.baseDamage, "phases", boss.phases.size(),
                            "rewards", boss.rewards.size()).withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int setSpawn(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }

        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        config.spawnPoint = new SpawnPointConfig(
                player.level().dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot()
        );
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.spawn_set")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }



    private static int setCooldown(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.cooldownSeconds = seconds;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.cooldown_set", "seconds", seconds)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setAvailability(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.availableEverySeconds = seconds;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.availability_set", "seconds", seconds)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setAnnounce(CommandContext<CommandSourceStack> ctx, String type) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        if ("start".equals(type)) {
            config.announceStart = enabled;
        } else if ("availability".equals(type)) {
            config.announceAvailability = enabled;
        } else {
            config.announceCompletion = enabled;
        }
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), enabled ? "admin.dungeon.announce_on" : "admin.dungeon.announce_off", "type", type)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setAvailabilityMessage(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        String msg = StringArgumentType.getString(ctx, "msg");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.availabilityMessage = msg;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.availability_message_set")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setSetting(CommandContext<CommandSourceStack> ctx, String setting) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }

        switch (setting) {
            case "maxplayers" -> config.settings.maxPlayers = IntegerArgumentType.getInteger(ctx, "value");
            case "minplayers" -> config.settings.minPlayers = IntegerArgumentType.getInteger(ctx, "value");
            case "recruitment" -> config.recruitmentDurationSeconds = IntegerArgumentType.getInteger(ctx, "value");
            case "timelimit" -> config.settings.timeLimitSeconds = IntegerArgumentType.getInteger(ctx, "value");
            case "pvp" -> config.settings.pvp = BoolArgumentType.getBool(ctx, "value");
            case "maxdeaths" -> config.settings.maxDeaths = IntegerArgumentType.getInteger(ctx, "value");
            case "teleportback" -> config.teleportBackOnComplete = BoolArgumentType.getBool(ctx, "value");
            case "difficultyscaling" -> config.settings.difficultyScaling = BoolArgumentType.getBool(ctx, "value");
            case "antimonopole" -> config.settings.antiMonopole = BoolArgumentType.getBool(ctx, "value");
            case "antimonopolethreshold" -> config.settings.antiMonopoleThreshold = IntegerArgumentType.getInteger(ctx, "value");
            case "blockteleport" -> config.settings.blockTeleportCommands = BoolArgumentType.getBool(ctx, "value");
        }

        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.setting.updated", "setting", setting)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setSettingDouble(CommandContext<CommandSourceStack> ctx, String setting) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        double value = DoubleArgumentType.getDouble(ctx, "value");

        switch (setting) {
            case "wavehealthmultiplier" -> config.settings.waveHealthMultiplierPerPlayer = value;
            case "wavedamagemultiplier" -> config.settings.waveDamageMultiplierPerPlayer = value;
            case "wavecountmultiplier" -> config.settings.waveCountMultiplierPerPlayer = value;
        }

        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.setting.value", "setting", setting, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === BOSS COMMANDS ===

    private static int addBoss(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String entityType = ResourceLocationArgument.getId(ctx, "entityType").toString();
        double health = DoubleArgumentType.getDouble(ctx, "health");
        double damage = DoubleArgumentType.getDouble(ctx, "damage");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        for (BossConfig existing : config.bosses) {
            if (existing.id.equals(bossId)) {
                ctx.getSource().sendFailure(text(ctx.getSource(), "admin.boss.exists", "id", bossId));
                return 0;
            }
        }

        BossConfig boss = new BossConfig(bossId, entityType, health, damage);
        boss.customName = bossId;

        if (ctx.getSource().getPlayer() != null) {
            ServerPlayer player = ctx.getSource().getPlayer();
            boss.spawnPoint = new SpawnPointConfig(
                    player.level().dimension().location().toString(),
                    player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getXRot()
            );
        }

        // Add default phase 1
        PhaseConfig phase1 = new PhaseConfig(1, 1.0);
        phase1.description = "Phase initiale";
        boss.phases.add(phase1);

        config.bosses.add(boss);
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.added", "id", bossId, "type", entityType, "health", health, "damage", damage)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int removeBoss(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        boolean removed = config.bosses.removeIf(b -> b.id.equals(bossId));
        if (removed) {
            ConfigManager.getInstance().saveDungeon(config);
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.removed", "id", bossId)
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }
        ctx.getSource().sendFailure(text(ctx.getSource(), "admin.boss.unknown", "id", bossId));
        return 0;
    }

    private static int setBossName(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String name = StringArgumentType.getString(ctx, "name");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.customName = name;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.name_set", "name", name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossSpawn(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        boss.spawnPoint = new SpawnPointConfig(
                player.level().dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot()
        );
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.spawn_set")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossAdaptive(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
        double healthMult = DoubleArgumentType.getDouble(ctx, "healthMult");
        double damageMult = DoubleArgumentType.getDouble(ctx, "damageMult");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.adaptivePower = enabled;
        boss.healthMultiplierPerPlayer = healthMult;
        boss.damageMultiplierPerPlayer = damageMult;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.adaptive",
                        "state", Messages.text(ctx.getSource().getPlayer(), enabled ? "admin.yes" : "admin.no"), "health", healthMult, "damage", damageMult)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossBar(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String color = StringArgumentType.getString(ctx, "color");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.showBossBar = true;
        boss.bossBarColor = color.toUpperCase();
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.bar_color", "color", color)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossSpawnAfterWave(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.spawnAfterWave = waveNum;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        if (waveNum == 0) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.after_all_waves", "id", bossId)
                    .withStyle(ChatFormatting.GREEN), true);
        } else {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.after_wave", "id", bossId, "wave", waveNum)
                    .withStyle(ChatFormatting.GREEN), true);
        }
        return 1;
    }

    private static int setBossOptional(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        boolean enabled = BoolArgumentType.getBool(ctx, "enabled");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.optional = enabled;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.optional",
                        "id", bossId, "state", Messages.text(ctx.getSource().getPlayer(), enabled ? "admin.yes" : "admin.no"))
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossSpawnAtStart(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        boolean enabled = BoolArgumentType.getBool(ctx, "enabled");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.spawnAtStart = enabled;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.at_start",
                        "id", bossId, "state", Messages.text(ctx.getSource().getPlayer(), enabled ? "admin.yes" : "admin.no"))
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossRequiredKill(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        boolean enabled = BoolArgumentType.getBool(ctx, "enabled");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.requiredKill = enabled;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.required_kill",
                        "id", bossId, "state", Messages.text(ctx.getSource().getPlayer(), enabled ? "admin.yes" : "admin.no"))
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossSpawnMessage(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String msg = StringArgumentType.getString(ctx, "msg");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.spawnMessage = msg;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.spawn_message_set", "id", bossId)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossSkipMessage(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String msg = StringArgumentType.getString(ctx, "msg");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.skipMessage = msg;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.skip_message_set", "id", bossId)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossSpawnChance(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        double chance = DoubleArgumentType.getDouble(ctx, "chance");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.spawnChance = chance;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.spawn_chance", "id", bossId, "chance", (int)(chance * 100))
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossHealth(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        double health = DoubleArgumentType.getDouble(ctx, "health");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.baseHealth = health;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.base_health", "id", bossId, "value", health)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossDamage(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        double damage = DoubleArgumentType.getDouble(ctx, "damage");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.baseDamage = damage;
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.base_damage", "id", bossId, "value", damage)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === DUNGEON MESSAGES ===

    private static int setDungeonMessage(CommandContext<CommandSourceStack> ctx, String type) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        String msg = StringArgumentType.getString(ctx, "msg");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        switch (type) {
            case "start" -> config.startMessage = msg;
            case "completion" -> config.completionMessage = msg;
            case "fail" -> config.failMessage = msg;
            case "recruitment" -> config.recruitmentMessage = msg;
        }
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.message_set", "type", type)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int renameDungeon(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        String name = StringArgumentType.getString(ctx, "name");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.name = name;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.renamed", "name", name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === WAVE CONFIG COMMANDS ===

    private static int setWaveDelay(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int seconds = IntegerArgumentType.getInteger(ctx, "seconds");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId)); return 0; }
        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum)); return 0; }

        wave.delayBeforeSeconds = seconds;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wave.delay", "wave", waveNum, "seconds", seconds)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setWaveGlowing(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
        int delay = IntegerArgumentType.getInteger(ctx, "delaySeconds");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId)); return 0; }
        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum)); return 0; }

        wave.glowingAfterDelay = enabled;
        wave.glowingDelaySeconds = delay;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> (enabled
                        ? text(ctx.getSource(), "admin.wave.glowing_on", "wave", waveNum, "seconds", delay)
                        : text(ctx.getSource(), "admin.wave.glowing_off", "wave", waveNum))
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setWaveMobProp(CommandContext<CommandSourceStack> ctx, String prop) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId)); return 0; }
        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum)); return 0; }
        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) { ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex)); return 0; }

        MobSpawnConfig mob = wave.mobs.get(mobIndex);
        String display;
        switch (prop) {
            case "health" -> { mob.health = DoubleArgumentType.getDouble(ctx, "value"); display = Messages.text(ctx.getSource().getPlayer(), "admin.mob.health", "value", mob.health); }
            case "damage" -> { mob.damage = DoubleArgumentType.getDouble(ctx, "value"); display = Messages.text(ctx.getSource().getPlayer(), "admin.mob.damage", "value", mob.damage); }
            case "speed" -> { mob.speed = DoubleArgumentType.getDouble(ctx, "value"); display = Messages.text(ctx.getSource().getPlayer(), "admin.mob.speed", "value", mob.speed); }
            case "count" -> { mob.count = IntegerArgumentType.getInteger(ctx, "value"); display = Messages.text(ctx.getSource().getPlayer(), "admin.mob.count", "value", mob.count); }
            case "name" -> { mob.customName = StringArgumentType.getString(ctx, "name"); display = Messages.text(ctx.getSource().getPlayer(), "admin.mob.name", "value", mob.customName); }
            default -> { return 0; }
        }

        ConfigManager.getInstance().saveDungeon(config);
        final String d = display;
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.changed", "index", mobIndex, "wave", waveNum, "change", d)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === PHASE COMMANDS ===

    private static int addPhase(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        double healthThreshold = DoubleArgumentType.getDouble(ctx, "healthThreshold");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = new PhaseConfig(phaseNum, healthThreshold);
        phase.description = "Phase " + phaseNum;
        boss.phases.add(phase);
        boss.phases.sort((a, b) -> Double.compare(b.healthThreshold, a.healthThreshold));

        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.phase.added", "phase", phaseNum, "threshold", healthThreshold * 100)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int removePhase(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boolean removed = boss.phases.removeIf(p -> p.phase == phaseNum);
        if (removed) {
            ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.phase.removed", "phase", phaseNum)
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }
        ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
        return 0;
    }

    private static int setPhaseProperty(CommandContext<CommandSourceStack> ctx, String property) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }

        switch (property) {
            case "damage" -> phase.damageMultiplier = DoubleArgumentType.getDouble(ctx, "value");
            case "speed" -> phase.speedMultiplier = DoubleArgumentType.getDouble(ctx, "value");
            case "action" -> phase.requiredAction = StringArgumentType.getString(ctx, "action");
            case "message" -> phase.phaseStartMessage = StringArgumentType.getString(ctx, "msg");
            case "invulnerable" -> {
                int seconds = IntegerArgumentType.getInteger(ctx, "ticks");
                phase.invulnerableDuringTransition = seconds > 0;
                phase.transitionDurationSeconds = seconds;
            }
        }

        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.phase.updated", "phase", phaseNum, "property", property)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int addPhaseSummon(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        String entityType = ResourceLocationArgument.getId(ctx, "entityType").toString();
        int count = IntegerArgumentType.getInteger(ctx, "count");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }

        phase.summonMobs.add(new SummonConfig(entityType, count));
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.added", "count", count, "type", entityType, "phase", phaseNum)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === REWARD COMMANDS ===

    private static int addReward(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String item = ResourceLocationArgument.getId(ctx, "item").toString();
        int count = IntegerArgumentType.getInteger(ctx, "count");
        double chance = DoubleArgumentType.getDouble(ctx, "chance");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.rewards.add(new RewardConfig(item, count, chance));
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.reward.added", "count", count, "item", item, "chance", chance * 100)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int addCompletionReward(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String item = ResourceLocationArgument.getId(ctx, "item").toString();
        int count = IntegerArgumentType.getInteger(ctx, "count");
        double chance = DoubleArgumentType.getDouble(ctx, "chance");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        config.completionRewards.add(new RewardConfig(item, count, chance));
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.reward.completion_added", "count", count, "item", item, "chance", chance * 100)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int clearRewards(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.rewards.clear();
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.reward.cleared", "id", bossId)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === DUNGEON ACTIONS ===

    private static int startDungeon(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        // The manager starts the fight itself, whichever way the run was opened.
        return DungeonManager.getInstance().startDungeon(dungeonId, player) != null ? 1 : 0;
    }

    private static int joinDungeon(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }
        return DungeonManager.getInstance().joinDungeon(dungeonId, player) ? 1 : 0;
    }

    private static int stopDungeon(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonManager.getInstance().stopDungeon(dungeonId);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.stopped", "id", dungeonId)
                .withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int teleportToDungeon(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        DungeonManager.getInstance().teleportToSpawn(player, config.spawnPoint);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.teleported", "name", config.name)
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int leaveDungeon(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        DungeonInstance instance = DungeonManager.getInstance().getPlayerDungeon(player.getUUID());
        if (instance == null) {
            ctx.getSource().sendFailure(Messages.get(player, "error.not_in_dungeon"));
            return 0;
        }

        DungeonManager.getInstance().removePlayerFromDungeon(player.getUUID());
        ctx.getSource().sendSuccess(() -> Messages.get(player, "run.you_left"), false);
        return 1;
    }

    private static int toggleDungeon(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.enabled = enabled;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), enabled ? "admin.dungeon.enabled" : "admin.dungeon.disabled", "name", config.name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === ABANDON (player, no permission) ===

    private static int abandonDungeon(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        DungeonInstance instance = DungeonManager.getInstance().getPlayerDungeon(player.getUUID());
        if (instance == null) {
            ctx.getSource().sendFailure(Messages.get(player, "error.not_in_dungeon"));
            return 0;
        }

        String dungeonName = instance.getConfig().name;
        DungeonManager.getInstance().removePlayerFromDungeon(player.getUUID());
        ctx.getSource().sendSuccess(() -> Messages.get(player, "run.you_abandoned", "dungeon", dungeonName), false);
        return 1;
    }

    // === STATUS (player) ===

    private static int showStatus(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        String uuid = player.getUUID().toString();
        PlayerProgress progress = PlayerProgressManager.getInstance()
                .getOrCreate(uuid, player.getName().getString());

        ctx.getSource().sendSuccess(() -> Messages.get(player, "status.title"), false);

        // Current dungeon
        DungeonInstance currentInstance = DungeonManager.getInstance().getPlayerDungeon(player.getUUID());
        if (currentInstance != null) {
            var cfg = currentInstance.getConfig();
            String state = switch (currentInstance.getState()) {
                case RECRUITING -> Messages.text(player, "state.recruiting", "time", currentInstance.getRecruitmentRemainingSeconds());
                case ACTIVE -> Messages.text(player, "state.active");
                case BOSS_FIGHT -> Messages.text(player, "state.boss_fight");
                case WAITING -> Messages.text(player, "state.waiting");
                default -> currentInstance.getState().toString();
            };
            int lives = currentInstance.getRemainingLives(player.getUUID());
            long elapsed = currentInstance.getElapsedSeconds();
            ctx.getSource().sendSuccess(() -> Messages.get(player, "status.current", "dungeon", cfg.name), false);
            ctx.getSource().sendSuccess(() -> Messages.get(player, "status.state", "state", state), false);
            ctx.getSource().sendSuccess(() -> Messages.get(player,
                    cfg.settings.timeLimitSeconds > 0 ? "status.time_limited" : "status.time_unlimited",
                    "time", DungeonManager.formatTime(elapsed),
                    "limit", DungeonManager.formatTime(cfg.settings.timeLimitSeconds)), false);
            ctx.getSource().sendSuccess(() -> cfg.settings.maxDeaths > 0
                    ? Messages.get(player, "status.lives", "color", lives <= 1 ? "&c" : "&a",
                            "lives", lives, "max", cfg.settings.maxDeaths)
                    : Messages.get(player, "status.lives_unlimited"), false);
            ctx.getSource().sendSuccess(() -> Messages.get(player, "status.players",
                    "count", currentInstance.getPlayerCount(), "max", cfg.settings.maxPlayers), false);
        } else {
            ctx.getSource().sendSuccess(() -> Messages.get(player, "status.current_none"), false);
        }

        ctx.getSource().sendSuccess(() -> Component.literal("").withStyle(ChatFormatting.RESET), false);
        ctx.getSource().sendSuccess(() -> Messages.get(player, "status.dungeons"), false);

        for (var entry : ConfigManager.getInstance().getDungeonConfigs().entrySet()) {
            DungeonConfig cfg = entry.getValue();
            if (!cfg.enabled) continue;

            boolean unlocked = cfg.requiredDungeon == null || cfg.requiredDungeon.isEmpty()
                    || progress.hasCompleted(cfg.requiredDungeon);
            boolean completed = progress.hasCompleted(cfg.id);

            DungeonInstance active = DungeonManager.getInstance().getInstance(cfg.id);

            String status;
            String color;

            if (!unlocked) {
                DungeonConfig req = ConfigManager.getInstance().getDungeon(cfg.requiredDungeon);
                status = Messages.text(player, "state.locked", "dungeon", req != null ? req.name : cfg.requiredDungeon);
                color = "&c";
            } else if (active != null) {
                status = active.getState() == DungeonState.RECRUITING
                        ? Messages.text(player, "state.recruiting", "time", active.getRecruitmentRemainingSeconds())
                        : Messages.text(player, "state.running_players", "count", active.getPlayerCount());
                color = "&b";
            } else {
                status = Messages.text(player, "state.available");
                color = "&a";
                if (completed) {
                    PlayerProgress.DungeonProgress dp = progress.completedDungeons.get(cfg.id);
                    if (dp != null) {
                        status = Messages.text(player, "state.record", "count", dp.completions, "time", formatTime(dp.bestTimeSeconds));
                    }
                }
            }

            final String fStatus = status;
            final String fColor = color;
            ctx.getSource().sendSuccess(() -> Messages.get(player, "status.dungeon_line",
                    "dungeon", cfg.name, "color", fColor, "status", fStatus), false);
        }

        ctx.getSource().sendSuccess(() -> Component.literal("").withStyle(ChatFormatting.RESET), false);
        int totalCompletions = progress.getTotalCompletions();
        int dungeonsCompleted = progress.completedDungeons.size();
        ctx.getSource().sendSuccess(() -> Messages.get(player, "status.total",
                "count", totalCompletions, "dungeons", dungeonsCompleted), false);

        var weeklyData = WeeklyLeaderboard.getInstance().getData();
        int weeklyCount = weeklyData.playerCompletions.getOrDefault(uuid, 0);
        ctx.getSource().sendSuccess(() -> Messages.get(player, "status.weekly", "count", weeklyCount), false);

        ctx.getSource().sendSuccess(() -> Component.literal("===================================").withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    // === FORCERESET ===

    private static int forceReset(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonInstance instance = DungeonManager.getInstance().getInstance(dungeonId);
        if (instance == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.no_active", "id", dungeonId));
            return 0;
        }
        DungeonManager.getInstance().forceReset(dungeonId);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.reset", "id", dungeonId)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === PROGRESS MANAGEMENT ===

    private static int resetPlayerProgress(CommandContext<CommandSourceStack> ctx) {
        String playerName = StringArgumentType.getString(ctx, "player");
        PlayerProgress progress = PlayerProgressManager.getInstance().findByName(playerName);
        if (progress == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "stats.unknown_player", "player", playerName));
            return 0;
        }
        PlayerProgressManager.getInstance().resetPlayer(progress.uuid);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.progress.reset_all", "player", playerName)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int resetPlayerDungeonProgress(CommandContext<CommandSourceStack> ctx) {
        String playerName = StringArgumentType.getString(ctx, "player");
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        PlayerProgress progress = PlayerProgressManager.getInstance().findByName(playerName);
        if (progress == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "stats.unknown_player", "player", playerName));
            return 0;
        }
        PlayerProgressManager.getInstance().resetPlayerDungeon(progress.uuid, dungeonId);
        DungeonConfig dc = ConfigManager.getInstance().getDungeon(dungeonId);
        String dName = dc != null ? dc.name : dungeonId;
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.progress.reset", "player", playerName, "name", dName)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setPlayerProgress(CommandContext<CommandSourceStack> ctx) {
        String playerName = StringArgumentType.getString(ctx, "player");
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int completions = IntegerArgumentType.getInteger(ctx, "completions");
        int bestTime = IntegerArgumentType.getInteger(ctx, "bestTime");

        // Find or create player progress
        PlayerProgress progress = PlayerProgressManager.getInstance().findByName(playerName);
        String uuid;
        if (progress != null) {
            uuid = progress.uuid;
        } else {
            // Try to find online player
            if (ctx.getSource().getServer() != null) {
                ServerPlayer target = ctx.getSource().getServer().getPlayerList().getPlayerByName(playerName);
                if (target != null) {
                    uuid = target.getUUID().toString();
                } else {
                    ctx.getSource().sendFailure(text(ctx.getSource(), "stats.unknown_player", "player", playerName));
                    return 0;
                }
            } else {
                ctx.getSource().sendFailure(text(ctx.getSource(), "stats.unknown_player", "player", playerName));
                return 0;
            }
        }

        PlayerProgressManager.getInstance().setPlayerDungeon(uuid, playerName, dungeonId, completions, bestTime);
        DungeonConfig dc = ConfigManager.getInstance().getDungeon(dungeonId);
        String dName = dc != null ? dc.name : dungeonId;
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.progress.set",
                        "player", playerName, "name", dName, "count", completions, "time", formatTime(bestTime))
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === DEBUG COMMANDS ===

    private static int debugReload(CommandContext<CommandSourceStack> ctx) {
        ConfigManager.getInstance().loadAll();
        PlayerProgressManager.getInstance().loadAll();
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.reloaded",
                        "dungeons", ConfigManager.getInstance().getDungeonConfigs().size(), "players", PlayerProgressManager.getInstance().getAll().size())
                .withStyle(ChatFormatting.AQUA), true);
        com.vyrriox.arcadiadungeon.config.DungeonValidator.logProblems(ctx.getSource().getServer());
        return 1;
    }

    /** Says what is wrong with each dungeon's config, instead of letting a run find out. */
    private static int debugValidate(CommandContext<CommandSourceStack> ctx) {
        int total = 0;
        for (DungeonConfig config : ConfigManager.getInstance().getDungeonConfigs().values()) {
            for (String problem : com.vyrriox.arcadiadungeon.config.DungeonValidator.check(config, ctx.getSource().getServer())) {
                total++;
                ctx.getSource().sendSuccess(() -> Component.literal("[" + config.id + "] " + problem)
                        .withStyle(ChatFormatting.YELLOW), false);
            }
        }
        int found = total;
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.problems", "count", found)
                .withStyle(found == 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW), false);
        return 1;
    }

    private static int debugInfo(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonInstance instance = DungeonManager.getInstance().getInstance(dungeonId);

        if (instance == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.debug.no_active", "id", dungeonId));
            return 0;
        }

        // Snapshot values to avoid lambda issues
        String state = instance.getState().toString();
        int playerCount = instance.getPlayerCount();
        long elapsed = instance.getElapsedSeconds();
        int bossCount = instance.getActiveBosses().size();
        int bossIndex = instance.getCurrentBossIndex();
        int totalBosses = instance.getConfig().bosses.size();
        boolean wavesComplete = instance.areWavesCompleted();
        int waveIndex = instance.getCurrentWaveIndex();
        int totalWaves = instance.getWaveInstances().size();

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.title", "id", dungeonId).withStyle(ChatFormatting.AQUA), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.state", "state", state).withStyle(ChatFormatting.WHITE), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.players", "count", playerCount).withStyle(ChatFormatting.WHITE), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.elapsed", "time", formatTime(elapsed)).withStyle(ChatFormatting.WHITE), false);

        // Wave info
        if (totalWaves > 0) {
            ctx.getSource().sendSuccess(() -> (wavesComplete
                            ? text(ctx.getSource(), "admin.debug.waves_done")
                            : text(ctx.getSource(), "admin.debug.waves", "wave", waveIndex + 1, "total", totalWaves))
                    .withStyle(wavesComplete ? ChatFormatting.GREEN : ChatFormatting.YELLOW), false);
            if (!wavesComplete) {
                WaveInstance currentWave = instance.getCurrentWave();
                if (currentWave != null) {
                    int remaining = currentWave.getRemainingMobs();
                    ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.current_wave", "count", remaining)
                            .withStyle(ChatFormatting.GRAY), false);
                }
            }
        }

        // Boss info
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.bosses", "index", bossIndex, "total", totalBosses, "active", bossCount)
                .withStyle(ChatFormatting.WHITE), false);

        for (Map.Entry<String, BossInstance> entry : new ArrayList<>(instance.getActiveBosses().entrySet())) {
            BossInstance boss = entry.getValue();
            String bossId = entry.getKey();
            boolean alive = boss.isBossAlive();
            int phase = boss.getCurrentPhase() + 1;
            String hp = "";
            if (boss.getBossEntity() != null) {
                hp = Messages.text(ctx.getSource().getPlayer(), "admin.debug.boss_health",
                        "health", String.format("%.1f", boss.getBossEntity().getHealth()), "max", String.format("%.1f", boss.getBossEntity().getMaxHealth()));
            }
            boolean trans = boss.isTransitioning();
            boolean needKill = boss.requiresKillSummons();
            String finalHp = hp;
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.boss_line",
                            "id", bossId, "state", Messages.text(ctx.getSource().getPlayer(), alive ? "admin.debug.alive" : "admin.debug.dead"), "phase", phase,
                            "health", finalHp, "transition", trans ? Messages.text(ctx.getSource().getPlayer(), "admin.debug.transition") : "",
                            "lock", needKill ? Messages.text(ctx.getSource().getPlayer(), "admin.debug.kill_summons") : "")
                    .withStyle(alive ? ChatFormatting.GREEN : ChatFormatting.RED), false);
        }

        return 1;
    }

    private static int debugActive(CommandContext<CommandSourceStack> ctx) {
        Map<String, DungeonInstance> active = DungeonManager.getInstance().getActiveInstances();
        if (active.isEmpty()) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.none_active")
                    .withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.active_title").withStyle(ChatFormatting.AQUA), false);
        for (Map.Entry<String, DungeonInstance> entry : new ArrayList<>(active.entrySet())) {
            String key = entry.getKey();
            DungeonInstance inst = entry.getValue();
            String st = inst.getState().toString();
            int pc = inst.getPlayerCount();
            long el = inst.getElapsedSeconds();
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.active_line", "id", key, "state", st, "count", pc, "time", formatTime(el))
                    .withStyle(ChatFormatting.WHITE), false);
        }
        return 1;
    }

    private static int debugSpawnBoss(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonInstance instance = DungeonManager.getInstance().getInstance(dungeonId);
        if (instance == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.debug.no_active", "id", dungeonId));
            return 0;
        }
        boolean spawned = BossManager.getInstance().spawnNextBoss(instance);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), spawned ? "admin.debug.boss_spawned" : "admin.debug.no_more_boss")
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int debugSkipBoss(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonInstance instance = DungeonManager.getInstance().getInstance(dungeonId);
        if (instance == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.debug.no_active", "id", dungeonId));
            return 0;
        }

        if (instance.getActiveBosses().isEmpty()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.debug.no_boss_to_skip"));
            return 0;
        }

        boolean skippedInterWaveBoss = instance.isWaitingForInterWaveBoss();

        for (Map.Entry<String, BossInstance> entry : new ArrayList<>(instance.getActiveBosses().entrySet())) {
            BossInstance boss = entry.getValue();
            String bossId = entry.getKey();

            // Give boss rewards to all players
            for (java.util.UUID playerId : instance.getPlayers()) {
                ServerPlayer player = DungeonManager.getInstance().getServer().getPlayerList().getPlayer(playerId);
                if (player != null) {
                    instance.giveRewards(player, boss.getConfig().rewards);
                    player.sendSystemMessage(Messages.get(player, "admin.debug.boss_skipped", "name", boss.getConfig().customName)
                            .withStyle(ChatFormatting.AQUA));
                }
            }

            boss.cleanup();
            instance.removeBossInstance(bossId);
        }

        if (skippedInterWaveBoss) {
            instance.setWaitingForInterWaveBoss(false);
            instance.setState(DungeonState.ACTIVE);
            if (instance.areWavesCompleted()) {
                if (instance.hasNextBoss()) {
                    BossManager.getInstance().spawnNextBoss(instance);
                    ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.wave_boss_skipped")
                            .withStyle(ChatFormatting.AQUA), false);
                } else if (instance.allRequiredBossesDefeated()) {
                    DungeonManager.getInstance().completeDungeon(dungeonId);
                    ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.wave_boss_skipped_end")
                            .withStyle(ChatFormatting.AQUA), false);
                }
            } else {
                ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.wave_boss_skipped_wave")
                        .withStyle(ChatFormatting.AQUA), false);
            }
        } else if (instance.hasNextBoss()) {
            BossManager.getInstance().spawnNextBoss(instance);
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.skipped_next")
                    .withStyle(ChatFormatting.AQUA), false);
        } else if (instance.allRequiredBossesDefeated() && (!instance.hasWaves() || instance.areWavesCompleted())) {
            DungeonManager.getInstance().completeDungeon(dungeonId);
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.skipped_end")
                    .withStyle(ChatFormatting.AQUA), false);
        } else {
            instance.setState(DungeonState.ACTIVE);
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.skipped")
                    .withStyle(ChatFormatting.AQUA), false);
        }

        return 1;
    }

    private static int debugComplete(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonInstance instance = DungeonManager.getInstance().getInstance(dungeonId);
        if (instance == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.debug.no_active", "id", dungeonId));
            return 0;
        }
        DungeonManager.getInstance().completeDungeon(dungeonId);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.force_completed", "id", dungeonId)
                .withStyle(ChatFormatting.AQUA), true);
        return 1;
    }

    private static int debugResetCooldown(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }
        DungeonManager.getInstance().clearCooldown(player.getUUID());
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.debug.cooldowns_reset")
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    // === PROGRESSION COMMANDS ===

    private static int showProgression(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        PlayerProgress progress = PlayerProgressManager.getInstance()
                .getOrCreate(player.getUUID().toString(), player.getName().getString());

        List<DungeonConfig> dungeons = new ArrayList<>(ConfigManager.getInstance().getDungeonConfigs().values());
        dungeons.sort(Comparator.comparingInt(d -> d.order));

        ctx.getSource().sendSuccess(() -> Messages.get(player, "progression.title"), false);

        for (DungeonConfig dungeon : dungeons) {
            if (!dungeon.enabled) continue;

            boolean completed = progress.hasCompleted(dungeon.id);
            boolean unlocked = dungeon.requiredDungeon == null || dungeon.requiredDungeon.isEmpty()
                    || progress.hasCompleted(dungeon.requiredDungeon);

            PlayerProgress.DungeonProgress dp = progress.completedDungeons.get(dungeon.id);

            // Build progress bar
            String bar;
            ChatFormatting color;
            String status;
            String details;

            if (completed) {
                bar = "##########";
                color = ChatFormatting.GREEN;
                status = Messages.text(player, "progression.complete");
                details = Messages.text(player, "state.record", "count", dp.completions, "time", formatTime(dp.bestTimeSeconds));
            } else if (unlocked) {
                bar = ">>--------";
                color = ChatFormatting.YELLOW;
                status = Messages.text(player, "progression.available");
                details = Messages.text(player, "progression.click_enter");
            } else {
                bar = "----------";
                color = ChatFormatting.RED;
                status = Messages.text(player, "progression.locked");
                DungeonConfig req = ConfigManager.getInstance().getDungeon(dungeon.requiredDungeon);
                details = Messages.text(player, "progression.requires", "dungeon", req != null ? req.name : dungeon.requiredDungeon);
            }

            MutableComponent line = Component.literal(" ");
            line.append(Component.literal("[" + bar + "] ").withStyle(color));
            line.append(Component.literal(dungeon.order + ". ").withStyle(ChatFormatting.WHITE));
            line.append(DungeonManager.parseColorCodes(dungeon.name).withStyle(color, ChatFormatting.BOLD));
            line.append(Component.literal(" ").withStyle(ChatFormatting.RESET));
            line.append(Component.literal("[" + status + "]").withStyle(color));

            // Add click event if unlocked
            if (unlocked && !completed) {
                line.withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/arcadia_dungeon start " + dungeon.id))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Messages.get(player, "hover.start", "dungeon", dungeon.name)))
                );
            } else if (completed) {
                line.withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/arcadia_dungeon start " + dungeon.id))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Messages.get(player, "hover.restart", "dungeon", dungeon.name, "details", details)))
                );
            } else {
                line.withStyle(style -> style
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, DungeonManager.parseColorCodes(details)))
                );
            }

            ctx.getSource().sendSuccess(() -> line, false);

            // Details line
            MutableComponent detailLine = Component.literal("   ");
            detailLine.append(DungeonManager.parseColorCodes(details).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            ctx.getSource().sendSuccess(() -> detailLine, false);
        }

        // Total stats
        int total = progress.getTotalCompletions();
        int completed = (int) dungeons.stream().filter(d -> d.enabled && progress.hasCompleted(d.id)).count();
        int totalEnabled = (int) dungeons.stream().filter(d -> d.enabled).count();

        ctx.getSource().sendSuccess(() -> Component.literal("====================================").withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> Messages.get(player, "progression.summary", "done", completed, "total", totalEnabled, "count", total), false);

        return 1;
    }

    private static String rankColor(int rank) {
        return rank == 1 ? "&6" : rank == 2 ? "&7" : rank == 3 ? "&c" : "&f";
    }

    private static int showTop(CommandContext<CommandSourceStack> ctx, String dungeonId) {
        ServerPlayer viewer = ctx.getSource().getPlayer();
        if (dungeonId != null) {
            // Top for specific dungeon
            DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
            if (config == null) {
                ctx.getSource().sendFailure(Messages.get(viewer, "error.unknown_dungeon", "id", dungeonId));
                return 0;
            }

            List<Map.Entry<PlayerProgress, PlayerProgress.DungeonProgress>> top =
                    PlayerProgressManager.getInstance().getTopForDungeon(dungeonId, 10);

            ctx.getSource().sendSuccess(() -> Messages.get(viewer, "top.dungeon_title", "dungeon", config.name), false);

            if (top.isEmpty()) {
                ctx.getSource().sendSuccess(() -> Messages.get(viewer, "top.empty"), false);
                return 1;
            }

            for (int i = 0; i < top.size(); i++) {
                final int rank = i + 1;
                Map.Entry<PlayerProgress, PlayerProgress.DungeonProgress> entry = top.get(i);
                PlayerProgress pp = entry.getKey();
                PlayerProgress.DungeonProgress dp = entry.getValue();

                ctx.getSource().sendSuccess(() -> Messages.get(viewer, "top.dungeon_line", "color", rankColor(rank), "rank", rank,
                        "player", pp.playerName, "time", formatTime(dp.bestTimeSeconds), "count", dp.completions), false);
            }
        } else {
            // Global top
            List<PlayerProgress> top = PlayerProgressManager.getInstance().getTopPlayers(10);

            ctx.getSource().sendSuccess(() -> Messages.get(viewer, "top.players_title"), false);

            if (top.isEmpty()) {
                ctx.getSource().sendSuccess(() -> Messages.get(viewer, "top.empty"), false);
                return 1;
            }

            for (int i = 0; i < top.size(); i++) {
                final int rank = i + 1;
                PlayerProgress pp = top.get(i);

                ctx.getSource().sendSuccess(() -> Messages.get(viewer, "top.player_line", "color", rankColor(rank), "rank", rank,
                        "player", pp.playerName, "count", pp.getTotalCompletions(), "dungeons", pp.completedDungeons.size()), false);
            }
        }
        return 1;
    }

    private static int showStats(CommandContext<CommandSourceStack> ctx, String playerName) {
        ServerPlayer viewer = ctx.getSource().getPlayer();
        PlayerProgress progress;

        if (playerName != null) {
            progress = PlayerProgressManager.getInstance().findByName(playerName);
            if (progress == null) {
                ctx.getSource().sendFailure(Messages.get(viewer, "stats.unknown_player", "player", playerName));
                return 0;
            }
        } else {
            if (viewer == null) {
                ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
                return 0;
            }
            progress = PlayerProgressManager.getInstance()
                    .getOrCreate(viewer.getUUID().toString(), viewer.getName().getString());
        }

        ctx.getSource().sendSuccess(() -> Messages.get(viewer, "stats.title", "player", progress.playerName), false);
        ctx.getSource().sendSuccess(() -> Messages.get(viewer, "stats.total", "count", progress.getTotalCompletions()), false);
        ctx.getSource().sendSuccess(() -> Messages.get(viewer, "stats.dungeons", "count", progress.completedDungeons.size()), false);

        if (!progress.completedDungeons.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Messages.get(viewer, "stats.details"), false);
            for (Map.Entry<String, PlayerProgress.DungeonProgress> entry : progress.completedDungeons.entrySet()) {
                String dId = entry.getKey();
                PlayerProgress.DungeonProgress dp = entry.getValue();
                DungeonConfig dc = ConfigManager.getInstance().getDungeon(dId);
                String dName = dc != null ? dc.name : dId;

                ctx.getSource().sendSuccess(() -> Messages.get(viewer, "stats.line", "dungeon", dName,
                        "count", dp.completions, "time", formatTime(dp.bestTimeSeconds)), false);
            }
        }

        return 1;
    }

    private static int setOrder(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        int order = IntegerArgumentType.getInteger(ctx, "number");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.order = order;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.dungeon.order_set", "order", order)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setRequirement(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        String required = StringArgumentType.getString(ctx, "required");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        if (ConfigManager.getInstance().getDungeon(required) == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.requirement.unknown", "id", required));
            return 0;
        }

        config.requiredDungeon = required;
        ConfigManager.getInstance().saveDungeon(config);
        DungeonConfig req = ConfigManager.getInstance().getDungeon(required);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.requirement.set", "name", config.name, "required", req.name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int clearRequirement(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.requiredDungeon = "";
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.requirement.removed", "name", config.name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === WAVE COMMANDS ===

    private static int addWave(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        for (WaveConfig wave : config.waves) {
            if (wave.waveNumber == waveNum) {
                ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.exists", "wave", waveNum));
                return 0;
            }
        }

        WaveConfig wave = new WaveConfig(waveNum);
        config.waves.add(wave);
        config.waves.sort(Comparator.comparingInt(w -> w.waveNumber));
        ConfigManager.getInstance().saveDungeon(config);

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wave.added", "wave", waveNum, "name", config.name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int removeWave(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        boolean removed = config.waves.removeIf(w -> w.waveNumber == waveNum);
        if (removed) {
            ConfigManager.getInstance().saveDungeon(config);
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wave.removed", "wave", waveNum)
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }
        ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
        return 0;
    }

    private static int addWaveMob(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        String entityType = ResourceLocationArgument.getId(ctx, "entityType").toString();
        int count = IntegerArgumentType.getInteger(ctx, "count");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }

        MobSpawnConfig mob = new MobSpawnConfig();
        mob.entityType = entityType;
        mob.count = count;

        // Use player position as spawn point
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player != null) {
            mob.spawnPoint = new SpawnPointConfig(
                    player.level().dimension().location().toString(),
                    player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getXRot()
            );
        }

        wave.mobs.add(mob);
        ConfigManager.getInstance().saveDungeon(config);

        int mobIndex = wave.mobs.size() - 1;
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.added", "count", count, "type", entityType, "wave", waveNum, "index", mobIndex)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setWaveMobPos(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }

        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(wave.mobs.isEmpty()
                    ? text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex)
                    : text(ctx.getSource(), "admin.mob.bad_index_max", "index", mobIndex, "max", wave.mobs.size() - 1));
            return 0;
        }

        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        MobSpawnConfig mob = wave.mobs.get(mobIndex);
        mob.spawnPoint = new SpawnPointConfig(
                player.level().dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot()
        );
        ConfigManager.getInstance().saveDungeon(config);

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.spawn_set", "index", mobIndex, "wave", waveNum)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setWaveMessage(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        String message = StringArgumentType.getString(ctx, "msg");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }

        wave.startMessage = message;
        ConfigManager.getInstance().saveDungeon(config);

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wave.message_set", "wave", waveNum)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int listWaves(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        if (config.waves.isEmpty()) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wave.none", "name", config.name)
                    .withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wave.list_title", "name", config.name).withStyle(ChatFormatting.GOLD), false);
        for (WaveConfig wave : config.waves) {
            int totalMobs = wave.mobs.stream().mapToInt(m -> m.count).sum();
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wave.list_line", "wave", wave.waveNumber, "types", wave.mobs.size(), "count", totalMobs)
                    .withStyle(ChatFormatting.YELLOW), false);
            for (int i = 0; i < wave.mobs.size(); i++) {
                MobSpawnConfig mob = wave.mobs.get(i);
                final int idx = i;
                ctx.getSource().sendSuccess(() -> Component.literal("    [" + idx + "] " + mob.count + "x " + mob.entityType + " @ " +
                        (int) mob.spawnPoint.x + "," + (int) mob.spawnPoint.y + "," + (int) mob.spawnPoint.z)
                        .withStyle(ChatFormatting.GRAY), false);
            }
        }
        return 1;
    }

    // === EQUIP COMMANDS ===

    private static int setWaveMobEquip(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");
        String slot = StringArgumentType.getString(ctx, "slot").toLowerCase();
        String item = ResourceLocationArgument.getId(ctx, "item").toString();

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }

        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex));
            return 0;
        }

        MobSpawnConfig mob = wave.mobs.get(mobIndex);
        applyEquipSlot(mob, slot, item);
        ConfigManager.getInstance().saveDungeon(config);

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.value", "index", mobIndex, "wave", waveNum, "key", slot, "value", item)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setSummonEquip(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        int summonIndex = IntegerArgumentType.getInteger(ctx, "summonIndex");
        String slot = StringArgumentType.getString(ctx, "slot").toLowerCase();
        String item = ResourceLocationArgument.getId(ctx, "item").toString();

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }

        if (summonIndex < 0 || summonIndex >= phase.summonMobs.size()) {
            ctx.getSource().sendFailure(phase.summonMobs.isEmpty()
                    ? text(ctx.getSource(), "admin.summon.bad_index", "index", summonIndex)
                    : text(ctx.getSource(), "admin.summon.bad_index_max", "index", summonIndex, "max", phase.summonMobs.size() - 1));
            return 0;
        }

        SummonConfig summon = phase.summonMobs.get(summonIndex);
        switch (slot) {
            case "mainhand" -> summon.mainHand = item;
            case "offhand" -> summon.offHand = item;
            case "helmet" -> summon.helmet = item;
            case "chestplate" -> summon.chestplate = item;
            case "leggings" -> summon.leggings = item;
            case "boots" -> summon.boots = item;
            default -> {
                ctx.getSource().sendFailure(text(ctx.getSource(), "admin.slot.invalid_list", "slot", slot));
                return 0;
            }
        }

        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.value", "index", summonIndex, "phase", phaseNum, "key", slot, "value", item)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static void applyEquipSlot(MobSpawnConfig mob, String slot, String item) {
        switch (slot) {
            case "mainhand" -> mob.mainHand = item;
            case "offhand" -> mob.offHand = item;
            case "helmet" -> mob.helmet = item;
            case "chestplate" -> mob.chestplate = item;
            case "leggings" -> mob.leggings = item;
            case "boots" -> mob.boots = item;
        }
    }

    // === BOSS EQUIP ===

    private static int setBossEquip(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String slot = StringArgumentType.getString(ctx, "slot").toLowerCase();
        String item = ResourceLocationArgument.getId(ctx, "item").toString();

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        switch (slot) {
            case "mainhand" -> boss.mainHand = item;
            case "offhand" -> boss.offHand = item;
            case "helmet" -> boss.helmet = item;
            case "chestplate" -> boss.chestplate = item;
            case "leggings" -> boss.leggings = item;
            case "boots" -> boss.boots = item;
            default -> {
                ctx.getSource().sendFailure(text(ctx.getSource(), "admin.slot.invalid", "slot", slot));
                return 0;
            }
        }

        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.value", "id", bossId, "key", slot, "value", item)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int copyEquipToBoss(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        boss.mainHand = getItemId(player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        boss.offHand = getItemId(player, net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        boss.helmet = getItemId(player, net.minecraft.world.entity.EquipmentSlot.HEAD);
        boss.chestplate = getItemId(player, net.minecraft.world.entity.EquipmentSlot.CHEST);
        boss.leggings = getItemId(player, net.minecraft.world.entity.EquipmentSlot.LEGS);
        boss.boots = getItemId(player, net.minecraft.world.entity.EquipmentSlot.FEET);

        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.equipment_copied", "id", bossId)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int copyEquipToWaveMob(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }
        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex));
            return 0;
        }

        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        MobSpawnConfig mob = wave.mobs.get(mobIndex);
        mob.mainHand = getItemId(player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        mob.offHand = getItemId(player, net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        mob.helmet = getItemId(player, net.minecraft.world.entity.EquipmentSlot.HEAD);
        mob.chestplate = getItemId(player, net.minecraft.world.entity.EquipmentSlot.CHEST);
        mob.leggings = getItemId(player, net.minecraft.world.entity.EquipmentSlot.LEGS);
        mob.boots = getItemId(player, net.minecraft.world.entity.EquipmentSlot.FEET);

        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.equipment_copied", "index", mobIndex, "wave", waveNum)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static String getItemId(ServerPlayer player, net.minecraft.world.entity.EquipmentSlot slot) {
        net.minecraft.world.item.ItemStack stack = player.getItemBySlot(slot);
        if (stack.isEmpty()) return "";
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    // === BOSS ATTRIBUTE ===

    private static int setBossAttribute(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String attribute = ResourceLocationArgument.getId(ctx, "attribute").toString();
        double value = DoubleArgumentType.getDouble(ctx, "value");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.customAttributes.put(attribute, value);
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.value", "id", bossId, "key", attribute, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int removeBossAttribute(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        String attribute = ResourceLocationArgument.getId(ctx, "attribute").toString();

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        if (boss.customAttributes.remove(attribute) == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.attribute.not_set", "attribute", attribute));
            return 0;
        }

        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.attribute_removed", "id", bossId, "attribute", attribute)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int listBossAttributes(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        if (boss.customAttributes.isEmpty()) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.no_attributes", "id", bossId)
                    .withStyle(ChatFormatting.YELLOW), false);
            return 1;
        }

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.attributes", "id", bossId)
                .withStyle(ChatFormatting.GOLD), false);
        for (Map.Entry<String, Double> entry : boss.customAttributes.entrySet()) {
            ctx.getSource().sendSuccess(() -> Component.literal("  " + entry.getKey() + " = " + entry.getValue())
                    .withStyle(ChatFormatting.GREEN), false);
        }
        return 1;
    }

    private static int setBossCombatValue(CommandContext<CommandSourceStack> ctx, String key) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        double value = readNumericCombatValue(ctx);

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.customAttributes.put(key, value);
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.value", "id", bossId, "key", key, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setBossCombatBool(CommandContext<CommandSourceStack> ctx, String key) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        boolean value = BoolArgumentType.getBool(ctx, "value");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        boss.customAttributes.put(key, value ? 1.0D : 0.0D);
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.boss.value", "id", bossId, "key", key, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === WAVE MOB ATTRIBUTE ===

    private static int setWaveMobAttribute(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");
        String attribute = ResourceLocationArgument.getId(ctx, "attribute").toString();
        double value = DoubleArgumentType.getDouble(ctx, "value");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }
        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex));
            return 0;
        }

        wave.mobs.get(mobIndex).customAttributes.put(attribute, value);
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.value", "index", mobIndex, "wave", waveNum, "key", attribute, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int removeWaveMobAttribute(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");
        String attribute = ResourceLocationArgument.getId(ctx, "attribute").toString();

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }
        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex));
            return 0;
        }

        if (wave.mobs.get(mobIndex).customAttributes.remove(attribute) == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.attribute.not_set", "attribute", attribute));
            return 0;
        }

        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.attribute_removed", "index", mobIndex, "wave", waveNum, "attribute", attribute)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int listWaveMobAttributes(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }
        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex));
            return 0;
        }

        Map<String, Double> attrs = wave.mobs.get(mobIndex).customAttributes;
        if (attrs.isEmpty()) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.no_attributes", "index", mobIndex, "wave", waveNum)
                    .withStyle(ChatFormatting.YELLOW), false);
            return 1;
        }

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.attributes", "index", mobIndex, "wave", waveNum)
                .withStyle(ChatFormatting.GOLD), false);
        for (Map.Entry<String, Double> entry : attrs.entrySet()) {
            ctx.getSource().sendSuccess(() -> Component.literal("  " + entry.getKey() + " = " + entry.getValue())
                    .withStyle(ChatFormatting.GREEN), false);
        }
        return 1;
    }

    private static int setWaveCombatValue(CommandContext<CommandSourceStack> ctx, String key) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");
        double value = readNumericCombatValue(ctx);

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }
        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex));
            return 0;
        }

        wave.mobs.get(mobIndex).customAttributes.put(key, value);
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.value", "index", mobIndex, "wave", waveNum, "key", key, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setWaveCombatBool(CommandContext<CommandSourceStack> ctx, String key) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        int waveNum = IntegerArgumentType.getInteger(ctx, "waveNum");
        int mobIndex = IntegerArgumentType.getInteger(ctx, "mobIndex");
        boolean value = BoolArgumentType.getBool(ctx, "value");

        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return 0;
        }

        WaveConfig wave = config.waves.stream().filter(w -> w.waveNumber == waveNum).findFirst().orElse(null);
        if (wave == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.wave.unknown", "wave", waveNum));
            return 0;
        }
        if (mobIndex < 0 || mobIndex >= wave.mobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.mob.bad_index", "index", mobIndex));
            return 0;
        }

        wave.mobs.get(mobIndex).customAttributes.put(key, value ? 1.0D : 0.0D);
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.mob.value", "index", mobIndex, "wave", waveNum, "key", key, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === SUMMON ATTRIBUTE ===

    private static int setSummonAttribute(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        int summonIndex = IntegerArgumentType.getInteger(ctx, "summonIndex");
        String attribute = ResourceLocationArgument.getId(ctx, "attribute").toString();
        double value = DoubleArgumentType.getDouble(ctx, "value");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }
        if (summonIndex < 0 || summonIndex >= phase.summonMobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.summon.bad_index", "index", summonIndex));
            return 0;
        }

        phase.summonMobs.get(summonIndex).customAttributes.put(attribute, value);
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.value", "index", summonIndex, "phase", phaseNum, "key", attribute, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int removeSummonAttribute(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        int summonIndex = IntegerArgumentType.getInteger(ctx, "summonIndex");
        String attribute = ResourceLocationArgument.getId(ctx, "attribute").toString();

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }
        if (summonIndex < 0 || summonIndex >= phase.summonMobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.summon.bad_index", "index", summonIndex));
            return 0;
        }

        if (phase.summonMobs.get(summonIndex).customAttributes.remove(attribute) == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.attribute.not_set", "attribute", attribute));
            return 0;
        }

        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.attribute_removed", "index", summonIndex, "phase", phaseNum, "attribute", attribute)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int listSummonAttributes(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        int summonIndex = IntegerArgumentType.getInteger(ctx, "summonIndex");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }
        if (summonIndex < 0 || summonIndex >= phase.summonMobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.summon.bad_index", "index", summonIndex));
            return 0;
        }

        Map<String, Double> attrs = phase.summonMobs.get(summonIndex).customAttributes;
        if (attrs.isEmpty()) {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.no_attributes", "index", summonIndex, "phase", phaseNum)
                    .withStyle(ChatFormatting.YELLOW), false);
            return 1;
        }

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.attributes", "index", summonIndex, "phase", phaseNum)
                .withStyle(ChatFormatting.GOLD), false);
        for (Map.Entry<String, Double> entry : attrs.entrySet()) {
            ctx.getSource().sendSuccess(() -> Component.literal("  " + entry.getKey() + " = " + entry.getValue())
                    .withStyle(ChatFormatting.GREEN), false);
        }
        return 1;
    }

    private static int setSummonCombatValue(CommandContext<CommandSourceStack> ctx, String key) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        int summonIndex = IntegerArgumentType.getInteger(ctx, "summonIndex");
        double value = readNumericCombatValue(ctx);

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }
        if (summonIndex < 0 || summonIndex >= phase.summonMobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.summon.bad_index", "index", summonIndex));
            return 0;
        }

        phase.summonMobs.get(summonIndex).customAttributes.put(key, value);
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.value", "index", summonIndex, "phase", phaseNum, "key", key, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setSummonCombatBool(CommandContext<CommandSourceStack> ctx, String key) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        int summonIndex = IntegerArgumentType.getInteger(ctx, "summonIndex");
        boolean value = BoolArgumentType.getBool(ctx, "value");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum));
            return 0;
        }
        if (summonIndex < 0 || summonIndex >= phase.summonMobs.size()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.summon.bad_index", "index", summonIndex));
            return 0;
        }

        phase.summonMobs.get(summonIndex).customAttributes.put(key, value ? 1.0D : 0.0D);
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.summon.value", "index", summonIndex, "phase", phaseNum, "key", key, "value", value)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static double readNumericCombatValue(CommandContext<CommandSourceStack> ctx) {
        try {
            return DoubleArgumentType.getDouble(ctx, "value");
        } catch (IllegalArgumentException ignored) {
            return IntegerArgumentType.getInteger(ctx, "value");
        }
    }

    // === WAND ===

    private static int giveAreaWand(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        net.minecraft.world.item.ItemStack wand = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_SHOVEL);
        wand.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal(com.vyrriox.arcadiadungeon.event.DungeonEventHandler.AREA_WAND_TAG + " - Arcadia Dungeon Area Wand").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        // Ask which dungeon
        Map<String, DungeonConfig> dungeons = ConfigManager.getInstance().getDungeonConfigs();
        if (dungeons.isEmpty()) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.dungeon.none"));
            return 0;
        }

        // Give the wand
        if (!player.getInventory().add(wand)) {
            player.drop(wand, false);
        }

        // Default to first dungeon, show selection
        String firstId = dungeons.keySet().iterator().next();
        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandDungeon.put(player.getUUID(), firstId);

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wand.received", "id", firstId).withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wand.clicks").withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wand.select_command").withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wand.area_only").withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wand.no_boss_areas").withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wand.change").withStyle(ChatFormatting.GRAY), false);

        for (DungeonConfig cfg : dungeons.values()) {
            MutableComponent line = Component.literal("    [" + cfg.name + "]").withStyle(ChatFormatting.YELLOW)
                    .withStyle(style -> style
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND,
                                    "/arcadia_dungeon admin wand_select " + cfg.id))
                            .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                                    text(ctx.getSource(), "admin.wand.hover_select", "name", cfg.name))));
            ctx.getSource().sendSuccess(() -> line, false);
        }

        return 1;
    }

    // === WAND SELECT ===

    private static int wandSelect(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) { ctx.getSource().sendFailure(Messages.get(null, "error.player_only")); return 0; }

        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId)); return 0; }

        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandDungeon.put(player.getUUID(), dungeonId);
        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandWall.remove(player.getUUID());
        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandPos1.remove(player.getUUID());
        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandPos2.remove(player.getUUID());

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wand.selected", "name", config.name)
                .withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int giveWallWand(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        net.minecraft.world.item.ItemStack wand = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_HOE);
        wand.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal(com.vyrriox.arcadiadungeon.event.DungeonEventHandler.WALL_WAND_TAG + " - Arcadia Scripted Wall Wand").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        if (!player.getInventory().add(wand)) {
            player.drop(wand, false);
        }

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wall.received")
                .withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wall.conditions_todo")
                .withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    private static int wallSelect(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) { ctx.getSource().sendFailure(Messages.get(null, "error.player_only")); return 0; }

        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String wallId = StringArgumentType.getString(ctx, "wallId");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId)); return 0; }

        var wall = config.scriptedWalls.stream().filter(w -> w.id.equals(wallId)).findFirst().orElse(null);
        if (wall == null) {
            wall = new DungeonConfig.ScriptedWallConfig();
            wall.id = wallId;
            config.scriptedWalls.add(wall);
            ConfigManager.getInstance().saveDungeon(config);
        }

        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandDungeon.put(player.getUUID(), dungeonId);
        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandWall.put(player.getUUID(), wallId);
        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandPos1.remove(player.getUUID());
        com.vyrriox.arcadiadungeon.event.DungeonEventHandler.wandPos2.remove(player.getUUID());

        int count = wall.blocks == null ? 0 : wall.blocks.size();
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wall.selected", "id", wallId, "count", count)
                .withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wall.click_blocks")
                .withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.wall.logic_todo")
                .withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    // === PHASE EFFECT + COMMAND ===

    private static int addPhaseEffect(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        String effect = ResourceLocationArgument.getId(ctx, "effect").toString();
        int duration = IntegerArgumentType.getInteger(ctx, "duration");
        int amplifier = IntegerArgumentType.getInteger(ctx, "amplifier");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum)); return 0; }

        phase.playerEffects.add(new PhaseConfig.PhaseEffect(effect, duration, amplifier));
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.phase.effect_added",
                        "effect", effect, "level", amplifier + 1, "seconds", duration, "phase", phaseNum)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int addPhaseCommand(CommandContext<CommandSourceStack> ctx) {
        String dungeonId = StringArgumentType.getString(ctx, "dungeon");
        String bossId = StringArgumentType.getString(ctx, "bossId");
        int phaseNum = IntegerArgumentType.getInteger(ctx, "phaseNum");
        String cmd = StringArgumentType.getString(ctx, "cmd");

        BossConfig boss = findBoss(ctx, dungeonId, bossId);
        if (boss == null) return 0;

        PhaseConfig phase = boss.phases.stream().filter(p -> p.phase == phaseNum).findFirst().orElse(null);
        if (phase == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "admin.phase.unknown", "phase", phaseNum)); return 0; }

        phase.phaseCommands.add(cmd);
        ConfigManager.getInstance().saveDungeon(ConfigManager.getInstance().getDungeon(dungeonId));

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.phase.command_added", "phase", phaseNum, "command", cmd)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === WEEKLY COMMANDS ===

    private static int setWeeklyReward(CommandContext<CommandSourceStack> ctx) {
        int top = IntegerArgumentType.getInteger(ctx, "top");
        String item = ResourceLocationArgument.getId(ctx, "item").toString();
        int count = IntegerArgumentType.getInteger(ctx, "count");

        WeeklyLeaderboard.getInstance().setReward(top, item, count);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.reward_set", "rank", top, "count", count, "item", item)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setWeeklyResetDay(CommandContext<CommandSourceStack> ctx) {
        String dayStr = StringArgumentType.getString(ctx, "day").toUpperCase();
        try {
            java.time.DayOfWeek day = java.time.DayOfWeek.valueOf(dayStr);
            WeeklyLeaderboard.getInstance().setResetDay(day);
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.day_set", "day", dayStr).withStyle(ChatFormatting.GREEN), true);
            return 1;
        } catch (IllegalArgumentException e) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "admin.weekly.bad_day"));
            return 0;
        }
    }

    private static int setWeeklyHour(CommandContext<CommandSourceStack> ctx) {
        int hour = IntegerArgumentType.getInteger(ctx, "hour");
        WeeklyLeaderboard.getInstance().setAnnounceHour(hour);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.hour_set", "hour", hour).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int weeklyInfo(CommandContext<CommandSourceStack> ctx) {
        var config = WeeklyLeaderboard.getInstance().getConfig();
        var data = WeeklyLeaderboard.getInstance().getData();

        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.week", "week", data.weekId).withStyle(ChatFormatting.WHITE), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.reset_time", "day", config.resetDay, "hour", config.announceHour).withStyle(ChatFormatting.WHITE), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.players", "count", data.playerCompletions.size()).withStyle(ChatFormatting.WHITE), false);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.rewards").withStyle(ChatFormatting.YELLOW), false);

        for (int i = 1; i <= 3; i++) {
            List<com.vyrriox.arcadiadungeon.config.RewardConfig> rewards = switch (i) {
                case 1 -> config.top1Rewards;
                case 2 -> config.top2Rewards;
                case 3 -> config.top3Rewards;
                default -> List.of();
            };
            final int rank = i;
            if (!rewards.isEmpty()) {
                var r = rewards.get(0);
                ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.reward_line", "rank", rank, "count", r.count, "item", r.item).withStyle(ChatFormatting.GRAY), false);
            } else {
                ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.no_reward", "rank", rank).withStyle(ChatFormatting.GRAY), false);
            }
        }
        return 1;
    }

    private static int weeklyForceReset(CommandContext<CommandSourceStack> ctx) {
        WeeklyLeaderboard.getInstance().forceReset(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.weekly.reset")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // === TIMER WARNINGS ===

    private static int addTimerWarning(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id)); return 0; }

        if (!config.settings.timerWarnings.contains(seconds)) {
            config.settings.timerWarnings.add(seconds);
            config.settings.timerWarnings.sort(java.util.Collections.reverseOrder());
            ConfigManager.getInstance().saveDungeon(config);
        }
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.warning.added", "seconds", seconds).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int removeTimerWarning(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id)); return 0; }

        config.settings.timerWarnings.remove(Integer.valueOf(seconds));
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.warning.removed", "seconds", seconds).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int listTimerWarnings(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) { ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id)); return 0; }

        String warnings = config.settings.timerWarnings.stream().map(s -> s + "s").reduce((a, b) -> a + ", " + b)
                .orElseGet(() -> Messages.text(ctx.getSource().getPlayer(), "admin.warning.none"));
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.warning.list", "name", config.name, "warnings", warnings).withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    // === DUNGEON AREA ===

    private static int setDungeonArea(CommandContext<CommandSourceStack> ctx, int posNumber) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }

        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Messages.get(null, "error.player_only"));
            return 0;
        }

        DungeonConfig.AreaPos pos = new DungeonConfig.AreaPos(
                player.level().dimension().location().toString(),
                player.getBlockX(), player.getBlockY(), player.getBlockZ()
        );

        if (posNumber == 1) {
            config.areaPos1 = pos;
        } else {
            config.areaPos2 = pos;
        }

        ConfigManager.getInstance().saveDungeon(config);

        String coordStr = pos.x + ", " + pos.y + ", " + pos.z;
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.area.pos_set", "number", posNumber, "position", coordStr)
                .withStyle(ChatFormatting.GREEN), true);

        if (config.hasArea()) {
            int minX = Math.min(config.areaPos1.x, config.areaPos2.x);
            int maxX = Math.max(config.areaPos1.x, config.areaPos2.x);
            int minY = Math.min(config.areaPos1.y, config.areaPos2.y);
            int maxY = Math.max(config.areaPos1.y, config.areaPos2.y);
            int minZ = Math.min(config.areaPos1.z, config.areaPos2.z);
            int maxZ = Math.max(config.areaPos1.z, config.areaPos2.z);
            int volume = (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.area.complete",
                            "width", maxX - minX + 1, "height", maxY - minY + 1, "depth", maxZ - minZ + 1, "count", volume)
                    .withStyle(ChatFormatting.AQUA), false);
        } else {
            ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.area.set_other", "number", posNumber == 1 ? "2" : "1")
                    .withStyle(ChatFormatting.YELLOW), false);
        }

        return 1;
    }

    private static int clearDungeonArea(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", id));
            return 0;
        }
        config.areaPos1 = null;
        config.areaPos2 = null;
        ConfigManager.getInstance().saveDungeon(config);
        ctx.getSource().sendSuccess(() -> text(ctx.getSource(), "admin.area.removed", "name", config.name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private enum HolesAction { SCAN, FILL, UNDO }

    /**
     * Finds the holes of a dungeon, the closed spaces of its area off the course, and fills them
     * with barriers or takes those barriers away again. See {@link CourseHoles}.
     */
    private static int holes(CommandContext<CommandSourceStack> ctx, HolesAction action) {
        String id = StringArgumentType.getString(ctx, "dungeon");
        DungeonConfig config = ConfigManager.getInstance().getDungeon(id);
        CommandSourceStack source = ctx.getSource();
        if (config == null) {
            source.sendFailure(text(source, "error.unknown_dungeon", "id", id));
            return 0;
        }
        if (CourseHoles.busy()) {
            source.sendFailure(text(source, "admin.holes.busy"));
            return 0;
        }
        if (action != HolesAction.SCAN && DungeonManager.getInstance().getInstance(config.id) != null) {
            source.sendFailure(text(source, "admin.holes.running", "name", config.name));
            return 0;
        }
        java.nio.file.Path undoFile = ConfigManager.getInstance().getConfigDir().resolve("holes").resolve(config.id + ".bin");

        if (action == HolesAction.UNDO) {
            try {
                boolean started = CourseHoles.startUndo(source.getServer(), undoFile, removed ->
                        source.sendSuccess(() -> text(source, "admin.holes.undone", "count", removed, "name", config.name)
                                .withStyle(ChatFormatting.GREEN), true));
                if (!started) {
                    source.sendFailure(text(source, "admin.holes.nothing_to_undo", "name", config.name));
                    return 0;
                }
            } catch (java.io.IOException e) {
                source.sendFailure(text(source, "admin.holes.undo_failed", "error", e.getMessage()));
                return 0;
            }
            source.sendSuccess(() -> text(source, "admin.holes.undoing").withStyle(ChatFormatting.YELLOW), false);
            return 1;
        }

        CourseHoles.Scan scan;
        try {
            scan = CourseHoles.scan(source.getServer(), config);
        } catch (CourseHoles.Refused refused) {
            String why = switch (refused.reason) {
                case "no_area" -> Messages.text(source.getPlayer(), "admin.holes.no_area");
                case "no_level" -> Messages.text(source.getPlayer(), "admin.holes.no_level");
                case "too_big" -> Messages.text(source.getPlayer(), "admin.holes.too_big", "max", CourseHoles.MAX_CELLS);
                case "no_course_point" -> Messages.text(source.getPlayer(), "admin.holes.no_course_point");
                default -> refused.reason;
            };
            source.sendFailure(text(source, "admin.holes.scan_failed", "reason", why));
            return 0;
        }

        source.sendSuccess(() -> text(source, "admin.holes.summary",
                        "name", config.name, "width", scan.sizeX, "height", scan.sizeY, "depth", scan.sizeZ, "seeds", scan.seeds, "course", scan.courseCells,
                        "outside", scan.outsideCells).withStyle(ChatFormatting.AQUA), false);
        if (scan.pockets.isEmpty()) {
            source.sendSuccess(() -> text(source, "admin.holes.none").withStyle(ChatFormatting.GREEN), false);
            return 1;
        }
        source.sendSuccess(() -> text(source, "admin.holes.found", "count", scan.pockets.size(), "blocks", scan.fillable).withStyle(ChatFormatting.YELLOW), false);
        for (int k = 0; k < Math.min(CourseHoles.POCKETS_SHOWN, scan.pockets.size()); k++) {
            CourseHoles.Pocket pocket = scan.pockets.get(k);
            MutableComponent line = text(source, "admin.holes.pocket", "count", pocket.cells(),
                    "x", pocket.first().getX(), "y", pocket.first().getY(), "z", pocket.first().getZ());
            source.sendSuccess(() -> line.withStyle(ChatFormatting.GRAY), false);
        }

        if (action == HolesAction.SCAN) {
            source.sendSuccess(() -> text(source, "admin.holes.how_to_fill", "id", config.id).withStyle(ChatFormatting.GRAY), false);
            return 1;
        }
        if (scan.fillable == 0) {
            source.sendSuccess(() -> text(source, "admin.holes.nothing_to_fill").withStyle(ChatFormatting.GREEN), false);
            return 1;
        }
        try {
            CourseHoles.startFill(scan, undoFile, placed ->
                    source.sendSuccess(() -> text(source, "admin.holes.filled", "count", placed, "name", config.name, "id", config.id).withStyle(ChatFormatting.GREEN), true));
        } catch (java.io.IOException e) {
            source.sendFailure(text(source, "admin.holes.fill_failed", "error", e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> text(source, "admin.holes.filling").withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    // === HELPERS ===

    private static BossConfig findBoss(CommandContext<CommandSourceStack> ctx, String dungeonId, String bossId) {
        DungeonConfig config = ConfigManager.getInstance().getDungeon(dungeonId);
        if (config == null) {
            ctx.getSource().sendFailure(text(ctx.getSource(), "error.unknown_dungeon", "id", dungeonId));
            return null;
        }
        for (BossConfig boss : config.bosses) {
            if (boss.id.equals(bossId)) {
                return boss;
            }
        }
        ctx.getSource().sendFailure(text(ctx.getSource(), "admin.boss.unknown", "id", bossId));
        return null;
    }

    private static String formatTime(long seconds) {
        if (seconds >= 3600) {
            return (seconds / 3600) + "h " + ((seconds % 3600) / 60) + "m " + (seconds % 60) + "s";
        } else if (seconds >= 60) {
            return (seconds / 60) + "m " + (seconds % 60) + "s";
        }
        return seconds + "s";
    }

    /** The console has no player and reads the server language. */
    private static MutableComponent text(CommandSourceStack source, String key, Object... args) {
        return Messages.get(source.getPlayer(), key, args);
    }
}
