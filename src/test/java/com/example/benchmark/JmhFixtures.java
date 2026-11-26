package com.example.benchmark;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;

// Example JMH result files.
final class JmhFixtures {

    private JmhFixtures() {
    }

    static Map<String, Object> metric(double score, Object error, String unit) {
        return Map.of("score", score, "scoreError", error, "scoreUnit", unit);
    }

    static Map<String, Object> result(String benchmark, String implementation, double score,
            Map<String, Object> secondaryMetrics) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("benchmark", "com.example.benchmark.jmh.WarmBenchmark." + benchmark);
        result.put("mode", "avgt");
        result.put("jmhVersion", "1.37");
        result.put("jvm", "/jdk/bin/java");
        result.put("jdkVersion", "21.0.1");
        result.put("vmName", "VM");
        result.put("vmVersion", "21.0.1+1");
        result.put("forks", 3);
        result.put("jvmArgs", List.of("-Xmx512m", "-Xlog:gc*:file=" + implementation));
        result.put("params", Map.of("input", "features.adoc", "outputDir", "out/" + implementation));
        result.put("primaryMetric", metric(score, "NaN", "ms/op"));
        result.put("secondaryMetrics", secondaryMetrics);
        return result;
    }

    static void write(Path directory, String implementation, List<Map<String, Object>> results) throws IOException {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(implementation + ".json"), new Gson().toJson(results));
        Files.writeString(directory.resolve(implementation + ".env.properties"), """
                dependencies=org.asciidoctor:asciidoctorj-api:1, org.asciidoctor:asciidoctorj-%s:1
                os=Linux
                processors=4
                """.formatted(implementation));
    }
}
