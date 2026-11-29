package com.arcadia.dungeon.entity;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entités du mod. La tourelle n'est ni sauvegardée ni invocable par commande : seule la compétence la pose. */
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

    private ModEntities() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
