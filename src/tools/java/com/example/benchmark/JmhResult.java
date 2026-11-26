package com.example.benchmark;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// One benchmark from a JMH JSON result file.
record JmhResult(String name, Map<String, String> settings, List<String> jvmArgs, Metric score,
        Map<String, Metric> secondaryMetrics) {

    // The error is NaN if JMH reports no error.
    record Metric(double score, double error, String unit) {
    }

    private static final List<String> SETTINGS = List.of("mode", "jmhVersion", "jvm", "jdkVersion", "vmName",
            "vmVersion", "threads", "forks", "warmupIterations", "warmupTime", "warmupBatchSize",
            "measurementIterations", "measurementTime", "measurementBatchSize");

    // This parameter is different for each implementation, because each one has its own output.
    private static final String OUTPUT_PARAMETER = "outputDir";

    static Map<String, JmhResult> read(Path file) throws IOException {
        JsonArray array = JsonParser.parseString(Files.readString(file)).getAsJsonArray();
        Map<String, JmhResult> results = new TreeMap<>();
        for (JsonElement element : array) {
            JmhResult result = parse(element.getAsJsonObject());
            if (results.put(result.name(), result) != null) {
                throw new IllegalStateException("Duplicate benchmark " + result.name() + " in " + file);
            }
        }
        if (results.isEmpty()) {
            throw new IllegalStateException("No benchmark results in " + file);
        }
        return results;
    }

    private static JmhResult parse(JsonObject json) {
        String benchmark = json.get("benchmark").getAsString();
        StringBuilder name = new StringBuilder(benchmark.substring(benchmark.lastIndexOf('.') + 1));
        if (json.has("params")) {
            new TreeMap<>(json.getAsJsonObject("params").asMap()).forEach((key, value) -> {
                if (!key.equals(OUTPUT_PARAMETER)) {
                    name.append(' ').append(key).append('=').append(value.getAsString());
                }
            });
        }

        Map<String, String> settings = new LinkedHashMap<>();
        for (String setting : SETTINGS) {
            settings.put(setting, json.has(setting) ? json.get(setting).getAsString() : "");
        }

        List<String> jvmArgs = new ArrayList<>();
        json.getAsJsonArray("jvmArgs").forEach(argument -> jvmArgs.add(argument.getAsString()));

        Map<String, Metric> secondaryMetrics = new TreeMap<>();
        json.getAsJsonObject("secondaryMetrics").asMap()
                .forEach((key, value) -> secondaryMetrics.put(key, metric(value.getAsJsonObject())));

        return new JmhResult(name.toString(), settings, List.copyOf(jvmArgs),
                metric(json.getAsJsonObject("primaryMetric")), secondaryMetrics);
    }

    // JMH writes "NaN" as a string. getAsDouble reads it.
    private static Metric metric(JsonObject json) {
        return new Metric(json.get("score").getAsDouble(), json.get("scoreError").getAsDouble(),
                json.get("scoreUnit").getAsString());
    }
}
