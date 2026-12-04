package com.arcadia.dungeon.core.anim;

/**
 * Durée d'un fichier Ogg Vorbis, lue sans le décoder : fréquence dans l'en-tête d'identification Vorbis, nombre
 * d'échantillons dans la position de la dernière page. Sert à donner leur vraie longueur aux blocs de son de la
 * ligne de temps de l'éditeur.
 */
public final class OggLength {

    private OggLength() {}

    /** Durée en ticks (20 par seconde, arrondie au-dessus), ou -1 si le fichier n'est pas un Ogg Vorbis lisible. */
    public static int ticks(byte[] data) {
        long rate = -1, granule = -1;
        int i = 0;
        while (data != null && i + 27 <= data.length) {
            if (data[i] != 'O' || data[i + 1] != 'g' || data[i + 2] != 'g' || data[i + 3] != 'S') {
                i++;
                continue;
            }
            int segments = data[i + 26] & 0xFF;
            int start = i + 27 + segments;
            if (start > data.length) {
                break;
            }
            int body = 0;
            for (int s = 0; s < segments; s++) {
                body += data[i + 27 + s] & 0xFF;
            }
            if (rate < 0 && start + 16 <= data.length && data[start] == 1 && data[start + 1] == 'v'
                    && data[start + 2] == 'o' && data[start + 3] == 'r' && data[start + 4] == 'b'
                    && data[start + 5] == 'i' && data[start + 6] == 's') {
                rate = le(data, start + 12, 4);
            }
            long position = le(data, i + 6, 8);
            if (position > 0) {
                granule = position;
            }
            i = start + body;
        }
        if (rate <= 0 || granule <= 0) {
            return -1;
        }
        return (int) Math.min(Integer.MAX_VALUE, (long) Math.ceil(granule * 20.0 / rate));
    }

    private static long le(byte[] data, int at, int bytes) {
        long out = 0;
        for (int b = bytes - 1; b >= 0; b--) {
            out = out << 8 | data[at + b] & 0xFF;
        }
        return out;
    }
}
