package com.arcadia.dungeon.client;

import com.arcadia.dungeon.net.ActZones;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Musique par acte : l'acte courant est celui de la pièce où se tient le joueur (zones reçues une fois,
 * {@link ActZones}), relu une fois par seconde. Le morceau est l'événement sonore {@code <kit>.music.<acte>} de
 * l'espace du kit ({@code <kit>.music.boss} pendant le boss, une fois son introduction finie : le morceau de l'acte
 * continue jusque-là) ; absent du registre, la musique habituelle joue.
 */
public final class ActMusic {

    private static final int PERIOD = 20;
    private static final Map<String, Holder<SoundEvent>> SOUNDS = new HashMap<>();

    private static String kit = "";
    private static List<ActZones.Zone> zones = List.of();
    private static String act = "";
    private static int timer;

    private ActMusic() {}

    static void register() {
        ActZones.handler = ActMusic::receive;
    }

    static void receive(ActZones message) {
        kit = message.kit();
        zones = List.copyOf(message.zones());
        SOUNDS.clear();
        act = "";
        timer = 0;
    }

    static void clear() {
        receive(ActZones.none());
    }

    /** Acte courant, vide hors des zones reçues (auto-test). */
    public static String act() {
        return act;
    }

    /** Zones reçues (auto-test). */
    public static int zones() {
        return zones.size();
    }

    /** Morceau du moment (acte courant, ou boss), {@code null} sans zone ou sans événement sonore déclaré. */
    static Holder<SoundEvent> track(LocalPlayer player, boolean boss) {
        if (zones.isEmpty()) {
            return null;
        }
        if (--timer <= 0) {
            timer = PERIOD;
            for (int i = 0; i < zones.size(); i++) {
                ActZones.Zone zone = zones.get(i);
                if (zone.holds(player.getX(), player.getY(), player.getZ())) {
                    act = zone.act();
                    break;
                }
            }
        }
        if (boss) {
            Holder<SoundEvent> track = sound("boss");
            if (track != null) {
                return track;
            }
        }
        return act.isEmpty() ? null : sound(act);
    }

    private static Holder<SoundEvent> sound(String name) {
        if (SOUNDS.containsKey(name)) {
            return SOUNDS.get(name);
        }
        ResourceLocation base = ResourceLocation.tryParse(kit);
        ResourceLocation id = base == null ? null
                : ResourceLocation.tryBuild(base.getNamespace(), base.getPath() + ".music." + name);
        Holder<SoundEvent> holder = id == null ? null : BuiltInRegistries.SOUND_EVENT.getHolder(id).orElse(null);
        SOUNDS.put(name, holder);
        return holder;
    }
}
