package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierActSession.Draft;
import com.arcadia.dungeon.client.fx.FxActions;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;

/**
 * Pilotage du compositeur d'actions par les outils MCP ({@code atelier_action_*}) et l'auto-test : mêmes gestes que
 * l'écran ({@link FxActionEdit}), même annulation, même publication et même essai. Thread client ; l'Atelier doit être
 * ouvert.
 */
public final class AtelierActApi {

    private AtelierActApi() {}

    /** Passe au volet Actions du mode Effets et ouvre une action ; {@code template} non vide : la crée. */
    public static String open(AtelierScreen s, String name, String template) {
        if (!FxEffectLimits.validId(name)) {
            return "bad name: " + name + " ([a-z0-9_], " + FxEffectLimits.MAX_ID + " characters at most)";
        }
        s.tab(AtelierFx.TAB);
        s.fx.act.on(true);
        if (template != null && !template.isEmpty()) {
            if (!FxActionEdit.TEMPLATES.contains(template)) {
                return "unknown template: " + template + " " + FxActionEdit.TEMPLATES;
            }
            return s.fx.act.panels.create(name, template) ? "" : s.status();
        }
        s.fx.act.panels.open(name);
        return "";
    }

    /** Allume ou éteint le volet Actions (mode Effets). */
    public static void mode(AtelierScreen s, boolean on) {
        s.tab(AtelierFx.TAB);
        s.fx.act.on(on);
    }

    /** État du compositeur en JSON (action au format de docs/EFFETS.md, choix, lecture, listes). */
    public static JsonObject state(AtelierScreen s) {
        AtelierAct act = s.fx.act;
        Draft d = act.draft();
        JsonObject out = new JsonObject();
        out.addProperty("tab_effects", s.tab == AtelierFx.TAB);
        out.addProperty("actions_on", act.on());
        out.addProperty("name", d.name);
        out.addProperty("id", FxEffectLimits.action(d.name));
        out.add("action", JsonParser.parseString(new String(FxActionJson.write(d.action()), StandardCharsets.UTF_8)));
        out.addProperty("problem", d.problem);
        out.addProperty("track", d.track);
        out.addProperty("index", d.index);
        out.addProperty("time", act.time());
        out.addProperty("playing", act.playing());
        out.addProperty("span", d.action().span());
        out.addProperty("undo_steps", d.undoSteps());
        out.addProperty("drafted", AtelierActSession.drafted(d.name));
        out.addProperty("published", FxActions.get(d.name) != null);
        out.addProperty("sending", FxPublish.sending());
        JsonArray names = new JsonArray();
        AtelierActSession.names().forEach(names::add);
        out.add("actions", names);
        JsonObject target = new JsonObject();
        target.addProperty("on", FxPreview.hasTarget());
        target.addProperty("x", FxPreview.targetX());
        target.addProperty("z", FxPreview.targetZ());
        FxAction.Hit hit = d.hit();
        if (hit != null && FxPreview.hasTarget()) {
            target.addProperty("touched_by_selected_hit", AtelierActView.touches(hit, FxPreview.targetX(),
                    FxPreview.targetZ()));
        }
        out.add("target", target);
        JsonArray templates = new JsonArray();
        FxActionEdit.TEMPLATES.forEach(templates::add);
        out.add("templates", templates);
        JsonArray ready = new JsonArray();
        com.arcadia.dungeon.core.fx.FxActionReady.NAMES.forEach(ready::add);
        out.add("ready_attacks", ready);
        // Annonce au sol de chaque coup (lot FX4) : none, synced (exact ou approchée), stale.
        JsonArray announces = new JsonArray();
        for (int i = 0; i < d.action().hits().size(); i++) {
            JsonObject a = new JsonObject();
            a.addProperty("hit", i);
            a.addProperty("state", com.arcadia.dungeon.core.fx.FxActionAnnounce.state(d.action(), i));
            a.addProperty("zone", com.arcadia.dungeon.core.fx.FxActionAnnounce.zone(d.action().hits().get(i)));
            a.addProperty("exact", com.arcadia.dungeon.core.fx.FxActionAnnounce.exact(d.action().hits().get(i)));
            announces.add(a);
        }
        out.add("hit_announces", announces);
        out.addProperty("large_view", AtelierAct.theater);
        JsonObject hooks = new JsonObject();
        JsonArray skills = new JsonArray();
        AtelierActPanels.hooks(true).forEach(skills::add);
        JsonArray enemies = new JsonArray();
        AtelierActPanels.hooks(false).forEach(enemies::add);
        hooks.add("skill", skills);
        hooks.add("enemy", enemies);
        out.add("hooks", hooks);
        return out;
    }

    /**
     * Geste sur l'action : {@code add} (piste, au temps {@code t}), {@code select}, {@code remove}, {@code set}
     * (champ, valeur), {@code move} (au temps {@code t}), {@code length} ({@code t}), {@code label} (valeur),
     * {@code bind} (crochet en valeur, {@code field} = {@code add} ou {@code replace}), {@code unbind} (rang). Rend le
     * refus, ou une chaîne vide.
     */
    public static String edit(AtelierScreen s, String op, String track, int index, String field, String value,
                              int t) {
        AtelierAct act = s.fx.act;
        Draft d = act.draft();
        String tr = track == null || track.isEmpty() ? d.track : track;
        int i = index >= 0 ? index : d.index;
        if ((op.equals("move") || op.equals("length")) && t < 0) {
            return op + ": t required";
        }
        String problem = switch (op) {
            case "add" -> {
                String p = d.change("", a -> FxActionEdit.add(a, tr, t >= 0 ? t : Math.round(act.time())));
                if (p.isEmpty()) {
                    d.track = tr;
                    d.index = FxActionEdit.count(d.action(), tr) - 1;
                }
                yield p;
            }
            case "select" -> {
                if (!FxActionEdit.TRACKS.contains(tr) || i < 0 || i >= FxActionEdit.count(d.action(), tr)) {
                    yield "no entry " + tr + "[" + i + "]";
                }
                d.track = tr;
                d.index = i;
                yield "";
            }
            case "remove" -> d.change("", a -> FxActionEdit.remove(a, tr, i));
            case "set" -> d.change("", a -> FxActionEdit.set(a, tr, i, field, value == null ? "" : value));
            case "move" -> d.change("", a -> FxActionEdit.move(a, tr, i, t));
            case "length" -> d.change("", a -> FxActionEdit.length(a, t));
            case "label" -> d.change("", a -> FxActionEdit.label(a, value));
            case "bind" -> d.change("", a -> FxActionEdit.bind(a, value, "replace".equals(field)));
            case "unbind" -> d.change("", a -> FxActionEdit.remove(a, "binds", i));
            case "announce" -> d.change("", a -> com.arcadia.dungeon.core.fx.FxActionAnnounce.sync(a,
                    index >= 0 ? index : d.track.equals(FxActionEdit.HITS) ? d.index : 0));
            case "announce_all" -> d.change("", com.arcadia.dungeon.core.fx.FxActionAnnounce::syncAll);
            default -> "unknown op: " + op;
        };
        return problem == null ? "" : problem;
    }

    /** Lecture : en cours ou figée à {@code time} (négatif : inchangé), boucle. */
    public static void play(AtelierScreen s, boolean playing, float time, boolean loop) {
        AtelierAct act = s.fx.act;
        if (time >= 0) {
            act.time(time);
        }
        AtelierAct.loop = loop;
        act.play(playing);
    }

    /** Vue du compositeur (lot FX4) : grande vue allumée ou non, recadrée sur l'action (tout de suite si demandé). */
    public static void view(AtelierScreen s, boolean large, boolean frameNow) {
        s.fx.act.theater(large);
        s.fx.act.view.frame(frameNow);
    }

    public static void undo(AtelierScreen s, boolean redo) {
        s.fx.act.run(redo ? "redo" : "undo");
    }

    public static String publish(AtelierScreen s) {
        return s.fx.act.publish();
    }

    /** Retire l'action publiée du serveur (le brouillon reste). */
    public static void reset(AtelierScreen s) {
        FxPublish.reset(FxEffectLimits.action(s.fx.act.draft().name));
    }

    public static String tryInGame(AtelierScreen s, String caster) {
        return s.fx.act.tryInGame(caster);
    }

    public static String tryInGame(AtelierScreen s) {
        return s.fx.act.tryInGame();
    }

    /** Oublie le brouillon de l'action ouverte (mémoire et disque). */
    public static void dropDraft(AtelierScreen s) {
        AtelierActSession.dropDraft(s.fx.act.draft().name);
    }

    /** Poignée du coup choisi à l'écran (dernière image), {@code null} si absente. */
    public static int[] handle(AtelierScreen s, String field) {
        return s.fx.act.view.handle(field);
    }

    /** Vrai pendant un essai en jeu (l'Atelier reviendra seul). */
    public static boolean trying() {
        return AtelierActTry.trying();
    }
}
