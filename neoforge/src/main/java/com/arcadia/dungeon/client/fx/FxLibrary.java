package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.json.DataException;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Effets en données côté client : ceux livrés avec le mod ({@code assets/arcadia_dungeon/arcadia_fx/<id>.json}, lus
 * à la première demande) et ceux publiés par le serveur, prioritaires. Chaque effet est lu et borné une fois
 * ({@link FxEffectJson}) ; ses motifs peints deviennent des textures du jeu, rendues quand l'effet est remplacé ou
 * retiré. Thread client seulement.
 */
public final class FxLibrary {

    /** Effet prêt à jouer : données lues et textures de ses motifs ({@code null} tant qu'elles ne sont pas faites). */
    public static final class Compiled {
        public final String id;
        public final FxEffect effect;
        final ResourceLocation[] motifs;
        private boolean uploaded;
        /** Rendu ou passé à un brouillon plus récent : plus aucune texture n'est faite pour lui. */
        private boolean dead;

        Compiled(String id, FxEffect effect) {
            this.id = id;
            this.effect = effect;
            this.motifs = new ResourceLocation[effect.motifs().size()];
        }

        /** Faux une fois rendu : un effet encore en vol relit alors la bibliothèque. */
        boolean alive() {
            return !dead;
        }

        /** Texture du motif {@code index}, faite à la première demande ; {@code null} si l'image est illisible. */
        ResourceLocation motif(int index) {
            if (dead) {
                // Rendu : refaire ses textures les laisserait enregistrées pour toujours.
                return null;
            }
            if (!uploaded) {
                uploaded = true;
                for (int i = 0; i < motifs.length; i++) {
                    motifs[i] = upload(id, i, effect.motifs().get(i));
                }
            }
            return index >= 0 && index < motifs.length ? motifs[index] : null;
        }

        /** Texture du motif {@code index} pour l'interface (assembleur de cercle), {@code null} si illisible. */
        public ResourceLocation motifTexture(int index) {
            return motif(index);
        }

        /** Rend les textures des motifs (effet remplacé, brouillon de l'éditeur changé). */
        public void release() {
            dead = true;
            if (!uploaded) {
                // Jamais faites, ou passées à un brouillon plus récent (FxLibrary.draft).
                return;
            }
            uploaded = false;
            for (ResourceLocation motif : motifs) {
                if (motif != null) {
                    Minecraft.getInstance().getTextureManager().release(motif);
                }
            }
        }
    }

    private static final Map<String, Compiled> PUBLISHED = new HashMap<>();
    /** Brouillons joués en jeu depuis l'Atelier (« Essayer en jeu »), prioritaires le temps de l'essai. */
    private static final Map<String, Compiled> LOCAL = new HashMap<>();
    /** Effets livrés déjà lus ; une entrée vide retient un fichier absent ou refusé. */
    private static final Map<String, Optional<Compiled>> BUILTIN = new HashMap<>();
    private static int uploads;

    private FxLibrary() {}

    /** Effet de cet identifiant (publié d'abord, sinon livré), {@code null} s'il n'existe pas. */
    public static Compiled get(String id) {
        Compiled local = LOCAL.get(id);
        if (local != null) {
            return local;
        }
        Compiled published = PUBLISHED.get(id);
        if (published != null) {
            return published;
        }
        if (!FxEffectLimits.validId(id)) {
            return null;
        }
        return BUILTIN.computeIfAbsent(id, FxLibrary::loadBuiltin).orElse(null);
    }

    /** Identifiants connus : livrés et publiés, triés. */
    public static java.util.List<String> ids() {
        TreeSet<String> all = new TreeSet<>(FxEffectLimits.BUILTIN);
        all.addAll(PUBLISHED.keySet());
        return java.util.List.copyOf(all);
    }

    public static boolean published(String id) {
        return PUBLISHED.containsKey(id);
    }

    /**
     * Applique un effet publié ({@code json} nul : retrait, l'effet livré revient s'il existe). Faux si le JSON est
     * refusé (rien ne change alors).
     */
    public static boolean applyPublished(String id, byte[] json) {
        if (FxEffectLimits.BINDINGS.equals(id)) {
            // La table des liaisons arrive par le même chemin qu'un effet.
            return FxBinds.applyPublished(json);
        }
        if (FxEffectLimits.isAction(id)) {
            // Les actions composées aussi (lot FX3) : gardées pour l'éditeur, jamais jouées comme un effet.
            return FxActions.applyPublished(id, json);
        }
        if (!FxEffectLimits.validId(id)) {
            return false;
        }
        if (json == null) {
            Compiled old = PUBLISHED.remove(id);
            if (old != null) {
                old.release();
            }
            return true;
        }
        FxEffect effect;
        try {
            effect = FxEffectJson.parse(json);
        } catch (DataException e) {
            ArcadiaDungeon.LOGGER.warn("fx event=refused id={} : {}", id, e.getMessage());
            return false;
        }
        Compiled old = PUBLISHED.put(id, new Compiled(id, effect));
        if (old != null) {
            old.release();
        }
        return true;
    }

    /**
     * Brouillon prêt à jouer, hors de la bibliothèque ; les textures des motifs de {@code previous} sont reprises
     * quand les motifs n'ont pas changé (sinon elles sont rendues).
     */
    public static Compiled draft(Compiled previous, String id, FxEffect effect) {
        Compiled out = new Compiled(id, effect);
        if (previous != null && sameMotifs(previous.effect, effect) && previous.uploaded) {
            System.arraycopy(previous.motifs, 0, out.motifs, 0, out.motifs.length);
            out.uploaded = true;
            previous.uploaded = false;
            previous.dead = true;
        } else if (previous != null) {
            previous.release();
        }
        return out;
    }

    private static boolean sameMotifs(FxEffect a, FxEffect b) {
        if (a.motifs().size() != b.motifs().size()) {
            return false;
        }
        for (int i = 0; i < a.motifs().size(); i++) {
            if (a.motifs().get(i) != b.motifs().get(i)
                    && !java.util.Arrays.equals(a.motifs().get(i), b.motifs().get(i))) {
                return false;
            }
        }
        return true;
    }

    /** Joue un brouillon sous cet identifiant le temps d'un essai en jeu ({@code null} : fin de l'essai). */
    public static void local(String id, Compiled compiled) {
        Compiled old = compiled == null ? LOCAL.remove(id) : LOCAL.put(id, compiled);
        if (old != null && old != compiled) {
            old.release();
        }
    }

    /** Déconnexion : plus d'effet publié. */
    public static void clearPublished() {
        for (Compiled compiled : PUBLISHED.values()) {
            compiled.release();
        }
        PUBLISHED.clear();
        FxBinds.applyPublished(null);
        FxActions.clear();
    }

    private static Optional<Compiled> loadBuiltin(String id) {
        ResourceLocation file = ArcadiaDungeon.id("arcadia_fx/" + id + ".json");
        var resource = Minecraft.getInstance().getResourceManager().getResource(file);
        if (resource.isEmpty()) {
            return Optional.empty();
        }
        try (InputStream in = resource.get().open()) {
            byte[] json = in.readNBytes(FxEffectLimits.MAX_JSON_BYTES + 1);
            return Optional.of(new Compiled(id, FxEffectJson.parse(json)));
        } catch (IOException | DataException e) {
            ArcadiaDungeon.LOGGER.warn("fx event=builtin_refused id={} : {}", id, e.getMessage());
            return Optional.empty();
        }
    }

    private static ResourceLocation upload(String id, int index, byte[] png) {
        try {
            NativeImage image = NativeImage.read(png);
            ResourceLocation location = ArcadiaDungeon.id("fx_motif/" + id + "_" + index + "_" + (++uploads));
            DynamicTexture texture = new DynamicTexture(image);
            texture.setFilter(true, false);
            Minecraft.getInstance().getTextureManager().register(location, texture);
            return location;
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("fx event=motif_unreadable id={} motif={} : {}", id, index, e.getMessage());
            return null;
        }
    }
}
