package com.performancelab.benchmark;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Serializes benchmark reports to JSON and CSV. JSON carries full metadata
 * for reproduction; CSV is a flat table for spreadsheet comparison across
 * runs and versions.
 */
public final class BenchmarkExporter {
    private BenchmarkExporter() {
    }

    /** Adds a numeric property, or JSON null when the value is NaN/infinite —
     * Gson rejects non-finite doubles and they are not valid JSON anyway. */
    private static void addFinite(JsonObject o, String key, double value) {
        if (Double.isFinite(value)) {
            o.addProperty(key, value);
        } else {
            o.add(key, JsonNull.INSTANCE);
        }
    }

    private static JsonObject statsJson(BenchmarkStatistics s) {
        JsonObject o = new JsonObject();
        o.addProperty("samples", s.samples());
        addFinite(o, "meanMs", s.meanMs());
        addFinite(o, "medianMs", s.medianMs());
        addFinite(o, "p95Ms", s.p95Ms());
        addFinite(o, "p99Ms", s.p99Ms());
        addFinite(o, "minMs", s.minMs());
        addFinite(o, "maxMs", s.maxMs());
        addFinite(o, "stddevMs", s.stddevMs());
        addFinite(o, "worst1PctMeanMs", s.worst1PctMeanMs());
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
            addFinite(c, "measureWallSeconds", r.measureWallNanos() / 1_000_000_000.0);
            c.addProperty("serverTicks", r.serverTicks());
            c.addProperty("clientTicks", r.clientTicks());
            addFinite(c, "clientTicksPerSecond", r.clientTicksPerSecond());
            addFinite(c, "serverTicksPerSecond", r.serverTicksPerSecond());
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
                + "tick_min_ms,tick_max_ms,tick_stddev_ms,tick_worst1pct_mean_ms,"
                + "loop_samples,loop_mean_ms,loop_median_ms,loop_p95_ms,loop_p99_ms,"
                + "loop_min_ms,loop_max_ms,loop_stddev_ms,loop_worst1pct_mean_ms\n");
        for (BenchmarkResult r : results) {
            BenchmarkStatistics t = r.tickStats();
            BenchmarkStatistics l = r.clientLoopStats();
            sb.append(csv(r.condition())).append(',')
                    .append(csv(r.target())).append(',')
                    .append(r.repetitions()).append(',')
                    .append(String.format(Locale.ROOT, "%.3f", r.measureWallNanos() / 1_000_000_000.0)).append(',')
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
                + fmt(s.stddevMs()) + "," + fmt(s.worst1PctMeanMs());
    }

    private static String fmt(double v) {
        // Locale.ROOT is mandatory: a comma-decimal locale would corrupt the
        // comma-separated output.
        return Double.isFinite(v) ? String.format(Locale.ROOT, "%.4f", v) : "";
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
