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

package net.akehurst.kotlinx.reflect.test

import net.akehurst.kotlinx.reflect.EnumValuesFunction
import net.akehurst.kotlinx.reflect.KotlinxReflect
import net.akehurst.kotlinx.reflect.reflect
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith


open class KR_A {
    val prop1 = "hello"
    var prop2 = "world"
    val prop3 = true
    var prop4 = 1
    var prop5 = 3.141

    override fun hashCode(): Int {
        return prop1.hashCode()
    }
    override fun equals(other: Any?): Boolean {
        return when(other) {
            is KR_A ->this.prop1 == other.prop1
            else -> false
        }
    }
}

enum class KR_Colour { RED, GREEN, BLUE }
enum class KR_Colour2 { PINK, YELLOW, CYAN }

class test_KotlinxReflect {

    @BeforeTest
    fun before() = registerTestClasses()


    @Test
    fun classForName() {
        KotlinxReflect.registerClass("net.akehurst.kotlinx.reflect.test.KR_A",KR_A::class)
        val actual = KotlinxReflect.classForName("net.akehurst.kotlinx.reflect.test.KR_A")
        assertEquals(KR_A::class, actual)
    }

    @Test
    fun isEnum() {
        KotlinxReflect.registerClass("net.akehurst.kotlinx.reflect.test.KR_A",KR_A::class)
        KotlinxReflect.registerClass("net.akehurst.kotlinx.reflect.test.KR_Colour",KR_Colour::class)
        assertEquals(false, KR_A::class.reflect().isEnum)
        assertEquals(true, KR_Colour::class.reflect().isEnum)
    }

    @Test
    fun enumValues() {
        @Suppress("UNCHECKED_CAST") // KR_Colour::values returns the enum's values, as EnumValuesFunction expects
        KotlinxReflect.registerClass("net.akehurst.kotlinx.reflect.test.KR_Colour",KR_Colour::class,KR_Colour::values as EnumValuesFunction)
        val actual = KR_Colour::class.reflect().enumValues()
        val expected = KR_Colour.entries
        assertEquals(expected, actual)
    }

    @Test
    fun enumValueOf() {
        KotlinxReflect.registerClass("net.akehurst.kotlinx.reflect.test.KR_Colour",KR_Colour::class)
        val actual = KR_Colour::class.reflect().enumValueOf("RED")
        assertEquals(KR_Colour.RED, actual)
    }

    @Test
    fun registerModule_runsOnce_andRetriesAfterFailure() {
        var runs = 0
        assertFailsWith<IllegalStateException> { KotlinxReflect.registerModule("test.failing") { runs++; error("boom") } }
        KotlinxReflect.registerModule("test.failing") { runs++ }
        KotlinxReflect.registerModule("test.failing") { runs++ }
        assertEquals(2, runs)
    }

}
