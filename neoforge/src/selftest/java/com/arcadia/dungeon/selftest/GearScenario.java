package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ResultScreen;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.LootFx;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.gear.GearBag;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.LootSource;
import com.arcadia.dungeon.core.gear.LootTable;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.net.RunResultPayload;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Butin et équipement en captures : écran d'équipement du hub (pièces portées, bonus, sac), fiche comparée d'une pièce
 * légendaire, écran de résultat qui dévoile le butin, puis les colonnes de butin des cinq raretés sur une dalle, de
 * nuit. Les pièces viennent des vraies tables du sanctuaire (graines fixes). Filtre : {@code -Pselftest=gear}.
 */
final class GearScenario {

    private static final String DUNGEON = "arcadia_dungeon:sanctum";
    private static final String CLASS = "arcadia_dungeon:mage";
    private static final int X = 112;
    private static final int Z = 64;
    private static final int SIZE = 14;

    private static final List<GearPiece> RESULT = new ArrayList<>();
    private static int showcase;
    private static int floorY;

    private GearScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("gear");
        s.act("classe Mage, sac rempli depuis les tables du sanctuaire", () -> onPlayer(GearScenario::fill))
                .until("équipement reçu par le client", 200, () -> {
                    GearState gear = ClientState.INSTANCE.gear();
                    return gear != null && gear.pieces().size() >= 12;
                })
                .act("hub ouvert sur l'équipement", () -> Scenarios.mc().setScreen(new HubScreen(HubScreen.EQUIPMENT)))
                .until("écran d'équipement ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.EQUIPMENT)
                .waitTicks(30)
                .check("pièces portées et sac", () -> {
                    GearState gear = ClientState.INSTANCE.gear();
                    int worn = 0;
                    for (GearSlot slot : GearSlot.values()) {
                        worn += gear.worn(slot) != null ? 1 : 0;
                    }
                    return worn == 3 ? null : "pièces portées : " + worn;
                })
                .shot("equipement")
                .act("pièce légendaire choisie : fiche comparée", () -> {
                    if (Scenarios.mc().screen instanceof HubScreen hub) {
                        hub.selectGear(showcase);
                    }
                })
                .waitTicks(10)
                .check("pièce choisie présente", () -> ClientState.INSTANCE.gear().piece(showcase) != null ? null
                        : "pièce " + showcase + " absente")
                .shot("equipement-comparaison")
                .act("écran de résultat avec butin", () -> ClientState.INSTANCE.runResult(new RunResultPayload(DUNGEON,
                        "arcadia_dungeon.dungeon.sanctum.name", "42", Outcome.VICTORY.ordinal(), 20 * 412, 9, 9,
                        "arcadia_dungeon.class.mage.name", 240, 3, 4, 20 * 455, true,
                        List.of(new RunResultPayload.Item("minecraft:emerald", 4)), List.copyOf(RESULT))))
                .until("résultat affiché", 100, () -> Scenarios.mc().screen instanceof ResultScreen)
                .waitTicks(120)
                .shot("resultat-butin")
                .act("dalle de nuit, spectateur, interface masquée", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.hideGui = true;
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> {
                        p.setGameMode(GameType.SPECTATOR);
                        p.teleportTo(p.serverLevel(), X + SIZE / 2.0 + 0.5, floorY + 3.2, Z + SIZE - 1.5, 180, 22);
                    });
                })
                .until("caméra arrivée", 200, () -> Scenarios.mc().player.distanceToSqr(X + SIZE / 2.0 + 0.5,
                        floorY + 3.2, Z + SIZE - 1.5) < 0.5)
                .act("aucun écran", () -> Scenarios.mc().setScreen(null))
                .waitTicks(30)
                .act("cinq butins, du commun au légendaire", GearScenario::loot)
                .waitTicks(5)
                .check("effets de butin actifs", () -> FxEngine.activeCount() >= 5 ? null
                        : "effets actifs : " + FxEngine.activeCount())
                .shot("butin-effets")
                .waitTicks(25)
                .shot("butin-colonnes")
                .act("retour : jour, créatif, interface, sac vidé", () -> {
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 6000");
                    onPlayer(p -> {
                        reset(p);
                        p.setGameMode(GameType.CREATIVE);
                        BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                        p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always();
        return s;
    }

    /** Sac vidé, puis rempli par les tables du sanctuaire : trois pièces portées, une légendaire mise en avant. */
    private static void fill(ServerPlayer player) {
        reset(player);
        ArcadiaDungeon.runs().selectClass(player, CLASS);
        var loot = ArcadiaDungeon.loot();
        var tables = loot.tables().get(DUNGEON).orElseThrow();
        GearStore store = GearStore.get(player.server);
        RESULT.clear();
        showcase = 0;
        UUID id = player.getUUID();
        List<GearPiece> rolled = new ArrayList<>();
        LootTable chest = tables.table(LootSource.CHEST).orElseThrow();
        LootTable boss = tables.table(LootSource.BOSS).orElseThrow();
        for (int i = 0; rolled.size() < 13 && i < 400; i++) {
            LootTable table = i % 3 == 0 ? boss : chest;
            rolled.addAll(GearRoller.roll(table, loot.bases()::get, GearRoller.seed(42, LootSource.CHEST, i, id), CLASS,
                    3 + i % 5));
        }
        // Une légendaire au moins, pour la fiche et les couleurs.
        for (int i = 0; rolled.stream().noneMatch(p -> p.rarity() == Rarity.LEGENDARY) && i < 2000; i++) {
            for (GearPiece piece : GearRoller.roll(boss, loot.bases()::get, GearRoller.seed(7, LootSource.BOSS, i, id),
                    CLASS, 6)) {
                if (piece.rarity() == Rarity.LEGENDARY) {
                    rolled.add(piece);
                }
            }
        }
        List<GearPiece> stored = new ArrayList<>();
        int fresh = 3;
        store.change(id, bag -> {
            for (GearPiece piece : rolled.subList(0, rolled.size() - fresh)) {
                bag.add(piece).ifPresent(stored::add);
            }
            // Pièces portées : la meilleure de chaque emplacement hors arme (l'arme légendaire reste à comparer).
            for (GearSlot slot : List.of(GearSlot.WEAPON, GearSlot.ARMOR, GearSlot.CHARM, GearSlot.RING)) {
                stored.stream().filter(p -> p.slot() == slot && p.rarity() != Rarity.LEGENDARY)
                        .max(java.util.Comparator.comparingInt(p -> p.rarity().ordinal() * 100 + p.itemLevel()))
                        .ifPresent(p -> bag.equip(p.id()));
            }
            // Trois emplacements portés : le talisman reste libre.
            bag.unequip(GearSlot.CHARM);
            // Les pièces des premiers tirages ont été vues ; les dernières restent « nouvelles ».
            bag.markSeen();
            return null;
        });
        for (GearPiece piece : rolled.subList(rolled.size() - fresh, rolled.size())) {
            store.change(id, bag -> bag.add(piece));
        }
        GearBag bag = store.bag(id);
        showcase = bag.pieces().stream().filter(p -> p.rarity() == Rarity.LEGENDARY).findFirst()
                .map(GearPiece::id).orElse(bag.pieces().getFirst().id());
        bag.pieces().stream().filter(p -> !bag.isWorn(p.id())).sorted(java.util.Comparator.comparingInt(
                (GearPiece p) -> -p.rarity().ordinal())).limit(6).forEach(RESULT::add);
        ArcadiaDungeon.net().sendGear(player);
    }

    private static void reset(ServerPlayer player) {
        GearStore.get(player.server).change(player.getUUID(), bag -> {
            for (GearSlot slot : GearSlot.values()) {
                bag.unequip(slot);
            }
            for (GearPiece piece : bag.pieces()) {
                bag.discard(piece.id());
            }
            return null;
        });
        ArcadiaDungeon.net().sendGear(player);
    }

    /** Cinq colonnes alignées face à la caméra, départs à peine décalés. */
    private static void loot() {
        var mc = Scenarios.mc();
        long now = mc.level.getGameTime();
        for (int r = 0; r < 5; r++) {
            double x = X + 2.5 + r * 2.4;
            FxEngine.receive(new SkillFx(LootFx.ID, r, x, floorY + 1, Z + 5.5, 0, 31L * r + 7, mc.player.getUUID(),
                    now - r));
        }
    }

    /** Dalle d'encre à filets de cuivre, lanternes aux coins. */
    private static void stage(ServerLevel level) {
        floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, X, Z) - 1;
        for (int x = -1; x <= SIZE; x++) {
            for (int z = -1; z <= SIZE; z++) {
                boolean edge = x < 0 || z < 0 || x >= SIZE || z >= SIZE;
                var block = edge ? Blocks.OXIDIZED_CUT_COPPER : (x + z) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE
                        : Blocks.DEEPSLATE_TILES;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), block.defaultBlockState(), 2);
                for (int y = 1; y < 8; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    private static void onPlayer(Consumer<ServerPlayer> action) {
        var id = Scenarios.mc().player.getUUID();
        Scenarios.server(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
            return null;
        });
    }
}
