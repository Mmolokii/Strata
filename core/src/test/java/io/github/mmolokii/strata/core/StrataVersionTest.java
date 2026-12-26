package io.github.mmolokii.strata.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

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
}
