/*
 * Copyright (C) 2024 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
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

import kotlin.reflect.KCallable
import kotlin.reflect.KClass
import kotlin.reflect.KFunction

actual fun KFunction<*>.isSuspend(): Boolean =
    KotlinxReflect.isSuspend(this) ?: error("Function '${this.name}' is not registered with KotlinxReflect, cannot tell if it is a suspend function")

/** Only the name is available: JavaScript and Wasm have no more information on a `KFunction` anyway. */
private class FunctionDescription(override val name: String) : KFunction<Any?> {
    override fun toString(): String = "fun $name"
}

internal actual fun functionDescription(cls: KClass<*>, name: String, parameterTypes: List<ParameterType>): KFunction<*>? = FunctionDescription(name)

actual fun <T : Any> proxyFor(forInterface: KClass<*>, invokeMethod: (handler: Any, proxy: Any?, callable: KCallable<*>, methodName: String, args: Array<out Any>) -> Any?): T {
    TODO("wasmJs proxyFor")
}

internal actual fun defaultForceRegistry(): Boolean = false

// Wasm (JS) is single-threaded
internal actual fun withRegistryLock(block: () -> Unit) = block()

// Wasm uses the KotlinxReflect registry
internal actual val platformBackend: ReflectionBackend? = null
