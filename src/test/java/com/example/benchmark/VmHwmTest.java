package com.example.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VmHwmTest {

    @Test
    void readsPeakFromStatusText() {
        String status = "Name:\tjava\nVmPeak:\t  999 kB\nVmHWM:\t  123456 kB\nVmRSS:\t  1000 kB\n";

        assertEquals(OptionalLong.of(123456), VmHwm.parseKiB(status));
    }

    @Test
    void givesNoValueIfTextHasNoPeak() {
        assertEquals(OptionalLong.empty(), VmHwm.parseKiB("Name:\tjava\n"));
    }

    @Test
    void givesNoValueWithoutProcFile(@TempDir Path directory) throws IOException {
        assertEquals(OptionalLong.empty(), VmHwm.readKiB(directory.resolve("status")));
    }
}
