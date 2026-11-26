package com.example.asciidoctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BenchmarkInputTest {

    private static final Path INPUT = Path.of(System.getProperty("benchmarkInput"));

    @Test
    void differsFromShowcaseOnlyInTheMissingInclude() throws IOException {
        List<String> expected = new ArrayList<>(Files.readAllLines(Path.of("docs/features/features.adoc")));
        assertTrue(expected.remove("include::missing.adoc[]"));

        assertEquals(expected, Files.readAllLines(INPUT));
    }

    @Test
    void convertsAndLoadsWithoutLogMessages(@TempDir Path outputDir) throws IOException {
        try (AsciidocConverter converter = new AsciidocConverter()) {
            List<String> messages = new CopyOnWriteArrayList<>();
            converter.addLogHandler(record -> messages.add(record.getMessage()));

            converter.load(INPUT);
            String html = Files.readString(converter.convertFile(INPUT, outputDir));

            assertTrue(messages.isEmpty(), messages::toString);
            assertTrue(html.contains("Included Subsection"));
        }
    }
}
