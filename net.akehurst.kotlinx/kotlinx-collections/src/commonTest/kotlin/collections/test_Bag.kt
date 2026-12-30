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

package net.akehurst.kotlinx.collections

import net.akehurst.kotlinx.collections.BagExt.plusAll
import net.akehurst.kotlinx.collections.BagExt.plusElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class test_Bag {

    // --- construction, size, count ---

    @Test
    fun bagOf_keeps_duplicates() {
        val b = bagOf(1, 1, 2)
        assertEquals(3, b.size)
        assertEquals(2, b.count { 1 == it })
        assertEquals(1, b.count { 2 == it })
        assertEquals(0, b.count { 3 == it })
    }

    @Test
    fun count_of_null() {
        val b = bagOf(null, 1, null)
        assertEquals(2, b.count { null == it })
    }

    @Test
    fun contains_and_containsAll() {
        val b = bagOf(1, 2, 2)
        assertTrue(b.contains(2))
        assertFalse(b.contains(4))
        assertTrue(b.containsAll(listOf(2, 1)))
        assertFalse(b.containsAll(listOf(1, 4)))
    }

    @Test
    fun toString_is_like_a_list() {
        assertEquals("[1, 1, 2]", bagOf(1, 1, 2).toString())
        assertEquals("[1, 1, 2]", mutableBagOf(1, 1, 2).toString())
    }

    @Test
    fun toBag_from_collection() {
        val b = listOf(2, 1, 2, 3).toBag()
        assertEquals(4, b.size)
        assertEquals(2, b.count { 2 == it })
    }

    @Test
    fun toBag_from_non_collection_iterable() {
        val iterable = Iterable { listOf(2, 1, 2, 3).iterator() }
        val b = iterable.toBag()
        assertEquals(4, b.size)
        assertEquals(2, b.count { 2 == it })
        assertEquals(bagOf(1, 2, 2, 3), b)
    }

    @Test
    fun toMutableBag_is_a_copy() {
        val source = mutableListOf(1, 2)
        val b = source.toMutableBag()
        source.add(3)
        assertEquals(bagOf(1, 2), b)
    }

    @Test
    fun toMutableBag_from_non_collection_iterable() {
        val iterable = Iterable { listOf(1, 1).iterator() }
        assertEquals(bagOf(1, 1), iterable.toMutableBag())
    }

    // --- empty ---

    @Test
    fun emptyBag_is_empty() {
        val b = emptyBag<Int>()
        assertEquals(0, b.size)
        assertTrue(b.isEmpty())
        assertFalse(b.iterator().hasNext())
        assertFalse(b.contains(1))
        assertEquals(0, b.count { 1 == it })
        assertTrue(b.containsAll(emptyList()))
        assertEquals("[]", b.toString())
    }

    @Test
    fun emptyBag_equals_other_empty_bags_only() {
        assertEquals(emptyBag<Int>(), bagOf<Int>())
        assertEquals(bagOf<Int>(), emptyBag<Int>())
        assertEquals(emptyBag<Int>(), mutableBagOf<Int>())
        assertEquals(emptyBag<Int>().hashCode(), bagOf<Int>().hashCode())
        assertNotEquals<Any>(emptyBag<Int>(), emptyList<Int>())
        assertNotEquals<Any>(emptyBag<Int>(), emptySet<Int>())
        assertNotEquals<Any>(emptyList<Int>(), emptyBag<Int>())
    }

    // --- mutable ---

    @Test
    fun mutableBag_add_keeps_duplicates() {
        val b = mutableBagOf(1, 2)
        assertTrue(b.add(1))
        assertEquals(3, b.size)
        assertEquals(2, b.count { 1 == it })
    }

    @Test
    fun mutableBag_remove_removes_one_occurrence() {
        val b = mutableBagOf(1, 2, 1)
        assertTrue(b.remove(1))
        assertEquals(1, b.count { 1 == it })
        assertFalse(b.remove(9))
        assertEquals(bagOf(1, 2), b)
    }

    @Test
    fun mutableBag_addAll_removeAll_retainAll_clear() {
        val b = mutableBagOf(1, 2)
        assertTrue(b.addAll(listOf(2, 3)))
        assertEquals(bagOf(1, 2, 2, 3), b)
        assertTrue(b.removeAll(listOf(2)))
        assertEquals(bagOf(1, 3), b)
        assertTrue(b.retainAll(listOf(3)))
        assertEquals(bagOf(3), b)
        b.clear()
        assertTrue(b.isEmpty())
    }

    @Test
    fun mutableBag_iterator_remove() {
        val b = mutableBagOf(1, 2, 3)
        val it = b.iterator()
        it.next()
        it.remove()
        assertEquals(bagOf(2, 3), b)
    }

    // --- plusElement, plusAll ---

    @Test
    fun plusElement_adds_an_occurrence() {
        val b = bagOf(1, 2)
        val r = b.plusElement(1)
        assertEquals(bagOf(1, 1, 2), r)
        // original unchanged
        assertEquals(bagOf(1, 2), b)
    }

    @Test
    fun plusAll_keeps_duplicates() {
        val b = bagOf(1, 2)
        val r = b.plusAll(listOf(2, 3))
        assertEquals(bagOf(1, 2, 2, 3), r)
        assertEquals(bagOf(1, 2), b)
    }

    // --- equality ---

    @Test
    fun equals_ignores_order() {
        val a = bagOf(1, 2, 1, 3)
        val b = mutableBagOf(3, 1, 1, 2)
        assertEquals<Bag<Int>>(a, b)
        assertEquals<Bag<Int>>(b, a)
    }

    @Test
    fun equals_respects_counts() {
        assertNotEquals(bagOf(1, 1, 2), bagOf(1, 2, 2))
        assertNotEquals(bagOf(1, 2), bagOf(1, 1, 2))
        assertNotEquals(bagOf(1, 1, 2), bagOf(1, 2))
    }

    @Test
    fun equals_with_different_elements() {
        assertNotEquals(bagOf(1, 2), bagOf(1, 3))
        assertNotEquals(bagOf<Int?>(null, 1), bagOf<Int?>(1, 1))
        assertEquals(bagOf<Int?>(null, 1), bagOf<Int?>(1, null))
    }

    @Test
    fun not_equal_to_list_or_set_with_same_elements() {
        val b = bagOf(1, 2)
        val l = listOf(1, 2)
        val s = setOf(1, 2)
        assertFalse(b.equals(l))
        assertFalse(l.equals(b))
        assertFalse(b.equals(s))
        assertFalse(s.equals(b))
        assertFalse(b.equals(orderedSetOf(1, 2)))
        assertFalse(orderedSetOf(1, 2).equals(b))
    }

    @Test
    fun hashCode_equal_for_equal_bags() {
        val a = bagOf(1, 2, 1, 3)
        val b = mutableBagOf(3, 1, 2, 1)
        assertEquals(a.hashCode(), b.hashCode())
        assertEquals(bagOf("x", null).hashCode(), bagOf(null, "x").hashCode())
    }

    @Test
    fun mutableBag_change_changes_equality() {
        val a = bagOf(1, 2)
        val b = mutableBagOf(1)
        assertNotEquals<Bag<Int>>(a, b)
        b.add(2)
        assertEquals<Bag<Int>>(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }
}
