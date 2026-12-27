package strata.build

/**
 * What each module must not depend on, directly or through another module (ADR 0003).
 * DESIGN.md §2 has the same table for people; change both together.
 */
object ModuleBoundaries {

    private val SERVER_SIDE = setOf("geology", "world", "server")
    private val CLIENT_SIDE = setOf("render", "client", "app")
    private val ALL = SERVER_SIDE + CLIENT_SIDE + setOf("core", "protocol", "atlas", "bench")

    private const val NO_LWJGL = "headless modules must run with no GPU or window"
    private const val NO_CLIENT = "headless modules must not depend on client modules"
    private const val NO_SERVER = "client modules see the world only through protocol messages"

    private class Rule(val lwjgl: Boolean, val modules: Set<String> = emptySet(), val why: String = "")

    private val RULES = mapOf(
        "core" to Rule(lwjgl = false, ALL - "core", "core is the bottom layer"),
        "geology" to Rule(lwjgl = false, CLIENT_SIDE + "world", "geology is below world and has no client code"),
        "world" to Rule(lwjgl = false, CLIENT_SIDE, NO_CLIENT),
        "server" to Rule(lwjgl = false, CLIENT_SIDE, NO_CLIENT),
        "protocol" to Rule(lwjgl = false, SERVER_SIDE, NO_SERVER),
        "atlas" to Rule(lwjgl = false),
        "render" to Rule(lwjgl = true, SERVER_SIDE, NO_SERVER),
        "client" to Rule(lwjgl = true, SERVER_SIDE, NO_SERVER),
        // Joins the two sides, so it may use both.
        "app" to Rule(lwjgl = true),
        // Measures other modules and ships nothing.
        "bench" to Rule(lwjgl = true),
    )

    /** Why [module] must not depend on the module [dependency], or null if it may. */
    fun whyNotModule(module: String, dependency: String): String? {
        val rule = ruleFor(module)
        return rule.why.takeIf { dependency in rule.modules }
    }

    /** Why [module] must not depend on a library from the Maven [group], or null if it may. */
    fun whyNotLibrary(module: String, group: String): String? {
        val isLwjgl = group == "org.lwjgl" || group.startsWith("org.lwjgl.")
        return NO_LWJGL.takeIf { isLwjgl && !ruleFor(module).lwjgl }
    }

    private fun ruleFor(module: String): Rule = requireNotNull(RULES[module]) {
        "Module '$module' has no dependency rule. Add one to ModuleBoundaries.kt and DESIGN.md §2."
    }
}
