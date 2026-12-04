package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.List;

/**
 * Réglages d'un calque en volume : forme intégrée ({@code shape}) ou modèle de l'Atelier ({@code model}, par son id).
 * Taille (propriété {@code size}) : rayon ou demi-côté ; hauteur ({@code height}) des formes hautes, 0 : deux fois
 * la taille ; épaisseur ({@code width}) du tube d'un anneau 3D. La texture vient de l'objet {@code image} du calque
 * (forme intégrée ou motif peint), répétée {@code tile_u} &times; {@code tile_v} fois et qui défile de
 * {@code scroll_u}, {@code scroll_v} tours par seconde ; sans image, la forme est une lumière unie ombrée. Rotation
 * sur les trois axes ({@code tilt_x}, {@code tilt_z} fixes, {@code spin_*} en degrés par tick, le cap venant de la
 * propriété {@code rotation}), croissance au début de chaque exemplaire ({@code grow} : part de sa durée), répétition
 * en cercle ou en ligne ({@code count} copies écartées de {@code spacing} blocs, décalées de {@code stagger}).
 * Immuable.
 */
public final class FxShape {

    /** Formes intégrées : cube, cristal, anneau 3D, cylindre, cône, tornade, plan croisé. */
    public static final List<String> FORMS = List.of("cube", "crystal", "torus", "cylinder", "cone", "tornado",
            "cross");
    /** Répétitions : copies en cercle autour du calque, ou en ligne vers l'avant. */
    public static final List<String> ARRAYS = List.of("circle", "line");
    public static final int MAX_COUNT = 16;

    /** Réglages numériques (nom JSON, bornes, entier), dans l'ordre de l'éditeur. */
    public static final List<FxPresets.Param> NUMBERS = List.of(new FxPresets.Param("sides", 3, 32, true),
            new FxPresets.Param("tile_u", 1, 8, true), new FxPresets.Param("tile_v", 1, 8, true),
            new FxPresets.Param("scroll_u", -4, 4, false), new FxPresets.Param("scroll_v", -4, 4, false),
            new FxPresets.Param("tilt_x", -180, 180, false), new FxPresets.Param("tilt_z", -180, 180, false),
            new FxPresets.Param("spin_x", -45, 45, false), new FxPresets.Param("spin_y", -45, 45, false),
            new FxPresets.Param("spin_z", -45, 45, false), new FxPresets.Param("grow", 0, 1, false),
            new FxPresets.Param("count", 1, MAX_COUNT, true), new FxPresets.Param("spacing", 0, 16, false),
            new FxPresets.Param("stagger", 0, 1, false));

    private static final float[] DEFAULTS = {12, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 0};

    public static final FxShape DEFAULT = new FxShape("cube", "", "circle", DEFAULTS);
    /** Modèle d'un calque modèle neuf : le familier du chasseur, connu de tout client. */
    public static final String DEFAULT_MODEL = "hunter_familiar";
    public static final FxShape DEFAULT_MODEL_SHAPE = new FxShape("cube", DEFAULT_MODEL, "circle", DEFAULTS);

    public final String form;
    /** Id du modèle de l'Atelier (calque modèle), vide pour une forme. */
    public final String model;
    public final String array;
    private final float[] numbers;

    private FxShape(String form, String model, String array, float[] numbers) {
        this.form = form == null || !FORMS.contains(form) ? "cube" : form;
        this.model = model == null || !modelId(model) ? "" : model;
        this.array = array == null || !ARRAYS.contains(array) ? "circle" : array;
        this.numbers = new float[NUMBERS.size()];
        for (int i = 0; i < this.numbers.length; i++) {
            FxPresets.Param p = NUMBERS.get(i);
            float v = numbers == null || i >= numbers.length || !Float.isFinite(numbers[i]) ? DEFAULTS[i] : numbers[i];
            v = Math.max(p.min(), Math.min(p.max(), v));
            this.numbers[i] = p.integer() ? Math.round(v) : v;
        }
    }

    /** Vrai pour un id de modèle possible (par défaut du mod, ou personnalisé). */
    public static boolean modelId(String id) {
        return id != null && (ModelLimits.known(id) || ModelLimits.custom(id));
    }

    private static int index(String name) {
        for (int i = 0; i < NUMBERS.size(); i++) {
            if (NUMBERS.get(i).name().equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException(name);
    }

    /** Valeur d'un réglage numérique par son nom JSON. */
    public float number(String name) {
        return numbers[index(name)];
    }

    public int sides() {
        return (int) numbers[0];
    }

    public int tileU() {
        return (int) numbers[1];
    }

    public int tileV() {
        return (int) numbers[2];
    }

    public float scrollU() {
        return numbers[3];
    }

    public float scrollV() {
        return numbers[4];
    }

    public float tiltX() {
        return numbers[5];
    }

    public float tiltZ() {
        return numbers[6];
    }

    public float spinX() {
        return numbers[7];
    }

    public float spinY() {
        return numbers[8];
    }

    public float spinZ() {
        return numbers[9];
    }

    public float grow() {
        return numbers[10];
    }

    public int count() {
        return (int) numbers[11];
    }

    public float spacing() {
        return numbers[12];
    }

    public float stagger() {
        return numbers[13];
    }

    /**
     * Échelle de croissance d'une copie à {@code t} ticks d'un exemplaire de {@code span} ticks : 0 puis 1 avec un
     * léger dépassement ; chaque copie part {@code stagger} plus tard que la précédente.
     */
    public float growth(float t, int span, int copy) {
        float delay = count() > 1 ? stagger() * copy / count() * span * 0.5f : 0;
        float local = t - delay;
        if (local < 0) {
            return 0;
        }
        if (grow() <= 0) {
            return 1;
        }
        float k = Math.min(1, local / Math.max(1, grow() * span));
        // Sortie avec dépassement (« back ») : la forme jaillit un peu plus grande puis se pose.
        float u = k - 1;
        return 1 + u * u * (2.2f * u + 1.2f);
    }

    /** Facettes autour du tube d'un anneau 3D (4 à 8). */
    public int tube() {
        return Math.max(4, Math.min(8, sides() / 2));
    }

    /**
     * Quads d'une copie au plus : facettes de la forme ; une forme texturée coupe une facette là où la texture se
     * répète (répétitions, défilement), voir {@link #pieces}.
     */
    public int quads(boolean textured) {
        if (!model.isEmpty()) {
            return 0;
        }
        int n = sides();
        int faces;
        float du;
        float dv;
        switch (form) {
            case "cube" -> {
                faces = 6;
                du = tileU();
                dv = tileV();
            }
            case "crystal" -> {
                faces = 2 * n;
                du = (float) tileU() / n;
                dv = tileV() / 2f;
            }
            case "torus" -> {
                faces = n * tube();
                du = (float) tileU() / n;
                dv = (float) tileV() / tube();
            }
            case "cylinder", "cone" -> {
                faces = n;
                du = (float) tileU() / n;
                dv = tileV();
            }
            case "tornado" -> {
                faces = 4 * n;
                du = (float) tileU() / n;
                dv = tileV() / 4f;
            }
            default -> {
                faces = CROSS_PLANES;
                du = tileU();
                dv = tileV();
            }
        }
        return textured ? faces * pieces(du, scrollU() != 0) * pieces(dv, scrollV() != 0) : faces;
    }

    /** Plans d'un plan croisé. */
    public static final int CROSS_PLANES = 3;

    /**
     * Morceaux d'une facette qui couvre {@code d} répétitions de texture : coupée à chaque bord de répétition, un
     * de plus quand ces bords ne tombent pas sur les arêtes (défilement, répétitions qui ne divisent pas les côtés).
     */
    public static int pieces(float d, boolean moving) {
        int whole = Math.max(1, (int) Math.ceil(d - 1e-4f));
        boolean aligned = Math.abs(d - Math.round(d)) < 1e-4f || Math.abs(1 / d - Math.round(1 / d)) < 1e-3f;
        return whole + (moving || !aligned ? 1 : 0);
    }

    /** Réglage numérique changé (borné). */
    public FxShape with(String name, float v) {
        float[] n = Arrays.copyOf(numbers, numbers.length);
        n[index(name)] = v;
        return new FxShape(form, model, array, n);
    }

    /** Choix changé : {@code form} ({@link #FORMS}), {@code array} ({@link #ARRAYS}) ou {@code model} (id). */
    public FxShape with(String name, String value) {
        return switch (name) {
            case "form" -> {
                if (!FORMS.contains(value)) {
                    throw new IllegalArgumentException("form");
                }
                yield new FxShape(value, model, array, numbers);
            }
            case "array" -> {
                if (!ARRAYS.contains(value)) {
                    throw new IllegalArgumentException("array");
                }
                yield new FxShape(form, model, value, numbers);
            }
            case "model" -> {
                if (!modelId(value)) {
                    throw new IllegalArgumentException("model");
                }
                yield new FxShape(form, value, array, numbers);
            }
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Lecture stricte de l'objet {@code shape} ; {@code modelLayer} : calque modèle (id obligatoire). */
    static FxShape read(JsonFields f, boolean modelLayer) {
        String form = "cube";
        if (f.has("form")) {
            form = f.string("form");
            if (!FORMS.contains(form)) {
                throw f.error("form", Problem.of("fx_choice", form, String.join(", ", FORMS)));
            }
        }
        String model = "";
        if (f.has("model") || modelLayer) {
            model = f.string("model");
            if (!modelLayer || !modelId(model)) {
                throw f.error("model", Problem.of("fx_shape_model", ModelLimits.MAX_CUSTOM_ID));
            }
        }
        String array = "circle";
        if (f.has("array")) {
            array = f.string("array");
            if (!ARRAYS.contains(array)) {
                throw f.error("array", Problem.of("fx_choice", array, String.join(", ", ARRAYS)));
            }
        }
        float[] n = new float[NUMBERS.size()];
        for (int i = 0; i < n.length; i++) {
            FxPresets.Param p = NUMBERS.get(i);
            n[i] = p.integer() ? FxEffectJson.bounded(f, p.name(), (int) DEFAULTS[i], (int) p.min(), (int) p.max())
                    : FxEffectJson.real(f, p.name(), DEFAULTS[i], p.min(), p.max());
        }
        return new FxShape(form, model, array, n);
    }

    /** Écriture : les valeurs par défaut sont omises (la forme d'un calque modèle aussi). */
    JsonObject json() {
        JsonObject out = new JsonObject();
        if (model.isEmpty() && !form.equals("cube")) {
            out.addProperty("form", form);
        }
        if (!model.isEmpty()) {
            out.addProperty("model", model);
        }
        if (!array.equals("circle")) {
            out.addProperty("array", array);
        }
        for (int i = 0; i < numbers.length; i++) {
            if (numbers[i] != DEFAULTS[i]) {
                FxPresets.Param p = NUMBERS.get(i);
                if (p.integer()) {
                    out.addProperty(p.name(), (int) numbers[i]);
                } else {
                    out.addProperty(p.name(), numbers[i]);
                }
            }
        }
        return out;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FxShape other && form.equals(other.form) && model.equals(other.model)
                && array.equals(other.array) && Arrays.equals(numbers, other.numbers);
    }

    @Override
    public int hashCode() {
        return form.hashCode() * 31 + model.hashCode() * 7 + Arrays.hashCode(numbers);
    }

    @Override
    public String toString() {
        return json().toString();
    }
}
