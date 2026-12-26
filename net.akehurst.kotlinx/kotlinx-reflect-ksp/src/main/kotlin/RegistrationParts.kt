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

/*
 * Splits the generated registrations over several functions and classes, because the JVM limits both:
 *  - a method has at most 64 KB of bytecode ("Method too large"). One class can reach that by itself, for example with
 *    a constructor that has 90 default parameters, as each number of arguments is registered;
 *  - a class has at most 65535 constant pool entries ("Class too large"), used by about 500 typical registered classes.
 * Other targets have no such low limits, but get the same code.
 *
 * The size of the generated source is the measure for both. Every byte of bytecode and every constant comes from some
 * source text, so a limit on the text is a limit on them too, with no need to know what the compiler generates.
 */

/**
 * The most characters of registrations in one function. Measured with Kotlin 2.4.10: 60 KB of bytecode needs over
 * 200,000 characters, so this leaves room for shorter names and for changes in the compiler.
 */
internal const val MAX_FUNCTION_CHARS = 50_000

/**
 * The most characters of registrations in one part (a file with one object). Measured with Kotlin 2.4.10: one constant pool
 * entry for every 19 to 35 characters, so this uses less than a fifth of the entries that a class can have.
 */
internal const val MAX_PART_CHARS = 200_000

/** The registrations of one class: one source [lines] entry per registration, and the opt-in markers they need. */
internal class ClassRegistrations(val name: String, val lines: List<String>, val optIns: Set<String>)

/** A generated function with registrations of (part of) one class. */
internal class RegistrationFunction(val name: String, val lines: List<String>, val optIns: Set<String>) {
    val size: Int = lines.sumOf { it.length }
}

/**
 * Splits [items], in order, into groups of at most [maxSize] in total. An item that is larger than that gets a group of its own.
 */
internal fun <T> splitBySize(items: List<T>, maxSize: Int, size: (T) -> Int): List<List<T>> {
    val groups = mutableListOf<MutableList<T>>()
    var groupSize = 0
    for (item in items) {
        val itemSize = size(item)
        if (groups.isEmpty() || groupSize + itemSize > maxSize) {
            groups.add(mutableListOf())
            groupSize = 0
        }
        groups.last().add(item)
        groupSize += itemSize
    }
    return groups
}

/**
 * The functions that make the registrations of [classes], grouped into parts. Calling the functions in order, part by part,
 * makes the registrations in their original order, so a class is registered before its members even if they are in another part.
 *
 * Each function name has the number of its class, so that it is unique: classes `a.b.C` and `a.b_C` both give `a_b_C`.
 */
internal fun splitIntoParts(
    classes: List<ClassRegistrations>,
    maxFunctionChars: Int = MAX_FUNCTION_CHARS,
    maxPartChars: Int = MAX_PART_CHARS
): List<List<RegistrationFunction>> {
    val functions = classes.flatMapIndexed { index, cls ->
        val groups = splitBySize(cls.lines, maxFunctionChars) { it.length }
        groups.mapIndexed { groupIndex, lines ->
            val number = if (1 == groups.size) "${index + 1}" else "${index + 1}_${groupIndex + 1}"
            RegistrationFunction("register_${number}_${cls.name}", lines, cls.optIns)
        }
    }
    return splitBySize(functions, maxPartChars) { it.size }
}
