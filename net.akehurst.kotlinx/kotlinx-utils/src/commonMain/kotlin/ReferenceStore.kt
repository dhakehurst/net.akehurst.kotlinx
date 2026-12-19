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

import kotlin.reflect.KClass

interface ReferenceStore<R : Any> {
    operator fun <T : Any> get(clazz: KClass<T>, reference: R): T?

    /**
     * Stores [value] under type [clazz] and key [reference]. Setting `null` removes the entry.
     */
    operator fun <T : Any> set(clazz: KClass<T>, reference: R, value: T?)

    /**
     * Removes the object stored under type [clazz] and key [reference], if there is one.
     * The same as `set(clazz, reference, null)`.
     */
    fun <T : Any> remove(clazz: KClass<T>, reference: R) = set(clazz, reference, null)

    /**
     * The objects stored in this store under exactly type [clazz] (objects of subtypes stored under other types
     * are not included), in the order their keys were first stored. Empty if there are none.
     */
    fun <T : Any> values(clazz: KClass<T>): List<T>
}

interface HierarchicalReferenceStore<R : Any> : ReferenceStore<R> {
    val identity: R
    val parentReferenceStore: HierarchicalReferenceStore<R>?
    val rootReferenceStore: HierarchicalReferenceStore<R>

    /**
     * register a child with this store so qualified lookups from the root can traverse to children
     */
    fun registerChild(child: HierarchicalReferenceStore<R>)
    fun <T : Any> getOwnerForReferenceType(clazz: KClass<T>):ReferenceStore<R>?

    /**
     * Records [store] as the one store that holds objects of type [clazz].
     * Throws IllegalStateException if a different store already holds that type.
     */
    fun <T : Any> setOwnerForReferenceType(clazz: KClass<T>, store: ReferenceStore<R>)

    /**
     * Finds the object for [reference] anywhere in the tree of stores.
     * Looks first in the store that holds type [clazz]. If it isn't there, accepts an object stored under
     * any other type, with the same key, that is an instance of [clazz] (i.e. an object of a subtype).
     * Throws IllegalStateException if more than one such object matches.
     */
    fun <T : Any> findInTree(clazz: KClass<T>, reference: R): T?

    /**
     * Every object in the whole tree of stores (from the root, whichever store it is called on)
     * that is an instance of [clazz], stored under any type.
     * Each object is returned once (compared by identity, `===`), even if it is stored under more than one type or key.
     * Order: by the type the object is stored under, in the order types were first stored in the tree, then in key order.
     */
    fun <T : Any> findAllInTree(clazz: KClass<T>): List<T>

    //fun <T : Any> getQualifiedReference(clazz: KClass<T>, qualifiedReference: List<R>): T?
}

class ReferenceStoreByHashMap<R : Any> : ReferenceStore<R> {
    private val _map = LinkedHashMap<KClass<*>, LinkedHashMap<R, Any>>()

    // the values stored under clazz are all instances of clazz (see set), so the cast is safe
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> get(clazz: KClass<T>, reference: R): T? = _map[clazz]?.get(reference) as? T

    override fun <T : Any> set(clazz: KClass<T>, reference: R, value: T?) {
        when (value) {
            null -> _map[clazz]?.remove(reference)
            else -> {
                val clsMap = _map[clazz] ?: let { LinkedHashMap<R, Any>().also { _map[clazz] = it } }
                clsMap[reference] = value
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> values(clazz: KClass<T>): List<T> = _map[clazz]?.values?.toList() as List<T>? ?: emptyList()
}

/**
 * Used by the stores' resolve for a [MutableReference]: sets [value] as the resolved object if the holder accepts it,
 * else marks the holder as failed; when nothing was found, marks it as failed if [clearIfNotFound] or nothing was
 * resolved before. Returns the object set, or null.
 */
@PublishedApi
internal fun <R : Any, T : Any> MutableReference<R, T>.takeResolution(value: T?, clearIfNotFound: Boolean): T? {
    val accepted = value?.takeIf { accepts(it) }
    when {
        null != accepted -> resolved = accepted
        null != value -> resolutionFailed() // found, but not of the holder's own type
        clearIfNotFound || null == resolved -> resolutionFailed()
        else -> Unit // not found: keep the object resolved earlier
    }
    return accepted
}

/** As [MutableReference.takeResolution], for a [ResolvableReference]. */
@PublishedApi
internal fun <R : Any, T : Any> ResolvableReference<R, T>.takeResolution(value: T?, clearIfNotFound: Boolean): T? {
    val accepted = value?.takeIf { accepts(it) }
    when {
        null != accepted -> resolved = accepted
        null != value -> resolutionFailed() // found, but not of the reference's own type
        clearIfNotFound || null == resolved -> resolutionFailed()
        else -> Unit // not found: keep the object resolved earlier
    }
    return accepted
}

object ReferenceStoreExt {
    /**
     * returns the object fo the given reference if found.
     * Also, if the reference is a [ResolvableReference] and the object is found, sets it as the resolved value.
     *
     * If nothing is found, a [ResolvableReference] is marked as failed ([ResolvableReference.resolutionFailed]),
     * unless it holds an object resolved earlier and [clearIfNotFound] is false: then it is left as it is.
     * The type looked up is the declared type [T]. If the reference does not accept the found object
     * ([ResolvableReference.accepts], e.g. a ManagedResolvableReference whose own type is narrower than the declared one),
     * it is marked as failed and null is returned.
     */
    inline fun <R : Any, reified T : Any> ReferenceStore<R>.resolve(reference: Reference<R, T>, clearIfNotFound: Boolean = false): T? {
        val value = this[T::class, reference.reference]
        @Suppress("UNCHECKED_CAST") // the reference's own T may be narrower: checked with accepts() before setting
        return if (reference is ResolvableReference<*, *>) (reference as ResolvableReference<R, T>).takeResolution(value, clearIfNotFound) else value
    }

    /**
     * The same as resolve for a [Reference], for the reference a [ReferenceHolder] holds. The type looked up is
     * the holder's declared type [T], so a holder seen through a covariant `ReferenceHolder<R, Super>` is resolved
     * as a `Super`. If the holder is a [MutableReference], the found object is set as its resolved value, or it is
     * marked as failed as described there. If the holder does not accept the found object ([MutableReference.accepts],
     * e.g. a ManagedReference whose own type is narrower than the declared one), it is marked as failed and null is returned.
     * A MutableReferenceDefault does no type check, so seen through a wider type it can be given an object of that wider type.
     * Any other holder (e.g. a [ReferenceHolderImmutable]) is not changed. An unset holder is never changed, and gives null.
     */
    inline fun <R : Any, reified T : Any> ReferenceStore<R>.resolve(holder: ReferenceHolder<R, T>, clearIfNotFound: Boolean = false): T? {
        val ref = holder.referenceOrNull ?: return null
        val value = this[T::class, ref]
        @Suppress("UNCHECKED_CAST") // the holder's own T may be narrower: checked with accepts() before setting
        return if (holder is MutableReference<*, *>) (holder as MutableReference<R, T>).takeResolution(value, clearIfNotFound) else value
    }
}

/**
 * References can be qualified (string separated by '.')
 * when ref {
 *   is qualified -> find store from root
 *   else -> find in local, if null find first from root down
 * }
 */
class HierarchicalReferenceStoreByHashMap<R : Any>(
    override val parentReferenceStore: HierarchicalReferenceStore<R>?,
    override val identity: R
) : HierarchicalReferenceStore<R> {

    init {
        parentReferenceStore?.registerChild(this)
    }

    override val rootReferenceStore: HierarchicalReferenceStore<R>
        get() = when {
            null == parentReferenceStore -> this
            else -> parentReferenceStore.rootReferenceStore
        }
    private val _children = LinkedHashMap<R, HierarchicalReferenceStore<R>>()
    private val _map = LinkedHashMap<KClass<*>, LinkedHashMap<R, Any>>()
    private val _ownerForReferenceType = LinkedHashMap<KClass<*>, ReferenceStore<R>>()

    // the values stored under clazz are all instances of clazz (see set), so the cast is safe
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> get(clazz: KClass<T>, reference: R): T? =
        _map[clazz]?.get(reference) as? T

    /**
     * Setting `null` removes the entry. The store stays the owner of the type even when it holds no objects of it.
     */
    override fun <T : Any> set(clazz: KClass<T>, reference: R, value: T?) {
        when (value) {
            null -> _map[clazz]?.remove(reference)
            else -> {
                rootReferenceStore.setOwnerForReferenceType(clazz, this) // throws if another store holds this type
                val clsMap = _map[clazz] ?: let { LinkedHashMap<R, Any>().also { _map[clazz] = it } }
                clsMap[reference] = value
            }
        }
    }

    override fun registerChild(child: HierarchicalReferenceStore<R>) {
        _children[child.identity] = child
    }

    override fun <T : Any> getOwnerForReferenceType(clazz: KClass<T>): ReferenceStore<R>? =
        _ownerForReferenceType[clazz]

    override fun <T : Any> setOwnerForReferenceType(clazz: KClass<T>, store: ReferenceStore<R>) {
        val existing = _ownerForReferenceType[clazz]
        when {
            null == existing -> _ownerForReferenceType[clazz] = store
            existing === store -> Unit
            else -> error("Objects of type '${clazz.simpleName}' are already held by store '$existing', so store '$store' can't also hold them")
        }
    }

    override fun <T : Any> findInTree(clazz: KClass<T>, reference: R): T? {
        val root = rootReferenceStore
        if (root !== this) return root.findInTree(clazz, reference)

        _ownerForReferenceType[clazz]?.get(clazz, reference)?.let { return it }

        // Not found under its own type: look for an object of a subtype stored under another type.
        val matches = mutableListOf<Any>()
        for ((type, store) in _ownerForReferenceType) {
            if (type == clazz) continue
            @Suppress("UNCHECKED_CAST")
            val value = store.get(type as KClass<Any>, reference)
            if (null != value && clazz.isInstance(value) && matches.none { it === value }) matches.add(value)
        }
        @Suppress("UNCHECKED_CAST")
        return when (matches.size) {
            0 -> null
            1 -> matches[0] as T
            else -> error("Reference '$reference' to a '${clazz.simpleName}' matches more than one object: $matches")
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> values(clazz: KClass<T>): List<T> = _map[clazz]?.values?.toList() as List<T>? ?: emptyList()

    override fun <T : Any> findAllInTree(clazz: KClass<T>): List<T> {
        val root = rootReferenceStore
        if (root !== this) return root.findAllInTree(clazz)

        // Each type is held by exactly one store, recorded in _ownerForReferenceType, so this covers the whole tree.
        // Seen objects are bucketed by hashCode and compared by identity (no identity hash map in common code).
        val seen = HashMap<Int, MutableList<Any>>()
        val result = mutableListOf<T>()
        for ((type, store) in _ownerForReferenceType) {
            for (value in store.values(type)) {
                if (!clazz.isInstance(value)) continue
                val bucket = seen.getOrPut(value.hashCode()) { mutableListOf() }
                if (bucket.none { it === value }) {
                    bucket.add(value)
                    @Suppress("UNCHECKED_CAST")
                    result.add(value as T)
                }
            }
        }
        return result
    }

    override fun toString(): String = "HierarchicalReferenceStore '$identity'"

//    override fun <T : Any> getQualifiedReference(clazz: KClass<T>, qualifiedReference: List<R>): T? = when {
//        2 > qualifiedReference.size -> error("A Reference needs the identity of its store + its own identity, got: '$qualifiedReference'")
//        identity != qualifiedReference[0] -> error("Reference '$qualifiedReference' does not match the identity of store '$this'!")
//        2 == qualifiedReference.size -> _map[clazz]?.get(qualifiedReference[1] as R) as? T
//        else -> _children[qualifiedReference[1]]?.getQualifiedReference(clazz, qualifiedReference.drop(1))
//    }
}

object HierarchicalReferenceStoreExt {
    /**
     * returns the object fo the given reference if found.
     * Also, if the reference is mutable, will resolve the reference
     */
//    inline fun <R : Any, reified T : Any> HierarchicalReferenceStore<R>.resolveHierarchialy(reference: Reference<R, T>): T? {
//        return reference.reference?.let { ref ->
//            val qualifiedRef = reference.storeIdentity + ref
//            val value = getQualifiedReference(T::class, qualifiedRef)
//            value?.let { v ->
//                if (reference is MutableReference) {
//                    reference.set(ref, v)
//                }
//            }
//            value
//        }
//    }

    /**
     * Finds the object for the given reference anywhere in the tree of stores (see [HierarchicalReferenceStore.findInTree]).
     * Also, if the reference is a [ResolvableReference] and the object is found, sets it as the resolved value.
     *
     * If nothing is found, a [ResolvableReference] is marked as failed ([ResolvableReference.resolutionFailed]),
     * unless it holds an object resolved earlier and [clearIfNotFound] is false: then it is left as it is.
     * The type looked up is the declared type [T]. If the reference does not accept the found object
     * ([ResolvableReference.accepts], e.g. a ManagedResolvableReference whose own type is narrower than the declared one),
     * it is marked as failed and null is returned.
     */
    inline fun <R : Any, reified T : Any> HierarchicalReferenceStore<R>.resolve(reference: Reference<R, T>, clearIfNotFound: Boolean = false): T? {
        val value = rootReferenceStore.findInTree(T::class, reference.reference)
        @Suppress("UNCHECKED_CAST") // the reference's own T may be narrower: checked with accepts() before setting
        return if (reference is ResolvableReference<*, *>) (reference as ResolvableReference<R, T>).takeResolution(value, clearIfNotFound) else value
    }

    /**
     * The same as resolve for a [Reference], for the reference a [ReferenceHolder] holds. The type looked up is
     * the holder's declared type [T], so a holder seen through a covariant `ReferenceHolder<R, Super>` is resolved
     * as a `Super`. If the holder is a [MutableReference], the found object is set as its resolved value, or it is
     * marked as failed as described there. If the holder does not accept the found object ([MutableReference.accepts],
     * e.g. a ManagedReference whose own type is narrower than the declared one), it is marked as failed and null is returned.
     * A MutableReferenceDefault does no type check, so seen through a wider type it can be given an object of that wider type.
     * Any other holder (e.g. a [ReferenceHolderImmutable]) is not changed. An unset holder is never changed, and gives null.
     */
    inline fun <R : Any, reified T : Any> HierarchicalReferenceStore<R>.resolve(holder: ReferenceHolder<R, T>, clearIfNotFound: Boolean = false): T? {
        val ref = holder.referenceOrNull ?: return null
        val value = rootReferenceStore.findInTree(T::class, ref)
        @Suppress("UNCHECKED_CAST") // the holder's own T may be narrower: checked with accepts() before setting
        return if (holder is MutableReference<*, *>) (holder as MutableReference<R, T>).takeResolution(value, clearIfNotFound) else value
    }
}
