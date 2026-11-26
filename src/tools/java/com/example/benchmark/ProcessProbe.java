package com.example.benchmark;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import com.example.asciidoctor.FeaturesShowcase;

// Runs FeaturesShowcase, then writes the peak RSS of this process to the file in the first argument.
// The file stays empty if the value is not available.
public class ProcessProbe {

    public static void main(String[] args) throws IOException {
        FeaturesShowcase.main(Arrays.copyOfRange(args, 1, args.length));

        var peak = VmHwm.readKiB(Path.of("/proc/self/status"));
        Files.writeString(Path.of(args[0]), peak.isPresent() ? Long.toString(peak.getAsLong()) : "");
    }
}
