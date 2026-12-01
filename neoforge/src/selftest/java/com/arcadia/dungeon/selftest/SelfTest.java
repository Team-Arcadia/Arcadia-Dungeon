package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pilote de l'auto-test client (même principe que celui d'ArcadiaBuild) : après l'écran titre, joue les scénarios étape
 * par étape au tick client, prend les captures nommées, écrit {@code run/selftest/selftest-report.json} puis quitte le
 * jeu (code 0 si tout passe, 1 sinon). Un chien de garde arrête la course au-delà de 20 minutes ou si le client ne tique
 * plus pendant une minute.
 */
final class SelfTest {

    static final long RUN_LIMIT_MS = 20 * 60 * 1000L;
    static final long STALL_MS = 60_000L;

    private enum Phase { WAIT_TITLE, RUN, QUIT, EXIT, DONE }

    private static final class Result {
        String scenario;
        String step;
        String kind;
        String message;
        String stack;
        String shot;
        int index;
        Boolean ok;
        long tick;
        final List<String> errors = new ArrayList<>();
    }

    private static final List<Result> RESULTS = new ArrayList<>();
    private static final List<String> ERR_SEEN = new ArrayList<>();
    private static final List<String> NOTES = new ArrayList<>();

    private static List<Scenario> scenarios;
    private static Phase phase = Phase.WAIT_TITLE;
    private static int si;
    private static int pi;
    private static int stepTicks;
    private static boolean aborted;
    private static boolean busy;
    private static long ticks;
    private static long startMs;
    private static volatile long lastTickMs;
    private static volatile Path pendingShot;
    private static volatile boolean shotDone;
    private static volatile String shotError;
    private static Path dir;
    private static int exitCode;

    private SelfTest() {}

    static void install(String filter) {
        Minecraft mc = Minecraft.getInstance();
        dir = mc.gameDirectory.toPath().toAbsolutePath().normalize();
        scenarios = Scenarios.build(filter);
        startMs = System.currentTimeMillis();
        lastTickMs = startMs;
        installLogTap();
        NeoForge.EVENT_BUS.addListener(SelfTest::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SelfTest::onFrame);
        Thread watchdog = new Thread(SelfTest::watchdog, "Arcadia Dungeon selftest watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
        ArcadiaDungeon.LOGGER.info("[selftest] {} scénarios : {}", scenarios.size(), scenarios.stream().map(s -> s.name).toList());
    }

    /** Sans ArcadiaBuild : rapport d'échec et sortie 1 dès l'écran titre. */
    static void failWithoutRun(String why) {
        scenarios = List.of(new Scenario("boot").check("ArcadiaBuild chargé", () -> why));
        Minecraft mc = Minecraft.getInstance();
        dir = mc.gameDirectory.toPath().toAbsolutePath().normalize();
        startMs = System.currentTimeMillis();
        lastTickMs = startMs;
        NeoForge.EVENT_BUS.addListener(SelfTest::onTick);
    }

    static void note(String n) {
        synchronized (RESULTS) {
            if (!NOTES.contains(n)) {
                NOTES.add(n);
            }
        }
        ArcadiaDungeon.LOGGER.info("[selftest] note : {}", n);
    }

    // ---------------------------------------------------------------- tick

    private static void onTick(ClientTickEvent.Post event) {
        lastTickMs = System.currentTimeMillis();
        if (busy) {
            return;
        }
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        switch (phase) {
            case WAIT_TITLE -> {
                if (mc.getOverlay() == null && mc.screen != null && ticks > 40) {
                    Scenarios.prepareOptions();
                    phase = Phase.RUN;
                    ArcadiaDungeon.LOGGER.info("[selftest] début");
                }
            }
            case RUN -> runStep();
            case QUIT -> {
                writeReport();
                busy = true;
                try {
                    if (mc.level != null) {
                        mc.level.disconnect();
                        mc.disconnect(new GenericMessageScreen(Component.literal("selftest done")));
                    }
                } catch (Throwable t) {
                    ArcadiaDungeon.LOGGER.warn("[selftest] déconnexion impossible", t);
                } finally {
                    busy = false;
                }
                phase = Phase.EXIT;
            }
            case EXIT -> finish();
            case DONE -> { }
        }
    }

    private static void runStep() {
        Scenario sc = scenarios.get(si);
        Scenario.Step s = sc.steps.get(pi);
        if (aborted && !s.always) {
            if (s.kind != Scenario.Kind.WAIT) {
                record(sc, s, null, "sautée (étape précédente en échec)", null, null);
            }
            next();
            return;
        }
        try {
            switch (s.kind) {
                case ACT -> {
                    busy = true;
                    try {
                        s.act.run();
                    } finally {
                        busy = false;
                    }
                    record(sc, s, true, null, null, null);
                    next();
                }
                case WAIT -> {
                    if (++stepTicks >= s.ticks) {
                        next();
                    }
                }
                case UNTIL -> {
                    if (s.cond.getAsBoolean()) {
                        record(sc, s, true, "après " + stepTicks + " ticks", null, null);
                        next();
                    } else if (++stepTicks > s.ticks) {
                        record(sc, s, false, "délai dépassé : " + s.ticks + " ticks", null, null);
                        aborted = true;
                        next();
                    }
                }
                case SHOT -> {
                    if (stepTicks == 0) {
                        shotDone = false;
                        shotError = null;
                        pendingShot = dir.resolve("selftest-shots").resolve(String.format(Locale.ROOT, "%s-%02d-%s.png",
                                sc.name, pi, s.name.replaceAll("[^A-Za-z0-9_.-]", "_")));
                    }
                    if (shotDone) {
                        Path p = pendingShot;
                        pendingShot = null;
                        record(sc, s, shotError == null, shotError, null, dir.relativize(p).toString().replace('\\', '/'));
                        next();
                    } else if (++stepTicks > s.ticks) {
                        pendingShot = null;
                        record(sc, s, false, "aucune image rendue pour la capture", null, null);
                        next();
                    }
                }
                case CHECK -> {
                    String m = s.check.get();
                    record(sc, s, m == null, m, null, null);
                    next();
                }
            }
        } catch (Throwable t) {
            busy = false;
            record(sc, s, false, t.toString(), stack(t), null);
            aborted = true;
            next();
        }
    }

    private static void next() {
        stepTicks = 0;
        if (++pi < scenarios.get(si).steps.size()) {
            return;
        }
        writeReport();
        pi = 0;
        aborted = false;
        if (++si >= scenarios.size()) {
            phase = Phase.QUIT;
        }
    }

    private static void record(Scenario sc, Scenario.Step s, Boolean ok, String msg, String stack, String shot) {
        synchronized (RESULTS) {
            Result r = new Result();
            r.scenario = sc.name;
            r.index = pi;
            r.step = s.name;
            r.kind = s.kind.name();
            r.ok = ok;
            r.message = msg;
            r.stack = stack;
            r.shot = shot;
            r.tick = ticks;
            r.errors.addAll(ERR_SEEN);
            ERR_SEEN.clear();
            RESULTS.add(r);
        }
        if (Boolean.FALSE.equals(ok)) {
            ArcadiaDungeon.LOGGER.warn("[selftest] ÉCHEC {} #{} {} : {}", sc.name, pi, s.name, msg);
        } else if (ok == null) {
            ArcadiaDungeon.LOGGER.info("[selftest] sautée {} #{} {}", sc.name, pi, s.name);
        } else {
            ArcadiaDungeon.LOGGER.info("[selftest] ok {} #{} {}{}", sc.name, pi, s.name, msg == null ? "" : " (" + msg + ")");
        }
    }

    // ---------------------------------------------------------------- captures

    private static void onFrame(RenderFrameEvent.Post event) {
        Path p = pendingShot;
        if (p == null || shotDone) {
            return;
        }
        try (NativeImage img = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            Files.createDirectories(p.getParent());
            img.writeToFile(p);
        } catch (Throwable t) {
            shotError = "capture impossible : " + t;
        }
        shotDone = true;
    }

    // ---------------------------------------------------------------- rapport, sortie, chien de garde

    private static void writeReport() {
        synchronized (RESULTS) {
            JsonObject root = new JsonObject();
            int pass = 0;
            int fail = 0;
            int skip = 0;
            JsonArray steps = new JsonArray();
            for (Result r : RESULTS) {
                if (r.ok == null) {
                    skip++;
                } else if (r.ok) {
                    pass++;
                } else {
                    fail++;
                }
                JsonObject o = new JsonObject();
                o.addProperty("scenario", r.scenario);
                o.addProperty("index", r.index);
                o.addProperty("step", r.step);
                o.addProperty("kind", r.kind);
                o.addProperty("status", r.ok == null ? "skipped" : r.ok ? "ok" : "fail");
                if (r.message != null) {
                    o.addProperty("message", r.message);
                }
                if (r.stack != null) {
                    o.addProperty("exception", r.stack);
                }
                if (r.shot != null) {
                    o.addProperty("screenshot", r.shot);
                }
                if (!r.errors.isEmpty()) {
                    JsonArray e = new JsonArray();
                    r.errors.forEach(e::add);
                    o.add("errorLogs", e);
                }
                o.addProperty("tick", r.tick);
                steps.add(o);
            }
            root.addProperty("passed", pass);
            root.addProperty("failed", fail);
            root.addProperty("skipped", skip);
            root.addProperty("elapsedSeconds", (System.currentTimeMillis() - startMs) / 1000);
            root.addProperty("complete", phase == Phase.QUIT || phase == Phase.EXIT || phase == Phase.DONE);
            JsonArray notes = new JsonArray();
            NOTES.forEach(notes::add);
            root.add("notes", notes);
            root.add("steps", steps);
            exitCode = fail + skip > 0 || RESULTS.isEmpty() ? 1 : 0;
            try {
                Files.writeString(dir.resolve("selftest-report.json"),
                        new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
            } catch (Exception e) {
                ArcadiaDungeon.LOGGER.error("[selftest] rapport non écrit", e);
            }
        }
    }

    private static void finish() {
        phase = Phase.DONE;
        writeReport();
        int code;
        synchronized (RESULTS) {
            code = exitCode;
        }
        ArcadiaDungeon.LOGGER.info("[selftest] FIN exit={} rapport={}", code, dir.resolve("selftest-report.json"));
        // Arrêt normal (fenêtre et son libérés, puis System.exit(0)) ; une course ratée change la sortie en 1 depuis un
        // crochet d'arrêt, une fois les natifs libérés.
        if (code != 0) {
            int c = code;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> Runtime.getRuntime().halt(c), "selftest exit code"));
        }
        Minecraft.getInstance().stop();
    }

    private static void watchdog() {
        while (true) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
            if (phase == Phase.DONE) {
                return;
            }
            long now = System.currentTimeMillis();
            String why = now - startMs > RUN_LIMIT_MS ? "chien de garde : plus de 20 minutes"
                    : now - lastTickMs > STALL_MS ? "chien de garde : aucun tick client depuis 60 s" : null;
            if (why == null) {
                continue;
            }
            synchronized (RESULTS) {
                Result r = new Result();
                r.scenario = si < scenarios.size() ? scenarios.get(si).name : "?";
                r.step = "?";
                r.kind = "WATCHDOG";
                r.ok = false;
                r.message = why;
                RESULTS.add(r);
            }
            writeReport();
            ArcadiaDungeon.LOGGER.error("[selftest] {} ; FIN exit=1", why);
            try {
                LogManager.shutdown();
            } catch (Throwable ignored) {
                // sortie quoi qu'il arrive
            }
            Runtime.getRuntime().halt(1);
        }
    }

    static String stack(Throwable t) {
        StringWriter w = new StringWriter();
        t.printStackTrace(new PrintWriter(w));
        String s = w.toString();
        return s.length() > 4000 ? s.substring(0, 4000) + "..." : s;
    }

    /** Journaux d'erreur vus pendant chaque étape (dans le rapport). */
    private static void installLogTap() {
        try {
            LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
            AbstractAppender a = new AbstractAppender("ArcadiaDungeonSelfTest", null, null, true, Property.EMPTY_ARRAY) {
                @Override
                public void append(LogEvent e) {
                    if (!e.getLevel().isMoreSpecificThan(Level.ERROR)) {
                        return;
                    }
                    String m = e.getLoggerName() + ": " + e.getMessage().getFormattedMessage();
                    if (e.getThrown() != null) {
                        m += " | " + e.getThrown();
                    }
                    synchronized (RESULTS) {
                        if (ERR_SEEN.size() < 20) {
                            ERR_SEEN.add(m.length() > 500 ? m.substring(0, 500) : m);
                        }
                    }
                }
            };
            a.start();
            ctx.getConfiguration().getRootLogger().addAppender(a, Level.ERROR, null);
            ctx.updateLoggers();
        } catch (Throwable t) {
            ArcadiaDungeon.LOGGER.warn("[selftest] journaux d'erreur non captés", t);
        }
    }
}
