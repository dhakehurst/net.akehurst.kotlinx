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

/**
 * A value class whose [value] can be read through this interface.
 *
 * It lets serialisers, and other code that walks over objects of unknown type, read the value of any value class
 * without reflection, in the same way on JVM, JS and Wasm: `if (obj is PublicValueType) write(obj.value)`.
 *
 * Seen as a [PublicValueType] (or as `Any`), an object of a value class is boxed, so the `is` check works.
 */
interface PublicValueType {
    /** The value that the value class wraps. */
    val value: Any
}
