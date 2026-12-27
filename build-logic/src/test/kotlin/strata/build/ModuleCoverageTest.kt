package strata.build

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class ModuleCoverageTest {

    private val critical = CoverageRule.Tier("critical", 90)

    private fun coverage(lines: CoverageCount, branches: CoverageCount = CoverageCount(0, 0)) =
        ModuleCoverage(lines, branches)

    private fun report(body: String) =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<!DOCTYPE report PUBLIC "-//JACOCO//DTD Report 1.1//EN" "report.dtd">""" +
            """<report name="core">$body</report>"""

    @Test
    fun `reads the module totals, not a package's`() {
        val xml = report(
            """
            <package name="a"><counter type="LINE" missed="99" covered="1"/></package>
            <counter type="INSTRUCTION" missed="5" covered="5"/>
            <counter type="BRANCH" missed="1" covered="3"/>
            <counter type="LINE" missed="2" covered="18"/>
            """,
        )
        assertEquals(
            ModuleCoverage(lines = CoverageCount(18, 20), branches = CoverageCount(3, 4)),
            ModuleCoverage.fromJacocoXml(xml),
        )
    }

    @Test
    fun `counters JaCoCo leaves out are zero`() {
        assertEquals(coverage(CoverageCount(0, 0)), ModuleCoverage.fromJacocoXml(report("")))
    }

    @ParameterizedTest
    @CsvSource("90, 100, true", "9, 10, true", "899, 1000, false", "8999, 10000, false", "100, 100, true")
    fun `the minimum is exact`(covered: Int, total: Int, passes: Boolean) {
        val verdict = CoverageVerdict.of("core", critical, coverage(CoverageCount(covered, total)))
        assertEquals(passes, verdict.passed, verdict.message)
    }

    @Test
    fun `a near miss is never rounded up to the tier`() {
        assertEquals("89.9% (8999 of 10000)", CoverageCount(8999, 10000).toString())
    }

    @Test
    fun `a failure names the module, its coverage and its tier`() {
        val verdict = CoverageVerdict.of("core", critical, coverage(CoverageCount(9, 13), CoverageCount(3, 6)))
        assertFalse(verdict.passed)
        assertEquals(
            "core: lines 69.2% (9 of 13), branches 50.0% (3 of 6); the critical tier needs 90%",
            verdict.message,
        )
    }

    @Test
    fun `untested branches fail even when every line ran`() {
        val verdict = CoverageVerdict.of("core", critical, coverage(CoverageCount(10, 10), CoverageCount(1, 2)))
        assertFalse(verdict.passed, verdict.message)
    }

    @Test
    fun `a module without tests fails`() {
        val verdict = CoverageVerdict.of("core", critical, null)
        assertFalse(verdict.passed)
        assertEquals("core: has no tests; the critical tier needs 90%", verdict.message)
    }

    @Test
    fun `a report without lines fails rather than passing on nothing`() {
        assertFalse(CoverageVerdict.of("core", critical, coverage(CoverageCount(0, 0))).passed)
    }

    @Test
    fun `an exempt module passes without tests and shows the reason`() {
        val verdict = CoverageVerdict.of("app", CoverageRule.Exempt("Launcher."), null)
        assertTrue(verdict.passed)
        assertTrue(verdict.message.contains("Launcher."), verdict.message)
    }
}
