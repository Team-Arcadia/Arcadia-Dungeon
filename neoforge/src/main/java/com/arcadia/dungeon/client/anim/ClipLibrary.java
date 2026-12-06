package com.arcadia.dungeon.client.anim;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.anim.ClipNames;
import com.arcadia.dungeon.core.anim.CompiledClip;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Registre client des clips d'animation en données. Pour chaque modèle, une table d'états (repos, marche, mort,
 * touché, intro, chaque attaque) : un état est joué par le code du mod, sauf s'il existe un clip. Ordre de choix :
 * brouillon de l'Atelier (ce client seul), clip publié par le serveur, clip par défaut
 * ({@code assets/arcadia_dungeon/arcadia_anims/<modèle>/<état>.json}), sinon le code.
 *
 * <p>Les clips sont compilés à la liaison ({@link Binding}, une par modèle rendu) : à l'image, il ne reste que des
 * lectures de tableau. Tout est client ; le temps d'un clip vient des données d'entité déjà synchronisées.
 */
public final class ClipLibrary {

    public static final String IDLE = "idle";
    public static final String WALK = "walk";
    public static final String DEATH = "death";
    public static final String HURT = "hurt";
    public static final String INTRO = "intro";
    public static final int FIRST_ATTACK = 5;
    private static final String[] FIXED = {IDLE, WALK, DEATH, HURT, INTRO};
    private static final float DEG = (float) (Math.PI / 180.0);

    private static final Map<String, AnimClip> DEFAULTS = new HashMap<>();
    private static final Map<String, AnimClip> PUBLISHED = new HashMap<>();
    private static final Map<String, byte[]> PUBLISHED_JSON = new HashMap<>();
    private static final Map<String, AnimClip> DRAFTS = new HashMap<>();
    private static final Set<String> WARNED = new HashSet<>();

    /** États forcés par l'aperçu de l'Atelier pour ce qui n'est pas un ennemi (modèle → état) ; ce client seul. */
    private static final Map<String, String> FORCED = new HashMap<>();

    private ClipLibrary() {}

    /** Force (ou libère, état vide) l'état joué par tous les rendus de ce modèle chez ce client : aperçu. */
    public static void force(String model, String state) {
        if (state == null || state.isEmpty()) {
            FORCED.remove(model);
        } else {
            FORCED.put(model, state);
        }
    }

    public static String forced(String model) {
        return FORCED.getOrDefault(model, "");
    }

    /** Repos de chaque pièce, pour {@link Binding#apply}. */
    public static PartPose[] rest(ModelPart[] parts) {
        PartPose[] rest = new PartPose[parts.length];
        for (int i = 0; i < parts.length; i++) {
            rest[i] = parts[i].getInitialPose();
        }
        return rest;
    }

    private static String key(String model, String state) {
        return model + "/" + state;
    }

    /** Rang d'un état dans la table : fixes puis {@code attack1}, {@code attack2}… ; -1 si le nom n'en est pas un. */
    public static int slot(String state) {
        for (int i = 0; i < FIXED.length; i++) {
            if (FIXED[i].equals(state)) {
                return i;
            }
        }
        if (state.startsWith("attack")) {
            try {
                int n = Integer.parseInt(state.substring(6));
                return n >= 1 && n <= 16 ? FIRST_ATTACK + n - 1 : -1;
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /** Clip en vigueur pour un état ({@code null} : le code joue). */
    public static AnimClip clip(String model, String state) {
        String k = key(model, state);
        AnimClip c = DRAFTS.get(k);
        if (c == null) {
            c = PUBLISHED.get(k);
        }
        return c != null ? c : DEFAULTS.get(k);
    }

    /** D'où vient l'état : {@code draft}, {@code published}, {@code default} ou {@code code}. */
    public static String source(String model, String state) {
        String k = key(model, state);
        return DRAFTS.containsKey(k) ? "draft" : PUBLISHED.containsKey(k) ? "published"
                : DEFAULTS.containsKey(k) ? "default" : "code";
    }

    public static AnimClip published(String model, String state) {
        return PUBLISHED.get(key(model, state));
    }

    /** États d'un modèle qui ont un clip publié ou par défaut. */
    public static Set<String> states(String model) {
        Set<String> out = new TreeSet<>();
        for (Map<String, AnimClip> map : List.of(DEFAULTS, PUBLISHED)) {
            for (String k : map.keySet()) {
                if (k.startsWith(model + "/")) {
                    out.add(k.substring(model.length() + 1));
                }
            }
        }
        return out;
    }

    /**
     * Clips de base absents d'un modèle porté par un ennemi générique : {@code idle}, {@code walk}, et {@code attack}
     * si aucun état d'attaque ({@code attack_<id>} ou {@code attackN}) n'existe. Avertissement de l'Atelier.
     */
    public static List<String> missingBasics(String model) {
        Set<String> have = new HashSet<>(states(model));
        for (String k : DRAFTS.keySet()) {
            if (k.startsWith(model + "/")) {
                have.add(k.substring(model.length() + 1));
            }
        }
        List<String> out = new ArrayList<>();
        for (String s : new String[] {IDLE, WALK}) {
            if (!have.contains(s)) {
                out.add(s);
            }
        }
        if (have.stream().noneMatch(s -> s.startsWith("attack"))) {
            out.add("attack");
        }
        return out;
    }

    /**
     * Clip publié par le serveur (ou retiré : {@code json} nul ou vide). Revérifié ici ; un clip invalide est refusé
     * et l'état retombe sur le défaut ou le code.
     */
    public static boolean applyPublished(String model, String state, byte[] json) {
        String k = key(model, state);
        boolean ok = true;
        if (json == null || json.length == 0) {
            PUBLISHED.remove(k);
            PUBLISHED_JSON.remove(k);
        } else {
            try {
                if (!ModelLimits.usable(model) || !AnimJson.validState(state)) {
                    throw new DataException("modèle ou état inconnu");
                }
                PUBLISHED.put(k, AnimJson.parse(json));
                PUBLISHED_JSON.put(k, json);
            } catch (DataException e) {
                ArcadiaDungeon.LOGGER.warn("Clip {} refusé : {}", k, e.getMessage());
                PUBLISHED.remove(k);
                PUBLISHED_JSON.remove(k);
                ok = false;
            }
        }
        ClipVersions.bump(model);
        return ok;
    }

    public static void clearPublished() {
        PUBLISHED.clear();
        PUBLISHED_JSON.clear();
        DRAFTS.clear();
        ClipEvents.HEARD.clear();
        FORCED.clear();
        ClipVersions.bumpAll();
    }

    /** Brouillon de l'Atelier : joué chez ce client seul, à la place de tout le reste ({@code null} : retiré). */
    public static void draft(String model, String state, AnimClip clip) {
        if (clip == null) {
            DRAFTS.remove(key(model, state));
        } else {
            DRAFTS.put(key(model, state), clip);
        }
        ClipVersions.bump(model);
    }

    public static void clearDrafts() {
        if (!DRAFTS.isEmpty()) {
            DRAFTS.clear();
            ClipVersions.bumpAll();
        }
    }

    /** Clips par défaut du mod et des packs de ressources ; à chaque (re)chargement des ressources (écouteur). */
    public static void reload(ResourceManager manager) {
        DEFAULTS.clear();
        manager.listResources("arcadia_anims", path -> path.getPath().endsWith(".json")).forEach((location, resource) -> {
            if (!location.getNamespace().equals(ArcadiaDungeon.MOD_ID)) {
                return;
            }
            String[] parts = location.getPath().split("/");
            if (parts.length != 3) {
                return;
            }
            String state = parts[2].substring(0, parts[2].length() - 5);
            try (InputStream in = resource.open()) {
                byte[] bytes = in.readNBytes(AnimJson.MAX_JSON_BYTES + 1);
                if (ModelLimits.known(parts[1]) && AnimJson.validState(state)) {
                    DEFAULTS.put(key(parts[1], state), AnimJson.parse(bytes));
                }
            } catch (Exception e) {
                ArcadiaDungeon.LOGGER.warn("Clip par défaut {} illisible : {}", location, e.getMessage());
            }
        });
        ClipVersions.bumpAll();
    }

    /** Liaison d'un modèle rendu à ses clips ; à garder dans le modèle, refaite seule quand le registre change. */
    public static Binding bind(String model, String[] boneNames) {
        return new Binding(model, boneNames);
    }

    /** Table d'états compilée d'un modèle rendu. */
    public static final class Binding {

        public final String model;
        private final String[] names;
        private CompiledClip[] slots = new CompiledClip[FIRST_ATTACK + 4];
        /** Version vue : celle du modèle plus la commune ; un brouillon d'un autre modèle ne recompile rien ici. */
        private final int[] own;
        private int seen = -1;
        /** Clip appliqué à la dernière image (aperçu, diagnostics) ; {@code null} : le code. */
        public CompiledClip last;
        /** États libres (hors table) déjà compilés ; vidé quand un clip change. */
        private final Map<String, CompiledClip> free = new HashMap<>();

        /**
         * Clip compilé d'un état par son nom, états libres compris (mannequin de l'Atelier) ; {@code null} s'il n'a
         * pas de clip.
         */
        public CompiledClip state(String state) {
            if (seen != ClipVersions.all() + own[0]) {
                refresh();
            }
            int slot = slot(state);
            if (slot >= 0) {
                return get(slot);
            }
            if (!free.containsKey(state)) {
                free.put(state, compile(state));
            }
            return free.get(state);
        }

        /** État nommé de chaque identifiant d'attaque déjà vu (évite de reconstruire la chaîne à chaque image). */
        private final Map<String, String> attackStates = new HashMap<>();

        /**
         * Clip de l'attaque {@code attackId} de rang {@code slot} (à partir de 1) : l'état nommé {@code attack_<id>}
         * d'abord, puis l'état numéroté {@code attack<slot>} ; {@code null} : le code joue.
         */
        public CompiledClip attack(String attackId, int slot) {
            String named = attackStates.computeIfAbsent(attackId, ClipNames::attackState);
            CompiledClip clip = named.isEmpty() ? null : state(named);
            return clip != null ? clip : get(FIRST_ATTACK + slot - 1);
        }

        /** Âge brut du clip rendu par {@link #choose} (avant bouclage). */
        private float at;

        /**
         * Clip à jouer à cette image pour un rendu simple (personnage, familier, tourelle, piège, coffre) : l'état
         * forcé par l'aperçu de l'Atelier s'il y en a un (joué en boucle depuis {@code clock}), sinon le clip de
         * {@code state} à l'âge {@code age} ; {@code null} : l'animation codée joue seule.
         */
        public CompiledClip choose(String state, float age, float clock) {
            this.last = null;
            String forced = FORCED.isEmpty() ? null : FORCED.get(model);
            if (forced != null) {
                CompiledClip free = state(forced);
                if (free != null) {
                    this.at = free.end == AnimClip.ONCE ? clock % (free.length + 20F) : clock;
                    return free.end == AnimClip.ONCE && this.at > free.length ? null : free;
                }
            }
            CompiledClip clip = state(state);
            this.at = age;
            return clip == null || clip.end == AnimClip.ONCE && age > clip.length ? null : clip;
        }

        /** Vrai si le dernier choix a trouvé l'état forcé par le porteur : l'animation codée ne joue pas. */
        public boolean hosted;

        /**
         * Comme {@link #choose(String, float, float)}, avec l'état forcé synchronisé du porteur
         * ({@code model.ClipHost}) : s'il n'est pas vide et qu'un clip de ce nom existe, il est joué en boucle depuis
         * {@code clock} (pause de 20 ticks entre deux passages d'un clip joué une fois) à la place des animations
         * habituelles, et {@link #hosted} est vrai. État vide ou inconnu de ce client : choix habituel.
         */
        public CompiledClip choose(String host, String state, float age, float clock) {
            this.hosted = false;
            if (host != null && !host.isEmpty()) {
                CompiledClip free = state(host);
                if (free != null) {
                    this.last = null;
                    this.hosted = true;
                    this.at = free.end == AnimClip.ONCE ? clock % (free.length + 20F) : clock;
                    return free.end == AnimClip.ONCE && this.at > free.length ? null : free;
                }
            }
            return choose(state, age, clock);
        }

        /** Applique le clip rendu par {@link #choose} par-dessus la pose courante, puis joue ses événements. */
        public void run(CompiledClip clip, ModelPart[] parts, PartPose[] rest, Entity entity) {
            float t = clip.time(this.at);
            apply(clip, t, this.hosted ? 1F : clip.fade(this.at), parts, rest);
            if (entity != null) {
                ClipEvents.events(entity, clip, t);
            }
        }

        /** Temps bouclé du clip rendu par {@link #choose} (événements d'un rendu sans entité). */
        public float time(CompiledClip clip) {
            return clip.time(this.at);
        }

        private Binding(String model, String[] names) {
            this.model = model;
            this.names = names;
            this.own = ClipVersions.cell(model);
        }

        /** Clip compilé d'un état, ou {@code null} (le code joue). Une comparaison d'entiers quand rien n'a changé. */
        public CompiledClip get(int slot) {
            if (seen != ClipVersions.all() + own[0]) {
                refresh();
            }
            return slot >= 0 && slot < slots.length ? slots[slot] : null;
        }

        /** Clip source et sa forme compilée : tant que la source est le même objet, la compilation est gardée. */
        private record Compiled(AnimClip source, CompiledClip clip) {}

        private final Map<String, Compiled> compiled = new HashMap<>();

        /**
         * Forme compilée du clip en vigueur d'un état, {@code null} sans clip. Recompilée seulement si le clip source
         * a été remplacé (un brouillon posé remplace son objet ; les clips publiés et par défaut gardent le leur) :
         * un geste dans l'Atelier ne recompile que l'état édité, pas tous ceux du modèle.
         */
        private CompiledClip compile(String state) {
            AnimClip source = clip(model, state);
            if (source == null) {
                compiled.remove(state);
                return null;
            }
            Compiled known = compiled.get(state);
            if (known == null || known.source() != source) {
                known = new Compiled(source, CompiledClip.bind(source, names));
                compiled.put(state, known);
                if (!known.clip().missing().isEmpty() && WARNED.add(model + "/" + state + known.clip().missing())) {
                    ArcadiaDungeon.LOGGER.warn("Clip {}/{} : os absents du modèle, ignorés : {}", model, state,
                            known.clip().missing());
                }
            }
            return known.clip();
        }

        private void refresh() {
            seen = ClipVersions.all() + own[0];
            free.clear();
            List<CompiledClip> out = new ArrayList<>();
            String prefix = model + "/";
            Set<String> states = new HashSet<>();
            for (Map<String, AnimClip> map : List.of(DEFAULTS, PUBLISHED, DRAFTS)) {
                for (String k : map.keySet()) {
                    if (k.startsWith(prefix)) {
                        states.add(k.substring(prefix.length()));
                    }
                }
            }
            compiled.keySet().retainAll(states);
            for (String state : states) {
                int slot = slot(state);
                if (slot < 0) {
                    continue;
                }
                while (out.size() <= slot) {
                    out.add(null);
                }
                out.set(slot, compile(state));
            }
            slots = out.toArray(new CompiledClip[Math.max(out.size(), FIRST_ATTACK)]);
        }

        /**
         * Applique un clip aux pièces du modèle, après l'animation codée : chaque canal clé tire la pièce vers
         * « repos + valeur » selon le poids, les autres canaux gardent ce que le code a posé. Sans allocation.
         */
        public void apply(CompiledClip clip, float time, float weight, ModelPart[] parts, PartPose[] rest) {
            this.last = clip;
            for (int i = 0, n = clip.tracks(); i < n; i++) {
                int b = clip.bone(i);
                ModelPart p = parts[b];
                PartPose r = rest[b];
                float v = clip.value(i, time);
                float w = clip.weight(i) * weight;
                boolean add = clip.additive(i);
                switch (clip.channel(i)) {
                    case 0 -> p.xRot = add ? p.xRot + v * DEG * w : p.xRot + (r.xRot + v * DEG - p.xRot) * w;
                    case 1 -> p.yRot = add ? p.yRot + v * DEG * w : p.yRot + (r.yRot + v * DEG - p.yRot) * w;
                    case 2 -> p.zRot = add ? p.zRot + v * DEG * w : p.zRot + (r.zRot + v * DEG - p.zRot) * w;
                    case 3 -> p.x = add ? p.x + v * w : p.x + (r.x + v - p.x) * w;
                    case 4 -> p.y = add ? p.y + v * w : p.y + (r.y + v - p.y) * w;
                    case 5 -> p.z = add ? p.z + v * w : p.z + (r.z + v - p.z) * w;
                    case 6 -> p.xScale = add ? p.xScale * (1 + (v - 1) * w) : p.xScale + (v - p.xScale) * w;
                    case 7 -> p.yScale = add ? p.yScale * (1 + (v - 1) * w) : p.yScale + (v - p.yScale) * w;
                    default -> p.zScale = add ? p.zScale * (1 + (v - 1) * w) : p.zScale + (v - p.zScale) * w;
                }
            }
        }
    }

    /** JSON d'origine d'un clip publié (export, « Créer depuis » dans l'Atelier). */
    public static String publishedText(String model, String state) {
        byte[] json = PUBLISHED_JSON.get(key(model, state));
        return json == null ? null : new String(json, StandardCharsets.UTF_8);
    }
}
