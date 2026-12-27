package io.github.mmolokii.strata.render;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.Library;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;

/** Proves the build put the right LWJGL natives for this host on the runtime classpath (#4). */
class NativesTest {

    @Test
    void lwjglLoadsItsNativeLibraryOnThisHost() {
        assertDoesNotThrow(
                Library::initialize, "LWJGL natives for " + Platform.get() + " are missing");
        long address = MemoryUtil.nmemAlloc(16);
        try {
            assertTrue(address != MemoryUtil.NULL, "native allocation through LWJGL failed");
        } finally {
            MemoryUtil.nmemFree(address);
        }
    }
}
