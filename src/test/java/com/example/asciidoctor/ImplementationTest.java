package com.example.asciidoctor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

import org.asciidoctor.Asciidoctor;
import org.junit.jupiter.api.Test;

class ImplementationTest {

    private static final Map<String, String> PROCESSOR_CLASSES = Map.of(
            "java", "org.asciidoctor.core.api.CoreAsciidoctor",
            "jruby", "org.asciidoctor.jruby.internal.JRubyAsciidoctor");

    @Test
    void runsWithJava21() {
        int version = Runtime.version().feature();

        assertEquals(21, version);
    }

    @Test
    void classpathContainsOnlyTheExpectedImplementation() {
        String expected = PROCESSOR_CLASSES.get(System.getProperty("expectedImpl"));

        List<String> providers = ServiceLoader.load(Asciidoctor.class).stream()
                .map(provider -> provider.type().getName())
                .toList();

        assertEquals(List.of(expected), providers);
    }
}
