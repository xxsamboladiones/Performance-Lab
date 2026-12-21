package com.performancelab;

import net.minecraft.server.level.ServerLevel;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Spark-lite tick profiler: records per-ServerLevel tick durations in a
 * rolling window so /performancelab ticks can report average and worst ticks.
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

    // Benchmark collection: while active, record() also accumulates into a
    // dedicated window for a single level so /performancelab bench can do
    // controlled A/B measurements.
    private static ServerLevel benchLevel;
    private static boolean benchCollecting;
    private static long benchSumNanos;
    private static long benchMaxNanos;
    private static int benchTicks;

    public record BenchResult(long avgNanos, long maxNanos, int ticks) {
    }

    private TickProfiler() {
    }

    public static synchronized void startCollecting(ServerLevel level) {
        benchLevel = level;
        benchCollecting = true;
        benchSumNanos = 0;
        benchMaxNanos = 0;
        benchTicks = 0;
    }

    public static synchronized BenchResult stopCollecting() {
        benchCollecting = false;
        BenchResult result = new BenchResult(
                benchTicks > 0 ? benchSumNanos / benchTicks : -1,
                benchMaxNanos,
                benchTicks);
        benchLevel = null;
        return result;
    }

    public static synchronized void record(ServerLevel level, long nanos) {
        if (benchCollecting && level == benchLevel) {
            benchSumNanos += nanos;
            if (nanos > benchMaxNanos) {
                benchMaxNanos = nanos;
            }
            benchTicks++;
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
