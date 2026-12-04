package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.core.fx.FxColorTrack;
import com.arcadia.dungeon.core.fx.FxEase;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEmitter;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxShape;
import com.arcadia.dungeon.core.fx.FxTrail;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.fx.FxTrack;
import com.arcadia.dungeon.core.fx.FxZone;
import com.arcadia.dungeon.core.fx.FxEffectLimits;

import java.util.Locale;

/**
 * Réglages du mode Effets par leur nom, communs à la saisie au clavier dans un curseur et aux outils du MCP : une
 * seule porte vers {@link FxEdit}, avec les mêmes bornes et le même pas d'annulation que les curseurs.
 *
 * <p>Noms : {@code length}, {@code life}, {@code seed}, {@code start}, {@code end}, {@code repeat}, {@code every},
 * {@code p:<réglage>} (réglage fixe du calque), {@code e:<réglage>} (émetteur libre), {@code i:<réglage>} (image)
 * et {@code k:<propriété>} (valeur à l'instant lu, clé si animée).
 */
public final class AtelierFxCommands {

    private AtelierFxCommands() {}

    /** Règle une valeur nommée ; rend le refus (texte court) ou une chaîne vide. */
    public static String set(AtelierFx fx, String name, float v) {
        Draft d = fx.draft();
        int index = d.layer;
        FxEffect e = d.effect();
        switch (name) {
            case "length" -> d.change(name, "", ef -> FxEdit.length(ef, Math.round(v)));
            case "life" -> d.change(name, "", ef -> FxEdit.loop(ef, ef.loop(), Math.round(v)));
            case "seed" -> d.change(name, "", ef -> FxEdit.seed(ef, Math.round(v)));
            default -> {
                FxLayer l = d.selected();
                if (l == null) {
                    return "no layer selected";
                }
                if (d.flag(index, AtelierFxSession.LOCKED)) {
                    return "layer locked";
                }
                int n = e.length();
                if (name.equals("spin")) {
                    if (!FxPresets.props(l.type).contains(com.arcadia.dungeon.core.fx.FxProp.ROTATION)) {
                        return "no rotation on " + l.type.json();
                    }
                    d.change(name, "", ef -> com.arcadia.dungeon.core.fx.FxSpin.spin(ef, index, v));
                    return "";
                }
                float local = Math.max(0, Math.min(l.span(), fx.time() - l.start));
                java.util.function.UnaryOperator<FxLayer> op;
                if (name.startsWith("p:")) {
                    String param = name.substring(2);
                    if (FxPresets.params(l.type).stream().noneMatch(p -> p.name().equals(param))) {
                        return "unknown setting for " + l.type.json() + ": " + param;
                    }
                    op = c -> FxEdit.params(c, FxPresets.param(c.params, c.type, param, v));
                } else if (name.startsWith("e:")) {
                    String setting = name.substring(2);
                    if (!l.free() || FxEmitter.NUMBERS.stream().noneMatch(p -> p.name().equals(setting))) {
                        return l.free() ? "unknown emitter setting: " + setting
                                : "free emitter off (atelier_fx_choice emitter on)";
                    }
                    op = c -> FxEdit.emitter(c, c.emitterOrDefault().with(setting, v));
                } else if (name.startsWith("i:")) {
                    String setting = name.substring(2);
                    if (!l.imaged() || FxImage.NUMBERS.stream().noneMatch(p -> p.name().equals(setting))) {
                        return "no image setting " + setting + " on " + l.type.json();
                    }
                    if (setting.equals("motif") && Math.round(v) >= e.motifs().size()) {
                        return "no motif " + Math.round(v) + " (" + e.motifs().size() + " in the effect)";
                    }
                    op = c -> FxEdit.image(c, c.imageOrDefault().with(setting, v));
                } else if (name.startsWith("t:")) {
                    String setting = name.substring(2);
                    if (l.path == null) {
                        return "no path on this layer (atelier_fx_choice path <preset>)";
                    }
                    AtelierFxPath editor = fx.props.path;
                    int axis = "xyz".indexOf(setting);
                    if (setting.equals("point")) {
                        editor.point = Math.max(0, Math.min(l.path.count() - 1, Math.round(v)));
                        return "";
                    } else if (setting.equals("loops")) {
                        op = c -> FxEdit.path(c, c.path.with("loops", String.valueOf(v)));
                    } else if (setting.length() == 1 && axis >= 0) {
                        int i = Math.max(0, Math.min(l.path.count() - 1, editor.point));
                        op = c -> FxEdit.path(c, AtelierFxPath.moveAxis(c.path, i, axis, v));
                    } else {
                        return "unknown path setting: " + setting + " (point, x, y, z, loops)";
                    }
                } else if (name.startsWith("r:")) {
                    String setting = name.substring(2);
                    if (l.type != FxLayerType.TRAIL
                            || FxTrail.NUMBERS.stream().noneMatch(p -> p.name().equals(setting))) {
                        return "no trail setting " + setting + " on " + l.type.json();
                    }
                    op = c -> FxEdit.trail(c, c.trail.with(setting, v));
                } else if (name.startsWith("s:")) {
                    String setting = name.substring(2);
                    if (l.shape == null || FxShape.NUMBERS.stream().noneMatch(p -> p.name().equals(setting))) {
                        return "no shape setting " + setting + " on " + l.type.json();
                    }
                    op = c -> FxEdit.shape(c, c.shape.with(setting, v));
                } else if (name.startsWith("z:")) {
                    String setting = name.substring(2);
                    if (l.zone == null || FxZone.NUMBERS.stream().noneMatch(p -> p.name().equals(setting))) {
                        return "no zone setting " + setting + " on " + l.type.json();
                    }
                    op = c -> FxEdit.extras(c, c.fit, c.zone.with(setting, v), c.spawn);
                } else if (name.startsWith("k:")) {
                    FxProp prop = prop(name.substring(2));
                    if (prop == null) {
                        return "unknown property: " + name.substring(2);
                    }
                    op = c -> FxEdit.value(c, prop, local, v);
                } else {
                    int i = Math.round(v);
                    op = switch (name) {
                        case "start" -> c -> FxEdit.timing(c, n, i, i + c.span(), c.repeat, c.every);
                        case "end" -> c -> FxEdit.timing(c, n, c.start, i, c.repeat, c.every);
                        case "repeat" -> c -> FxEdit.timing(c, n, c.start, c.end, i, Math.max(1, c.every));
                        case "every" -> c -> FxEdit.timing(c, n, c.start, c.end, c.repeat, i);
                        default -> null;
                    };
                    if (op == null) {
                        return "unknown value: " + name;
                    }
                }
                java.util.function.UnaryOperator<FxLayer> apply = op;
                d.change(name, "", ef -> FxEdit.setLayer(ef, index, apply.apply(ef.layers().get(index))));
            }
        }
        return "";
    }

    /** Refus d'un choix du lot FX3 (fit, zone_form, spawn_fx, spawn_at) sur ce calque, ou chaîne vide. */
    static String extras(FxLayer l, String name, String value) {
        return switch (name) {
            case "fit" -> l.type.kind == FxLayerType.Kind.SCREEN || l.type.kind == FxLayerType.Kind.AUDIO
                    ? "no fit on " + l.type.json() : FxLayer.FITS.contains(value) ? ""
                    : "fit must be one of " + FxLayer.FITS;
            case "zone_form" -> l.zone == null ? "zone_form is for zone layers" : FxZone.FORMS.contains(value) ? ""
                    : "zone_form must be one of " + FxZone.FORMS;
            case "spawn_at" -> l.spawn == null ? "spawn_at is for effect layers"
                    : com.arcadia.dungeon.core.fx.FxSpawn.ATS.contains(value) ? ""
                    : "spawn_at must be one of " + com.arcadia.dungeon.core.fx.FxSpawn.ATS;
            case "spawn_fx" -> l.spawn == null ? "spawn_fx is for effect layers"
                    : FxEffectLimits.validId(value) ? "" : "bad effect id: " + value;
            default -> "unknown choice: " + name;
        };
    }

    /** Choix du lot FX3 appliqué (déjà vérifié par {@link #extras}). */
    static FxLayer extra(FxLayer c, String name, String value) {
        return switch (name) {
            case "fit" -> FxEdit.extras(c, value, c.zone, c.spawn);
            case "zone_form" -> FxEdit.extras(c, c.fit, c.zone.with("form", value), c.spawn);
            case "spawn_fx" -> FxEdit.extras(c, c.fit, c.zone, c.spawn.with("fx", value));
            default -> FxEdit.extras(c, c.fit, c.zone, c.spawn.with("at", value));
        };
    }

    /** Pose une clé (temps local au calque) ; {@code prop} « color » : {@code color} en #RRGGBB ou #AARRGGBB. */
    public static String key(AtelierFx fx, String prop, float t, float value, String color, String ease) {
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null || d.flag(d.layer, AtelierFxSession.LOCKED)) {
            return l == null ? "no layer selected" : "layer locked";
        }
        FxEase e = ease == null || ease.isEmpty() ? null : FxEase.of(ease);
        if (ease != null && !ease.isEmpty() && e == null) {
            return "unknown ease: " + ease;
        }
        int index = d.layer;
        if (prop.equals("color")) {
            Integer argb = FxColorTrack.parse(color);
            if (argb == null) {
                return "bad color: " + color;
            }
            d.change("key", "", ef -> FxEdit.setLayer(ef, index, FxEdit.color(ef.layers().get(index),
                    FxEdit.setColorKey(ef.layers().get(index).colorTrack(), t, argb, e))));
            return "";
        }
        FxProp p = prop(prop);
        if (p == null) {
            return "unknown property: " + prop;
        }
        d.change("key", "", ef -> {
            FxLayer c = ef.layers().get(index);
            FxTrack track = c.track(p) == null ? FxTrack.constant(c.prop(p, 0)) : c.track(p);
            return FxEdit.setLayer(ef, index, FxEdit.track(c, p, FxEdit.setKey(track, p, Math.min(t, c.span()),
                    value, e)));
        });
        return "";
    }

    /** Retire la clé de rang {@code at} d'une propriété ({@code color} compris) du calque choisi. */
    public static String removeKey(AtelierFx fx, String prop, int at) {
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null) {
            return "no layer selected";
        }
        int index = d.layer;
        if (prop.equals("color")) {
            d.change("key", "", ef -> FxEdit.setLayer(ef, index, FxEdit.color(ef.layers().get(index),
                    FxEdit.removeColorKey(ef.layers().get(index).colorTrack(), at))));
            return "";
        }
        FxProp p = prop(prop);
        if (p == null) {
            return "unknown property: " + prop;
        }
        d.change("key", "", ef -> FxEdit.setLayer(ef, index, FxEdit.track(ef.layers().get(index), p,
                FxEdit.removeKey(ef.layers().get(index).track(p), at))));
        return "";
    }

    static FxProp prop(String name) {
        for (FxProp p : FxProp.values()) {
            if (p.json().equals(name.toLowerCase(Locale.ROOT))) {
                return p;
            }
        }
        return null;
    }
}
