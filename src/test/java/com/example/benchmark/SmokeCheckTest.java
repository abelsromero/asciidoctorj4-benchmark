package com.example.benchmark;

import static com.example.benchmark.JmhFixtures.metric;
import static com.example.benchmark.JmhFixtures.result;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SmokeCheckTest {

    @TempDir
    Path directory;

    private List<String> check(int recordings, List<String> benchmarks, List<String> metrics) throws IOException {
        Map<String, Object> secondaryMetrics = metrics.stream()
                .collect(Collectors.toMap(name -> name, name -> metric(1, "NaN", "x")));
        JmhFixtures.write(directory, "java", benchmarks.stream()
                .map(name -> result(name, "java", 1, secondaryMetrics))
                .toList());
        Path jfr = Files.createDirectories(directory.resolve("jfr"));
        for (int i = 0; i < recordings; i++) {
            Files.writeString(jfr.resolve(i + ".jfr"), "data");
        }
        Path gc = Files.createDirectories(directory.resolve("gc"));
        Files.writeString(gc.resolve("gc.log"), "data");
        return SmokeCheck.check(directory.resolve("java.json"), jfr, gc);
    }

    @Test
    void acceptsCompleteData() throws IOException {
        assertEquals(List.of(), check(6, SmokeCheck.BENCHMARKS, SmokeCheck.METRICS));
    }

    @Test
    void reportsMissingRecording() throws IOException {
        assertEquals(List.of("Expected 6 JFR recordings, found 5"),
                check(5, SmokeCheck.BENCHMARKS, SmokeCheck.METRICS));
    }

    @Test
    void reportsMissingBenchmark() throws IOException {
        assertEquals(List.of("No result for the benchmark loadDocument"),
                check(5, SmokeCheck.BENCHMARKS.subList(0, 5), SmokeCheck.METRICS));
    }

    @Test
    void reportsMissingMetric() throws IOException {
        List<String> problems = check(6, SmokeCheck.BENCHMARKS,
                SmokeCheck.METRICS.stream().filter(name -> !name.equals("gc.count")).toList());

        assertEquals(6, problems.size(), problems::toString);
    }

    @Test
    void reportsMissingGcLog() throws IOException {
        check(6, SmokeCheck.BENCHMARKS, SmokeCheck.METRICS);
        Files.delete(directory.resolve("gc/gc.log"));

        assertEquals(1, SmokeCheck.check(directory.resolve("java.json"), directory.resolve("jfr"),
                directory.resolve("gc")).size());
    }
}
