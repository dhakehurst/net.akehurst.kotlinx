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

import net.akehurst.kotlinx.collections.CollectionExt.deepClone
import net.akehurst.kotlinx.collections.MapExt.deepClone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame

class test_deepClone {

    // more elements than one hash bucket order would keep by chance
    private val order = listOf(9, 3, 7, 1, 8, 2, 6, 4, 5, 0, 19, 13, 17, 11)

    @Test
    fun set_keepsOrder_andIsMutable() {
        val r = order.toCollection(LinkedHashSet()).deepClone()
        assertIs<MutableSet<Int>>(r)
        assertEquals(order, r.toList())
    }

    @Test
    fun orderedSet_isMutableOrderedSet_withSameOrder() {
        val r = orderedSetOf(*order.toTypedArray()).deepClone()
        assertIs<MutableOrderedSet<Int>>(r)
        assertEquals(order, r.toList())
    }

    @Test
    fun list_isMutableList_withSameOrder() {
        val r = order.deepClone()
        assertIs<MutableList<Int>>(r)
        assertEquals(order, r.toList())
    }

    @Test
    fun nestedCollections_keepOrderAndKind_andAreCopies() {
        val innerSet = order.toMutableSet()
        val innerOrdered = mutableOrderedSetOf(*order.toTypedArray())
        val innerList = order.toMutableList()
        val r = listOf<Collection<Int>>(innerSet, innerOrdered, innerList).deepClone().toList()
        assertIs<MutableSet<Int>>(r[0])
        assertIs<MutableOrderedSet<Int>>(r[1])
        assertIs<MutableList<Int>>(r[2])
        r.forEach { assertEquals(order, it.toList()) }
        r.zip(listOf(innerSet, innerOrdered, innerList)).forEach { (c, o) -> assertNotSame(o, c) }
        innerSet.add(100)
        innerOrdered.add(100)
        innerList.add(100)
        r.forEach { assertEquals(order, it.toList()) }
    }

    @Test
    fun map_keepsOrder_andNestedValuesAreOrderedCopies() {
        val inner = order.toMutableSet()
        val m = order.associateWith { if (it == 0) inner else setOf(it) }
        val r = m.deepClone()
        assertIs<MutableMap<Int, Set<Int>>>(r)
        assertEquals(order, r.keys.toList())
        val clonedInner = r.getValue(0)
        assertIs<MutableSet<Int>>(clonedInner)
        assertEquals(order, clonedInner.toList())
        inner.add(100)
        assertEquals(order, r.getValue(0).toList())
    }

    @Test
    fun nestedMap_keepsOrder() {
        val innerMap = order.associateWith { it.toString() }
        val r = listOf(innerMap).deepClone().single()
        assertIs<MutableMap<Int, String>>(r)
        assertEquals(order, r.keys.toList())
    }
}
