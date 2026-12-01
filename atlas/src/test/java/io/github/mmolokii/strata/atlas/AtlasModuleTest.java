package io.github.mmolokii.strata.atlas;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class AtlasModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("atlas", AtlasModule.NAME);
        assertEquals(List.of("core", "geology", "world"), AtlasModule.upstream());
    }
}
