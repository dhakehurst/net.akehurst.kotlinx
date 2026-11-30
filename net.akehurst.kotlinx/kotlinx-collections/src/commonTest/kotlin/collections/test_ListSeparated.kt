/**
 * Copyright (C) 2026 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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
package net.akehurst.kotlinx.collections

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class test_ListSeparated {

    private fun sample(): MutableListSeparatedArrayList<Any, String, Char> {
        val l = MutableListSeparatedArrayList<Any, String, Char>()
        l.addAll(listOf("a", ',', "b", ',', "c"))
        return l
    }

    @Test
    fun items_and_separators() {
        val l = sample()
        assertEquals(listOf("a", "b", "c"), l.items)
        assertEquals(listOf(',', ','), l.separators)
    }

    @Test
    fun views_are_live() {
        val l = sample()
        val items = l.items
        l.add(';')
        l.add("d")
        assertEquals(listOf("a", "b", "c", "d"), items)
        assertEquals(listOf(',', ',', ';'), l.separators)
    }

    @Test
    fun set_through_views() {
        val l = sample()
        l.items[1] = "B"
        l.separators[0] = ';'
        assertEquals(listOf<Any>("a", ';', "B", ',', "c"), l.elements)
    }

    @Test
    fun empty() {
        val l = MutableListSeparatedArrayList<Any, String, Char>()
        assertEquals(emptyList(), l.items)
        assertEquals(emptyList(), l.separators)
    }

    @Test
    fun add_and_remove_on_views_fail() {
        val l = sample()
        assertFailsWith<UnsupportedOperationException> { l.items.add("x") }
        assertFailsWith<UnsupportedOperationException> { l.separators.removeAt(0) }
        assertFailsWith<IndexOutOfBoundsException> { l.items[3] }
    }

    @Test
    fun immutable_version() {
        val l = ListSeparatedArrayList<Any, String, Char>(listOf("a", ',', "b"))
        assertEquals(listOf("a", "b"), l.items)
        assertEquals(listOf(','), l.separators)
    }
}
