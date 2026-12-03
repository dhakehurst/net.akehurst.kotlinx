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

    // Not checked: a nested collection or map is cloned as a HashSet, ArrayList or HashMap, which is not
    // an E when E is a more specific type (for example LinkedHashSet). Unchanged behaviour, accepted for now.
    @Suppress("UNCHECKED_CAST")
    fun <E> Collection<E>.deepClone(): Collection<E> {
        val result = when (this) {
            is Set<E> -> HashSet<E>()
            is List<E> -> ArrayList<E>()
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
     * clone of original, all key and values of original are in the clone
     * modifying the original will not modify the clone
     * Collections used as Keys or Values are cloned, modifying them in the clone will not modify the originals.
     */
    // Not checked: a nested collection or map is cloned as a HashSet, ArrayList or HashMap, which is not
    // a K or V when that is a more specific type (for example LinkedHashSet). Unchanged behaviour, accepted for now.
    @Suppress("UNCHECKED_CAST")
    fun <K, V> Map<K, V>.deepClone(): Map<K, V> {
        val result = HashMap<K, V>()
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