package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.dialogue.DialogueClient;
import com.arcadia.dungeon.client.dialogue.DialogueOverlay;
import com.arcadia.dungeon.client.dialogue.DialogueScreen;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.core.dialogue.DialogueVoice;
import com.arcadia.dungeon.core.dialogue.Expression;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.sanctuary.SanctuaryLayout;
import com.arcadia.dungeon.dialogue.DialogueStore;
import com.arcadia.dungeon.net.DialogueState;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sanctuary.SanctuaryStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.function.Consumer;

/**
 * Dialogues en captures : pour chacun des trois personnages du lieu central, la boîte pendant l'écriture, la réplique
 * écrite, puis les choix ; le choix « portes » qui ouvre l'onglet Donjons par le serveur ; la scène d'intro du
 * Gardien des rouages (portrait du boss, colère). Mémoire des dialogues du joueur oubliée avant, pour voir les
 * premières visites. Filtre : {@code -Pselftest=dialogue}.
 */
final class DialogueScenario {

    private static final int FEET_X = -80;
    private static final int FEET_Z = -40;

    private static BlockPos origin;
    private static SanctuaryLayout layout;

    private DialogueScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("dialogue");
        s.act("lieu central posé, de jour, mémoire des dialogues oubliée", () -> {
                    Scenarios.cmd("time set 6000");
                    Scenarios.cmd("weather clear");
                    onPlayer(DialogueScenario::prepare);
                })
                .check("lieu posé", () -> origin != null ? null : "pose refusée")
                .waitTicks(40);
        talk(s, NpcRole.DUNGEON_MASTER, "dialogue-maitre-donjons");
        s.act("choix « ouvrir les portes »", () -> screen(d -> {
                    d.select(0);
                    d.click();
                }))
                .until("onglet Donjons ouvert par le choix", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.DUNGEONS)
                .waitTicks(10)
                .act("fermer", () -> Scenarios.mc().setScreen(null))
                .waitTicks(12);
        talk(s, NpcRole.CLASS_MASTER, "dialogue-maitre-classes");
        s.act("quitter (Échap)", () -> screen(DialogueScreen::onClose)).waitTicks(12);
        talk(s, NpcRole.MERCHANT, "dialogue-marchand");
        s.act("quitter (Échap)", () -> screen(DialogueScreen::onClose))
                .waitTicks(12)
                .act("scène d'intro du Gardien des rouages", () -> {
                    Scenarios.mc().setScreen(null);
                    DialogueClient.receive(new DialogueState(1, DialogueState.SCENE, "regent",
                            "entity.arcadia_dungeon.sanctum_regent", new DialogueVoice("boss", 0.85f), List.of(
                            new DialogueState.Line(Expression.SERIOUS.ordinal(),
                                    "arcadia_dungeon.dialogue.boss_sanctum.first.0", ""),
                            new DialogueState.Line(Expression.NEUTRAL.ordinal(),
                                    "arcadia_dungeon.dialogue.boss_sanctum.first.1", ""),
                            new DialogueState.Line(Expression.ANGRY.ordinal(),
                                    "arcadia_dungeon.dialogue.boss_sanctum.first.2", "")),
                            List.of(), false, false));
                })
                .waitTicks(14)
                .check("scène jouée", () -> DialogueOverlay.active() ? null : "scène absente")
                .check("voix du boss", () -> DialogueOverlay.voiceSound().equals("arcadia_dungeon:voice.boss") ? null
                        : "voix " + DialogueOverlay.voiceSound())
                .shot("dialogue-boss-ecriture")
                .act("dernière réplique (colère)", () -> {
                    DialogueOverlay.finishTyping();
                    DialogueOverlay.click();
                    DialogueOverlay.finishTyping();
                    DialogueOverlay.click();
                    DialogueOverlay.finishTyping();
                })
                .waitTicks(6)
                .check("dernière réplique", () -> DialogueOverlay.line() == 2 ? null : "réplique " + DialogueOverlay.line())
                .shot("dialogue-boss-colere")
                .act("fin de scène, retour", () -> {
                    DialogueOverlay.stop();
                    Scenarios.mc().setScreen(null);
                    onPlayer(DialogueScenario::restore);
                }).always();
        s.act("onglet Options (voix des personnages)", () -> Scenarios.mc().setScreen(new HubScreen(HubScreen.OPTIONS)))
                .until("onglet Options ouvert", 60, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.OPTIONS)
                .check("voix activées par défaut", () -> FxConfig.npcVoices() ? null : "voix coupées")
                .waitTicks(10)
                .shot("options-voix")
                .act("fermer", () -> Scenarios.mc().setScreen(null)).always();
        return s;
    }

    /** Voix attendue d'un personnage (champ {@code voice} de son JSON). */
    private static String voice(NpcRole role) {
        return switch (role) {
            case DUNGEON_MASTER -> "sage";
            case CLASS_MASTER -> "mentor";
            default -> "merchant";
        };
    }

    /** Parle au personnage : capture pendant l'écriture, réplique écrite, puis les choix du menu. */
    private static void talk(Scenario s, NpcRole role, String shot) {
        s.act("face à " + role.id(), () -> face(role))
                .waitTicks(20)
                .act("parler à " + role.id(), () -> onPlayer(player -> npc(player, role)
                        .ifPresent(npc -> ArcadiaDungeon.sanctuary().interact(player, npc, false))))
                .until("dialogue ouvert", 100, () -> Scenarios.mc().screen instanceof DialogueScreen d
                        && d.speaker().equals(role.id()))
                .check("voix " + voice(role), () -> Scenarios.mc().screen instanceof DialogueScreen d
                        && d.voiceSound().equals("arcadia_dungeon:voice." + voice(role)) ? null : "voix absente")
                .waitTicks(14)
                .shot(shot + "-ecriture")
                .act("réplique écrite", () -> screen(DialogueScreen::finishTyping))
                .waitTicks(4)
                .shot(shot)
                .act("jusqu'au menu", () -> screen(d -> {
                    d.skipToChoices();
                    d.click();
                }))
                .until("menu reçu", 100, () -> Scenarios.mc().screen instanceof DialogueScreen d && d.choiceCount() > 0)
                .act("choix visibles, le deuxième survolé", () -> screen(d -> {
                    d.skipToChoices();
                    d.select(1);
                }))
                .waitTicks(12)
                .check("2 à 4 choix", () -> Scenarios.mc().screen instanceof DialogueScreen d
                        && d.choiceCount() >= 2 && d.choiceCount() <= 4 ? null : "choix hors bornes")
                .shot(shot + "-choix");
    }

    private static void prepare(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        layout = ArcadiaDungeon.sanctuary().layout().orElseThrow();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FEET_X, FEET_Z);
        BlockPos at = ArcadiaDungeon.sanctuary().originFor(new BlockPos(FEET_X, y, FEET_Z)).orElseThrow();
        origin = ArcadiaDungeon.sanctuary().place(level, at).ok() ? at : null;
        DialogueStore.get(player.server).reset(player.getUUID());
        player.setGameMode(GameType.SPECTATOR);
        SanctuaryLayout.Point a = layout.arrival();
        player.teleportTo(level, origin.getX() + a.x(), origin.getY() + a.y() + 0.1, origin.getZ() + a.z(), 180, 0);
    }

    private static void restore(ServerPlayer player) {
        SanctuaryStore.Site site = SanctuaryStore.get(player.server).site();
        if (site != null) {
            player.serverLevel().getEntitiesOfClass(SanctuaryNpc.class, AABB.of(site.bounds()).inflate(2))
                    .forEach(SanctuaryNpc::discard);
            SanctuaryStore.get(player.server).set(null);
        }
        DialogueStore.get(player.server).reset(player.getUUID());
        player.setGameMode(GameType.CREATIVE);
        BlockPos spawn = player.serverLevel().getSharedSpawnPos();
        player.teleportTo(player.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
    }

    private static java.util.Optional<SanctuaryNpc> npc(ServerPlayer player, NpcRole role) {
        return player.serverLevel().getEntitiesOfClass(SanctuaryNpc.class,
                        AABB.of(SanctuaryStore.get(player.server).site().bounds()))
                .stream().filter(npc -> npc.role() == role).findFirst();
    }

    /** Caméra à trois blocs devant le personnage, un peu de côté, tournée vers lui. */
    private static void face(NpcRole role) {
        SanctuaryLayout.Point p = layout.npcs().stream().filter(n -> n.role() == role).findFirst().orElseThrow().at();
        double fx = -Mth.sin(p.yaw() * Mth.DEG_TO_RAD);
        double fz = Mth.cos(p.yaw() * Mth.DEG_TO_RAD);
        double x = origin.getX() + p.x();
        double y = origin.getY() + p.y();
        double z = origin.getZ() + p.z();
        look(x + fx * 3.6 - fz * 1.2, y + 0.2, z + fz * 3.6 + fx * 1.2, x, y + 1.6, z);
    }

    private static void look(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dy = ty - (y + 1.62);
        double dz = tz - z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        onPlayer(p -> p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch));
    }

    private static void screen(Consumer<DialogueScreen> action) {
        if (Scenarios.mc().screen instanceof DialogueScreen screen) {
            action.accept(screen);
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
