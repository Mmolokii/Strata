package io.github.mmolokii.strata.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class WorldModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("world", WorldModule.NAME);
        assertEquals(List.of("core", "geology"), WorldModule.upstream());
    }
}
