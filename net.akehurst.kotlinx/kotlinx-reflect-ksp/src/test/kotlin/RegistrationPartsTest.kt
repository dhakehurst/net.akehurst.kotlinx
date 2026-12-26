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

    private fun registrations(name: String, vararg lines: String) = ClassRegistrations(name, lines.toList(), emptySet())

    private fun names(parts: List<List<RegistrationFunction>>) = parts.map { functions -> functions.map { it.name } }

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
        val actual = splitIntoParts(listOf(registrations("a_B", "1"), registrations("a_C", "2")))
        assertEquals(listOf(listOf("register_1_a_B", "register_2_a_C")), names(actual))
    }

    @Test
    fun splitIntoParts_large_class_is_split_over_functions_and_parts_in_order() {
        val classes = listOf(registrations("a_B", "11111", "22222", "33333"), registrations("a_C", "44444"))
        val actual = splitIntoParts(classes, maxFunctionChars = 5, maxPartChars = 10)
        assertEquals(listOf(listOf("register_1_1_a_B", "register_1_2_a_B"), listOf("register_1_3_a_B", "register_2_a_C")), names(actual))
        assertEquals(listOf("11111", "22222", "33333", "44444"), actual.flatten().flatMap { it.lines })
    }

    @Test
    fun splitIntoParts_names_are_unique_for_classes_with_the_same_flat_name() {
        // for example classes 'a.b.C' and 'a.b_C'
        val actual = names(splitIntoParts(listOf(registrations("a_b_C", "1"), registrations("a_b_C", "2")))).flatten()
        assertEquals(actual.distinct(), actual)
    }

    @Test
    fun splitIntoParts_default_limits_hold_for_many_large_classes() {
        val classes = (1..100).map { c -> ClassRegistrations("C$c", (1..100).map { "x".repeat(1_000) }, setOf("Marker$c")) }
        val actual = splitIntoParts(classes)
        assertTrue(actual.flatten().all { MAX_FUNCTION_CHARS >= it.size })
        assertTrue(actual.all { functions -> MAX_PART_CHARS >= functions.sumOf { it.size } })
        assertTrue(actual.flatten().filter { it.name.endsWith("_C7") }.all { setOf("Marker7") == it.optIns })
    }
}
