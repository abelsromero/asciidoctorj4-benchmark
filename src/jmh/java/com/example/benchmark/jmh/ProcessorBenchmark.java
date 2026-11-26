package com.example.benchmark.jmh;

import java.util.concurrent.TimeUnit;

import com.example.asciidoctor.AsciidocConverter;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

// Creation and close of a processor in a warm JVM. The time of each benchmark does not include the other step,
// which runs for each invocation in a fixture. The profilers include the two steps.
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Fork(3)
@Warmup(iterations = 5, time = 5)
@Measurement(iterations = 5, time = 5)
public class ProcessorBenchmark {

    @State(Scope.Thread)
    public static class CreatedProcessor {

        AsciidocConverter converter;

        @TearDown(Level.Invocation)
        public void close() {
            converter.close();
        }
    }

    @State(Scope.Thread)
    public static class OpenProcessor {

        AsciidocConverter converter;

        @Setup(Level.Invocation)
        public void create() {
            converter = new AsciidocConverter();
        }
    }

    @Benchmark
    public AsciidocConverter createProcessor(CreatedProcessor processor) {
        processor.converter = new AsciidocConverter();
        return processor.converter;
    }

    // Closes a processor that did no conversion.
    @Benchmark
    public AsciidocConverter closeProcessor(OpenProcessor processor) {
        processor.converter.close();
        return processor.converter;
    }
}
