package com.example.benchmark.jmh;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import com.example.asciidoctor.AsciidocConverter;
import org.asciidoctor.ast.Document;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Fork(3)
@Warmup(iterations = 5, time = 5)
@Measurement(iterations = 5, time = 5)
public class WarmBenchmark {

    private static final String SMALL_DOCUMENT = "Hello, *AsciidoctorJ*!";

    @Param("build/benchmark-input/features.adoc")
    public String input;

    @Param("build/jmh-output/default")
    public String outputDir;

    private AsciidocConverter converter;

    @Setup(Level.Trial)
    public void createConverter() {
        converter = new AsciidocConverter();
    }

    @TearDown(Level.Trial)
    public void closeConverter() {
        converter.close();
    }

    @Benchmark
    public String convertString() {
        return converter.toHtml(SMALL_DOCUMENT);
    }

    @Benchmark
    public Document loadDocument() {
        return converter.load(Path.of(input));
    }

    @Benchmark
    public Path convertShowcase() {
        return converter.convertFile(Path.of(input), Path.of(outputDir));
    }
}
