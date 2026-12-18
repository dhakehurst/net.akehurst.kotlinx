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
import net.akehurst.kotlinx.utils.ReferenceStoreExt.resolve
import net.akehurst.kotlinx.utils.ResolutionState.FAILED
import net.akehurst.kotlinx.utils.ResolutionState.NOT_ATTEMPTED
import net.akehurst.kotlinx.utils.ResolutionState.RESOLVED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class test_ReferenceResolutionState {

    private fun allResolvable(resolved: String?): List<ResolvableReference<String, String>> = listOf(
        ResolvableReferenceDefault("k", resolved),
        ManagedResolvableReference("k", "r", String::class, resolved),
    )

    private fun allMutable(resolved: String?): List<MutableReference<String, String>> = listOf(
        MutableReferenceDefault<String, String>("k").also { it.resolved = resolved },
        ManagedReference<String, String>("k", "r", String::class).also { it.resolved = resolved },
    )

    /** The same operations on a [ResolvableReference] or a [MutableReference] holder. */
    private class Either(val r: ResolvableReference<String, String>?, val m: MutableReference<String, String>?) {
        var resolved: String?
            get() = if (null != r) r.resolved else m!!.resolved
            set(value) {
                if (null != r) r.resolved = value else m!!.resolved = value
            }
        val resolution: ResolutionState get() = if (null != r) r.resolution else m!!.resolution
        val reference: String get() = if (null != r) r.reference else m!!.reference
        fun resolutionFailed() = if (null != r) r.resolutionFailed() else m!!.resolutionFailed()
        fun resetResolution() = if (null != r) r.resetResolution() else m!!.resetResolution()
        override fun toString() = "${r ?: m}"
    }

    private fun all(resolved: String?): List<Either> = allResolvable(resolved).map { Either(it, null) } + allMutable(resolved).map { Either(null, it) }

    private fun allMutable(): List<MutableReference<String, String>> = allMutable(null)

    // --- construction ---

    @Test
    fun immutable_follows_resolved() {
        assertEquals(NOT_ATTEMPTED, ReferenceImmutable<String, String>("k").resolution)
        assertEquals(NOT_ATTEMPTED, ReferenceImmutable<String, String>("k", null).resolution)
        assertEquals(RESOLVED, ReferenceImmutable<String, String>("k", "v").resolution)
    }

    @Test
    fun constructed_without_resolved_is_not_attempted() {
        assertEquals(NOT_ATTEMPTED, ResolvableReferenceDefault<String, String>("k").resolution)
        assertEquals(NOT_ATTEMPTED, ManagedResolvableReference<String, String>("k", "r", String::class).resolution)
        assertEquals(NOT_ATTEMPTED, MutableReferenceDefault<String, String>("k").resolution)
        assertEquals(NOT_ATTEMPTED, ManagedReference<String, String>("k", "r", String::class).resolution)
    }

    @Test
    fun constructed_with_resolved_is_resolved() {
        assertEquals(RESOLVED, ResolvableReferenceDefault("k", "v").resolution)
        assertEquals(RESOLVED, ManagedResolvableReference("k", "r", String::class, "v").resolution)
    }

    // --- resolved, resolutionFailed, resetResolution ---

    @Test
    fun setting_resolved_sets_state() {
        for (ref in all(null)) {
            ref.resolved = "v"
            assertEquals(RESOLVED, ref.resolution, "$ref")
            ref.resolved = null
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
        }
    }

    @Test
    fun resolutionFailed_clears_and_marks_failed() {
        for (ref in all("v") + all(null)) {
            ref.resolutionFailed()
            assertNull(ref.resolved, "$ref")
            assertEquals(FAILED, ref.resolution, "$ref")
            assertEquals("k", ref.reference, "$ref")
        }
    }

    @Test
    fun resetResolution_clears_and_marks_not_attempted() {
        for (ref in all("v")) {
            ref.resolutionFailed()
            ref.resetResolution()
            assertNull(ref.resolved, "$ref")
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
        }
    }

    @Test
    fun setting_null_after_failure_is_not_attempted() {
        for (ref in all(null)) {
            ref.resolutionFailed()
            ref.resolved = null
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
        }
    }

    @Test
    fun resolving_after_failure_is_resolved() {
        for (ref in all(null)) {
            ref.resolutionFailed()
            ref.resolved = "v"
            assertEquals(RESOLVED, ref.resolution, "$ref")
        }
    }

    // --- MutableReference set / clear ---

    @Test
    fun set_and_clear_reset_state() {
        for (ref in allMutable()) {
            ref.resolutionFailed()
            ref.set("k2", "v")
            assertEquals(RESOLVED, ref.resolution, "$ref")
            ref.resolutionFailed()
            ref.set("k3", null)
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
            ref.resolutionFailed()
            ref.clear()
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
            assertNull(ref.referenceOrNull, "$ref")
        }
    }

    @Test
    fun new_key_after_failure_is_not_attempted() {
        for (ref in allMutable()) {
            ref.resolutionFailed()
            ref.reference = "k2"
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
            assertNull(ref.resolved, "$ref")
        }
    }

    @Test
    fun same_key_after_failure_stays_failed() {
        for (ref in allMutable()) {
            ref.resolutionFailed()
            ref.reference = "k"
            assertEquals(FAILED, ref.resolution, "$ref")
        }
    }

    @Test
    fun new_key_after_resolve_keeps_behaviour() {
        val plain = MutableReferenceDefault<String, String>("k").also { it.resolved = "v" }
        plain.reference = "k2"
        assertEquals("v", plain.resolved) // the resolved object is kept, as before
        assertEquals(RESOLVED, plain.resolution)

        val managed = ManagedReference<String, String>("k", "r", String::class).also { it.resolved = "v" }
        managed.reference = "k2"
        assertNull(managed.resolved) // the resolved object is dropped, as before
        assertEquals(NOT_ATTEMPTED, managed.resolution)
    }

    @Test
    fun managedReference_onChanged_only_for_key_or_object_changes() {
        val changes = mutableListOf<String>()
        val ref = ManagedReference<String, String>("k", "r", String::class) { old, new -> changes += "${old?.resolved} -> ${new?.resolved}" }
        ref.resolutionFailed() // nothing resolved before: only the state changes
        ref.resolved = "v"
        ref.resolutionFailed()
        assertEquals(listOf("null -> v", "v -> null"), changes)
        assertEquals(FAILED, ref.resolution)
    }

    // --- equality and hash code ignore the state ---

    @Test
    fun equality_and_hashCode_ignore_state() {
        val states = allResolvable(null)
        states[0].resolutionFailed()
        states[1].resolved = "v"
        val others: List<Reference<String, String>> = states + ReferenceImmutable("k") + ReferenceImmutable("k", "v")
        for (a in others) {
            for (b in others) {
                assertEquals(a, b, "$a == $b")
                assertEquals(a.hashCode(), b.hashCode(), "$a hash == $b hash")
            }
        }
        val holders = allMutable(null)
        holders[0].resolutionFailed()
        holders[1].resolved = "v"
        assertEquals<Any>(holders[0], holders[1])
        assertEquals(holders[0].hashCode(), holders[1].hashCode())
    }

    @Test
    fun state_change_keeps_set_membership() {
        val ref = ResolvableReferenceDefault<String, String>("k")
        val set = hashSetOf<Reference<String, String>>(ref)
        ref.resolutionFailed()
        assertEquals(true, set.contains(ref))
        ref.resolved = "v"
        assertEquals(true, set.contains(ReferenceImmutable<String, String>("k")))
    }

    // --- store resolve ---

    @Test
    fun store_resolve_sets_resolved_or_failed() {
        val store = ReferenceStoreByHashMap<String>()
        store[String::class, "k"] = "v"
        val found = ResolvableReferenceDefault<String, String>("k")
        val missing = ResolvableReferenceDefault<String, String>("missing")
        store.resolve(found)
        store.resolve(missing)
        assertEquals(RESOLVED, found.resolution)
        assertEquals(FAILED, missing.resolution)
    }

    @Test
    fun store_resolve_not_found_keeps_earlier_object_unless_asked() {
        val store = ReferenceStoreByHashMap<String>()
        val ref = ResolvableReferenceDefault<String, String>("k", "old")
        store.resolve(ref)
        assertEquals("old", ref.resolved)
        assertEquals(RESOLVED, ref.resolution)
        store.resolve(ref, clearIfNotFound = true)
        assertNull(ref.resolved)
        assertEquals(FAILED, ref.resolution)
    }

    @Test
    fun hierarchical_resolve_sets_resolved_or_failed() {
        val root = HierarchicalReferenceStoreByHashMap<String>(null, "root")
        val child = HierarchicalReferenceStoreByHashMap(root, "child")
        child.set(String::class, "leaf", "L")
        val found = ResolvableReferenceDefault<String, String>("leaf")
        val missing = ResolvableReferenceDefault<String, String>("missing")
        root.resolve(found)
        root.resolve(missing)
        assertEquals(RESOLVED, found.resolution)
        assertEquals(FAILED, missing.resolution)
    }

    @Test
    fun hierarchical_resolve_not_found_keeps_earlier_object_unless_asked() {
        val root = HierarchicalReferenceStoreByHashMap<String>(null, "root")
        val ref = ResolvableReferenceDefault<String, String>("leaf", "old")
        root.resolve(ref)
        assertEquals("old", ref.resolved)
        assertEquals(RESOLVED, ref.resolution)
        root.resolve(ref, clearIfNotFound = true)
        assertNull(ref.resolved)
        assertEquals(FAILED, ref.resolution)
    }

    @Test
    fun hierarchical_resolve_unset_holder_leaves_state() {
        val root = HierarchicalReferenceStoreByHashMap<String>(null, "root")
        for (ref in listOf<MutableReference<String, String>>(MutableReferenceDefault(), ManagedReference(null, "r", String::class))) {
            assertNull(root.resolve(ref, clearIfNotFound = true))
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
            assertEquals(false, ref.isSet, "$ref")
        }
    }

    @Test
    fun store_resolve_unset_holder_leaves_state() {
        val store = ReferenceStoreByHashMap<String>()
        for (ref in listOf<MutableReference<String, String>>(MutableReferenceDefault(), ManagedReference(null, "r", String::class))) {
            assertNull(store.resolve(ref, clearIfNotFound = true))
            assertEquals(NOT_ATTEMPTED, ref.resolution, "$ref")
            assertEquals(false, ref.isSet, "$ref")
        }
    }

    @Test
    fun store_resolve_sets_holder_resolved_or_failed() {
        val store = ReferenceStoreByHashMap<String>()
        store[String::class, "k"] = "v"
        for (found in allMutable()) {
            assertEquals("v", store.resolve(found), "$found")
            assertEquals(RESOLVED, found.resolution, "$found")
            found.reference = "missing"
            store.resolve(found, clearIfNotFound = true)
            assertEquals(FAILED, found.resolution, "$found")
        }
    }
}
