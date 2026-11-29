/*
 * Copyright (C) 2026 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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
 *
 */
@file:Suppress("DEPRECATION")

package net.akehurst.kotlinx.collections

import kotlin.test.*

// The deprecated top-level functions forward to the Ext objects; no Ext import here, so these calls use them.
class test_deprecatedForwarders {

    @Test
    fun orderedSet_plus_element() {
        val r: OrderedSet<Int> = orderedSetOf(1, 2) + 3
        assertEquals(listOf(1, 2, 3), r.toList())
    }

    @Test
    fun orderedSet_plus_elements() {
        val r: OrderedSet<Int> = orderedSetOf(1, 2) + listOf(2, 3)
        assertEquals(listOf(1, 2, 3), r.toList())
    }

    @Test
    fun map_deepClone() {
        val inner = mutableListOf(1)
        val r = mapOf("a" to inner).deepClone()
        inner.add(2)
        assertEquals(mapOf("a" to listOf(1)), r)
    }

    @Test
    fun collection_deepClone() {
        val inner = mutableSetOf(1)
        val r = listOf(inner).deepClone()
        inner.add(2)
        assertEquals<Collection<Set<Int>>>(listOf(setOf(1)), r)
    }
}
