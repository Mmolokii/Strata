package strata.build

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Fails when a module's coverage is below its tier in `coverage-tiers.json`. */
@DisableCachingByDefault(because = "Takes milliseconds, and printing the result every time is the point")
abstract class CheckCoverageTier : DefaultTask() {

    @get:Input
    abstract val module: Property<String>

    /** Every module in the build, so the tiers file can't fall out of step with it. */
    @get:Input
    abstract val allModules: SetProperty<String>

    @get:InputFile
    abstract val tiersFile: RegularFileProperty

    /** Written only when tests run. Gradle skips the report without it, which can leave an old one behind. */
    @get:InputFiles
    abstract val executionData: ConfigurableFileCollection

    @get:InputFiles
    abstract val xmlReport: ConfigurableFileCollection

    @TaskAction
    fun check() {
        val rule = try {
            CoverageTiers.parse(tiersFile.get().asFile.readText(), allModules.get()).ruleFor(module.get())
        } catch (e: IllegalArgumentException) {
            throw GradleException(e.message!!, e)
        }
        val ranTests = executionData.files.any { it.exists() }
        val coverage = if (ranTests) ModuleCoverage.fromJacocoXml(xmlReport.singleFile.readText()) else null
        val verdict = CoverageVerdict.of(module.get(), rule, coverage)
        if (!verdict.passed) {
            throw GradleException("Coverage too low. ${verdict.message}")
        }
        logger.lifecycle(verdict.message)
    }
}
