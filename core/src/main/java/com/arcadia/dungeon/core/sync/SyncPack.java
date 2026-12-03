package com.arcadia.dungeon.core.sync;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Compression et empreinte des contenus synchronisés (modèles, textures, clips). Java pur, sans état : peut tourner
 * hors de tout thread de jeu. La décompression est bornée : elle n'alloue jamais plus que la taille annoncée.
 */
public final class SyncPack {

    /** Octets d'une empreinte SHA-256. */
    public static final int SHA_BYTES = 32;
    /** Un contenu n'est envoyé compressé que s'il y gagne au moins un dixième. */
    private static final int WORTH_PERCENT = 90;

    private SyncPack() {}

    /** Empreinte SHA-256 des morceaux mis bout à bout. */
    public static byte[] sha(byte[]... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (byte[] part : parts) {
                digest.update(part);
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 absent de cette machine Java", e);
        }
    }

    /** Empreinte en 64 chiffres hexadécimaux minuscules. */
    public static String hex(byte[] sha) {
        StringBuilder out = new StringBuilder(sha.length * 2);
        for (byte b : sha) {
            out.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        return out.toString();
    }

    /** Vrai si {@code text} est une empreinte en 64 chiffres hexadécimaux minuscules. */
    public static boolean validHex(String text) {
        if (text == null || text.length() != SHA_BYTES * 2) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'f')) {
                return false;
            }
        }
        return true;
    }

    private static byte[] head(int length) {
        return new byte[] {(byte) (length >>> 24), (byte) (length >>> 16), (byte) (length >>> 8), (byte) length};
    }

    /** Conteneur d'un modèle : longueur du JSON sur quatre octets, JSON, puis PNG. On le hache et on le met en cache. */
    public static byte[] container(byte[] json, byte[] png) {
        byte[] out = new byte[4 + json.length + png.length];
        System.arraycopy(head(json.length), 0, out, 0, 4);
        System.arraycopy(json, 0, out, 4, json.length);
        System.arraycopy(png, 0, out, 4 + json.length, png.length);
        return out;
    }

    /** JSON et PNG d'un conteneur, ou {@code null} s'il est mal formé ou hors des plafonds donnés. */
    public static byte[][] open(byte[] container, int maxJson, int maxPng) {
        if (container == null || container.length < 4) {
            return null;
        }
        int json = (container[0] & 255) << 24 | (container[1] & 255) << 16 | (container[2] & 255) << 8
                | container[3] & 255;
        int png = container.length - 4 - json;
        if (json < 0 || json > maxJson || png < 0 || png > maxPng) {
            return null;
        }
        return new byte[][] {Arrays.copyOfRange(container, 4, 4 + json),
                Arrays.copyOfRange(container, 4 + json, container.length)};
    }

    /** Empreinte d'un modèle : celle de son conteneur, calculée sans le construire. */
    public static byte[] modelSha(byte[] json, byte[] png) {
        return sha(head(json.length), json, png);
    }

    /**
     * Compresse les morceaux mis bout à bout (deflate). Rend {@code null} si le gain est de moins d'un dixième :
     * le contenu part alors tel quel et rien n'est gardé en double.
     */
    public static byte[] pack(byte[]... parts) {
        int raw = 0;
        for (byte[] part : parts) {
            raw += part.length;
        }
        if (raw < 64) {
            return null;
        }
        long limit = (long) raw * WORTH_PERCENT / 100;
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, raw / 4));
            byte[] buffer = new byte[8192];
            for (int i = 0; i < parts.length; i++) {
                boolean last = i == parts.length - 1;
                deflater.setInput(parts[i]);
                if (last) {
                    deflater.finish();
                }
                while (last ? !deflater.finished() : !deflater.needsInput()) {
                    out.write(buffer, 0, deflater.deflate(buffer));
                    if (out.size() > limit) {
                        return null;
                    }
                }
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    /**
     * Décompresse vers exactement {@code rawLength} octets ; {@code null} si le flux est abîmé, plus court ou plus
     * long que l'annonce, ou si l'annonce dépasse {@code max}.
     */
    public static byte[] unpack(byte[] packed, int rawLength, int max) {
        if (packed == null || rawLength <= 0 || rawLength > max) {
            return null;
        }
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed);
            byte[] out = new byte[rawLength];
            int at = 0;
            while (at < rawLength) {
                int n = inflater.inflate(out, at, rawLength - at);
                if (n == 0 && (inflater.finished() || inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                at += n;
            }
            if (at != rawLength) {
                return null;
            }
            // Rien ne doit suivre : un flux qui contient plus qu'il n'annonce est refusé.
            if (!inflater.finished() && inflater.inflate(new byte[1]) != 0) {
                return null;
            }
            return inflater.finished() ? out : null;
        } catch (DataFormatException e) {
            return null;
        } finally {
            inflater.end();
        }
    }
}
