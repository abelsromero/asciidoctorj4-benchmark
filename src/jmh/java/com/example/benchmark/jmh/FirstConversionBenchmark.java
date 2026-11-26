package com.example.benchmark.jmh;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import com.example.asciidoctor.AsciidocConverter;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

// The first conversion in a new JVM. No code must use AsciidoctorJ before the benchmark method.
@State(Scope.Benchmark)
@BenchmarkMode(Mode.SingleShotTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Fork(value = 20, warmups = 1)
@Warmup(iterations = 0)
@Measurement(iterations = 1)
public class FirstConversionBenchmark {

    @Param("build/benchmark-input/features.adoc")
    public String input;

    @Param("build/jmh-output/default")
    public String outputDir;

    @Benchmark
    public Path firstConversion() {
        try (AsciidocConverter converter = new AsciidocConverter()) {
            return converter.convertFile(Path.of(input), Path.of(outputDir));
        }
    }
}
