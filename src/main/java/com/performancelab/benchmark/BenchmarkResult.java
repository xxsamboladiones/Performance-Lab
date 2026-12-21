package com.performancelab.benchmark;

import java.util.List;

/**
 * Aggregated benchmark outcome for one condition (e.g. "vanilla" or
 * "module particles.cull-distance"), pooling samples across repetitions.
 * All durations are wall-clock nanoseconds; sample arrays hold per-tick
 * server times and per-frame client loop times respectively.
 */
public record BenchmarkResult(
        String condition,
        String target,
        int repetitions,
        long measureWallNanos,
        int serverTicks,
        int clientTicks,
        List<Long> tickSamplesNanos,
        List<Long> clientLoopSamplesNanos) {

    public BenchmarkStatistics tickStats() {
        return BenchmarkStatistics.ofNanos(toArray(tickSamplesNanos));
    }

    public BenchmarkStatistics clientLoopStats() {
        return BenchmarkStatistics.ofNanos(toArray(clientLoopSamplesNanos));
    }

    /** Observed client tick rate over real elapsed measure time. */
    public double clientTicksPerSecond() {
        if (measureWallNanos <= 0 || clientTicks <= 0) {
            return Double.NaN;
        }
        return clientTicks / (measureWallNanos / 1_000_000_000.0);
    }

    /** Observed server tick rate over real elapsed measure time. */
    public double serverTicksPerSecond() {
        if (measureWallNanos <= 0 || serverTicks <= 0) {
            return Double.NaN;
        }
        return serverTicks / (measureWallNanos / 1_000_000_000.0);
    }

    private static long[] toArray(List<Long> samples) {
        if (samples == null || samples.isEmpty()) {
            return new long[0];
        }
        long[] out = new long[samples.size()];
        for (int i = 0; i < samples.size(); i++) {
            out[i] = samples.get(i);
        }
        return out;
    }
}
