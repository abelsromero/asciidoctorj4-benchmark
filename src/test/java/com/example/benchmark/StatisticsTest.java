package com.example.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class StatisticsTest {

    @Test
    void calculatesValuesForAnOddCount() {
        assertEquals(new Statistics(1, 3, 10), Statistics.of(10, 1, 3));
    }

    @Test
    void calculatesTheMedianForAnEvenCount() {
        assertEquals(new Statistics(1, 2.5, 4), Statistics.of(4, 2, 3, 1));
    }

    @Test
    void needsValues() {
        assertThrows(IllegalArgumentException.class, () -> Statistics.of());
    }
}
