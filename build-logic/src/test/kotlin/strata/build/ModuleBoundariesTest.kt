package strata.build

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ModuleBoundariesTest {

    @ParameterizedTest
    @ValueSource(strings = ["core", "geology", "world", "server", "protocol", "atlas"])
    fun `headless modules can't use LWJGL`(module: String) {
        assertNotNull(ModuleBoundaries.whyNotLibrary(module, "org.lwjgl"))
        assertNotNull(ModuleBoundaries.whyNotLibrary(module, "org.lwjgl.osgi"))
        assertNull(ModuleBoundaries.whyNotLibrary(module, "org.joml"))
        assertNull(ModuleBoundaries.whyNotLibrary(module, "org.lwjglx"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["render", "client", "app"])
    fun `client modules can use LWJGL`(module: String) {
        assertNull(ModuleBoundaries.whyNotLibrary(module, "org.lwjgl"))
    }

    @ParameterizedTest
    @CsvSource(
        "render, geology", "render, world", "render, server",
        "client, geology", "client, world", "client, server",
        "protocol, geology", "protocol, world", "protocol, server",
        "world, render", "server, client", "server, app",
        "geology, world", "geology, render",
        "core, geology", "core, protocol", "core, bench",
    )
    fun `forbidden module dependencies`(module: String, dependency: String) {
        assertNotNull(ModuleBoundaries.whyNotModule(module, dependency))
    }

    @ParameterizedTest
    @CsvSource(
        "geology, core", "world, geology", "server, world", "server, protocol", "protocol, core",
        "client, protocol", "client, render", "atlas, world", "app, server", "app, client", "bench, server",
    )
    fun `allowed module dependencies`(module: String, dependency: String) {
        assertNull(ModuleBoundaries.whyNotModule(module, dependency))
    }

    @Test
    fun `a new module needs a rule`() {
        val e = assertThrows<IllegalArgumentException> { ModuleBoundaries.whyNotModule("fluids", "core") }
        assertTrue(e.message!!.contains("'fluids' has no dependency rule"), e.message)
        assertTrue(e.message!!.contains("ModuleBoundaries.kt"), e.message)
    }
}
