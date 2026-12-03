package com.arcadia.dungeon.client.model;

import com.arcadia.dungeon.client.chest.BossChestGeometry;
import com.arcadia.dungeon.client.chest.CommonChestGeometry;
import com.arcadia.dungeon.client.chest.EpicChestGeometry;
import com.arcadia.dungeon.client.chest.LegendaryChestGeometry;
import com.arcadia.dungeon.client.chest.RareChestGeometry;
import com.arcadia.dungeon.client.entity.FamiliarGeometry;
import com.arcadia.dungeon.client.entity.TurretGeometry;
import com.arcadia.dungeon.client.entity.enemy.ArcanistGeometry;
import com.arcadia.dungeon.client.entity.enemy.ColossusGeometry;
import com.arcadia.dungeon.client.entity.enemy.MarksmanGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksBannerGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksBulwarkGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksCaptainGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksChampionGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksGolemGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksHoundGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksPikemanGeometry;
import com.arcadia.dungeon.client.entity.enemy.PeaksSquireGeometry;
import com.arcadia.dungeon.client.entity.enemy.RegentGeometry;
import com.arcadia.dungeon.client.entity.enemy.SoldierGeometry;
import com.arcadia.dungeon.client.entity.npc.ClassMasterGeometry;
import com.arcadia.dungeon.client.entity.npc.DungeonMasterGeometry;
import com.arcadia.dungeon.client.entity.npc.MerchantGeometry;
import com.arcadia.dungeon.client.entity.trap.BoltRainGeometry;
import com.arcadia.dungeon.client.entity.trap.ChainSnareGeometry;
import com.arcadia.dungeon.client.entity.trap.CollapseRiftGeometry;
import com.arcadia.dungeon.client.entity.trap.CrystalTurretGeometry;
import com.arcadia.dungeon.client.entity.trap.GearGrinderGeometry;
import com.arcadia.dungeon.client.entity.trap.PendulumGeometry;
import com.arcadia.dungeon.client.entity.trap.PistonWallGeometry;
import com.arcadia.dungeon.client.entity.trap.RockfallGeometry;
import com.arcadia.dungeon.client.entity.trap.SawRailGeometry;
import com.arcadia.dungeon.client.entity.trap.SteamVentsGeometry;
import com.arcadia.dungeon.client.entity.trap.TeslaCoilsGeometry;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;

import java.util.Arrays;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Catalogue des géométries compilées : les modèles remplaçables du mod, leurs os et ceux que les animations visent.
 * {@link ModelLibrary} les inscrit à son chargement, dans cet ordre.
 */
final class CompiledModels {

    private static final String[] ENEMY_BONES = {"root", "body", "head", "arm_r", "arm_l", "leg_r", "leg_l", "weapon",
            "shield", "halo", "gear", "plate_r", "plate_l", "robe", "core", "hind_r", "hind_l", "tail", "jaw", "cape",
            "banner", "boulder", "cloth1", "cloth2", "cloth3"};
    private static final String[] CHAMPION_BONES = {"blade_edge", "eyes", "halo_glow", "veins_arm_l", "veins_arm_r",
            "veins_leg_l", "veins_leg_r"};
    private static final String[] NPC_BONES = {"root", "body", "head", "arm_r", "arm_l", "leg_r", "leg_l", "weapon",
            "orrery", "orrery_core", "sigils", "sigil_guardian", "sigil_mage", "sigil_engineer", "sigil_hunter",
            "lantern", "scale", "pack", "book"};
    private static final String[] FAMILIAR_BONES = {"root", "leg_fr", "leg_fl", "leg_br", "leg_bl", "body", "head",
            "jaw", "ear_r", "ear_l", "tail", "tail_tip", "gear"};
    /** Os de la tourelle, dans l'ordre des indices de {@link TurretGeometry}. */
    private static final String[] TURRET_NAMES = {"base", "gear", "gear_diag", "hub_glow", "leg0", "strut0", "foot0",
            "leg1", "strut1", "foot1", "leg2", "strut2", "foot2", "head", "pitch", "barrel", "muzzle_glow", "flash",
            "coil_l", "coil_l_glow", "coil_r", "coil_r_glow", "crystal_seat", "crystal"};
    private static final String[] TURRET_BONES = {"base", "gear", "head", "pitch", "barrel", "flash", "coil_l_glow",
            "coil_r_glow", "crystal", "strut0", "strut1", "strut2", "foot0", "foot1", "foot2"};
    private static final String[] TRAP_BONES = {"root", "rotor", "arm", "blade", "beam", "lamp", "core"};
    private static final String[] CHEST_BONES = {"root", "lid", "lock_dial", "lock_gear_r", "lock_gear_l", "latch_r",
            "latch_l", "inner", "side_gear_r", "side_gear_l", "back_gear", "body", "coin", "fly_gear"};

    /** Reçoit chaque modèle du catalogue : identifiant, texture, os, lueurs, géométrie et os animés. */
    interface Sink {
        void register(String id, String texture, String[] names, boolean[] glow, Supplier<LayerDefinition> layer,
                      Function<ModelPart, ModelPart[]> parts, String[] animated);
    }

    private final Sink sink;

    private CompiledModels(Sink sink) {
        this.sink = sink;
    }

    /** Inscrit les modèles dans l'ordre du catalogue. */
    static void registerAll(Sink sink) {
        new CompiledModels(sink).all();
    }

    private void all() {
        enemy("sanctum_soldier", SoldierGeometry.NAMES, SoldierGeometry.GLOW, SoldierGeometry::createBodyLayer,
                SoldierGeometry::parts);
        enemy("sanctum_marksman", MarksmanGeometry.NAMES, MarksmanGeometry.GLOW, MarksmanGeometry::createBodyLayer,
                MarksmanGeometry::parts);
        enemy("sanctum_arcanist", ArcanistGeometry.NAMES, ArcanistGeometry.GLOW, ArcanistGeometry::createBodyLayer,
                ArcanistGeometry::parts);
        enemy("sanctum_colossus", ColossusGeometry.NAMES, ColossusGeometry.GLOW, ColossusGeometry::createBodyLayer,
                ColossusGeometry::parts);
        enemy("sanctum_regent", RegentGeometry.NAMES, RegentGeometry.GLOW, RegentGeometry::createBodyLayer,
                RegentGeometry::parts);
        enemy("peaks_squire", PeaksSquireGeometry.NAMES, PeaksSquireGeometry.GLOW,
                PeaksSquireGeometry::createBodyLayer, PeaksSquireGeometry::parts);
        enemy("peaks_bulwark", PeaksBulwarkGeometry.NAMES, PeaksBulwarkGeometry.GLOW,
                PeaksBulwarkGeometry::createBodyLayer, PeaksBulwarkGeometry::parts);
        enemy("peaks_pikeman", PeaksPikemanGeometry.NAMES, PeaksPikemanGeometry.GLOW,
                PeaksPikemanGeometry::createBodyLayer, PeaksPikemanGeometry::parts);
        enemy("peaks_hound", PeaksHoundGeometry.NAMES, PeaksHoundGeometry.GLOW, PeaksHoundGeometry::createBodyLayer,
                PeaksHoundGeometry::parts);
        enemy("peaks_golem", PeaksGolemGeometry.NAMES, PeaksGolemGeometry.GLOW, PeaksGolemGeometry::createBodyLayer,
                PeaksGolemGeometry::parts);
        enemy("peaks_captain", PeaksCaptainGeometry.NAMES, PeaksCaptainGeometry.GLOW,
                PeaksCaptainGeometry::createBodyLayer, PeaksCaptainGeometry::parts);
        enemy("peaks_banner", PeaksBannerGeometry.NAMES, PeaksBannerGeometry.GLOW,
                PeaksBannerGeometry::createBodyLayer, PeaksBannerGeometry::parts);
        register("peaks_champion", "textures/entity/peaks_champion.png", PeaksChampionGeometry.NAMES,
                PeaksChampionGeometry.GLOW, PeaksChampionGeometry::createBodyLayer, PeaksChampionGeometry::parts,
                concat(ENEMY_BONES, CHAMPION_BONES));
        for (Object[] npc : new Object[][] {
                {"dungeon_master", DungeonMasterGeometry.NAMES, DungeonMasterGeometry.GLOW},
                {"class_master", ClassMasterGeometry.NAMES, ClassMasterGeometry.GLOW},
                {"merchant", MerchantGeometry.NAMES, MerchantGeometry.GLOW}}) {
            String id = (String) npc[0];
            register(id, "textures/entity/" + id + ".png", (String[]) npc[1], (boolean[]) npc[2],
                    switch (id) {
                        case "dungeon_master" -> DungeonMasterGeometry::createBodyLayer;
                        case "class_master" -> ClassMasterGeometry::createBodyLayer;
                        default -> MerchantGeometry::createBodyLayer;
                    },
                    switch (id) {
                        case "dungeon_master" -> DungeonMasterGeometry::parts;
                        case "class_master" -> ClassMasterGeometry::parts;
                        default -> MerchantGeometry::parts;
                    }, NPC_BONES);
        }
        register("hunter_familiar", "textures/entity/hunter_familiar.png", FamiliarGeometry.NAMES,
                FamiliarGeometry.GLOW, FamiliarGeometry::createBodyLayer, FamiliarGeometry::parts, FAMILIAR_BONES);
        register("engineer_turret", "textures/entity/turret.png", TURRET_NAMES, TurretGeometry.GLOW,
                TurretGeometry::createBodyLayer, TurretGeometry::parts, TURRET_BONES);
        trap("chain_snare", ChainSnareGeometry.NAMES, ChainSnareGeometry.GLOW, ChainSnareGeometry::createBodyLayer);
        trap("pendulum", PendulumGeometry.NAMES, PendulumGeometry.GLOW, PendulumGeometry::createBodyLayer);
        trap("piston_wall", PistonWallGeometry.NAMES, PistonWallGeometry.GLOW, PistonWallGeometry::createBodyLayer);
        trap("collapse_rift", CollapseRiftGeometry.NAMES, CollapseRiftGeometry.GLOW,
                CollapseRiftGeometry::createBodyLayer);
        trap("steam_vents", SteamVentsGeometry.NAMES, SteamVentsGeometry.GLOW, SteamVentsGeometry::createBodyLayer);
        trap("tesla_coils", TeslaCoilsGeometry.NAMES, TeslaCoilsGeometry.GLOW, TeslaCoilsGeometry::createBodyLayer);
        trap("gear_grinder", GearGrinderGeometry.NAMES, GearGrinderGeometry.GLOW,
                GearGrinderGeometry::createBodyLayer);
        trap("bolt_rain", BoltRainGeometry.NAMES, BoltRainGeometry.GLOW, BoltRainGeometry::createBodyLayer);
        trap("crystal_turret", CrystalTurretGeometry.NAMES, CrystalTurretGeometry.GLOW,
                CrystalTurretGeometry::createBodyLayer);
        trap("saw_rail", SawRailGeometry.NAMES, SawRailGeometry.GLOW, SawRailGeometry::createBodyLayer);
        trap("rockfall", RockfallGeometry.NAMES, RockfallGeometry.GLOW, RockfallGeometry::createBodyLayer);
        chest("common", CommonChestGeometry.NAMES, CommonChestGeometry.GLOW, CommonChestGeometry::createBodyLayer,
                CommonChestGeometry::parts);
        chest("rare", RareChestGeometry.NAMES, RareChestGeometry.GLOW, RareChestGeometry::createBodyLayer,
                RareChestGeometry::parts);
        chest("epic", EpicChestGeometry.NAMES, EpicChestGeometry.GLOW, EpicChestGeometry::createBodyLayer,
                EpicChestGeometry::parts);
        chest("legendary", LegendaryChestGeometry.NAMES, LegendaryChestGeometry.GLOW,
                LegendaryChestGeometry::createBodyLayer, LegendaryChestGeometry::parts);
        chest("boss", BossChestGeometry.NAMES, BossChestGeometry.GLOW, BossChestGeometry::createBodyLayer,
                BossChestGeometry::parts);
    }

    private String[] concat(String[] a, String[] b) {
        String[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private void enemy(String id, String[] names, boolean[] glow, Supplier<LayerDefinition> layer,
                              Function<ModelPart, ModelPart[]> parts) {
        register(id, "textures/entity/" + id + ".png", names, glow, layer, parts, ENEMY_BONES);
    }

    private void trap(String kind, String[] names, boolean[] glow, Supplier<LayerDefinition> layer) {
        register("trap_" + kind, "textures/entity/trap/" + kind + ".png", names, glow, layer, null, TRAP_BONES);
    }

    private void chest(String style, String[] names, boolean[] glow, Supplier<LayerDefinition> layer,
                              Function<ModelPart, ModelPart[]> parts) {
        register("chest_" + style, "textures/entity/chest/" + style + ".png", names, glow, layer, parts, CHEST_BONES);
    }
    private void register(String id, String texture, String[] names, boolean[] glow,
                          Supplier<LayerDefinition> layer, Function<ModelPart, ModelPart[]> parts,
                          String[] animated) {
        sink.register(id, texture, names, glow, layer, parts, animated);
    }
}
