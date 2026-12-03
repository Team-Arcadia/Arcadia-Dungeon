package com.arcadia.dungeon.core.anim;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Clip d'animation éditable : une durée en ticks, un comportement de fin, des couches ordonnées de courbes par os et
 * par canal, des repères et des événements. Les valeurs sont des écarts par rapport à la pose de repos, dans le
 * repère des os du jeu : rotations en degrés (rx, ry, rz), décalages en pixels (tx, ty, tz), échelles (neutre 1).
 * Un canal sans clé n'existe pas : il laisse passer ce que l'animation codée a posé dessous.
 *
 * <p>C'est la forme d'édition et de fichier ; le rendu ne lit que sa forme compilée ({@link CompiledClip}).
 */
public final class AnimClip {

    public static final String[] CHANNELS = {"rx", "ry", "rz", "tx", "ty", "tz", "sx", "sy", "sz"};
    public static final int CHANNEL_COUNT = 9;

    public static final int ONCE = 0;
    public static final int LOOP = 1;
    public static final int HOLD = 2;
    public static final String[] ENDS = {"once", "loop", "hold"};

    /** Événement de la ligne de temps : {@code sound}, {@code fx} ou {@code marker} ; purement visuel et sonore. */
    public record Event(int at, String type, String id, String bone) {}

    /** Une couche : remplace ou ajoute, avec un poids ; {@code mask} vide = tous les os. */
    public static final class Layer {
        public String name = "base";
        public boolean additive;
        public double weight = 1;
        public boolean mute;
        public boolean solo;
        public final Set<String> mask = new LinkedHashSet<>();
        /** Os → courbes par canal (rang de {@link #CHANNELS}, {@code null} : canal sans clé). */
        public final Map<String, AnimCurve[]> bones = new LinkedHashMap<>();

        public AnimCurve curve(String bone, int channel, boolean create) {
            AnimCurve[] curves = bones.get(bone);
            if (curves == null) {
                if (!create) {
                    return null;
                }
                curves = new AnimCurve[CHANNEL_COUNT];
                bones.put(bone, curves);
            }
            if (curves[channel] == null && create) {
                curves[channel] = new AnimCurve();
            }
            return curves[channel];
        }

        /** Retire les canaux et les os vidés de leurs clés. */
        public void prune() {
            bones.values().removeIf(curves -> {
                boolean any = false;
                for (int i = 0; i < CHANNEL_COUNT; i++) {
                    if (curves[i] != null && curves[i].isEmpty()) {
                        curves[i] = null;
                    }
                    any |= curves[i] != null;
                }
                return !any;
            });
        }

        Layer copy() {
            Layer l = new Layer();
            l.name = name;
            l.additive = additive;
            l.weight = weight;
            l.mute = mute;
            l.solo = solo;
            l.mask.addAll(mask);
            bones.forEach((bone, curves) -> {
                AnimCurve[] c = new AnimCurve[CHANNEL_COUNT];
                for (int i = 0; i < CHANNEL_COUNT; i++) {
                    c[i] = curves[i] == null ? null : curves[i].copy();
                }
                l.bones.put(bone, c);
            });
            return l;
        }
    }

    public String model = "";
    public int length = 20;
    public int end = ONCE;
    public int loopFrom;
    /** Vrai : l'animation codée de l'état n'est plus appelée, le clip part du repos ; faux : il passe par-dessus. */
    public boolean replace;
    /** Fondu d'entrée et de sortie, en ticks, entre ce qu'il y a dessous et le clip. */
    public int fadeIn;
    public int fadeOut;
    public final Map<String, Integer> markers = new LinkedHashMap<>();
    /** Os réglés en « plus court chemin » : leurs rotations sont interpolées en quaternions entre deux clés. */
    public final Set<String> shortest = new LinkedHashSet<>();
    public final List<Layer> layers = new ArrayList<>();
    public final List<Event> events = new ArrayList<>();
    /** Champs inconnus du fichier (version plus récente), gardés tels quels à la réécriture. */
    public JsonObject extra = new JsonObject();

    public AnimClip() {
        layers.add(new Layer());
    }

    public Layer base() {
        return layers.get(0);
    }

    public AnimClip copy() {
        AnimClip c = new AnimClip();
        c.model = model;
        c.length = length;
        c.end = end;
        c.loopFrom = loopFrom;
        c.replace = replace;
        c.fadeIn = fadeIn;
        c.fadeOut = fadeOut;
        c.markers.putAll(markers);
        c.shortest.addAll(shortest);
        c.layers.clear();
        for (Layer l : layers) {
            c.layers.add(l.copy());
        }
        c.events.addAll(events);
        c.extra = extra.deepCopy();
        return c;
    }

    public static boolean scale(int channel) {
        return channel >= 6;
    }

    /** Une couche compte-t-elle ? (muette : non ; si une couche est en solo, elle seule). */
    public boolean active(Layer layer) {
        if (layer.mute) {
            return false;
        }
        for (Layer l : layers) {
            if (l.solo) {
                return layer.solo;
            }
        }
        return true;
    }

    /**
     * Valeur d'un canal au temps donné, à partir de {@code under} (ce que l'animation codée a posé, ou le neutre) :
     * chaque couche active qui a une courbe tire vers sa valeur selon son poids (remplace) ou s'ajoute (les échelles
     * se multiplient). Si aucune couche ne touche le canal, {@code under} est rendu tel quel.
     */
    public double eval(String bone, int channel, double time, double under) {
        double cur = under;
        for (Layer l : layers) {
            AnimCurve[] curves = l.bones.get(bone);
            if (curves == null || curves[channel] == null || curves[channel].isEmpty() || !active(l)
                    || !l.mask.isEmpty() && !l.mask.contains(bone)) {
                continue;
            }
            double v = curves[channel].eval(time);
            double w = Math.max(0, Math.min(1, l.weight));
            if (!l.additive) {
                cur += (v - cur) * w;
            } else if (scale(channel)) {
                cur *= 1 + (v - 1) * w;
            } else {
                cur += v * w;
            }
        }
        return cur;
    }

    /** Le canal a-t-il une clé dans une couche active ? */
    public boolean keyed(String bone, int channel) {
        for (Layer l : layers) {
            AnimCurve[] curves = l.bones.get(bone);
            if (curves != null && curves[channel] != null && !curves[channel].isEmpty() && active(l)
                    && (l.mask.isEmpty() || l.mask.contains(bone))) {
                return true;
            }
        }
        return false;
    }

    /** Os touchés par au moins une couche, dans l'ordre de première apparition. */
    public Set<String> bones() {
        Set<String> out = new LinkedHashSet<>();
        for (Layer l : layers) {
            out.addAll(l.bones.keySet());
        }
        return out;
    }

    public int keyCount() {
        int n = 0;
        for (Layer l : layers) {
            for (AnimCurve[] curves : l.bones.values()) {
                for (AnimCurve c : curves) {
                    n += c == null ? 0 : c.keys().size();
                }
            }
        }
        return n;
    }

    /**
     * Temps du clip pour un âge en ticks depuis son départ : une fois et tenue bornent à la durée, la boucle reprend
     * depuis {@link #loopFrom}.
     */
    public static float time(float age, int length, int end, int loopFrom) {
        if (age <= 0 || length <= 0) {
            return 0;
        }
        if (end != LOOP || age < length) {
            return Math.min(age, length);
        }
        int from = Math.max(0, Math.min(length - 1, loopFrom));
        return from + (age - from) % (length - from);
    }

    /**
     * Recalage sur l'anticipation du serveur : la portion avant le repère d'impact est étirée ou comprimée pour que
     * le repère tombe sur {@code windup}, la suite joue à vitesse normale. Sans repère ou sans anticipation : l'âge.
     */
    public static float retime(float age, int windup, int strike) {
        if (strike <= 0 || windup <= 0) {
            return age;
        }
        return age < windup ? age * strike / windup : strike + (age - windup);
    }

    /** Étire ou comprime toutes les clés, repères et événements vers une nouvelle durée. */
    public void stretch(int newLength) {
        newLength = Math.max(1, newLength);
        double f = (double) newLength / Math.max(1, length);
        for (Layer l : layers) {
            for (AnimCurve[] curves : l.bones.values()) {
                for (AnimCurve c : curves) {
                    if (c == null) {
                        continue;
                    }
                    List<AnimCurve.Key> old = new ArrayList<>(c.keys());
                    c.keys().clear();
                    for (AnimCurve.Key k : old) {
                        AnimCurve.Key n = c.set((int) Math.round(k.tick * f), k.value);
                        n.interp = k.interp;
                        n.handle = k.handle;
                        n.lt = k.lt * f;
                        n.lv = k.lv;
                        n.rt = k.rt * f;
                        n.rv = k.rv;
                    }
                    c.recalc();
                }
            }
        }
        markers.replaceAll((name, at) -> (int) Math.round(at * f));
        events.replaceAll(e -> new Event((int) Math.round(e.at() * f), e.type(), e.id(), e.bone()));
        loopFrom = (int) Math.round(loopFrom * f);
        length = newLength;
    }
}
