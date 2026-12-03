/**
 * Copyright (C) 2026 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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

package net.akehurst.kotlinx.filesystem

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import web.fs.FileSystemDirectoryHandle
import web.fs.FileSystemFileHandle
import kotlin.test.Test
import kotlin.test.assertFailsWith

/**
 * A CancellationException inside a file system call means the caller was cancelled. It must reach the caller,
 * not be turned into a null or empty result as if the call had failed.
 * The fake handles throw it from the browser API call itself.
 */
class test_cancellation {

    private val cancelled: () -> Nothing = { throw CancellationException("cancelled") }

    private fun dir(): DirectoryHandleWeb {
        val h: dynamic = js("({ kind: 'directory', name: 'root' })")
        h.getFileHandle = cancelled
        h.getDirectoryHandle = cancelled
        h.values = cancelled
        return DirectoryHandleWeb(UserFileSystemDefault, null, h.unsafeCast<FileSystemDirectoryHandle>())
    }

    private fun file(): FileHandleWeb {
        val h: dynamic = js("({ kind: 'file', name: 'a.txt' })")
        h.getFile = cancelled
        return FileHandleWeb(UserFileSystemDefault, null, h.unsafeCast<FileSystemFileHandle>())
    }

    @Test
    fun createFile() = runTest { assertFailsWith<CancellationException> { dir().createFile("a.txt") } }

    @Test
    fun createDirectory() = runTest { assertFailsWith<CancellationException> { dir().createDirectory("d") } }

    @Test
    fun listContent() = runTest { assertFailsWith<CancellationException> { dir().listContent() } }

    @Test
    fun readContent() = runTest { assertFailsWith<CancellationException> { file().readContent() } }

    @Test
    fun readBytes() = runTest { assertFailsWith<CancellationException> { file().readBytes() } }

    @Test
    fun metadata() = runTest { assertFailsWith<CancellationException> { file().metadata() } }
}
