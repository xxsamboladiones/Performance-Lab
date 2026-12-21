package com.performancelab;

import net.minecraft.server.level.ServerLevel;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Spark-lite tick profiler: records per-ServerLevel tick durations in a
 * rolling window so /performancelab ticks can report average and worst ticks.
 * Also acts as the sample sink for /performancelab bench: while a collection
 * is active, every tick of the target level appends its duration (nanos) to
 * the provided list.
 */
public final class TickProfiler {
    private static final int WINDOW = 128;

    private static final class Stats {
        final long[] ticks = new long[WINDOW];
        int index;
        int filled;
        long maxNanos;
    }

    private static final Map<ServerLevel, Stats> STATS = new WeakHashMap<>();

    // Benchmark collection state. Server thread only.
    private static ServerLevel collectLevel;
    private static List<Long> collectSink;

    private TickProfiler() {
    }

    /** Starts appending tick durations (nanos) of {@code level} into {@code sink}. */
    public static synchronized void startCollecting(ServerLevel level, List<Long> sink) {
        collectLevel = level;
        collectSink = sink;
    }

    public static synchronized void stopCollecting() {
        collectLevel = null;
        collectSink = null;
    }

    public static synchronized boolean isCollecting() {
        return collectSink != null;
    }

    public static synchronized void record(ServerLevel level, long nanos) {
        List<Long> sink = collectSink;
        if (sink != null && level == collectLevel) {
            sink.add(nanos);
        }
        Stats s = STATS.computeIfAbsent(level, l -> new Stats());
        s.ticks[s.index] = nanos;
        s.index = (s.index + 1) % WINDOW;
        if (s.filled < WINDOW) {
            s.filled++;
        }
        if (nanos > s.maxNanos) {
            s.maxNanos = nanos;
        }
    }

    public static synchronized void report(ServerLevel level, StringBuilder out) {
        Stats s = STATS.get(level);
        if (s == null || s.filled == 0) {
            out.append("  ").append(level.dimension().identifier()).append(": no data");
            return;
        }
        long sum = 0;
        long worst = 0;
        for (int i = 0; i < s.filled; i++) {
            long v = s.ticks[i];
            sum += v;
            if (v > worst) {
                worst = v;
            }
        }
        out.append("  ").append(level.dimension().identifier())
                .append(": avg ").append(String.format("%.2f", sum / (double) s.filled / 1_000_000.0)).append("ms")
                .append(", worst ").append(String.format("%.2f", worst / 1_000_000.0)).append("ms")
                .append(" (last ").append(s.filled).append(" ticks)");
    }

    public static synchronized int levelCount() {
        return STATS.size();
    }

    public static synchronized Iterator<ServerLevel> levels() {
        return STATS.keySet().iterator();
    }
}
