package com.arcadia.dungeon.entity;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Entités du mod. La tourelle et le familier ne sont ni sauvegardés ni invocables par commande : seules les compétences les posent. Les
 * personnages du lieu central sont gardés avec le monde (posés par {@code sanctuary place}, invocables par un
 * opérateur).
 */
public final class ModEntities {

    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ArcadiaDungeon.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<TurretEntity>> TURRET = TYPES.register("turret",
            () -> EntityType.Builder.<TurretEntity>of(TurretEntity::new, MobCategory.MISC)
                    .sized(0.9F, 1.5F)
                    .eyeHeight(TurretEntity.PIVOT_HEIGHT)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ArcadiaDungeon.MOD_ID + ":turret"));

    /** Familier du Chasseur : posé par son passif à l'entrée en donjon, jamais sauvegardé ni invocable. */
    public static final DeferredHolder<EntityType<?>, EntityType<FamiliarEntity>> FAMILIAR = TYPES.register("familiar",
            () -> EntityType.Builder.<FamiliarEntity>of(FamiliarEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.9F)
                    .eyeHeight(0.7F)
                    .clientTrackingRange(10)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ArcadiaDungeon.MOD_ID + ":familiar"));
    /** Noyau d'un piège {@code trap} : posé par le piège au début de la partie (ou d'un essai), jamais sauvegardé. */
    public static final DeferredHolder<EntityType<?>, EntityType<TrapCoreEntity>> TRAP_CORE = TYPES.register("trap_core",
            () -> EntityType.Builder.<TrapCoreEntity>of(TrapCoreEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.8F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ArcadiaDungeon.MOD_ID + ":trap_core"));
    /** Prise des gravats d'un éboulement {@code collapse} : posée par le mécanisme, jamais sauvegardée. */
    public static final DeferredHolder<EntityType<?>, EntityType<RubbleEntity>> RUBBLE = TYPES.register("rubble",
            () -> EntityType.Builder.<RubbleEntity>of(RubbleEntity::new, MobCategory.MISC)
                    .sized(1F, 1F)
                    .clientTrackingRange(8)
                    .updateInterval(10)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ArcadiaDungeon.MOD_ID + ":rubble"));
    /** Mannequin de l'Atelier sans entité propre (coffres) : posé par {@code model spawn}, jamais sauvegardé. */
    public static final DeferredHolder<EntityType<?>, EntityType<ModelDummyEntity>> MODEL_DUMMY =
            TYPES.register("model_dummy",
                    () -> EntityType.Builder.<ModelDummyEntity>of(ModelDummyEntity::new, MobCategory.MISC)
                            .sized(0.9F, 0.9F)
                            .clientTrackingRange(8)
                            .updateInterval(20)
                            .fireImmune()
                            .noSave()
                            .noSummon()
                            .build(ArcadiaDungeon.MOD_ID + ":model_dummy"));
    public static final DeferredHolder<EntityType<?>, EntityType<SanctuaryNpc>> DUNGEON_MASTER =
            npc("dungeon_master", NpcRole.DUNGEON_MASTER, 0.7F, 2.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<SanctuaryNpc>> CLASS_MASTER =
            npc("class_master", NpcRole.CLASS_MASTER, 0.7F, 2.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<SanctuaryNpc>> MERCHANT =
            npc("merchant", NpcRole.MERCHANT, 0.8F, 1.9F);

    private ModEntities() {}

    private static DeferredHolder<EntityType<?>, EntityType<SanctuaryNpc>> npc(String name, NpcRole role, float width,
                                                                               float height) {
        return TYPES.register(name, () -> EntityType.Builder.<SanctuaryNpc>of(
                        (type, level) -> new SanctuaryNpc(type, level, role), MobCategory.MISC)
                .sized(width, height)
                .eyeHeight(height * 0.85F)
                .clientTrackingRange(8)
                .fireImmune()
                .build(ArcadiaDungeon.MOD_ID + ":" + name));
    }

    /** Type du personnage d'un rôle. */
    public static EntityType<SanctuaryNpc> npc(NpcRole role) {
        return switch (role) {
            case DUNGEON_MASTER -> DUNGEON_MASTER.get();
            case CLASS_MASTER -> CLASS_MASTER.get();
            case MERCHANT -> MERCHANT.get();
        };
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            for (NpcRole role : NpcRole.values()) {
                event.put(npc(role), SanctuaryNpc.attributes().build());
            }
            event.put(FAMILIAR.get(), FamiliarEntity.attributes().build());
        });
    }
}
