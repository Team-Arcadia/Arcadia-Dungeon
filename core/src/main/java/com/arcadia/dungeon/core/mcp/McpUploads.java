package com.arcadia.dungeon.core.mcp;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Envois par morceaux : un contenu plus long que ce qu'une requête porte (corps de 256 Kio) arrive en plusieurs
 * appels, rangé en mémoire sous un identifiant tiré au hasard, puis rendu d'un bloc à la validation. Bornes :
 * {@value #MAX_OPEN} envois ouverts, {@link #maxTotal} caractères par envoi, morceaux numérotés dans l'ordre (un
 * morceau perdu ou rejoué est refusé), envoi oublié après {@value #IDLE_MS} ms sans morceau. Aucun fichier.
 * Sûr entre threads.
 */
public final class McpUploads {

    public static final int MAX_OPEN = 2;
    public static final long IDLE_MS = 10 * 60 * 1000L;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final int maxTotal;
    private final LongSupplier clock;
    private final Map<String, Upload> open = new LinkedHashMap<>();

    /** Un envoi en cours : son format (libre pour l'appelant), le texte reçu, le prochain numéro attendu. */
    public static final class Upload {
        public final String id;
        public final String format;
        final StringBuilder text = new StringBuilder();
        int next;
        long touched;

        Upload(String id, String format, long now) {
            this.id = id;
            this.format = format;
            this.touched = now;
        }

        public int length() {
            return text.length();
        }

        public int chunks() {
            return next;
        }
    }

    public McpUploads(int maxTotal) {
        this(maxTotal, System::currentTimeMillis);
    }

    public McpUploads(int maxTotal, LongSupplier clock) {
        this.maxTotal = maxTotal;
        this.clock = clock;
    }

    public int maxTotal() {
        return maxTotal;
    }

    /** Ouvre un envoi ; {@link McpToolException} si {@value #MAX_OPEN} sont déjà ouverts. */
    public synchronized Upload begin(String format) {
        expire();
        if (open.size() >= MAX_OPEN) {
            throw new McpToolException("At most " + MAX_OPEN + " uploads can be open at once: commit or abort one"
                    + " (they are forgotten after " + IDLE_MS / 60000 + " idle minutes).");
        }
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        Upload upload = new Upload(HexFormat.of().formatHex(bytes), format, clock.getAsLong());
        open.put(upload.id, upload);
        return upload;
    }

    /** Ajoute le morceau {@code index} (0, 1, 2… dans l'ordre) ; refus si l'ordre ou la taille totale ne vont pas. */
    public synchronized Upload append(String id, int index, String chunk) {
        Upload upload = get(id);
        if (index != upload.next) {
            throw new McpToolException("Chunk " + index + " is out of order: upload " + id + " expects chunk "
                    + upload.next + ".");
        }
        if ((long) upload.text.length() + chunk.length() > maxTotal) {
            open.remove(id);
            throw new McpToolException("Upload " + id + " would pass " + maxTotal + " characters; it is dropped.");
        }
        upload.text.append(chunk);
        upload.next++;
        upload.touched = clock.getAsLong();
        return upload;
    }

    /** Ferme l'envoi et rend son texte entier. */
    public synchronized Upload commit(String id) {
        Upload upload = get(id);
        open.remove(id);
        return upload;
    }

    public synchronized String text(Upload upload) {
        return upload.text.toString();
    }

    /** Abandonne un envoi ; faux s'il n'existait pas. */
    public synchronized boolean abort(String id) {
        expire();
        return open.remove(id) != null;
    }

    public synchronized int openCount() {
        expire();
        return open.size();
    }

    private Upload get(String id) {
        expire();
        Upload upload = open.get(id);
        if (upload == null) {
            throw new McpToolException("No open upload '" + id + "' (unknown, committed, aborted or expired after "
                    + IDLE_MS / 60000 + " idle minutes). Start again with op 'begin'.");
        }
        return upload;
    }

    private void expire() {
        long now = clock.getAsLong();
        open.values().removeIf(u -> now - u.touched > IDLE_MS);
    }
}
