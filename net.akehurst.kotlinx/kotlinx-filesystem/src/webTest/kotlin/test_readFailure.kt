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
import net.akehurst.kotlinx.filesystem.api.FileReadException
import web.fs.FileSystemFileHandle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** a file handle whose getFile() rejects its Promise with a DOMException named [errorName] */
internal expect fun rejectingFileHandle(errorName: String): FileSystemFileHandle

/**
 * A file that the browser refuses to read must be reported with the browser's reason, not read as null.
 * The fake handle rejects as the browser does, for example when the user has withdrawn the permission.
 */
class test_readFailure {

    private fun file(errorName: String) = FileHandleWeb(UserFileSystemDefault, null, rejectingFileHandle(errorName))

    @Test
    fun read_refused_throwsTheReason() = runTest {
        val f = file("NotAllowedError")
        for (read in listOf<suspend () -> Any?>({ f.readContent() }, { f.readBytes() })) {
            val e = assertFailsWith<FileReadException> { read() }
            assertEquals(f.absolutePath, e.path)
            assertEquals("cannot read '${f.absolutePath}': not allowed", e.message)
            assertEquals("NotAllowedError", e.cause?.jsErrorName())
        }
    }

    @Test
    fun read_notFound_isNull() = runTest {
        assertNull(file("NotFoundError").readContent())
        assertNull(file("NotFoundError").readBytes())
    }
}
