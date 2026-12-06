package com.arcadia.dungeon.core.sync;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Manifeste de synchronisation : la liste de ce que le serveur publie (modèles et clips), chaque entrée avec son
 * empreinte SHA-256 et sa taille. Le client le compare à ce qu'il a déjà (appliqué ou en cache disque) et ne demande
 * que le reste. Une clé de modèle est son identifiant ; une clé de clip est {@code modèle/état}.
 */
public final class SyncManifest {

    /** Entrées par page de manifeste (un paquet par page). */
    public static final int PAGE = 200;
    /** Pages au plus : (34 + 64 modèles) × (1 + 24 clips) entrées tiennent en 13 pages. */
    public static final int MAX_PAGES = 16;
    /** Longueur d'une clé au plus : identifiant de modèle (48), « / », nom d'état (32). */
    public static final int MAX_KEY = 48 + 1 + 32;

    /**
     * @param sha  empreinte en hexadécimal (64 chiffres)
     * @param size octets du contenu d'origine
     */
    public record Item(String key, String sha, int size) {
        public boolean clip() {
            return key.indexOf('/') >= 0;
        }

        public String model() {
            int slash = key.indexOf('/');
            return slash < 0 ? key : key.substring(0, slash);
        }

        public String state() {
            int slash = key.indexOf('/');
            return slash < 0 ? "" : key.substring(slash + 1);
        }
    }

    private SyncManifest() {}

    public static String clipKey(String model, String state) {
        return model + "/" + state;
    }

    /**
     * Vrai si la clé a la forme attendue : {@code [a-z0-9_]+} ou {@code [a-z0-9_]+/[a-z0-9_]+}, dans les longueurs. Seule
     * exception au jeu de caractères : le point d'une action publiée ({@code fx/action.<nom>}).
     */
    public static boolean validKey(String key) {
        if (key == null || key.isEmpty() || key.length() > MAX_KEY) {
            return false;
        }
        String effect = com.arcadia.dungeon.core.fx.FxEffectLimits.fromKey(key);
        if (effect != null && com.arcadia.dungeon.core.fx.FxEffectLimits.isAction(effect)) {
            return true;
        }
        int slashes = 0;
        int run = 0;
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (c == '/') {
                if (run == 0 || ++slashes > 1) {
                    return false;
                }
                run = 0;
            } else if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_') {
                run++;
            } else {
                return false;
            }
        }
        return run > 0;
    }

    /** Découpe en pages de {@link #PAGE} entrées (au moins une page, même vide) ; au-delà de {@link #MAX_PAGES}, coupé. */
    public static List<List<Item>> pages(List<Item> items) {
        List<List<Item>> out = new ArrayList<>();
        for (int from = 0; from < items.size() && out.size() < MAX_PAGES; from += PAGE) {
            out.add(List.copyOf(items.subList(from, Math.min(items.size(), from + PAGE))));
        }
        if (out.isEmpty()) {
            out.add(List.of());
        }
        return out;
    }

    /**
     * Les entrées du manifeste que le client n'a pas déjà sous cette empreinte ({@code have} : clé → empreinte
     * appliquée). Ordre du manifeste gardé.
     */
    public static List<Item> missing(List<Item> manifest, Map<String, String> have) {
        List<Item> out = new ArrayList<>();
        for (Item item : manifest) {
            if (!item.sha().equals(have.get(item.key()))) {
                out.add(item);
            }
        }
        return out;
    }
}
