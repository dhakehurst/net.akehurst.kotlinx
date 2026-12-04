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

package net.akehurst.kotlinx.reflect

import kotlin.reflect.KProperty1
import kotlin.reflect.jvm.javaGetter
import kotlin.test.Test
import kotlin.test.assertEquals

class test_ReflectionBugJvm {

    @Test
    fun test() {
        val composite = Composite()

        @Suppress("UNCHECKED_CAST") // test: "prop" is a property of Composite
        val property = composite::class.members.first { it.name == "prop" } as KProperty1<Any, *>
        val actual = property.javaGetter?.invoke(composite)

        assertEquals(null, actual)
    }

}
