package com.arcadia.dungeon.client.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.RequiredBones;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Registre client des modèles remplaçables. Chaque rendu demande son modèle par identifiant ({@link #bake}) au
 * moment où il est construit. Ordre de choix : modèle publié par le serveur (surcouche), sinon modèle par défaut en
 * données ({@code assets/arcadia_dungeon/arcadia_models/<id>.json}, qu'un pack de ressources peut remplacer), sinon
 * géométrie Java compilée (donnée absente ou invalide).
 *
 * <p>Contrat avec les animations, qui visent les os par indice : les {@code n} premiers os rendus sont ceux de la
 * géométrie compilée, dans son ordre ; un os que la donnée n'a plus est remplacé par une pièce vide (journal une
 * fois) ; les os ajoutés par la donnée suivent. {@link #requiredBones} donne les os visés par les animations.
 *
 * <p>Une surcouche appliquée ou retirée change le compteur du modèle ({@link #generation(String)}) : chaque rendu
 * du mod le compare avant de dessiner et recuit son seul modèle à la demande. Les rendus des autres mods et du jeu ne
 * sont jamais reconstruits. Les modèles par défaut sont lus une fois et gardés jusqu'au rechargement des ressources
 * ({@link #resourcesReloaded()}). Thread de rendu seulement.
 */
public final class ModelLibrary {

    /** Modèle prêt à dessiner : pièce conteneur, os alignés par indice, texture à employer. */
    public record Baked(ModelPart root, String[] names, boolean[] glow, ModelPart[] parts, ResourceLocation texture,
                        boolean fromData) {}

    private record Entry(String id, ResourceLocation texture, String[] names, boolean[] glow,
                         Supplier<LayerDefinition> layer, Function<ModelPart, ModelPart[]> parts,
                         List<String> required) {}

    private record Override(ModelDefinition model, byte[] json, byte[] png, ResourceLocation texture,
                            long fingerprint) {}

    /** Diagnostic : {@code -Darcadia_dungeon.models.compiled=true} force les géométries compilées. */
    private static final boolean COMPILED_ONLY = Boolean.getBoolean(ArcadiaDungeon.MOD_ID + ".models.compiled");

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    private static final Map<String, Override> OVERRIDES = new HashMap<>();
    private static final Set<String> LOGGED = new HashSet<>();
    /** Compteur par modèle : change quand sa surcouche, son aperçu ou sa donnée par défaut change. */
    private static final Map<String, int[]> STAMPS = new HashMap<>();
    /** Modèles par défaut déjà lus (vide : donnée absente ou invalide) ; vidé au rechargement des ressources. */
    private static final Map<String, Optional<ModelDefinition>> DEFAULTS = new HashMap<>();
    /** Aperçu local de l'Atelier : brouillon dessiné à la place du modèle {@code id}, chez ce client seulement. */
    private record Preview(String id, ModelDefinition model, ResourceLocation texture) {}

    private static Preview preview;
    private static boolean dirty;
    private static int generation;

    static {
        CompiledModels.registerAll(ModelLibrary::register);
        if (COMPILED_ONLY) {
            ArcadiaDungeon.LOGGER.warn("models event=compiled_only (diagnostic : données et surcouches ignorées)");
        }
        for (String id : ModelLimits.IDS) {
            if (!ENTRIES.containsKey(id)) {
                throw new IllegalStateException("modèle remplaçable sans rendu : " + id);
            }
        }
    }

    private ModelLibrary() {}

    private static void register(String id, String texture, String[] names, boolean[] glow,
                                 Supplier<LayerDefinition> layer, Function<ModelPart, ModelPart[]> parts,
                                 String[] animated) {
        List<String> required = new ArrayList<>();
        List<String> own = Arrays.asList(names);
        for (String bone : animated) {
            if (own.contains(bone)) {
                required.add(bone);
            }
        }
        ENTRIES.put(id, new Entry(id, ArcadiaDungeon.id(texture), names, glow, layer, parts, List.copyOf(required)));
        STAMPS.put(id, new int[1]);
    }

    // ---------------------------------------------------------------- lecture

    /** Identifiants des modèles remplaçables, dans l'ordre du catalogue. */
    public static List<String> ids() {
        return List.copyOf(ENTRIES.keySet());
    }

    /** Os que les animations du modèle visent par leur nom : les renommer ou les supprimer fige ces mouvements. */
    public static List<String> requiredBones(String id) {
        Entry entry = ENTRIES.get(id);
        return entry == null ? List.of() : entry.required();
    }

    /** Os de la géométrie compilée, dans l'ordre des indices. */
    public static List<String> compiledBones(String id) {
        Entry entry = ENTRIES.get(id);
        return entry == null ? List.of() : List.of(entry.names());
    }

    public static boolean overridden(String id) {
        return OVERRIDES.containsKey(id);
    }

    /** Compteur qui change à chaque surcouche appliquée ou retirée (les écrans s'y fient pour se rafraîchir). */
    public static int generation() {
        return generation;
    }

    /**
     * Compteur du modèle {@code id} : un rendu qui le voit changer recuit son modèle ({@link #bake}) et reprend sa
     * texture. Coût : une recherche par appel, aucune allocation.
     */
    public static int generation(String id) {
        int[] stamp = STAMPS.get(id);
        return stamp == null ? 0 : stamp[0];
    }

    /** Empreinte de la version publiée en place chez ce client, 0 pour le modèle par défaut. */
    public static long fingerprint(String id) {
        Override override = OVERRIDES.get(id);
        return override == null ? 0 : override.fingerprint();
    }

    /** Rechargement des ressources (F3+T, pack) : les modèles par défaut sont relus, tous les rendus recuisent. */
    public static void resourcesReloaded() {
        DEFAULTS.clear();
        LOGGED.clear();
        for (int[] stamp : STAMPS.values()) {
            stamp[0]++;
        }
        generation++;
    }

    /** Texture en cours : celle de la surcouche, sinon celle du pack. */
    public static ResourceLocation texture(String id) {
        if (preview != null && preview.id().equals(id)) {
            return preview.texture();
        }
        Override override = OVERRIDES.get(id);
        Entry entry = ENTRIES.get(id);
        return override != null ? override.texture() : entry != null ? entry.texture()
                : net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation();
    }

    // ---------------------------------------------------------------- modèles personnalisés

    /** Modèles personnalisés (créés dans l'Atelier) publiés sur ce serveur, par ordre alphabétique. */
    public static List<String> customIds() {
        List<String> out = new ArrayList<>();
        for (String id : OVERRIDES.keySet()) {
            if (ModelLimits.custom(id)) {
                out.add(id);
            }
        }
        out.sort(null);
        return out;
    }

    /** Vrai si un modèle porte cet identifiant chez ce client (par défaut, ou personnalisé publié). */
    public static boolean exists(String id) {
        return ENTRIES.containsKey(id) || OVERRIDES.containsKey(id);
    }

    /** Nom affiché d'un modèle publié (champ {@code name} de son JSON), vide sinon. */
    public static String label(String id) {
        Override override = OVERRIDES.get(id);
        return override == null ? "" : ModelJson.label(override.json());
    }

    /**
     * Os requis par les animations codées du type {@code host} que {@code model} n'a pas. Ils sont remplacés au
     * rendu par des os vides : les poses codées jouent sur les autres os, ceux-ci ne font bouger qu'un point vide.
     */
    public static List<String> missingBones(String host, ModelDefinition model) {
        List<String> out = new ArrayList<>();
        if (model != null) {
            for (String bone : requiredBones(host)) {
                if (model.bone(bone) == null) {
                    out.add(bone);
                }
            }
        }
        return out;
    }

    /**
     * Modèle {@code id} (personnalisé ou par défaut) cuit pour le rendu du type {@code host} : ses os sont rangés
     * aux indices que visent les animations de ce type, les os en plus suivent. {@code null} si le modèle n'existe
     * pas ou ne se cuit pas : le rendu garde alors son modèle d'origine.
     */
    public static Baked bakeAs(String host, String id) {
        Entry entry = ENTRIES.get(host);
        ModelDefinition model = preview != null && preview.id().equals(id) ? preview.model() : definition(id);
        if (entry == null || model == null || COMPILED_ONLY) {
            return null;
        }
        try {
            // Os requis absents : remplacés par des os vides rattachés au parent du gabarit (plus de pose figée).
            Map<String, String> empties = RequiredBones.placeholders(entry.required(), model.boneNames(),
                    templateParents(host));
            if (!empties.isEmpty()) {
                once(host + "~" + id + "/manquants", "models event=missing_bones host={} model={} bones="
                        + List.copyOf(empties.keySet()), host, id);
            }
            return fromData(new Entry(host + "~" + id, entry.texture(), entry.names(), entry.glow(), entry.layer(),
                    entry.parts(), entry.required()), model, texture(id), empties);
        } catch (RuntimeException e) {
            once(host + "~" + id + "/cuisson", "models event=bake_failed id={} (modèle d'origine) : {}", id,
                    e.toString());
            return null;
        }
    }

    /**
     * Modèle {@code id} cuit seul, sans gabarit d'un type codé : ses os dans l'ordre de sa définition (ennemi
     * générique, qui n'a ni géométrie ni poses Java). {@code null} si le modèle n'existe pas ou ne se cuit pas.
     */
    public static Baked bakeStandalone(String id) {
        ModelDefinition model = preview != null && preview.id().equals(id) ? preview.model() : definition(id);
        if (model == null) {
            return null;
        }
        try {
            return fromData(new Entry(id + "~seul", texture(id), new String[0], new boolean[0], null, null, List.of()),
                    model, texture(id));
        } catch (RuntimeException e) {
            once(id + "/seul", "models event=bake_failed id={} (ennemi générique invisible) : {}", id, e.toString());
            return null;
        }
    }

    /** Texture du pack (modèle par défaut). */
    public static ResourceLocation defaultTexture(String id) {
        return ENTRIES.get(id).texture();
    }

    /** PNG de la surcouche, ou {@code null}. */
    public static byte[] overrideTexture(String id) {
        Override override = OVERRIDES.get(id);
        return override == null ? null : override.png();
    }

    /** Modèle en cours (surcouche, sinon défaut) ; {@code null} si aucune donnée lisible. */
    public static ModelDefinition definition(String id) {
        Override override = OVERRIDES.get(id);
        return override != null ? override.model() : defaultDefinition(id);
    }

    /** Modèle par défaut livré en données (ou remplacé par un pack de ressources) ; {@code null} si illisible. */
    public static ModelDefinition defaultDefinition(String id) {
        if (!ENTRIES.containsKey(id)) {
            return null;
        }
        Optional<ModelDefinition> known = DEFAULTS.get(id);
        if (known == null) {
            known = Optional.ofNullable(readDefault(id));
            DEFAULTS.put(id, known);
        }
        return known.orElse(null);
    }

    private static ModelDefinition readDefault(String id) {
        try {
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager()
                    .getResource(ArcadiaDungeon.id("arcadia_models/" + id + ".json"));
            if (resource.isEmpty()) {
                once(id + "/absent", "models event=default_missing id={} (géométrie compilée)", id, "");
                return null;
            }
            try (InputStream in = resource.get().open()) {
                byte[] bytes = in.readNBytes(ModelLimits.MAX_JSON_BYTES + 1);
                return ModelJson.parse(bytes);
            }
        } catch (IOException | DataException e) {
            once(id + "/invalide", "models event=default_invalid id={} (géométrie compilée) : {}", id, e.getMessage());
            return null;
        }
    }

    // ---------------------------------------------------------------- construction

    /** Modèle prêt à dessiner pour ce rendu ; ne renvoie jamais {@code null}. */
    public static Baked bake(String id) {
        Entry entry = ENTRIES.get(id);
        if (entry == null) {
            throw new IllegalArgumentException("modèle inconnu : " + id);
        }
        if (preview != null && preview.id().equals(id)) {
            try {
                return fromData(entry, preview.model(), preview.texture());
            } catch (RuntimeException e) {
                once(id + "/apercu", "models event=preview_failed id={} : {}", id, e.toString());
            }
        }
        if (!COMPILED_ONLY) {
            Override override = OVERRIDES.get(id);
            ModelDefinition model = override != null ? override.model() : defaultDefinition(id);
            if (model != null) {
                try {
                    return fromData(entry, model, override != null ? override.texture() : entry.texture());
                } catch (RuntimeException e) {
                    once(id + "/cuisson", "models event=bake_failed id={} (géométrie compilée) : {}", id,
                            e.toString());
                }
            }
        }
        return compiled(entry);
    }

    /**
     * Cuit {@code model} pour le rendu du type {@code host} sans rien installer ni remplacer (sondes de test : un
     * modèle auquel il manque des os se cuit ici comme s'il avait été publié).
     */
    public static Baked bakeData(String host, ModelDefinition model) {
        Entry entry = ENTRIES.get(host);
        if (entry == null) {
            throw new IllegalArgumentException("modèle inconnu : " + host);
        }
        return fromData(new Entry(host + "~sonde", entry.texture(), entry.names(), entry.glow(), entry.layer(),
                entry.parts(), entry.required()), model, entry.texture());
    }

    private static Baked compiled(Entry entry) {
        ModelPart root = entry.layer().get().bakeRoot();
        ModelPart[] parts;
        if (entry.parts() != null) {
            parts = entry.parts().apply(root);
        } else {
            parts = new ModelPart[entry.names().length];
            for (int i = 0; i < parts.length; i++) {
                parts[i] = find(root, entry.names()[i]);
            }
        }
        return new Baked(root, entry.names(), entry.glow(), parts, entry.texture(), false);
    }

    private static ModelPart find(ModelPart part, String name) {
        if (part.hasChild(name)) {
            return part.getChild(name);
        }
        return part.getAllParts().filter(p -> p.hasChild(name)).findFirst().map(p -> p.getChild(name))
                .orElseThrow(() -> new IllegalStateException("os compilé introuvable : " + name));
    }

    /** Parents des os dans le modèle par défaut du type (gabarit), {@code ""} pour la racine. */
    private static Map<String, String> templateParents(String host) {
        ModelDefinition template = defaultDefinition(host);
        Map<String, String> out = new HashMap<>();
        if (template != null) {
            for (ModelDefinition.Bone bone : template.bones()) {
                out.put(bone.name(), bone.parent());
            }
        }
        return out;
    }

    private static Baked fromData(Entry entry, ModelDefinition model, ResourceLocation texture) {
        return fromData(entry, model, texture, Map.of());
    }

    private static Baked fromData(Entry entry, ModelDefinition model, ResourceLocation texture,
                                  Map<String, String> empties) {
        List<String> compiled = Arrays.asList(entry.names());
        ModelBakery.Result result = ModelBakery.bake(model, compiled, empties);
        List<String> names = new ArrayList<>(compiled);
        for (String name : model.boneNames()) {
            if (!compiled.contains(name)) {
                names.add(name);
            }
        }
        boolean[] glow = new boolean[names.size()];
        ModelPart[] parts = new ModelPart[names.size()];
        for (int i = 0; i < parts.length; i++) {
            String name = names.get(i);
            parts[i] = result.bones().get(name);
            ModelDefinition.Bone bone = model.bone(name);
            if (bone == null) {
                glow[i] = entry.glow()[i];
                once(entry.id() + "/os/" + name, "models event=bone_missing id={} bone={} (os vide, il ne bouge qu'un point)",
                        entry.id(), name);
            } else {
                glow[i] = bone.glow();
            }
        }
        return new Baked(result.root(), names.toArray(String[]::new), glow, parts, texture, true);
    }

    private static void once(String key, String message, Object a, Object b) {
        if (LOGGED.add(key)) {
            ArcadiaDungeon.LOGGER.warn(message, a, b);
        }
    }

    // ---------------------------------------------------------------- surcouches du serveur

    /**
     * Applique un modèle publié (JSON et PNG déjà recollés). Tout est revérifié ici : identifiant connu, modèle
     * valide, PNG aux dimensions du modèle. Vrai si la surcouche est en place ; les rendus sont reconstruits à la
     * fin du tick.
     */
    public static boolean applyOverride(String id, byte[] json, byte[] png) {
        if (!ENTRIES.containsKey(id) && !ModelLimits.custom(id)) {
            return false;
        }
        try {
            ModelDefinition model = ModelJson.parse(json);
            int[] size = ModelLimits.pngSize(png);
            if (size == null || size[0] != model.textureWidth() || size[1] != model.textureHeight()) {
                throw new DataException("texture absente ou pas aux dimensions du modèle");
            }
            NativeImage image = NativeImage.read(png);
            if (image.getWidth() != size[0] || image.getHeight() != size[1]) {
                image.close();
                throw new DataException("texture illisible");
            }
            ResourceLocation location = ArcadiaDungeon.id("dynamic/arcadia_model/" + id);
            // register ferme la texture précédente de même nom.
            Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
            OVERRIDES.put(id, new Override(model, json, png, location, ModelLimits.fingerprint(json, png)));
            LOGGED.removeIf(key -> key.startsWith(id + "/os/"));
            changed(id);
            return true;
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("models event=override_refused id={} : {}", id, e.getMessage());
            return false;
        }
    }

    /**
     * Aperçu animé de l'Atelier : le brouillon remplace le modèle {@code id} chez ce client (rien n'est envoyé) ;
     * {@code model} nul retire l'aperçu. Les rendus sont reconstruits à la fin du tick.
     */
    public static void preview(String id, ModelDefinition model, ResourceLocation texture) {
        if (model == null) {
            if (preview != null) {
                String old = preview.id();
                preview = null;
                changed(old);
            }
            return;
        }
        if (preview != null && !preview.id().equals(id)) {
            changed(preview.id());
        }
        preview = new Preview(id, model, texture);
        LOGGED.removeIf(key -> key.startsWith(id + "/os/") || key.equals(id + "/apercu"));
        changed(id);
    }

    /** Retire la surcouche : retour au modèle par défaut. */
    public static void removeOverride(String id) {
        Override old = OVERRIDES.remove(id);
        if (old != null) {
            changed(id);
        }
    }

    /** Déconnexion : plus aucune surcouche. */
    public static void clearOverrides() {
        if (!OVERRIDES.isEmpty()) {
            List<String> ids = List.copyOf(OVERRIDES.keySet());
            OVERRIDES.clear();
            ids.forEach(ModelLibrary::changed);
        }
    }

    private static void changed(String id) {
        dirty = true;
        generation++;
        STAMPS.computeIfAbsent(id, key -> new int[1])[0]++;
    }

    /**
     * Fin de tick client : libère les textures des surcouches retirées. Les rendus ne sont pas reconstruits ici :
     * chacun recuit son modèle quand son compteur change.
     */
    public static void tick() {
        if (!dirty) {
            return;
        }
        dirty = false;
        Minecraft mc = Minecraft.getInstance();
        for (String id : STAMPS.keySet()) {
            if (!OVERRIDES.containsKey(id)) {
                ResourceLocation location = ArcadiaDungeon.id("dynamic/arcadia_model/" + id);
                if (mc.getTextureManager().getTexture(location, null) != null) {
                    mc.getTextureManager().release(location);
                }
            }
        }
    }
}
