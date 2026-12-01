package com.example.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import com.example.asciidoctor.FeaturesShowcase;

// The 'testNative' task gives the path of the executable. Other test tasks do not run these tests.
@EnabledIfSystemProperty(named = "nativeExecutable", matches = ".+")
class NativeShowcaseTest {

    @TempDir
    Path directory;

    @Test
    void makesTheSameOutputAsTheJvmAndRecordsItsPeakRss() throws Exception {
        String input = System.getProperty("benchmarkInput");
        Path nativeOutput = directory.resolve("native");
        List<String> options = ProcessBenchmark.nativeArgs(List.of("-Xms64m", "-Xmx64m"));
        Function<Path, List<String>> command = rssFile -> {
            List<String> result = new ArrayList<>();
            result.add(System.getProperty("nativeExecutable"));
            result.addAll(options);
            result.addAll(List.of(rssFile.toString(), input, nativeOutput.toString()));
            return result;
        };

        var samples = ProcessBenchmark.measure(Map.of(ProcessBenchmark.NATIVE, command), 1,
                directory.resolve("work"));
        FeaturesShowcase.main(new String[] {input, directory.resolve("jvm").toString()});

        assertEquals(Files.readString(directory.resolve("jvm/features.html")),
                Files.readString(nativeOutput.resolve("features.html")));
        if (Path.of("/proc/self/status").toFile().exists()) {
            assertTrue(samples.stream().allMatch(sample -> sample.peakRssKiB().orElse(0) > 0), samples::toString);
        }
    }
}
