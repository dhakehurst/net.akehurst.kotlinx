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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class test_FifoQueue {

    @Test
    fun removeFront_removes_from_front() {
        val q = fifoQueue("a", "b", "c") // front a, back c
        assertEquals("a", q.removeFront())
        assertEquals(2, q.size)
        assertEquals("b", q.front)
        assertEquals("c", q.back)
    }

    @Test
    fun removeBack_removes_from_back() {
        val q = fifoQueue("a", "b", "c")
        assertEquals("c", q.removeBack())
        assertEquals(2, q.size)
        assertEquals("a", q.front)
        assertEquals("b", q.back)
    }

    @Test
    fun removeBack_last_element_empties_queue() {
        val q = fifoQueue("a")
        assertEquals("a", q.removeBack())
        assertEquals(0, q.size)
        assertNull(q.front)
        assertNull(q.back)
        q.addBack("b")
        assertEquals("b", q.front)
        assertEquals("b", q.back)
    }

    @Test
    fun removeFront_last_element_empties_queue() {
        val q = fifoQueue("a")
        assertEquals("a", q.removeFront())
        assertEquals(0, q.size)
        assertNull(q.front)
        assertNull(q.back)
        q.addFront("b")
        assertEquals("b", q.front)
        assertEquals("b", q.back)
    }

    @Test
    fun equals_same_content_same_order() {
        val q1 = fifoQueue(1, 2, 3)
        val q2 = FifoQueue<Int>()
        q2.addFront(1)
        q2.addBack(2)
        q2.addBack(3)
        assertEquals(q1, q2)
        assertEquals(q1.hashCode(), q2.hashCode())
    }

    @Test
    fun equals_different_order_or_size() {
        kotlin.test.assertNotEquals(fifoQueue(1, 2, 3), fifoQueue(3, 2, 1))
        kotlin.test.assertNotEquals(fifoQueue(1, 2), fifoQueue(1, 2, 3))
        kotlin.test.assertNotEquals<Any>(fifoQueue(1, 2), listOf(1, 2))
    }

    @Test
    fun equals_empty() {
        assertEquals(FifoQueue<Int>(), FifoQueue<Int>())
        assertEquals(FifoQueue<Int>().hashCode(), FifoQueue<Int>().hashCode())
    }

    @Test
    fun iterator_next_after_the_last_element_throws_NoSuchElementException() {
        val it = fifoQueue("a").iterator()
        it.next()
        assertFailsWith<NoSuchElementException> { it.next() }
    }
}
