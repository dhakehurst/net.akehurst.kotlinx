/**
 * Copyright (C) 2026 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame

class test_clone {

    @Test
    fun clone_empty() {
        assertEquals(emptyMap(), emptyMap<String, Int>().clone())
    }

    @Test
    fun clone_linkedHashMap_keeps_order() {
        val m: Map<String, Int> = linkedMapOf("z" to 1, "a" to 2, "m" to 3) // typed as Map, else JVM picks the member HashMap.clone()
        val c = m.clone()
        assertNotSame<Map<String, Int>>(m, c)
        assertEquals(m, c)
        assertEquals(listOf("z", "a", "m"), c.keys.toList())
    }

    @Test
    fun clone_hashMap() {
        val m = hashMapOf("a" to 1, "b" to 2)
        val c = (m as Map<String, Int>).clone() // as Map, else JVM picks the member HashMap.clone()
        assertEquals(m, c)
        m["c"] = 3
        assertEquals(2, c.size)
    }

    @Test
    fun clone_mapOf() {
        val m = mapOf("a" to 1, "b" to 2)
        assertEquals(m, m.clone())
    }
}
