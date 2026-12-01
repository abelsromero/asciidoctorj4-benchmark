package com.example.benchmark;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Properties;
import java.util.function.Function;

// Measures FeaturesShowcase processes from outside, without JMH.
public class ProcessBenchmark {

    static final List<String> IMPLEMENTATIONS = List.of("java", "jruby");

    // The optional native executable of the java implementation. It has no JMH results.
    static final String NATIVE = "java-native";

    // Run 0 is a warm-up run. It decreases the effect of an empty file cache.
    record Sample(String implementation, int run, double totalMillis, OptionalLong peakRssKiB) {

        boolean warmup() {
            return run == 0;
        }
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        int runs = Integer.parseInt(args[0]);
        Path input = Path.of(args[1]);
        Path reportDir = Path.of(args[2]);
        Path workDir = Path.of(args[3]);

        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> jvmArgs = Arrays.asList(System.getProperty("childJvmArgs").split(" "));

        Map<String, Function<Path, List<String>>> commands = new LinkedHashMap<>();
        for (String implementation : IMPLEMENTATIONS) {
            String classpath = System.getProperty("classpath." + implementation);
            commands.put(implementation, rssFile -> {
                List<String> command = new ArrayList<>();
                command.add(java);
                command.addAll(jvmArgs);
                command.addAll(List.of("-cp", classpath, ProcessProbe.class.getName(), rssFile.toString(),
                        input.toString(), workDir.resolve(implementation).toString()));
                return command;
            });
        }

        String nativeExecutable = System.getProperty("nativeExecutable");
        List<String> nativeArgs = nativeArgs(jvmArgs);
        if (nativeExecutable != null) {
            commands.put(NATIVE, rssFile -> {
                List<String> command = new ArrayList<>();
                command.add(nativeExecutable);
                command.addAll(nativeArgs);
                command.addAll(List.of(rssFile.toString(), input.toString(), workDir.resolve(NATIVE).toString()));
                return command;
            });
        }

        Files.createDirectories(reportDir);
        Path csv = reportDir.resolve("process.csv");
        // A failed measurement must not leave results of an earlier measurement.
        Files.deleteIfExists(csv);

        List<Sample> samples = measure(commands, runs, workDir);

        writeCsv(samples, csv);
        Properties info = new Properties();
        info.setProperty("jdkVersion", System.getProperty("java.version"));
        info.setProperty("vmVersion", System.getProperty("java.vm.version"));
        info.setProperty("vmVendor", System.getProperty("java.vm.vendor"));
        info.setProperty("jvmArgs", String.join(" ", jvmArgs));
        if (nativeExecutable != null) {
            info.setProperty("nativeArgs", String.join(" ", nativeArgs));
        }
        try (Writer writer = Files.newBufferedWriter(reportDir.resolve("process-info.properties"))) {
            info.store(writer, null);
        }
        System.out.println("Process results: " + csv.toAbsolutePath());
    }

    // A native executable accepts only the heap options. Its garbage collector is set when it is built.
    static List<String> nativeArgs(List<String> jvmArgs) {
        return jvmArgs.stream().filter(argument -> argument.startsWith("-Xm")).toList();
    }

    // Each command gets the file to which the process writes its peak RSS.
    // The implementations alternate, to decrease the effect of changes in system load.
    static List<Sample> measure(Map<String, Function<Path, List<String>>> commands, int runs, Path workDir)
            throws IOException, InterruptedException {
        if (runs < 1) {
            throw new IllegalArgumentException("The number of runs must be 1 or more: " + runs);
        }
        Files.createDirectories(workDir);
        List<Sample> samples = new ArrayList<>();
        for (int run = 0; run <= runs; run++) {
            for (var entry : commands.entrySet()) {
                samples.add(measureOne(entry.getKey(), run, entry.getValue(), workDir));
            }
        }
        return samples;
    }

    private static Sample measureOne(String implementation, int run, Function<Path, List<String>> command,
            Path workDir) throws IOException, InterruptedException {
        Path rssFile = workDir.resolve(implementation + ".rss");
        Path logFile = workDir.resolve(implementation + ".log");
        Files.deleteIfExists(rssFile);
        ProcessBuilder builder = new ProcessBuilder(command.apply(rssFile))
                .redirectErrorStream(true)
                .redirectOutput(logFile.toFile());

        long start = System.nanoTime();
        int exitCode = builder.start().waitFor();
        double millis = (System.nanoTime() - start) / 1_000_000.0;

        if (exitCode != 0) {
            throw new IllegalStateException("The " + implementation + " process failed with exit code " + exitCode
                    + ":" + System.lineSeparator() + Files.readString(logFile));
        }
        String rss = Files.exists(rssFile) ? Files.readString(rssFile).strip() : "";
        return new Sample(implementation, run, millis,
                rss.isEmpty() ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(rss)));
    }

    static void writeCsv(List<Sample> samples, Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("implementation,run,warmup,total_ms,peak_rss_kib");
        for (Sample sample : samples) {
            lines.add(String.join(",", sample.implementation(), Integer.toString(sample.run()),
                    Boolean.toString(sample.warmup()), Double.toString(sample.totalMillis()),
                    sample.peakRssKiB().isPresent() ? Long.toString(sample.peakRssKiB().getAsLong()) : ""));
        }
        Files.write(file, lines);
    }

    static List<Sample> readCsv(Path file) throws IOException {
        return Files.readAllLines(file).stream()
                .skip(1)
                .map(line -> line.split(",", -1))
                .map(fields -> new Sample(fields[0], Integer.parseInt(fields[1]), Double.parseDouble(fields[3]),
                        fields[4].isEmpty() ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(fields[4]))))
                .toList();
    }
}
