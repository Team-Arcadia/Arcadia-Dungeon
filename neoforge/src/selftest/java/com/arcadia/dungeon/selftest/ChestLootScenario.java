package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.chest.ChestLootClient;
import com.arcadia.dungeon.client.chest.ChestLootScreen;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearSpecial;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import com.arcadia.dungeon.marker.ChestReveal;
import com.arcadia.dungeon.net.ChestLootState;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Écran de butin d'un coffre de donjon en captures (partie de {@code -Pselftest=chests}) : un vrai bloc
 * {@code arcadia_dungeon:dungeon_chest} légendaire est posé, le client reçoit les mêmes messages que du serveur
 * (ouverture, puis butin avec {@code opening}) ; captures : animation sans écran, apparition des objets, bannière
 * « Légendaire ! », fiche comparée à la pièce portée, « Tout prendre » (réponse vide du serveur simulée).
 */
final class ChestLootScenario {

    private static final String CLASS = "arcadia_dungeon:guardian";

    private ChestLootScenario() {}

    static void add(Scenario s, Supplier<BlockPos> chest, Consumer<Consumer<ServerPlayer>> onPlayer) {
        s.act("bloc coffre légendaire posé", () -> Scenarios.server(server -> {
                    server.overworld().setBlock(chest.get(),
                            DungeonChestBlock.state(Direction.SOUTH, ChestStyle.LEGENDARY), 2);
                    return null;
                }))
                .act("caméra devant le bloc, interface visible", () -> {
                    onPlayer.accept(p -> look(p, chest.get()));
                    Scenarios.mc().options.hideGui = false;
                })
                .waitTicks(15)
                .expect("bloc du mod côté client", () -> Scenarios.mc().level.getBlockState(chest.get()).getBlock()
                        instanceof DungeonChestBlock, () -> "bloc " + Scenarios.mc().level.getBlockState(chest.get()))
                .shot("butin-0-bloc-ferme")
                .act("ouverture annoncée et butin reçu", () -> {
                    ClientState.INSTANCE.gearState(worn());
                    long now = Scenarios.mc().level.getGameTime();
                    BlockPos at = chest.get();
                    ClientState.INSTANCE.skillFx(new SkillFx(ChestReveal.FX, ChestStyle.LEGENDARY.ordinal()
                            + ChestReveal.OPENED, at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
                            Direction.SOUTH.toYRot(), at.asLong(), new UUID(0L, 0L), now));
                    ClientState.INSTANCE.chestLoot(loot(chest.get()));
                })
                .waitTicks(16)
                .expect("animation en vue libre, sans écran", () -> ChestLootClient.animating()
                        && Scenarios.mc().screen == null, () -> "écran " + Scenarios.mc().screen)
                .shot("butin-1-animation-sans-ecran")
                .until("écran de butin ouvert", 120, () -> Scenarios.mc().screen instanceof ChestLootScreen)
                .waitTicks(10)
                .shot("butin-2-apparition")
                .until("bannière légendaire", 120, () -> screen() != null && screen().bannerAgeForTest() >= 60)
                .shot("butin-3-legendaire")
                .until("tout apparu", 200, () -> screen() != null && screen().revealedForTest())
                .waitTicks(30)
                .act("fiche de la pièce légendaire (comparée à l'anneau porté)", () -> screen().selectForTest(2))
                .waitTicks(6)
                .shot("butin-4-survol-comparaison")
                .act("tout prendre (réponse du serveur simulée)", () -> screen().takeAllForTest())
                .waitTicks(4)
                .shot("butin-5-tout-prendre")
                .until("écran refermé", 80, () -> Scenarios.mc().screen == null)
                .act("bloc retiré", () -> Scenarios.server(server -> {
                    server.overworld().removeBlock(chest.get(), false);
                    return null;
                })).always();
    }

    private static ChestLootScreen screen() {
        return Scenarios.mc().screen instanceof ChestLootScreen screen ? screen : null;
    }

    private static GearPiece piece(int id, String base, GearSlot slot, Rarity rarity, int level, List<StatRoll> stats,
                                   GearSpecial special, int value) {
        String classId = base.endsWith("class_weapon") ? CLASS : "";
        return new GearPiece(id, "arcadia_dungeon:" + base, "arcadia_dungeon.gear." + base, slot, classId, rarity, level,
                stats, special, value, true);
    }

    /** Pièces portées : un anneau commun, pour la comparaison de la pièce légendaire. */
    private static GearState worn() {
        GearPiece ring = piece(900, "focus_ring", GearSlot.RING, Rarity.UNCOMMON, 3,
                List.of(new StatRoll(GearStat.CRIT, 6), new StatRoll(GearStat.ENERGY, 9)), null, 0);
        List<Integer> worn = new java.util.ArrayList<>();
        for (GearSlot slot : GearSlot.values()) {
            worn.add(slot == GearSlot.RING ? 900 : 0);
        }
        return new GearState(List.of(ring), worn, 48, CLASS, false);
    }

    private static ChestLootState loot(BlockPos at) {
        List<ChestLootState.Entry> entries = List.of(
                new ChestLootState.Entry(1, piece(1, "copper_coat", GearSlot.ARMOR, Rarity.UNCOMMON, 4,
                        List.of(new StatRoll(GearStat.HEALTH, 9), new StatRoll(GearStat.DAMAGE, 5)), null, 0),
                        ItemStack.EMPTY),
                new ChestLootState.Entry(2, piece(2, "cog_talisman", GearSlot.CHARM, Rarity.RARE, 5,
                        List.of(new StatRoll(GearStat.ENERGY, 14), new StatRoll(GearStat.COOLDOWN, 7)),
                        GearSpecial.ENERGY_ON_KILL, 6), ItemStack.EMPTY),
                new ChestLootState.Entry(3, piece(3, "focus_ring", GearSlot.RING, Rarity.LEGENDARY, 6,
                        List.of(new StatRoll(GearStat.CRIT, 18), new StatRoll(GearStat.DAMAGE, 16),
                                new StatRoll(GearStat.ENERGY, 20), new StatRoll(GearStat.COOLDOWN, 11)),
                        GearSpecial.LIFESTEAL, 20), ItemStack.EMPTY),
                new ChestLootState.Entry(4, piece(4, "class_weapon", GearSlot.WEAPON, Rarity.EPIC, 6,
                        List.of(new StatRoll(GearStat.DAMAGE, 22), new StatRoll(GearStat.CRIT, 12),
                                new StatRoll(GearStat.HEALTH, 14)), GearSpecial.SWIFTNESS, 12), ItemStack.EMPTY),
                new ChestLootState.Entry(5, null, new ItemStack(Items.BREAD, 3)),
                new ChestLootState.Entry(6, null, new ItemStack(Items.GOLDEN_APPLE, 1)),
                new ChestLootState.Entry(7, null, new ItemStack(Items.ARROW, 16)));
        return new ChestLootState(at.asLong(), ChestStyle.LEGENDARY.ordinal(), true, 27, 24, ChestLootState.NONE,
                entries);
    }

    private static void look(ServerPlayer p, BlockPos at) {
        double cx = at.getX() + 0.5 + 0.9;
        double cy = at.getY() - 0.2;
        double cz = at.getZ() + 0.5 + 2.4;
        double dx = at.getX() + 0.5 - cx;
        double dz = at.getZ() + 0.5 - cz;
        double dy = at.getY() + 0.6 - (cy + p.getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.teleportTo(p.server.overworld(), cx, cy, cz, yaw, pitch);
    }
}
