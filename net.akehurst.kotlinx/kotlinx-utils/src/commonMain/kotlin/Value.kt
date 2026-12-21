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

import kotlin.reflect.KClass

// --- Mutable values ---
interface Value<out T> {
    fun get(): T
}

data class ValueImmutable<out T>(
    val value: T
) : Value<T> {
    override fun get(): T = value
}

interface MutableValue<T> : Value<T> {
    fun set(value: T)

    /**
     * Whether [value] can be set without throwing. True unless the value checks its type (as [ManagedValue] does)
     * and [value] is not of that type. Use it where the type argument is not known, e.g. to leave the value as it
     * is instead of setting a value of the wrong type.
     */
    fun accepts(value: Any?): Boolean = true
}

object ValueExt {
    inline val <T> Value<T>.mutable: MutableValue<T> get() = this as MutableValue<T>
}

abstract class MutableValueAbstract<T> : MutableValue<T> {
    abstract var value: T
    override fun get(): T = value
    override fun set(value: T) {
        this.value = value
    }
}

data class MutableValueDefault<T>(
    override var value: T
) : MutableValueAbstract<T>()

/**
 * A value that checks its type and reports changes, whether changed with [set] or by assigning [value].
 * `null` is always allowed. Equality is identity: each ManagedValue is a separate slot.
 */
class ManagedValue<T>(
    value: T,
    private val name: String,
    private val expectedType: KClass<*>,
    private val onChanged: ((old:T?, new:T?) -> Unit)? = null,
) : MutableValueAbstract<T>() {

    private var _value: T = value.also { validateType(it) }

    override var value: T
        get() = _value
        set(value) {
            if (_value != value) {
                validateType(value)
                val old = _value
                _value = value
                onChanged?.invoke(old, value)
            } else {
                // already set
            }
        }

    /** False if [value] is not null and not an instance of the expected type, which [set] would throw for. */
    override fun accepts(value: Any?): Boolean = null == value || expectedType.isInstance(value)

    private fun validateType(element: T) {
        if (null != element && !expectedType.isInstance(element)) {
            throw IllegalArgumentException(
                "Managed Value violation on '$name': Expected '${expectedType.simpleName}', but got '${element::class.simpleName}'."
            )
        }
    }

    override fun toString(): String = "ManagedValue($_value)"
}

