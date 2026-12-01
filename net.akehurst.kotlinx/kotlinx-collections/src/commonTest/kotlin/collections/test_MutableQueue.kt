/**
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
 */

package net.akehurst.kotlinx.collections

import kotlin.test.Test
import kotlin.test.assertEquals

class test_MutableQueue {

    @Test
    fun peek_is_what_dequeue_returns() {
        val q = mutableQueueOf("a", "b", "c")
        assertEquals("a", q.peek())
        assertEquals("a", q.dequeue())
        assertEquals("b", q.peek())
    }

    @Test
    fun dequeue_in_order_and_empty_throws() {
        val q = mutableQueueOf(1, 2, 3)
        assertEquals(1, q.peek())
        assertEquals(listOf(1, 2, 3), (1..3).map { q.dequeue() })
        assertEquals(0, q.size)
        kotlin.test.assertFailsWith<IndexOutOfBoundsException> { q.dequeue() }
        q.enqueue(4)
        assertEquals(listOf(4), q.elements)
    }
}
