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

/**
 * The type part of the key under which a [ReferenceStore] keeps an object, for objects whose type is not (only) their
 * Kotlin class, e.g. instances of types defined at run time that all share one Kotlin class [T].
 * For objects whose type is their Kotlin class, use the store functions that take a [KClass].
 *
 * Implementations must be immutable, and two ObjectTypes for the same type must be equal, with equal hash codes.
 */
interface ObjectType<T : Any> {
    /** The name of the type, for messages. */
    val name: String

    /** Whether [value] is an object of this type, or of a subtype of it. Must be true only for instances of [T]. */
    fun isInstance(value: Any): Boolean
}

/** The [ObjectType] of a Kotlin class. The store functions that take a [KClass] use it as the key. */
data class ObjectTypeKClass<T : Any>(val clazz: KClass<T>) : ObjectType<T> {
    override val name: String get() = clazz.simpleName ?: clazz.toString()
    override fun isInstance(value: Any): Boolean = clazz.isInstance(value)
}

/**
 * Keeps objects by type and key. The type is an [ObjectType]; the functions that take a [KClass] are the same as
 * the `...ByType` ones with its [ObjectTypeKClass]. Not thread safe.
 */
interface ReferenceStore<R : Any> {
    /** The object stored under exactly [type] and key [reference], or null. The object's own type is not tested. */
    fun <T : Any> getByType(type: ObjectType<T>, reference: R): T?

    /**
     * Stores [value] under [type] and key [reference], replacing an object that is already there.
     * Setting `null` removes the entry.
     */
    fun <T : Any> setByType(type: ObjectType<T>, reference: R, value: T?)

    /**
     * Stores [value] under [type] and key [reference] if nothing is stored there, and returns null.
     * Otherwise changes nothing and returns the object that is there (which may be [value] itself),
     * so that the caller can report the duplicate.
     */
    fun <T : Any> setIfAbsentByType(type: ObjectType<T>, reference: R, value: T): T? {
        val existing = getByType(type, reference)
        if (null == existing) setByType(type, reference, value)
        return existing
    }

    /**
     * Removes the object stored under [type] and key [reference], whichever object it is, if there is one.
     * The same as `setByType(type, reference, null)`.
     */
    fun <T : Any> removeByType(type: ObjectType<T>, reference: R) = setByType(type, reference, null)

    /**
     * The objects stored in this store under exactly [type] (objects of subtypes stored under other types
     * are not included), in the order their keys were first stored. Empty if there are none.
     */
    fun <T : Any> valuesByType(type: ObjectType<T>): List<T>

    /** As [getByType], for a Kotlin class. */
    operator fun <T : Any> get(clazz: KClass<T>, reference: R): T? = getByType(ObjectTypeKClass(clazz), reference)

    /**
     * Stores [value] under type [clazz] and key [reference]. Setting `null` removes the entry.
     */
    operator fun <T : Any> set(clazz: KClass<T>, reference: R, value: T?) = setByType(ObjectTypeKClass(clazz), reference, value)

    /**
     * Removes the object stored under type [clazz] and key [reference], if there is one.
     * The same as `set(clazz, reference, null)`.
     */
    fun <T : Any> remove(clazz: KClass<T>, reference: R) = set(clazz, reference, null)

    /** As [valuesByType], for a Kotlin class. */
    fun <T : Any> values(clazz: KClass<T>): List<T> = valuesByType(ObjectTypeKClass(clazz))
}

interface HierarchicalReferenceStore<R : Any> : ReferenceStore<R> {
    val identity: R
    val parentReferenceStore: HierarchicalReferenceStore<R>?
    val rootReferenceStore: HierarchicalReferenceStore<R>

    /**
     * register a child with this store so qualified lookups from the root can traverse to children
     */
    fun registerChild(child: HierarchicalReferenceStore<R>)

    /** The store recorded in this store as the one that holds objects of [type], or null. The root store records them. */
    fun <T : Any> getOwnerByType(type: ObjectType<T>): ReferenceStore<R>?

    /**
     * Records [store] as the one store that holds objects of [type].
     * Throws IllegalStateException if a different store already holds that type.
     */
    fun <T : Any> setOwnerByType(type: ObjectType<T>, store: ReferenceStore<R>)

    /**
     * Finds the object for [reference] anywhere in the tree of stores.
     * Looks first in the store that holds [type]. If it isn't there, accepts an object stored under
     * any other type, with the same key, that is an instance of [type] (i.e. an object of a subtype).
     * Throws IllegalStateException if more than one such object matches.
     */
    fun <T : Any> findInTreeByType(type: ObjectType<T>, reference: R): T?

    /**
     * Every object in the whole tree of stores (from the root, whichever store it is called on)
     * that is an instance of [type], stored under any type.
     * Each object is returned once (compared by identity, `===`), even if it is stored under more than one type or key.
     * Order: by the type the object is stored under, in the order types were first stored in the tree, then in key order.
     */
    fun <T : Any> findAllInTreeByType(type: ObjectType<T>): List<T>

    /** As [getOwnerByType], for a Kotlin class. */
    fun <T : Any> getOwnerForReferenceType(clazz: KClass<T>): ReferenceStore<R>? = getOwnerByType(ObjectTypeKClass(clazz))

    /** As [setOwnerByType], for a Kotlin class. */
    fun <T : Any> setOwnerForReferenceType(clazz: KClass<T>, store: ReferenceStore<R>) = setOwnerByType(ObjectTypeKClass(clazz), store)

    /** As [findInTreeByType], for a Kotlin class. */
    fun <T : Any> findInTree(clazz: KClass<T>, reference: R): T? = findInTreeByType(ObjectTypeKClass(clazz), reference)

    /** As [findAllInTreeByType], for a Kotlin class. */
    fun <T : Any> findAllInTree(clazz: KClass<T>): List<T> = findAllInTreeByType(ObjectTypeKClass(clazz))

    //fun <T : Any> getQualifiedReference(clazz: KClass<T>, qualifiedReference: List<R>): T?
}

class ReferenceStoreByHashMap<R : Any> : ReferenceStore<R> {
    private val objectsByType = LinkedHashMap<ObjectType<*>, LinkedHashMap<R, Any>>()

    // the values stored under type are all of its Kotlin class T (see setByType), so the cast is safe
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getByType(type: ObjectType<T>, reference: R): T? = objectsByType[type]?.get(reference) as? T

    override fun <T : Any> setByType(type: ObjectType<T>, reference: R, value: T?) {
        when (value) {
            null -> objectsByType[type]?.remove(reference)
            else -> {
                val clsMap = objectsByType[type] ?: let { LinkedHashMap<R, Any>().also { objectsByType[type] = it } }
                clsMap[reference] = value
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> valuesByType(type: ObjectType<T>): List<T> = objectsByType[type]?.values?.toList() as List<T>? ?: emptyList()
}

/**
 * Used by the stores' resolve: [ResolvableReference.resolveWith], except that with [clearIfNotFound] a reference for
 * which nothing was found is marked as failed even if it holds an object resolved earlier. Returns the object set, or null.
 */
@PublishedApi
internal fun <R : Any, T : Any> ResolvableReference<R, T>.takeResolution(value: T?, clearIfNotFound: Boolean): T? {
    if (null == value && clearIfNotFound) {
        resolutionFailed()
        return null
    }
    return value.takeIf { resolveWith(value) }
}

/** As for a [ResolvableReference], for a [MutableReference]; an unset holder is not changed. */
@PublishedApi
internal fun <R : Any, T : Any> MutableReference<R, T>.takeResolution(value: T?, clearIfNotFound: Boolean): T? {
    if (null == value && clearIfNotFound && isSet) {
        resolutionFailed()
        return null
    }
    return value.takeIf { resolveWith(value) }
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
    private val objectsByType = LinkedHashMap<ObjectType<*>, LinkedHashMap<R, Any>>()
    private val ownerByType = LinkedHashMap<ObjectType<*>, ReferenceStore<R>>()

    // the values stored under type are all of its Kotlin class T (see setByType), so the cast is safe
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getByType(type: ObjectType<T>, reference: R): T? = objectsByType[type]?.get(reference) as? T

    /**
     * Setting `null` removes the entry. The store stays the owner of the type even when it holds no objects of it.
     */
    override fun <T : Any> setByType(type: ObjectType<T>, reference: R, value: T?) {
        when (value) {
            null -> objectsByType[type]?.remove(reference)
            else -> {
                rootReferenceStore.setOwnerByType(type, this) // throws if another store holds this type
                val clsMap = objectsByType[type] ?: let { LinkedHashMap<R, Any>().also { objectsByType[type] = it } }
                clsMap[reference] = value
            }
        }
    }

    override fun registerChild(child: HierarchicalReferenceStore<R>) {
        _children[child.identity] = child
    }

    override fun <T : Any> getOwnerByType(type: ObjectType<T>): ReferenceStore<R>? = ownerByType[type]

    override fun <T : Any> setOwnerByType(type: ObjectType<T>, store: ReferenceStore<R>) {
        val existing = ownerByType[type]
        when {
            null == existing -> ownerByType[type] = store
            existing === store -> Unit
            else -> error("Objects of type '${type.name}' are already held by store '$existing', so store '$store' can't also hold them")
        }
    }

    override fun <T : Any> findInTreeByType(type: ObjectType<T>, reference: R): T? {
        val root = rootReferenceStore
        if (root !== this) return root.findInTreeByType(type, reference)

        return ownerByType[type]?.getByType(type, reference) ?: findUnderOtherType(type, reference)
    }

    /** Looks for an object of [type] (or a subtype) stored in the tree under another type. Called on the root store. */
    private fun <T : Any> findUnderOtherType(type: ObjectType<T>, reference: R): T? {
        val matches = mutableListOf<Any>()
        for ((storedType, store) in ownerByType) {
            if (storedType == type) continue
            val value = store.getByType(storedType, reference)
            if (null != value && type.isInstance(value) && matches.none { it === value }) matches.add(value)
        }
        @Suppress("UNCHECKED_CAST")
        return when (matches.size) {
            0 -> null
            1 -> matches[0] as T
            else -> error("Reference '$reference' to a '${type.name}' matches more than one object: $matches")
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> valuesByType(type: ObjectType<T>): List<T> = objectsByType[type]?.values?.toList() as List<T>? ?: emptyList()

    override fun <T : Any> findAllInTreeByType(type: ObjectType<T>): List<T> {
        val root = rootReferenceStore
        if (root !== this) return root.findAllInTreeByType(type)

        // Each type is held by exactly one store, recorded in ownerByType, so this covers the whole tree.
        // Seen objects are bucketed by hashCode and compared by identity (no identity hash map in common code).
        val seen = HashMap<Int, MutableList<Any>>()
        val result = mutableListOf<T>()
        for ((storedType, store) in ownerByType) {
            for (value in store.valuesByType(storedType)) {
                if (!type.isInstance(value)) continue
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
