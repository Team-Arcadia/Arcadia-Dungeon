package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.integration.arcadiabuild.DungeonEditorMode;
import com.arcadia.dungeon.integration.arcadiabuild.SpawnEditor;
import com.arcadia.dungeon.marker.SpawnPreviews;
import fr.arcadia.build.api.EditorModes;
import fr.arcadia.build.api.WindowRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Apparition des ennemis dans l'éditeur ({@code -Pselftest=spawnwaves}) : deux vagues posées dans la pièce (zone par
 * vagues avec entrées du mod, disque en flux continu), fenêtre Marqueur sur la première (entrées, rythme, échelle),
 * aperçu de la zone et des places au sol, puis essai sur place (mobs sans dégâts) et nettoyage.
 */
final class SpawnWaveScenario {

    private static final ResourceLocation MARKER_WINDOW = ArcadiaDungeon.id("editor_marker_window");
    static final String ZONE = "vague_essai";
    static final String DISC = "vague_cercle";

    private SpawnWaveScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("spawnwaves");
        s.act("mode hérité hors de l'atelier : sortie du mode", () -> {
                    // écran laissé ouvert par un scénario précédent (hub, Créateur) : fermé d'abord
                    Scenarios.mc().setScreen(null);
                    if ((Scenarios.inMode() || Scenarios.sessionOpen()) && !atelier()) {
                        EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuExit();
                        // pièce modifiée laissée par un scénario précédent : la question est tranchée (abandon)
                        DungeonEditorMode.resolve(DungeonEditorMode.Choice.DISCARD);
                    }
                })
                .until("mode quitté ou atelier en place", 400, () -> atelier() || !Scenarios.inMode() && !Scenarios.sessionOpen())
                // fermeture demandée au serveur : sa réponse arrive avant la réouverture
                .waitTicks(60)
                .act("entrer dans le mode Éditeur de donjon s'il ne l'est pas", () -> {
                    if (!Scenarios.inMode()) {
                        EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuEnter();
                    }
                });
        Scenarios.arrived(s, "atelier des vagues");
        s.act("vague en zone : trois vagues, soldats niveau 2 et arbalétrier, échelle par joueur", () -> {
                    BlockPos f = Scenarios.floor().above();
                    CompoundTag tag = marker(ZONE, """
                            { "trigger": "room", "mode": "waves", "waves": 3, "next_at_percent": 50,
                              "wave_delay_seconds": 8, "per_player": 0.5,
                              "entries": [{ "entity": "arcadia_dungeon:sanctum_soldier", "count": 2, "level": 2 },
                                          { "entity": "arcadia_dungeon:sanctum_marksman", "count": 1 }] }""");
                    BlockPos max = f.offset(2, 0, 2);
                    tag.putIntArray("max", new int[] {max.getX(), max.getY(), max.getZ()});
                    onPlayer(p -> ArcadiaDungeon.editor().onToolUse(p, EditorService.OP_MARKER, f.offset(-2, 0, -2), tag));
                })
                .waitTicks(6)
                .act("vague en disque : flux continu de zombies, rayon 2,5", () -> {
                    BlockPos f = Scenarios.floor().above().offset(-4, 0, 4);
                    CompoundTag tag = marker(DISC, """
                            { "trigger": "room", "radius": 2.5, "mode": "continuous", "interval_seconds": 2,
                              "max_alive": 4, "total": 8, "entries": [{ "entity": "minecraft:zombie", "count": 1 }] }""");
                    onPlayer(p -> ArcadiaDungeon.editor().onToolUse(p, EditorService.OP_MARKER, f, tag));
                })
                .until("vagues reçues du serveur", 100,
                        () -> EditorClientState.marker(ZONE) != null && EditorClientState.marker(DISC) != null)
                .act("type wave_trigger, vague en zone reprise dans la fenêtre", () -> {
                    if (!DungeonEditorMode.draftType("wave_trigger") || !SpawnEditor.select(ZONE)) {
                        throw new IllegalStateException("vague absente de l'éditeur");
                    }
                })
                .act("outil Marqueur (la fenêtre s'ouvre au changement)", Scenarios::pickMarker)
                .until("fenêtre Marqueur ouverte", 60, () -> WindowRegistry.isOpen(MARKER_WINDOW))
                .act("vue plongeante sur les deux zones", () -> view(4.5, 30))
                .waitTicks(30)
                .shot("vagues-editeur-fenetre")
                .act("vue de haut : zone, cercle et places au sol", () -> view(6, 65))
                .waitTicks(20)
                .shot("vagues-editeur-apercu")
                .act("essai des vagues depuis l'éditeur (difficulté normale : en paisible, l'essai est refusé)", () -> {
                    Scenarios.server(srv -> {
                        srv.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                        return null;
                    });
                    view(4.5, 30);
                    CompoundTag tag = new CompoundTag();
                    tag.putString("id", ZONE);
                    onPlayer(p -> ArcadiaDungeon.editor().onToolUse(p, EditorService.OP_SPAWN_TEST, p.blockPosition(), tag));
                })
                .until("mobs d'essai apparus", 80, () -> Scenarios.server(srv -> SpawnPreviews.active() > 0
                        && SpawnPreviews.mobs(Scenarios.mc().player.getUUID()) >= 3))
                .waitTicks(30)
                .act("état des mobs d'essai (note)", () -> {
                    var id = Scenarios.mc().player.getUUID();
                    String server = Scenarios.server(srv -> SpawnPreviews.mobList(id).stream()
                            .map(m -> m.getType().toShortString() + "@" + m.blockPosition().toShortString()
                                    + (m.isRemoved() ? " retiré " + m.getRemovalReason() : " vivant"))
                            .toList().toString());
                    long client = java.util.stream.StreamSupport.stream(Scenarios.mc().level.entitiesForRendering()
                            .spliterator(), false).filter(e -> e instanceof net.minecraft.world.entity.Mob).count();
                    SelfTest.note("mobs d'essai serveur " + server + " ; mobs vus du client " + client
                            + " ; zone " + Scenarios.floor().above().toShortString());
                })
                .shot("vagues-editeur-essai")
                .act("fin de l'essai : mobs retirés", () -> onPlayer(p -> SpawnPreviews.stop(p.getUUID())))
                .until("plus aucun mob d'essai", 60, () -> Scenarios.server(srv -> SpawnPreviews.active() == 0))
                .act("retrait de la vague en zone", () -> remove(ZONE))
                .waitTicks(6)
                .act("retrait de la vague en disque", () -> remove(DISC))
                .until("vagues retirées", 100,
                        () -> EditorClientState.marker(ZONE) == null && EditorClientState.marker(DISC) == null)
                .waitTicks(5);
        s.act("nettoyage : essai arrêté, retour en paisible", () -> {
            onPlayer(p -> SpawnPreviews.stop(p.getUUID()));
            Scenarios.server(srv -> {
                srv.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                return null;
            });
        }).always();
        return s;
    }

    private static CompoundTag marker(String id, String params) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putString("type", "wave_trigger");
        tag.putString("params", com.google.gson.JsonParser.parseString(params).toString());
        return tag;
    }

    private static void remove(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        onPlayer(p -> ArcadiaDungeon.editor().onToolUse(p, EditorService.OP_REMOVE, Scenarios.floor(), tag));
    }

    /** Caméra de l'éditeur au-dessus du milieu de la pièce, reculée vers le nord, inclinée de {@code pitch} degrés. */
    private static void view(double height, float pitch) {
        // Regard vers +z : l'écran va de +x (à gauche) à -x ; la caméra passe côté -x pour laisser la zone à gauche de
        // la fenêtre Marqueur, collée au bord droit.
        // Sous le plafond de la pièce (vue de trop haut, on verrait le toit et pas les mobs).
        Vec3 at = Vec3.atCenterOf(Scenarios.floor());
        double back = pitch >= 60 ? 2.5 : 7;
        fr.arcadia.build.client.input.EditorCamera.setView(at.add(-3.5, height, -back), 0, pitch);
    }

    /** Mode actif, session ouverte et joueur dans la dimension de l'éditeur. */
    private static boolean atelier() {
        return Scenarios.inMode() && Scenarios.sessionOpen() && Scenarios.mc().level != null
                && Scenarios.mc().level.dimension() == com.arcadia.dungeon.world.DungeonDimension.KEY;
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
