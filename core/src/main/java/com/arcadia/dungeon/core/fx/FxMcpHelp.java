package com.arcadia.dungeon.core.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * Aide du format des effets pour l'outil MCP {@code atelier_fx_help} : types de calques, propriétés et bornes,
 * courbes, choix, liaisons et limites, tirés des classes du format (jamais d'une copie à tenir à jour).
 */
public final class FxMcpHelp {

    private FxMcpHelp() {}

    public static JsonObject describe() {
        JsonObject out = new JsonObject();
        out.addProperty("schema_version", FxEffectLimits.SCHEMA_VERSION);
        out.addProperty("doc", "docs/EFFETS.md");
        JsonObject types = new JsonObject();
        for (FxLayerType type : FxLayerType.values()) {
            JsonObject t = new JsonObject();
            t.addProperty("kind", type.kind.name().toLowerCase());
            t.add("modes", strings(type.modes));
            types.add(type.json(), t);
        }
        out.add("layer_types", types);
        JsonObject distort = new JsonObject();
        distort.addProperty("doc", "distort layer: screen distortion around the layer point, no quads. mode shock:"
                + " ring of radius size x progress and thickness width (blocks); mode heat: shimmering disc of radius"
                + " size. Strength = intensity x opacity. Client side only, off with its option, with a shader pack"
                + " (Iris/Oculus) or if the pass fails; atelier_fx_state.post tells which.");
        distort.addProperty("max_strength", FxEffectLimits.MAX_DISTORT);
        distort.addProperty("max_layers", FxEffectLimits.MAX_DISTORT_LAYERS);
        out.add("distort", distort);
        JsonObject props = new JsonObject();
        for (FxProp prop : FxProp.values()) {
            JsonObject p = new JsonObject();
            p.addProperty("min", prop.min);
            p.addProperty("max", prop.max);
            p.addProperty("default", prop.fallback);
            props.add(prop.json(), p);
        }
        out.add("properties", props);
        JsonArray eases = new JsonArray();
        for (FxEase ease : FxEase.values()) {
            eases.add(ease.json());
        }
        out.add("eases", eases);
        out.add("particle_kinds", strings(FxLayerType.PARTICLE_KINDS));
        JsonObject emitter = new JsonObject();
        emitter.addProperty("doc", "particles layer, object \"emitter\" (free emitter; size = emitter radius or"
                + " length, height = box height, width = particle size); set with atelier_fx_set e:<name>");
        emitter.add("shapes", strings(FxEmitter.SHAPES));
        emitter.add("facings", strings(FxEmitter.FACINGS));
        emitter.add("numbers", numbers(FxEmitter.NUMBERS, FxEmitter.DEFAULT::number));
        emitter.addProperty("color_end", "#RRGGBB or #AARRGGBB, absent: start colour");
        out.add("emitter", emitter);
        JsonObject image = new JsonObject();
        image.addProperty("doc", "object \"image\" of an image layer or of free particles: built-in sprite or"
                + " painted motif (motif >= 0) cut in cols x rows frames played at fps (0: over the layer span or"
                + " the particle life); set with atelier_fx_set i:<name>");
        image.add("sprites", strings(FxImage.SPRITES));
        image.add("blends", strings(FxImage.BLENDS));
        image.add("numbers", numbers(FxImage.NUMBERS, FxImage.DEFAULT::number));
        out.add("image", image);
        JsonObject path = new JsonObject();
        path.addProperty("doc", "object \"path\" of any visible layer: points {x right, y up, z forward} in blocks,"
                + " travelled loops times per copy; smooth (Catmull-Rom), closed, orient (layer turns with the"
                + " tangent), target (z aims at the game target and stretches to it, else forward). Set with"
                + " atelier_fx_set p:preset=<preset>, p:points=\"x,y,z;x,y,z\", p:smooth=true, p:loops=2, p:none");
        path.add("presets", strings(FxPath.PRESETS));
        path.add("flags", strings(FxPath.FLAGS));
        path.addProperty("points", FxPath.MIN_POINTS + ".." + FxPath.MAX_POINTS);
        path.addProperty("reach", FxPath.REACH);
        path.addProperty("loops", FxPath.MIN_LOOPS + ".." + FxPath.MAX_LOOPS);
        out.add("path", path);
        JsonObject trail = new JsonObject();
        trail.addProperty("doc", "trail layer, object \"trail\": glowing ribbon following the layer's own motion"
                + " (path, x/y/z keys) or a bone of the bearer's model (source bone, bone name); width = head width;"
                + " set with atelier_fx_set r:<name>");
        trail.add("sources", strings(FxTrail.SOURCES));
        trail.add("numbers", numbers(FxTrail.NUMBERS, FxTrail.DEFAULT::number));
        trail.addProperty("color_end", "#RRGGBB or #AARRGGBB, absent: head colour");
        out.add("trail", trail);
        JsonObject shape = new JsonObject();
        shape.addProperty("doc", "object \"shape\" of a shape layer (built-in 3D form; size = radius or half side,"
                + " height = height of tall forms, 0: twice the size, width = torus tube) or of a model layer (model ="
                + " id of an Atelier model, required; nothing drawn when the client does not know it). Texture: the"
                + " layer's \"image\" (none: plain shaded light), tiled tile_u x tile_v, scrolling scroll_u/scroll_v"
                + " turns per second. tilt_x/tilt_z fixed degrees, spin_x/y/z degrees per tick, rotation property ="
                + " heading; grow = part of each copy span to grow in; count copies in a circle (spacing = radius) or"
                + " a line forward (spacing = gap), stagger delays each copy. Set with atelier_fx_set s:<name>,"
                + " atelier_fx_choice form, model, array, texture (on/off)");
        shape.add("forms", strings(FxShape.FORMS));
        shape.add("arrays", strings(FxShape.ARRAYS));
        shape.add("numbers", numbers(FxShape.NUMBERS, FxShape.DEFAULT::number));
        shape.addProperty("model_cost", FxLayer.MODEL_COST);
        out.add("shape", shape);
        JsonObject zone = new JsonObject();
        zone.addProperty("doc", "zone layer, object \"zone\": attack announcement on the ground that fills up, exact"
                + " in blocks: size = radius (circle, cone) or length (line), width = line full width, progress ="
                + " filled part 0..1, rotation turns it from the caster's heading; base = opacity of the unfilled"
                + " part, edge = border width (drawn inside), inner = hole of a circle or cone. Set with atelier_fx_set"
                + " z:<name>, atelier_fx_choice zone_form");
        zone.add("forms", strings(FxZone.FORMS));
        zone.add("numbers", numbers(FxZone.NUMBERS, FxZone.DEFAULT::number));
        out.add("zone", zone);
        JsonObject spawn = new JsonObject();
        spawn.addProperty("doc", "effect layer, object \"spawn\" {fx, at}: plays another data effect at the layer's"
                + " point and heading (offset and path included), at the start of each copy or at its end (arrival at"
                + " the end of the path); it gets the same target and context. No cycle, at most " + FxCompose.MAX_DEPTH
                + " levels below the played effect, the whole tree within max_cost, max_particles and"
                + " max_sound_layers; unknown on a client: nothing drawn. Set with atelier_fx_choice spawn_fx,"
                + " spawn_at");
        spawn.add("at", strings(FxSpawn.ATS));
        spawn.addProperty("max_depth", FxCompose.MAX_DEPTH);
        out.add("spawn", spawn);
        out.addProperty("fit", "layer field \"fit\" " + FxLayer.FITS + ": when the game gives the radius or the"
                + " range of the action (blocks), a layer with a path is stretched so that its farthest point lands"
                + " at that distance, any other layer is scaled so that its starting size equals it (a zone then"
                + " measures exactly the action; no context: scale 1, at most x" + FxLayer.MAX_FIT_SCALE
                + "); effect field \"fit_time\": the"
                + " timeline stretches over the action duration (x" + FxEffect.MIN_STRETCH + " to x"
                + FxEffect.MAX_STRETCH + "). atelier_fx_choice fit, fit_time; preview context with atelier_fx_play"
                + " radius, range, duration");
        out.add("layer_presets", strings(FxLayerPresets.NAMES));
        out.addProperty("presets", "atelier_fx_preset: list, insert <name> (shipped or my:<name>) after the selected"
                + " layer, save <name> (the selected layer as a personal preset), delete my:<name>");
        JsonArray planes = new JsonArray();
        for (FxLayer.Plane plane : FxLayer.Plane.values()) {
            planes.add(plane.json());
        }
        out.add("planes", planes);
        JsonArray tints = new JsonArray();
        for (FxLayer.Tint tint : FxLayer.Tint.values()) {
            tints.add(tint.json());
        }
        out.add("tints", tints);
        out.add("templates", strings(FxPresets.TEMPLATES));
        out.addProperty("spin", "atelier_fx_set spin <turns> on the selected layer: rotation keys 0 then turns x 360"
                + " over the layer span (negative counterclockwise, 0 stops, at most " + FxSpin.MAX_TURNS + "); a"
                + " layer shorter than " + FxSpin.MIN_SPAN + " ticks is stretched, the effect too if needed");
        out.add("shipped", strings(FxEffectLimits.BUILTIN));
        out.add("caster_classes", strings(FxEffectLimits.CLASSES));
        JsonObject bind = new JsonObject();
        bind.add("kinds", strings(FxBindings.KINDS));
        bind.add("anchors", strings(List.of(FxBindings.TARGET, FxBindings.FEET, FxBindings.HEAD, FxBindings.WEAPON,
                FxBindings.BONE + "<name>")));
        bind.add("entity_events", strings(FxBindings.ENTITY_EVENTS));
        bind.add("trap_events", strings(FxBindings.TRAP_EVENTS));
        bind.add("chest_events", strings(FxBindings.CHEST_EVENTS));
        bind.addProperty("clip_event", FxEffectLimits.EFFECT_PREFIX + "<id>[@anchor]");
        out.add("bindings", bind);
        JsonObject limits = new JsonObject();
        limits.addProperty("max_ticks", FxEffectLimits.MAX_TICKS);
        limits.addProperty("max_layers", FxEffectLimits.MAX_LAYERS);
        limits.addProperty("max_keys", FxEffectLimits.MAX_KEYS);
        limits.addProperty("max_repeat", FxEffectLimits.MAX_REPEAT);
        limits.addProperty("max_motifs", FxEffectLimits.MAX_MOTIFS);
        limits.addProperty("motif_side", FxEffectLimits.MIN_MOTIF_SIDE + ".." + FxEffectLimits.MAX_MOTIF_SIDE);
        limits.addProperty("max_cost", FxEffectLimits.MAX_COST);
        limits.addProperty("max_particles", FxEffectLimits.MAX_PARTICLES);
        limits.addProperty("max_sound_layers", FxEffectLimits.MAX_SOUND_LAYERS);
        limits.addProperty("max_flash", FxEffectLimits.MAX_FLASH);
        limits.addProperty("max_shake", FxEffectLimits.MAX_SHAKE);
        limits.addProperty("max_published", FxEffectLimits.MAX_PUBLISHED);
        limits.addProperty("max_json_bytes", FxEffectLimits.MAX_JSON_BYTES);
        out.add("limits", limits);
        out.addProperty("workflow", "atelier_fx_open (template) -> atelier_fx_layer add -> atelier_fx_set /"
                + " atelier_fx_key -> atelier_fx_preview or atelier_fx_filmstrip to judge -> atelier_fx_publish ->"
                + " atelier_fx_bind; atelier_fx_motif paints a motif or image layer; atelier_fx_restore drops the draft,"
                + " atelier_fx_delete unpublishes.");
        return out;
    }

    private static JsonObject numbers(List<FxPresets.Param> specs, java.util.function.ToDoubleFunction<String> value) {
        JsonObject out = new JsonObject();
        for (FxPresets.Param p : specs) {
            JsonObject n = new JsonObject();
            n.addProperty("min", p.min());
            n.addProperty("max", p.max());
            n.addProperty("default", value.applyAsDouble(p.name()));
            n.addProperty("integer", p.integer());
            out.add(p.name(), n);
        }
        return out;
    }

    private static JsonArray strings(List<String> values) {
        JsonArray out = new JsonArray();
        values.forEach(out::add);
        return out;
    }
}
