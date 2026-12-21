package com.performancelab.benchmark;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

/**
 * Serializes benchmark reports to JSON and CSV. JSON carries full metadata
 * for reproduction; CSV is a flat table for spreadsheet comparison across
 * runs and versions.
 */
public final class BenchmarkExporter {
    private BenchmarkExporter() {
    }

    private static JsonObject statsJson(BenchmarkStatistics s) {
        JsonObject o = new JsonObject();
        o.addProperty("samples", s.samples());
        o.addProperty("meanMs", s.meanMs());
        o.addProperty("medianMs", s.medianMs());
        o.addProperty("p95Ms", s.p95Ms());
        o.addProperty("p99Ms", s.p99Ms());
        o.addProperty("minMs", s.minMs());
        o.addProperty("maxMs", s.maxMs());
        o.addProperty("stddevMs", s.stddevMs());
        o.addProperty("low1PctMs", s.low1PctMs());
        return o;
    }

    public static String toJson(List<BenchmarkResult> results, Map<String, String> metadata) {
        JsonObject root = new JsonObject();
        JsonObject meta = new JsonObject();
        metadata.forEach(meta::addProperty);
        root.add("metadata", meta);

        JsonArray conditions = new JsonArray();
        for (BenchmarkResult r : results) {
            JsonObject c = new JsonObject();
            c.addProperty("condition", r.condition());
            c.addProperty("target", r.target());
            c.addProperty("repetitions", r.repetitions());
            c.addProperty("measureWallSeconds", r.measureWallNanos() / 1_000_000_000.0);
            c.addProperty("serverTicks", r.serverTicks());
            c.addProperty("clientTicks", r.clientTicks());
            c.addProperty("clientTicksPerSecond", r.clientTicksPerSecond());
            c.addProperty("serverTicksPerSecond", r.serverTicksPerSecond());
            c.add("serverTick", statsJson(r.tickStats()));
            c.add("clientLoop", statsJson(r.clientLoopStats()));
            conditions.add(c);
        }
        root.add("conditions", conditions);

        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        return gson.toJson(root);
    }

    public static String toCsv(List<BenchmarkResult> results, Map<String, String> metadata) {
        StringBuilder sb = new StringBuilder();
        sb.append("# PerformanceLab benchmark export\n");
        metadata.forEach((k, v) -> sb.append("# ").append(k).append('=').append(v).append('\n'));
        sb.append("condition,target,repetitions,wall_seconds,server_ticks,client_ticks,"
                + "client_ticks_per_s,server_ticks_per_s,"
                + "tick_samples,tick_mean_ms,tick_median_ms,tick_p95_ms,tick_p99_ms,"
                + "tick_min_ms,tick_max_ms,tick_stddev_ms,tick_low1pct_ms,"
                + "loop_samples,loop_mean_ms,loop_median_ms,loop_p95_ms,loop_p99_ms,"
                + "loop_min_ms,loop_max_ms,loop_stddev_ms,loop_low1pct_ms\n");
        for (BenchmarkResult r : results) {
            BenchmarkStatistics t = r.tickStats();
            BenchmarkStatistics l = r.clientLoopStats();
            sb.append(csv(r.condition())).append(',')
                    .append(csv(r.target())).append(',')
                    .append(r.repetitions()).append(',')
                    .append(String.format("%.3f", r.measureWallNanos() / 1_000_000_000.0)).append(',')
                    .append(r.serverTicks()).append(',')
                    .append(r.clientTicks()).append(',')
                    .append(fmt(r.clientTicksPerSecond())).append(',')
                    .append(fmt(r.serverTicksPerSecond())).append(',')
                    .append(statsCsv(t)).append(',')
                    .append(statsCsv(l)).append('\n');
        }
        return sb.toString();
    }

    private static String statsCsv(BenchmarkStatistics s) {
        return s.samples() + ","
                + fmt(s.meanMs()) + "," + fmt(s.medianMs()) + "," + fmt(s.p95Ms()) + ","
                + fmt(s.p99Ms()) + "," + fmt(s.minMs()) + "," + fmt(s.maxMs()) + ","
                + fmt(s.stddevMs()) + "," + fmt(s.low1PctMs());
    }

    private static String fmt(double v) {
        return Double.isNaN(v) ? "" : String.format("%.4f", v);
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }
}
