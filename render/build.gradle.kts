import javax.inject.Inject
import strata.build.defaultVulkanDriver
import strata.build.useSystemVulkan

plugins {
    id("strata.lwjgl-conventions")
}

dependencies {
    implementation(project(":core"))
}

// Golden-image tests need a Vulkan driver, so they live apart from the unit tests that `check` runs (ADR 0015).
val renderTestSources = sourceSets.create("renderTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations {
    named("renderTestImplementation") { extendsFrom(testImplementation.get()) }
    named("renderTestCompileOnly") { extendsFrom(testCompileOnly.get()) }
    named("renderTestRuntimeOnly") { extendsFrom(testRuntimeOnly.get()) }
}

// GLSL in src/<source set>/shaders is compiled to SPIR-V by glslc (shaderc), under /shaders on the classpath.
// -Pglslc=<path> overrides the compiler; by default it is found on PATH.
abstract class CompileShaders : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileTree

    @get:Input
    abstract val glslc: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val exec: ExecOperations

    @get:Inject
    abstract val fs: FileSystemOperations

    @TaskAction
    fun compile() {
        fs.delete { delete(outputDir) }
        val root = sources.dir
        sources.files.sorted().forEach { source ->
            val relative = source.relativeTo(root).invariantSeparatorsPath
            val target = outputDir.file("shaders/$relative.spv").get().asFile
            target.parentFile.mkdirs()
            // --target-env vulkan1.3 matches ADR 0007's baseline; -Werror keeps shader warnings out of main.
            exec.exec {
                commandLine(glslc.get(), "--target-env=vulkan1.3", "-Werror", "-O", source.absolutePath, "-o", target.absolutePath)
            }
        }
    }
}

val compileRenderTestShaders = tasks.register<CompileShaders>("compileRenderTestShaders") {
    group = "build"
    description = "Compiles GLSL in src/renderTest/shaders to SPIR-V with glslc."
    sources.from(layout.projectDirectory.dir("src/renderTest/shaders"))
    sources.include("**/*.vert", "**/*.frag", "**/*.comp")
    glslc = providers.gradleProperty("glslc").orElse("glslc")
    outputDir = layout.buildDirectory.dir("generated/renderTestShaders")
}
renderTestSources.resources.srcDir(compileRenderTestShaders)

// Golden images are approved on lavapipe, so use it unless the caller picked a driver.
val lavapipeManifests = listOf(
    "/opt/homebrew/opt/mesa/share/vulkan/icd.d",
    "/usr/local/opt/mesa/share/vulkan/icd.d",
    "/usr/share/vulkan/icd.d",
)

// `./gradlew renderTest` compares every scene with testdata/golden/render.
// `-Pgolden.approve=<scene>[,<scene>]` replaces those scenes' golden images instead.
tasks.register<Test>("renderTest") {
    group = "verification"
    description = "Renders each scene offscreen and compares it with its golden image."
    testClassesDirs = renderTestSources.output.classesDirs
    classpath = renderTestSources.runtimeClasspath
    useSystemVulkan(providers)
    defaultVulkanDriver(lavapipeManifests.flatMap { fileTree(it) { include("lvp_icd*.json") }.files.sorted() })
    systemProperty("java.awt.headless", "true")
    systemProperty("strata.golden.dir", rootProject.file("testdata/golden/render").path)
    systemProperty("strata.golden.out", layout.buildDirectory.dir("render-test").get().asFile.path)
    systemProperty("strata.golden.approve", providers.gradleProperty("golden.approve").getOrElse(""))
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    // JaCoCo adds a method to LWJGL's callback interfaces, which LWJGL then rejects. render has no coverage tier.
    extensions.configure<JacocoTaskExtension> { isEnabled = false }
    // Gradle can't see a driver update, so never reuse an old result.
    outputs.upToDateWhen { false }
}

// `check` has no Vulkan driver in CI, but it still compiles the tests so they can't rot.
tasks.check {
    dependsOn(renderTestSources.classesTaskName)
}
