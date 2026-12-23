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

import kotlin.js.JsName
import kotlin.jvm.JvmInline

/**
 * The standard key type for a [Reference]: a possibly-qualified name, stored as its parts.
 *
 * Two keys are equal when their parts are equal. No separator is part of the key, so a part may contain any
 * character (e.g. a quoted name with `.` or `::` in it): `ReferenceKey("a.b")` is not equal to `ReferenceKey("a", "b")`.
 * For the same reason there is no parsing from a single string: the separator, and how to quote it, belong to the
 * language that the names come from.
 *
 * @property part the parts of the name, outermost first. The list is not copied: do not change it afterwards.
 */
@JvmInline
value class ReferenceKey(val part: List<String>) : PublicValueType {

    @JsName("of") // JS export: a secondary constructor needs a name of its own
    constructor(vararg part: String) : this(part.toList())

    override val value: Any get() = part

    /** The parts joined with [separator]. Different keys can give the same text, if a part contains the separator. */
    fun asString(separator: String): String = part.joinToString(separator)

    /** The parts joined with `.`, for debugging only: use [part] to compare keys and [asString] to show them. */
    override fun toString(): String = asString(".")
}
