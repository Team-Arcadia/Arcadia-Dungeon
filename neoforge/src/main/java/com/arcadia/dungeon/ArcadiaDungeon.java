package com.arcadia.dungeon;

import com.arcadia.dungeon.combat.CombatEvents;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.command.DungeonCommand;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.data.GameContent;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.BossFxSender;
import com.arcadia.dungeon.net.FxSender;
import com.arcadia.dungeon.net.HudSender;
import com.arcadia.dungeon.net.NetServer;
import com.arcadia.dungeon.net.Network;
import net.neoforged.bus.api.IEventBus;
import com.arcadia.dungeon.run.RunEvents;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.skill.SkillEvents;
import com.arcadia.dungeon.skill.SkillService;
import com.arcadia.dungeon.world.DungeonBuilder;
import com.arcadia.dungeon.world.InstanceCleaner;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ArcadiaDungeon.MOD_ID)
public final class ArcadiaDungeon {

    public static final String MOD_ID = "arcadia_dungeon";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final KitRegistry KITS = new KitRegistry();
    private static final DataRegistry<ClassDefinition> CLASSES = GameContent.classes();
    private static final DataRegistry<DungeonDefinition> DUNGEONS = GameContent.dungeons();
    private static final DungeonBuilder BUILDER = new DungeonBuilder();
    private static final InstanceCleaner CLEANER = new InstanceCleaner();
    private static final RunManager RUNS = new RunManager(CLASSES, DUNGEONS, KITS, BUILDER, CLEANER);
    private static final CombatTracker COMBAT = new CombatTracker();
    private static final SkillService SKILLS = new SkillService(CLASSES);
    private static final HudSender HUD = new HudSender(RUNS, SKILLS, COMBAT);
    private static final NetServer NET = new NetServer(RUNS, SKILLS, HUD);

    public ArcadiaDungeon(IEventBus modBus) {
        ModItems.register(modBus);
        ModEntities.register(modBus);
        Network.register(modBus, NeoForge.EVENT_BUS, NET);
        NET.useSink(null);
        SKILLS.useFx(new FxSender(RUNS, NET));
        COMBAT.useFx(new BossFxSender(NET));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> {
            event.addListener(KITS);
            event.addListener(CLASSES);
            event.addListener(DUNGEONS);
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                DungeonCommand.register(event.getDispatcher(), KITS, BUILDER, RUNS));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            BUILDER.tick();
            RUNS.tick(event.getServer());
            CLEANER.tick();
        });
        RunEvents.register(NeoForge.EVENT_BUS, RUNS);
        RUNS.addListener(COMBAT);
        CombatEvents.register(NeoForge.EVENT_BUS, COMBAT);
        RUNS.addListener(SKILLS);
        SkillEvents.register(NeoForge.EVENT_BUS, SKILLS);
        // Après les compétences : le HUD lit leur état du tick.
        RUNS.addListener(HUD);
        RUNS.addListener(NET);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            BUILDER.clear();
            CLEANER.clear();
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static KitRegistry kits() {
        return KITS;
    }

    public static DataRegistry<ClassDefinition> classes() {
        return CLASSES;
    }

    public static DataRegistry<DungeonDefinition> dungeons() {
        return DUNGEONS;
    }

    public static DungeonBuilder builder() {
        return BUILDER;
    }

    public static InstanceCleaner cleaner() {
        return CLEANER;
    }

    public static RunManager runs() {
        return RUNS;
    }

    public static SkillService skills() {
        return SKILLS;
    }

    public static CombatTracker combat() {
        return COMBAT;
    }

    public static NetServer net() {
        return NET;
    }

    public static HudSender hud() {
        return HUD;
    }
}
