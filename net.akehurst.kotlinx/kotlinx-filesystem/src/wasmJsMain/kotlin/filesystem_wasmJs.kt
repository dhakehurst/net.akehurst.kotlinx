/*
 * Copyright (C) 2025 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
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
@file:OptIn(ExperimentalWasmJsInterop::class)

package net.akehurst.kotlinx.filesystem

import js.promise.Promise
import js.promise.await
import web.fs.FileSystemHandle
import web.fs.FileSystemWritableFileStream
import web.fs.write

private fun jsErrorName(value: JsAny): String? = js("(value && typeof value.name === 'string') ? value.name : null")

internal actual fun Throwable.jsErrorName(): String? = (this as? JsException)?.thrownValue?.let { jsErrorName(it) }

internal actual fun Throwable.printError() {
    try {
        printStackTrace()
    } catch (_: Throwable) {
        // printStackTrace() throws an NPE on wasm for a DOMException, which has no stack
        println(this.toString())
    }
}

internal actual suspend fun FileSystemWritableFileStream.writeText(content: String) = write(content.toJsString())

// FileSystemHandle.move() is not in the File System standard, and kotlin-wrappers has no binding for it
// the parameters are used inside the js() code
@Suppress("UnusedParameter")
private fun moveOrNull(handle: FileSystemHandle, newName: String): Promise<JsAny?>? = js("(typeof handle.move === 'function') ? handle.move(newName) : null")

internal actual suspend fun FileSystemHandle.moveIfSupported(newName: String): Boolean {
    val promise = moveOrNull(this, newName) ?: return false
    promise.await()
    return true
}
