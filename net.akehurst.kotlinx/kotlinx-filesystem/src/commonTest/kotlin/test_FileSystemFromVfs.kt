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

package net.akehurst.kotlinx.filesystem

import korlibs.io.file.Vfs
import korlibs.io.file.VfsOpenMode
import korlibs.io.file.VfsStat
import korlibs.io.file.std.MemoryVfsMix
import korlibs.io.file.std.createZipFromTree
import korlibs.io.stream.AsyncStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileHandle
import net.akehurst.kotlinx.filesystem.api.FileReadException
import kotlin.test.*

class test_FileSystemFromVfs {

    private fun fileSystem() = FileSystemFromVfs(
        MemoryVfsMix(
            "a.txt" to "hello",
            "sub/b.txt" to "world"
        )
    )

    // --- root ---

    @Test
    fun root_listContent() = runTest {
        val names = fileSystem().root.listContent().map { it.name }.toSet()
        assertEquals(setOf("a.txt", "sub"), names)
    }

    @Test
    fun root_entry() = runTest {
        val root = fileSystem().root
        assertIs<FileHandle>(root.entry("a.txt"))
        assertIs<DirectoryHandle>(root.entry("sub"))
        assertNull(root.entry("missing"))
    }

    // --- getFile / getDirectory / read ---

    @Test
    fun getFile_existing() = runTest {
        assertEquals("hello", fileSystem().getFile("a.txt")!!.readContent())
    }

    @Test
    fun getFile_nested() = runTest {
        assertEquals("world", fileSystem().getFile("sub/b.txt")!!.readContent())
    }

    @Test
    fun getFile_missing_isNull() = runTest {
        assertNull(fileSystem().getFile("missing.txt"))
    }

    @Test
    fun getFile_onDirectory_isNull() = runTest {
        assertNull(fileSystem().getFile("sub"))
    }

    @Test
    fun getDirectory_existing() = runTest {
        val sub = fileSystem().getDirectory("sub")
        assertNotNull(sub)
        assertEquals("world", sub.file("b.txt")!!.readContent())
    }

    @Test
    fun getDirectory_missing_isNull() = runTest {
        assertNull(fileSystem().getDirectory("missing"))
    }

    @Test
    fun getDirectory_onFile_isNull() = runTest {
        assertNull(fileSystem().getDirectory("a.txt"))
    }

    @Test
    fun read() = runTest {
        assertEquals("hello", fileSystem().read("a.txt"))
    }

    // --- write ---

    @Test
    fun writeContent_thenRead() = runTest {
        val fs = fileSystem()
        fs.getFile("a.txt")!!.writeContent("changed")
        assertEquals("changed", fs.read("a.txt"))
    }

    // --- create ---

    @Test
    fun createFile() = runTest {
        val fs = fileSystem()
        val f = fs.root.createFile("new.txt")
        assertNotNull(f)
        assertTrue(f.exists())
        assertEquals("", f.readContent())
    }

    @Test
    fun createDirectory() = runTest {
        val fs = fileSystem()
        val d = fs.root.createDirectory("newDir")
        assertNotNull(d)
        assertIs<DirectoryHandle>(fs.root.entry("newDir"))
    }

    // --- zip ---

    @Test
    fun openAsZipDirectory() = runTest {
        val zipBytes = MemoryVfsMix("a.txt" to "hello", "sub/b.txt" to "world").createZipFromTree()
        val fs = FileSystemFromVfs(MemoryVfsMix("test.zip" to zipBytes))
        val zipRoot = fs.getFile("test.zip")!!.openAsZipDirectory()
        assertNotNull(zipRoot)
        assertEquals("hello", zipRoot.file("a.txt")!!.readContent())
        assertEquals("world", zipRoot.directory("sub")!!.file("b.txt")!!.readContent())
    }

    @Test
    fun openAsZipDirectory_readBytes_notUtf8() = runTest {
        val notUtf8 = byteArrayOf(0x00, 0xFF.toByte(), 0xFE.toByte(), 0x80.toByte())
        val zipBytes = MemoryVfsMix("binary.bin" to notUtf8).createZipFromTree()
        val fs = FileSystemFromVfs(MemoryVfsMix("test.zip" to zipBytes))
        val zipRoot = fs.getFile("test.zip")!!.openAsZipDirectory()
        assertContentEquals(notUtf8, zipRoot.file("binary.bin")!!.readBytes())
    }

    // --- bytes ---

    @Test
    fun readBytes() = runTest {
        assertContentEquals("hello".encodeToByteArray(), fileSystem().getFile("a.txt")!!.readBytes())
    }

    @Test
    fun writeBytes_thenReadBytes() = runTest {
        val bytes = byteArrayOf(0x00, 0xFF.toByte(), 0x80.toByte())
        val fs = fileSystem()
        fs.getFile("a.txt")!!.writeBytes(bytes)
        assertContentEquals(bytes, fs.getFile("a.txt")!!.readBytes())
    }

    // --- read failures are reported with their reason ---

    /** has one file, a.txt, and fails to read it with [error] */
    private class UnreadableVfs(private val error: Throwable) : Vfs() {
        override suspend fun stat(path: String): VfsStat =
            if (path.endsWith("a.txt")) createExistsStat(path, isDirectory = false, size = 5) else createNonExistsStat(path)
        override suspend fun open(path: String, mode: VfsOpenMode): AsyncStream = throw error
    }

    private suspend fun assertBothReadsThrow(error: Throwable, check: (Throwable) -> Unit) {
        val f = FileSystemFromVfs(UnreadableVfs(error).root).getFile("a.txt")!!
        check(assertFails { f.readContent() })
        check(assertFails { f.readBytes() })
    }

    @Test
    fun read_failure_throwsTheReason() = runTest {
        val error = IllegalStateException("the disk is broken")
        assertBothReadsThrow(error) {
            assertIs<FileReadException>(it)
            assertTrue(it.path.endsWith("a.txt"), it.path)
            assertEquals("cannot read '${it.path}': the disk is broken", it.message)
            assertSame(error, it.cause)
        }
    }

    @Test
    fun read_cancelled_throwsCancellationException() = runTest {
        assertBothReadsThrow(CancellationException("cancelled")) { assertIs<CancellationException>(it) }
    }

    @Test
    fun read_error_isNotWrapped() = runTest {
        assertBothReadsThrow(NotImplementedError("x")) { assertIs<NotImplementedError>(it) }
    }

    @Test
    fun read_missingFile_isNull() = runTest {
        val missing = FileHandleVfs(fileSystem(), null, MemoryVfsMix()["missing.txt"])
        assertNull(missing.readContent())
        assertNull(missing.readBytes())
    }

    // --- create when the name already exists ---

    @Test
    fun createFile_existingFile_keepsContent() = runTest {
        val r = fileSystem().root
        val f = r.createFile("a.txt")
        assertNotNull(f)
        assertEquals("hello", f.readContent())
    }

    @Test
    fun createFile_whereDirectoryExists_isNull() = runTest {
        val r = fileSystem().root
        assertNull(r.createFile("sub"))
        assertIs<DirectoryHandle>(r.entry("sub"))
    }

    @Test
    fun createDirectory_existingDirectory_returnsIt() = runTest {
        val r = fileSystem().root
        val d = r.createDirectory("sub")
        assertNotNull(d)
        assertNotNull(d.file("b.txt"))
    }

    @Test
    fun createDirectory_whereFileExists_isNull() = runTest {
        val r = fileSystem().root
        assertNull(r.createDirectory("a.txt"))
        assertEquals("hello", r.file("a.txt")!!.readContent())
    }

    // --- rename ---

    @Test
    fun rename_file() = runTest {
        val r = fileSystem().root
        val renamed = r.rename(r.file("a.txt")!!, "c.txt")
        assertIs<FileHandle>(renamed)
        assertEquals("c.txt", renamed.name)
        assertEquals("hello", renamed.readContent())
        assertNull(r.entry("a.txt"))
    }

    @Test
    fun rename_missingEntry_isNull() = runTest {
        val fs = fileSystem()
        val r = fs.root
        val a = r.file("a.txt")!!
        r.delete(a)
        assertNull(r.rename(a, "c.txt"))
        assertNull(r.entry("c.txt"))
    }

    @Test
    fun rename_existingTarget_withoutReplace_fails() = runTest {
        val r = fileSystem().root
        r.createFile("c.txt")!!.writeContent("other")
        assertFailsWith<IllegalStateException> { r.rename(r.file("a.txt")!!, "c.txt") }
        assertEquals("hello", r.file("a.txt")!!.readContent())
        assertEquals("other", r.file("c.txt")!!.readContent())
    }

    @Test
    fun rename_existingTarget_withReplace_replacesFile() = runTest {
        val r = fileSystem().root
        r.createFile("c.txt")!!.writeContent("other")
        val renamed = r.rename(r.file("a.txt")!!, "c.txt", replace = true)
        assertNotNull(renamed)
        assertEquals("hello", r.file("c.txt")!!.readContent())
        assertNull(r.entry("a.txt"))
    }

    @Test
    fun rename_existingDirectory_withReplace_fails() = runTest {
        val r = fileSystem().root
        assertFailsWith<IllegalStateException> { r.rename(r.file("a.txt")!!, "sub", replace = true) }
        assertNotNull(r.file("a.txt"))
        assertNotNull(r.directory("sub"))
    }

    @Test
    fun rename_invalidName_fails() = runTest {
        val r = fileSystem().root
        val a = r.file("a.txt")!!
        for (bad in listOf("", ".", "..", "x/y", "x\\y")) {
            assertFailsWith<IllegalArgumentException>(bad) { r.rename(a, bad) }
        }
        assertNotNull(r.file("a.txt"))
    }

    // --- delete ---

    @Test
    fun delete_file() = runTest {
        val r = fileSystem().root
        assertTrue(r.delete(r.file("a.txt")!!))
        assertNull(r.entry("a.txt"))
    }

    @Test
    fun delete_missing_isFalse() = runTest {
        val r = fileSystem().root
        val a = r.file("a.txt")!!
        assertTrue(r.delete(a))
        assertFalse(r.delete(a))
    }

    @Test
    fun delete_emptyDirectory() = runTest {
        val r = fileSystem().root
        val d = r.createDirectory("empty")!!
        assertTrue(r.delete(d))
        assertNull(r.entry("empty"))
    }

    @Test
    fun delete_recursive_isNotSupported() = runTest {
        val r = fileSystem().root
        assertFailsWith<UnsupportedOperationException> { r.delete(r.directory("sub")!!, recursive = true) }
        assertNotNull(r.directory("sub")!!.file("b.txt"))
    }

    // --- isSameEntry / canonicalKey ---

    @Test
    fun isSameEntry_samePath() = runTest {
        val fs = fileSystem()
        assertTrue(fs.root.file("a.txt")!!.isSameEntry(fs.getFile("a.txt")!!))
        assertTrue(fs.root.directory("sub")!!.isSameEntry(fs.getDirectory("sub")!!))
        assertFalse(fs.root.file("a.txt")!!.isSameEntry(fs.getFile("sub/b.txt")!!))
        assertFalse(fs.root.directory("sub")!!.isSameEntry(fs.root.file("a.txt")!!))
    }

    @Test
    fun isSameEntry_otherFileSystem_isFalse() = runTest {
        assertFalse(fileSystem().root.file("a.txt")!!.isSameEntry(fileSystem().root.file("a.txt")!!))
    }

    @Test
    fun canonicalKey_samePath_sameKey() = runTest {
        val fs = fileSystem()
        val k = fs.root.file("a.txt")!!.canonicalKey()
        assertNotNull(k)
        assertEquals(k, fs.getFile("a.txt")!!.canonicalKey())
        assertNotEquals(k, fs.getFile("sub/b.txt")!!.canonicalKey())
    }

    // --- entry from another directory ---

    @Test
    fun renameAndDelete_entryOfOtherDirectory_fail() = runTest {
        val r = fileSystem().root
        val b = r.directory("sub")!!.file("b.txt")!!
        r.createFile("b.txt")!!.writeContent("top b")
        assertFailsWith<IllegalArgumentException> { r.rename(b, "c.txt") }
        assertFailsWith<IllegalArgumentException> { r.delete(b) }
        assertEquals("top b", r.file("b.txt")!!.readContent())
        assertEquals("world", b.readContent())
    }
}
