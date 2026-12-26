package io.github.mmolokii.strata.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.mmolokii.strata.core.StrataVersion;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class StrataMainTest {

    @Test
    void versionFlagPrintsOnlyTheVersion() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int status =
                StrataMain.run(
                        new String[] {"--version"},
                        new PrintStream(buffer, true, StandardCharsets.UTF_8));
        assertEquals(0, status);
        assertEquals(
                StrataVersion.describe() + System.lineSeparator(),
                buffer.toString(StandardCharsets.UTF_8));
    }
}
