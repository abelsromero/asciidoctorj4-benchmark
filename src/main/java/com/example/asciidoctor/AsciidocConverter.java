package com.example.asciidoctor;

import java.nio.file.Path;

import org.asciidoctor.Asciidoctor;
import org.asciidoctor.Options;
import org.asciidoctor.SafeMode;
import org.asciidoctor.ast.Document;
import org.asciidoctor.log.LogHandler;

public class AsciidocConverter implements AutoCloseable {

    private final Asciidoctor asciidoctor = Asciidoctor.Factory.create();

    // Returns an HTML fragment, without <html> and <body> elements.
    public String toHtml(String source) {
        Options options = Options.builder()
                .safe(SafeMode.SAFE)
                .build();
        return asciidoctor.convert(source, options);
    }

    // Writes a full HTML page to the output directory.
    // SAFE mode does not permit output outside the source directory.
    // Use UNSAFE mode only with trusted source documents.
    public Path convertFile(Path source, Path outputDir) {
        Options options = Options.builder()
                .safe(SafeMode.UNSAFE)
                .backend("html5")
                .toDir(outputDir.toAbsolutePath().toFile())
                .mkDirs(true)
                .build();
        asciidoctor.convertFile(source.toFile(), options);

        String fileName = source.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        return outputDir.resolve(fileName + ".html");
    }

    // Reads the document structure, without conversion.
    public String title(String source) {
        Document document = asciidoctor.load(source, Options.builder().build());
        return document.getDoctitle();
    }

    // Reads a file, without conversion. Relative includes use the directory of the file.
    // UNSAFE mode permits includes. Use it only with trusted source documents.
    public Document load(Path source) {
        Options options = Options.builder()
                .safe(SafeMode.UNSAFE)
                .baseDir(source.toAbsolutePath().getParent().toFile())
                .build();
        return asciidoctor.loadFile(source.toFile(), options);
    }

    // Receives the warnings and errors of the processor.
    public void addLogHandler(LogHandler handler) {
        asciidoctor.registerLogHandler(handler);
    }

    @Override
    public void close() {
        asciidoctor.close();
    }
}
