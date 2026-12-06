package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.fx.FxBinds;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxBinding;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.net.DecorState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Configurateur des liaisons du mode Effets : attacher l'effet ouvert à un crochet du jeu (effet codé d'une
 * compétence, d'un boss, d'un ennemi, de la tourelle, du familier, d'un coffre ou d'un personnage ; aura ou chute
 * d'une entité ; piège ; coffre ; décor), choisir ajouter ou remplacer, le point d'attache, puis publier la table
 * ({@link FxBindings}, mêmes paquets qu'un effet, permission jugée par le serveur). Les clips d'animation jouent
 * directement {@code fx:<id>} (mode Animation, événement Effet). Le MCP passe par {@link #add}, {@link #remove} et
 * {@link #state}.
 */
public final class AtelierFxBind {

    /** Table envoyée en attente du retour du serveur ; {@code null} : celle du serveur fait foi. */
    private static FxBindings pending;

    private final AtelierFx fx;
    private final AtelierScreen s;

    AtelierFxBind(AtelierFx fx) {
        this.fx = fx;
        this.s = fx.s;
    }

    /** Table vue par l'éditeur : celle envoyée tant que le serveur ne l'a pas renvoyée, sinon la sienne. */
    public static FxBindings table() {
        FxBindings current = FxBinds.current();
        if (pending != null) {
            var last = FxPublish.lastResult();
            boolean refused = last != null && FxEffectLimits.BINDINGS.equals(last.id()) && !last.ok()
                    && !FxPublish.sending();
            if (refused || pending.write().equals(current.write())) {
                pending = null;
            }
        }
        return pending != null ? pending : current;
    }

    /** Ajoute une liaison et publie la table ; rend le refus en texte, ou une chaîne vide. */
    public static String add(FxBinding binding) {
        FxBindings next;
        try {
            next = table().with(binding);
        } catch (DataException e) {
            return com.arcadia.dungeon.model.Problems.text(e.getMessage());
        }
        send(next);
        return "";
    }

    /** Retire la liaison d'indice {@code index} et publie la table ; refus en texte, ou chaîne vide. */
    public static String remove(int index) {
        FxBindings table = table();
        if (index < 0 || index >= table.all().size()) {
            return Component.translatable(AtelierScreen.K + "fx.bind.none").getString();
        }
        send(table.without(index));
        return "";
    }

    private static void send(FxBindings next) {
        pending = next;
        if (next.isEmpty()) {
            FxPublish.reset(FxEffectLimits.BINDINGS);
        } else {
            FxPublish.publish(FxEffectLimits.BINDINGS, next.bytes());
        }
    }

    /** Crochets proposés par sorte : effets codés de ce client, entités du mod, pièges, coffres, décors. */
    public static List<String> subjects(String kind) {
        return switch (kind) {
            case FxBindings.EFFECT -> FxEngine.ids();
            case FxBindings.ENTITY, FxBindings.BOSS -> {
                List<String> out = new ArrayList<>();
                for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                    if (id.getNamespace().equals(com.arcadia.dungeon.ArcadiaDungeon.MOD_ID)) {
                        out.add(id.toString());
                    }
                }
                out.sort(null);
                // Ennemis génériques : custom:<id>.
                for (var custom : com.arcadia.dungeon.client.hub.AdminCustomEnemiesView.known()) {
                    out.add(com.arcadia.dungeon.core.fx.FxAction.CUSTOM + custom.id);
                }
                if (kind.equals(FxBindings.ENTITY)) {
                    out.add("minecraft:player");
                }
                yield out;
            }
            case FxBindings.TRAP -> FxBindings.traps();
            case FxBindings.CHEST -> FxBindings.chests();
            case FxBindings.DECOR -> Arrays.asList(DecorState.KINDS);
            default -> List.of();
        };
    }

    /** Moments proposés pour une sorte (phases « any », 0 à 4 pour un effet codé). */
    public static List<String> events(String kind) {
        return switch (kind) {
            case FxBindings.EFFECT -> List.of("any", "0", "1", "2", "3", "4");
            case FxBindings.ENTITY -> FxBindings.ENTITY_EVENTS;
            case FxBindings.TRAP -> FxBindings.TRAP_EVENTS;
            case FxBindings.CHEST -> FxBindings.CHEST_EVENTS;
            case FxBindings.BOSS -> FxBindings.BOSS_EVENTS;
            default -> FxBindings.DECOR_EVENTS;
        };
    }

    /** Liaisons en JSON : la table, l'effet ouvert, les crochets et attaches proposés. */
    public static JsonObject state(String openEffect) {
        JsonObject out = new JsonObject();
        JsonArray list = new JsonArray();
        List<FxBinding> all = table().all();
        for (int i = 0; i < all.size(); i++) {
            FxBinding b = all.get(i);
            JsonObject o = new JsonObject();
            o.addProperty("index", i);
            o.addProperty("hook", b.hook());
            o.addProperty("fx", b.fx());
            o.addProperty("mode", b.replace() ? "replace" : "add");
            o.addProperty("at", b.at());
            o.addProperty("follow", b.follow());
            if (b.hasState()) {
                o.addProperty("state", b.state());
                o.addProperty("state_ticks", b.stateTicks());
                o.addProperty("freeze_ticks", b.freezeTicks());
            }
            o.addProperty("known", FxLibrary.get(b.fx()) != null);
            list.add(o);
        }
        out.add("bindings", list);
        out.addProperty("open_effect", openEffect);
        out.addProperty("sending", FxPublish.sending());
        JsonObject hooks = new JsonObject();
        for (String kind : FxBindings.KINDS) {
            JsonObject k = new JsonObject();
            JsonArray subjects = new JsonArray();
            subjects(kind).forEach(subjects::add);
            JsonArray events = new JsonArray();
            events(kind).forEach(events::add);
            k.add("subjects", subjects);
            k.add("events", events);
            hooks.add(kind, k);
        }
        out.add("hooks", hooks);
        JsonArray anchors = new JsonArray();
        FxBindings.ANCHORS.forEach(anchors::add);
        anchors.add("bone:<name>");
        out.add("anchors", anchors);
        out.addProperty("clip_event", "fx:<id>[@<anchor>] (animation clips play data effects directly)");
        return out;
    }

    /** Suivi par défaut : tout sauf la cible (une aura, une arme, une tête accompagnent leur porteur). */
    public static boolean follows(String at) {
        return !FxBindings.TARGET.equals(at);
    }

    // ---------------------------------------------------------------- écran

    boolean action(String id) {
        switch (id) {
            case "fx.bind.add" -> start();
            case "fx.bind.list" -> list();
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Assistant : sorte, sujet, moment, mode (effet codé), attache ; l'effet ouvert est lié. */
    private void start() {
        String effect = fx.draft().id;
        if (!FxLibrary.published(effect) && !FxEffectLimits.BUILTIN.contains(effect)) {
            s.say("fx.bind.unpublished", AtelierTheme.WARNING, effect);
        }
        pick("fx.bind.kind", FxBindings.KINDS, "fx.bind.kind.", kind -> {
            List<String> subjects = subjects(kind);
            if (subjects.isEmpty()) {
                s.say("fx.bind.none", AtelierTheme.WARNING);
                return;
            }
            s.popup("fx.bind.subject", subjects, subject -> pick("fx.bind.event", events(kind),
                    kind.equals(FxBindings.EFFECT) ? "fx.bind.phase." : "fx.bind.event.", event -> {
                        String hook = FxBindings.hook(kind, subject, event.equals("any") ? "" : event);
                        if (kind.equals(FxBindings.EFFECT) || kind.equals(FxBindings.BOSS)) {
                            pick("fx.bind.mode", List.of("add", "replace"), "fx.bind.mode.",
                                    mode -> anchor(hook, effect, mode.equals("replace")));
                        } else {
                            anchor(hook, effect, false);
                        }
                    }));
        });
    }

    private void anchor(String hook, String effect, boolean replace) {
        List<String> anchors = new ArrayList<>(FxBindings.ANCHORS);
        anchors.add("bone");
        pick("fx.bind.at", anchors, "fx.bind.at.", at -> {
            if (at.equals("bone")) {
                s.ask("fx.bind.bone", bone -> state(new FxBinding(hook, effect, replace, FxBindings.BONE + bone,
                        true)));
            } else {
                state(new FxBinding(hook, effect, replace, at, follows(at)));
            }
        });
    }

    /**
     * Liaison {@code boss:} : propose en plus un état joué par le boss ({@code state}, {@code state_ticks},
     * {@code freeze_ticks}) ; les autres sortes passent tout droit.
     */
    private void state(FxBinding b) {
        if (!FxBindings.BOSS.equals(FxBindings.kindOf(b.hook()))) {
            done(b);
            return;
        }
        pick("fx.bind.state", List.of("none", "state"), "fx.bind.state.", choice -> {
            if (choice.equals("none")) {
                done(b);
                return;
            }
            s.ask("fx.bind.state_name", name -> s.ask("fx.bind.state_ticks", ticks -> s.ask("fx.bind.freeze_ticks",
                    freeze -> done(new FxBinding(b.hook(), b.fx(), b.replace(), b.at(), b.follow(), name.strip(),
                            ticks(ticks, FxBinding.DEFAULT_STATE_TICKS), ticks(freeze, 0))))));
        });
    }

    /** Durée saisie en ticks, ou la valeur par défaut si ce n'est pas un nombre (la table bornera). */
    static int ticks(String text, int fallback) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void done(FxBinding binding) {
        String problem = add(binding);
        if (problem.isEmpty()) {
            s.say("fx.bind.added", AtelierTheme.SUCCESS, binding.fx(), binding.hook());
        } else {
            s.status(problem, AtelierTheme.DANGER);
        }
    }

    /** Liste des liaisons (celles de l'effet ouvert d'abord) ; un choix propose le retrait. */
    private void list() {
        List<FxBinding> all = table().all();
        if (all.isEmpty()) {
            s.say("fx.bind.empty", AtelierTheme.TEXT_DIM);
            return;
        }
        String open = fx.draft().id;
        List<Integer> order = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).fx().equals(open) == (pass == 0)) {
                    order.add(i);
                }
            }
        }
        List<String> labels = new ArrayList<>();
        for (int i : order) {
            FxBinding b = all.get(i);
            labels.add((labels.size() + 1) + ". " + b.fx() + " ← " + b.hook() + " · " + s.t("fx.bind.mode."
                    + (b.replace() ? "replace" : "add")) + " · " + b.at());
        }
        s.popup("fx.bind.list", labels, label -> {
            int index = order.get(labels.indexOf(label));
            FxBinding b = all.get(index);
            s.over.confirm(Component.translatable(AtelierScreen.K + "fx.bind.confirm_remove", b.fx(), b.hook())
                    .getString(), s.t("delete"), () -> {
                        String problem = remove(index);
                        if (problem.isEmpty()) {
                            s.say("fx.bind.removed", AtelierTheme.TEXT_DIM, b.fx(), b.hook());
                        } else {
                            s.status(problem, AtelierTheme.DANGER);
                        }
                    });
        });
    }

    /** Liste traduite : chaque valeur a son libellé {@code prefix + valeur}. */
    private void pick(String title, List<String> values, String prefix, java.util.function.Consumer<String> then) {
        List<String> labels = values.stream().map(v -> s.t(prefix + v)).toList();
        s.popup(title, labels, label -> then.accept(values.get(labels.indexOf(label))));
    }
}
