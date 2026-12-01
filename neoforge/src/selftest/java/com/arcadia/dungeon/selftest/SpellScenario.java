package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.fxlab.LabClient;
import com.arcadia.dungeon.fxlab.LabSpell;
import com.arcadia.dungeon.fxlab.SpellLab;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Banc d'essai de sorts en captures : dalle de nuit, mannequins d'entraînement, chaque sort lancé par la vraie
 * commande {@code /arcadia_dungeon spelltest <sort>} en visant le mannequin depuis une caméra en vol (proche, ou
 * lointaine et haute pour les grands sorts), interface masquée ; quatre captures par sort : charge, pic, suite et
 * trace au sol. La faille à pistons et la couronne de poinçons, posées autour du lanceur, sont lancées par
 * {@link SpellLab#cast} depuis un point au sol visible. Filtre : {@code -Pselftest=spells}.
 */
final class SpellScenario {

    private static final int X = 272;
    private static final int Z = 64;
    private static final int SIZE = 18;
    private static final double PX = X + SIZE / 2.0 + 0.5;
    private static final double PZ = Z + 3.5;
    private static final double DZ = Z + 10.5;
    /** Caméra : en vol, en biais et au-dessus du mannequin central. */
    private static final double CX = PX - 4;
    private static final double CZ = DZ - 5.5;
    private static final double CY = 2.8;

    /** Attente après la trace (fin de l'effet, voile retombé). */
    private static final int AFTER = 64;

    private static int floorY;

    private SpellScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("spells");
        s.act("dalle de nuit, mannequins, vue de dos", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        server.setDifficulty(Difficulty.EASY, true);
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> {
                        p.setGameMode(GameType.CREATIVE);
                        aim(p);
                    });
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().options.hideGui = true;
                })
                .until("joueur arrivé", 200, () -> Scenarios.mc().player.distanceToSqr(CX, floorY + 1 + CY, CZ) < 0.5)
                .waitTicks(20);
        // Trois captures par sort : charge, pic (relâche ou coup), trace laissée après l'effet.
        spell(s, LabSpell.CHAIN_PORTAL, false, "chaines", 26, 40);
        spell(s, LabSpell.SPRING_JAW, false, "machoire", 18, 30);
        ground(s, LabSpell.PISTON_RIFT, new Vec3(PX, 0, PZ + 1), "pistons", 32, 38);
        ground(s, LabSpell.PUNCH_RING, new Vec3(PX, 0, DZ - 1.5), "poincons", 22, 34);
        spell(s, LabSpell.GEAR_GRINDER, false, "engrenages", 40, 60);
        spell(s, LabSpell.BOLT_RAIN, false, "boulons", 40, 48);
        spell(s, LabSpell.SHOCK_ANVIL, false, "enclume", 24, 38);
        spell(s, LabSpell.TESLA_CHAIN, false, "arc-en-chaine", 22, 34);
        spell(s, LabSpell.STEAM_GEYSER, false, "geyser", 22, 34);
        spell(s, LabSpell.GRAPPLE, false, "grappin", 14, 22);
        spell(s, LabSpell.CHAIN_GATE, true, "porte-chaines", 36, 50);
        spell(s, LabSpell.ENGINE_HEART, true, "coeur-machine", 50, 66);
        spell(s, LabSpell.GEAR_ARCH, true, "arche-engrenages", 34, 80);
        spell(s, LabSpell.CRYSTAL_SPIRE, true, "fleche-cristal", 36, 62);
        spell(s, LabSpell.SKY_HAMMER, true, "marteau-pilon", 46, 52);
        s.act("retour : mannequins retirés, paisible, jour, première personne", () -> {
            Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
            Scenarios.mc().options.hideGui = false;
            Scenarios.cmd("time set 6000");
            Scenarios.server(server -> {
                SpellLab.clearDummies(server.overworld());
                server.setDifficulty(Difficulty.PEACEFUL, true);
                return null;
            });
            onPlayer(p -> {
                BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
            });
        }).always();
        return s;
    }

    /**
     * Mannequins remis en place, sort lancé par la commande (caméra lointaine si {@code wide}), captures pendant la
     * charge, à {@code peak} et à {@code late} ticks du lancement, puis après la fin de l'effet (trace au sol).
     */
    private static void spell(Scenario s, LabSpell spell, boolean wide, String shot, int peak, int late) {
        dummies(s, spell, wide);
        if (wide) {
            // Caméra levée vers le ciel : le sort est posé sur le mannequin central par le serveur, orienté comme
            // la caméra (la commande viserait le sol au loin).
            s.act("lancer sur le mannequin " + spell.id(), () -> onPlayer(p -> {
                Vec3 at = new Vec3(PX, floorY + 1, DZ);
                SpellLab.cast(p.serverLevel(), p, spell, p.position(), p.getYRot(), at, null);
            }));
        } else {
            s.act("commande " + spell.id(), () -> Scenarios.cmd("arcadia_dungeon spelltest " + spell.id()));
        }
        capture(s, spell, shot, peak, late);
    }

    /** Sort posé autour d'un lanceur au sol ({@code origin}, hauteur ignorée), lancé côté serveur. */
    private static void ground(Scenario s, LabSpell spell, Vec3 origin, String shot, int peak, int late) {
        dummies(s, spell, false);
        s.act("lancer au sol " + spell.id(), () -> onPlayer(p -> {
            Vec3 o = new Vec3(origin.x, floorY + 1, origin.z);
            SpellLab.cast(p.serverLevel(), p, spell, o, 0, o, null);
        }));
        capture(s, spell, shot, peak, late);
    }

    private static void dummies(Scenario s, LabSpell spell, boolean wide) {
        s.act("mannequins pour " + spell.id(), () -> {
                    Scenarios.server(server -> {
                        ServerLevel level = server.overworld();
                        SpellLab.clearDummies(level);
                        SpellLab.spawnDummy(level, new Vec3(PX, floorY + 1, DZ), 180);
                        SpellLab.spawnDummy(level, new Vec3(PX - 3.5, floorY + 1, DZ + 2.5), 200);
                        SpellLab.spawnDummy(level, new Vec3(PX + 3.5, floorY + 1, DZ + 2.5), 160);
                        SpellLab.spawnDummy(level, new Vec3(PX, floorY + 1, DZ + 5.5), 180);
                        return null;
                    });
                    onPlayer(p -> aim(p, wide));
                })
                .waitTicks(8);
    }

    private static void capture(Scenario s, LabSpell spell, String shot, int peak, int late) {
        int charge = Math.max(2, spell.charge * 3 / 4);
        int end = spell.fxTicks + 12;
        s.until("effet reçu " + spell.id(), 40, () -> LabClient.activeCount() > 0)
                .waitTicks(charge - 1)
                .act("messages effacés", SpellScenario::quiet)
                .check("effet visible " + spell.id(), () -> LabClient.activeCount() > 0 ? null
                        : "aucun effet du banc actif")
                .shot("sort-" + shot + "-1-charge")
                .waitTicks(Math.max(1, peak - charge - 1))
                .shot("sort-" + shot + "-2-pic")
                .then(part -> Angles.around(part, "sort-" + shot, () -> new Vec3(PX, floorY + 1.4, DZ), 0.4, 8))
                .waitTicks(Math.max(1, late - peak - 1 - Angles.TICKS))
                .shot("sort-" + shot + "-3-suite")
                .waitTicks(Math.max(1, end - late - 1))
                .act("messages effacés", SpellScenario::quiet)
                .shot("sort-" + shot + "-4-trace")
                .waitTicks(AFTER);
    }

    private static void quiet() {
        Scenarios.mc().gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
        Scenarios.mc().gui.getChat().clearMessages(false);
    }

    /** Joueur en vol à la place de la caméra, regard sur le buste du mannequin central. */
    private static void aim(ServerPlayer p) {
        aim(p, false);
    }

    /** Caméra proche, ou lointaine et plus haute ({@code wide}) pour les grands sorts qui montent dans le ciel. */
    private static void aim(ServerPlayer p, boolean wide) {
        double cx = wide ? PX - 5 : CX;
        double cz = wide ? DZ - 10.5 : CZ;
        double cy = wide ? 3.5 : CY;
        double dx = PX - cx;
        double dz = DZ - cz;
        double dy = (floorY + (wide ? 4.5 : 2.0)) - (floorY + 1 + cy + p.getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.teleportTo(p.serverLevel(), cx, floorY + 1 + cy, cz, yaw, pitch);
    }

    private static void stage(ServerLevel level) {
        for (int cx = (X - 1) >> 4; cx <= (X + SIZE) >> 4; cx++) {
            for (int cz = (Z - 6) >> 4; cz <= (Z + SIZE) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, X, Z) - 1;
        for (int x = -1; x <= SIZE; x++) {
            for (int z = -6; z <= SIZE; z++) {
                boolean edge = x < 0 || z < 0 || x >= SIZE || z >= SIZE;
                var block = edge ? Blocks.OXIDIZED_CUT_COPPER : (x + z) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE
                        : Blocks.DEEPSLATE_TILES;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), block.defaultBlockState(), 2);
                for (int y = 1; y < 12; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (!edge && x % 5 == 2 && z % 5 == 2) {
                    level.setBlock(new BlockPos(X + x, floorY + 3, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13), 2);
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
