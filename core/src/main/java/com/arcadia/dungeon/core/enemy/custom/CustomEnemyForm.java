package com.arcadia.dungeon.core.enemy.custom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fiche « Nouvel ennemi » du menu d'administration, en texte comme les cases de saisie : lue depuis une définition
 * {@code dungeon_custom_enemy} et réécrite en JSON. Les champs que la fiche ne montre pas (armure, recul, expérience,
 * garde, rotation, recharge…) sont gardés tels quels depuis la définition lue. La validation reste celle du serveur
 * ({@link CustomEnemyParser}) : la fiche n'écrit que ce qu'on lui donne, sans corriger.
 */
public final class CustomEnemyForm {

    /** Styles de mouvement proposés, dans l'ordre du bouton qui les fait tourner. */
    public static final List<String> STYLES = List.of("melee", "ranged", "mixed");

    /** Une ligne d'attaque. {@code phases} : numéros séparés par des virgules, vide pour toutes. */
    public static final class Attack {
        public String id = "frappe";
        public String action = "";
        public String windup = "10";
        public String range = "2.5";
        public String weight = "1";
        public String phases = "";
        public String clip = "";
        JsonObject kept = new JsonObject();
    }

    /** Une phase du boss. {@code reinforcements} : {@code clé*nombre} séparés par des virgules. */
    public static final class Phase {
        public String at = "0.5";
        public String clip = "";
        public String invulnerable = "0";
        public String reinforcements = "";
        JsonObject kept = new JsonObject();
    }

    public String id = "";
    public String name = "";
    public String model = "";
    public String health = "40";
    public String damage = "4";
    public String speed = "0.25";
    public String scale = "1";
    public String width = "";
    public String height = "";
    public String style = "melee";
    public boolean boss;
    public final List<Attack> attacks = new ArrayList<>();
    public final List<Phase> phases = new ArrayList<>();
    private JsonObject kept = new JsonObject();

    /** Fiche neuve sur un modèle publié : une attaque au contact. */
    public static CustomEnemyForm blank(String model) {
        CustomEnemyForm form = new CustomEnemyForm();
        form.model = model == null ? "" : model;
        form.attacks.add(new Attack());
        return form;
    }

    /** Relit une définition (celle du serveur) ; champs absents : valeurs de la fiche neuve. */
    public static CustomEnemyForm of(String id, JsonObject json) {
        CustomEnemyForm form = new CustomEnemyForm();
        form.id = id;
        form.kept = json.deepCopy();
        form.name = text(json, "name", form.name);
        form.model = text(json, "model", form.model);
        form.health = text(json, "health", form.health);
        form.damage = text(json, "damage", form.damage);
        form.speed = text(json, "speed", form.speed);
        form.scale = text(json, "scale", form.scale);
        form.width = text(json, "box_width", form.width);
        form.height = text(json, "box_height", form.height);
        if (json.get("movement") instanceof JsonObject movement) {
            form.style = text(movement, "style", form.style);
        }
        if (json.get("attacks") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (element instanceof JsonObject o) {
                    Attack a = new Attack();
                    a.kept = o.deepCopy();
                    a.id = text(o, "id", a.id);
                    a.action = text(o, "action", "");
                    a.windup = text(o, "windup_ticks", a.windup);
                    if (o.get("range") instanceof JsonArray range && range.size() == 2) {
                        a.range = range.get(1).getAsString();
                    }
                    a.weight = text(o, "weight", a.weight);
                    a.phases = o.get("phases") instanceof JsonArray list ? join(list) : "";
                    a.clip = text(o, "clip", "");
                    form.attacks.add(a);
                }
            }
        }
        if (json.get("boss") instanceof JsonObject boss) {
            form.boss = true;
            if (boss.get("phases") instanceof JsonArray array) {
                for (JsonElement element : array) {
                    if (element instanceof JsonObject o) {
                        Phase p = new Phase();
                        p.kept = o.deepCopy();
                        p.at = text(o, "at", p.at);
                        p.clip = text(o, "clip", "");
                        p.invulnerable = text(o, "invulnerable_ticks", p.invulnerable);
                        p.reinforcements = reinforcements(o.get("reinforcements"));
                        form.phases.add(p);
                    }
                }
            }
        }
        return form;
    }

    public Attack addAttack() {
        Attack a = new Attack();
        a.id = "attaque_" + (attacks.size() + 1);
        attacks.add(a);
        return a;
    }

    public Phase addPhase() {
        Phase p = new Phase();
        double last = phases.isEmpty() ? 1 : number(phases.getLast().at, 1);
        p.at = trim(Math.max(0.05, last - 0.25));
        phases.add(p);
        return p;
    }

    /** Style suivant (melee, ranged, mixed). */
    public void nextStyle() {
        int at = STYLES.indexOf(style);
        style = STYLES.get((at + 1) % STYLES.size());
    }

    /** Définition à envoyer au serveur. */
    public JsonObject json() {
        JsonObject root = kept.deepCopy();
        root.addProperty("schema_version", CustomEnemyDefinition.SCHEMA_VERSION);
        root.addProperty("name", name.strip());
        root.addProperty("model", model.strip());
        put(root, "health", health);
        put(root, "damage", damage);
        put(root, "speed", speed);
        put(root, "scale", scale);
        put(root, "box_width", width);
        put(root, "box_height", height);
        defaults(root);
        JsonObject movement = root.get("movement") instanceof JsonObject m ? m : new JsonObject();
        movement.addProperty("style", style);
        if (!movement.has("keep")) {
            JsonArray keep = new JsonArray();
            keep.add(0);
            keep.add("ranged".equals(style) ? 8 : 2);
            movement.add("keep", keep);
        }
        root.add("movement", movement);
        JsonArray array = new JsonArray();
        for (Attack a : attacks) {
            JsonObject o = a.kept.deepCopy();
            o.addProperty("id", a.id.strip());
            set(o, "action", a.action);
            put(o, "windup_ticks", a.windup);
            if (!o.has("recover_ticks")) {
                o.addProperty("recover_ticks", 10);
            }
            if (!o.has("cooldown_ticks")) {
                o.addProperty("cooldown_ticks", 20);
            }
            JsonArray range = new JsonArray();
            range.add(o.get("range") instanceof JsonArray old && old.size() == 2 ? old.get(0).getAsDouble() : 0);
            range.add(value(a.range));
            o.add("range", range);
            put(o, "weight", a.weight);
            o.remove("phases");
            if (!a.phases.isBlank()) {
                JsonArray list = new JsonArray();
                for (String part : a.phases.split(",")) {
                    if (!part.isBlank()) {
                        list.add(value(part));
                    }
                }
                o.add("phases", list);
            }
            set(o, "clip", a.clip);
            array.add(o);
        }
        root.add("attacks", array);
        if (!boss) {
            root.remove("boss");
            return root;
        }
        JsonObject b = root.get("boss") instanceof JsonObject old ? old : new JsonObject();
        if (!b.has("bar")) {
            b.addProperty("bar", "red");
        }
        JsonArray list = new JsonArray();
        for (Phase p : phases) {
            JsonObject o = p.kept.deepCopy();
            put(o, "at", p.at);
            set(o, "clip", p.clip);
            put(o, "invulnerable_ticks", p.invulnerable);
            JsonArray reinforcements = new JsonArray();
            for (String part : p.reinforcements.split(",")) {
                String entry = part.strip();
                if (entry.isEmpty()) {
                    continue;
                }
                int star = entry.lastIndexOf('*');
                JsonObject r = new JsonObject();
                r.addProperty("entity", star < 0 ? entry : entry.substring(0, star).strip());
                r.add("count", star < 0 ? new com.google.gson.JsonPrimitive(1)
                        : value(entry.substring(star + 1)));
                reinforcements.add(r);
            }
            o.add("reinforcements", reinforcements);
            list.add(o);
        }
        b.add("phases", list);
        root.add("boss", b);
        return root;
    }

    /** Champs obligatoires que la fiche ne montre pas : valeurs de départ raisonnables. */
    private static void defaults(JsonObject root) {
        if (!root.has("armor")) {
            root.addProperty("armor", 0);
        }
        if (!root.has("knockback_resistance")) {
            root.addProperty("knockback_resistance", 0);
        }
        if (!root.has("follow_range")) {
            root.addProperty("follow_range", 24);
        }
    }

    // ---------------------------------------------------------------- outils

    /** Nombre si le texte en est un, sinon le texte tel quel (le serveur le refusera avec son message). */
    private static com.google.gson.JsonPrimitive value(String text) {
        String t = text.strip().replace(',', '.');
        try {
            double d = Double.parseDouble(t);
            return d == Math.rint(d) && Math.abs(d) < 1e9 ? new com.google.gson.JsonPrimitive((long) d)
                    : new com.google.gson.JsonPrimitive(d);
        } catch (NumberFormatException e) {
            return new com.google.gson.JsonPrimitive(t);
        }
    }

    private static void put(JsonObject o, String key, String text) {
        if (text == null || text.isBlank()) {
            o.remove(key);
        } else {
            o.add(key, value(text));
        }
    }

    private static void set(JsonObject o, String key, String text) {
        if (text == null || text.isBlank()) {
            o.remove(key);
        } else {
            o.addProperty(key, text.strip());
        }
    }

    private static String text(JsonObject o, String key, String fallback) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : fallback;
    }

    private static double number(String text, double fallback) {
        try {
            return Double.parseDouble(text.strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String trim(double d) {
        return String.format(Locale.ROOT, "%.2f", d).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static String join(JsonArray list) {
        List<String> parts = new ArrayList<>();
        list.forEach(e -> parts.add(e.getAsString()));
        return String.join(",", parts);
    }

    private static String reinforcements(JsonElement element) {
        if (!(element instanceof JsonArray array)) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (JsonElement e : array) {
            if (e instanceof JsonObject o) {
                parts.add(text(o, "entity", "") + "*" + text(o, "count", "1"));
            }
        }
        return String.join(",", parts);
    }
}
