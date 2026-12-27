package io.github.mmolokii.strata.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StrataVersionTest {

    @Test
    void versionComesFromTheBuild() {
        assertTrue(
                StrataVersion.version().matches("\\d+\\.\\d+\\.\\d+(-SNAPSHOT)?"),
                StrataVersion.version());
    }

    @Test
    void describeNamesVersionAndGenerator() {
        assertEquals(
                "Strata "
                        + StrataVersion.version()
                        + " (generator "
                        + StrataVersion.GENERATOR_VERSION
                        + ")",
                StrataVersion.describe());
    }

    @Test
    void readsTheVersionProperty() {
        assertEquals("1.2.3", StrataVersion.read(properties("version=1.2.3")));
    }

    @Test
    void missingResourceFailsClearly() {
        IllegalStateException e =
                assertThrows(IllegalStateException.class, () -> StrataVersion.read(null));
        assertEquals("strata-version.properties is missing from the classpath", e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "other=1", "version=", "version=  "})
    void absentOrBlankVersionFailsClearly(String content) {
        IllegalStateException e =
                assertThrows(
                        IllegalStateException.class, () -> StrataVersion.read(properties(content)));
        assertEquals("strata-version.properties has no version", e.getMessage());
    }

    @Test
    void readErrorIsNotSwallowed() throws IOException {
        InputStream closed = InputStream.nullInputStream();
        closed.close();
        assertThrows(UncheckedIOException.class, () -> StrataVersion.read(closed));
    }

    private static InputStream properties(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.ISO_8859_1));
    }
}
