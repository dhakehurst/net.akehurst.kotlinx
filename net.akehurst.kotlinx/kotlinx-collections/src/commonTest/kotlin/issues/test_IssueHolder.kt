/*
 * Copyright (C) 2026 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *          http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.akehurst.kotlinx.issues.ram

import net.akehurst.kotlinx.issues.api.Issue
import net.akehurst.kotlinx.issues.api.IssueCode
import net.akehurst.kotlinx.issues.api.IssueKind
import net.akehurst.kotlinx.issues.ram.IssueCollectionExt.plus
import net.akehurst.kotlinx.utils.PublicValueType
import kotlin.test.*

class test_IssueHolder {

    @Test
    fun new_holder_is_empty() {
        val h = IssueHolder<String>()
        assertTrue(h.isEmpty())
        assertEquals(0, h.size)
        assertTrue(h.all.isEmpty())
        assertTrue(h.errors.isEmpty())
        assertTrue(h.warnings.isEmpty())
        assertTrue(h.informations.isEmpty())
        assertEquals("", h.toString())
    }

    @Test
    fun constructed_with_initial_issues() {
        val i = IssueDefault(IssueKind.ERROR, "loc", null, "msg")
        val h = IssueHolder(listOf(i))
        assertEquals(1, h.size)
        assertTrue(h.contains(i))
    }

    @Test
    fun raise_helpers_create_issues_of_the_right_kind() {
        val h = IssueHolder<String>()
        h.info("l1", null, "i")
        h.warn("l2", null, "w")
        h.error("l3", null, "e", data = 7)
        h.raise(IssueKind.WARNING, null, null, "w2")

        assertEquals(4, h.size)
        assertEquals(listOf(IssueDefault(IssueKind.INFORMATION, "l1", null, "i")), h.informations)
        assertEquals(listOf(IssueDefault(IssueKind.WARNING, "l2", null, "w"), IssueDefault<String>(IssueKind.WARNING, null, null, "w2")), h.warnings)
        assertEquals(listOf(IssueDefault(IssueKind.ERROR, "l3", null, "e", data = 7)), h.errors)
    }

    @Test
    fun issue_properties() {
        val i = IssueDefault(IssueKind.ERROR, "loc", null, "msg", data = listOf(1))
        assertEquals(IssueKind.ERROR, i.kind)
        assertEquals("loc", i.location)
        assertEquals("msg", i.message)
        assertEquals(listOf(1), i.data)
    }

    @Test
    fun identical_issues_are_held_once() {
        val h = IssueHolder<String>()
        h.error("l", null, "e")
        h.error("l", null, "e")
        assertEquals(1, h.size)
        assertEquals(1, h.errors.size)
    }

    @Test
    fun issues_differing_only_by_data_are_both_held() {
        val h = IssueHolder<String>()
        h.error("l", null, "e", data = 1)
        h.error("l", null, "e", data = 2)
        assertEquals(2, h.size)
    }

    @Test
    fun containsAll_and_iterator() {
        val h = IssueHolder<String>()
        h.info("a", null, "1")
        h.error("b", null, "2")
        val i1 = IssueDefault(IssueKind.INFORMATION, "a", null, "1")
        val i2 = IssueDefault(IssueKind.ERROR, "b", null, "2")
        assertTrue(h.containsAll(listOf(i1, i2)))
        assertEquals(listOf(i1, i2), h.iterator().asSequence().toList())
    }

    @Test
    fun clear_removes_all() {
        val h = IssueHolder<String>()
        h.error("l", null, "e")
        h.warn("l", null, "w")
        h.clear()
        assertTrue(h.isEmpty())
        assertTrue(h.errors.isEmpty())
    }

    @Test
    fun addAll_and_addAllFrom() {
        val a = IssueHolder<String>()
        a.error("a", null, "e")
        val b = IssueHolder<String>()
        b.addAll(listOf(IssueDefault(IssueKind.WARNING, "b", null, "w")))
        b.addAllFrom(a)
        assertEquals(2, b.size)
        assertEquals(1, b.errors.size)
        assertEquals(1, b.warnings.size)
        // source unchanged
        assertEquals(1, a.size)
    }

    @Test
    fun plus_combines_without_changing_operands() {
        val a = IssueHolder<String>()
        a.error("a", null, "e")
        val b = IssueHolder<String>()
        b.warn("b", null, "w")
        b.error("a", null, "e") // same as in a

        val c = a + b
        assertEquals(2, c.size)
        assertEquals(1, a.size)
        assertEquals(2, b.size)
    }

    @Test
    fun toString_lists_one_issue_per_line_in_insertion_order() {
        val h = IssueHolder<String>()
        h.error("a", null, "e")
        h.warn("b", null, "w")
        val expected = "${IssueDefault(IssueKind.ERROR, "a", null, "e")}\n${IssueDefault(IssueKind.WARNING, "b", null, "w")}"
        assertEquals(expected, h.toString())
    }

    @Test
    fun code_and_hint_can_be_absent() {
        val i = IssueDefault(IssueKind.ERROR, "loc", null, "msg")
        assertNull(i.code)
        assertNull(i.hint)
    }

    @Test
    fun raise_helpers_keep_code_hint_and_data() {
        val h = IssueHolder<String>()
        h.info("l1", IssueCode("I-1"), "i", "hi", 1)
        h.warn("l2", IssueCode("W-1"), "w", "hw", 2)
        h.error("l3", IssueCode("E-1"), "e", "he", 3)
        h.raise(IssueKind.ERROR, null, IssueCode("R-1"), "r", "hr", 4)

        val expected = listOf(
            IssueDefault(IssueKind.INFORMATION, "l1", IssueCode("I-1"), "i", hint = "hi", data = 1),
            IssueDefault(IssueKind.WARNING, "l2", IssueCode("W-1"), "w", hint = "hw", data = 2),
            IssueDefault(IssueKind.ERROR, "l3", IssueCode("E-1"), "e", hint = "he", data = 3),
            IssueDefault<String>(IssueKind.ERROR, null, IssueCode("R-1"), "r", hint = "hr", data = 4)
        )
        assertEquals<List<Issue<String>>>(expected, h.toList())
    }

    @Test
    fun copying_issues_keeps_code_and_hint() {
        val a = IssueHolder<String>()
        a.error("a", IssueCode("E-1"), "e", "he")

        val expected = listOf(IssueDefault(IssueKind.ERROR, "a", IssueCode("E-1"), "e", "he"))
        assertEquals<List<Issue<String>>>(expected, IssueHolder(a).toList())
        assertEquals<List<Issue<String>>>(expected, (a + IssueHolder()).toList())
        val warning = expected.first().copy(kind = IssueKind.WARNING)
        assertEquals(IssueCode("E-1"), warning.code)
        assertEquals("he", warning.hint)
    }

    @Test
    fun issues_differing_only_by_code_or_hint_are_all_held() {
        val h = IssueHolder<String>()
        h.error("l", null, "e")
        h.error("l", IssueCode("E-1"), "e")
        h.error("l", IssueCode("E-1"), "e", "h")
        assertEquals(3, h.size)
    }

    @Test
    fun issue_code_shows_its_value_and_is_a_PublicValueType() {
        val code: Any = IssueCode("E-1")
        assertEquals("E-1", code.toString())
        assertEquals("E-1", (code as PublicValueType).value)
        assertEquals<Any>(IssueCode("E-1"), code)
    }

    @Test
    fun issue_is_covariant_in_its_location() {
        val i: Issue<String> = IssueDefault(IssueKind.ERROR, "loc", null, "msg")
        val h = IssueHolder<Any>()
        h.addAll(listOf(i))
        assertEquals<List<Issue<Any>>>(listOf(i), h.errors)
    }
}
