package com.example.benchmark;

import static com.example.benchmark.JmhFixtures.metric;
import static com.example.benchmark.JmhFixtures.result;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ComparisonReportTest {

    @TempDir
    Path directory;

    @BeforeEach
    void writeTimeResults() throws IOException {
        JmhFixtures.write(directory, "java", List.of(result("convertString", "java", 1.25, Map.of())));
        JmhFixtures.write(directory, "jruby", List.of(result("convertString", "jruby", 2.5, Map.of())));
    }

    private void writeProfileResults() throws IOException {
        Path profile = directory.resolve("profile");
        JmhFixtures.write(profile, "java", List.of(result("convertString", "java", 99, Map.of(
                "gc.alloc.rate.norm", metric(1000, 5.0, "B/op"),
                "gc.time", metric(7, "NaN", "ms"),
                "mempool.Metaspace.used", metric(6000, "NaN", "KiB"),
                "mempool.total.used", metric(123456, "NaN", "KiB")))));
        JmhFixtures.write(profile, "jruby", List.of(result("convertString", "jruby", 99, Map.of(
                "gc.alloc.rate.norm", metric(2000, "NaN", "B/op"),
                "mempool.Metaspace.used", metric(40000, "NaN", "KiB"),
                "mempool.total.used", metric(654321, "NaN", "KiB")))));
    }

    private String report() throws IOException {
        return ComparisonReport.create(directory, directory.resolve("processes"));
    }

    @Test
    void showsTimeAndMemoryValuesWithUnits() throws IOException {
        writeProfileResults();

        String report = report();

        assertTrue(report.contains("|convertString input=features.adoc |avgt |ms/op |1.250 |2.500\n"), report);
        assertTrue(report.contains("|`gc.alloc.rate.norm` |B/op |1000.000 ± 5.000 |2000.000\n"), report);
        assertTrue(report.contains("|`gc.time` |ms |7.000 |not reported\n"), report);
        assertTrue(report.contains("|`mempool.Metaspace.used` |KiB |6000.000 |40000.000\n"), report);
        assertTrue(report.contains("Heap bytes that the JVM allocates for each benchmark operation."), report);
        assertFalse(report.contains("99.000"), report);
    }

    @Test
    void explainsTheProfilerValuesOfTheProcessorBenchmarks() throws IOException {
        for (Path jmhDir : List.of(directory, directory.resolve("profile"))) {
            for (String implementation : ProcessBenchmark.IMPLEMENTATIONS) {
                JmhFixtures.write(jmhDir, implementation,
                        List.of(result("closeProcessor", implementation, 1, Map.of())));
            }
        }

        assertTrue(report().contains("Each value in this section includes the creation and the close"), report());
    }

    @Test
    void doesNotShowTheNoteWithoutTheProcessorBenchmarks() throws IOException {
        writeProfileResults();

        assertFalse(report().contains("includes the creation and the close"), report());
    }

    @Test
    void showsMoreDecimalsForVerySmallTimes() throws IOException {
        JmhFixtures.write(directory, "java", List.of(result("convertString", "java", 0.000027, Map.of())));
        JmhFixtures.write(directory, "jruby", List.of(result("convertString", "jruby", 0.7062, Map.of())));

        assertTrue(report().contains("|ms/op |0.000027 |0.706\n"), report());
    }

    @Test
    void doesNotShowTheTotalOfAllMemoryPools() throws IOException {
        writeProfileResults();

        String report = report();

        assertFalse(report.contains("mempool.total.used"), report);
        assertFalse(report.contains("123456"), report);
    }

    @Test
    void worksWithoutProfilerAndProcessResults() throws IOException {
        String report = report();

        assertTrue(report.contains("There are no profiler results."), report);
        assertTrue(report.contains("There are no process results."), report);
        assertFalse(report.contains("heap size was not set"), report);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "\"vmVersion\":\"21.0.1+1\"; \"vmVersion\":\"21.0.2+1\"",
            "\"forks\":3; \"forks\":1",
            "-Xmx512m; -Xmx1g",
            "WarmBenchmark.convertString; WarmBenchmark.loadDocument"
    })
    void stopsIfTheResultFilesDoNotAgree(String original, String replacement) throws IOException {
        Path jruby = directory.resolve("jruby.json");
        String json = Files.readString(jruby);
        assertTrue(json.contains(original), json);
        Files.writeString(jruby, json.replace(original, replacement));

        assertThrows(IllegalStateException.class, this::report);
    }

    @Test
    void stopsIfProfilerResultsUseOtherDependencies() throws IOException {
        writeProfileResults();
        Path environment = directory.resolve("profile/java.env.properties");
        Files.writeString(environment, Files.readString(environment).replace("-java:1", "-java:2"));

        assertThrows(IllegalStateException.class, this::report);
    }

    @Test
    void stopsIfOneResultFileIsMissing() throws IOException {
        Files.delete(directory.resolve("jruby.json"));

        assertThrows(IllegalStateException.class, this::report);
    }

    private void writeProcessResults(String processJvmArgs) throws IOException {
        Path processes = Files.createDirectories(directory.resolve("processes"));
        List<ProcessBenchmark.Sample> samples = new ArrayList<>();
        double[] times = {9999, 100, 300};
        for (int run = 0; run < times.length; run++) {
            samples.add(new ProcessBenchmark.Sample("java", run, times[run], OptionalLong.of(5000)));
            samples.add(new ProcessBenchmark.Sample("jruby", run, times[run], OptionalLong.empty()));
        }
        ProcessBenchmark.writeCsv(samples, processes.resolve("process.csv"));
        Files.writeString(processes.resolve("process-info.properties"), "vmVersion=21.0.1+1\njvmArgs=" + processJvmArgs + "\n");
        for (String implementation : ProcessBenchmark.IMPLEMENTATIONS) {
            Files.copy(directory.resolve(implementation + ".env.properties"),
                    processes.resolve("process-" + implementation + ".env.properties"));
        }

    }

    @Test
    void showsProcessResultsWithTheMeasurementMethod() throws IOException {
        writeProcessResults("-Xmx512m");

        String report = report();

        assertTrue(report.contains("|Total process time (ms) |java |2 |100.000 |200.000 |300.000"), report);
        assertTrue(report.contains("|Peak RSS (MiB) |java |2 |4.883 |4.883 |4.883"), report);
        assertTrue(report.contains("|Peak RSS (MiB) |jruby |0 |not available"), report);
        assertTrue(report.contains("Measurement method::"), report);
        assertTrue(report.contains("VmHWM"), report);
    }

    // Adds java-native samples to the process results of the JVM implementations.
    private void writeNativeResults() throws IOException {
        writeProcessResults("-Xmx512m");
        Path processes = directory.resolve("processes");
        List<ProcessBenchmark.Sample> samples =
                new ArrayList<>(ProcessBenchmark.readCsv(processes.resolve("process.csv")));
        samples.add(new ProcessBenchmark.Sample(ProcessBenchmark.NATIVE, 1, 8, OptionalLong.of(2048)));
        ProcessBenchmark.writeCsv(samples, processes.resolve("process.csv"));
        Files.writeString(processes.resolve("process-info.properties"),
                "nativeArgs=-Xmx512m\n", StandardOpenOption.APPEND);
        Path environment = processes.resolve("process-java-native.env.properties");
        Files.copy(directory.resolve("java.env.properties"), environment);
        Files.writeString(environment, "\nnativeImage=native-image 25\nnativeBuildArgs=--gc=serial\n",
                StandardOpenOption.APPEND);
    }

    @Test
    void showsTheNativeProcessResults() throws IOException {
        writeNativeResults();

        String report = report();

        assertTrue(report.contains("|Total process time (ms) |java-native |1 |8.000 |8.000 |8.000"), report);
        assertTrue(report.contains("|Peak RSS (MiB) |java-native |1 |2.000 |2.000 |2.000"), report);
        assertTrue(report.contains("Native Image:: native-image 25\n"), report);
        assertTrue(report.contains("Build options:: `--gc=serial`\n"), report);
        assertTrue(report.contains("Run options:: `-Xmx512m`\n"), report);
        assertTrue(report.contains("uses the Serial garbage collector"), report);
    }

    @Test
    void showsTheNativeResultsInTheSummary() throws IOException {
        writeNativeResults();

        String summary = ComparisonReport.summary(directory, directory.resolve("processes"));

        assertTrue(summary.contains("| Total process time (ms) | java-native | 1 | 8.000 |"), summary);
        assertTrue(summary.contains("`java-native` uses the Serial GC"), summary);
    }

    @Test
    void stopsIfTheNativeExecutableUsesOtherDependencies() throws IOException {
        writeNativeResults();
        Path environment = directory.resolve("processes/process-java-native.env.properties");
        Files.writeString(environment, Files.readString(environment).replace("-java:1", "-java:2"));

        assertThrows(IllegalStateException.class, this::report);
    }

    @Test
    void doesNotShowNativeValuesWithoutNativeResults() throws IOException {
        writeProcessResults("-Xmx512m");

        assertFalse(report().contains("java-native"));
        assertFalse(ComparisonReport.summary(directory, directory.resolve("processes")).contains("java-native"));
    }

    @Test
    void makesAMarkdownSummaryOfTheTimeTables() throws IOException {
        writeProcessResults("-Xmx512m");

        String summary = ComparisonReport.summary(directory, directory.resolve("processes"));

        assertTrue(summary.contains("| convertString | avgt | ms/op | 1.250 | 2.500 |\n"), summary);
        assertTrue(summary.contains("| Total process time (ms) | java | 2 | 100.000 | 200.000 | 300.000 |\n"), summary);
        assertTrue(summary.contains("| Peak RSS (MiB) | jruby | 0 | not available |"), summary);
    }

    @Test
    void makesASummaryWithoutProcessResults() throws IOException {
        String summary = ComparisonReport.summary(directory, directory.resolve("processes"));

        assertTrue(summary.contains("| convertString |"), summary);
        assertTrue(summary.contains("There are no process results."), summary);
    }

    @Test
    void writesTheSummaryNextToTheReport() throws IOException {
        Path output = directory.resolve("out/comparison.adoc");

        ComparisonReport.main(new String[] {directory.toString(), directory.resolve("processes").toString(),
                output.toString()});

        assertTrue(Files.readString(output.resolveSibling("summary.md")).startsWith("### Time"));
    }

    @Test
    void ignoresTheOrderOfTheMemoryOptions() throws IOException {
        for (String implementation : ProcessBenchmark.IMPLEMENTATIONS) {
            Path file = directory.resolve(implementation + ".json");
            Files.writeString(file, Files.readString(file).replace("\"-Xmx512m\"", "\"-XX:+UseG1GC\",\"-Xmx512m\""));
        }
        writeProcessResults("-Xmx512m -XX:+UseG1GC");

        assertTrue(report().contains("|Total process time"));
    }

    @Test
    void stopsIfProcessesUseOtherMemoryOptions() throws IOException {
        writeProcessResults("-Xmx1g");

        assertThrows(IllegalStateException.class, this::report);
    }
}
