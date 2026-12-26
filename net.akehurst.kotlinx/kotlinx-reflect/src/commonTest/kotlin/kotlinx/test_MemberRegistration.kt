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

package net.akehurst.kotlinx.reflect.test

import net.akehurst.kotlinx.reflect.KotlinxReflect
import net.akehurst.kotlinx.reflect.MemberInvoker
import net.akehurst.kotlinx.reflect.ParameterType
import net.akehurst.kotlinx.reflect.SuspendMemberInvoker
import net.akehurst.kotlinx.reflect.isSuspend
import net.akehurst.kotlinx.reflect.reflect
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MrThing(val name: String, var count: Int = 5) {
    fun mrGreet(greeting: String, end: String = "!") = "$greeting $name$end"
    fun mrOver(x: Int) = "Int $x"
    fun mrOver(x: String) = "String $x"
    suspend fun mrLater(x: Int) = x * 2
}

class MrOther(val result: Int = 1) {
    fun mrMixed() = result
}

class MrAnother(val result: Int = 2) {
    suspend fun mrMixed() = result
}

class MrNotRegistered(val result: Int = 3) {
    fun mrMixed() = result
    fun mrUnknown() = result
}

class test_MemberRegistration {

    private var forceRegistry = false

    @BeforeTest
    fun before() {
        forceRegistry = KotlinxReflect.forceRegistry
        KotlinxReflect.forceRegistry = true
        val string = ParameterType(String::class, false)
        val int = ParameterType(Int::class, false)
        KotlinxReflect.registerClass("$PKG.MrThing", MrThing::class)
        val invoker: MemberInvoker = { index, self, args ->
            when (index) {
                0 -> if (1 == args.size) MrThing(args[0] as String) else MrThing(args[0] as String, args[1] as Int)
                1 -> (self as MrThing).name
                2 -> (self as MrThing).count
                3 -> (self as MrThing).count = args[0] as Int
                4 -> if (1 == args.size) (self as MrThing).mrGreet(args[0] as String) else (self as MrThing).mrGreet(args[0] as String, args[1] as String)
                6 -> (self as MrThing).mrOver(args[0] as Int)
                7 -> (self as MrThing).mrOver(args[0] as String)
                else -> error("no member $index")
            }
        }
        val suspendInvoker: SuspendMemberInvoker = { index, self, args ->
            if (5 == index) (self as MrThing).mrLater(args[0] as Int) else error("no suspend member $index")
        }
        with(KotlinxReflect.registerMembers(MrThing::class, invoker, suspendInvoker)) {
            addConstructor(1, string, int)
            addProperty("name", isMutable = false)
            addProperty("count", isMutable = true)
            addFunction("mrGreet", 1, string, string)
            addSuspendFunction("mrLater", 1, int)
            addFunction("mrOver", 1, int)
            addFunction("mrOver", 1, string)
        }
        KotlinxReflect.registerClass("$PKG.MrOther", MrOther::class)
        KotlinxReflect.registerMembers(MrOther::class, { _, self, _ -> (self as MrOther).mrMixed() }).addFunction("mrMixed", 0)
        KotlinxReflect.registerClass("$PKG.MrAnother", MrAnother::class)
        KotlinxReflect.registerMembers(MrAnother::class, { _, _, _ -> null }, { _, self, _ -> (self as MrAnother).mrMixed() }).addSuspendFunction("mrMixed", 0)
    }

    @AfterTest
    fun after() {
        KotlinxReflect.forceRegistry = forceRegistry
    }

    @Test
    fun construct_with_and_without_default_value() {
        assertEquals(5, (MrThing::class.reflect().construct("a") as MrThing).count)
        assertEquals(7, (MrThing::class.reflect().construct("a", 7) as MrThing).count)
        assertFailsWith<IllegalStateException> { MrThing::class.reflect().construct() }
    }

    @Test
    fun properties() {
        val obj = MrThing("a").reflect()
        assertEquals(listOf("name", "count"), obj.allPropertyNames)
        assertEquals("a", obj.getProperty("name"))
        obj.setProperty("count", 8)
        assertEquals(8, obj.getProperty("count"))
        assertEquals(false, obj.isPropertyMutable("name"))
        assertFailsWith<IllegalStateException> { obj.setProperty("name", "b") }
    }

    @Test
    fun functions() {
        val obj = MrThing("bob").reflect()
        assertEquals("hi bob!", obj.call("mrGreet", "hi"))
        assertEquals("hi bob?", obj.call("mrGreet", "hi", "?"))
        assertEquals("Int 1", obj.call("mrOver", 1))
        assertEquals("String 1", obj.call("mrOver", "1"))
        assertEquals(6, runSuspend { obj.callSuspend("mrLater", 3) })
    }

    @Test
    fun registering_again_replaces() {
        before()
        val rc = KotlinxReflect.registeredClass(MrThing::class)!!
        assertEquals(listOf(1, 2), rc.constructors.map { it.arity })
        assertEquals(2, rc.functions["mrOver"]!!.size)
        assertEquals(4, MrThing::class.reflect().allMemberFunctions.size)
    }

    @Test
    fun allMemberFunctions_lists_each_function_once_and_tells_which_suspend() {
        val actual = MrThing::class.reflect().allMemberFunctions
        assertEquals(listOf("mrGreet", "mrLater", "mrOver", "mrOver"), actual.map { it.name })
        assertEquals(listOf(false, true, false, false), actual.map { it.isSuspend() })
        assertEquals(actual, MrThing::class.reflect().allMemberFunctions)
    }

    @Test
    fun isSuspend_of_a_reference_is_found_by_name() {
        assertEquals(true, KotlinxReflect.isSuspend(MrThing::mrLater))
        assertEquals(false, KotlinxReflect.isSuspend(MrThing::mrGreet))
        // some registered functions with this name are suspend functions, others are not
        assertEquals(null, KotlinxReflect.isSuspend(MrNotRegistered::mrMixed))
        assertEquals(null, KotlinxReflect.isSuspend(MrNotRegistered::mrUnknown))
    }

    @Test
    fun isSuspend_of_a_listed_function_is_known_even_if_the_name_is_ambiguous() {
        assertEquals(false, MrOther::class.reflect().allMemberFunctions.single().isSuspend())
        assertEquals(true, MrAnother::class.reflect().allMemberFunctions.single().isSuspend())
    }

    @Test
    fun wrong_registrations_fail() {
        val members = KotlinxReflect.registerMembers(MrOther::class, { _, _, _ -> null })
        assertFailsWith<IllegalStateException> { members.addSuspendFunction("s", 0) }
        assertFailsWith<IllegalArgumentException> { members.addFunction("f", 1) }
        assertFailsWith<IllegalArgumentException> { members.addFunction("f", -1) }
        assertFailsWith<IllegalStateException> { KotlinxReflect.registerMembers(test_MemberRegistration::class, { _, _, _ -> null }) }
    }

    private companion object {
        const val PKG = "net.akehurst.kotlinx.reflect.test"
    }
}
