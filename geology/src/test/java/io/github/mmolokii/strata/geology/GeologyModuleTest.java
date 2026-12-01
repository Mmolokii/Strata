package io.github.mmolokii.strata.geology;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class GeologyModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("geology", GeologyModule.NAME);
        assertEquals(List.of("core"), GeologyModule.upstream());
    }
}
