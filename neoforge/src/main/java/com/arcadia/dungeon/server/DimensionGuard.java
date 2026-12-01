package com.arcadia.dungeon.server;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.mist.MistHall;
import com.arcadia.dungeon.world.DungeonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

import java.util.function.Predicate;

/**
 * Protection des dimensions du mod (instances de donjon, lieu central qui y est posé, salle de la brume) contre ce
 * que le mod ne fait pas lui-même : explosions, griefing des mobs, fluides qui posent des blocs (lave qui met le feu),
 * pistons, casse, pose, outils et blocs à inventaire d'autres mods, apparitions naturelles, arrivées par la
 * téléportation d'autres mods. Le mod pose ses blocs par {@code setBlock}, sans ces événements : il n'est pas gêné.
 * <p>
 * Chaque écouteur commence par {@link #isOurs}, deux comparaisons de référence sans allocation : hors de nos
 * dimensions, il sort aussitôt. Passent : le nœud {@link ModPermissions#PROTECTION_BYPASS} en créatif, une session
 * de l'éditeur (atelier) ; les joueurs en partie restent sous la protection des parties.
 */
public final class DimensionGuard {

    /** GameTests : niveau traité comme une dimension du mod. */
    private static volatile Level testLevel;
    /** Règle « peut construire » (joueur), remplaçable par les tests. */
    private static Predicate<Player> builder = DimensionGuard::defaultBuilder;
    private static final StackWalker WALKER = StackWalker.getInstance();

    private DimensionGuard() {}

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGH, (ExplosionEvent.Detonate event) -> onDetonate(event));
        bus.addListener(EventPriority.HIGH, (EntityMobGriefingEvent event) -> {
            if (isOurs(event.getEntity().level())) {
                event.setCanGrief(false);
            }
        });
        bus.addListener(EventPriority.HIGH, (BlockEvent.BreakEvent event) -> {
            if (isOurs(event.getLevel()) && !mayBuild(event.getPlayer())) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGH, (BlockEvent.EntityPlaceEvent event) -> {
            if (isOurs(event.getLevel()) && !(event.getEntity() instanceof Player player && mayBuild(player))) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGH, (BlockEvent.FluidPlaceBlockEvent event) -> {
            if (isOurs(event.getLevel())) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGH, (PistonEvent.Pre event) -> {
            if (isOurs(event.getLevel())) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGH, (BlockEvent.BlockToolModificationEvent event) -> {
            if (isOurs(event.getLevel()) && !mayBuild(event.getPlayer())) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGH, (BlockEvent.FarmlandTrampleEvent event) -> {
            if (isOurs(event.getLevel())) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock event) -> onUseBlock(event));
        bus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickItem event) -> {
            if (isOurs(event.getLevel()) && event.getItemStack().getItem() instanceof BucketItem
                    && !mayBuild(event.getEntity())) {
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGH, (MobSpawnEvent.SpawnPlacementCheck event) -> {
            if (isOurs(event.getLevel().getLevel()) && natural(event.getSpawnType())) {
                event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
            }
        });
        bus.addListener(EventPriority.HIGH, (EntityTravelToDimensionEvent event) -> {
            if (refusesArrival(event.getEntity(), event.getDimension())) {
                event.setCanceled(true);
            }
        });
        ArcadiaDungeon.LOGGER.debug("Protection des dimensions branchée");
    }

    // ---------------------------------------------------------------- règles

    /** Vrai si le niveau est une dimension du mod (ou le niveau de test), protection active. */
    public static boolean isOurs(LevelAccessor level) {
        if (!(level instanceof Level world) || world.isClientSide() || !ServerSettings.protectDimensions()) {
            return false;
        }
        ResourceKey<Level> key = world.dimension();
        return key == DungeonDimension.KEY || key == MistHall.KEY || world == testLevel;
    }

    /** Vrai si la dimension est une des nôtres (sans regarder le réglage ni le niveau de test). */
    public static boolean isOurDimension(ResourceKey<Level> key) {
        return key == DungeonDimension.KEY || key == MistHall.KEY;
    }

    static void onDetonate(ExplosionEvent.Detonate event) {
        if (isOurs(event.getLevel())) {
            event.getAffectedBlocks().clear();
        }
    }

    /** Blocs à inventaire d'autres mods (et de Minecraft) : ni ouverts ni vidés par un joueur sans droit. */
    static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (!isOurs(level) || mayBuild(event.getEntity())) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return;
        }
        ResourceLocation type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType());
        if (type != null && ArcadiaDungeon.MOD_ID.equals(type.getNamespace())) {
            // Blocs du mod (coffres de donjon) : leurs règles sont les leurs.
            return;
        }
        if (entity instanceof Container
                || level.getCapability(Capabilities.ItemHandler.BLOCK, pos, level.getBlockState(pos), entity, null) != null) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static boolean natural(MobSpawnType type) {
        return type == MobSpawnType.NATURAL || type == MobSpawnType.CHUNK_GENERATION || type == MobSpawnType.PATROL;
    }

    /**
     * Arrivée dans une dimension du mod refusée si elle ne vient pas du code du mod (téléportation d'un autre mod,
     * commande d'un autre mod). Événement rare : la pile d'appels est lue seulement ici. Un joueur avec le nœud
     * {@link ModPermissions#PROTECTION_BYPASS} passe.
     */
    public static boolean refusesArrival(Entity entity, ResourceKey<Level> target) {
        if (!isOurDimension(target) || !ServerSettings.protectDimensions() || entity.level().isClientSide()) {
            return false;
        }
        if (entity instanceof ServerPlayer player && ModPermissions.has(player, ModPermissions.PROTECTION_BYPASS)) {
            return false;
        }
        return !calledByMod();
    }

    /** Vrai si le déplacement en cours a été demandé par une classe du mod (après le crochet NeoForge). */
    static boolean calledByMod() {
        return WALKER.walk(frames -> frames
                .dropWhile(frame -> !frame.getClassName().startsWith("net.neoforged.neoforge.common.CommonHooks"))
                .anyMatch(frame -> frame.getClassName().startsWith("com.arcadia.dungeon.")));
    }

    /** Peut casser, poser, utiliser des outils et des inventaires dans nos dimensions (hors partie). */
    public static boolean mayBuild(Player player) {
        return player != null && builder.test(player);
    }

    private static boolean defaultBuilder(Player player) {
        if (!(player instanceof ServerPlayer server)) {
            return false;
        }
        if (ArcadiaDungeon.editor().session(server.getUUID()).isPresent()) {
            return true;
        }
        return server.isCreative() && ModPermissions.has(server, ModPermissions.PROTECTION_BYPASS);
    }

    // ---------------------------------------------------------------- tests

    /** GameTests : protège aussi ce niveau ({@code null} : aucun). */
    public static void testLevel(Level level) {
        testLevel = level;
    }

    /** GameTests : règle « peut construire » ({@code null} : celle du serveur). */
    public static void testBuilder(Predicate<Player> rule) {
        builder = rule == null ? DimensionGuard::defaultBuilder : rule;
    }
}
