package strata.build

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Fails when a module's compile or runtime classpath breaks its rule in [ModuleBoundaries]. */
@DisableCachingByDefault(because = "Takes milliseconds")
abstract class CheckModuleBoundaries : DefaultTask() {

    @get:Input
    abstract val module: Property<String>

    @get:Input
    abstract val compileClasspath: Property<ResolvedComponentResult>

    @get:Input
    abstract val runtimeClasspath: Property<ResolvedComponentResult>

    @TaskAction
    fun check() {
        val problems = try {
            violations("compile", compileClasspath.get()) + violations("runtime", runtimeClasspath.get())
        } catch (e: IllegalArgumentException) {
            throw GradleException(e.message!!, e)
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Module '${module.get()}' has dependencies it must not have (ADR 0003, DESIGN.md §2):\n" +
                    problems.joinToString("\n") { "  $it" },
            )
        }
    }

    /** Breadth first, so each forbidden dependency is reported once per classpath, by its shortest path. */
    private fun violations(classpath: String, root: ResolvedComponentResult): List<String> {
        val problems = mutableListOf<String>()
        val seen = mutableSetOf(root.id)
        val queue = ArrayDeque(listOf(root to module.get()))
        while (queue.isNotEmpty()) {
            val (component, path) = queue.removeFirst()
            for (dependency in component.dependencies) {
                // Never unresolved: Gradle fails this task before it runs if something can't be found.
                val next = (dependency as ResolvedDependencyResult).selected
                if (!seen.add(next.id)) continue
                val nextPath = "$path -> ${nameOf(next)}"
                val reason = whyNot(next)
                if (reason != null) {
                    problems += "$classpath classpath: $nextPath ($reason)"
                } else {
                    queue.addLast(next to nextPath)
                }
            }
        }
        return problems
    }

    private fun whyNot(component: ResolvedComponentResult): String? = when (val id = component.id) {
        is ProjectComponentIdentifier -> ModuleBoundaries.whyNotModule(module.get(), id.projectName)
        is ModuleComponentIdentifier -> ModuleBoundaries.whyNotLibrary(module.get(), id.group)
        else -> null
    }

    private fun nameOf(component: ResolvedComponentResult): String = when (val id = component.id) {
        is ProjectComponentIdentifier -> id.projectName
        is ModuleComponentIdentifier -> "${id.group}:${id.module}"
        else -> id.displayName
    }
}
