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

package net.akehurst.kotlinx.utils

import net.akehurst.kotlinx.utils.ReferenceStoreExt.resolve
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class test_ReferenceKey {

    data class Thing(val name: String)

    @Test
    fun equal_by_parts() {
        val key = ReferenceKey(listOf("a", "b"))

        assertEquals(ReferenceKey(listOf("a", "b")), key)
        assertEquals(ReferenceKey(mutableListOf("a", "b")).hashCode(), key.hashCode())
        assertNotEquals(ReferenceKey(listOf("b", "a")), key)
        assertNotEquals(ReferenceKey(listOf("a")), key)
        assertEquals(setOf(key), setOf(key, ReferenceKey(listOf("a", "b"))))
    }

    @Test
    fun part_containing_a_separator_is_kept() {
        val key = ReferenceKey(listOf("a.b", "c::d"))

        assertEquals(listOf("a.b", "c::d"), key.part)
        // the same text, but not the same key
        assertEquals(ReferenceKey(listOf("a", "b", "c::d")).toString(), key.toString())
        assertNotEquals(ReferenceKey(listOf("a", "b", "c::d")), key)
    }

    @Test
    fun text_forms() {
        val key = ReferenceKey(listOf("a", "b", "c"))

        assertEquals("a.b.c", key.toString())
        assertEquals("a::b::c", key.asString("::"))
        assertEquals("a", ReferenceKey(listOf("a")).toString())
    }

    @Test
    fun value_is_read_through_PublicValueType() {
        val obj: Any = ReferenceKey(listOf("a", "b"))

        assertTrue(obj is PublicValueType)
        assertEquals(listOf("a", "b"), obj.value)
    }

    @Test
    fun references_with_equal_keys_are_equal() {
        val ref = ResolvableReferenceDefault<ReferenceKey, Thing>(ReferenceKey(listOf("a", "b")))
        val same = ResolvableReferenceDefault<ReferenceKey, Thing>(ReferenceKey(listOf("a", "b")), Thing("x"))
        val other = ResolvableReferenceDefault<ReferenceKey, Thing>(ReferenceKey(listOf("a.b")))

        assertTrue(ref.referenceEquals(same))
        assertTrue(ref.referenceEquals(ReferenceImmutable<ReferenceKey, Thing>(ReferenceKey(listOf("a", "b")))))
        assertEquals(ref.referenceHashCode(), same.referenceHashCode())
        assertFalse(ref.referenceEquals(other))
    }

    @Test
    fun reference_resolves_from_a_store() {
        val store = ReferenceStoreByHashMap<ReferenceKey>()
        val thing = Thing("b")
        store[Thing::class, ReferenceKey(listOf("a", "b"))] = thing
        val ref = ResolvableReferenceDefault<ReferenceKey, Thing>(ReferenceKey(listOf("a", "b")))

        assertSame(thing, store.resolve(ref))
        assertSame(thing, ref.resolved)
    }
}
