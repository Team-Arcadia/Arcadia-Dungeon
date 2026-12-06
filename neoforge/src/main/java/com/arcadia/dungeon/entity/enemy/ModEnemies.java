package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/**
 * Ennemis du sanctuaire et des Cimes, leurs boss, et les deux entités de leurs attaques (zone annoncée, trait). Les zones et les
 * traits ne sont ni sauvegardés ni invocables.
 */
public final class ModEnemies {

    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ArcadiaDungeon.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<SoldierEntity>> SOLDIER =
            monster("sanctum_soldier", SoldierEntity::new, 0.7F, 2.0F, 1.75F);
    public static final DeferredHolder<EntityType<?>, EntityType<MarksmanEntity>> MARKSMAN =
            monster("sanctum_marksman", MarksmanEntity::new, 0.6F, 1.9F, 1.65F);
    public static final DeferredHolder<EntityType<?>, EntityType<ArcanistEntity>> ARCANIST =
            monster("sanctum_arcanist", ArcanistEntity::new, 0.6F, 1.95F, 1.7F);
    public static final DeferredHolder<EntityType<?>, EntityType<ColossusEntity>> COLOSSUS =
            monster("sanctum_colossus", ColossusEntity::new, 1.4F, 2.6F, 2.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<RegentEntity>> REGENT =
            monster("sanctum_regent", RegentEntity::new, 1.5F, 3.6F, 3.1F);

    public static final DeferredHolder<EntityType<?>, EntityType<HazardEntity>> HAZARD = TYPES.register("hazard",
            () -> EntityType.Builder.<HazardEntity>of(HazardEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.1F)
                    .clientTrackingRange(6)
                    .updateInterval(20)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ArcadiaDungeon.MOD_ID + ":hazard"));
    public static final DeferredHolder<EntityType<?>, EntityType<BoltEntity>> BOLT = TYPES.register("bolt",
            () -> EntityType.Builder.<BoltEntity>of(BoltEntity::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(6)
                    .updateInterval(1)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ArcadiaDungeon.MOD_ID + ":bolt"));

    // Les Cimes : chevaliers et bêtes de roche, mini-boss, sa bannière, boss.
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksSquireEntity>> PEAKS_SQUIRE =
            monster("peaks_squire", PeaksSquireEntity::new, 0.7F, 2.0F, 1.75F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksBulwarkEntity>> PEAKS_BULWARK =
            monster("peaks_bulwark", PeaksBulwarkEntity::new, 0.9F, 2.1F, 1.8F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksPikemanEntity>> PEAKS_PIKEMAN =
            monster("peaks_pikeman", PeaksPikemanEntity::new, 0.6F, 2.1F, 1.85F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksHoundEntity>> PEAKS_HOUND =
            monster("peaks_hound", PeaksHoundEntity::new, 0.9F, 1.0F, 0.8F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksGolemEntity>> PEAKS_GOLEM =
            monster("peaks_golem", PeaksGolemEntity::new, 1.6F, 2.9F, 2.3F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksCaptainEntity>> PEAKS_CAPTAIN =
            monster("peaks_captain", PeaksCaptainEntity::new, 0.8F, 2.4F, 2.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksBannerEntity>> PEAKS_BANNER =
            monster("peaks_banner", PeaksBannerEntity::new, 0.6F, 3.0F, 2.5F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksChampionEntity>> PEAKS_CHAMPION =
            monster("peaks_champion", PeaksChampionEntity::new, 1.5F, 3.6F, 3.1F);
    /** Image d'un rocher en vol (lancer du golem, éboulements) : ni sauvegardée ni invocable. */
    public static final DeferredHolder<EntityType<?>, EntityType<PeaksRockEntity>> PEAKS_ROCK = TYPES.register(
            "peaks_rock", () -> EntityType.Builder.<PeaksRockEntity>of(PeaksRockEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(6)
                    .updateInterval(20)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ArcadiaDungeon.MOD_ID + ":peaks_rock"));

    /**
     * Ennemi générique entièrement en données ({@code dungeon_custom_enemy}) : petite taille de base, la vraie vient de
     * sa définition (boîte et échelle).
     */
    public static final DeferredHolder<EntityType<?>, EntityType<CustomEnemyEntity>> CUSTOM = TYPES.register(
            "custom_enemy", () -> EntityType.Builder.<CustomEnemyEntity>of(CustomEnemyEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.6F)
                    .clientTrackingRange(10)
                    .build(ArcadiaDungeon.MOD_ID + ":custom_enemy"));

    private ModEnemies() {}

    private static <T extends EnemyEntity> DeferredHolder<EntityType<?>, EntityType<T>> monster(
            String name, EntityType.EntityFactory<T> factory, float width, float height, float eyes) {
        return TYPES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(width, height)
                .eyeHeight(eyes)
                .clientTrackingRange(8)
                .build(ArcadiaDungeon.MOD_ID + ":" + name));
    }

    /** Types des ennemis codés du mod (zones, traits et ennemi générique exclus). */
    public static List<EntityType<? extends EnemyEntity>> enemies() {
        return List.of(SOLDIER.get(), MARKSMAN.get(), ARCANIST.get(), COLOSSUS.get(), REGENT.get(),
                PEAKS_SQUIRE.get(), PEAKS_BULWARK.get(), PEAKS_PIKEMAN.get(), PEAKS_HOUND.get(),
                PEAKS_GOLEM.get(), PEAKS_CAPTAIN.get(), PEAKS_BANNER.get(), PEAKS_CHAMPION.get());
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(SOLDIER.get(), EnemyEntity.attributes(SoldierEntity.DEFAULTS).build());
            event.put(MARKSMAN.get(), EnemyEntity.attributes(MarksmanEntity.DEFAULTS).build());
            event.put(ARCANIST.get(), EnemyEntity.attributes(ArcanistEntity.DEFAULTS).build());
            event.put(COLOSSUS.get(), EnemyEntity.attributes(ColossusEntity.DEFAULTS).build());
            event.put(REGENT.get(), EnemyEntity.attributes(RegentEntity.DEFAULTS).build());
            event.put(PEAKS_SQUIRE.get(), EnemyEntity.attributes(PeaksSquireEntity.DEFAULTS).build());
            event.put(PEAKS_BULWARK.get(), EnemyEntity.attributes(PeaksBulwarkEntity.DEFAULTS).build());
            event.put(PEAKS_PIKEMAN.get(), EnemyEntity.attributes(PeaksPikemanEntity.DEFAULTS).build());
            event.put(PEAKS_HOUND.get(), EnemyEntity.attributes(PeaksHoundEntity.DEFAULTS).build());
            event.put(PEAKS_GOLEM.get(), EnemyEntity.attributes(PeaksGolemEntity.DEFAULTS).build());
            event.put(PEAKS_CAPTAIN.get(), EnemyEntity.attributes(PeaksCaptainEntity.DEFAULTS).build());
            event.put(PEAKS_BANNER.get(), EnemyEntity.attributes(PeaksBannerEntity.DEFAULTS).build());
            event.put(PEAKS_CHAMPION.get(), EnemyEntity.attributes(PeaksChampionEntity.DEFAULTS).build());
            event.put(CUSTOM.get(), EnemyEntity.attributes(CustomEnemyEntity.DEFAULTS).build());
        });
    }
}
