package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxEmitter;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxEffectWriter;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPath;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.json.DataException;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Le mode Effets vu du MCP (et de l'auto-test) : mêmes gestes que l'écran, mêmes pas d'annulation, même publication.
 * Chaque appel rend un refus en texte court, ou une chaîne vide ; {@link #state} décrit l'effet en cours en JSON.
 */
public final class AtelierFxApi {

    private AtelierFxApi() {}

    /** Identifiant de l'effet ouvert (l'effet lié par défaut). */
    public static String openEffect(AtelierScreen s) {
        return s.fx.draft().id;
    }

    /** Effet en cours : le JSON du format (motifs comptés, pas recopiés) et l'état de l'éditeur. */
    public static JsonObject state(AtelierScreen s) {
        AtelierFx fx = s.fx;
        Draft d = fx.draft();
        JsonObject effect = JsonParser.parseString(FxEffectWriter.write(d.effect())).getAsJsonObject();
        effect.remove("motifs");
        JsonObject out = new JsonObject();
        out.addProperty("id", d.id);
        out.addProperty("tab_effects", s.tab == AtelierFx.TAB);
        out.addProperty("draft", d.dirty);
        out.addProperty("published", FxLibrary.published(d.id));
        out.addProperty("motifs", d.effect().motifs().size());
        out.addProperty("selected_layer", d.layer);
        out.addProperty("followed", d.prop == null ? "color" : d.prop.json());
        out.addProperty("time", fx.time());
        out.addProperty("playing", fx.playing());
        out.addProperty("loop_preview", fx.looping());
        out.addProperty("speed", AtelierFx.SPEEDS[fx.speedIndex()]);
        out.addProperty("budget_problem", d.problem);
        out.addProperty("cost", d.effect().cost());
        out.addProperty("particles", d.effect().particles());
        out.addProperty("undo_steps", d.undo.size());
        JsonArray flags = new JsonArray();
        for (int i = 0; i < d.flags.length; i++) {
            JsonObject f = new JsonObject();
            f.addProperty("hidden", d.flag(i, AtelierFxSession.HIDDEN));
            f.addProperty("locked", d.flag(i, AtelierFxSession.LOCKED));
            flags.add(f);
        }
        out.add("layer_flags", flags);
        out.add("effect", effect);
        JsonArray bound = new JsonArray();
        AtelierFxBind.table().usingEffect(d.id).forEach(b -> bound.add(b.hook() + (b.replace() ? " (replace)" : "")
                + " @" + b.at()));
        out.add("bound_to", bound);
        JsonArray ids = new JsonArray();
        AtelierFxSession.ids().forEach(ids::add);
        out.add("known_effects", ids);
        // Passes d'écran (lueurs, déformation) : état, raison d'une coupure, sources de la dernière passe.
        out.add("post", com.arcadia.dungeon.client.fx.FxPost.status());
        return out;
    }

    /** Passe au mode Effets et ouvre un effet ; {@code template} non vide : le crée depuis ce modèle de départ. */
    public static String open(AtelierScreen s, String id, String template) {
        s.tab(AtelierFx.TAB);
        s.fx.act.on(false);
        if (template != null && !template.isEmpty()) {
            if (!FxPresets.TEMPLATES.contains(template) && FxLibrary.get(template) == null) {
                return "unknown template: " + template;
            }
            return s.fx.panels.create(id, AtelierFxPanels.template(template)) ? "" : s.status();
        }
        s.fx.panels.open(id);
        return "";
    }

    /** Opération sur les calques : add (avec {@code type}), select, duplicate, delete, up, down, hide, lock. */
    public static String layer(AtelierScreen s, String op, String type, int index) {
        AtelierFx fx = s.fx;
        Draft d = fx.draft();
        int n = d.effect().layers().size();
        if (index >= 0) {
            if (index >= n) {
                return "no layer " + index + " (0 to " + (n - 1) + ")";
            }
            fx.panels.select(index);
        }
        int before = d.effect().layers().size();
        switch (op) {
            case "add" -> {
                FxLayerType t = FxLayerType.of(type == null ? "" : type);
                if (t == null) {
                    return "unknown type: " + type + " (" + String.join(", ", FxLayerType.names()) + ")";
                }
                fx.panels.addLayer(t);
                return d.effect().layers().size() > before ? "" : s.status();
            }
            case "select" -> {
                return index >= 0 ? "" : "index required";
            }
            case "duplicate", "delete", "up", "down", "hide", "lock" -> fx.panels.layerOp(op);
            default -> {
                return "unknown op: " + op;
            }
        }
        return "";
    }

    /** Valeur numérique nommée (voir {@link AtelierFxCommands#set}). */
    public static String set(AtelierScreen s, String name, float value) {
        return AtelierFxCommands.set(s.fx, name, value);
    }

    /** Clé posée ou retirée ({@code remove} ≥ 0 : rang de la clé à retirer). */
    public static String key(AtelierScreen s, String prop, float t, float value, String color, String ease,
                             int remove) {
        return remove >= 0 ? AtelierFxCommands.removeKey(s.fx, prop, remove)
                : AtelierFxCommands.key(s.fx, prop, t, value, color, ease);
    }

    /**
     * Choix texte : {@code label} (nom affiché de l'effet), {@code name} (du calque), {@code text}, {@code mode},
     * {@code kind}, {@code sound}, {@code plane}, {@code tint}, {@code loop} et {@code caster} (true/false).
     */
    public static String choice(AtelierScreen s, String name, String value) {
        Draft d = s.fx.draft();
        int index = d.layer;
        FxLayer l = d.selected();
        switch (name) {
            case "label" -> d.change(name, "", e -> FxEdit.label(e, value));
            case "loop" -> d.change(name, "", e -> FxEdit.loop(e, Boolean.parseBoolean(value), e.life()));
            case "caster" -> d.change(name, "", e -> FxEdit.caster(e, Boolean.parseBoolean(value)));
            case "fit_time" -> d.change(name, "", e -> FxEdit.fitTime(e, Boolean.parseBoolean(value)));
            default -> {
                if (l == null || d.flag(index, AtelierFxSession.LOCKED)) {
                    return l == null ? "no layer selected" : "layer locked";
                }
                java.util.function.UnaryOperator<FxLayer> op;
                switch (name) {
                    case "name" -> op = c -> FxEdit.name(c, value);
                    case "text", "mode", "kind", "sound" -> {
                        String err = allowed(l, name, value);
                        if (!err.isEmpty()) {
                            return err;
                        }
                        op = c -> FxEdit.params(c, FxPresets.choice(c.params, name, value));
                    }
                    case "emitter" -> {
                        if (l.type != FxLayerType.PARTICLES) {
                            return "emitter is for particles layers";
                        }
                        boolean free = value.equals("on") || value.equals("true");
                        op = c -> free ? FxEdit.image(FxEdit.emitter(c, c.emitterOrDefault()), c.imageOrDefault())
                                : FxEdit.image(FxEdit.emitter(c, null), null);
                    }
                    case "shape", "facing", "color_end", "sprite", "blend", "random" -> {
                        String err = freeChoice(l, name, value);
                        if (!err.isEmpty()) {
                            return err;
                        }
                        boolean image = name.equals("sprite") || name.equals("blend") || name.equals("random");
                        op = image ? c -> FxEdit.image(c, c.imageOrDefault().with(name, value))
                                : c -> FxEdit.emitter(c, c.emitterOrDefault().with(name, value));
                    }
                    case "path", "path_points", "smooth", "closed", "orient", "target" -> {
                        try {
                            op = pathChoice(l, name, value);
                            op.apply(l);
                        } catch (IllegalArgumentException e) {
                            return name + ": " + e.getMessage() + " (presets " + FxPath.PRESETS + ", none)";
                        }
                    }
                    case "form", "model", "array", "texture" -> {
                        String layerType = name.equals("model") ? "model" : name.equals("array") ? "" : "shape";
                        if (l.shape == null || !layerType.isEmpty() && !l.type.json().equals(layerType)) {
                            return name + " is for " + (layerType.isEmpty() ? "shape or model" : layerType)
                                    + " layers";
                        }
                        boolean on = value.equals("on") || value.equals("true");
                        op = name.equals("texture") ? c -> FxEdit.image(c, on ? c.image == null
                                ? AtelierFxShape.TEXTURE : c.image : null)
                                : c -> FxEdit.shape(c, c.shape.with(name, value));
                        try {
                            op.apply(l);
                        } catch (IllegalArgumentException e) {
                            return "bad " + name + ": " + value + " (forms " + com.arcadia.dungeon.core.fx.FxShape.FORMS
                                    + ", arrays " + com.arcadia.dungeon.core.fx.FxShape.ARRAYS + ")";
                        }
                    }
                    case "source", "bone", "trail_color_end" -> {
                        if (l.type != FxLayerType.TRAIL) {
                            return name + " is for trail layers";
                        }
                        String key = name.equals("trail_color_end") ? "color_end" : name;
                        op = c -> FxEdit.trail(c, c.trail.with(key, value));
                        try {
                            op.apply(l);
                        } catch (IllegalArgumentException e) {
                            return "bad " + name + ": " + value;
                        }
                    }
                    case "fit", "zone_form", "spawn_fx", "spawn_at" -> {
                        String err = AtelierFxCommands.extras(l, name, value);
                        if (!err.isEmpty()) {
                            return err;
                        }
                        op = c -> AtelierFxCommands.extra(c, name, value);
                    }
                    case "plane", "tint" -> {
                        try {
                            op = name.equals("plane") ? c -> FxEdit.plane(c, FxLayer.Plane.valueOf(value.toUpperCase()))
                                    : c -> FxEdit.tint(c, FxLayer.Tint.valueOf(value.toUpperCase()));
                            op.apply(l);
                        } catch (IllegalArgumentException e) {
                            return "bad " + name + ": " + value;
                        }
                    }
                    default -> {
                        return "unknown choice: " + name;
                    }
                }
                java.util.function.UnaryOperator<FxLayer> apply = op;
                d.change(name, "", e -> FxEdit.setLayer(e, index, apply.apply(e.layers().get(index))));
            }
        }
        return "";
    }

    /** Préréglages par calque : livrés et personnels ({@code my:<nom>}). */
    public static JsonObject presets() {
        JsonObject out = new JsonObject();
        JsonArray shipped = new JsonArray();
        com.arcadia.dungeon.core.fx.FxLayerPresets.NAMES.forEach(shipped::add);
        out.add("shipped", shipped);
        JsonArray mine = new JsonArray();
        AtelierFxPresets.names().forEach(n -> mine.add(AtelierFxPresets.MINE + n));
        out.add("personal", mine);
        return out;
    }

    /** Préréglage : insert (livré ou {@code my:<nom>}), save (calque choisi), delete ({@code my:<nom>}). */
    public static String preset(AtelierScreen s, String op, String name) {
        String plain = name.startsWith(AtelierFxPresets.MINE) ? name.substring(AtelierFxPresets.MINE.length()) : name;
        return switch (op) {
            case "insert" -> name.isEmpty() ? "name required" : AtelierFxCompose.insert(s.fx, name);
            case "save" -> AtelierFxPresets.save(plain, s.fx.draft().effect(), s.fx.draft().layer);
            case "delete" -> AtelierFxPresets.delete(plain) ? "" : "no personal preset " + plain;
            default -> "unknown op: " + op;
        };
    }

    /** Contexte d'action simulé par l'aperçu ({@code null} : inchangé). */
    public static void context(Float radius, Float range) {
        if (radius != null || range != null) {
            com.arcadia.dungeon.client.fx.FxPreview.context(radius != null ? radius
                    : com.arcadia.dungeon.client.fx.FxPreview.contextRadius(), range != null ? range
                    : com.arcadia.dungeon.client.fx.FxPreview.contextRange());
        }
    }

    /** Os d'arme ou de main du modèle ouvert, sinon son premier os (auto-test, traînée d'os). */
    public static String armBone(AtelierScreen s) {
        return s.fx.props.path.firstBone();
    }

    /** Parent de l'os {@code bone} dans le modèle ouvert (lui-même s'il est à la racine ou inconnu). */
    public static String parentBone(AtelierScreen s, String bone) {
        var b = s.doc.model().bone(bone);
        return b == null || b.parent() == null || b.parent().isEmpty() ? bone : b.parent();
    }

    /** Trajectoire : préréglage ou {@code none}, points {@code x,y,z;...}, réglages oui/non. */
    private static java.util.function.UnaryOperator<FxLayer> pathChoice(FxLayer l, String name, String value) {
        if (l.type.kind == FxLayerType.Kind.SCREEN || l.type.kind == FxLayerType.Kind.AUDIO) {
            throw new IllegalArgumentException("no path on " + l.type.json());
        }
        if (name.equals("path")) {
            if (value.equals("none")) {
                return c -> FxEdit.path(c, null);
            }
            if (!FxPath.PRESETS.contains(value)) {
                throw new IllegalArgumentException("unknown preset");
            }
            return c -> FxEdit.path(c, FxPath.preset(value));
        }
        String key = name.equals("path_points") ? "points" : name;
        return c -> FxEdit.path(c, (c.path == null ? FxPath.preset("arc") : c.path).with(key, value));
    }

    /** Refus d'un choix de l'émetteur libre ou de l'image, ou chaîne vide. */
    private static String freeChoice(FxLayer l, String name, String value) {
        boolean image = name.equals("sprite") || name.equals("blend") || name.equals("random");
        if (image ? !l.imaged() : !l.free()) {
            return image ? "no image on " + l.type.json() : "free emitter off (atelier_fx_choice emitter on)";
        }
        java.util.List<String> values = switch (name) {
            case "shape" -> FxEmitter.SHAPES;
            case "facing" -> FxEmitter.FACINGS;
            case "sprite" -> FxImage.SPRITES;
            case "blend" -> FxImage.BLENDS;
            case "random" -> java.util.List.of("on", "off", "true", "false");
            default -> null;
        };
        if (values != null) {
            return values.contains(value) ? "" : name + " must be one of " + values;
        }
        return value.isBlank() || com.arcadia.dungeon.core.fx.FxColorTrack.parse(value) != null ? ""
                : "color_end: #RRGGBB, #AARRGGBB or empty";
    }

    private static String allowed(FxLayer l, String name, String value) {
        return switch (name) {
            case "mode" -> l.type.modes.contains(value) ? "" : "mode must be one of " + l.type.modes;
            case "kind" -> FxLayerType.PARTICLE_KINDS.contains(value) ? "" : "kind must be one of "
                    + FxLayerType.PARTICLE_KINDS;
            case "sound" -> AtelierFxProps.sounds().contains(value) ? "" : "unknown sound: " + value;
            default -> FxPresets.choice(l.params, "text", value).text().isEmpty() ? "text must use A-Z a-z 0-9 . -"
                    : "";
        };
    }

    /** Remplace tout l'effet par un JSON du format (motifs gardés s'il n'en porte pas) ; un pas d'annulation. */
    public static String replace(AtelierScreen s, String json) {
        Draft d = s.fx.draft();
        FxEffect read;
        try {
            read = FxEffectJson.parse(json.getBytes(StandardCharsets.UTF_8));
        } catch (DataException e) {
            return com.arcadia.dungeon.model.Problems.text(e.getMessage());
        }
        FxEffect next = read.motifs().isEmpty() && !d.effect().motifs().isEmpty()
                ? FxEdit.motifs(read, d.effect().motifs()) : read;
        int[] flags = Arrays.copyOf(d.flags, next.layers().size());
        d.changeLayers("json", next, flags, Math.min(Math.max(0, d.layer), next.layers().size() - 1));
        return "";
    }

    /** Lecture de l'aperçu : lecture ou pause, instant, boucle, vitesse (indice 0 à 3 : ×0,25 à ×2). */
    public static void play(AtelierScreen s, Boolean playing, Float time, Boolean loop, Integer speed) {
        AtelierFx fx = s.fx;
        if (time != null) {
            fx.time(time);
        }
        if (playing != null) {
            fx.play(playing);
        }
        if (loop != null) {
            fx.loop(loop);
        }
        if (speed != null) {
            fx.speed(speed);
        }
    }

    public static String publish(AtelierScreen s) {
        return s.fx.publish();
    }

    public static void undo(AtelierScreen s, boolean redo) {
        s.fx.run(redo ? "redo" : "undo");
    }

    /** Essai en jeu : l'Atelier se retire, l'effet est joué aux pieds du joueur, puis l'Atelier revient. */
    public static void tryInGame(AtelierScreen s) {
        s.fx.run("fx.try");
    }

    /**
     * Ouvre l'éditeur d'image sur le motif du calque choisi : calque {@code motif}, calque {@code image} ou particules
     * libres (une forme intégrée reçoit d'abord un motif neuf) ; refus sinon.
     */
    public static String paintMotif(AtelierScreen s) {
        Draft d = s.fx.draft();
        FxLayer l = d.selected();
        if (l != null && l.type == FxLayerType.MOTIF) {
            AtelierFxTry.paintMotif(s, d, l.params.motif());
            return "";
        }
        if (l == null || !(l.free() || l.type == FxLayerType.IMAGE)) {
            return "select a motif, image or free particles layer first";
        }
        int before = d.effect().motifs().size();
        AtelierFxTry.paintImage(s, d, d.layer);
        return l.imageOrDefault().motif() < 0 && d.effect().motifs().size() == before ? s.status() : "";
    }

    /**
     * Pose un PNG (carré, côté de 8 à 128 en puissance de deux) comme image du calque choisi (image ou particules
     * libres), en planche de {@code cols} × {@code rows} ; un motif neuf s'il n'en a pas. Un pas d'annulation.
     */
    public static String importImage(AtelierScreen s, byte[] png, int cols, int rows) {
        Draft d = s.fx.draft();
        FxLayer l = d.selected();
        if (l == null || !(l.free() || l.type == FxLayerType.IMAGE)) {
            return "select an image or free particles layer first";
        }
        int[] size = AtelierView.pngHeader(png);
        if (size == null || size[0] != size[1] || size[0] < FxEffectLimits.MIN_MOTIF_SIDE
                || size[0] > FxEffectLimits.MAX_MOTIF_SIDE || Integer.bitCount(size[0]) != 1
                || png.length > FxEffectLimits.MAX_MOTIF_BYTES) {
            return "png must be square, side 8..128 (power of two), " + FxEffectLimits.MAX_MOTIF_BYTES / 1024
                    + " KiB at most";
        }
        int index = l.imageOrDefault().motif() >= 0 ? l.imageOrDefault().motif() : d.effect().motifs().size();
        if (index >= FxEffectLimits.MAX_MOTIFS) {
            return "no room for another motif (" + FxEffectLimits.MAX_MOTIFS + " at most)";
        }
        int layer = d.layer;
        d.change("import", "", e -> FxEdit.setLayer(FxEdit.motif(e, index, png), layer, FxEdit.image(
                e.layers().get(layer), e.layers().get(layer).imageOrDefault().with("motif", index).with("cols", cols)
                        .with("rows", rows))));
        return "";
    }

    /** Écran sur un motif d'effet : rend le motif peint à son effet et revient au mode Effets. */
    public static String applyMotif(AtelierScreen s) {
        if (!AtelierFxTry.motifDoc(s.doc)) {
            return "not a motif";
        }
        AtelierFxTry.applyMotif(s);
        return "";
    }

    /** Restaure l'effet en cours à sa version publiée (sinon livrée) : le brouillon est oublié. */
    public static String restore(AtelierScreen s) {
        String id = s.fx.draft().id;
        if (AtelierFxSession.revert(id) == null) {
            return "nothing to restore: " + id + " is neither published nor shipped";
        }
        s.fx.time(0);
        return "";
    }

    /** Supprime l'effet en cours : brouillon oublié, version publiée retirée du serveur (la livrée reste). */
    public static String delete(AtelierScreen s) {
        return s.fx.panels.deleteNow();
    }

    /** Plie ou déplie une section du panneau Propriétés (effect, layer, look, emitter, motion, life, image, animated). */
    public static void fold(String section, boolean folded) {
        AtelierFxUi.fold(section, folded);
    }

    /** Vrai si la section du panneau Propriétés est dépliée. */
    public static boolean unfolded(String section) {
        return AtelierFxUi.open(section);
    }

    /** Montre le mode Effets (captures). */
    public static void showEffects(AtelierScreen s) {
        s.tab(AtelierFx.TAB);
    }

    public static float time(AtelierScreen s) {
        return s.fx.time();
    }

    public static boolean playing(AtelierScreen s) {
        return s.fx.playing();
    }

    /** L'effet en cours tel que l'éditeur le montre. */
    public static FxEffect effect(AtelierScreen s) {
        return s.fx.draft().effect();
    }

    /** Version publiée connue de ce client. */
    public static boolean published(String id) {
        return FxLibrary.published(id);
    }

    /** Oublie le brouillon de l'effet en cours (la version publiée ou livrée reste). */
    public static void dropDraft(AtelierScreen s) {
        AtelierFxSession.dropDraft(s.fx.draft().id);
    }
}
