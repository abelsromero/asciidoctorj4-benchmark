package com.example.asciidoctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FeaturesShowcaseTest {

    @TempDir
    static Path outputDir;

    private static String html;

    @BeforeAll
    static void convert() throws IOException {
        FeaturesShowcase.main(new String[] {"docs/features/features.adoc", outputDir.toString()});
        html = Files.readString(outputDir.resolve("features.html"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "id=\"toc\" class=\"toc2\"",
            "<sub>2</sub>",
            "class=\"footnote\"",
            "class=\"ulist checklist\"",
            "class=\"qlist qanda\"",
            "class=\"admonitionblock warning\"",
            "class=\"exampleblock\"",
            "class=\"sidebarblock\"",
            "class=\"quoteblock\"",
            "class=\"verseblock\"",
            "<details>",
            "id=\"passthrough\"",
            "class=\"conum\"",
            "public String greet(String name)",
            "colspan=\"2\"",
            "rowspan=\"2\"",
            "<tfoot>",
            "data:image/svg+xml;base64,",
            "<kbd>Ctrl</kbd>",
            "class=\"menuseq\"",
            "class=\"stemblock\"",
            "The table of contents shows three levels.",
            "Counter values: 1, 2, 3.",
            "Included Subsection",
            "Appendix A: Extra Information",
            "<a id=\"asciidoc\"></a>"
    })
    void rendersFeature(String expected) {
        assertTrue(html.contains(expected), () -> "Missing in output: " + expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "comment does not show",
            "only in DocBook output",
            "tag::greet"
    })
    void hidesContent(String unexpected) {
        assertFalse(html.contains(unexpected), () -> "Found in output: " + unexpected);
    }

    // The showcase includes a file that does not exist, on purpose.
    @Test
    void showsOnlyTheExpectedUnresolvedDirective() {
        List<String> unresolved = html.lines()
                .filter(line -> line.contains("Unresolved directive"))
                .toList();

        assertEquals(1, unresolved.size(), unresolved::toString);
        assertTrue(unresolved.get(0).contains("include::missing.adoc[]"), unresolved::toString);
    }

    @Test
    void logsOnlyTheMissingInclude() {
        try (AsciidocConverter converter = new AsciidocConverter()) {
            List<String> messages = new CopyOnWriteArrayList<>();
            converter.addLogHandler(record -> messages.add(record.getMessage()));

            converter.convertFile(Path.of("docs/features/features.adoc"), outputDir.resolve("logs"));

            assertEquals(1, messages.size(), messages::toString);
            assertTrue(messages.get(0).startsWith("include file not found:"), messages::toString);
            assertTrue(messages.get(0).endsWith("missing.adoc"), messages::toString);
        }
    }
}
