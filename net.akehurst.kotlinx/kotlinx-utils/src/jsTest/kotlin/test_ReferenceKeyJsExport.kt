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

import kotlin.test.Test
import kotlin.test.assertEquals

/** The names that JavaScript uses exist only because the exportPublic plug-in exports the class. */
class test_ReferenceKeyJsExport {

    @Test
    fun members_have_their_own_names_in_JavaScript() {
        val boxed: Any = ReferenceKey(listOf("a", "b"))
        val key = boxed.asDynamic()

        assertEquals(listOf("a", "b"), key.part.unsafeCast<List<String>>())
        assertEquals(listOf("a", "b"), key.value.unsafeCast<List<String>>())
        assertEquals("a::b", key.asString("::").unsafeCast<String>())
        assertEquals("a.b", key.toString().unsafeCast<String>())
    }

    @Test
    fun JavaScript_can_create_a_key() {
        val cls = ReferenceKey::class.js.asDynamic()
        val part = listOf("a.b", "c")

        val key = js("new cls(part)").unsafeCast<Any>()

        assertEquals<Any>(ReferenceKey(listOf("a.b", "c")), key)
    }
}
