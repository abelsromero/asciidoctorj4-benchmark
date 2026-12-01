package com.example.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessBenchmarkTest {

    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    @TempDir
    Path directory;

    // Runs ProcessProbe with the classpath of this test, so the process uses the expected implementation.
    private Function<Path, List<String>> probe() {
        return rssFile -> List.of(JAVA, "--enable-native-access=ALL-UNNAMED",
                "-cp", System.getProperty("java.class.path"), ProcessProbe.class.getName(), rssFile.toString(),
                System.getProperty("benchmarkInput"), directory.resolve("out").toString());
    }

    @Test
    void measuresAlternatingRunsAfterOneWarmupRun() throws Exception {
        Map<String, Function<Path, List<String>>> commands = new LinkedHashMap<>();
        commands.put("first", probe());
        commands.put("second", probe());

        List<ProcessBenchmark.Sample> samples = ProcessBenchmark.measure(commands, 1, directory.resolve("work"));

        assertEquals(List.of("first 0 true", "second 0 true", "first 1 false", "second 1 false"), samples.stream()
                .map(sample -> sample.implementation() + " " + sample.run() + " " + sample.warmup())
                .toList());
        assertTrue(samples.stream().allMatch(sample -> sample.totalMillis() > 0));
        if (Path.of("/proc/self/status").toFile().exists()) {
            assertTrue(samples.stream().allMatch(sample -> sample.peakRssKiB().orElse(0) > 0));
        }
    }

    @Test
    void givesOnlyTheHeapOptionsToTheNativeExecutable() {
        List<String> jvmArgs = List.of("--enable-native-access=ALL-UNNAMED", "-Xms1g", "-Xmx1g", "-XX:+UseG1GC");

        assertEquals(List.of("-Xms1g", "-Xmx1g"), ProcessBenchmark.nativeArgs(jvmArgs));
    }

    @Test
    void stopsIfAProcessFails() {
        Map<String, Function<Path, List<String>>> commands =
                Map.of("bad", rssFile -> List.of(JAVA, "--no-such-option"));

        var error = assertThrows(IllegalStateException.class,
                () -> ProcessBenchmark.measure(commands, 1, directory));

        assertTrue(error.getMessage().contains("no-such-option"), error.getMessage());
    }

    @Test
    void writesOneCsvRowForEachRun() throws IOException {
        List<ProcessBenchmark.Sample> samples = List.of(
                new ProcessBenchmark.Sample("java", 0, 12.5, OptionalLong.of(10)),
                new ProcessBenchmark.Sample("jruby", 1, 20, OptionalLong.empty()));
        Path csv = directory.resolve("process.csv");

        ProcessBenchmark.writeCsv(samples, csv);

        assertEquals(samples, ProcessBenchmark.readCsv(csv));
    }
}
