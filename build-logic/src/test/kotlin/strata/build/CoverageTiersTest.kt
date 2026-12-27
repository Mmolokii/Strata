package strata.build

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CoverageTiersTest {

    private fun parse(modules: String, tiers: String = """{"critical": 90}""", names: Set<String> = setOf("core")) =
        CoverageTiers.parse("""{"tiers": $tiers, "modules": $modules}""", names)

    private fun failure(block: () -> Unit): String = assertThrows<IllegalArgumentException> { block() }.message!!

    @Test
    fun `reads tiers and exemptions`() {
        val tiers = parse(
            """{"core": {"tier": "critical"}, "app": {"exempt": "Launcher."}}""",
            names = setOf("core", "app"),
        )
        assertEquals(CoverageRule.Tier("critical", 90), tiers.ruleFor("core"))
        assertEquals(CoverageRule.Exempt("Launcher."), tiers.ruleFor("app"))
    }

    @Test
    fun `a module missing from the file fails by name`() {
        val message = failure { parse("""{"core": {"tier": "critical"}}""", names = setOf("core", "fluids")) }
        assertTrue(message.contains("no entry for: fluids"), message)
    }

    @Test
    fun `a module that no longer exists fails by name`() {
        val message = failure { parse("""{"core": {"tier": "critical"}, "gone": {"tier": "critical"}}""") }
        assertTrue(message.contains("don't exist: gone"), message)
    }

    @ParameterizedTest
    @ValueSource(strings = ["\"\"", "\"  \"", "null", "true"])
    fun `an exemption needs a reason`(reason: String) {
        val message = failure { parse("""{"core": {"exempt": $reason}}""") }
        assertTrue(message.contains("'core' is exempt without a reason"), message)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{}""",
            """{"tier": "critical", "exempt": "Both."}""",
            """{"tier": "typo"}""",
            """{"tier": null}""",
            """{"teir": "critical"}""",
            """"critical"""",
        ],
    )
    fun `a malformed module entry fails and names the module`(entry: String) {
        val message = failure { parse("""{"core": $entry}""") }
        assertTrue(message.contains("'core'"), message)
    }

    @ParameterizedTest
    @ValueSource(strings = ["0", "101", "-5", "89.5", "\"90\"", "null"])
    fun `a tier must be a whole percentage above zero`(minimum: String) {
        val message = failure { parse("""{"core": {"tier": "critical"}}""", tiers = """{"critical": $minimum}""") }
        assertTrue(message.contains("tier 'critical' must be a whole number"), message)
    }

    @ParameterizedTest
    @ValueSource(strings = ["not json", "[]", """{"tiers": {}}""", """{"tiers": {}, "modules": {}, "extra": 1}"""])
    fun `a malformed file names itself`(json: String) {
        val message = failure { CoverageTiers.parse(json, setOf("core")) }
        assertTrue(message.startsWith(CoverageTiers.FILE), message)
    }
}
