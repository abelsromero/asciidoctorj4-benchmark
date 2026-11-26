package com.example.asciidoctor;

import java.nio.file.Path;

public class FeaturesShowcase {

    public static void main(String[] args) {
        Path source = Path.of(args.length > 0 ? args[0] : "docs/features/features.adoc");
        Path outputDir = Path.of(args.length > 1 ? args[1] : "build/docs");

        try (AsciidocConverter converter = new AsciidocConverter()) {
            Path output = converter.convertFile(source, outputDir);
            System.out.println("Generated: " + output.toAbsolutePath());
        }
    }
}
