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
package net.akehurst.kotlinx.filesystem

import kotlinx.coroutines.test.runTest
import web.fs.FileSystemDirectoryHandle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

private fun fakeDirectory(): JsAny = js("({ kind: 'directory', name: 'root', values: function () { throw new Error('getEntry must not list the directory'); }, getFileHandle: function (n) { if (n === 'a.txt') return Promise.resolve({ kind: 'file', name: n }); if (n === 'dir') return Promise.reject(new DOMException('is a directory', 'TypeMismatchError')); if (n === 'gone') return Promise.reject(new DOMException('is a directory', 'TypeMismatchError')); if (n === 'dirDenied') return Promise.reject(new DOMException('is a directory', 'TypeMismatchError')); if (n === 'a/b') return Promise.reject(new TypeError('invalid name')); if (n === 'denied') return Promise.reject(new DOMException('denied', 'NotAllowedError')); return Promise.reject(new DOMException('not found', 'NotFoundError')); }, getDirectoryHandle: function (n) { if (n === 'dir') return Promise.resolve({ kind: 'directory', name: n }); if (n === 'dirDenied') return Promise.reject(new DOMException('denied', 'NotAllowedError')); return Promise.reject(new DOMException('not found', 'NotFoundError')); } })")

/** getEntry looks the name up directly; the fake directory fails if it is listed */
class test_getEntry {

    private fun root() = DirectoryHandleWeb(UserFileSystemDefault, null, fakeDirectory().unsafeCast<FileSystemDirectoryHandle>())

    @Test
    fun file_is_found() = runTest {
        val e = root().entry("a.txt")
        assertIs<FileHandleWeb>(e)
        assertEquals("a.txt", e.name)
    }

    @Test
    fun directory_is_found() = runTest {
        val e = root().entry("dir")
        assertIs<DirectoryHandleWeb>(e)
        assertEquals("dir", e.name)
    }

    @Test
    fun missing_entry_is_null() = runTest {
        assertNull(root().entry("missing"))
    }

    @Test
    fun directory_removed_between_lookups_is_null() = runTest {
        assertNull(root().entry("gone"))
    }

    @Test
    fun invalid_name_is_null() = runTest {
        assertNull(root().entry("a/b"))
    }

    @Test
    fun empty_name_is_the_directory_itself() = runTest {
        val r = root()
        assertSame(r, r.entry(""))
    }

    @Test
    fun other_errors_are_thrown() = runTest {
        assertFails { root().entry("denied") }
    }

    @Test
    fun other_errors_from_the_directory_lookup_are_thrown() = runTest {
        assertFails { root().entry("dirDenied") }
    }
}
