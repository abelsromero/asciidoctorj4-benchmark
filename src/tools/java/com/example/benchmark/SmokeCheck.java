package com.example.benchmark;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

// Makes sure that a short JMH run with all profilers and the GC log made the expected data.
public class SmokeCheck {

    static final List<String> BENCHMARKS = List.of(
            "closeProcessor", "convertShowcase", "convertString", "createProcessor", "firstConversion", "loadDocument");

    // gc.time is not in this list, because JMH reports it only if a garbage collection occurred.
    static final List<String> METRICS = List.of(
            "gc.alloc.rate", "gc.alloc.rate.norm", "gc.count",
            "mempool.Metaspace.used", "mempool.total.used",
            "class.load", "class.load.norm",
            "compiler.time.total");

    public static void main(String[] args) throws IOException {
        List<String> problems = check(Path.of(args[0]), Path.of(args[1]), Path.of(args[2]));
        if (!problems.isEmpty()) {
            System.err.println(String.join(System.lineSeparator(), problems));
            System.exit(1);
        }
    }

    static List<String> check(Path resultFile, Path jfrDir, Path gcLogDir) throws IOException {
        List<String> problems = new ArrayList<>();
        Map<String, JmhResult> results = JmhResult.read(resultFile);

        for (String benchmark : BENCHMARKS) {
            if (results.keySet().stream().noneMatch(name -> name.split(" ")[0].equals(benchmark))) {
                problems.add("No result for the benchmark " + benchmark);
            }
        }
        results.forEach((name, result) -> METRICS.stream()
                .filter(metric -> !result.secondaryMetrics().containsKey(metric))
                .forEach(metric -> problems.add("No metric " + metric + " for " + name)));

        long recordings = countNotEmpty(jfrDir, ".jfr");
        if (recordings != results.size()) {
            problems.add("Expected " + results.size() + " JFR recordings, found " + recordings);
        }
        if (countNotEmpty(gcLogDir, ".log") == 0) {
            problems.add("No GC log in " + gcLogDir);
        }
        return problems;
    }

    private static long countNotEmpty(Path directory, String suffix) throws IOException {
        if (!Files.isDirectory(directory)) {
            return 0;
        }
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(file -> file.toString().endsWith(suffix))
                    .filter(file -> size(file) > 0)
                    .count();
        }
    }

    private static long size(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
