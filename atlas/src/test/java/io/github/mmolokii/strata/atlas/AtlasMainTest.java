package io.github.mmolokii.strata.atlas;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mmolokii.strata.core.StrataVersion;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AtlasMainTest {

    @Test
    void printsTheVersionFirst() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream original = System.out;
        System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        try {
            AtlasMain.main(new String[0]);
        } finally {
            System.setOut(original);
        }
        String output = buffer.toString(StandardCharsets.UTF_8);
        assertTrue(output.startsWith("Strata Atlas, " + StrataVersion.describe()), output);
    }
}
