package com.arcadia.dungeon.core.model;

import java.util.List;

/** Plafonds des modèles en données (validation, fichiers, réseau) et identifiants des modèles remplaçables. */
public final class ModelLimits {

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_BONES = 256;
    public static final int MAX_CUBES = 2048;
    public static final int MAX_TEXTURE = 512;
    public static final int MAX_NAME = 48;
    /** Coordonnée ou taille au plus, en pixels (64 blocs). */
    public static final double MAX_COORD = 1024;
    /** Octets du JSON d'un modèle au plus. */
    public static final int MAX_JSON_BYTES = 768 * 1024;
    /** Octets du PNG d'un modèle au plus. */
    public static final int MAX_PNG_BYTES = 512 * 1024;
    /** Octets d'un morceau réseau au plus. */
    public static final int MAX_CHUNK = 30 * 1024;
    /** Morceaux d'un modèle au plus (JSON et PNG aux plafonds). */
    public static final int MAX_CHUNKS = (MAX_JSON_BYTES + MAX_PNG_BYTES) / MAX_CHUNK + 1;

    /** Modèles que le staff peut remplacer (ceux dont le rendu passe par le registre du client). */
    public static final List<String> IDS = List.of(
            "sanctum_soldier", "sanctum_marksman", "sanctum_arcanist", "sanctum_colossus", "sanctum_regent",
            "peaks_squire", "peaks_bulwark", "peaks_pikeman", "peaks_hound", "peaks_golem", "peaks_captain",
            "peaks_banner", "peaks_champion",
            "dungeon_master", "class_master", "merchant", "hunter_familiar", "engineer_turret",
            "trap_chain_snare", "trap_pendulum", "trap_piston_wall", "trap_collapse_rift", "trap_steam_vents",
            "trap_tesla_coils", "trap_gear_grinder", "trap_bolt_rain", "trap_crystal_turret", "trap_saw_rail",
            "trap_rockfall",
            "chest_common", "chest_rare", "chest_epic", "chest_legendary", "chest_boss");

    private ModelLimits() {}

    /**
     * Empreinte d'une version publiée (CRC du JSON et du PNG) : la même des deux côtés du réseau et d'un démarrage
     * à l'autre. Jamais 0, qui désigne le modèle par défaut.
     */
    public static long fingerprint(byte[] json, byte[] png) {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(json);
        long high = crc.getValue();
        crc.reset();
        crc.update(png);
        long print = high << 32 | crc.getValue();
        return print == 0 ? 1 : print;
    }

    /** Modèles personnalisés (créés par le staff) au plus sur un monde. */
    public static final int MAX_CUSTOM = 64;
    /** Longueur d'un identifiant de modèle personnalisé au plus. */
    public static final int MAX_CUSTOM_ID = 32;
    /** Côté de texture au moins, pour un modèle créé dans l'Atelier. */
    public static final int MIN_TEXTURE = 16;
    /** Longueur du nom affiché d'un modèle au plus. */
    public static final int MAX_LABEL = 48;

    /** Modèle par défaut du mod (remplaçable, jamais supprimable). */
    public static boolean known(String id) {
        return IDS.contains(id);
    }

    /**
     * Identifiant possible pour un modèle personnalisé : {@code [a-z0-9_]}, {@value #MAX_CUSTOM_ID} caractères au
     * plus, ni celui d'un modèle par défaut, ni un nom de dossier réservé, ni un nom réservé de Windows ({@code fx}
     * est réservé : les clés de manifeste {@code fx/<id>} désignent les effets en données).
     */
    public static boolean custom(String id) {
        return validName(id) && id.length() <= MAX_CUSTOM_ID && !IDS.contains(id) && !id.equals("history")
                && !id.equals("anim") && !id.equals("fx") && !reservedName(id);
    }

    /**
     * Nom que Windows réserve à un périphérique et refuse comme fichier ou dossier, quelle que soit la casse et
     * même suivi d'une extension : {@code con}, {@code prn}, {@code aux}, {@code nul}, {@code com0} à {@code com9},
     * {@code lpt0} à {@code lpt9} ({@code nul.json} est aussi réservé). À vérifier pour tout nom de fichier construit
     * depuis un identifiant.
     */
    public static boolean reservedName(String name) {
        if (name == null) {
            return false;
        }
        String base = name.toLowerCase(java.util.Locale.ROOT);
        int dot = base.indexOf('.');
        base = (dot < 0 ? base : base.substring(0, dot)).stripTrailing();
        if (base.equals("con") || base.equals("prn") || base.equals("aux") || base.equals("nul")) {
            return true;
        }
        return base.length() == 4 && (base.startsWith("com") || base.startsWith("lpt"))
                && base.charAt(3) >= '0' && base.charAt(3) <= '9';
    }

    /** Identifiant qu'un modèle publié peut porter : modèle par défaut ou modèle personnalisé. */
    public static boolean usable(String id) {
        return id != null && (IDS.contains(id) || custom(id));
    }

    /** Nom affiché nettoyé : sans caractère de contrôle, guillemet ni barre oblique inverse, borné. */
    public static String cleanLabel(String label) {
        StringBuilder out = new StringBuilder();
        String source = label == null ? "" : label.strip();
        for (int i = 0; i < source.length() && out.length() < MAX_LABEL; i++) {
            char c = source.charAt(i);
            if (c >= ' ' && c != '"' && c != '\\' && c != 0x7F) {
                out.append(c);
            }
        }
        return out.toString().strip();
    }

    /** Nom d'os ou de cube valide : {@code [a-z0-9_]}, 1 à {@value #MAX_NAME} caractères. */
    public static boolean validName(String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_NAME) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_')) {
                return false;
            }
        }
        return true;
    }

    /** Nom ramené à l'alphabet permis (minuscules, autres caractères remplacés par {@code _}). */
    public static String cleanName(String name, String fallback) {
        StringBuilder out = new StringBuilder();
        String source = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < source.length() && out.length() < MAX_NAME; i++) {
            char c = source.charAt(i);
            out.append(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' ? c : '_');
        }
        return out.isEmpty() ? fallback : out.toString();
    }

    /**
     * Largeur et hauteur d'un PNG lues dans son en-tête, sans le décoder ; {@code null} si ce n'est pas un PNG ou
     * si l'image dépasse {@value #MAX_TEXTURE} pixels de côté.
     */
    public static int[] pngSize(byte[] png) {
        if (png == null || png.length < 33 || png.length > MAX_PNG_BYTES) {
            return null;
        }
        long signature = 0;
        for (int i = 0; i < 8; i++) {
            signature = signature << 8 | png[i] & 0xFF;
        }
        if (signature != 0x89504E470D0A1A0AL || png[12] != 'I' || png[13] != 'H' || png[14] != 'D'
                || png[15] != 'R' || int32(png, 8) != 13) {
            return null;
        }
        int width = (png[16] & 0xFF) << 24 | (png[17] & 0xFF) << 16 | (png[18] & 0xFF) << 8 | png[19] & 0xFF;
        int height = (png[20] & 0xFF) << 24 | (png[21] & 0xFF) << 16 | (png[22] & 0xFF) << 8 | png[23] & 0xFF;
        if (width < 1 || height < 1 || width > MAX_TEXTURE || height > MAX_TEXTURE) {
            return null;
        }
        return new int[] {width, height};
    }

    private static int int32(byte[] data, int at) {
        return (data[at] & 0xFF) << 24 | (data[at + 1] & 0xFF) << 16 | (data[at + 2] & 0xFF) << 8 | data[at + 3] & 0xFF;
    }

    /**
     * Vrai si le PNG entier se lit : en-tête accepté par {@link #pngSize}, blocs bien formés et sommes de contrôle
     * justes, palette présente si l'image en demande une, et données d'image qui se décompressent en exactement ce
     * que l'en-tête annonce (filtres de ligne connus). Rien n'est gardé : le décodage est borné par les dimensions
     * permises ({@value #MAX_TEXTURE} pixels de côté) et s'arrête au premier octet en trop. Calcul lourd à l'échelle
     * d'un tick : à lancer hors du thread serveur.
     */
    public static boolean pngSound(byte[] png) {
        int[] size = pngSize(png);
        if (size == null) {
            return false;
        }
        int depth = png[24] & 0xFF;
        int type = png[25] & 0xFF;
        int interlace = png[28] & 0xFF;
        int channels = switch (type) {
            case 0, 3 -> 1;
            case 2 -> 3;
            case 4 -> 2;
            case 6 -> 4;
            default -> 0;
        };
        boolean depthOk = switch (type) {
            case 0 -> depth == 1 || depth == 2 || depth == 4 || depth == 8 || depth == 16;
            case 3 -> depth == 1 || depth == 2 || depth == 4 || depth == 8;
            default -> depth == 8 || depth == 16;
        };
        if (channels == 0 || !depthOk || png[26] != 0 || png[27] != 0 || interlace > 1) {
            return false;
        }
        int bits = channels * depth;
        long expected = 0;
        // Lignes de chaque passe (une seule sans entrelacement) : octet de filtre puis pixels.
        int[][] passes = interlace == 0 ? new int[][] {{0, 0, 1, 1}}
                : new int[][] {{0, 0, 8, 8}, {4, 0, 8, 8}, {0, 4, 4, 8}, {2, 0, 4, 4}, {0, 2, 2, 4}, {1, 0, 2, 2},
                        {0, 1, 1, 2}};
        long[] rowBytes = new long[passes.length];
        long[] rows = new long[passes.length];
        for (int p = 0; p < passes.length; p++) {
            long w = (size[0] - passes[p][0] + passes[p][2] - 1) / passes[p][2];
            long h = (size[1] - passes[p][1] + passes[p][3] - 1) / passes[p][3];
            if (w > 0 && h > 0) {
                rowBytes[p] = 1 + (w * bits + 7) / 8;
                rows[p] = h;
                expected += rowBytes[p] * h;
            }
        }
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        java.util.zip.Inflater inflater = new java.util.zip.Inflater();
        try {
            byte[] buffer = new byte[8192];
            long produced = 0;
            int pass = 0;
            long inRow = 0;
            long rowsDone = 0;
            boolean palette = false;
            boolean data = false;
            boolean ended = false;
            int at = 8;
            while (at + 12 <= png.length) {
                int length = int32(png, at);
                if (length < 0 || length > png.length - at - 12) {
                    return false;
                }
                crc.reset();
                crc.update(png, at + 4, 4 + length);
                if ((int) crc.getValue() != int32(png, at + 8 + length)) {
                    return false;
                }
                String name = new String(png, at + 4, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
                if (name.equals("IHDR") && at != 8) {
                    return false;
                } else if (name.equals("PLTE")) {
                    if (data || length == 0 || length % 3 != 0 || length > 768) {
                        return false;
                    }
                    palette = true;
                } else if (name.equals("IDAT")) {
                    data = true;
                    inflater.setInput(png, at + 8, length);
                    while (!inflater.needsInput() && !inflater.finished()) {
                        int n = inflater.inflate(buffer);
                        if (n == 0 && inflater.needsDictionary()) {
                            return false;
                        }
                        produced += n;
                        if (produced > expected) {
                            return false;
                        }
                        for (int i = 0; i < n; i++) {
                            while (pass < passes.length && rows[pass] == 0) {
                                pass++;
                            }
                            if (pass >= passes.length) {
                                return false;
                            }
                            if (inRow == 0 && (buffer[i] & 0xFF) > 4) {
                                return false;
                            }
                            if (++inRow == rowBytes[pass]) {
                                inRow = 0;
                                if (++rowsDone == rows[pass]) {
                                    rowsDone = 0;
                                    pass++;
                                }
                            }
                        }
                    }
                } else if (name.equals("IEND")) {
                    ended = true;
                    break;
                }
                at += 12 + length;
            }
            return ended && data && inflater.finished() && produced == expected && (type != 3 || palette);
        } catch (java.util.zip.DataFormatException e) {
            return false;
        } finally {
            inflater.end();
        }
    }
}
