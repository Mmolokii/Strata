package strata.build

import groovy.json.JsonException
import groovy.json.JsonSlurper

/** What `coverage-tiers.json` asks of one module. */
sealed interface CoverageRule {
    /** Line and branch coverage must each reach [minimum] percent. */
    data class Tier(val name: String, val minimum: Int) : CoverageRule

    /** Coverage isn't enforced, for a written [reason]. */
    data class Exempt(val reason: String) : CoverageRule
}

/** The parsed `coverage-tiers.json`: one rule for every module, no more and no fewer. */
class CoverageTiers private constructor(private val rules: Map<String, CoverageRule>) {

    fun ruleFor(module: String): CoverageRule =
        rules[module] ?: throw IllegalArgumentException("$FILE has no entry for module '$module'")

    companion object {
        const val FILE = "coverage-tiers.json"

        /** Parses [json] and checks it lists exactly [modules], so a new module can't go unmeasured. */
        fun parse(json: String, modules: Set<String>): CoverageTiers {
            val root = try {
                JsonSlurper().parseText(json).asObject("the top level")
            } catch (e: JsonException) {
                throw IllegalArgumentException("$FILE is not valid JSON: ${e.message}", e)
            }
            requireKeys(root, setOf("tiers", "modules"), "the top level")

            val minimums = root["tiers"].asObject("'tiers'").mapValues { (name, value) ->
                require(value is Int && value in 1..100) {
                    "$FILE: tier '$name' must be a whole number from 1 to 100, not $value"
                }
                value
            }
            val rules = root["modules"].asObject("'modules'").mapValues { (module, value) ->
                parseRule(module, value.asObject("module '$module'"), minimums)
            }

            val missing = modules - rules.keys
            require(missing.isEmpty()) {
                "$FILE has no entry for: ${missing.sorted().joinToString(", ")}. " +
                    "Give each module a tier, or an exemption with a reason."
            }
            val unknown = rules.keys - modules
            require(unknown.isEmpty()) {
                "$FILE lists modules that don't exist: ${unknown.sorted().joinToString(", ")}"
            }
            return CoverageTiers(rules)
        }

        private fun parseRule(module: String, entry: Map<String, Any?>, minimums: Map<String, Int>): CoverageRule {
            requireKeys(entry, setOf("tier", "exempt"), "module '$module'")
            require(entry.size == 1) { "$FILE: module '$module' needs either 'tier' or 'exempt'" }
            if ("exempt" in entry) {
                val reason = entry["exempt"]
                require(reason is String && reason.isNotBlank()) {
                    "$FILE: module '$module' is exempt without a reason"
                }
                return CoverageRule.Exempt(reason)
            }
            val tier = entry["tier"]
            val minimum = minimums[tier]
            require(tier is String && minimum != null) {
                "$FILE: module '$module' has unknown tier '$tier'. Use one of: ${minimums.keys.joinToString(", ")}"
            }
            return CoverageRule.Tier(tier, minimum)
        }

        private fun requireKeys(entry: Map<String, Any?>, allowed: Set<String>, where: String) {
            val unknown = entry.keys - allowed
            require(unknown.isEmpty()) { "$FILE: unknown key in $where: ${unknown.joinToString(", ")}" }
        }

        private fun Any?.asObject(where: String): Map<String, Any?> {
            require(this is Map<*, *>) { "$FILE: $where must be an object" }
            return entries.associate { (key, value) -> key.toString() to value }
        }
    }
}
