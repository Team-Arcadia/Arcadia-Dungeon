package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.perf.Probe;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Rapport du banc : résumé par scénario (Markdown, {@code perf/bench-summary.md}) et relevé brut tick par tick
 * ({@code perf/bench-raw.csv}), dans le dossier du serveur de GameTest.
 */
final class PerfReport {

    private PerfReport() {}

    /** Moyenne, p95, p99, maximum d'une série. */
    record Stats(double mean, long p95, long p99, long max) {
        static Stats of(long[] values) {
            if (values.length == 0) {
                return new Stats(0, 0, 0, 0);
            }
            long[] sorted = values.clone();
            Arrays.sort(sorted);
            double sum = 0;
            for (long v : sorted) {
                sum += v;
            }
            return new Stats(sum / sorted.length, at(sorted, 0.95), at(sorted, 0.99), sorted[sorted.length - 1]);
        }

        private static long at(long[] sorted, double q) {
            return sorted[Math.min(sorted.length - 1, (int) Math.ceil(q * sorted.length) - 1)];
        }

        String micros() {
            return f(mean / 1e3) + " | " + f(p95 / 1e3) + " | " + f(p99 / 1e3) + " | " + f(max / 1e3);
        }

        String millis() {
            return f(mean / 1e6) + " | " + f(p95 / 1e6) + " | " + f(p99 / 1e6) + " | " + f(max / 1e6);
        }
    }

    static String f(double value) {
        return value >= 100 ? String.format(Locale.ROOT, "%.0f", value) : String.format(Locale.ROOT, "%.2f", value);
    }

    static Stats wall(PerfSampler.Recorder r) {
        return Stats.of(r.ticks.stream().mapToLong(PerfSampler.Tick::wallNanos).toArray());
    }

    static Stats mod(PerfSampler.Recorder r) {
        return Stats.of(r.ticks.stream().mapToLong(PerfSampler.Tick::modNanos).toArray());
    }

    static Stats part(PerfSampler.Recorder r, int part) {
        return Stats.of(r.ticks.stream().mapToLong(t -> t.partNanos()[part]).toArray());
    }

    static void write(List<PerfSampler.Recorder> recorders, String machine) {
        Path dir = Path.of("perf");
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("bench-summary.md"), summary(recorders, machine), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("bench-raw.csv"), raw(recorders), StandardCharsets.UTF_8);
            PerfStacks.stop();
            Files.writeString(dir.resolve("bench-stacks.md"), PerfStacks.report(), StandardCharsets.UTF_8);
            ArcadiaDungeon.LOGGER.info("Banc de charge : rapport écrit dans {}", dir.toAbsolutePath());
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("Banc de charge : rapport non écrit", e);
        }
    }

    static String summary(List<PerfSampler.Recorder> recorders, String machine) {
        StringBuilder out = new StringBuilder();
        out.append("# Banc de charge : résultats bruts\n\n").append(machine).append("\n\n");
        out.append("## Vue d'ensemble\n\n");
        out.append("| Scénario | Ticks | Mod moy. µs | Mod p95 | Mod p99 | Mod max | Plus long blocage du mod (ms) | "
                + "Cause | Idem hors ticks à GC (ms) | Cause | Ticks à GC | Tick entier moy. ms | Tick entier max ms | "
                + "Alloc. mod Ko/tick | Alloc. thread Ko/tick |\n");
        out.append("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (PerfSampler.Recorder r : recorders) {
            Stats mod = mod(r);
            Stats wall = wall(r);
            out.append("| ").append(r.name).append(" | ").append(r.ticks.size()).append(" | ").append(mod.micros())
                    .append(" | ").append(f(r.longestBlock / 1e6)).append(" | ")
                    .append(r.longestSite == null ? "-" : "`" + r.longestSite.label + "`"
                            + (r.longestOuter != null && r.longestOuter != r.longestSite
                            ? " (dans `" + r.longestOuter.label + "`)" : "")).append(" | ")
                    .append(noGc(r)).append(" | ").append(r.ticks.stream().filter(PerfSampler.Tick::gc).count())
                    .append(" | ").append(f(wall.mean / 1e6)).append(" | ").append(f(wall.max / 1e6)).append(" | ")
                    .append(f(meanOf(r, true) / 1024)).append(" | ").append(f(meanOf(r, false) / 1024)).append(" |\n");
        }
        for (PerfSampler.Recorder r : recorders) {
            out.append("\n## ").append(r.name).append("\n\n");
            r.notes.forEach(note -> out.append("- ").append(note).append('\n'));
            out.append("\n| Sous-système | moy. µs/tick | p95 | p99 | max |\n|---|---|---|---|---|\n");
            for (Probe.Part part : Probe.Part.values()) {
                Stats s = part(r, part.ordinal());
                if (s.max > 0) {
                    out.append("| ").append(part.name()).append(" | ").append(s.micros()).append(" |\n");
                }
            }
            out.append("\n| Point d'entrée | appels | total ms | µs/appel | plus long appel µs |\n|---|---|---|---|---|\n");
            List<Probe.Site> sites = new ArrayList<>(List.of(Probe.Site.values()));
            sites.sort((a, b) -> Long.compare(r.siteNanos[b.ordinal()], r.siteNanos[a.ordinal()]));
            for (Probe.Site site : sites) {
                int i = site.ordinal();
                if (r.siteCalls[i] > 0) {
                    out.append("| `").append(site.label).append("` (").append(site.part).append(") | ")
                            .append(r.siteCalls[i]).append(" | ").append(f(r.siteNanos[i] / 1e6)).append(" | ")
                            .append(f(r.siteNanos[i] / 1e3 / r.siteCalls[i])).append(" | ")
                            .append(f(r.siteMax[i] / 1e3)).append(" |\n");
                }
            }
        }
        return out.toString();
    }

    /** Plus long blocage du mod sur les ticks sans ramasse-miettes, et sa cause. */
    private static String noGc(PerfSampler.Recorder r) {
        PerfSampler.Tick worst = null;
        for (PerfSampler.Tick tick : r.ticks) {
            if (!tick.gc() && (worst == null || tick.blockNanos() > worst.blockNanos())) {
                worst = tick;
            }
        }
        return worst == null || worst.blockSite() == null ? "- | -"
                : f(worst.blockNanos() / 1e6) + " | `" + worst.blockSite().label + "`";
    }

    private static double meanOf(PerfSampler.Recorder r, boolean mod) {
        return r.ticks.stream().mapToLong(t -> mod ? t.modBytes() : t.threadBytes()).average().orElse(0);
    }

    static String raw(List<PerfSampler.Recorder> recorders) {
        StringBuilder out = new StringBuilder("scenario,tick,wall_us,mod_us");
        for (Probe.Part part : Probe.Part.values()) {
            out.append(',').append(part.name().toLowerCase(Locale.ROOT)).append("_us");
        }
        out.append(",mod_bytes,thread_bytes,block_us,block_site,gc,unloads,held,gc_ms\n");
        for (PerfSampler.Recorder r : recorders) {
            for (int t = 0; t < r.ticks.size(); t++) {
                PerfSampler.Tick tick = r.ticks.get(t);
                out.append(r.name.replace(',', ' ')).append(',').append(t).append(',')
                        .append(tick.wallNanos() / 1000).append(',').append(tick.modNanos() / 1000);
                for (long nanos : tick.partNanos()) {
                    out.append(',').append(nanos / 1000);
                }
                out.append(',').append(tick.modBytes()).append(',').append(tick.threadBytes()).append(',')
                        .append(tick.blockNanos() / 1000).append(',')
                        .append(tick.blockSite() == null ? "" : tick.blockSite().name()).append(',')
                        .append(tick.gc() ? 1 : 0).append(',').append(tick.unloads()).append(',')
                        .append(tick.held()).append(',').append(tick.gcMillis()).append('\n');
            }
        }
        return out.toString();
    }
}
