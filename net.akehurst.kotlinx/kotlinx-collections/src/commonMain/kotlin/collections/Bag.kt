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

import kotlin.js.JsName

/**
 * A Bag (multiset): an unordered collection that may contain the same element more than once.
 *
 * Iteration order is the order in which elements were added, but that order has no meaning:
 * it is ignored by equals and hashCode.
 *
 * Equality:
 *  - with another Bag: the same elements, each the same number of times, order ignored.
 *  - a Bag is never equal to a List or a Set (or any other Collection that is not a Bag),
 *    even with the same elements. List and Set equals give false for a Bag too, so equals stays symmetric.
 *
 * hashCode is the sum of the elements' hashCodes (0 for null), so equal bags always have equal hashCodes.
 */
interface Bag<out E> : Collection<E> {
    /** number of occurrences of element in this Bag (0 if absent) */
    fun count(element: @UnsafeVariance E): Int
}

/** The equality rules described on [Bag], shared by all implementations. */
internal fun Bag<*>.bagEquals(other: Any?): Boolean = when {
    this === other -> true
    other !is Bag<*> -> false
    this.size != other.size -> false
    else -> {
        val counts = HashMap<Any?, Int>()
        for (e in this) {
            counts[e] = (counts[e] ?: 0) + 1
        }
        var result = true
        for (e in other) {
            val c = counts[e]
            if (null == c || 0 == c) {
                result = false
                break
            }
            counts[e] = c - 1
        }
        result // sizes are equal, so nothing is left over in counts
    }
}

/** The hashCode described on [Bag], shared by all implementations. */
internal fun Bag<*>.bagHashCode(): Int {
    var result = 0
    for (e in this) {
        result += e?.hashCode() ?: 0
    }
    return result
}

interface MutableBag<E> :
    Bag<E>,
    MutableCollection<E>

// EmptyBag has no elements, so it is a Bag of any element type
@Suppress("UNCHECKED_CAST")
fun <T> emptyBag(): Bag<T> = EmptyBag as Bag<T>
fun <E> bagOf(vararg elements: E): Bag<E> = BagImpl<E>(elements.toList())
fun <E> mutableBagOf(vararg elements: E): MutableBag<E> = MutableBagImpl<E>(elements.toList())

fun <T> Iterable<T>.toBag(): Bag<T> = when (this) {
    is Collection<T> -> BagImpl(this)
    else -> BagImpl(this.toList())
}

fun <T> Iterable<T>.toMutableBag(): MutableBag<T> = when (this) {
    is Collection<T> -> MutableBagImpl(this)
    else -> MutableBagImpl(this.toList())
}

// Kept in an object, not top-level, so that the JS export names do not clash with top-level
// functions of the same name elsewhere in the module (as for OrderedSetExt).
object BagExt {
    inline val <E> Bag<E>.mutable get() = this as MutableBag

    /** a new Bag with the elements of this Bag and [element] (one more occurrence if already present) */
    operator fun <T> Bag<T>.plus(element: T): Bag<T> {
        val result = ArrayList<T>(this.size + 1)
        result.addAll(this)
        result.add(element)
        return BagImpl(result)
    }

    /** a new Bag with the elements of this Bag and all of [elements], duplicates kept */
    @JsName("plusAll") // JS export: name must differ from plus(element)
    operator fun <T> Bag<T>.plus(elements: Iterable<T>): Bag<T> {
        val result = this.toMutableList()
        result.addAll(elements)
        return BagImpl(result)
    }
}

/** A [Bag] backed by a list (a copy of the given collection). */
class BagImpl<E> : Bag<E> {

    constructor(collection: Collection<E>) {
        this.impl = ArrayList(collection)
    }

    private val impl: List<E>

    override fun count(element: E): Int = impl.count { it == element }

    override val size: Int get() = impl.size
    override fun iterator(): Iterator<E> = impl.iterator()
    override fun isEmpty(): Boolean = impl.isEmpty()
    override fun contains(element: E): Boolean = impl.contains(element)
    override fun containsAll(elements: Collection<E>): Boolean = impl.containsAll(elements)

    override fun equals(other: Any?): Boolean = bagEquals(other)

    override fun hashCode() = bagHashCode()
    override fun toString() = impl.toString()
}

/**
 * A [MutableBag] backed by an [ArrayList].
 *
 * remove(element) removes one occurrence; removeAll(elements) and retainAll(elements) work on all occurrences,
 * as for any MutableCollection.
 *
 * Not thread-safe, like [ArrayList]: code that shares a bag between threads and changes it must
 * synchronise the access itself.
 */
@Suppress("TooManyFunctions") // the functions MutableCollection requires, plus count, equals, hashCode and toString
class MutableBagImpl<E> : MutableBag<E> {

    constructor(collection: Collection<E>) {
        this.impl = ArrayList(collection)
    }

    private val impl: ArrayList<E>

    override fun count(element: E): Int = impl.count { it == element }

    override val size: Int get() = impl.size
    override fun iterator(): MutableIterator<E> = impl.iterator()
    override fun isEmpty(): Boolean = impl.isEmpty()
    override fun contains(element: E): Boolean = impl.contains(element)
    override fun containsAll(elements: Collection<E>): Boolean = impl.containsAll(elements)

    override fun add(element: E): Boolean = impl.add(element)
    override fun addAll(elements: Collection<E>): Boolean = impl.addAll(elements)
    override fun remove(element: E): Boolean = impl.remove(element)
    override fun removeAll(elements: Collection<E>): Boolean = impl.removeAll(elements)
    override fun retainAll(elements: Collection<E>): Boolean = impl.retainAll(elements)
    override fun clear() = impl.clear()

    override fun equals(other: Any?): Boolean = bagEquals(other)

    override fun hashCode() = bagHashCode()
    override fun toString() = impl.toString()
}

// A Bag<Any?>, not a Bag<Nothing>: on the JVM, count(element: Nothing) would fail with a
// ClassCastException for any argument, as the element is cast to Void.
internal object EmptyBag : Bag<Any?> {

    override fun count(element: Any?): Int = 0

    override val size: Int get() = 0
    override fun isEmpty(): Boolean = true
    override fun contains(element: Any?): Boolean = false
    override fun containsAll(elements: Collection<Any?>): Boolean = elements.isEmpty()

    override fun iterator(): Iterator<Any?> = EmptyIterator

    override fun equals(other: Any?): Boolean = other is Bag<*> && other.isEmpty()
    override fun hashCode(): Int = 0
    override fun toString(): String = "[]"
}
