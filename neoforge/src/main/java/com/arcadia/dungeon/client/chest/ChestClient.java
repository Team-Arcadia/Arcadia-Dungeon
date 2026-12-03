package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.marker.ChestReveal;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.world.DungeonDimension;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Coffres de donjon connus du client : allure, orientation et heure d'ouverture de chaque coffre marqué de la partie,
 * reçus par le message d'effet {@value ChestReveal#FX} (entrée en donjon : coffres fermés et déjà ouverts ; ouverture :
 * à tous les joueurs de la partie). L'état ouvert reste jusqu'au changement de niveau ou à la déconnexion. Branche le
 * rendu des coffres ({@link DungeonChestRenderer}), l'effet d'ouverture ({@link ChestFx}) et la lueur ({@link ChestGlow}).
 * Tableaux fixes : rien n'est alloué à l'image. Client seulement.
 */
public final class ChestClient {

    static final int MAX = 128;
    static final long[] POS = new long[MAX];
    static final int[] STYLE = new int[MAX];
    static final float[] YAW = new float[MAX];
    /** Heure de jeu de l'ouverture, {@link Long#MIN_VALUE} : fermé. */
    static final long[] OPENED_AT = new long[MAX];
    static int count;
    private static final Long2IntOpenHashMap INDEX = new Long2IntOpenHashMap();
    private static final Long2ObjectOpenHashMap<AABB> BOXES = new Long2ObjectOpenHashMap<>();
    private static ClientLevel level;

    static {
        INDEX.defaultReturnValue(-1);
    }

    private ChestClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(DungeonChestRenderer::registerLayers);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerBlockEntityRenderer(BlockEntityType.CHEST, DungeonChestRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> event.registerBlockEntityRenderer(
                com.arcadia.dungeon.block.ModBlocks.DUNGEON_CHEST_ENTITY.get(), DungeonChestBlockRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> event.registerEntityRenderer(
                com.arcadia.dungeon.entity.ModEntities.MODEL_DUMMY.get(), ModelDummyRenderer::new));
        ChestLootClient.register();
        FxEngine.register(ChestReveal.FX, new ChestFx());
        FxEngine.ambient(new ChestGlow());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    /**
     * Message d'effet reçu : un coffre de donjon est mis à jour.
     *
     * @return vrai si le moteur d'effets doit aussi le jouer (autres effets, ouverture)
     */
    public static boolean receive(SkillFx fx) {
        if (!ChestReveal.FX.equals(fx.effectId())) {
            return true;
        }
        ChestStyle style = ChestStyle.byOrdinal(fx.phase() & 7);
        if (style == null) {
            return false;
        }
        boolean opened = fx.phase() >= ChestReveal.OPENED;
        put(BlockPos.asLong(Mth.floor(fx.x()), Mth.floor(fx.y()), Mth.floor(fx.z())), style, fx.yaw(),
                opened ? fx.startTick() : Long.MIN_VALUE);
        return opened;
    }

    /** Ajoute ou met à jour un coffre (aussi utilisé par l'auto-test) ; une ouverture connue n'est jamais oubliée. */
    public static void put(long pos, ChestStyle style, float yaw, long openedAt) {
        checkLevel();
        int i = INDEX.get(pos);
        if (i < 0) {
            if (count >= MAX) {
                return;
            }
            i = count++;
            INDEX.put(pos, i);
            POS[i] = pos;
            OPENED_AT[i] = Long.MIN_VALUE;
        }
        STYLE[i] = style.ordinal();
        YAW[i] = yaw;
        if (openedAt != Long.MIN_VALUE && (OPENED_AT[i] == Long.MIN_VALUE || openedAt < OPENED_AT[i])) {
            OPENED_AT[i] = openedAt;
        }
    }

    /** Coffre de cette position ou -1. */
    static int slot(BlockPos pos) {
        checkLevel();
        return count == 0 ? -1 : INDEX.get(pos.asLong());
    }

    /** Vrai si ce coffre est connu du client (auto-test). */
    public static boolean knows(BlockPos pos) {
        return slot(pos) >= 0;
    }

    static ChestStyle style(int slot) {
        ChestStyle style = ChestStyle.byOrdinal(STYLE[slot]);
        return style == null ? ChestStyle.COMMON : style;
    }

    /** Ticks depuis l'ouverture (fractions comprises), -1 si fermé. */
    static float openAge(int slot, long gameTime, float partial) {
        long at = OPENED_AT[slot];
        return at == Long.MIN_VALUE ? -1 : Math.max(0, gameTime - at + partial);
    }

    /** Vrai dans la dimension des donjons : tout coffre simple y prend l'allure commune s'il n'est pas connu. */
    static boolean dungeon(Level world) {
        return world.dimension() == DungeonDimension.KEY;
    }

    /** Boîte de rendu du coffre (gardée : le test de vue la demande à chaque image). */
    static AABB box(BlockPos pos) {
        AABB box = BOXES.get(pos.asLong());
        if (box == null) {
            box = new AABB(pos).inflate(1.6, 0, 1.6).expandTowards(0, 2.2, 0);
            if (BOXES.size() > 512) {
                BOXES.clear();
            }
            BOXES.put(pos.asLong(), box);
        }
        return box;
    }

    static int count() {
        checkLevel();
        return count;
    }

    private static void checkLevel() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != level) {
            clear();
            level = current;
        }
    }

    public static void clear() {
        count = 0;
        INDEX.clear();
        BOXES.clear();
        level = Minecraft.getInstance().level;
    }
}
