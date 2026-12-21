package com.performancelab.benchmark;

import java.util.Arrays;

/**
 * Descriptive statistics over a sample set, all times expressed in
 * milliseconds. Computes mean, median (p50), p95, p99, min, max, population
 * standard deviation and "worst 1% mean" — the mean of the worst 1% of
 * samples. Named worst1PctMeanMs (not "1% low FPS") because the value is a
 * time in milliseconds where higher is worse, not a framerate.
 */
public record BenchmarkStatistics(
        int samples,
        double meanMs,
        double medianMs,
        double p95Ms,
        double p99Ms,
        double minMs,
        double maxMs,
        double stddevMs,
        double worst1PctMeanMs) {

    private static final double NANOS_PER_MS = 1_000_000.0;

    /** Builds statistics from raw nanosecond samples. */
    public static BenchmarkStatistics ofNanos(long[] nanos) {
        if (nanos == null || nanos.length == 0) {
            return new BenchmarkStatistics(0, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        }
        double[] sorted = new double[nanos.length];
        double sum = 0.0;
        double min = Double.MAX_VALUE;
        double max = 0.0;
        for (int i = 0; i < nanos.length; i++) {
            double ms = nanos[i] / NANOS_PER_MS;
            sorted[i] = ms;
            sum += ms;
            if (ms < min) {
                min = ms;
            }
            if (ms > max) {
                max = ms;
            }
        }
        Arrays.sort(sorted);
        double mean = sum / sorted.length;
        double variance = 0.0;
        for (double v : sorted) {
            double d = v - mean;
            variance += d * d;
        }
        variance /= sorted.length;

        // Worst 1% (at least one sample) — average of the slowest tail.
        int lowCount = Math.max(1, (int) Math.ceil(sorted.length * 0.01));
        double lowSum = 0.0;
        for (int i = sorted.length - lowCount; i < sorted.length; i++) {
            lowSum += sorted[i];
        }

        return new BenchmarkStatistics(
                sorted.length,
                mean,
                percentile(sorted, 0.50),
                percentile(sorted, 0.95),
                percentile(sorted, 0.99),
                sorted[0],
                sorted[sorted.length - 1],
                Math.sqrt(variance),
                lowSum / lowCount);
    }

    /** Nearest-rank percentile on an ascending-sorted array, clamped to [0,1]. */
    private static double percentile(double[] sorted, double p) {
        if (p <= 0.0) {
            return sorted[0];
        }
        if (p >= 1.0) {
            return sorted[sorted.length - 1];
        }
        int rank = (int) Math.ceil(p * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, rank))];
    }

    public boolean hasData() {
        return samples > 0;
    }

    public String summary() {
        if (!hasData()) {
            return "no data";
        }
        return String.format(
                "avg %.2f / med %.2f / p95 %.2f / p99 %.2f / worst1%% %.2f / max %.2f ms (n=%d, sd %.2f)",
                meanMs, medianMs, p95Ms, p99Ms, worst1PctMeanMs, maxMs, samples, stddevMs);
    }
}
