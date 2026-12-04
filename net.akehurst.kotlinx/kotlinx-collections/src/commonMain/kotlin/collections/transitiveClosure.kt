/*
 * Copyright (C) 2019 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.akehurst.kotlinx.collections

/**
 * inline so it can be used with a suspend function as argument
 * accumulate = true: all elements reached (including the start elements),
 * accumulate = false: only the new elements found in the last step that found any (the start elements if nothing new is reached)
 */
inline fun <T> Set<T>.transitiveClosure(accumulate: Boolean = true, function: (T) -> Set<T>): Set<T> {
    val visited: MutableSet<T> = this.toMutableSet()
    var lastStep: Set<T> = this.toSet()
    var frontier: Set<T> = lastStep
    while (frontier.isNotEmpty()) {
        val next = mutableSetOf<T>()
        for (nt: T in frontier) {
            for (r in function.invoke(nt)) {
                if (visited.add(r)) next.add(r) // only elements not reached before, so a cycle ends
            }
        }
        if (next.isNotEmpty()) lastStep = next
        frontier = next
    }
    return if (accumulate) visited else lastStep
}

/**
 * inline so it can be used with a suspend function as argument
 * each element appears once, in the order it is first found
 */
inline fun <T> List<T>.transitiveClosure(function: (T) -> List<T>): List<T> {
    val result: MutableList<T> = this.toMutableList()
    val newThings: MutableList<T> = this.toMutableList()
    var newStuff = true
    while (newStuff) {
        val temp = newThings.toSet()
        newThings.clear()
        for (nt: T in temp) {
            val s: List<T> = function.invoke(nt)
            newThings.addAll(s)
        }
        newThings.removeAll(result)
        val distinctNew = newThings.distinct() // an element may be reached from more than one element in the same step
        newThings.clear()
        newThings.addAll(distinctNew)
        newStuff = result.addAll(newThings)
    }
    return result
}
