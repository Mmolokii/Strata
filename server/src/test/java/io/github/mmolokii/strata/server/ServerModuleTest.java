package io.github.mmolokii.strata.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ServerModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("server", ServerModule.NAME);
        assertEquals(List.of("core", "world", "protocol"), ServerModule.upstream());
    }
}
