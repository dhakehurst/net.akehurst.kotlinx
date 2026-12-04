/*
 * Copyright (C) 2026 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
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
package net.akehurst.kotlinx.reflect

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@JvmInline
value class GpName(val value: String)

class GpCounting {
    var calls = 0
    val counted: String get() { calls++; return "v$calls" }
    val name: GpName = GpName("n")
    val nullableName: GpName? = null
    val nullableSet: GpName? = GpName("s")
    val nothing: String? = null
}

class test_getPropertyJvm {

    @Test
    fun getter_is_called_once() {
        val o = GpCounting()
        assertEquals("v1", KotlinReflectBackend.getProperty(GpCounting::class, o, "counted"))
        assertEquals(1, o.calls)
    }

    @Test
    fun null_property() {
        assertNull(KotlinReflectBackend.getProperty(GpCounting::class, GpCounting(), "nothing"))
    }

    @Test
    fun value_class_property() {
        val o = GpCounting()
        assertEquals(GpName("n"), KotlinReflectBackend.getProperty(GpCounting::class, o, "name"))
        assertNull(KotlinReflectBackend.getProperty(GpCounting::class, o, "nullableName"))
        assertEquals(GpName("s"), KotlinReflectBackend.getProperty(GpCounting::class, o, "nullableSet"))
    }
}
