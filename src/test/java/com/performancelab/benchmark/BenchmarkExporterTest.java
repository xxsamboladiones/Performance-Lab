package com.performancelab.benchmark;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BenchmarkExporterTest {

    private static BenchmarkResult sampleResult() {
        List<Long> ticks = new java.util.ArrayList<>();
        List<Long> loops = new java.util.ArrayList<>();
        for (int i = 0; i < 100; i++) {
            ticks.add(10_000_000L + i * 1_000L);   // ~10ms
            loops.add(6_000_000L + i * 500L);     // ~6ms
        }
        return new BenchmarkResult("vanilla (all modules off)", "all", 1,
                5_000_000_000L, 100, 300, ticks, loops);
    }

    private static Map<String, String> meta() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("minecraftVersion", "26.4.1");
        m.put("modVersion", "0.1.0");
        return m;
    }

    @Test
    void jsonContainsMetadataAndStats() {
        String json = BenchmarkExporter.toJson(List.of(sampleResult()), meta());
        assertTrue(json.contains("\"minecraftVersion\": \"26.4.1\""));
        assertTrue(json.contains("\"condition\": \"vanilla (all modules off)\""));
        assertTrue(json.contains("\"serverTick\""));
        assertTrue(json.contains("\"clientLoop\""));
        assertTrue(json.contains("\"p95Ms\""));
        assertTrue(json.contains("\"worst1PctMeanMs\""));
    }

    @Test
    void csvHasHeaderAndDataRow() {
        String csv = BenchmarkExporter.toCsv(List.of(sampleResult()), meta());
        String[] lines = csv.split("\n");
        assertTrue(lines[0].startsWith("#"));
        assertTrue(lines[1].startsWith("# minecraftVersion=26.4.1"));
        // find header line (first non-# line)
        String header = null;
        String row = null;
        for (String line : lines) {
            if (!line.startsWith("#")) {
                if (header == null) {
                    header = line;
                } else {
                    row = line;
                    break;
                }
            }
        }
        assertNotNull(header);
        assertTrue(header.contains("tick_mean_ms"));
        assertTrue(header.contains("loop_p99_ms"));
        assertNotNull(row);
        assertTrue(row.contains("vanilla (all modules off)"));
        assertTrue(row.contains(",all,"));
    }

    @Test
    void csvEscapesCommasInCondition() {
        BenchmarkResult r = new BenchmarkResult("cond,with,commas", "all", 1,
                1_000_000_000L, 1, 1, List.of(1_000_000L), List.of(1_000_000L));
        String csv = BenchmarkExporter.toCsv(List.of(r), meta());
        assertTrue(csv.contains("\"cond,with,commas\""));
    }
}
