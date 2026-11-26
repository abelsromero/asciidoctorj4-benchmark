package com.example.benchmark;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Reads the peak resident set size (RSS) of a process. It is available only on Linux.
final class VmHwm {

    // The kernel writes "kB", but the unit is 1024 bytes.
    private static final Pattern LINE = Pattern.compile("(?m)^VmHWM:\\s+(\\d+)\\s+kB$");

    private VmHwm() {
    }

    static OptionalLong parseKiB(String status) {
        Matcher matcher = LINE.matcher(status);
        return matcher.find() ? OptionalLong.of(Long.parseLong(matcher.group(1))) : OptionalLong.empty();
    }

    static OptionalLong readKiB(Path statusFile) throws IOException {
        return Files.isReadable(statusFile) ? parseKiB(Files.readString(statusFile)) : OptionalLong.empty();
    }
}
