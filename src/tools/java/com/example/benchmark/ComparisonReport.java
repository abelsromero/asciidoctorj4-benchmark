package com.example.benchmark;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Properties;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.example.benchmark.JmhResult.Metric;

// Makes one AsciiDoc report that compares the results of the two implementations.
public class ComparisonReport {

    // This total is not the peak memory of the JVM. Thus, the report does not show it.
    private static final String HIDDEN_METRIC = "mempool.total.used";

    private static final String DEFINITIONS = """
            == Definitions of the Memory Values

            All JMH values come from the forked JVM. That JVM also runs JMH code. `KiB` is 1024 bytes.

            `gc.alloc.rate.norm` (B/op)::
            Heap bytes that the JVM allocates for each benchmark operation.
            It includes objects that the garbage collector (GC) removes later.
            It is not the memory that stays in use, and it is not a peak.
            This is the primary memory value to compare the implementations.

            `gc.alloc.rate` (MB/sec)::
            Heap allocation for each second. It changes also when the number of operations for each second changes.

            `gc.count` (counts) and `gc.time` (ms)::
            Number and time of the garbage collections during the measurement.

            `mempool.<pool>.used` (KiB)::
            Peak of the used bytes in one memory pool. JMH resets the peak before each iteration.
            The result is the maximum across the iterations.
            The pools reach their peaks at different times. Do not add them.
            `Compressed Class Space` is a part of `Metaspace`.
            The heap size and the GC have a large effect on the heap pools.

            `mempool.total.codeheap.used` (KiB)::
            Total that JMH reports for the code areas.

            Retained memory, which is the memory that stays in use, is not measured.
            """;

    private static final String PROCESSOR_NOTE = """
            NOTE: For `createProcessor` and `closeProcessor`, only the times are separate.
            Each value in this section includes the creation and the close of a processor.
            Do not add the values of the two benchmarks.
            """;

    private static final String RSS_DEFINITION = """
            Peak resident set size (RSS)::
            Maximum physical memory that the process had in RAM at one time, from `VmHWM` in `/proc/self/status`.
            It includes more than the heap. It does not include memory in swap.
            `MiB` is 1024 KiB, or 1048576 bytes.
            """;

    // The results of the two implementations from one type of JMH run.
    private record Pair(Map<String, JmhResult> java, Map<String, JmhResult> jruby, Properties javaEnvironment,
            Properties jrubyEnvironment) {

        JmhResult any() {
            return java.values().iterator().next();
        }
    }

    public static void main(String[] args) throws IOException {
        Path output = Path.of(args[2]);
        String report = create(Path.of(args[0]), Path.of(args[1]));
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.writeString(output, report);
        Files.writeString(output.resolveSibling("summary.md"), summary(Path.of(args[0]), Path.of(args[1])));
        System.out.println("Report: " + output.toAbsolutePath());
    }

    static String create(Path jmhDir, Path processDir) throws IOException {
        Pair timing = readPair(jmhDir).orElseThrow(() -> new IllegalStateException(
                "No JMH results in " + jmhDir + ". Run the 'jmh' task first."));
        Optional<Pair> profile = readPair(jmhDir.resolve("profile"));
        if (profile.isPresent()) {
            requireSameBuild(timing, profile.get());
        }

        StringBuilder report = new StringBuilder("= Comparison of AsciidoctorJ Java and JRuby\n:toc:\n\n");
        appendEnvironment(report, timing);
        appendTime(report, timing);
        if (profile.isPresent()) {
            appendProfile(report, profile.get());
        } else {
            report.append("== Resource Use\n\nThere are no profiler results. ")
                    .append("Run `./gradlew jmh -PjmhProfilers=gc,mempool,cl,comp`.\n\n");
        }
        appendProcesses(report, processDir, timing);
        report.append(DEFINITIONS);
        return report.toString();
    }

    // The time tables in Markdown, for the job summary of GitHub.
    // It does not examine if the results agree. Use it only after 'create'.
    static String summary(Path jmhDir, Path processDir) throws IOException {
        Pair timing = readPair(jmhDir).orElseThrow(() -> new IllegalStateException("No JMH results in " + jmhDir));
        StringBuilder summary = new StringBuilder("### Time\n\n");
        appendMarkdownRow(summary, "Benchmark", "Mode", "Unit", "java", "jruby");
        summary.append("|---|---|---|--:|--:|\n");
        // All benchmarks use the same parameters, so the summary shows only their names.
        timeRows(timing).forEach(row -> {
            row[0] = row[0].split(" ")[0];
            appendMarkdownRow(summary, row);
        });
        summary.append("\n### Total Process Time and Peak RSS\n\n");
        if (!Files.exists(processDir.resolve("process.csv"))) {
            return summary.append("There are no process results.\n").toString();
        }
        appendMarkdownRow(summary, "Value", "Implementation", "Runs", "Minimum", "Median", "Maximum");
        summary.append("|---|---|--:|--:|--:|--:|\n");
        processRows(processDir).forEach(row -> appendMarkdownRow(summary, row));
        if (hasNative(processDir)) {
            summary.append("\n`java-native` uses the Serial GC and a different JDK. It has no JMH results.\n");
        }
        return summary.toString();
    }

    private static void appendMarkdownRow(StringBuilder text, String... cells) {
        text.append("| ").append(String.join(" | ", cells)).append(" |\n");
    }

    private static Optional<Pair> readPair(Path directory) throws IOException {
        Path java = directory.resolve("java.json");
        Path jruby = directory.resolve("jruby.json");
        if (!Files.exists(java) && !Files.exists(jruby)) {
            return Optional.empty();
        }
        for (Path file : List.of(java, jruby)) {
            if (!Files.exists(file)) {
                throw new IllegalStateException("Missing result file " + file);
            }
        }
        Pair pair = new Pair(JmhResult.read(java), JmhResult.read(jruby),
                readProperties(directory.resolve("java.env.properties")),
                readProperties(directory.resolve("jruby.env.properties")));
        requireAgreement(pair, directory);
        return Optional.of(pair);
    }

    private static void requireAgreement(Pair pair, Path directory) {
        String where = " (" + directory + ")";
        requireEqual("benchmarks" + where, pair.java().keySet(), pair.jruby().keySet());
        pair.java().forEach((name, java) -> {
            JmhResult jruby = pair.jruby().get(name);
            java.settings().forEach((setting, value) ->
                    requireEqual(setting + " of " + name + where, value, jruby.settings().get(setting)));
            requireEqual("JVM options of " + name + where, comparable(java.jvmArgs()), comparable(jruby.jvmArgs()));
            requireEqual("unit of " + name + where, java.score().unit(), jruby.score().unit());
        });
        for (String key : List.of("os", "processors")) {
            requireEqual(key + where, pair.javaEnvironment().getProperty(key),
                    pair.jrubyEnvironment().getProperty(key));
        }
        requireEqual("asciidoctorj-api version" + where, apiVersion(pair.javaEnvironment()),
                apiVersion(pair.jrubyEnvironment()));
    }

    // The time results and the profiler results must come from the same JDK and dependencies.
    private static void requireSameBuild(Pair timing, Pair profile) {
        for (String setting : List.of("jdkVersion", "vmName", "vmVersion", "jvm")) {
            requireEqual(setting + " of the time and profiler results",
                    timing.any().settings().get(setting), profile.any().settings().get(setting));
        }
        requireEqual("JVM options of the time and profiler results",
                comparable(timing.any().jvmArgs()), comparable(profile.any().jvmArgs()));
        requireEqual("Java dependencies of the time and profiler results",
                timing.javaEnvironment(), profile.javaEnvironment());
        requireEqual("JRuby dependencies of the time and profiler results",
                timing.jrubyEnvironment(), profile.jrubyEnvironment());
    }

    // The path of the GC log is different for each implementation.
    private static List<String> comparable(List<String> jvmArgs) {
        return jvmArgs.stream().filter(argument -> !argument.startsWith("-Xlog:")).toList();
    }

    private static String apiVersion(Properties environment) {
        return Stream.of(environment.getProperty("dependencies", "").split(", "))
                .filter(dependency -> dependency.contains(":asciidoctorj-api:"))
                .collect(Collectors.joining());
    }

    private static void requireEqual(String what, Object first, Object second) {
        if (!Objects.equals(first, second)) {
            throw new IllegalStateException("The results do not agree about the " + what + ": "
                    + first + " and " + second);
        }
    }

    private static Properties readProperties(Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        return properties;
    }

    private static void appendEnvironment(StringBuilder report, Pair timing) {
        JmhResult result = timing.any();
        List<String> jvmArgs = comparable(result.jvmArgs());
        report.append("== Environment\n\n");
        report.append("JDK:: ").append(result.settings().get("jdkVersion")).append(", ")
                .append(result.settings().get("vmName")).append(' ')
                .append(result.settings().get("vmVersion")).append('\n');
        report.append("JVM path:: `").append(result.settings().get("jvm")).append("`\n");
        report.append("JVM options:: `").append(String.join(" ", jvmArgs)).append("`\n");
        report.append("JMH:: ").append(result.settings().get("jmhVersion")).append('\n');
        report.append("Operating system:: ").append(timing.javaEnvironment().getProperty("os")).append('\n');
        report.append("Processors:: ").append(timing.javaEnvironment().getProperty("processors")).append('\n');
        report.append("Dependencies (java):: ")
                .append(timing.javaEnvironment().getProperty("dependencies")).append('\n');
        report.append("Dependencies (jruby):: ")
                .append(timing.jrubyEnvironment().getProperty("dependencies")).append("\n\n");
        if (jvmArgs.stream().noneMatch(argument -> argument.startsWith("-Xmx"))) {
            report.append("WARNING: The heap size was not set. ")
                    .append("Do not use the memory values for a final comparison.\n\n");
        }
        if (jvmArgs.stream().noneMatch(argument -> argument.matches("-XX:\\+Use\\w+GC"))) {
            report.append("NOTE: The garbage collector was not set. The JVM selected it.\n\n");
        }
    }

    private static void appendTime(StringBuilder report, Pair timing) {
        report.append("== Time\n\nThese values come from runs without profilers and GC logs. ")
                .append("The error is the value that JMH reports.\n\n");
        appendTableStart(report, "Benchmark", "Mode");
        timeRows(timing).forEach(row -> appendRow(report, row));
        report.append("|===\n\n");
    }

    private static List<String[]> timeRows(Pair timing) {
        return timing.java().entrySet().stream()
                .map(entry -> new String[] {entry.getKey(), entry.getValue().settings().get("mode"),
                        entry.getValue().score().unit(), formatTime(entry.getValue().score()),
                        formatTime(timing.jruby().get(entry.getKey()).score())})
                .toList();
    }

    private static void appendProfile(StringBuilder report, Pair profile) {
        report.append("== Resource Use\n\nThese values come from runs with profilers. ")
                .append("The report does not show the times of these runs.\n\n");
        if (profile.java().keySet().stream().anyMatch(name -> name.split(" ")[0].equals("closeProcessor"))) {
            report.append(PROCESSOR_NOTE).append('\n');
        }
        appendMetrics(report, profile, "Memory Allocation and GC", metric -> metric.startsWith("gc."));
        appendMetrics(report, profile, "Peak Use of Memory Pools",
                metric -> metric.startsWith("mempool.") && !metric.equals(HIDDEN_METRIC));
        appendMetrics(report, profile, "Class Loading and JIT Compilation",
                metric -> metric.startsWith("class.") || metric.startsWith("compiler."));
    }

    private static void appendMetrics(StringBuilder report, Pair profile, String title, Predicate<String> selected) {
        StringBuilder rows = new StringBuilder();
        profile.java().forEach((name, java) -> {
            JmhResult jruby = profile.jruby().get(name);
            var metrics = new TreeSet<>(java.secondaryMetrics().keySet());
            metrics.addAll(jruby.secondaryMetrics().keySet());
            metrics.stream().filter(selected).forEach(metric -> {
                Metric first = java.secondaryMetrics().get(metric);
                Metric second = jruby.secondaryMetrics().get(metric);
                appendRow(rows, name, "`" + metric + "`", (first != null ? first : second).unit(),
                        format(first), format(second));
            });
        });
        if (!rows.isEmpty()) {
            report.append("=== ").append(title).append("\n\n");
            appendTableStart(report, "Benchmark", "Metric");
            report.append(rows).append("|===\n\n");
        }
    }

    private static void appendProcesses(StringBuilder report, Path processDir, Pair timing) throws IOException {
        report.append("== Total Process Time and Peak RSS\n\n");
        Path csv = processDir.resolve("process.csv");
        if (!Files.exists(csv)) {
            report.append("There are no process results. Run `./gradlew processBenchmark`.\n\n");
            return;
        }
        Properties info = readProperties(processDir.resolve("process-info.properties"));
        requireEqual("JDK of the JMH and process results",
                timing.any().settings().get("vmVersion"), info.getProperty("vmVersion"));
        requireEqual("heap and GC options of the JMH and process results",
                memoryOptions(timing.any().jvmArgs()), memoryOptions(List.of(info.getProperty("jvmArgs").split(" "))));
        requireEqual("Java dependencies of the JMH and process results", timing.javaEnvironment(),
                readProperties(processDir.resolve("process-java.env.properties")));
        requireEqual("JRuby dependencies of the JMH and process results", timing.jrubyEnvironment(),
                readProperties(processDir.resolve("process-jruby.env.properties")));

        report.append("Measurement method:: Each run starts a new process, without JMH, ")
                .append("which converts the showcase input one time with `FeaturesShowcase`.\n");
        report.append("Total time:: Measured outside of the process, from its start to its exit.\n");
        report.append("RSS source:: The process reads its own `VmHWM` after the conversion, before the process stops.\n");
        report.append("Runs:: The table does not include the warm-up run of each implementation.\n\n");
        if (hasNative(processDir)) {
            appendNative(report, processDir, info, timing);
        }
        report.append("[cols=\"2,1,1,1,1,1\",options=\"header\"]\n|===\n")
                .append("|Value |Implementation |Runs |Minimum |Median |Maximum\n\n");
        processRows(processDir).forEach(row -> appendRow(report, row));
        report.append("|===\n\n").append(RSS_DEFINITION).append('\n');
    }

    private static boolean hasNative(Path processDir) throws IOException {
        return ProcessBenchmark.readCsv(processDir.resolve("process.csv")).stream()
                .anyMatch(sample -> sample.implementation().equals(ProcessBenchmark.NATIVE));
    }

    private static void appendNative(StringBuilder report, Path processDir, Properties info, Pair timing)
            throws IOException {
        Properties environment = readProperties(processDir.resolve("process-java-native.env.properties"));
        requireEqual("dependencies of the java and java-native results",
                timing.javaEnvironment().getProperty("dependencies"), environment.getProperty("dependencies"));
        report.append("=== Native Executable\n\n");
        report.append("`java-native` is a GraalVM Native Image of the `java` implementation. ")
                .append("It has no JMH results.\n\n");
        report.append("Native Image:: ").append(environment.getProperty("nativeImage")).append('\n');
        report.append("Build options:: `").append(environment.getProperty("nativeBuildArgs")).append("`\n");
        String runtimeArgs = info.getProperty("nativeArgs", "");
        report.append("Run options:: ").append(runtimeArgs.isEmpty() ? "none" : "`" + runtimeArgs + "`")
                .append("\n\n");
        report.append("CAUTION: `java-native` uses the Serial garbage collector, and its class library comes from ")
                .append("the GraalVM JDK. The `java` and `jruby` processes can use a different collector and JDK. ")
                .append("Thus, the differences are not only the effect of native compilation.\n\n");
    }

    // Gradle can change the order of the options.
    private static List<String> memoryOptions(List<String> jvmArgs) {
        return jvmArgs.stream()
                .filter(argument -> argument.startsWith("-Xm") || argument.matches("-XX:\\+Use\\w+GC"))
                .sorted()
                .toList();
    }

    private static List<String[]> processRows(Path processDir) throws IOException {
        List<ProcessBenchmark.Sample> samples = ProcessBenchmark.readCsv(processDir.resolve("process.csv")).stream()
                .filter(sample -> !sample.warmup())
                .toList();
        List<String> implementations = new ArrayList<>(ProcessBenchmark.IMPLEMENTATIONS);
        if (samples.stream().anyMatch(sample -> sample.implementation().equals(ProcessBenchmark.NATIVE))) {
            implementations.add(ProcessBenchmark.NATIVE);
        }
        List<String[]> rows = new ArrayList<>();
        for (String implementation : implementations) {
            rows.add(statisticsRow("Total process time (ms)", implementation, samples.stream()
                    .filter(sample -> sample.implementation().equals(implementation))
                    .mapToDouble(ProcessBenchmark.Sample::totalMillis)
                    .toArray()));
        }
        for (String implementation : implementations) {
            rows.add(statisticsRow("Peak RSS (MiB)", implementation, samples.stream()
                    .filter(sample -> sample.implementation().equals(implementation))
                    .map(ProcessBenchmark.Sample::peakRssKiB)
                    .filter(OptionalLong::isPresent)
                    .mapToDouble(sample -> sample.getAsLong() / 1024.0)
                    .toArray()));
        }
        return rows;
    }

    private static String[] statisticsRow(String label, String implementation, double[] values) {
        if (values.length == 0) {
            return new String[] {label, implementation, "0", "not available", "not available", "not available"};
        }
        Statistics statistics = Statistics.of(values);
        return new String[] {label, implementation, Integer.toString(values.length), number(statistics.minimum()),
                number(statistics.median()), number(statistics.maximum())};
    }

    private static void appendTableStart(StringBuilder report, String first, String second) {
        report.append("[cols=\"2,3,1,2,2\",options=\"header\"]\n|===\n|")
                .append(first).append(" |").append(second).append(" |Unit |java |jruby\n\n");
    }

    private static void appendRow(StringBuilder report, String... cells) {
        for (String cell : cells) {
            report.append('|').append(cell.replace("|", "\\|")).append(' ');
        }
        report.setCharAt(report.length() - 1, '\n');
    }

    private static String format(Metric metric) {
        if (metric == null) {
            return "not reported";
        }
        String score = number(metric.score());
        return Double.isNaN(metric.error()) ? score : score + " ± " + number(metric.error());
    }

    // Some operations take much less than 0.001 ms. Three decimals would show them as zero.
    private static String formatTime(Metric metric) {
        String score = timeNumber(metric.score());
        return Double.isNaN(metric.error()) ? score : score + " ± " + timeNumber(metric.error());
    }

    private static String timeNumber(double value) {
        return value != 0 && Math.abs(value) < 0.01 ? String.format(Locale.ROOT, "%.6f", value) : number(value);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
