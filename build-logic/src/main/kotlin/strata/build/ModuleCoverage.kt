package strata.build

import java.io.StringReader
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** How many lines or branches the tests ran, out of [total]. */
data class CoverageCount(val covered: Int, val total: Int) {
    fun meets(minimum: Int): Boolean = covered * 100L >= minimum * total.toLong()

    /** Rounded down, so 89.96% never reads as 90.0%. */
    override fun toString(): String {
        val tenths = if (total == 0) 0 else covered * 1000L / total
        return String.format(Locale.ROOT, "%d.%d%% (%d of %d)", tenths / 10, tenths % 10, covered, total)
    }
}

/** A module's own coverage by its own tests, from JaCoCo's XML report. */
data class ModuleCoverage(val lines: CoverageCount, val branches: CoverageCount) {

    companion object {
        fun fromJacocoXml(xml: String): ModuleCoverage {
            val factory = DocumentBuilderFactory.newInstance()
            // The report names a DTD that isn't next to it; don't look for it.
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
            val report = factory.newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement
            // Totals are direct children of <report>; packages and classes repeat the same element deeper down.
            val totals = (0 until report.childNodes.length)
                .mapNotNull { report.childNodes.item(it) as? Element }
                .filter { it.tagName == "counter" }
                .associate { counter ->
                    val covered = counter.getAttribute("covered").toInt()
                    counter.getAttribute("type") to
                        CoverageCount(covered, covered + counter.getAttribute("missed").toInt())
                }
            // JaCoCo leaves a counter out when there is nothing to count.
            val nothing = CoverageCount(0, 0)
            return ModuleCoverage(totals["LINE"] ?: nothing, totals["BRANCH"] ?: nothing)
        }
    }
}

/** The outcome of checking one module, with a message that names it, its coverage and its tier. */
data class CoverageVerdict(val passed: Boolean, val message: String) {

    companion object {
        /** Judges [module] against [rule]. [coverage] is null when the module ran no tests. */
        fun of(module: String, rule: CoverageRule, coverage: ModuleCoverage?): CoverageVerdict = when (rule) {
            is CoverageRule.Exempt -> CoverageVerdict(true, "$module: exempt from coverage. ${rule.reason}")
            is CoverageRule.Tier -> judge(module, rule, coverage)
        }

        private fun judge(module: String, tier: CoverageRule.Tier, coverage: ModuleCoverage?): CoverageVerdict {
            val needs = "the ${tier.name} tier needs ${tier.minimum}%"
            if (coverage == null) {
                return CoverageVerdict(false, "$module: has no tests; $needs")
            }
            if (coverage.lines.total == 0) {
                return CoverageVerdict(false, "$module: the coverage report has no lines in it; $needs")
            }
            // A module without a single branch has nothing to miss there.
            val branches = if (coverage.branches.total == 0) "no branches" else "branches ${coverage.branches}"
            return CoverageVerdict(
                coverage.lines.meets(tier.minimum) && coverage.branches.meets(tier.minimum),
                "$module: lines ${coverage.lines}, $branches; $needs",
            )
        }
    }
}
