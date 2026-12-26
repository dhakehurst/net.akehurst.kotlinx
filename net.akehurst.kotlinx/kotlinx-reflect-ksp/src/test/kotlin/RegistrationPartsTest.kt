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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RegistrationPartsTest {

    private fun cls(name: String, vararg members: MemberCode, optIns: Set<String> = emptySet()) =
        ClassRegistrations(name, "$name::class", name, listOf("register $name"), members.toList(), optIns)

    private fun property(name: String) = PropertyCode(name, null)

    private fun names(parts: List<List<RegistrationGroup>>) = parts.map { groups -> groups.map { it.functionName } }

    /** The registrations that the generated code of [groups] makes, in order. */
    private fun registrations(groups: List<RegistrationGroup>): List<String> =
        groups.flatMap { it.classLines + it.members.map { m -> m.registration(SharedCode()) } }

    @Test
    fun splitBySize_nothing_gives_no_groups() {
        assertEquals(emptyList(), splitBySize(emptyList<String>(), 10) { it.length })
    }

    @Test
    fun splitBySize_fills_each_group_up_to_the_limit() {
        val actual = splitBySize(listOf("aaaaa", "bbbbb", "c", "dddd"), 10) { it.length }
        assertEquals(listOf(listOf("aaaaa", "bbbbb"), listOf("c", "dddd")), actual)
    }

    @Test
    fun splitBySize_item_over_the_limit_is_alone() {
        val actual = splitBySize(listOf("a", "bbbbbbbbbbbb", "c"), 10) { it.length }
        assertEquals(listOf(listOf("a"), listOf("bbbbbbbbbbbb"), listOf("c")), actual)
    }

    @Test
    fun splitIntoParts_no_classes_gives_no_parts() {
        assertEquals(emptyList(), splitIntoParts(emptyList()))
    }

    @Test
    fun splitIntoParts_small_classes_share_a_part() {
        val actual = splitIntoParts(listOf(cls("a_B", property("p")), cls("a_C", property("p"))))
        assertEquals(listOf(listOf("register_1_a_B", "register_2_a_C")), names(actual))
    }

    @Test
    fun splitIntoParts_class_without_members_is_registered() {
        val actual = splitIntoParts(listOf(cls("a_B")))
        assertEquals(listOf(listOf("register_1_a_B")), names(actual))
        assertEquals("private fun register_1_a_B() {\n    register a_B\n}", actual.single().single().generate(SharedCode()))
    }

    @Test
    fun splitIntoParts_large_class_is_split_over_functions_and_parts_in_order() {
        val classes = listOf(cls("a_B", property("p1"), property("p2"), property("p3")), cls("a_C", property("p4")))
        val memberSize = property("p1").size
        val firstGroupSize = splitIntoParts(classes, maxFunctionChars = memberSize).flatten().first().sizeWithSharedCode
        val actual = splitIntoParts(classes, maxFunctionChars = memberSize, maxPartChars = 2 * firstGroupSize - 1)
        assertEquals(listOf("register_1_1_a_B", "register_1_2_a_B", "register_1_3_a_B", "register_2_a_C"), names(actual).flatten())
        assertTrue(1 < actual.size)
        assertEquals(
            listOf("register a_B") + (1..3).map { "members.addProperty(\"p$it\", false)" } + "register a_C" + "members.addProperty(\"p4\", false)",
            registrations(actual.flatten())
        )
    }

    @Test
    fun splitIntoParts_names_are_unique_for_classes_with_the_same_flat_name() {
        // for example classes 'a.b.C' and 'a.b_C'
        val actual = names(splitIntoParts(listOf(cls("a_b_C"), cls("a_b_C")))).flatten()
        assertEquals(actual.distinct(), actual)
    }

    @Test
    fun splitIntoParts_default_limits_hold_for_many_large_classes() {
        val classes = (1..100).map { c -> cls("C$c", *Array(100) { property("x".repeat(500)) }, optIns = setOf("Marker$c")) }
        val actual = splitIntoParts(classes)
        assertTrue(actual.flatten().all { MAX_FUNCTION_CHARS >= it.members.sumOf { m -> m.size } })
        assertTrue(actual.all { groups -> MAX_PART_CHARS >= groups.sumOf { it.size } })
        assertTrue(actual.flatten().filter { it.functionName.endsWith("_C7") }.all { setOf("Marker7") == it.cls.optIns })
    }

    @Test
    fun splitIntoParts_constructor_with_many_default_values_is_split_by_number_of_arguments() {
        val parameters = List(200) { ParameterCode("ParameterType(kotlin.Long::class, false)", "kotlin.Long") }
        val constructor = CallableCode(CallableKind.CONSTRUCTOR, "", "a.B", parameters, 0..200)
        val groups = splitIntoParts(listOf(cls("a_B", constructor))).flatten()
        assertTrue(1 < groups.size)
        assertTrue(groups.all { MAX_FUNCTION_CHARS >= it.members.sumOf { m -> m.size } })
        // each number of arguments is in one group only
        val calls = groups.flatMap { g -> g.members.flatMap { it.calls(SharedCode()) } }.joinToString("\n")
        assertEquals((0..200).toList(), Regex("""a\.B\((.*)\)$""", RegexOption.MULTILINE).findAll(calls).map { it.value.split("cast_").size - 1 }.toList())
    }
}
