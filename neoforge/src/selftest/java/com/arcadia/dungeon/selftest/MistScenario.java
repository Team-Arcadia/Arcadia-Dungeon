package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.mist.MistCharge;
import com.arcadia.dungeon.client.mist.MistCinematic;
import com.arcadia.dungeon.client.mist.MistGesture;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.mist.MistHall;
import com.arcadia.dungeon.mist.OrbTint;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/**
 * Sceptre de brume en captures : charge (vue subjective et de face), brume qui monte, vol figé à chaque temps fort
 * (sous les nuages, percée, plan large du palais, plongée vers la porte, hall, boule qui s'allume), boule dans ses
 * quatre teintes, siège du haut, puis retour (brume, redescente). Filtre : {@code -Pselftest=mist}.
 */
final class MistScenario {

    private static final int[][] FLIGHT = {
            {24, 0}, {48, 0}, {74, 0}, {112, 0}, {150, 0}, {190, 0}, {216, 0}, {236, 0}, {250, 0}, {262, 0},
    };
    private static final String[] NAMES = {
            "sous-les-nuages", "percee", "au-dessus", "plan-large", "orbite", "plongee", "porte", "hall",
            "boule-allumee", "boule-proche",
    };
    private static ItemStack savedHand = ItemStack.EMPTY;

    private MistScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("mist");
        s.act("sceptre en main, jour", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    // Plans larges : le palais entier doit être chargé autour de la caméra.
                    Scenarios.mc().options.renderDistance().set(12);
                    Scenarios.cmd("time set 1000");
                    onPlayer(p -> {
                        savedHand = p.getMainHandItem().copy();
                        p.getInventory().selected = 0;
                        p.getInventory().setItem(0, new ItemStack(ModItems.MIST_SCEPTER.get()));
                        p.setXRot(-8);
                    });
                })
                .until("sceptre en main", 100, () -> Scenarios.mc().player.getMainHandItem()
                        .is(ModItems.MIST_SCEPTER.get()))
                .waitTicks(10)
                .act("discussion effacée", () -> Scenarios.mc().gui.getChat().clearMessages(false));
        // Les deux nouvelles allures (lanterne, clé), puis l'ancien sceptre comme avant.
        ScepterScenario.variants(s);
        s.act("ancien sceptre en main", () -> {
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    onPlayer(p -> {
                        p.getInventory().setItem(0, new ItemStack(ModItems.MIST_SCEPTER.get()));
                        p.setXRot(-8);
                    });
                })
                .until("ancien sceptre", 100, () -> com.arcadia.dungeon.item.ScepterStyle.of(
                        Scenarios.mc().player.getMainHandItem()) == com.arcadia.dungeon.item.ScepterStyle.CLASSIC)
                .waitTicks(6)
                .act("discussion effacée", () -> Scenarios.mc().gui.getChat().clearMessages(false));
        // Geste du sceptre : début, milieu et annulation en vue subjective puis de face ; enfin charge pleine (de
        // face, de dos, subjective), relâche (sceptre planté) qui part en voyage. Au retour, le geste dans la salle.
        cancelRun(s, "1p", CameraType.FIRST_PERSON);
        cancelRun(s, "3p", CameraType.THIRD_PERSON_FRONT);
        s.act("clic droit maintenu, vue de face", () -> {
                    Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    Scenarios.mc().options.keyUse.setDown(true);
                })
                .until("charge pleine", 100, () -> MistCharge.amount(0) >= 1)
                .waitTicks(2)
                .shot("geste-3p-verrou")
                .waitTicks(8)
                .shot("geste-3p-plein")
                .act("vue de dos", () -> Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_BACK))
                .waitTicks(3)
                .shot("geste-3p-plein-dos")
                .then(part -> Angles.pitch(part, "geste-3p-rasant", CameraType.THIRD_PERSON_BACK, -24))
                .then(part -> Angles.pitch(part, "geste-3p-dessus", CameraType.THIRD_PERSON_BACK, 75))
                .act("première personne", () -> Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON))
                .waitTicks(3)
                .shot("geste-1p-plein")
                .act("relâché", () -> Scenarios.mc().options.keyUse.setDown(false))
                .until("relâche vue", 20, () -> relAge() >= 2)
                .shot("geste-1p-relache")
                .act("vue de face", () -> Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT))
                .until("sceptre planté", 20, () -> relAge() >= 4)
                .shot("geste-3p-relache")
                .waitTicks(5)
                .shot("geste-3p-colonne")
                .act("première personne", () -> Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON))
                .until("brume annoncée", 60, () -> MistCinematic.mode() == MistCinematic.Mode.COVER)
                .waitTicks(10)
                .shot("brume-monte")
                .waitTicks(22)
                .shot("brume-couvre")
                .until("changement de dimension", 600, () -> Scenarios.mc().level.dimension() == MistHall.KEY)
                .check("pas d'écran de chargement", () -> Scenarios.mc().screen == null ? null
                        : "écran : " + Scenarios.mc().screen.getClass().getSimpleName())
                .shot("teleportation-masquee")
                .until("arrivée dans la salle", 600, () -> MistCinematic.mode() == MistCinematic.Mode.FLIGHT)
                .act("mesure des images remise à zéro", () -> com.arcadia.dungeon.client.mist.MistClient.frameStats(true))
                .waitTicks(150)
                .act("mesure du vol", () -> com.arcadia.dungeon.ArcadiaDungeon.LOGGER.info("[selftest] vol : {}",
                        com.arcadia.dungeon.client.mist.MistClient.frameStats(true)))
                .act("vol figé", () -> MistCinematic.freezeAt(FLIGHT[0][0]))
                .waitTicks(10)
                .expect("dans la salle", () -> Scenarios.mc().level.dimension() == MistHall.KEY,
                        () -> "dimension : " + Scenarios.mc().level.dimension().location());
        for (int i = 0; i < FLIGHT.length; i++) {
            int age = FLIGHT[i][0];
            String name = "vol-" + NAMES[i];
            s.act("vol à " + age, () -> MistCinematic.freezeAt(age)).waitTicks(i == 0 ? 2 : 14).shot(name);
        }
        for (OrbTint tint : OrbTint.values()) {
            s.act("teinte " + tint.id(), () -> {
                        MistCinematic.freezeAt(262);
                        Scenarios.cmd("arcadia_dungeon mist tint " + tint.id());
                    })
                    .until("teinte reçue", 60, () -> MistCinematic.tint() == tint)
                    .waitTicks(6)
                    .shot("boule-" + tint.id());
        }
        s.act("teinte bleue, fin du vol", () -> {
                    Scenarios.cmd("arcadia_dungeon mist tint blue");
                    MistCinematic.freezeAt(-1);
                    MistCinematic.freezeAt(DARK_SKIP);
                    MistCinematic.freezeAt(-1);
                })
                .until("vol fini", 200, () -> !MistCinematic.active())
                .waitTicks(10)
                .act("discussion effacée", () -> Scenarios.mc().gui.getChat().clearMessages(false))
                .shot("siege")
                .act("vue de face", () -> Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT))
                .waitTicks(8)
                .shot("siege-face")
                .act("retour au sceptre, regard levé", () -> {
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().player.setXRot(-35);
                    Scenarios.mc().gui.getChat().clearMessages(false);
                    Scenarios.mc().options.keyUse.setDown(true);
                })
                .until("charge pleine (salle)", 100, () -> MistCharge.amount(0) >= 1)
                .waitTicks(2)
                .shot("geste-salle-verrou")
                .act("relâché (salle)", () -> Scenarios.mc().options.keyUse.setDown(false))
                .until("relâche vue (salle)", 20, () -> relAge() >= 2)
                .shot("geste-salle-relache")
                .until("brume du retour", 60, () -> MistCinematic.mode() == MistCinematic.Mode.LEAVE)
                .waitTicks(16)
                .shot("retour-brume")
                .until("redescente", 300, () -> MistCinematic.mode() == MistCinematic.Mode.REVEAL)
                .waitTicks(14)
                .shot("retour-redescente")
                .until("retour fini", 200, () -> !MistCinematic.active())
                .waitTicks(10)
                .expect("revenu", () -> Scenarios.mc().level.dimension() != MistHall.KEY, () -> "toujours dans la salle")
                .shot("retour-fin")
                .act("sceptre rendu, première personne", () -> {
                    MistCinematic.freezeAt(-1);
                    Scenarios.mc().options.keyUse.setDown(false);
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().options.renderDistance().set(6);
                    onPlayer(p -> p.getInventory().setItem(0, savedHand));
                    Scenarios.cmd("time set 6000");
                }).always();
        return s;
    }

    /** Charge relâchée trop tôt : début, milieu, puis retour à la pose ({@code tag} : 1p ou 3p). */
    private static void cancelRun(Scenario s, String tag, CameraType camera) {
        s.act("clic droit maintenu " + tag, () -> {
                    Scenarios.mc().options.setCameraType(camera);
                    Scenarios.mc().options.keyUse.setDown(true);
                })
                .until("début de charge " + tag, 100, () -> MistCharge.amount(0) >= 0.22f)
                .shot("geste-" + tag + "-debut")
                .until("mi-charge " + tag, 100, () -> MistCharge.amount(0) >= 0.6f)
                .shot("geste-" + tag + "-mi")
                .act("relâché trop tôt " + tag, () -> Scenarios.mc().options.keyUse.setDown(false))
                .waitTicks(3)
                .shot("geste-" + tag + "-annulation")
                .waitTicks(20)
                .expect("geste fini " + tag, () -> MistGesture.localSlot() < 0, () -> "geste encore en cours");
    }

    /** Âge de la relâche du joueur local (ticks), -1 sans relâche. */
    private static float relAge() {
        int slot = MistGesture.localSlot();
        return slot >= 0 && MistGesture.phase(slot) == MistGesture.RELEASE ? MistGesture.age(slot, 0) : -1;
    }

    /** Âge où reprendre le vol pour en voir la fin (fondu au siège). */
    private static final int DARK_SKIP = MistCinematic.DARK_IN - 6;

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
