package com.example.asciidoctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AsciidocConverterTest {

    private static AsciidocConverter converter;

    @BeforeAll
    static void setUp() {
        converter = new AsciidocConverter();
    }

    @AfterAll
    static void tearDown() {
        converter.close();
    }

    @Test
    void convertsStringToHtmlFragment() {
        String html = converter.toHtml("Hello, *AsciidoctorJ*!");

        assertTrue(html.contains("<p>Hello, <strong>AsciidoctorJ</strong>!</p>"), html);
    }

    @Test
    void convertsFileToHtmlPage(@TempDir Path tempDir) throws IOException {
        Path source = Files.writeString(tempDir.resolve("test.adoc"), "= My Title\n\nSome text.\n");

        Path output = converter.convertFile(source, tempDir.resolve("out"));

        assertEquals(tempDir.resolve("out/test.html"), output);
        String html = Files.readString(output);
        assertTrue(html.contains("<!DOCTYPE html>"), html);
        assertTrue(html.contains("<h1>My Title</h1>"), html);
    }

    @Test
    void loadsFileWithRelativeInclude(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("title.adoc"), "= Included Title\n");
        Path source = Files.writeString(tempDir.resolve("main.adoc"), "include::title.adoc[]\n\nSome text.\n");

        assertEquals("Included Title", converter.load(source).getDoctitle());
    }

    @Test
    void readsDocumentTitle() {
        assertEquals("My Title", converter.title("= My Title\n\nSome text."));
    }
}
