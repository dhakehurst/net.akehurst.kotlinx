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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class test_ManagedReferenceAndValue {

    @Test
    fun managedReference_type_violation_message() {
        val r = ManagedReference<String, Any>("key", "r", String::class)
        val e = assertFailsWith<IllegalArgumentException> { r.set("key", 42) }
        assertEquals("Managed Reference violation on 'r': Expected reference to 'String', but got 'Int'.", e.message)
    }

    @Test
    fun managedValue_type_violation_message() {
        val v = ManagedValue<Any>("a", "v", String::class)
        val e = assertFailsWith<IllegalArgumentException> { v.set(42) }
        assertEquals("Managed Value violation on 'v': Expected 'String', but got 'Int'.", e.message)
    }

    @Test
    fun managedReference_clear_when_unresolved_clears_reference() {
        val r = ManagedReference<String, Any>("key", "r", String::class)
        r.clear()
        assertNull(r.referenceOrNull)
        assertFalse(r.isSet)
    }

    @Test
    fun managedReference_set_new_reference_when_unresolved() {
        var changes = 0
        val r = ManagedReference<String, Any>("a", "r", String::class, onChanged = { _, _ -> changes++ })
        r.set("b", null)
        assertEquals("b", r.reference)
        assertEquals(1, changes)
    }

    @Test
    fun managedReference_set_same_reference_and_value_does_nothing() {
        var changes = 0
        val r = ManagedReference<String, Any>("a", "r", String::class, onChanged = { _, _ -> changes++ })
        r.set("a", null)
        assertEquals(0, changes)
    }

    // --- ManagedValue ---

    @Test
    fun managedValue_initial_value_is_checked() {
        assertFailsWith<IllegalArgumentException> { ManagedValue<Any>(42, "v", String::class) }
    }

    @Test
    fun managedValue_null_is_allowed() {
        val log = mutableListOf<String>()
        val v = ManagedValue<String?>(null, "v", String::class) { old, new -> log += "$old -> $new" }
        v.set("a")
        v.set(null)
        assertNull(v.get())
        assertEquals(listOf("null -> a", "a -> null"), log)
    }

    @Test
    fun managedValue_assigning_value_is_checked_and_reported() {
        val log = mutableListOf<String>()
        val v = ManagedValue<Any>("a", "v", String::class) { old, new -> log += "$old -> $new" }
        v.value = "b"
        assertFailsWith<IllegalArgumentException> { v.value = 42 }
        assertEquals("b", v.get())
        assertEquals(listOf("a -> b"), log)
    }

    @Test
    fun managedValue_equality_is_identity() {
        val a = ManagedValue<Any>("x", "a", String::class)
        val b = ManagedValue<Any>("x", "a", String::class)
        assertEquals(a, a)
        assertNotEquals(a, b)
    }

    @Test
    fun managedValue_accepts_null_and_the_expected_type_only() {
        val v = ManagedValue<Any?>("a", "v", String::class)
        assertTrue(v.accepts("b"))
        assertTrue(v.accepts(null))
        assertFalse(v.accepts(42))
        assertEquals("a", v.get())
    }

    @Test
    fun managedValue_accepts_guards_set_where_type_argument_is_not_known() {
        val log = mutableListOf<String>()

        @Suppress("UNCHECKED_CAST")
        val holder = ManagedValue<String?>("a", "v", String::class) { old, new -> log += "$old -> $new" } as MutableValue<Any?>
        if (holder.accepts(42)) holder.set(42)
        if (holder.accepts("b")) holder.set("b")
        assertEquals("b", holder.get())
        assertEquals(listOf("a -> b"), log)
    }

    @Test
    fun mutableValue_accepts_anything_by_default() {
        val v: MutableValue<Any?> = MutableValueDefault<Any?>("a")
        assertTrue(v.accepts(42))
        assertTrue(v.accepts(null))
    }

    // --- ManagedReference: assigning the key ---

    @Test
    fun managedReference_assigning_new_key_clears_resolved_and_reports() {
        val changes = mutableListOf<String>()
        val r = ManagedReference<String, Any>(null, "r", String::class) { old, new ->
            changes += "${old?.reference}:${old?.resolved} -> ${new?.reference}:${new?.resolved}"
        }
        r.set("k1", "V1")
        r.reference = "k2"
        assertEquals("k2", r.reference)
        assertNull(r.resolved)
        assertEquals(listOf("null:null -> k1:V1", "k1:V1 -> k2:null"), changes)
    }

    @Test
    fun managedReference_assigning_same_key_keeps_resolved() {
        var changes = 0
        val r = ManagedReference<String, Any>(null, "r", String::class) { _, _ -> changes++ }
        r.set("k1", "V1")
        r.reference = "k1"
        assertEquals("V1", r.resolved)
        assertEquals(1, changes)
    }

    // --- Reference equality: by key, across all Reference classes ---

    @Test
    fun references_with_same_key_are_equal_whatever_their_class() {
        val immutable = ReferenceImmutable<String, Any>("k", "V")
        val resolvable = ResolvableReferenceDefault<String, Any>("k")
        val managedResolvable = ManagedResolvableReference<String, Any>("k", "r", String::class)
        val managedSnapshot = ManagedReference<String, Any>("k", "r", String::class).current!!
        val defaultSnapshot = MutableReferenceDefault<String, Any>("k").current!!
        val all = listOf<Any>(immutable, resolvable, managedResolvable, managedSnapshot, defaultSnapshot)
        for (a in all) for (b in all) {
            assertEquals(a, b, "$a should equal $b")
            assertEquals(a.hashCode(), b.hashCode(), "hashCode of $a and $b")
        }
        assertEquals("k".hashCode(), immutable.hashCode())
        assertNotEquals<Any>(immutable, ResolvableReferenceDefault<String, Any>("other"))
    }

    @Test
    fun holders_are_compared_by_identity() {
        val managed = ManagedReference<String, Any>("k", "r", String::class)
        val default = MutableReferenceDefault<String, Any>("k")
        assertEquals<Any>(managed, managed)
        assertNotEquals<Any>(managed, default)
        assertNotEquals<Any>(managed, ManagedReference<String, Any>("k", "r", String::class))
        assertNotEquals<Any>(ManagedReference<String, Any>(null, "r", String::class), MutableReferenceDefault<String, Any>())
    }

    @Test
    fun a_holder_never_equals_a_reference() {
        val holders = listOf<Any>(ManagedReference<String, Any>("k", "r", String::class), MutableReferenceDefault<String, Any>("k"))
        val refs = listOf<Any>(ReferenceImmutable<String, Any>("k"), ResolvableReferenceDefault<String, Any>("k"))
        for (h in holders) {
            for (r in refs) {
                assertNotEquals(h, r, "$h != $r")
                assertNotEquals(r, h, "$r != $h")
            }
        }
    }

    @Test
    fun list_remove_with_a_ReferenceImmutable_removes_the_snapshot_of_a_holder() {
        val managed = ManagedReference<String, Any>("k", "r", String::class)
        val list = mutableListOf(managed.current!!)
        assertTrue(list.remove(ReferenceImmutable("k", null)))
        assertTrue(list.isEmpty())
    }

    // --- onChanged gets fixed snapshots ---

    @Test
    fun managedReference_onChanged_new_is_a_fixed_snapshot() {
        val news = mutableListOf<Reference<String, Any>?>()
        val r = ManagedReference<String, Any>(null, "r", String::class) { _, new -> news += new }
        r.set("k1", "V1")
        r.reference = "k2"

        assertEquals(2, news.size)
        assertTrue(news.all { it is ReferenceImmutable<*, *> }, "the snapshots are ReferenceImmutable")
        // the snapshots keep the values from the time of the change
        assertEquals("k1", news[0]?.reference)
        assertEquals("V1", news[0]?.resolved)
        assertEquals("k2", news[1]?.reference)
        assertNull(news[1]?.resolved)
    }

    @Test
    fun managedReference_onChanged_from_unset_to_set() {
        val changes = mutableListOf<Pair<Reference<String, Any>?, Reference<String, Any>?>>()
        val r = ManagedReference<String, Any>(null, "r", String::class) { old, new -> changes += old to new }
        r.set("k", "V")
        assertEquals(1, changes.size)
        assertNull(changes[0].first, "unset before")
        assertEquals(ReferenceImmutable<String, Any>("k"), changes[0].second)
        assertEquals("V", changes[0].second?.resolved)
    }

    @Test
    fun managedReference_onChanged_from_set_to_unset_by_clear() {
        val changes = mutableListOf<Pair<Reference<String, Any>?, Reference<String, Any>?>>()
        val r = ManagedReference<String, Any>("k", "r", String::class) { old, new -> changes += old to new }
        r.resolved = "V"
        r.clear()
        assertEquals(2, changes.size)
        assertEquals("k", changes[1].first?.reference)
        assertEquals("V", changes[1].first?.resolved)
        assertNull(changes[1].second, "unset after")
    }

    @Test
    fun managedReference_onChanged_from_set_to_unset_by_set_null() {
        val changes = mutableListOf<Pair<Reference<String, Any>?, Reference<String, Any>?>>()
        val r = ManagedReference<String, Any>("k", "r", String::class) { old, new -> changes += old to new }
        r.set(null, null)
        assertEquals(1, changes.size)
        assertEquals(ReferenceImmutable<String, Any>("k"), changes[0].first)
        assertNull(changes[0].second)
        assertFalse(r.isSet)
    }

    @Test
    fun managedReference_clear_when_unset_does_nothing() {
        var changes = 0
        val r = ManagedReference<String, Any>(null, "r", String::class) { _, _ -> changes++ }
        r.clear()
        r.set(null, null)
        assertEquals(0, changes)
    }

    // --- unset holders ---

    private fun unsetHolders(): List<MutableReference<String, Any>> = listOf(
        ManagedReference(null, "r", String::class),
        MutableReferenceDefault(),
    )

    @Test
    fun unset_holder() {
        for (h in unsetHolders()) {
            assertFalse(h.isSet, "$h")
            assertNull(h.referenceOrNull, "$h")
            assertNull(h.current, "$h")
            assertNull(h.resolved, "$h")
            assertEquals(ResolutionState.NOT_ATTEMPTED, h.resolution, "$h")
            assertFailsWith<IllegalStateException>("$h") { h.reference }
            assertFailsWith<IllegalStateException>("$h") { h.resolved = "V" }
            assertFailsWith<IllegalStateException>("$h") { h.resolutionFailed() }
            h.resolved = null // allowed: nothing changes
            h.resetResolution() // allowed: nothing changes
            assertFalse(h.isSet, "$h")
        }
    }

    @Test
    fun unset_holder_can_be_set() {
        for (h in unsetHolders()) {
            h.reference = "k"
            assertTrue(h.isSet, "$h")
            assertEquals("k", h.reference, "$h")
            assertEquals("k", h.referenceOrNull, "$h")
            assertEquals(ReferenceImmutable<String, Any>("k"), h.current, "$h")
            h.resolved = "V"
            assertEquals("V", h.current?.resolved, "$h")
        }
    }

    @Test
    fun clear_unsets_a_holder() {
        for (h in unsetHolders()) {
            h.set("k", "V")
            h.clear()
            assertFalse(h.isSet, "$h")
            assertNull(h.referenceOrNull, "$h")
            assertNull(h.resolved, "$h")
            assertNull(h.current, "$h")
            assertFailsWith<IllegalStateException>("$h") { h.reference }
        }
    }

    @Test
    fun set_null_unsets_a_holder() {
        for (h in unsetHolders()) {
            h.set("k", "V")
            h.set(null, null)
            assertFalse(h.isSet, "$h")
            assertNull(h.resolved, "$h")
            assertNull(h.current, "$h")
        }
    }

    @Test
    fun set_null_key_with_an_object_fails() {
        for (h in unsetHolders()) {
            h.set("k", "V")
            assertFailsWith<IllegalArgumentException>("$h") { h.set(null, "W") }
            assertEquals("k", h.reference, "$h")
            assertEquals("V", h.resolved, "$h")
        }
    }

    @Test
    fun unset_message_names_the_property() {
        val e = assertFailsWith<IllegalStateException> { ManagedReference<String, Any>(null, "owner", String::class).reference }
        assertEquals("Reference 'owner' is not set", e.message)
    }

    @Test
    fun current_is_a_fixed_snapshot() {
        for (h in unsetHolders()) {
            h.set("k", "V")
            val snapshot = h.current!!
            h.set("k2", null)
            assertEquals("k", snapshot.reference, "$h")
            assertEquals("V", snapshot.resolved, "$h")
        }
    }

    // --- ResolvableReference: key fixed, resolved can be set ---

    @Test
    fun resolvableReferenceDefault_resolved_can_be_set() {
        val r = ResolvableReferenceDefault<String, Any>("k")
        assertNull(r.resolved)
        r.resolved = "V"
        assertEquals("V", r.resolved)
        assertEquals("k", r.reference)
        assertEquals("W", ResolvableReferenceDefault<String, Any>("k", "W").resolved)
    }

    @Test
    fun managedResolvableReference_checks_the_resolved_type() {
        val r = ManagedResolvableReference<String, Any>("k", "r", String::class)
        r.resolved = "V"
        assertEquals("V", r.resolved)
        val e = assertFailsWith<IllegalArgumentException> { r.resolved = 42 }
        assertEquals("Managed Reference violation on 'r': Expected reference to 'String', but got 'Int'.", e.message)
        assertEquals("V", r.resolved)
        r.resolved = null
        assertNull(r.resolved)
    }

    @Test
    fun managedResolvableReference_checks_the_type_given_at_construction() {
        assertFailsWith<IllegalArgumentException> { ManagedResolvableReference<String, Any>("k", "r", String::class, 42) }
    }
}
