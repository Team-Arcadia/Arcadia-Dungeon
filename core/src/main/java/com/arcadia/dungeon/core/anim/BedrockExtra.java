package com.arcadia.dungeon.core.anim;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Section d'extension du mod dans une animation Bedrock : la clé {@value #KEY}, que Bedrock et les autres outils
 * ignorent. Elle porte le clip tel que l'Atelier l'écrit ({@code clip}, le format d'{@link AnimJson} : couches,
 * poignées de courbe, secousses, marqueurs, repères, fondus, reprise de boucle) et l'empreinte ({@code print}) de la
 * partie Bedrock de l'animation au moment de l'export.
 *
 * <p>À l'import : si la partie Bedrock n'a pas bougé depuis l'export (même empreinte), le clip d'origine est rendu
 * tel quel ; si elle a été retouchée dans un autre outil qui a gardé la section, ce sont les clés Bedrock qui
 * comptent, et la section ne redonne que ce que Bedrock ne sait pas dire (secousses, marqueurs, repères, fondus,
 * reprise de boucle, os en plus court chemin). Le clip embarqué passe par la même validation qu'un fichier de clip.
 */
final class BedrockExtra {

    static final String KEY = "arcadia_dungeon:extra";
    static final int VERSION = 1;

    private BedrockExtra() {}

    /** Ajoute la section à une animation déjà écrite (à appeler en dernier : l'empreinte couvre tout le reste). */
    static void attach(JsonObject animation, AnimClip clip) {
        JsonObject extra = new JsonObject();
        extra.addProperty("version", VERSION);
        extra.addProperty("print", print(animation));
        extra.add("clip", JsonParser.parseString(AnimJson.write(clip)));
        animation.add(KEY, extra);
    }

    /** Clip embarqué, validé ; {@code null} s'il n'y en a pas ou s'il est illisible (la section est alors ignorée). */
    static AnimClip embedded(JsonObject animation) {
        JsonObject extra = section(animation);
        if (extra == null || !extra.has("clip") || !extra.get("clip").isJsonObject()) {
            return null;
        }
        try {
            String text = extra.get("clip").toString();
            return text.length() > AnimJson.MAX_JSON_BYTES ? null : AnimJson.parse(text);
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    /** Vrai si la partie Bedrock de l'animation est celle de l'export (empreinte inchangée). */
    static boolean intact(JsonObject animation) {
        JsonObject extra = section(animation);
        if (extra == null || !extra.has("print") || !extra.get("print").isJsonPrimitive()) {
            return false;
        }
        JsonObject bare = animation.deepCopy();
        bare.remove(KEY);
        return print(bare).equals(extra.get("print").getAsString());
    }

    /** Reporte sur un clip lu des clés Bedrock ce que seule la section porte. */
    static void merge(AnimClip target, AnimClip source) {
        source.markers.forEach((name, at) -> {
            if (at <= target.length) {
                target.markers.put(name, at);
            }
        });
        for (AnimClip.Event event : source.events) {
            boolean own = AnimEvents.SHAKE.equals(event.type()) || AnimEvents.MARKER.equals(event.type());
            if (own && event.at() <= target.length && target.events.size() < AnimJson.MAX_EVENTS) {
                target.events.add(event);
            }
        }
        target.events.sort((a, b) -> Integer.compare(a.at(), b.at()));
        target.loopFrom = source.loopFrom < target.length ? source.loopFrom : 0;
        target.fadeIn = source.fadeIn;
        target.fadeOut = source.fadeOut;
        for (String bone : source.shortest) {
            if (target.bones().contains(bone)) {
                target.shortest.add(bone);
            }
        }
    }

    private static JsonObject section(JsonObject animation) {
        JsonElement e = animation.get(KEY);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    /** Empreinte du texte compact de l'animation (FNV-1a 64 bits) : un témoin de retouche, pas une sécurité. */
    static String print(JsonObject animation) {
        String text = animation.toString();
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < text.length(); i++) {
            hash ^= text.charAt(i);
            hash *= 0x100000001b3L;
        }
        return Long.toHexString(hash);
    }
}
