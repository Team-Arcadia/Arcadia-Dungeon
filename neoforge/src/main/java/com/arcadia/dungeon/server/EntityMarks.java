package com.arcadia.dungeon.server;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Marques des entités du mod, en pièces jointes NeoForge : lues par {@code hasData} sans rien créer sur les entités
 * des autres mods (contrairement à {@code getPersistentData()}, qui crée et sauvegarde une table sur toute entité
 * interrogée). Une pièce jointe n'est écrite au disque que sur les entités qui la portent.
 */
public final class EntityMarks {

    /** Anciennes clés des données persistantes, relues une fois au chargement dans les dimensions du mod. */
    public static final String LEGACY_RUN = "arcadia_dungeon_run";
    public static final String LEGACY_LOOTLESS = "arcadia_dungeon_lootless";
    public static final String LEGACY_PREVIEW = "arcadia_dungeon_spawn_preview";

    private static final UUID NONE = new UUID(0L, 0L);
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ArcadiaDungeon.MOD_ID);

    /** Partie à laquelle appartient un mob. */
    public static final Supplier<AttachmentType<UUID>> RUN = TYPES.register("run_token",
            () -> AttachmentType.builder(() -> NONE).serialize(UUIDUtil.CODEC).build());
    /** Renfort de boss : suivi par la partie, sans butin. */
    public static final Supplier<AttachmentType<Boolean>> LOOTLESS = TYPES.register("lootless",
            () -> AttachmentType.builder(() -> Boolean.FALSE).serialize(Codec.BOOL).build());
    /** Ennemi apparu par une commande de débogage : ni butin ni progression de quête (sauf option debugLoot). */
    public static final Supplier<AttachmentType<Boolean>> DEBUG = TYPES.register("debug_spawn",
            () -> AttachmentType.builder(() -> Boolean.FALSE).serialize(Codec.BOOL).build());
    /** Mob d'un essai de vagues de l'éditeur. */
    public static final Supplier<AttachmentType<UUID>> PREVIEW = TYPES.register("spawn_preview",
            () -> AttachmentType.builder(() -> NONE).serialize(UUIDUtil.CODEC).build());

    private EntityMarks() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    // ---------------------------------------------------------------- partie

    /** Marque de la partie, ou {@code null} : aucune allocation pour une entité non marquée. */
    public static UUID run(Entity entity) {
        AttachmentType<UUID> type = RUN.get();
        return entity != null && entity.hasData(type) ? entity.getData(type) : null;
    }

    public static void markRun(Entity entity, UUID token) {
        entity.setData(RUN.get(), token);
    }

    public static boolean lootless(Entity entity) {
        AttachmentType<Boolean> type = LOOTLESS.get();
        return entity.hasData(type) && entity.getData(type);
    }

    public static void markLootless(Entity entity) {
        entity.setData(LOOTLESS.get(), Boolean.TRUE);
    }

    public static boolean debugSpawned(Entity entity) {
        AttachmentType<Boolean> type = DEBUG.get();
        return entity != null && entity.hasData(type) && entity.getData(type);
    }

    public static void markDebugSpawned(Entity entity) {
        entity.setData(DEBUG.get(), Boolean.TRUE);
    }

    // ---------------------------------------------------------------- essais de vagues

    public static UUID preview(Entity entity) {
        AttachmentType<UUID> type = PREVIEW.get();
        return entity != null && entity.hasData(type) ? entity.getData(type) : null;
    }

    public static boolean isPreview(Entity entity) {
        return entity != null && entity.hasData(PREVIEW.get());
    }

    public static void markPreview(Entity entity, UUID token) {
        entity.setData(PREVIEW.get(), token);
    }

    // ---------------------------------------------------------------- reprise

    /**
     * Mob relu du disque dans une dimension du mod avec les anciennes marques (données persistantes) : elles passent
     * en pièces jointes et quittent la table. Seuls les mobs sont lus (les marques n'ont jamais porté sur autre chose).
     */
    public static void migrateLegacy(Entity entity) {
        if (!(entity instanceof Mob)) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.isEmpty()) {
            return;
        }
        if (data.hasUUID(LEGACY_RUN)) {
            markRun(entity, data.getUUID(LEGACY_RUN));
            data.remove(LEGACY_RUN);
        }
        if (data.getBoolean(LEGACY_LOOTLESS)) {
            markLootless(entity);
        }
        data.remove(LEGACY_LOOTLESS);
        if (data.hasUUID(LEGACY_PREVIEW)) {
            markPreview(entity, data.getUUID(LEGACY_PREVIEW));
            data.remove(LEGACY_PREVIEW);
        }
    }
}
