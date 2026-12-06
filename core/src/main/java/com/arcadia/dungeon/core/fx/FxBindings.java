package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Table des liaisons d'effets en données : quel effet jouer, où et comment, quand un crochet du jeu se produit.
 * Publiée par le staff comme un effet, sous l'identifiant réservé {@value FxEffectLimits#BINDINGS} (même paquets,
 * même permission, même manifeste, même historique). Crochets ({@code <sorte>:<sujet>[@<moment>]}) :
 * <ul>
 * <li>{@code effect:<effet codé>[@<phase>]} : un effet codé joué par le serveur (compétences, boss, ennemis,
 * tourelle, familier, coffres, personnages) ; sans phase, toutes ; {@code replace} permis ;</li>
 * <li>{@code entity:<type d'entité>[@death]} : sans moment, aura permanente autour de l'entité (ennemi, boss,
 * personnage, familier, tourelle, mannequin) ; {@code death} : à sa chute ;</li>
 * <li>{@code trap:<piège>[@telegraph|@active|@disarmed]} : sans moment, aura tant que le piège est armé ;</li>
 * <li>{@code chest:<allure>[@open]} : sans moment, aura tant que le coffre est fermé ; {@code open} : à l'ouverture ;</li>
 * <li>{@code decor:<sorte>} : aura permanente d'un décor ({@code chain}, {@code banner}, {@code embers}...).</li>
 * </ul>
 * Les clips d'animation n'ont pas besoin de liaison : leur événement {@code fx:<id>[@<attache>]} joue l'effet
 * directement ({@code AnimEvents}). Format détaillé : {@code docs/EFFETS.md}. Immuable.
 */
public final class FxBindings {

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX = 256;
    /** Liaisons au plus sur un même crochet. */
    public static final int MAX_PER_HOOK = 4;
    public static final int MAX_HOOK = 96;
    public static final int MAX_BONE = 32;

    public static final String EFFECT = "effect";
    public static final String ENTITY = "entity";
    public static final String TRAP = "trap";
    public static final String CHEST = "chest";
    public static final String DECOR = "decor";
    /**
     * Moments d'un boss précis : {@code boss:<type d'entité>@spawn|phase<N>|death|aura}. Passe avant la liaison
     * générale {@code effect:} des effets codés du boss, et seule elle peut faire jouer un état ({@link FxBinding}).
     */
    public static final String BOSS = "boss";
    public static final List<String> KINDS = List.of(EFFECT, ENTITY, TRAP, CHEST, DECOR, BOSS);
    public static final String BOSS_SPAWN = "spawn";
    public static final String BOSS_DEATH = "death";
    public static final String BOSS_PHASE = "phase";
    /** Moments proposés d'un boss (les phases vont de {@code phase0} à {@code phase}{@value #MAX_PHASE}). */
    public static final List<String> BOSS_EVENTS = List.of("aura", BOSS_SPAWN, "phase2", BOSS_DEATH);

    /** Moment « aura » : permanent, écrit sans {@code @}. */
    public static final String AURA = "aura";
    public static final List<String> ENTITY_EVENTS = List.of(AURA, "death");
    public static final List<String> TRAP_EVENTS = List.of(AURA, "telegraph", "active", "disarmed");
    public static final List<String> CHEST_EVENTS = List.of(AURA, "open");
    public static final List<String> DECOR_EVENTS = List.of(AURA);
    public static final int MAX_PHASE = 15;

    public static final String TARGET = "target";
    public static final String FEET = "feet";
    public static final String HEAD = "head";
    public static final String WEAPON = "weapon";
    public static final String BONE = "bone:";
    public static final List<String> ANCHORS = List.of(TARGET, FEET, HEAD, WEAPON);

    public static final FxBindings EMPTY = new FxBindings(List.of());

    private final List<FxBinding> all;
    private final Map<String, List<FxBinding>> byHook = new HashMap<>();
    private final boolean[] kinds = new boolean[KINDS.size()];

    public FxBindings(List<FxBinding> bindings) {
        this.all = List.copyOf(bindings);
        for (FxBinding binding : all) {
            byHook.computeIfAbsent(binding.hook(), key -> new ArrayList<>(2)).add(binding);
            int kind = KINDS.indexOf(kindOf(binding.hook()));
            if (kind >= 0) {
                kinds[kind] = true;
            }
        }
    }

    public List<FxBinding> all() {
        return all;
    }

    public boolean isEmpty() {
        return all.isEmpty();
    }

    /** Liaisons de ce crochet exact (liste vide si aucune). */
    public List<FxBinding> forHook(String hook) {
        return byHook.getOrDefault(hook, List.of());
    }

    /** Vrai si au moins une liaison porte sur cette sorte de crochet (le client s'épargne sinon toute recherche). */
    public boolean uses(String kind) {
        int i = KINDS.indexOf(kind);
        return i >= 0 && kinds[i];
    }

    /** Liaisons utilisant cet effet en données. */
    public List<FxBinding> usingEffect(String fx) {
        List<FxBinding> out = new ArrayList<>();
        for (FxBinding binding : all) {
            if (binding.fx().equals(fx)) {
                out.add(binding);
            }
        }
        return out;
    }

    /** Nouvelle table avec cette liaison en plus ; refus codé si elle est invalide, en double ou de trop. */
    public FxBindings with(FxBinding binding) {
        String problem = binding.problem();
        if (!problem.isEmpty()) {
            throw new DataException(problem);
        }
        if (all.size() >= MAX) {
            throw new DataException(Problem.of("fx_bind_many", MAX));
        }
        List<FxBinding> same = forHook(binding.hook());
        if (same.size() >= MAX_PER_HOOK) {
            throw new DataException(Problem.of("fx_bind_hook_full", binding.hook(), MAX_PER_HOOK));
        }
        for (FxBinding other : same) {
            if (other.fx().equals(binding.fx())) {
                throw new DataException(Problem.of("fx_bind_twice", binding.fx(), binding.hook()));
            }
        }
        List<FxBinding> out = new ArrayList<>(all);
        out.add(binding);
        return new FxBindings(out);
    }

    /** Nouvelle table sans la liaison d'indice {@code index} (inchangée hors bornes). */
    public FxBindings without(int index) {
        if (index < 0 || index >= all.size()) {
            return this;
        }
        List<FxBinding> out = new ArrayList<>(all);
        out.remove(index);
        return new FxBindings(out);
    }

    // ---------------------------------------------------------------- crochets

    /** Crochet canonique : {@code <sorte>:<sujet>}, suivi de {@code @<moment>} sauf pour l'aura ou « toutes phases ». */
    public static String hook(String kind, String subject, String event) {
        boolean plain = event == null || event.isEmpty() || AURA.equals(event);
        return kind + ":" + subject + (plain ? "" : "@" + event);
    }

    /** Crochet d'un effet codé, toutes phases ({@code phase} < 0) ou une seule. */
    public static String effectHook(String effectId, int phase) {
        return hook(EFFECT, effectId, phase < 0 ? "" : Integer.toString(phase));
    }

    /** Crochet d'un moment de ce boss ({@code type} : clé du type d'entité). */
    public static String bossHook(String type, String event) {
        return hook(BOSS, type, event);
    }

    /**
     * Moment de boss correspondant à un effet codé du boss ({@code boss_spawn}, {@code boss_phase_two},
     * {@code boss_death}), chaîne vide pour tout autre effet. L'identifiant peut porter son espace de noms.
     */
    public static String bossEvent(String effectId) {
        String id = effectId == null ? "" : effectId.substring(effectId.indexOf(':') + 1);
        return switch (id) {
            case BossTimelines.SPAWN -> BOSS_SPAWN;
            case BossTimelines.PHASE_TWO -> BOSS_PHASE + 2;
            case BossTimelines.DEATH -> BOSS_DEATH;
            default -> "";
        };
    }

    /** Moment de boss permis : vide (aura), {@code aura}, {@code spawn}, {@code death} ou {@code phase<N>}. */
    static boolean bossEventOk(String event) {
        if (event.isEmpty() || AURA.equals(event) || BOSS_SPAWN.equals(event) || BOSS_DEATH.equals(event)) {
            return true;
        }
        return event.startsWith(BOSS_PHASE) && phase(event.substring(BOSS_PHASE.length())) >= 0;
    }

    /** Sorte du crochet ({@code effect}, {@code entity}...), chaîne vide s'il n'en a pas. */
    public static String kindOf(String hook) {
        int colon = hook == null ? -1 : hook.indexOf(':');
        return colon < 0 ? "" : hook.substring(0, colon);
    }

    /** Refus d'un crochet, ou chaîne vide. */
    public static String hookProblem(String hook) {
        if (hook == null || hook.isEmpty() || hook.length() > MAX_HOOK) {
            return Problem.of("fx_bind_hook", hook == null ? "" : clip(hook));
        }
        String kind = kindOf(hook);
        String rest = hook.substring(kind.length() + 1);
        int at = rest.lastIndexOf('@');
        String subject = at < 0 ? rest : rest.substring(0, at);
        String event = at < 0 ? "" : rest.substring(at + 1);
        if (at >= 0 && event.isEmpty()) {
            return Problem.of("fx_bind_hook", clip(hook));
        }
        boolean ok = switch (kind) {
            case EFFECT -> resource(subject) && !subject.startsWith("fx:") && (event.isEmpty() || phase(event) >= 0);
            case ENTITY -> enemyKey(subject) && eventOk(ENTITY_EVENTS, event);
            case TRAP -> trap(subject) && eventOk(TRAP_EVENTS, event);
            case CHEST -> chest(subject) && eventOk(CHEST_EVENTS, event);
            case DECOR -> name(subject, 32) && eventOk(DECOR_EVENTS, event);
            case BOSS -> enemyKey(subject) && bossEventOk(event);
            default -> false;
        };
        return ok ? "" : Problem.of("fx_bind_hook", clip(hook));
    }

    /** Refus d'un point d'attache, ou chaîne vide. */
    public static String anchorProblem(String at) {
        if (ANCHORS.contains(at)) {
            return "";
        }
        if (at != null && at.startsWith(BONE) && bone(at.substring(BONE.length()))) {
            return "";
        }
        return Problem.of("fx_bind_anchor", at == null ? "" : clip(at), String.join(", ", ANCHORS) + ", bone:<os>");
    }

    /** Nom d'os permis : {@code [A-Za-z0-9_.-]}, 1 à {@value #MAX_BONE} caractères. */
    public static boolean bone(String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_BONE) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_' || c == '.'
                    || c == '-')) {
                return false;
            }
        }
        return true;
    }

    /** Phase d'un moment d'effet codé (0 à {@value #MAX_PHASE}), -1 si ce n'en est pas une. */
    public static int phase(String event) {
        if (event == null || event.isEmpty() || event.length() > 2) {
            return -1;
        }
        for (int i = 0; i < event.length(); i++) {
            if (event.charAt(i) < '0' || event.charAt(i) > '9') {
                return -1;
            }
        }
        int value = Integer.parseInt(event);
        return value <= MAX_PHASE ? value : -1;
    }

    /** Pièges connus, en minuscules. */
    public static List<String> traps() {
        List<String> out = new ArrayList<>();
        for (TrapKind kind : TrapKind.values()) {
            out.add(kind.name().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    /** Allures de coffre connues. */
    public static List<String> chests() {
        List<String> out = new ArrayList<>();
        for (ChestStyle style : ChestStyle.values()) {
            out.add(style.id());
        }
        return out;
    }

    private static boolean eventOk(List<String> events, String event) {
        return event.isEmpty() || !AURA.equals(event) && events.contains(event);
    }

    private static boolean trap(String subject) {
        return traps().contains(subject);
    }

    private static boolean chest(String subject) {
        return chests().contains(subject);
    }

    private static boolean name(String value, int max) {
        if (value.isEmpty() || value.length() > max) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_')) {
                return false;
            }
        }
        return true;
    }

    /** {@code espace:chemin} en {@code [a-z0-9_.-]} et {@code [a-z0-9_./-]}. */
    /** Clé d'ennemi : type d'entité ({@code ns:chemin}) ou ennemi générique ({@code custom:ns:chemin}). */
    static boolean enemyKey(String value) {
        return resource(value.startsWith(FxAction.CUSTOM) ? value.substring(FxAction.CUSTOM.length()) : value);
    }

    static boolean resource(String value) {
        int colon = value.indexOf(':');
        if (colon <= 0 || colon == value.length() - 1) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean common = c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '.' || c == '-';
            if (i == colon || common || i > colon && c == '/') {
                continue;
            }
            return false;
        }
        return true;
    }

    private static String clip(String value) {
        return value.length() > 48 ? value.substring(0, 48) : value;
    }

    // ---------------------------------------------------------------- JSON

    public static FxBindings parse(byte[] utf8) {
        if (utf8 == null || utf8.length == 0 || utf8.length > FxEffectLimits.MAX_JSON_BYTES) {
            throw new DataException(Problem.of("fx_size", FxEffectLimits.MAX_JSON_BYTES / 1024));
        }
        try {
            return JsonFields.document(new String(utf8, StandardCharsets.UTF_8), SCHEMA_VERSION, FxBindings::read);
        } catch (StackOverflowError e) {
            throw new DataException(Problem.of("json_unreadable_root"));
        }
    }

    /** Refus d'une table, ou chaîne vide. Sans état : peut tourner hors du thread serveur. */
    public static String check(byte[] utf8) {
        try {
            parse(utf8);
            return "";
        } catch (DataException e) {
            return e.getMessage() == null ? Problem.of("fx_invalid") : e.getMessage();
        }
    }

    private static FxBindings read(JsonFields f) {
        List<FxBinding> list = f.has("bindings") ? f.objects("bindings", FxBindings::binding) : List.of();
        if (list.size() > MAX) {
            throw f.error("bindings", Problem.of("fx_bind_many", MAX));
        }
        FxBindings table = EMPTY;
        for (int i = 0; i < list.size(); i++) {
            try {
                table = table.with(list.get(i));
            } catch (DataException e) {
                throw f.error("bindings[" + i + "]", e.getMessage());
            }
        }
        return table;
    }

    private static FxBinding binding(JsonFields f) {
        String mode = f.has("mode") ? f.string("mode") : "add";
        if (!mode.equals("add") && !mode.equals("replace")) {
            throw f.error("mode", Problem.of("fx_choice", mode, "add, replace"));
        }
        return new FxBinding(f.string("hook"), f.has("fx") ? f.string("fx") : "", mode.equals("replace"),
                f.has("at") ? f.string("at") : TARGET, f.has("follow") && f.bool("follow"),
                f.has("state") ? f.string("state") : "",
                f.has("state_ticks") ? f.integer("state_ticks")
                        : f.has("state") ? FxBinding.DEFAULT_STATE_TICKS : 0,
                f.has("freeze_ticks") ? f.integer("freeze_ticks") : 0);
    }

    public byte[] bytes() {
        return write().getBytes(StandardCharsets.UTF_8);
    }

    /** Écriture relue à l'identique par {@link #parse}. */
    public String write() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        JsonArray list = new JsonArray();
        for (FxBinding binding : all) {
            JsonObject o = new JsonObject();
            o.addProperty("hook", binding.hook());
            o.addProperty("fx", binding.fx());
            if (binding.replace()) {
                o.addProperty("mode", "replace");
            }
            o.addProperty("at", binding.at());
            if (binding.follow()) {
                o.addProperty("follow", true);
            }
            if (binding.hasState()) {
                o.addProperty("state", binding.state());
                o.addProperty("state_ticks", binding.stateTicks());
            }
            if (binding.freezeTicks() > 0) {
                o.addProperty("freeze_ticks", binding.freezeTicks());
            }
            list.add(o);
        }
        root.add("bindings", list);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root);
    }
}
