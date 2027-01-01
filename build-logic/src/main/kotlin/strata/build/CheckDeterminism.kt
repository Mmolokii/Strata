package strata.build

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Fails when generation code calls something [DeterminismRules] forbids. */
@DisableCachingByDefault(because = "Takes milliseconds")
abstract class CheckDeterminism : DefaultTask() {

    @get:Input
    abstract val module: Property<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val classes: ConfigurableFileCollection

    @TaskAction
    fun check() {
        val problems = classes.asFileTree.matching { include("**/*.class") }.files.sorted()
            .flatMap { DeterminismRules.violations(module.get(), it.readBytes()) }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "World generation must give the same result every time (ADR 0005):\n" +
                    problems.joinToString("\n") { "  ${module.get()}/$it" },
            )
        }
    }
}
