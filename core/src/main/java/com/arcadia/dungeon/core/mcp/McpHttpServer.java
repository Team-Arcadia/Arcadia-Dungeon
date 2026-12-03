package com.arcadia.dungeon.core.mcp;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Serveur HTTP du pilotage MCP (« Streamable HTTP », réponses JSON seulement), sur le serveur HTTP du JDK.
 * Garde-fous, dans l'ordre : chemin {@value #PATH} ; en-tête {@code Host} local (contre le ré-aiguillage DNS) ;
 * en-tête {@code Origin} absent ou local (une page web d'un autre site est refusée, 403) ; méthode POST (405) ;
 * jeton {@code Authorization: Bearer} comparé en temps constant (401) ; débit borné (429), décompté après le jeton :
 * les requêtes au jeton valide ont leur seau, les échecs d'authentification un seau à part, plus petit (un programme
 * local sans jeton ne prive donc pas l'assistant légitime de son débit) ; corps JSON d'au plus {@value #MAX_BODY}
 * octets (413). L'écoute se fait sur 127.0.0.1 seulement : rien n'est joignable du réseau.
 *
 * <p>Lecture bornée dans le temps : une connexion qui commence une requête puis se tait (en-têtes incomplets, ou
 * corps annoncé jamais envoyé) occuperait un fil du serveur pour toujours. Un veilleur interrompt le fil dont la
 * lecture des en-têtes ou du corps dépasse le délai : la connexion est coupée, le fil sert la suivante. L'exécution
 * d'un outil, elle, n'est jamais interrompue par ce veilleur.
 */
public final class McpHttpServer {

    public static final String PATH = "/mcp";
    public static final int MAX_BODY = 256 * 1024;
    /** Débit : {@value #BURST} requêtes d'un coup, puis {@value #PER_SECOND} par seconde. */
    public static final int BURST = 60;
    public static final int PER_SECOND = 30;
    /** Échecs d'authentification : {@value #AUTH_BURST} d'un coup, puis {@value #AUTH_PER_SECOND} par seconde. */
    public static final int AUTH_BURST = 10;
    public static final int AUTH_PER_SECOND = 2;
    private static final int THREADS = 4;
    /** Temps laissé à une connexion pour envoyer ses en-têtes, puis autant pour son corps ; au-delà elle est coupée. */
    public static final long READ_TIMEOUT_MS = 5_000;

    private final HttpServer server;
    private final ExecutorService workers;
    private final McpProtocol protocol;
    private final String token;
    private final Bucket calls = new Bucket(BURST, PER_SECOND);
    private final Bucket failures = new Bucket(AUTH_BURST, AUTH_PER_SECOND);
    private final long readTimeoutNanos;
    /** Requêtes en cours, une par fil occupé ; le veilleur y cherche les lectures trop longues. */
    private final Set<Slot> slots = ConcurrentHashMap.newKeySet();
    private final ThreadLocal<Slot> current = new ThreadLocal<>();
    private final ScheduledExecutorService watchdog;

    private McpHttpServer(HttpServer server, ExecutorService workers, McpProtocol protocol, String token,
            long readTimeoutMs) {
        this.server = server;
        this.workers = workers;
        this.protocol = protocol;
        this.token = token;
        this.readTimeoutNanos = TimeUnit.MILLISECONDS.toNanos(readTimeoutMs);
        this.watchdog = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "Arcadia Dungeon MCP veilleur");
            thread.setDaemon(true);
            return thread;
        });
        long period = Math.max(20, Math.min(250, readTimeoutMs / 4));
        watchdog.scheduleWithFixedDelay(this::watch, period, period, TimeUnit.MILLISECONDS);
    }

    /** Lecture d'une requête par un fil du serveur : en-têtes, puis corps, puis traitement (jamais interrompu). */
    private static final class Slot {
        final Thread thread;
        long readingSince = System.nanoTime();
        boolean reading = true;
        boolean cut;

        Slot(Thread thread) {
            this.thread = thread;
        }
    }

    /** Un passage du serveur HTTP dans un fil : lecture des en-têtes par le JDK, puis {@link #serve}. */
    private void run(Runnable task) {
        Slot slot = new Slot(Thread.currentThread());
        slots.add(slot);
        current.set(slot);
        try {
            task.run();
        } finally {
            current.remove();
            slots.remove(slot);
            synchronized (slot) {
                slot.reading = false;
                // Interruption du veilleur : elle ne doit pas suivre le fil dans la requête suivante.
                Thread.interrupted();
            }
        }
    }

    /** Coupe les lectures qui durent : interrompre le fil ferme sa connexion (canal interruptible du JDK). */
    private void watch() {
        long now = System.nanoTime();
        for (Slot slot : slots) {
            synchronized (slot) {
                if (slot.reading && !slot.cut && now - slot.readingSince > readTimeoutNanos) {
                    slot.cut = true;
                    slot.thread.interrupt();
                }
            }
        }
    }

    /** Les en-têtes sont lus : le délai repart pour le corps. */
    private void bodyStarts() throws IOException {
        Slot slot = current.get();
        if (slot != null) {
            synchronized (slot) {
                if (slot.cut) {
                    throw new IOException("lecture trop longue");
                }
                slot.readingSince = System.nanoTime();
            }
        }
    }

    /** Fin de la lecture : le traitement qui suit n'est plus surveillé. {@link IOException} si le veilleur a déjà coupé. */
    private void readingDone() throws IOException {
        Slot slot = current.get();
        if (slot != null) {
            synchronized (slot) {
                slot.reading = false;
                if (slot.cut) {
                    throw new IOException("lecture trop longue");
                }
            }
        }
    }

    /** Démarre l'écoute sur la boucle locale ({@code port} 0 : un port libre) ; {@link IOException} si le port est pris. */
    public static McpHttpServer start(int port, String token, McpProtocol protocol) throws IOException {
        return start(port, token, protocol, READ_TIMEOUT_MS);
    }

    static McpHttpServer start(int port, String token, McpProtocol protocol, long readTimeoutMs) throws IOException {
        if (token == null || token.length() < 32) {
            throw new IllegalArgumentException("jeton trop court");
        }
        // Adresse en dur, jamais un nom à résoudre : 127.0.0.1 et rien d'autre.
        InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        HttpServer http = HttpServer.create(new InetSocketAddress(loopback, port), 16);
        AtomicInteger count = new AtomicInteger();
        ExecutorService workers = Executors.newFixedThreadPool(THREADS, task -> {
            Thread thread = new Thread(task, "Arcadia Dungeon MCP " + count.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        McpHttpServer out = new McpHttpServer(http, workers, protocol, token, readTimeoutMs);
        http.createContext("/", out::serve);
        http.setExecutor(task -> workers.execute(() -> out.run(task)));
        http.start();
        return out;
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public InetSocketAddress address() {
        return server.getAddress();
    }

    public void stop() {
        watchdog.shutdownNow();
        server.stop(0);
        workers.shutdownNow();
    }

    private void serve(HttpExchange exchange) throws IOException {
        try (exchange) {
            McpProtocol.Reply reply;
            try {
                bodyStarts();
                reply = answer(exchange);
            } catch (RuntimeException e) {
                reply = refuse(500, "Internal error");
            }
            readingDone();
            byte[] body = reply.body() == null ? null : reply.body().getBytes(StandardCharsets.UTF_8);
            if (body != null) {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
            }
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.sendResponseHeaders(reply.status(), body == null ? -1 : body.length);
            if (body != null) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            }
        }
    }

    private McpProtocol.Reply answer(HttpExchange exchange) throws IOException {
        if (!PATH.equals(exchange.getRequestURI().getPath())) {
            return refuse(404, "Not found");
        }
        if (!localHost(exchange.getRequestHeaders().getFirst("Host"))) {
            return refuse(403, "Host not allowed");
        }
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin != null && !localOrigin(origin)) {
            return refuse(403, "Origin not allowed");
        }
        if (!"POST".equals(exchange.getRequestMethod())) {
            // Ni flux GET, ni session à fermer : ce serveur ne répond qu'aux POST.
            exchange.getResponseHeaders().set("Allow", "POST");
            return refuse(405, "Method not allowed");
        }
        if (!McpToken.matches(token, exchange.getRequestHeaders().getFirst("Authorization"))) {
            if (!failures.take()) {
                exchange.getResponseHeaders().set("Retry-After", "1");
                return refuse(429, "Too many requests");
            }
            exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer");
            return refuse(401, "Missing or wrong bearer token");
        }
        if (!calls.take()) {
            exchange.getResponseHeaders().set("Retry-After", "1");
            return refuse(429, "Too many requests");
        }
        String type = exchange.getRequestHeaders().getFirst("Content-Type");
        if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("application/json")) {
            return refuse(415, "Content-Type must be application/json");
        }
        String length = exchange.getRequestHeaders().getFirst("Content-Length");
        if (length != null) {
            try {
                if (Long.parseLong(length.trim()) > MAX_BODY) {
                    drain(exchange);
                    return refuse(413, "Request too large");
                }
            } catch (NumberFormatException e) {
                return refuse(400, "Bad Content-Length");
            }
        }
        byte[] body;
        try (InputStream in = exchange.getRequestBody()) {
            body = in.readNBytes(MAX_BODY + 1);
        }
        if (body.length > MAX_BODY) {
            drain(exchange);
            return refuse(413, "Request too large");
        }
        readingDone();
        return protocol.handle(new String(body, StandardCharsets.UTF_8),
                name -> exchange.getRequestHeaders().getFirst(name));
    }

    /** Lit et jette un corps refusé (borné) : le client reçoit la réponse au lieu d'une connexion coupée. */
    private static void drain(HttpExchange exchange) {
        try {
            exchange.getRequestBody().skipNBytes(0);
            exchange.getRequestBody().readNBytes(8 * MAX_BODY);
        } catch (IOException e) {
            // Corps illisible : la réponse part quand même.
        }
    }

    private static McpProtocol.Reply refuse(int status, String message) {
        return McpProtocol.error(status, null, McpProtocol.INVALID_REQUEST, message, null);
    }

    /** Seau de jetons partagé par toutes les connexions (elles viennent toutes de cette machine). */
    private static final class Bucket {
        private final int burst;
        private final int perSecond;
        private double level;
        private long at = System.nanoTime();

        Bucket(int burst, int perSecond) {
            this.burst = burst;
            this.perSecond = perSecond;
            this.level = burst;
        }

        synchronized boolean take() {
            long now = System.nanoTime();
            level = Math.min(burst, level + (now - at) / 1e9 * perSecond);
            at = now;
            if (level < 1) {
                return false;
            }
            level -= 1;
            return true;
        }
    }

    /** {@code Host} : cette machine seulement, avec ou sans port. */
    static boolean localHost(String host) {
        if (host == null) {
            return false;
        }
        String name = host.toLowerCase(Locale.ROOT);
        if (name.startsWith("[")) {
            int end = name.indexOf(']');
            return end > 0 && name.substring(0, end + 1).equals("[::1]") && port(name.substring(end + 1));
        }
        int colon = name.indexOf(':');
        String bare = colon < 0 ? name : name.substring(0, colon);
        return (bare.equals("127.0.0.1") || bare.equals("localhost")) && (colon < 0 || port(name.substring(colon)));
    }

    private static boolean port(String suffix) {
        return suffix.isEmpty() || suffix.matches(":[0-9]{1,5}");
    }

    /** {@code Origin} : une page servie par cette machine seulement ({@code null}, fichiers et autres sites refusés). */
    static boolean localOrigin(String origin) {
        try {
            URI uri = new URI(origin.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            return host != null && ("http".equals(scheme) || "https".equals(scheme))
                    && (host.equals("127.0.0.1") || host.equalsIgnoreCase("localhost") || host.equals("[::1]"));
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }
}
