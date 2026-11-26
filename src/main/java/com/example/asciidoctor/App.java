package com.example.asciidoctor;

import java.nio.file.Path;

public class App {

    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("Usage: App <source.adoc> <output-dir>");
            System.exit(1);
        }

        try (AsciidocConverter converter = new AsciidocConverter()) {
            System.out.println(converter.toHtml("Hello, *AsciidoctorJ*!"));

            Path output = converter.convertFile(Path.of(args[0]), Path.of(args[1]));
            System.out.println("Generated: " + output.toAbsolutePath());
        }
    }
}
