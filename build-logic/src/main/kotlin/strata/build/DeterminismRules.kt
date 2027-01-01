package strata.build

import java.lang.classfile.ClassFile
import java.lang.classfile.CodeModel
import java.lang.classfile.Attributes
import java.lang.classfile.instruction.InvokeDynamicInstruction
import java.lang.classfile.instruction.InvokeInstruction
import java.lang.classfile.instruction.LineNumber
import java.lang.constant.DirectMethodHandleDesc
import kotlin.jvm.optionals.getOrNull

/**
 * What world generation must not call, because the answer can differ between runs, machines or JDK
 * versions (ADR 0005).
 *
 * Reads compiled classes, so imports and method references can't hide a call. It sees only calls our
 * own code makes directly, and it can't tell whether looping over a HashMap matters: review still has to.
 */
object DeterminismRules {

    /** A forbidden call, with its source file relative to the module. */
    data class Violation(val file: String, val line: Int, val call: String, val advice: String) {
        override fun toString() = "$file:$line: $call. $advice"
    }

    private const val ROOT = "io.github.mmolokii.strata"

    /** Each module with generation code, and the package it's in. Generation builds on all of core. */
    private val GENERATION = mapOf("core" to "$ROOT.core", "geology" to "$ROOT.geology", "world" to "$ROOT.world.gen")

    private const val USE_RNG = "Use Rng.of(seed, \"stage.name\", coordinates...) instead"
    private const val NO_CLOCK = "Results must not depend on the time; pass in whatever you need"

    private val RANDOM_CLASSES = setOf(
        "java.util.Random",
        "java.util.SplittableRandom",
        "java.util.concurrent.ThreadLocalRandom",
        "java.security.SecureRandom",
    )

    /** Math may use faster versions of these that differ in the last bit. Its other methods are exact. */
    private val INEXACT_MATH = setOf(
        "sin", "cos", "tan", "asin", "acos", "atan", "atan2", "sinh", "cosh", "tanh",
        "exp", "expm1", "log", "log10", "log1p", "pow", "cbrt", "hypot",
    )

    fun appliesTo(module: String): Boolean = module in GENERATION

    /** Every forbidden call in a class of [module], in line order. Nothing outside its generation package. */
    fun violations(module: String, classBytes: ByteArray): List<Violation> {
        val model = ClassFile.of().parse(classBytes)
        val name = model.thisClass().asInternalName().replace('/', '.')
        val generation = GENERATION[module] ?: return emptyList()
        if (!name.startsWith("$generation.")) return emptyList()

        val source = model.findAttribute(Attributes.sourceFile()).getOrNull()?.sourceFile()?.stringValue() ?: "?"
        val file = "src/main/java/${name.substringBeforeLast('.').replace('.', '/')}/$source"
        return model.methods().mapNotNull { it.code().getOrNull() }.flatMap { violations(file, it) }.sortedBy { it.line }
    }

    private fun violations(file: String, code: CodeModel): List<Violation> {
        val found = mutableListOf<Violation>()
        var line = 0
        fun check(owner: String, method: String, descriptor: String) {
            adviceOn(owner, method, descriptor)?.let {
                val call = if (method == "<init>") "new ${simple(owner)}" else "${simple(owner)}.$method"
                found += Violation(file, line, call, it)
            }
        }
        for (element in code) {
            when (element) {
                is LineNumber -> line = element.line()
                is InvokeInstruction -> check(
                    element.owner().asInternalName().replace('/', '.'),
                    element.name().stringValue(),
                    element.type().stringValue(),
                )
                // A method reference, such as Math::sin.
                is InvokeDynamicInstruction -> element.bootstrapArgs().filterIsInstance<DirectMethodHandleDesc>().forEach {
                    val owner = it.owner().descriptorString().removePrefix("L").removeSuffix(";").replace('/', '.')
                    check(owner, it.methodName(), it.lookupDescriptor())
                }
                else -> {}
            }
        }
        return found
    }

    /** What to use instead of a call, or null if it's allowed. */
    private fun adviceOn(owner: String, method: String, descriptor: String): String? = when {
        owner in RANDOM_CLASSES || owner.startsWith("java.util.random.") -> USE_RNG
        method == "random" && (owner == "java.lang.Math" || owner == "java.lang.StrictMath") -> USE_RNG
        owner == "java.util.UUID" && method == "randomUUID" -> USE_RNG
        // shuffle(list) makes its own Random; shuffle(list, random) needs one, which is caught above.
        owner == "java.util.Collections" && method == "shuffle" && descriptor == "(Ljava/util/List;)V" -> USE_RNG
        owner == "java.lang.Math" && method in INEXACT_MATH -> "Use StrictMath.$method, which is the same everywhere"
        owner == "java.lang.System" && method in setOf("currentTimeMillis", "nanoTime") -> NO_CLOCK
        owner.startsWith("java.time.") && method == "now" -> NO_CLOCK
        owner == "java.time.Clock" && method.startsWith("system") -> NO_CLOCK
        owner == "java.util.Date" && method == "<init>" && descriptor == "()V" -> NO_CLOCK
        owner == "java.lang.System" && method == "identityHashCode" -> "It differs on every run; use the object's contents"
        else -> null
    }

    private fun simple(owner: String) = owner.substringAfterLast('.')
}
