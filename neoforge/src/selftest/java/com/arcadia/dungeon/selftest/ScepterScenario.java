package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.mist.MistCharge;
import com.arcadia.dungeon.client.mist.MistCinematic;
import com.arcadia.dungeon.client.mist.MistGesture;
import com.arcadia.dungeon.item.ScepterStyle;
import com.arcadia.dungeon.mist.MistHall;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Consumer;

/**
 * Les deux allures du sceptre de brume à comparer, en 1re et 3e personne à chaque temps : repos, mi-charge, plein,
 * relâche (lanterne : coupole refermée et brume qui jaillit ; clé : quart de tour, porte qui s'ouvre, passage par la
 * porte), arrivée, puis retour (clé : porte de sortie). Joué par {@code -Pselftest=mist} (avant l'ancien sceptre) et
 * seul par {@code -Pselftest=sceptre}.
 */
final class ScepterScenario {

    /** Âge où reprendre le vol pour en voir la fin (fondu au siège). */
    private static final int DARK_SKIP = MistCinematic.DARK_IN - 6;

    private ScepterScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("sceptre");
        s.act("jour, discussion effacée", () -> {
            Scenarios.mc().setScreen(null);
            Scenarios.cmd("time set 1000");
            Scenarios.mc().gui.getChat().clearMessages(false);
        });
        // Grande porte de la clé seule : fermée, entrouverte, ouverte ; face, trois quarts, profil.
        DoorShots.add(s);
        variants(s);
        s.act("vue subjective", () -> {
            Scenarios.mc().options.keyUse.setDown(false);
            Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
        }).always();
        return s;
    }

    /** Ajoute les deux allures au scénario (lanterne puis clé). */
    static void variants(Scenario s) {
        run(s, ScepterStyle.LANTERN);
        run(s, ScepterStyle.KEY);
    }

    private static void run(Scenario s, ScepterStyle style) {
        String id = style.id();
        boolean key = style == ScepterStyle.KEY;
        s.act(id + " en main", () -> {
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    onPlayer(p -> {
                        p.getInventory().selected = 0;
                        p.getInventory().setItem(0, ScepterStyle.stack(style));
                        p.setXRot(key ? 4 : -8);
                    });
                })
                .until(id + " reçu", 100, () -> ScepterStyle.of(Scenarios.mc().player.getMainHandItem()) == style
                        && Scenarios.mc().player.getMainHandItem().is(com.arcadia.dungeon.item.ModItems.MIST_SCEPTER.get()))
                .waitTicks(12)
                .act("discussion effacée", () -> Scenarios.mc().gui.getChat().clearMessages(false))
                .shot(id + "-repos-1p")
                .act("vue de face", () -> Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT))
                .waitTicks(4)
                .shot(id + "-repos-3p")
                .act("vue de dos", () -> Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_BACK))
                .waitTicks(4)
                .shot(id + "-repos-3p-dos")
                .act("charge, vue de face", () -> {
                    Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    Scenarios.mc().options.keyUse.setDown(true);
                })
                .until("mi-charge " + id, 100, () -> MistCharge.amount(0) >= 0.5f)
                .shot(id + "-mi-3p")
                .act("première personne", () -> Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON))
                .waitTicks(1)
                .shot(id + "-mi-1p")
                .until("plein " + id, 100, () -> MistCharge.amount(0) >= 1)
                .waitTicks(2)
                .shot(id + "-plein-1p")
                .act("vue de face", () -> Scenarios.mc().options.setCameraType(
                        key ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT))
                .waitTicks(3)
                .shot(id + "-plein-3p")
                // Volume des effets (docs/FX-VOLUME.md) : dessus (dans le plan du voile et des flammes croisées),
                // dessous, 1re personne regard levé et baissé.
                .then(part -> Angles.pitch(part, id + "-plein-3p-dessus", CameraType.THIRD_PERSON_BACK, 75))
                .then(part -> Angles.pitch(part, id + "-plein-3p-dessous", CameraType.THIRD_PERSON_FRONT, -45))
                .then(part -> Angles.pitch(part, id + "-plein-3p-cote", CameraType.THIRD_PERSON_BACK, 30))
                .then(part -> Angles.pitch(part, id + "-plein-1p-haut", CameraType.FIRST_PERSON, -70))
                .then(part -> Angles.pitch(part, id + "-plein-1p-bas", CameraType.FIRST_PERSON, 60));
        if (key) {
            s.act("première personne", () -> Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON))
                    .waitTicks(2)
                    .act("relâché", () -> Scenarios.mc().options.keyUse.setDown(false))
                    .until("clé qui tourne", 20, () -> relAge() >= 5)
                    .shot(id + "-relache-1p")
                    .act("vue de dos", () -> Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_BACK))
                    .until("porte ouverte", 20, () -> relAge() >= 11)
                    .shot(id + "-porte-3p")
                    .until("passage", 40, () -> MistCinematic.mode() == MistCinematic.Mode.COVER
                            && MistCinematic.age(0) >= 22)
                    .shot(id + "-passage")
                    .until("dans la brume", 40, () -> MistCinematic.age(0) >= 30)
                    .shot(id + "-passage-brume");
        } else {
            s.act("relâché, vue de face", () -> {
                        Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                        Scenarios.mc().options.keyUse.setDown(false);
                    })
                    .until("coupole refermée", 20, () -> relAge() >= 4)
                    .shot(id + "-relache-3p")
                    .act("première personne", () -> Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON))
                    .until("brume qui jaillit", 20, () -> relAge() >= 7)
                    .shot(id + "-relache-1p");
        }
        s.until("salle " + id, 600, () -> Scenarios.mc().level.dimension() == MistHall.KEY)
                .until("vol " + id, 600, () -> MistCinematic.mode() == MistCinematic.Mode.FLIGHT)
                .act("fin du vol", () -> {
                    MistCinematic.freezeAt(DARK_SKIP);
                    MistCinematic.freezeAt(-1);
                })
                .until("vol fini " + id, 200, () -> !MistCinematic.active())
                .waitTicks(6)
                .act("retour", () -> {
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.cmd("arcadia_dungeon mist leave");
                })
                .until("redescente " + id, 400, () -> MistCinematic.mode() == MistCinematic.Mode.REVEAL);
        if (key) {
            s.until("porte de sortie", 60, () -> MistCinematic.age(0) >= 10).shot(id + "-sortie-porte")
                    .until("porte passée", 60, () -> MistCinematic.age(0) >= 20).shot(id + "-sortie-passee");
        }
        s.until("retour fini " + id, 200, () -> !MistCinematic.active())
                .waitTicks(8)
                .expect("revenu " + id, () -> Scenarios.mc().level.dimension() != MistHall.KEY,
                        () -> "toujours dans la salle");
    }

    /** Âge de la relâche du joueur local (ticks), -1 sans relâche. */
    private static float relAge() {
        int slot = MistGesture.localSlot();
        return slot >= 0 && MistGesture.phase(slot) == MistGesture.RELEASE ? MistGesture.age(slot, 0) : -1;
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
