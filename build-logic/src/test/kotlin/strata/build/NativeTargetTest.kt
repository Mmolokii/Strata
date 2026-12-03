package strata.build

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class NativeTargetTest {

    @ParameterizedTest
    @CsvSource(
        "Mac OS X, aarch64, natives-macos-arm64",
        "Mac OS X, x86_64, natives-macos",
        "Linux, amd64, natives-linux",
        "Linux, aarch64, natives-linux-arm64",
        "Windows 11, amd64, natives-windows",
        "Windows 11, aarch64, natives-windows-arm64",
    )
    fun `host maps to the LWJGL classifier`(osName: String, osArch: String, classifier: String) {
        assertEquals(classifier, NativeTarget.fromHost(osName, osArch).classifier)
    }

    @Test
    fun `override wins over the host`() {
        assertEquals(NativeTarget.LINUX_X64, NativeTarget.resolve("linux-x64", "Mac OS X", "aarch64"))
        assertEquals(NativeTarget.WINDOWS_X64, NativeTarget.resolve(" Windows-X64 ", "Linux", "amd64"))
    }

    @Test
    fun `blank override means the host`() {
        assertEquals(NativeTarget.MACOS_ARM64, NativeTarget.resolve(null, "Mac OS X", "aarch64"))
        assertEquals(NativeTarget.MACOS_ARM64, NativeTarget.resolve("", "Mac OS X", "aarch64"))
    }

    @Test
    fun `unknown override names the valid ids`() {
        val e = assertThrows<IllegalArgumentException> { NativeTarget.fromId("solaris-sparc") }
        assertTrue(e.message!!.contains("linux-x64"), e.message)
    }

    @Test
    fun `unsupported hosts fail clearly`() {
        assertThrows<IllegalStateException> { NativeTarget.fromHost("FreeBSD", "amd64") }
        assertThrows<IllegalStateException> { NativeTarget.fromHost("Linux", "riscv64") }
    }

    @Test
    fun `only macOS targets are macOS`() {
        assertTrue(NativeTarget.MACOS_X64.isMacOs)
        assertFalse(NativeTarget.LINUX_ARM64.isMacOs)
    }
}
