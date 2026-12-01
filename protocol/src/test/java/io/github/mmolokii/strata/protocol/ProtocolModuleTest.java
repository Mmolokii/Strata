package io.github.mmolokii.strata.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProtocolModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("protocol", ProtocolModule.NAME);
        assertEquals(List.of("core"), ProtocolModule.upstream());
    }
}
