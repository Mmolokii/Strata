package io.github.mmolokii.strata.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class AppModuleTest {

    @Test
    void namesItsUpstreamModules() {
        assertEquals("app", AppModule.NAME);
        assertEquals(List.of("core", "client", "server", "protocol"), AppModule.upstream());
    }
}
