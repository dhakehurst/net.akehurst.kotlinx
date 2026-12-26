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

import kotlin.reflect.KClass
import kotlin.reflect.KFunction

/**
 * Calls the member of a class that has the given index (see [MemberRegistration]).
 * `self` is the instance to call it on, null for a constructor. `args` are the arguments, or the new value for a property setter.
 */
typealias MemberInvoker = (index: Int, self: Any?, args: List<Any?>) -> Any?

/** As [MemberInvoker], for suspend functions. */
typealias SuspendMemberInvoker = suspend (index: Int, self: Any?, args: List<Any?>) -> Any?

/**
 * Registers members of one class that are all called through one [MemberInvoker] (and one [SuspendMemberInvoker] for its suspend
 * functions), instead of through a lambda for each member. This keeps the code that the kotlinx-reflect Gradle plugin generates small.
 * Get one from [KotlinxReflect.registerMembers].
 *
 * The members are numbered in the order they are registered, from 0. That number is the index the invokers get:
 *  - a constructor or function has one index, whatever the number of arguments it is called with;
 *  - a property has one index for its getter and, if it is mutable, the next one for its setter.
 *
 * A constructor or function with default values is registered once, with the number of parameters that must be given.
 * The invoker sees from the size of its `args` how many were given.
 */
class MemberRegistration internal constructor(
    private val cls: KClass<*>,
    private val invoker: MemberInvoker,
    private val suspendInvoker: SuspendMemberInvoker?
) {
    private var nextIndex = 0

    /** Registers a constructor that is called with [requiredParameters] or more arguments, up to all of [parameterTypes]. */
    fun addConstructor(requiredParameters: Int, vararg parameterTypes: ParameterType) {
        val index = nextIndex++
        val constructorInvoker: ConstructorInvoker = { args -> invoker(index, null, args)!! }
        forEachArity(requiredParameters, parameterTypes.asList()) { types ->
            KotlinxReflect.registerConstructor(cls, types, constructorInvoker)
        }
    }

    /** Registers a property declared (or overridden) in the class. */
    fun addProperty(name: String, isMutable: Boolean) {
        val getterIndex = nextIndex++
        val setter: PropertySetter? = if (isMutable) {
            val setterIndex = nextIndex++
            { self, value -> invoker(setterIndex, self, listOf(value)) }
        } else {
            null
        }
        KotlinxReflect.registerProperty(cls, name, { self -> invoker(getterIndex, self, emptyList()) }, setter)
    }

    /** Registers a member function that is called with [requiredParameters] or more arguments, up to all of [parameterTypes]. */
    fun addFunction(name: String, requiredParameters: Int, vararg parameterTypes: ParameterType) {
        val index = nextIndex++
        val functionInvoker: FunctionInvoker = { self, args -> invoker(index, self, args) }
        register(name, requiredParameters, parameterTypes.asList(), functionInvoker, null)
    }

    /** As [addFunction], for a suspend function. */
    fun addSuspendFunction(name: String, requiredParameters: Int, vararg parameterTypes: ParameterType) {
        val invoke = suspendInvoker ?: error("Suspend function '$name' of class '$cls' cannot be registered without a function to call suspend members")
        val index = nextIndex++
        val functionInvoker: SuspendFunctionInvoker = { self, args -> invoke(index, self, args) }
        register(name, requiredParameters, parameterTypes.asList(), null, functionInvoker)
    }

    private fun register(name: String, required: Int, types: List<ParameterType>, invoker: FunctionInvoker?, suspendInvoker: SuspendFunctionInvoker?) {
        // one for all numbers of arguments, so that the function is listed once
        val description = lazy { functionDescription(cls, name, types) }
        forEachArity(required, types) {
            KotlinxReflect.addFunction(cls, RegisteredFunction(name, it.size, it, null, invoker, suspendInvoker, description))
        }
    }

    private inline fun forEachArity(required: Int, types: List<ParameterType>, action: (List<ParameterType>) -> Unit) {
        require(required in 0..types.size) { "The number of required parameters, $required, must be from 0 to ${types.size}" }
        for (arity in required..types.size) {
            action(types.subList(0, arity))
        }
    }
}

/**
 * A `KFunction` for a function that is registered without a reference to it. On JVM it is the function's own `KFunction`, or null if
 * kotlin-reflect does not find it. Elsewhere it only has the function's name, and is not equal to a reference such as `Foo::bar`.
 */
internal expect fun functionDescription(cls: KClass<*>, name: String, parameterTypes: List<ParameterType>): KFunction<*>?
