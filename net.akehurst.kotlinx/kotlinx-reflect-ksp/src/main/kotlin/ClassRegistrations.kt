/*
 * Copyright (C) 2026 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.akehurst.kotlinx.reflect.ksp

/**
 * The parameter types and casts that the code of one part shares, each written once in the part and then used by number.
 * They are repeated a lot, and a cast in particular compiles to much code on JS and Wasm.
 */
internal class SharedCode {
    /** `ParameterType(...)` expressions. */
    private val parameterTypes = linkedMapOf<String, Int>()

    /** Types that arguments are cast to. */
    private val castTypes = linkedMapOf<String, Int>()

    /** The shared parameter type that [expression] creates. */
    fun parameterType(expression: String): String = "types[${parameterTypes.getOrPut(expression) { parameterTypes.size }}]"

    /** The argument with number [index], cast to [type]. */
    fun argument(index: Int, type: String): String = "cast_${castTypes.getOrPut(type) { castTypes.size }}(args, $index)"

    /** The declarations of what is used. */
    fun declarations(): List<String> {
        val types = parameterTypes.keys.joinToString("") { "\n    $it," }
        val typesArray = if (parameterTypes.isEmpty()) emptyList() else listOf("private val types: Array<ParameterType> = arrayOf($types\n)")
        return typesArray + castTypes.map { (type, number) -> "private fun cast_$number(args: List<Any?>, index: Int) = args[index] as $type" }
    }
}

/** One member of a class, as it is registered and called in the generated code (see `MemberRegistration` in kotlinx-reflect). */
internal sealed interface MemberCode {
    /** The call that registers it, e.g. `members.addProperty("name", false)`. */
    fun registration(shared: SharedCode): String

    /** What the invoker does for each of its indexes, given `self` (smart cast to the class) and `args`. */
    fun calls(shared: SharedCode): List<String>

    /** The members to register instead, each with calls of at most [maxChars] where possible. */
    fun split(maxChars: Int): List<MemberCode> = listOf(this)

    /** The number of characters, without what it uses from [SharedCode]. */
    val size: Int get() = SharedCode().let { shared -> registration(shared).length + calls(shared).sumOf { it.length } }
}

/** A property, with the type its setter casts to, or null if it has no setter. */
internal class PropertyCode(private val name: String, private val setterType: String?) : MemberCode {
    override fun registration(shared: SharedCode): String = "members.addProperty(\"$name\", ${null != setterType})"

    override fun calls(shared: SharedCode): List<String> =
        listOf("self.`$name`") + listOfNotNull(setterType?.let { "{ self.`$name` = ${shared.argument(0, it)} }" })
}

/** A parameter: the `ParameterType(...)` it is registered with, and the type its argument is cast to. */
internal class ParameterCode(val parameterType: String, val castType: String)

internal enum class CallableKind { CONSTRUCTOR, FUNCTION, SUSPEND_FUNCTION }

/**
 * A constructor or function that can be called with each number of arguments in [arities]; the other [parameters] have default values.
 * The [callee] is what the arguments are given to, e.g. `a.b.C` or `self.f<kotlin.Any?>`.
 */
internal class CallableCode(
    val kind: CallableKind,
    private val name: String,
    private val callee: String,
    private val parameters: List<ParameterCode>,
    private val arities: IntRange
) : MemberCode {

    override fun registration(shared: SharedCode): String {
        val types = parameters.take(arities.last).map { shared.parameterType(it.parameterType) }
        val required = arities.first.toString()
        return when (kind) {
            CallableKind.CONSTRUCTOR -> "members.addConstructor(${(listOf(required) + types).joinToString()})"
            CallableKind.FUNCTION -> "members.addFunction(${(listOf("\"$name\"", required) + types).joinToString()})"
            CallableKind.SUSPEND_FUNCTION -> "members.addSuspendFunction(${(listOf("\"$name\"", required) + types).joinToString()})"
        }
    }

    private fun call(arity: Int, shared: SharedCode): String =
        "$callee(${parameters.take(arity).withIndex().joinToString { (index, parameter) -> shared.argument(index, parameter.castType) }})"

    override fun calls(shared: SharedCode): List<String> = listOf(
        when (arities.first) {
            arities.last -> call(arities.last, shared)
            else -> {
                val branches = arities.map { "${if (arities.last == it) "else" else "$it"} -> ${call(it, shared)}" }
                "when (args.size) {\n${branches.joinToString("\n").indented(SMALL_INDENT)}\n}"
            }
        }
    )

    /** The calls together are quadratic in the number of parameters, so many default values may need more than one member. */
    override fun split(maxChars: Int): List<MemberCode> {
        val shared = SharedCode()
        val maxCallChars = maxChars - registration(shared).length
        return splitBySize(arities.toList(), maxCallChars) { call(it, shared).length + BRANCH_CHARS }
            .map { CallableCode(kind, name, callee, parameters, it.first()..it.last()) }
    }
}

/**
 * The registrations of one class: the [classLines] that register the class itself, and its [members].
 * [name] is the name of the class as part of an identifier, [reference] its class literal and [selfType] the type to cast an instance to.
 */
internal class ClassRegistrations(
    val name: String,
    val reference: String,
    val selfType: String,
    val classLines: List<String>,
    val members: List<MemberCode>,
    val optIns: Set<String>
)

/**
 * Registrations of (part of) one class: a function that makes them, and the functions that call the [members].
 * [number] is unique; [classLines] are only in the first group of a class.
 */
internal class RegistrationGroup(val cls: ClassRegistrations, val number: String, val classLines: List<String>, val members: List<MemberCode>) {
    val functionName: String = "register_${number}_${cls.name}"
    val size: Int = classLines.sumOf { it.length } + members.sumOf { it.size }

    /** [size] and that of the shared code it uses, which is too much if other groups in the part use the same. */
    val sizeWithSharedCode: Int
        get() = SharedCode().let { shared ->
            generate(shared)
            size + shared.declarations().sumOf { it.length }
        }

    /** The generated functions, separated by blank lines. */
    fun generate(shared: SharedCode): String {
        // constructors first, because they are called without an instance
        val ordered = members.sortedBy { CallableKind.CONSTRUCTOR != (it as? CallableCode)?.kind }
        val calls = Calls()
        val lines = ordered.map { member ->
            calls.add(member, shared)
            member.registration(shared)
        }
        val invokers = listOf("call_$number") + if (calls.suspending.isEmpty()) emptyList() else listOf("callSuspend_$number")
        val registerMembers = when {
            members.isEmpty() -> emptyList()
            else -> {
                val arguments = listOf(cls.reference) + invokers.map { "{ index, self, args -> $it(index, self, args) }" }
                listOf("val members = KotlinxReflect.registerMembers(${arguments.joinToString()})")
            }
        }
        return listOf(
            "private fun $functionName() {\n${(classLines + registerMembers + lines).joinToString("\n").indented(SMALL_INDENT)}\n}",
            if (members.isEmpty()) null else callFunction(calls),
            if (calls.suspending.isEmpty()) null else callSuspendFunction(calls)
        ).filterNotNull().joinToString("\n\n")
    }

    /** The calls of the members, with their indexes. */
    private class Calls {
        private var nextIndex = 0
        val constructors = mutableListOf<IndexedValue<String>>()
        val others = mutableListOf<IndexedValue<String>>()
        val suspending = mutableListOf<IndexedValue<String>>()

        fun add(member: MemberCode, shared: SharedCode) {
            val list = when ((member as? CallableCode)?.kind) {
                CallableKind.CONSTRUCTOR -> constructors
                CallableKind.SUSPEND_FUNCTION -> suspending
                else -> others
            }
            member.calls(shared).forEach { list.add(IndexedValue(nextIndex++, it)) }
        }
    }

    private fun callFunction(calls: Calls): String {
        val construct = when (calls.constructors.size) {
            0 -> emptyList()
            1 -> listOf("if (0 == index) return ${calls.constructors.single().value}")
            else -> listOf("if (index < ${calls.constructors.size}) return ${whenIndex(calls.constructors)}")
        }
        val body = (construct + callOnSelf(calls.others)).joinToString("\n")
        return "private fun call_$number(index: Int, self: Any?, args: List<Any?>): Any? {\n${body.indented(SMALL_INDENT)}\n}"
    }

    private fun callSuspendFunction(calls: Calls): String {
        val body = callOnSelf(calls.suspending).joinToString("\n")
        return "private suspend fun callSuspend_$number(index: Int, self: Any?, args: List<Any?>): Any? {\n${body.indented(SMALL_INDENT)}\n}"
    }

    private fun callOnSelf(calls: List<IndexedValue<String>>): List<String> = when {
        calls.isEmpty() -> listOf("noMember(index)")
        else -> listOf("self as ${cls.selfType}", "return ${whenIndex(calls)}")
    }

    private fun whenIndex(calls: List<IndexedValue<String>>): String {
        val branches = calls.map { (index, call) -> "$index -> $call" } + "else -> noMember(index)"
        return "when (index) {\n${branches.joinToString("\n").indented(SMALL_INDENT)}\n}"
    }
}

private const val SMALL_INDENT = 4

/** The characters around a call in a branch of a `when`, at most: `100 -> ` and the line end. */
private const val BRANCH_CHARS = 10

/** Indents every line that is not blank by [spaces] spaces. */
internal fun String.indented(spaces: Int): String = lines().joinToString("\n") { if (it.isBlank()) "" else " ".repeat(spaces) + it }
