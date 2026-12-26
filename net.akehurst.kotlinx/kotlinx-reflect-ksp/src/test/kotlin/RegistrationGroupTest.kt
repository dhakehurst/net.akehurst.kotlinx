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

package net.akehurst.kotlinx.reflect.ksp

import kotlin.test.Test
import kotlin.test.assertEquals

class RegistrationGroupTest {

    private val int = ParameterCode("ParameterType(kotlin.Int::class, false)", "kotlin.Int")
    private val string = ParameterCode("ParameterType(kotlin.String::class, true)", "kotlin.String?")

    private fun generate(shared: SharedCode, vararg members: MemberCode): String {
        val cls = ClassRegistrations("C", "C::class", "C", listOf("registerClass()"), members.toList(), emptySet())
        return RegistrationGroup(cls, "1", cls.classLines, cls.members).generate(shared)
    }

    @Test
    fun indexes_of_registrations_and_calls_agree() {
        val shared = SharedCode()
        val actual = generate(
            shared,
            PropertyCode("p", "kotlin.Int"),
            PropertyCode("q", null),
            CallableCode(CallableKind.FUNCTION, "f", "self.`f`", listOf(int, string), 1..2),
            CallableCode(CallableKind.SUSPEND_FUNCTION, "s", "self.`s`", listOf(string), 1..1),
            CallableCode(CallableKind.FUNCTION, "g", "self.`g`", emptyList(), 0..0),
            CallableCode(CallableKind.CONSTRUCTOR, "", "C", listOf(int), 1..1)
        )
        val expected = """
            private fun register_1_C() {
                registerClass()
                val members = KotlinxReflect.registerMembers(C::class, { index, self, args -> call_1(index, self, args) }, { index, self, args -> callSuspend_1(index, self, args) })
                members.addConstructor(1, types[0])
                members.addProperty("p", true)
                members.addProperty("q", false)
                members.addFunction("f", 1, types[0], types[1])
                members.addSuspendFunction("s", 1, types[1])
                members.addFunction("g", 0)
            }

            private fun call_1(index: Int, self: Any?, args: List<Any?>): Any? {
                if (0 == index) return C(cast_0(args, 0))
                self as C
                return when (index) {
                    1 -> self.`p`
                    2 -> { self.`p` = cast_0(args, 0) }
                    3 -> self.`q`
                    4 -> when (args.size) {
                        1 -> self.`f`(cast_0(args, 0))
                        else -> self.`f`(cast_0(args, 0), cast_1(args, 1))
                    }
                    6 -> self.`g`()
                    else -> noMember(index)
                }
            }

            private suspend fun callSuspend_1(index: Int, self: Any?, args: List<Any?>): Any? {
                self as C
                return when (index) {
                    5 -> self.`s`(cast_1(args, 0))
                    else -> noMember(index)
                }
            }
        """.trimIndent()
        assertEquals(expected, actual)
        assertEquals(
            listOf(
                "private val types: Array<ParameterType> = arrayOf(\n    ${int.parameterType},\n    ${string.parameterType},\n)",
                "private fun cast_0(args: List<Any?>, index: Int) = args[index] as kotlin.Int",
                "private fun cast_1(args: List<Any?>, index: Int) = args[index] as kotlin.String?"
            ),
            shared.declarations()
        )
    }

    @Test
    fun several_constructors() {
        val actual = generate(
            SharedCode(),
            CallableCode(CallableKind.CONSTRUCTOR, "", "C", listOf(int), 1..1),
            CallableCode(CallableKind.CONSTRUCTOR, "", "C", listOf(string), 1..1)
        ).substringAfter("\n\n")
        val expected = """
            private fun call_1(index: Int, self: Any?, args: List<Any?>): Any? {
                if (index < 2) return when (index) {
                    0 -> C(cast_0(args, 0))
                    1 -> C(cast_1(args, 0))
                    else -> noMember(index)
                }
                noMember(index)
            }
        """.trimIndent()
        assertEquals(expected, actual)
    }
}
