package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gestes du compositeur d'actions (lot FX3, éditeur) sur une {@link FxAction} immuable : modèles de départ, pistes,
 * ajout, retrait, déplacement, réglage d'un champ, liaisons. Chaque geste rend une action neuve qui respecte déjà les
 * bornes de {@link FxActionJson} (nombres ramenés dans leurs bornes, temps dans la durée, coups liés recalés) ; un
 * texte refusé lève {@link IllegalArgumentException} avec un refus codé. Fonctions pures, testées
 * ({@code FxActionEditTest}) : l'écran et les outils MCP passent par ici.
 */
public final class FxActionEdit {

    public static final String ANIMS = "anims", EFFECTS = "effects", SOUNDS = "sounds", ANNOUNCES = "announces",
            HITS = "hits";
    /** Pistes de la ligne de temps, dans l'ordre affiché. */
    public static final List<String> TRACKS = List.of(ANIMS, EFFECTS, SOUNDS, ANNOUNCES, HITS);
    /**
     * Modèles de départ (noms neutres) : vide, coup en cône, frappe en cercle, rayon en ligne, tir, puis les attaques
     * prêtes de {@link FxActionReady}.
     */
    public static final List<String> TEMPLATES = List.of("empty", "slash", "slam", "beam", "shot", "ground_slam",
            "cone_breath", "bolt_volley", "line_thrust", "bolt_rain", "cross");
    /** Champs réglables par piste. */
    public static final List<String> ANIM_FIELDS = List.of("t", "state");
    public static final List<String> CUE_FIELDS = List.of("t", "fx", "at", "hit");
    public static final List<String> SOUND_FIELDS = List.of("t", "sound", "volume", "pitch");
    public static final List<String> HIT_FIELDS = List.of("t", "form", "range", "width", "angle", "offset", "amount",
            "scale", "knock", "speed", "yaw", "both_ways");
    /** Valeurs par défaut des entrées neuves : effets livrés (connus de tout serveur) et sons du mod. */
    public static final String DEFAULT_FX = "rune_burst", DEFAULT_ANNOUNCE = "magic_circle",
            DEFAULT_SOUND = "arcadia_dungeon:sword_swing", DEFAULT_STATE = "attack1";

    private FxActionEdit() {}

    // ---------------------------------------------------------------- modèles

    /** Action de départ {@code name} (voir {@link #TEMPLATES}) ; inconnu : vide. */
    public static FxAction template(String name, String label) {
        String l = label == null ? "" : label;
        FxAction ready = name == null ? null : FxActionReady.of(name, l);
        if (ready != null) {
            return ready;
        }
        return switch (name == null ? "" : name) {
            case "slash" -> new FxAction(l, 20, List.of(new FxAction.Anim(0, DEFAULT_STATE)),
                    List.of(new FxAction.Cue(10, DEFAULT_FX, FxAction.AT_HIT, 0)),
                    List.of(new FxAction.Sound(9, DEFAULT_SOUND, 1, 1)),
                    List.of(new FxAction.Cue(0, DEFAULT_ANNOUNCE, FxAction.AT_CASTER, 0)),
                    List.of(hit(10, FxAction.Form.CONE, 3.5f, 1, 90, 0, 5, 0.4f, 1)), List.of());
            case "slam" -> new FxAction(l, 30, List.of(new FxAction.Anim(0, "attack2")),
                    List.of(new FxAction.Cue(16, DEFAULT_FX, FxAction.AT_HIT, 0)),
                    List.of(new FxAction.Sound(0, "arcadia_dungeon:telegraph", 1, 1),
                            new FxAction.Sound(16, "arcadia_dungeon:guardian_slam", 1, 1)),
                    List.of(new FxAction.Cue(0, DEFAULT_ANNOUNCE, FxAction.AT_HIT, 0)),
                    List.of(hit(16, FxAction.Form.CIRCLE, 3, 1, 60, 1.5f, 6, 0.8f, 1)), List.of());
            case "beam" -> new FxAction(l, 30, List.of(new FxAction.Anim(0, "cast")),
                    List.of(new FxAction.Cue(12, "storm_pillar", FxAction.AT_CASTER, 0)),
                    List.of(new FxAction.Sound(12, "arcadia_dungeon:mage_impact", 1, 1)),
                    List.of(new FxAction.Cue(0, DEFAULT_ANNOUNCE, FxAction.AT_CASTER, 0)),
                    List.of(hit(12, FxAction.Form.LINE, 8, 1.2f, 60, 0, 5, 0.3f, 1)), List.of());
            case "shot" -> new FxAction(l, 20, List.of(new FxAction.Anim(0, DEFAULT_STATE)),
                    List.of(new FxAction.Cue(8, DEFAULT_FX, FxAction.AT_CASTER, -1)),
                    List.of(new FxAction.Sound(8, "arcadia_dungeon:hunter_shot", 1, 1)), List.of(),
                    List.of(hit(8, FxAction.Form.PROJECTILE, 12, 0.5f, 60, 0, 4, 0.2f, 1.2f)), List.of());
            default -> new FxAction(l, 20, List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        };
    }

    private static FxAction.Hit hit(int t, FxAction.Form form, float range, float width, float angle, float offset,
                                    float amount, float knock, float speed) {
        return new FxAction.Hit(t, form, range, width, angle, offset, amount, false, knock, speed);
    }

    // ---------------------------------------------------------------- lecture

    /** Nombre d'entrées d'une piste ({@code binds} compris). */
    public static int count(FxAction a, String track) {
        return switch (track) {
            case ANIMS -> a.anims().size();
            case EFFECTS -> a.effects().size();
            case SOUNDS -> a.sounds().size();
            case ANNOUNCES -> a.announces().size();
            case HITS -> a.hits().size();
            case "binds" -> a.binds().size();
            default -> 0;
        };
    }

    /** Temps de l'entrée {@code i} d'une piste, -1 si elle n'existe pas. */
    public static int time(FxAction a, String track, int i) {
        if (i < 0 || i >= count(a, track)) {
            return -1;
        }
        return switch (track) {
            case ANIMS -> a.anims().get(i).t();
            case EFFECTS -> a.effects().get(i).t();
            case SOUNDS -> a.sounds().get(i).t();
            case ANNOUNCES -> a.announces().get(i).t();
            case HITS -> a.hits().get(i).t();
            default -> -1;
        };
    }

    /** Entrées au plus d'une piste. */
    public static int max(String track) {
        return track.equals(HITS) ? FxAction.MAX_HITS : track.equals("binds") ? FxAction.MAX_BINDS
                : FxAction.MAX_CUES;
    }

    // ---------------------------------------------------------------- action

    public static FxAction label(FxAction a, String label) {
        String l = label == null ? "" : label.strip();
        if (l.length() > FxEffectLimits.MAX_LABEL) {
            l = l.substring(0, FxEffectLimits.MAX_LABEL);
        }
        return new FxAction(l, a.length(), a.anims(), a.effects(), a.sounds(), a.announces(), a.hits(), a.binds());
    }

    /** Durée (bornée de 1 à {@link FxAction#MAX_LENGTH}) ; les entrées au-delà reviennent au dernier tick. */
    public static FxAction length(FxAction a, int length) {
        int n = Math.max(1, Math.min(FxAction.MAX_LENGTH, length));
        List<FxAction.Anim> anims = new ArrayList<>();
        a.anims().forEach(x -> anims.add(new FxAction.Anim(Math.min(x.t(), n - 1), x.state())));
        List<FxAction.Sound> sounds = new ArrayList<>();
        a.sounds().forEach(x -> sounds.add(new FxAction.Sound(Math.min(x.t(), n - 1), x.sound(), x.volume(),
                x.pitch())));
        List<FxAction.Hit> hits = new ArrayList<>();
        a.hits().forEach(x -> hits.add(withT(x, Math.min(x.t(), n - 1))));
        return new FxAction(a.label(), n, anims, cues(a.effects(), n), sounds, cues(a.announces(), n), hits,
                a.binds());
    }

    private static List<FxAction.Cue> cues(List<FxAction.Cue> in, int n) {
        List<FxAction.Cue> out = new ArrayList<>();
        in.forEach(c -> out.add(new FxAction.Cue(Math.min(c.t(), n - 1), c.fx(), c.at(), c.hit())));
        return out;
    }

    private static FxAction.Hit withT(FxAction.Hit h, int t) {
        return new FxAction.Hit(t, h.form(), h.range(), h.width(), h.angle(), h.offset(), h.amount(), h.scaled(),
                h.knock(), h.speed(), h.yaw(), h.bothWays());
    }

    // ---------------------------------------------------------------- entrées

    /**
     * Ajoute une entrée par défaut à la piste au temps {@code t} (ramené dans la durée) ; piste pleine ou inconnue :
     * refus codé. Une annonce neuve se lie au premier coup s'il y en a un.
     */
    public static FxAction add(FxAction a, String track, int t) {
        if (!TRACKS.contains(track)) {
            throw new IllegalArgumentException(Problem.of("fx_action_edit", track));
        }
        if (count(a, track) >= max(track)) {
            throw new IllegalArgumentException(Problem.of("fx_action_many", track, max(track)));
        }
        int at = Math.max(0, Math.min(a.length() - 1, t));
        Lists l = new Lists(a);
        switch (track) {
            case ANIMS -> l.anims.add(new FxAction.Anim(at, DEFAULT_STATE));
            case EFFECTS -> l.effects.add(new FxAction.Cue(at, DEFAULT_FX, FxAction.AT_CASTER, -1));
            case SOUNDS -> l.sounds.add(new FxAction.Sound(at, DEFAULT_SOUND, 1, 1));
            case ANNOUNCES -> l.announces.add(new FxAction.Cue(at, DEFAULT_ANNOUNCE,
                    a.hits().isEmpty() ? FxAction.AT_CASTER : FxAction.AT_HIT, a.hits().isEmpty() ? -1 : 0));
            default -> l.hits.add(hit(at, FxAction.Form.CIRCLE, 3, 1, 60, 0, 4, 0, 1));
        }
        return l.build(a);
    }

    /** Retire l'entrée {@code i} ; retirer un coup délie les effets et annonces qui le visaient. */
    public static FxAction remove(FxAction a, String track, int i) {
        if (i < 0 || i >= count(a, track)) {
            return a;
        }
        Lists l = new Lists(a);
        switch (track) {
            case ANIMS -> l.anims.remove(i);
            case EFFECTS -> l.effects.remove(i);
            case SOUNDS -> l.sounds.remove(i);
            case ANNOUNCES -> l.announces.remove(i);
            case HITS -> {
                l.hits.remove(i);
                l.effects.replaceAll(c -> unlink(c, i));
                l.announces.replaceAll(c -> unlink(c, i));
            }
            case "binds" -> l.binds.remove(i);
            default -> {
                return a;
            }
        }
        return l.build(a);
    }

    private static FxAction.Cue unlink(FxAction.Cue c, int removed) {
        if (c.hit() == removed) {
            return new FxAction.Cue(c.t(), c.fx(), FxAction.AT_CASTER, -1);
        }
        return c.hit() > removed ? new FxAction.Cue(c.t(), c.fx(), c.at(), c.hit() - 1) : c;
    }

    /** Déplace l'entrée {@code i} au temps {@code t} (ramené dans la durée). */
    public static FxAction move(FxAction a, String track, int i, int t) {
        return i < 0 || i >= count(a, track) ? a : set(a, track, i, "t", String.valueOf(t));
    }

    /**
     * Règle le champ {@code field} de l'entrée {@code i} de la piste ; nombres ramenés dans leurs bornes, textes
     * vérifiés (refus codé sinon). Un projectile trop lent pour sa portée est accéléré juste assez.
     */
    public static FxAction set(FxAction a, String track, int i, String field, String value) {
        if (i < 0 || i >= count(a, track) || field == null || value == null) {
            throw new IllegalArgumentException(Problem.of("fx_action_edit", track + "[" + i + "]"));
        }
        Lists l = new Lists(a);
        switch (track) {
            case ANIMS -> l.anims.set(i, anim(a.anims().get(i), field, value, a.length()));
            case EFFECTS -> l.effects.set(i, cue(a.effects().get(i), field, value, a));
            case ANNOUNCES -> l.announces.set(i, cue(a.announces().get(i), field, value, a));
            case SOUNDS -> l.sounds.set(i, sound(a.sounds().get(i), field, value, a.length()));
            case HITS -> l.hits.set(i, hit(a.hits().get(i), field, value, a.length()));
            default -> throw new IllegalArgumentException(Problem.of("fx_action_edit", track));
        }
        // Un coup réglé garde l'annonce qui l'épousait (lot FX4).
        return track.equals(HITS) ? FxActionAnnounce.follow(a, l.build(a), i) : l.build(a);
    }

    private static FxAction.Anim anim(FxAction.Anim x, String field, String value, int n) {
        return switch (field) {
            case "t" -> new FxAction.Anim(tick(value, n), x.state());
            case "state" -> {
                String s = value.strip().toLowerCase(Locale.ROOT);
                if (s.length() > FxAction.MAX_STATE || !FxAction.word(s, false)) {
                    throw new IllegalArgumentException(Problem.of("fx_action_state", FxAction.MAX_STATE));
                }
                yield new FxAction.Anim(x.t(), s);
            }
            default -> throw new IllegalArgumentException(Problem.of("fx_action_edit", field));
        };
    }

    private static FxAction.Cue cue(FxAction.Cue c, String field, String value, FxAction a) {
        return switch (field) {
            case "t" -> new FxAction.Cue(tick(value, a.length()), c.fx(), c.at(), c.hit());
            case "fx" -> {
                String id = value.strip();
                if (!FxEffectLimits.validId(id)) {
                    throw new IllegalArgumentException(Problem.of("fx_id", FxEffectLimits.MAX_ID));
                }
                yield new FxAction.Cue(c.t(), id, c.at(), c.hit());
            }
            case "at" -> {
                if (!FxAction.ATS.contains(value)) {
                    throw new IllegalArgumentException(Problem.of("fx_action_at", String.join(", ", FxAction.ATS)));
                }
                boolean onHit = value.equals(FxAction.AT_HIT);
                if (onHit && a.hits().isEmpty()) {
                    throw new IllegalArgumentException(Problem.of("fx_action_hit", 0));
                }
                yield new FxAction.Cue(c.t(), c.fx(), value, onHit && c.hit() < 0 ? 0 : c.hit());
            }
            case "hit" -> {
                int h = Math.max(-1, Math.min(a.hits().size() - 1, (int) number(value)));
                yield new FxAction.Cue(c.t(), c.fx(), h < 0 ? FxAction.AT_CASTER : c.at(), h);
            }
            default -> throw new IllegalArgumentException(Problem.of("fx_action_edit", field));
        };
    }

    private static FxAction.Sound sound(FxAction.Sound x, String field, String value, int n) {
        return switch (field) {
            case "t" -> new FxAction.Sound(tick(value, n), x.sound(), x.volume(), x.pitch());
            case "sound" -> {
                String id = value.strip();
                if (!FxEffectLimits.sound(id)) {
                    throw new IllegalArgumentException(Problem.of("fx_action_sound",
                            id.length() > 40 ? id.substring(0, 40) : id));
                }
                yield new FxAction.Sound(x.t(), id, x.volume(), x.pitch());
            }
            case "volume" -> new FxAction.Sound(x.t(), x.sound(), clamp(value, 0, 2), x.pitch());
            case "pitch" -> new FxAction.Sound(x.t(), x.sound(), x.volume(), clamp(value, 0.5f, 2));
            default -> throw new IllegalArgumentException(Problem.of("fx_action_edit", field));
        };
    }

    private static FxAction.Hit hit(FxAction.Hit h, String field, String value, int n) {
        int t = h.t();
        FxAction.Form form = h.form();
        float range = h.range(), width = h.width(), angle = h.angle(), offset = h.offset(), amount = h.amount();
        float knock = h.knock(), speed = h.speed();
        float yaw = h.yaw();
        boolean scaled = h.scaled(), bothWays = h.bothWays();
        switch (field) {
            case "t" -> t = tick(value, n);
            case "form" -> {
                form = FxAction.Form.of(value.strip().toLowerCase(Locale.ROOT));
                if (form == null) {
                    throw new IllegalArgumentException(Problem.of("fx_action_form"));
                }
            }
            case "range" -> range = clamp(value, 0.5f, FxAction.MAX_RANGE);
            case "width" -> width = clamp(value, 0.25f, FxAction.MAX_WIDTH);
            case "angle" -> angle = clamp(value, FxAction.MIN_ANGLE, FxAction.MAX_ANGLE);
            case "offset" -> offset = clamp(value, 0, FxAction.MAX_OFFSET);
            case "amount" -> amount = clamp(value, 0, FxAction.MAX_AMOUNT);
            case "knock" -> knock = clamp(value, 0, FxAction.MAX_KNOCK);
            case "speed" -> speed = clamp(value, FxAction.MIN_SPEED, FxAction.MAX_SPEED);
            case "yaw" -> yaw = clamp(value, -FxAction.MAX_YAW, FxAction.MAX_YAW);
            case "both_ways" -> bothWays = value.equals("true") || value.equals("1");
            case "scale" -> {
                if (!value.equals("flat") && !value.equals("attack")) {
                    throw new IllegalArgumentException(Problem.of("fx_action_scale"));
                }
                scaled = value.equals("attack");
            }
            default -> throw new IllegalArgumentException(Problem.of("fx_action_edit", field));
        }
        if (form == FxAction.Form.PROJECTILE && Math.ceil(range / speed) > FxAction.MAX_FLIGHT) {
            speed = Math.min(FxAction.MAX_SPEED, (float) Math.ceil(range / FxAction.MAX_FLIGHT * 100) / 100);
        }
        return new FxAction.Hit(t, form, range, width, angle, offset, amount, scaled, knock, speed, yaw, bothWays);
    }

    // ---------------------------------------------------------------- liaisons

    /** Ajoute ou change la liaison {@code hook} (mode remplacement ou ajout) ; refus codé si invalide ou pleine. */
    public static FxAction bind(FxAction a, String hook, boolean replace) {
        if (!FxAction.validHook(hook)) {
            throw new IllegalArgumentException(Problem.of("fx_action_hook", hook == null ? "" : hook.length() > 40
                    ? hook.substring(0, 40) : hook));
        }
        Lists l = new Lists(a);
        for (int i = 0; i < l.binds.size(); i++) {
            if (l.binds.get(i).hook().equals(hook)) {
                l.binds.set(i, new FxAction.Bind(hook, replace));
                return l.build(a);
            }
        }
        if (l.binds.size() >= FxAction.MAX_BINDS) {
            throw new IllegalArgumentException(Problem.of("fx_action_many", "binds", FxAction.MAX_BINDS));
        }
        l.binds.add(new FxAction.Bind(hook, replace));
        return l.build(a);
    }

    // ---------------------------------------------------------------- outils

    private static int tick(String value, int n) {
        return (int) Math.max(0, Math.min(n - 1, Math.round(number(value))));
    }

    private static float clamp(String value, float lo, float hi) {
        double v = number(value);
        return (float) Math.max(lo, Math.min(hi, v));
    }

    private static double number(String value) {
        double v;
        try {
            v = Double.parseDouble(value.strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(Problem.of("fx_action_number", value.length() > 20
                    ? value.substring(0, 20) : value));
        }
        if (!Double.isFinite(v)) {
            throw new IllegalArgumentException(Problem.of("fx_action_number", value));
        }
        return v;
    }

    /** Listes modifiables d'une action, reconstruite d'un coup. */
    private static final class Lists {
        final List<FxAction.Anim> anims;
        final List<FxAction.Cue> effects;
        final List<FxAction.Sound> sounds;
        final List<FxAction.Cue> announces;
        final List<FxAction.Hit> hits;
        final List<FxAction.Bind> binds;

        Lists(FxAction a) {
            anims = new ArrayList<>(a.anims());
            effects = new ArrayList<>(a.effects());
            sounds = new ArrayList<>(a.sounds());
            announces = new ArrayList<>(a.announces());
            hits = new ArrayList<>(a.hits());
            binds = new ArrayList<>(a.binds());
        }

        FxAction build(FxAction a) {
            return new FxAction(a.label(), a.length(), anims, effects, sounds, announces, hits, binds);
        }
    }
}
