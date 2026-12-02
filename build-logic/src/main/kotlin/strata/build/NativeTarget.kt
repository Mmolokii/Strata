package strata.build

/**
 * A platform Strata can build for, and the LWJGL classifier of its native libraries.
 *
 * Chosen from the host by default; `-Pstrata.natives=<id>` overrides it, e.g. to package for another OS.
 */
enum class NativeTarget(val id: String, val classifier: String) {
    MACOS_ARM64("macos-arm64", "natives-macos-arm64"),
    MACOS_X64("macos-x64", "natives-macos"),
    LINUX_X64("linux-x64", "natives-linux"),
    LINUX_ARM64("linux-arm64", "natives-linux-arm64"),
    WINDOWS_X64("windows-x64", "natives-windows"),
    WINDOWS_ARM64("windows-arm64", "natives-windows-arm64");

    val isMacOs: Boolean get() = this == MACOS_ARM64 || this == MACOS_X64

    companion object {
        const val PROPERTY = "strata.natives"

        private val ids: String get() = entries.joinToString(", ") { it.id }

        /** The target named by `-Pstrata.natives`. */
        fun fromId(id: String): NativeTarget =
            entries.firstOrNull { it.id == id.trim().lowercase() }
                ?: throw IllegalArgumentException("Unknown $PROPERTY '$id'. Use one of: $ids")

        /** The target for a host, from the JVM's `os.name` and `os.arch`. */
        fun fromHost(osName: String, osArch: String): NativeTarget {
            val os = osName.lowercase()
            val arm64 = when (osArch.lowercase()) {
                "aarch64", "arm64" -> true
                "amd64", "x86_64", "x64" -> false
                else -> throw IllegalStateException(
                    "Unsupported CPU architecture '$osArch'. Strata builds for: $ids. " +
                        "Set -P$PROPERTY to build for one of those."
                )
            }
            return when {
                os.startsWith("mac") -> if (arm64) MACOS_ARM64 else MACOS_X64
                os.startsWith("linux") -> if (arm64) LINUX_ARM64 else LINUX_X64
                os.startsWith("windows") -> if (arm64) WINDOWS_ARM64 else WINDOWS_X64
                else -> throw IllegalStateException(
                    "Unsupported OS '$osName'. Strata builds for: $ids. Set -P$PROPERTY to build for one of those."
                )
            }
        }

        /** The override if one is given, otherwise the host. */
        fun resolve(override: String?, osName: String, osArch: String): NativeTarget =
            if (override.isNullOrBlank()) fromHost(osName, osArch) else fromId(override)
    }
}
