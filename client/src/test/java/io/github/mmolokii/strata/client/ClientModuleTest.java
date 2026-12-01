package io.github.mmolokii.strata.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClientModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("client", ClientModule.NAME);
        assertEquals(List.of("core", "protocol", "render"), ClientModule.upstream());
    }
}
