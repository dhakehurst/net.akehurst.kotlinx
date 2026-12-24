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

import net.akehurst.kotlinx.utils.ManagedReference
import net.akehurst.kotlinx.utils.ManagedResolvableReference
import net.akehurst.kotlinx.utils.Reference
import net.akehurst.kotlinx.utils.ReferenceImmutable
import kotlin.test.*

/**
 * Tests for the way generated model code uses managed collections of references:
 * properties hold ManagedResolvableReference in managed collections (a ManagedReference holder is not a Reference,
 * so it is never a collection element), and onChanged/onAdded/onRemoved callbacks remove references
 * using a ReferenceImmutable copy of the old reference, and keep subsetted collections in step.
 */
private typealias Ref = ManagedResolvableReference<Any, String>

class test_managedReferenceUsage {

    private fun ref(key: String) = ManagedResolvableReference<Any, String>(key, "ref", String::class)

    /** The collection kinds generated model code uses: elements are ManagedResolvableReference. */
    private val kinds: Map<String, (onRemoved: (Ref) -> Unit) -> MutableCollection<Ref>> = mapOf(
        "Collection" to { r -> ManagedCollection("c", ManagedResolvableReference::class, onRemoved = r) },
        "List" to { r -> ManagedList("c", ManagedResolvableReference::class, onRemoved = r) },
        "Set" to { r -> ManagedSet("c", ManagedResolvableReference::class, onRemoved = r) },
        "OrderedSet" to { r -> ManagedOrderedSet("c", ManagedResolvableReference::class, onRemoved = r) },
    )

    @Test
    fun remove_with_ReferenceImmutable_removes_the_managed_reference() {
        for ((kind, create) in kinds) {
            val removed = mutableListOf<Any>()
            val c = create { removed.add(it) }
            val r1 = ref("k1")
            val r2 = ref("k2")
            c.add(r1)
            c.add(r2)

            // generated code accesses the property as a collection of Reference, and removes the 'old' reference it was given
            @Suppress("UNCHECKED_CAST")
            val asReferences = c as MutableCollection<Reference<Any, String>>
            assertTrue(asReferences.remove(ReferenceImmutable("k1", null)), kind)

            assertEquals(listOf<Any>(r2), c.toList(), kind)
            assertEquals(1, removed.size, kind)
            assertSame(r1, removed[0], "$kind: onRemoved gets the stored reference")
        }
    }

    @Test
    fun remove_with_ReferenceImmutable_of_other_key_does_nothing() {
        for ((kind, create) in kinds) {
            val removed = mutableListOf<Any>()
            val c = create { removed.add(it) }
            c.add(ref("k1"))

            @Suppress("UNCHECKED_CAST")
            val asReferences = c as MutableCollection<Reference<Any, String>>
            assertFalse(asReferences.remove(ReferenceImmutable("other", null)), kind)

            assertEquals(1, c.size, kind)
            assertTrue(removed.isEmpty(), kind)
        }
    }

    @Test
    fun contains_ReferenceImmutable_with_same_key() {
        for ((kind, create) in kinds) {
            val c = create { }
            c.add(ref("k1"))
            @Suppress("UNCHECKED_CAST")
            val asReferences = c as MutableCollection<Reference<Any, String>>
            assertTrue(asReferences.contains(ReferenceImmutable("k1", null)), kind)
        }
    }

    @Test
    fun callbacks_keep_a_subsetted_collection_in_step() {
        // Like the subset upkeep in generated model code: adding to or removing from the subset does the same to the superset.
        val all = ManagedOrderedSet<ManagedResolvableReference<Any, String>>("all", ManagedResolvableReference::class)
        val part = ManagedList<ManagedResolvableReference<Any, String>>(
            "part", ManagedResolvableReference::class,
            onAdded = { all.add(it) },
            onRemoved = { all.remove(it) }
        )
        val r1 = ref("k1")
        val r2 = ref("k2")

        part.add(r1)
        part.add(r2)
        assertEquals(listOf(r1, r2), all.toList())

        @Suppress("UNCHECKED_CAST")
        (part as MutableCollection<Reference<Any, String>>).remove(ReferenceImmutable("k1", null))
        assertEquals(listOf(r2), part.toList())
        assertEquals(listOf(r2), all.toList())

        part.clear()
        assertTrue(all.isEmpty())
    }

    @Test
    fun reference_onChanged_removes_old_reference_from_another_collection() {
        // Like a generated onChanged for a single reference that subsets a collection of references.
        val all = ManagedOrderedSet<ManagedResolvableReference<Any, String>>("all", ManagedResolvableReference::class)
        val single = ManagedReference<Any, String>(null, "single", String::class) { old, _ ->
            @Suppress("UNCHECKED_CAST")
            if (null != old) (all as MutableCollection<Reference<Any, String>>).remove(old)
        }
        val other = ref("k1")
        all.add(other)

        single.reference = "k1" // unset before: there is no old reference to remove
        assertEquals(listOf(other), all.toList())

        single.reference = "k2" // old reference had key k1: removes the reference with key k1
        assertTrue(all.isEmpty())
    }

    @Test
    fun single_reference_subsetting_a_collection_keeps_the_collection_correct_when_its_key_changes() {
        // Like a generated onChanged for a single reference that subsets a collection of references:
        // remove the old reference from the superset and add the new one.
        val all = ManagedOrderedSet<Reference<Any, String>>("all", Reference::class)
        val single = ManagedReference<Any, String>(null, "single", String::class) { old, new ->
            if (null != old) all.remove(old)
            if (null != new) all.add(new)
        }

        single.set("k1", "V1")
        assertEquals(listOf<Reference<Any, String>>(ReferenceImmutable("k1", null)), all.toList())

        single.set("k2", "V2")
        assertEquals(1, all.size)
        val element = all.first()
        assertEquals("k2", element.reference)
        assertEquals("V2", element.resolved)

        single.clear()
        assertTrue(all.isEmpty())
    }

    @Test
    fun single_reference_subsetting_a_single_reference_clears_it_when_cleared() {
        // Like a generated onChanged for a single reference that subsets another single reference:
        // the superset follows the subset, and is cleared (set to a null key) when the subset is cleared.
        val all = ManagedReference<Any, String>(null, "all", String::class)
        val part = ManagedReference<Any, String>(null, "part", String::class) { old, new ->
            if (all.current == old) all.set(new?.reference, new?.resolved)
        }

        part.set("k1", "V1")
        assertEquals("k1", all.reference)
        assertEquals("V1", all.resolved)

        part.clear()
        assertFalse(part.isSet)
        assertFalse(all.isSet)
        assertNull(all.current)
    }

    @Test
    fun collection_of_managed_resolvable_references_resolves_and_checks_type() {
        val c = ManagedOrderedSet<ManagedResolvableReference<Any, String>>("c", ManagedResolvableReference::class)
        val r1 = ManagedResolvableReference<Any, String>("k1", "r1", String::class)
        c.add(r1)

        r1.resolved = "V1" // e.g. done by a store's resolve
        assertEquals("V1", c.first().resolved)
        assertFailsWith<IllegalArgumentException> {
            @Suppress("UNCHECKED_CAST")
            (r1 as ManagedResolvableReference<Any, Any>).resolved = 42
        }

        @Suppress("UNCHECKED_CAST")
        assertTrue((c as MutableCollection<Reference<Any, String>>).remove(ReferenceImmutable("k1", null)))
        assertTrue(c.isEmpty())
    }
}
