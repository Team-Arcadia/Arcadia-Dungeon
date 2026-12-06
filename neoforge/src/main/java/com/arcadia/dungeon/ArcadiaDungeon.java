package com.arcadia.dungeon;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.arcadia.dungeon.combat.CombatEvents;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.command.DungeonCommand;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.data.GameContent;
import com.arcadia.dungeon.gear.GearEvents;
import com.arcadia.dungeon.core.talent.TalentTree;
import com.arcadia.dungeon.gear.GearService;
import com.arcadia.dungeon.talent.TalentService;
import com.arcadia.dungeon.gear.LootService;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.marker.MarkerEvents;
import com.arcadia.dungeon.marker.MarkerService;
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
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.arcadia.dungeon.perf.Probe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ArcadiaDungeon.MOD_ID)
public final class ArcadiaDungeon {

    public static final String MOD_ID = "arcadia_dungeon";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final KitRegistry KITS = new KitRegistry();
    private static final DataRegistry<ClassDefinition> CLASSES = GameContent.classes();
    private static final DataRegistry<DungeonDefinition> DUNGEONS = GameContent.dungeons();
    private static final DataRegistry<EnemyDefinition> ENEMIES = GameContent.enemies();
    private static final DataRegistry<com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition> CUSTOM_ENEMIES =
            GameContent.customEnemies();
    private static final DataRegistry<GearBase> GEAR_BASES = GameContent.gear();
    private static final DataRegistry<DungeonLoot> LOOT_TABLES = GameContent.loot();
    private static final DataRegistry<TalentTree> TALENT_TREES = GameContent.talents();
    private static final DungeonBuilder BUILDER = new DungeonBuilder();
    private static final InstanceCleaner CLEANER = new InstanceCleaner();
    private static final RunManager RUNS = new RunManager(CLASSES, DUNGEONS, KITS, BUILDER, CLEANER);
    private static final CombatTracker COMBAT = new CombatTracker();
    private static final MarkerService MARKERS = new MarkerService(COMBAT);
    private static final SkillService SKILLS = new SkillService(CLASSES);
    private static final HudSender HUD = new HudSender(RUNS, SKILLS, COMBAT);
    private static final NetServer NET = new NetServer(RUNS, SKILLS, HUD);
    private static final GearService GEAR = new GearService(RUNS);
    private static final TalentService TALENTS = new TalentService(RUNS, TALENT_TREES);
    private static final LootService LOOT = new LootService(RUNS, MARKERS, GEAR_BASES, LOOT_TABLES);
    /** Tables de butin des coffres (datapack et configuration du monde). */
    private static final com.arcadia.dungeon.gear.ChestTables CHEST_TABLES =
            new com.arcadia.dungeon.gear.ChestTables(GEAR_BASES);
    private static final com.arcadia.dungeon.admin.LootAdminService LOOT_ADMIN =
            new com.arcadia.dungeon.admin.LootAdminService(CHEST_TABLES, LOOT_TABLES);
    private static final com.arcadia.dungeon.marker.ChestReveal CHESTS =
            new com.arcadia.dungeon.marker.ChestReveal(RUNS, MARKERS);
    private static final com.arcadia.dungeon.gear.ChestLootService CHEST_LOOT =
            new com.arcadia.dungeon.gear.ChestLootService(RUNS, MARKERS, LOOT, CHESTS, CHEST_TABLES);
    private static final EditorService EDITOR = new EditorService(KITS, NET::send);
    private static final DataRegistry<com.arcadia.dungeon.core.economy.Economy> ECONOMIES = GameContent.economies();
    private static final DataRegistry<com.arcadia.dungeon.core.sanctuary.SanctuaryLayout> SANCTUARIES =
            GameContent.sanctuaries();
    private static final com.arcadia.dungeon.economy.EconomyService ECONOMY =
            new com.arcadia.dungeon.economy.EconomyService(RUNS, ECONOMIES, GEAR_BASES);
    private static final com.arcadia.dungeon.sanctuary.SanctuaryService SANCTUARY =
            new com.arcadia.dungeon.sanctuary.SanctuaryService(RUNS, SANCTUARIES);
    private static final com.arcadia.dungeon.dialogue.DialogueService DIALOGUES =
            new com.arcadia.dungeon.dialogue.DialogueService(RUNS, GameContent.dialogues());
    private static final com.arcadia.dungeon.quest.QuestService QUESTS =
            new com.arcadia.dungeon.quest.QuestService(RUNS, GameContent.quests());
    private static final com.arcadia.dungeon.admin.AdminService ADMIN =
            new com.arcadia.dungeon.admin.AdminService(QUESTS, DIALOGUES.trees(), DUNGEONS);
    /** Sections Ennemis et Donjons du menu d'administration (réglages du monde prioritaires sur le datapack). */
    private static final com.arcadia.dungeon.admin.ContentService CONTENT =
            new com.arcadia.dungeon.admin.ContentService(ADMIN, ENEMIES, DUNGEONS, CUSTOM_ENEMIES, KITS);
    /** Classe d'intégration, chargée seulement si ArcadiaBuild est présent (absente du jar sans lui à la compilation). */
    private static final String ARCADIA_BUILD = "com.arcadia.dungeon.integration.arcadiabuild.ArcadiaBuildIntegration";

    public ArcadiaDungeon(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,
                com.arcadia.dungeon.quest.QuestConfig.SPEC);
        modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Loading event) ->
                com.arcadia.dungeon.quest.QuestConfig.onLoad(event));
        modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading event) ->
                com.arcadia.dungeon.quest.QuestConfig.onLoad(event));
        com.arcadia.dungeon.server.ServerSetup.install(modBus, NeoForge.EVENT_BUS, ADMIN, EDITOR, QUESTS, LOOT);
        ModItems.register(modBus);
        com.arcadia.dungeon.block.ModBlocks.register(modBus);
        ModEntities.register(modBus);
        ModEnemies.register(modBus);
        com.arcadia.dungeon.sound.ModSounds.register(modBus);
        Network.register(modBus, NeoForge.EVENT_BUS, NET, EDITOR);
        com.arcadia.dungeon.creator.CreatorSetup.install(modBus, RUNS, KITS, DUNGEONS, LOOT_TABLES);
        com.arcadia.dungeon.archive.ArchiveSetup.install(modBus);
        com.arcadia.dungeon.model.ModelSetup.install(modBus);
        com.arcadia.dungeon.fragment.FragmentSetup.install(modBus);
        com.arcadia.dungeon.player.PlayerDataSetup.install(modBus, NeoForge.EVENT_BUS,
                new com.arcadia.dungeon.player.PlayerDataSetup.Services(RUNS, QUESTS, DIALOGUES, ECONOMY, LOOT,
                        CHEST_LOOT, CHESTS, MARKERS, COMBAT));
        if (ModList.get().isLoaded("arcadiabuild")) {
            registerArcadiaBuild();
        }
        NET.useSink(null);
        SKILLS.useFx(new FxSender(RUNS, NET));
        COMBAT.useFx(new BossFxSender(NET));
        SKILLS.useGear(GEAR::bonuses);
        SKILLS.useTalents(TALENTS::loadout);
        NET.useGear(GEAR, LOOT);
        NET.useTalents(TALENTS);
        NET.useEconomy(ECONOMY);
        SANCTUARY.use(NET, ECONOMY);
        SANCTUARY.useDialogues(DIALOGUES);
        DIALOGUES.use(NET::send, SANCTUARY::openScreen);
        COMBAT.useIntro(DIALOGUES::bossIntro);
        COMBAT.useDirect(DIALOGUES::direct);
        QUESTS.use(NET::send);
        LOOT_ADMIN.use(NET::send, ADMIN::mayAdmin);
        DIALOGUES.useQuests(QUESTS);
        ADMIN.use(NET::send, player -> NET.send(player, com.arcadia.dungeon.net.HubStates.build(RUNS, player,
                com.arcadia.dungeon.net.HubState.OPEN_ADMIN)));
        CONTENT.use(NET::send);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) -> {
            ADMIN.start(event.getServer());
            CHEST_TABLES.load(event.getServer());
            CONTENT.start(event.getServer());
            com.arcadia.dungeon.sanctuary.NpcLooks.start(event.getServer());
            if (com.arcadia.dungeon.sanctuary.SanctuaryService.outdated(event.getServer())) {
                LOGGER.warn("Lieu central d'une version précédente : /arcadia_dungeon sanctuary rebuild le met à jour"
                        + " à sa place (blocs remplacés, personnages reposés).");
            }
        });
        LOOT.useObserver((player, piece) -> {
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks
                    .getCurrentServer();
            if (server != null) {
                QUESTS.onLoot(server, player, piece.rarity());
            }
        });
        SKILLS.useObserver(QUESTS::onSkill);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> {
            event.addListener(KITS);
            event.addListener(CLASSES);
            // Génériques avant les donjons : un donjon peut en faire son boss (custom:<id>).
            event.addListener(CUSTOM_ENEMIES);
            event.addListener(DUNGEONS);
            event.addListener(ENEMIES);
            event.addListener(GEAR_BASES);
            event.addListener(LOOT_TABLES);
            event.addListener(CHEST_TABLES.registry());
            event.addListener(TALENT_TREES);
            event.addListener(ECONOMIES);
            event.addListener(SANCTUARIES);
            event.addListener(DIALOGUES.trees());
            event.addListener(QUESTS.definitions());
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
        {
            DungeonCommand.register(event.getDispatcher(), KITS, BUILDER, RUNS, EDITOR, SANCTUARY);
            com.arcadia.dungeon.command.AdminCommand.register(event.getDispatcher(), ADMIN);
            com.arcadia.dungeon.command.DebugCommand.register(event.getDispatcher(), RUNS, COMBAT, ENEMIES);
            com.arcadia.dungeon.fxlab.SpellLabCommand.register(event.getDispatcher());
            com.arcadia.dungeon.marker.TrapTestCommand.register(event.getDispatcher());
            com.arcadia.dungeon.mist.MistCommand.register(event.getDispatcher());
        });
        // Classes, gabarits et premier tirage préchauffés après le démarrage, hors du chemin des joueurs.
        com.arcadia.dungeon.server.Warmup.register(NeoForge.EVENT_BUS, () -> {
            java.util.List<String> structures = new java.util.ArrayList<>();
            KITS.ids().forEach(id -> KITS.get(id).ifPresent(kit -> kit.pieces().forEach(p -> structures.add(p.structure()))));
            SANCTUARIES.ids().forEach(id -> SANCTUARIES.get(id).ifPresent(layout -> structures.add(layout.structure())));
            return structures;
        });
        com.arcadia.dungeon.mist.MistTravel.INSTANCE.register(NeoForge.EVENT_BUS);
        com.arcadia.dungeon.marker.SpawnPreviews.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> com.arcadia.dungeon.command.DebugGod.tick(event.getServer()));
        // Mode dieu de débogage : dégâts annulés en premier, le joueur reste une cible (voir DebugGod).
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, event -> {
                    if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player
                            && com.arcadia.dungeon.command.DebugGod.absorbs(player, event.getSource())) {
                        event.setCanceled(true);
                    }
                });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            int probe = Probe.enter(Probe.Site.BUILDER_TICK);
            try {
                BUILDER.tick();
            } finally {
                Probe.exit(probe);
            }
            RUNS.tick(event.getServer());
            probe = Probe.enter(Probe.Site.CLEANER_TICK);
            try {
                CLEANER.tick();
            } finally {
                Probe.exit(probe);
            }
            probe = Probe.enter(Probe.Site.QUESTS_TICK);
            try {
                QUESTS.tick(event.getServer());
            } finally {
                Probe.exit(probe);
            }
            probe = Probe.enter(Probe.Site.CONTENT_TICK);
            try {
                CONTENT.tick(event.getServer());
            } finally {
                Probe.exit(probe);
            }
            probe = Probe.enter(Probe.Site.TRAP_PREVIEWS);
            try {
                com.arcadia.dungeon.marker.TrapPreviews.tick();
            } finally {
                Probe.exit(probe);
            }
        });
        com.arcadia.dungeon.fxlab.SpellLab.register(NeoForge.EVENT_BUS);
        RunEvents.register(NeoForge.EVENT_BUS, RUNS);
        RUNS.addListener(COMBAT);
        CombatEvents.register(NeoForge.EVENT_BUS, COMBAT);
        RUNS.addListener(MARKERS);
        RUNS.addListener(new com.arcadia.dungeon.marker.DecorSync());
        MarkerEvents.register(NeoForge.EVENT_BUS, MARKERS);
        // Allure et ouverture des coffres marqués, montrées aux joueurs (avant le butin : l'effet de trouvaille suit).
        RUNS.addListener(CHESTS);
        CHESTS.use(NET::send);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> CHESTS.clear());
        RUNS.addListener(SKILLS);
        SkillEvents.register(NeoForge.EVENT_BUS, SKILLS);
        // Coffres : pièces non prises rangées d'office à la fin, avant que le butin de la partie soit arrêté.
        RUNS.addListener(CHEST_LOOT);
        CHEST_LOOT.use(NET::send);
        // Butin : la victoire est tirée à la fin, avant l'écran de résultat envoyé par le réseau.
        RUNS.addListener(LOOT);
        // Rouages crédités à la fin, lus ensuite par l'écran de résultat.
        RUNS.addListener(ECONOMY);
        // Fins de partie et chutes comptées pour les quêtes.
        RUNS.addListener(QUESTS);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,
                net.neoforged.neoforge.event.entity.living.LivingDeathEvent.class,
                Probe.timed(Probe.Site.QUEST_KILL, event -> {
                    if (!event.isCanceled() && !event.getEntity().level().isClientSide()) {
                        QUESTS.onKill(event.getEntity(), event.getSource());
                    }
                }));
        GearEvents.register(NeoForge.EVENT_BUS, LOOT, CHEST_LOOT);
        // Après les compétences : le HUD lit leur état du tick.
        RUNS.addListener(HUD);
        RUNS.addListener(NET);
        // Pose et casse à la main dans l'atelier : la pièce a des modifications non enregistrées.
        // Premier test sans allocation : un éditeur en session ou la dimension des ateliers ; la boîte vient ensuite.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.BreakEvent event) -> {
            if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level
                    && mayBeWorkshop(level, event.getPlayer())) {
                EDITOR.onBlocksChanged(level, new BoundingBox(event.getPos()));
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent event) -> {
            if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level
                    && mayBeWorkshop(level, event.getEntity())) {
                EDITOR.onBlocksChanged(level, new BoundingBox(event.getPos()));
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event)
                -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer leaving) {
                com.arcadia.dungeon.command.DebugGod.forget(leaving);
            }
            SANCTUARY.forget(event.getEntity().getUUID());
            DIALOGUES.forget(event.getEntity().getUUID());
            QUESTS.forget(event.getEntity().getUUID());
            ADMIN.forget(event.getEntity().getUUID());
            LOOT_ADMIN.forget(event.getEntity().getUUID());
            CONTENT.forget(event.getEntity().getServer(), event.getEntity().getUUID());
            com.arcadia.dungeon.marker.TrapPreviews.stop(event.getEntity().getUUID());
        });
        // Ennemis d'essai retirés avant la sauvegarde des mondes.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent event) -> {
            com.arcadia.dungeon.command.DebugGod.stop(event.getServer());
            CONTENT.stop(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            com.arcadia.dungeon.sanctuary.NpcLooks.stop();
            SANCTUARY.clear();
            DIALOGUES.clear();
            QUESTS.clear();
            QUESTS.useClock(null);
            ADMIN.stop();
            CHEST_TABLES.clear();
            LOOT_ADMIN.clear();
            BUILDER.clear();
            CLEANER.clear();
            MARKERS.clear();
            com.arcadia.dungeon.marker.TrapPreviews.clear();
        });
    }

    /** Éditeur de salles dans ArcadiaBuild : rien n'est chargé de l'intégration sans lui. */
    private static void registerArcadiaBuild() {
        try {
            Class.forName(ARCADIA_BUILD).getMethod("register", EditorService.class).invoke(null, EDITOR);
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.error("Intégration ArcadiaBuild indisponible", e);
        }
    }

    /** Une modification de blocs qui peut toucher un atelier : dimension des ateliers, ou joueur en session. */
    private static boolean mayBeWorkshop(ServerLevel level, net.minecraft.world.entity.Entity actor) {
        return level.dimension() == com.arcadia.dungeon.world.DungeonDimension.KEY
                || actor instanceof net.minecraft.server.level.ServerPlayer player
                && EDITOR.session(player.getUUID()).isPresent();
    }

    public static EditorService editor() {
        return EDITOR;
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

    /** Caractéristiques des ennemis du mod ({@code dungeon_enemy/<entité>.json}). */
    public static DataRegistry<EnemyDefinition> enemies() {
        return ENEMIES;
    }

    /** Ennemis génériques en données ({@code dungeon_custom_enemy/<id>.json}, clé {@code custom:<id>}). */
    public static DataRegistry<com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition> customEnemies() {
        return CUSTOM_ENEMIES;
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

    public static MarkerService markers() {
        return MARKERS;
    }

    /** Équipement de donjon : demandes et bonus. */
    public static GearService gear() {
        return GEAR;
    }

    /** Talents des joueurs : arbres, achats, emplacements actifs. */
    public static TalentService talents() {
        return TALENTS;
    }

    /** Butin de donjon : tirages et trouvailles. */
    public static com.arcadia.dungeon.marker.ChestReveal chests() {
        return CHESTS;
    }

    /** Butin des coffres de donjon : ouverture, prises, écran de butin. */
    public static com.arcadia.dungeon.gear.ChestLootService chestLoot() {
        return CHEST_LOOT;
    }

    public static LootService loot() {
        return LOOT;
    }

    /** Lieu central : pose, personnages, retour. */
    public static com.arcadia.dungeon.sanctuary.SanctuaryService sanctuary() {
        return SANCTUARY;
    }

    /** Rouages et marchand. */
    public static com.arcadia.dungeon.economy.EconomyService economy() {
        return ECONOMY;
    }

    /** Dialogues des personnages et intros de boss. */
    public static com.arcadia.dungeon.dialogue.DialogueService dialogues() {
        return DIALOGUES;
    }

    /** Quêtes du jour et permanentes, journal des joueurs. */
    public static com.arcadia.dungeon.admin.AdminService admin() {
        return ADMIN;
    }

    /** Écran Butin du menu d'administration : tables de butin des coffres, simulateur. */
    public static com.arcadia.dungeon.admin.LootAdminService lootAdmin() {
        return LOOT_ADMIN;
    }

    public static com.arcadia.dungeon.admin.ContentService content() {
        return CONTENT;
    }

    public static com.arcadia.dungeon.quest.QuestService quests() {
        return QUESTS;
    }

    public static NetServer net() {
        return NET;
    }

    public static HudSender hud() {
        return HUD;
    }
}
