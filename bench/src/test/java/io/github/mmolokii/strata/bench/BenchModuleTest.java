package io.github.mmolokii.strata.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BenchModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("bench", BenchModule.NAME);
        assertEquals(
                List.of("core", "geology", "world", "server", "protocol"), BenchModule.upstream());
    }
}
