package com.performancelab.benchmark;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class BenchmarkStatisticsTest {

    private static long[] nanos(double... msValues) {
        return Arrays.stream(msValues).mapToLong(v -> (long) (v * 1_000_000.0)).toArray();
    }

    @Test
    void emptyInputProducesNoData() {
        BenchmarkStatistics s = BenchmarkStatistics.ofNanos(new long[0]);
        assertFalse(s.hasData());
        assertEquals(0, s.samples());
    }

    @Test
    void singleSample() {
        BenchmarkStatistics s = BenchmarkStatistics.ofNanos(nanos(10.0));
        assertTrue(s.hasData());
        assertEquals(1, s.samples());
        assertEquals(10.0, s.meanMs(), 0.001);
        assertEquals(10.0, s.medianMs(), 0.001);
        assertEquals(10.0, s.p99Ms(), 0.001);
        assertEquals(10.0, s.worst1PctMeanMs(), 0.001);
        assertEquals(0.0, s.stddevMs(), 0.001);
    }

    @Test
    void knownDistribution() {
        // 100 samples: 1..100 ms
        double[] values = new double[100];
        for (int i = 0; i < 100; i++) {
            values[i] = i + 1;
        }
        BenchmarkStatistics s = BenchmarkStatistics.ofNanos(
                Arrays.stream(values).mapToLong(v -> (long) (v * 1_000_000.0)).toArray());
        assertEquals(100, s.samples());
        assertEquals(50.5, s.meanMs(), 0.01);
        // nearest-rank p50: ceil(0.5*100)-1 = index 49 → value 50
        assertEquals(50.0, s.medianMs(), 0.01);
        assertEquals(1.0, s.minMs(), 0.001);
        assertEquals(100.0, s.maxMs(), 0.001);
        // p95 nearest-rank: ceil(0.95*100)-1 = 94 → value 95
        assertEquals(95.0, s.p95Ms(), 0.001);
        // p99: ceil(0.99*100)-1 = 98 → value 99
        assertEquals(99.0, s.p99Ms(), 0.001);
        // worst1% = mean of worst 1 sample (ceil(1)) = 100
        assertEquals(100.0, s.worst1PctMeanMs(), 0.001);
    }

    @Test
    void medianIsMiddleForOddCount() {
        BenchmarkStatistics s = BenchmarkStatistics.ofNanos(nanos(1.0, 2.0, 3.0));
        assertEquals(2.0, s.medianMs(), 0.001);
        assertEquals(2.0, s.meanMs(), 0.001);
    }

    @Test
    void worst1PctAveragesWorstTail() {
        // 200 samples 1..200 → worst 2 samples are 199,200 → worst1% = 199.5
        double[] values = new double[200];
        for (int i = 0; i < 200; i++) {
            values[i] = i + 1;
        }
        BenchmarkStatistics s = BenchmarkStatistics.ofNanos(
                Arrays.stream(values).mapToLong(v -> (long) (v * 1_000_000.0)).toArray());
        assertEquals(199.5, s.worst1PctMeanMs(), 0.001);
    }

    @Test
    void stddevKnownValue() {
        // samples 2,4,4,4,5,5,7,9 → population stddev = 2
        BenchmarkStatistics s = BenchmarkStatistics.ofNanos(nanos(2, 4, 4, 4, 5, 5, 7, 9));
        assertEquals(5.0, s.meanMs(), 0.001);
        assertEquals(2.0, s.stddevMs(), 0.001);
    }
}
