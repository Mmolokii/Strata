package io.github.mmolokii.strata.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class RenderModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("render", RenderModule.NAME);
        assertEquals(List.of("core"), RenderModule.upstream());
    }
}
