package io.github.mmolokii.strata.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CoreModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("core", CoreModule.NAME);
        assertEquals(List.of(), CoreModule.upstream());
    }
}
