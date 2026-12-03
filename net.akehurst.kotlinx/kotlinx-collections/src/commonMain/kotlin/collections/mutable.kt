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

package net.akehurst.kotlinx.collections

import net.akehurst.kotlinx.collections.CollectionExt.deepClone
import net.akehurst.kotlinx.collections.MapExt.deepClone
import kotlin.js.JsName

object ListExt {
    inline val <E> List<E>.mutable get() = this as MutableList
}

object CollectionExt {
    fun <E> Collection<E>.toCollection(): Collection<E> = this // not inline, so CollectionExt can be exported to JS
    inline val <E> Collection<E>.mutable get() = this as MutableCollection

    /**
     * A copy of this collection; nested collections and maps are copied too, so changing them in the
     * original does not change the copy. The copy keeps the iteration order: an [OrderedSet] is copied as a
     * [MutableOrderedSet], another Set as a LinkedHashSet, a List as an ArrayList, a Map as a LinkedHashMap.
     * Other classes are not kept: a nested custom Set, List or Map comes back as one of those.
     */
    // Not checked: a nested copy is one of the classes above, which is an E when E is a Set, MutableSet,
    // OrderedSet, MutableOrderedSet, List, MutableList, Map or MutableMap, but not when E is a more specific class.
    @Suppress("UNCHECKED_CAST")
    fun <E> Collection<E>.deepClone(): Collection<E> {
        val result: MutableCollection<E> = when (this) {
            is OrderedSet<E> -> mutableOrderedSetOf()
            is Set<E> -> LinkedHashSet()
            is List<E> -> ArrayList(this.size)
            else -> error("Cannot clone unknown type in deepClone")
        }
        for (oe in this) {
            val e = when (oe) {
                is Collection<*> -> oe.deepClone() as E
                is Map<*, *> -> oe.deepClone() as E
                else -> oe
            }
            result.add(e)
        }
        return result
    }
}

// Extension functions are kept in objects like these, not top-level, so that their JS export names
// do not clash with top-level functions of the same name elsewhere in the module.
object MapExt {
    /**
     * A copy of this map, as a LinkedHashMap with the same iteration order. Collections and maps used as keys
     * or values are copied too (see [CollectionExt.deepClone]), so changing them in the original does not
     * change the copy.
     */
    // Not checked: a nested copy is a MutableOrderedSet, LinkedHashSet, ArrayList or LinkedHashMap, which is a
    // K or V when that is a Set, OrderedSet, List or Map type (or their Mutable forms), but not a more specific class.
    @Suppress("UNCHECKED_CAST")
    fun <K, V> Map<K, V>.deepClone(): Map<K, V> {
        val result = LinkedHashMap<K, V>()
        for (me in this.entries) {
            val ok = me.key
            val ov = me.value
            val k = when (ok) {
                is Map<*, *> -> ok.deepClone() as K
                is Collection<*> -> ok.deepClone() as K
                else -> ok
            }
            val v = when (ov) {
                is Map<*, *> -> ov.deepClone() as V
                is Collection<*> -> ov.deepClone() as V
                else -> ov
            }
            result[k] = v
        }
        return result
    }
}

object SetExt {
    inline val <E> Set<E>.mutable get() = this as MutableSet
}

object OrderedSetExt {
    inline val <E> OrderedSet<E>.mutable get() = this as MutableOrderedSet

    operator fun <T> OrderedSet<T>.plus(element: T): OrderedSet<T> {
        val result = this.toMutableOrderedSet()
        result.add(element)
        return result
    }

    @JsName("plusAll") // JS export: name must differ from plus(element)
    operator fun <T> OrderedSet<T>.plus(elements: Iterable<T>): OrderedSet<T> {
        val result = this.toMutableList()
        result.addAll(elements)
        return OrderedSetImpl<T>(result)
    }
}