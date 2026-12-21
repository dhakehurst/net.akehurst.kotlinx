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

import net.akehurst.kotlinx.utils.HierarchicalReferenceStoreExt.resolve
import net.akehurst.kotlinx.utils.ReferenceExt.mutable
import net.akehurst.kotlinx.utils.ReferenceExt.mutableOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class test_ReferenceHolder {

    interface Shape
    data class Circle(val name: String) : Shape
    data class Square(val name: String) : Shape

    // A read-only, covariant property as a model API exposes it, redefined with a narrower type in a subclass.
    interface Owner {
        val shape: ReferenceHolder<Any, Shape>
    }

    interface CircleOwner : Owner {
        override val shape: ReferenceHolder<Any, Circle>
    }

    class CircleOwnerImpl : CircleOwner {
        override val shape: ReferenceHolder<Any, Circle> = ManagedReference(null, "shape", Circle::class)
    }

    // --- covariance and the mutable view ---

    @Test
    fun holder_is_covariant() {
        val managed = ManagedReference<String, String>("k", "r", String::class)
        val asAny: ReferenceHolder<String, Any> = managed
        managed.resolved = "V"
        assertEquals("V", asAny.resolved)
        assertEquals("k", asAny.reference)
    }

    @Test
    fun mutable_gives_the_holder_to_change() {
        val owner = CircleOwnerImpl()
        val c1 = Circle("c1")
        owner.shape.mutable.set("c1", c1)
        assertSame(c1, owner.shape.resolved)
        val asOwner: Owner = owner
        assertSame(c1, asOwner.shape.resolved)
        val m = owner.shape.mutableOrNull
        assertSame<Any?>(owner.shape, m)
    }

    @Test
    fun mutable_of_an_immutable_holder_fails() {
        val h: ReferenceHolder<String, Any> = ReferenceHolderImmutable("k", "V")
        assertFailsWith<ClassCastException> { h.mutable }
        assertNull(h.mutableOrNull)
    }

    // --- ReferenceHolderImmutable ---

    @Test
    fun immutable_holder_set() {
        val h = ReferenceHolderImmutable<String, String>("k", "V")
        assertTrue(h.isSet)
        assertEquals("k", h.reference)
        assertEquals("k", h.referenceOrNull)
        assertEquals("V", h.resolved)
        assertEquals(ResolutionState.RESOLVED, h.resolution)
        assertEquals(ReferenceImmutable<String, String>("k"), h.current)
        assertEquals("V", h.current?.resolved)
        assertEquals(ResolutionState.NOT_ATTEMPTED, ReferenceHolderImmutable<String, String>("k").resolution)
    }

    @Test
    fun immutable_holder_unset() {
        val h = ReferenceHolderImmutable<String, String>(null)
        assertFalse(h.isSet)
        assertNull(h.referenceOrNull)
        assertNull(h.resolved)
        assertNull(h.current)
        assertEquals(ResolutionState.NOT_ATTEMPTED, h.resolution)
        val e = assertFailsWith<IllegalStateException> { h.reference }
        assertEquals("Reference 'ReferenceHolderImmutable' is not set", e.message)
    }

    @Test
    fun immutable_holder_unset_with_an_object_fails() {
        assertFailsWith<IllegalArgumentException> { ReferenceHolderImmutable<String, String>(null, "V") }
    }

    // --- equality: identity, never equal to a Reference ---

    @Test
    fun holders_are_compared_by_identity_whatever_their_class() {
        val holders = listOf<Any>(
            ReferenceHolderImmutable<String, Any>("k"),
            ReferenceHolderImmutable<String, Any>("k"),
            ReferenceHolderComputed<String, Any> { ReferenceImmutable("k") },
            MutableReferenceDefault<String, Any>("k"),
            ManagedReference<String, Any>("k", "r", String::class),
            ReferenceHolderImmutable<String, Any>(null),
            MutableReferenceDefault<String, Any>(),
        )
        for (a in holders) {
            for (b in holders) {
                if (a === b) assertEquals(a, b, "$a == itself") else assertNotEquals(a, b, "$a != $b")
            }
        }
    }

    @Test
    fun immutable_holder_never_equals_a_reference() {
        val h = ReferenceHolderImmutable<String, Any>("k")
        val r = ReferenceImmutable<String, Any>("k")
        assertNotEquals<Any>(h, r)
        assertNotEquals<Any>(r, h)
        assertEquals(r, h.current)
    }

    // --- resolving through a covariant holder ---

    @Test
    fun resolve_covariant_holder_uses_the_declared_type() {
        val root = HierarchicalReferenceStoreByHashMap<Any>(null, "root")
        val c1 = Circle("c1")
        root[Circle::class, "c1"] = c1
        val owner: Owner = CircleOwnerImpl().also { it.shape.mutable.reference = "c1" }

        // looked up as a Shape (the declared type): found as the Circle stored under Circle::class
        assertSame(c1, root.resolve(owner.shape))
        assertSame(c1, owner.shape.resolved)
        assertEquals(ResolutionState.RESOLVED, owner.shape.resolution)
    }

    @Test
    fun resolve_covariant_managed_holder_marks_wrong_subtype_failed() {
        val root = HierarchicalReferenceStoreByHashMap<Any>(null, "root")
        root[Square::class, "s1"] = Square("s1")
        val owner: Owner = CircleOwnerImpl().also { it.shape.mutable.set("s1", Circle("old")) }

        // a Shape is found, but the holder holds Circles only: FAILED, nothing thrown
        assertNull(root.resolve(owner.shape))
        assertNull(owner.shape.resolved)
        assertEquals(ResolutionState.FAILED, owner.shape.resolution)
        assertEquals("s1", owner.shape.reference)
    }

    @Test
    fun accepts_checks_the_managed_type() {
        val managed: MutableReference<String, Any> = ManagedReference("k", "r", String::class)
        assertTrue(managed.accepts("V"))
        assertFalse(managed.accepts(42))
        assertFailsWith<IllegalArgumentException> { managed.resolved = 42 } // assigning still throws
        val plain: MutableReference<String, Any> = MutableReferenceDefault("k")
        assertTrue(plain.accepts(42))
    }

    @Test
    fun resolve_immutable_holder_returns_the_object_and_changes_nothing() {
        val root = HierarchicalReferenceStoreByHashMap<Any>(null, "root")
        val c1 = Circle("c1")
        root[Circle::class, "c1"] = c1
        val h: ReferenceHolder<Any, Shape> = ReferenceHolderImmutable("c1")
        assertSame(c1, root.resolve(h))
        assertNull(h.resolved)
        assertNull(root.resolve(ReferenceHolderImmutable<Any, Shape>("missing"), clearIfNotFound = true))
    }

    @Test
    fun resolve_unset_holder_gives_null() {
        val root = HierarchicalReferenceStoreByHashMap<Any>(null, "root")
        val h: ReferenceHolder<Any, Shape> = ReferenceHolderImmutable(null)
        assertNull(root.resolve(h, clearIfNotFound = true))
    }

    // --- collection elements: ResolvableReference resolved through a wider type ---

    @Test
    fun resolve_covariant_managed_resolvable_reference_marks_wrong_subtype_failed() {
        val root = HierarchicalReferenceStoreByHashMap<Any>(null, "root")
        root[Square::class, "s1"] = Square("s1")
        val element = ManagedResolvableReference<Any, Circle>("s1", "e", Circle::class, Circle("old"))
        val asShape: Reference<Any, Shape> = element

        assertNull(root.resolve(asShape)) // a Shape is found, but the element holds Circles only
        assertNull(element.resolved)
        assertEquals(ResolutionState.FAILED, element.resolution)
    }

    @Test
    fun resolve_covariant_managed_resolvable_reference_sets_right_subtype() {
        val root = HierarchicalReferenceStoreByHashMap<Any>(null, "root")
        val c1 = Circle("c1")
        root[Circle::class, "c1"] = c1
        val element = ManagedResolvableReference<Any, Circle>("c1", "e", Circle::class)
        val asShape: Reference<Any, Shape> = element

        assertSame(c1, root.resolve(asShape))
        assertSame(c1, element.resolved)
    }

    @Test
    fun resolvable_accepts_checks_the_managed_type() {
        val managed: ResolvableReference<String, Any> = ManagedResolvableReference("k", "r", String::class)
        assertTrue(managed.accepts("V"))
        assertFalse(managed.accepts(42))
        assertFailsWith<IllegalArgumentException> { managed.resolved = 42 } // assigning still throws
        assertTrue(ResolvableReferenceDefault<String, Any>("k").accepts(42))
    }

    // --- resolveWith: resolving without knowing the type argument ---

    @Test
    fun resolveWith_sets_an_accepted_value() {
        val ref: ResolvableReference<String, Any> = ManagedResolvableReference("k", "r", String::class)
        val holder: MutableReference<String, Any> = ManagedReference("k", "h", String::class)
        assertTrue(ref.resolveWith("V"))
        assertTrue(holder.resolveWith("V"))
        assertEquals("V", ref.resolved)
        assertEquals("V", holder.resolved)
        assertEquals(ResolutionState.RESOLVED, ref.resolution)
        assertEquals(ResolutionState.RESOLVED, holder.resolution)
    }

    @Test
    fun resolveWith_marks_a_wrong_type_failed_without_throwing() {
        val ref: ResolvableReference<String, Any> = ManagedResolvableReference("k", "r", String::class)
        val holder: MutableReference<String, Any> = ManagedReference("k", "h", String::class)
        ref.resolved = "earlier"
        holder.resolved = "earlier"
        assertFalse(ref.resolveWith(42))
        assertFalse(holder.resolveWith(42))
        assertNull(ref.resolved)
        assertNull(holder.resolved)
        assertEquals(ResolutionState.FAILED, ref.resolution)
        assertEquals(ResolutionState.FAILED, holder.resolution)
    }

    @Test
    fun resolveWith_null_keeps_an_earlier_object() {
        val ref = ResolvableReferenceDefault<String, Any>("k")
        val holder = MutableReferenceDefault<String, Any>("k")
        ref.resolved = "earlier"
        holder.resolved = "earlier"
        assertFalse(ref.resolveWith(null))
        assertFalse(holder.resolveWith(null))
        assertEquals("earlier", ref.resolved)
        assertEquals("earlier", holder.resolved)
        assertEquals(ResolutionState.RESOLVED, ref.resolution)
        assertEquals(ResolutionState.RESOLVED, holder.resolution)
    }

    @Test
    fun resolveWith_null_marks_failed_when_nothing_was_resolved() {
        val ref = ResolvableReferenceDefault<String, Any>("k")
        val holder = MutableReferenceDefault<String, Any>("k")
        assertFalse(ref.resolveWith(null))
        assertFalse(holder.resolveWith(null))
        assertEquals(ResolutionState.FAILED, ref.resolution)
        assertEquals(ResolutionState.FAILED, holder.resolution)
    }

    @Test
    fun resolveWith_leaves_an_unset_holder_unchanged() {
        val changes = mutableListOf<String>()
        val holder = ManagedReference<String, Any>(null, "h", String::class) { old, new -> changes.add("$old -> $new") }
        assertFalse(holder.resolveWith("V"))
        assertFalse(holder.resolveWith(null))
        assertFalse(holder.isSet)
        assertNull(holder.resolved)
        assertEquals(ResolutionState.NOT_ATTEMPTED, holder.resolution)
        assertEquals(emptyList(), changes)
    }

    @Test
    fun resolveWith_reports_the_change_of_a_managed_reference() {
        val changes = mutableListOf<String>()
        val holder = ManagedReference<String, Any>("k", "h", String::class) { old, new -> changes.add("${old?.resolved} -> ${new?.resolved}") }
        holder.resolveWith("V")
        holder.resolveWith(42)
        assertEquals(listOf("null -> V", "V -> null"), changes)
    }

    // --- ReferenceHolderComputed ---

    @Test
    fun computed_holder_follows_its_source() {
        val c1 = Circle("c1")
        val source = MutableReferenceDefault<String, Circle>()
        val computed: ReferenceHolder<String, Shape> = ReferenceHolderComputed { source.current }
        assertFalse(computed.isSet)
        assertNull(computed.referenceOrNull)
        assertNull(computed.current)
        assertEquals(ResolutionState.NOT_ATTEMPTED, computed.resolution)
        val e = assertFailsWith<IllegalStateException> { computed.reference }
        assertEquals("Reference 'ReferenceHolderComputed' is not set", e.message)

        source.set("c1", c1)
        assertTrue(computed.isSet)
        assertEquals("c1", computed.reference)
        assertSame(c1, computed.resolved)
        assertEquals(ResolutionState.RESOLVED, computed.resolution)
        assertEquals(ReferenceImmutable<String, Shape>("c1"), computed.current)

        source.clear()
        assertFalse(computed.isSet)
    }

    @Test
    fun computed_holder_is_not_mutable() {
        val computed: ReferenceHolder<String, Any> = ReferenceHolderComputed { ReferenceImmutable("k") }
        assertNull(computed.mutableOrNull)
        val root = HierarchicalReferenceStoreByHashMap<String>(null, "root")
        root[String::class, "k"] = "V"
        assertEquals("V", root.resolve(computed)) // gives the object, changes nothing
        assertNull(computed.resolved)
    }
}
