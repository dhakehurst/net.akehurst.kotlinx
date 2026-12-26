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
 *    a constructor that has 90 default parameters, as there is a call for each number of arguments;
 *  - a class has at most 65535 constant pool entries ("Class too large"), used by about 500 typical registered classes.
 * Other targets have no such low limits, but get the same code.
 *
 * The size of the generated source is the measure for both. Every byte of bytecode and every constant comes from some
 * source text, so a limit on the text is a limit on them too, with no need to know what the compiler generates.
 */

/**
 * The most characters of members (their registrations and calls) in one group. Measured with Kotlin 2.4.10, with the shortest possible
 * names: at most 33 KB of bytecode in one function, so this leaves room for changes in the compiler.
 */
internal const val MAX_FUNCTION_CHARS = 50_000

/**
 * The most characters of registrations in one part (a file with one object). Measured with Kotlin 2.4.10, with the shortest possible
 * names: one constant pool entry for every 12 characters or more, so this uses less than a third of the entries that a class can have.
 */
internal const val MAX_PART_CHARS = 200_000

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
 * The registrations of [classes], in groups that each have their own functions, and those grouped into parts. Running the groups in order,
 * part by part, registers a class before its members even if they are in another part.
 *
 * Each group has the number of its class, so that the names of its functions are unique: classes `a.b.C` and `a.b_C` both give `a_b_C`.
 */
internal fun splitIntoParts(
    classes: List<ClassRegistrations>,
    maxFunctionChars: Int = MAX_FUNCTION_CHARS,
    maxPartChars: Int = MAX_PART_CHARS
): List<List<RegistrationGroup>> {
    val groups = classes.flatMapIndexed { index, cls ->
        val members = cls.members.flatMap { it.split(maxFunctionChars) }
        val split = splitBySize(members, maxFunctionChars) { it.size }.ifEmpty { listOf(emptyList()) } // a class may have no members
        split.mapIndexed { groupIndex, group ->
            val number = if (1 == split.size) "${index + 1}" else "${index + 1}_${groupIndex + 1}"
            RegistrationGroup(cls, number, if (0 == groupIndex) cls.classLines else emptyList(), group)
        }
    }
    return splitBySize(groups, maxPartChars) { it.sizeWithSharedCode }
}
