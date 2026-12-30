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
import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileHandle
import kotlin.random.Random
import kotlin.test.*

/**
 * UserFileSystemDefault on JS and Wasm, run against the browser's origin private file system.
 * The dialogs cannot be tested this way; everything reached through the handles can.
 */
class test_BrowserFileSystem {

    /**
     * a new empty directory for one test, holding a.txt ("hello") and sub/b.txt ("world");
     * null when not running in a browser
     */
    private suspend fun testDir(): DirectoryHandle? {
        val root = browserTestRoot() ?: return null
        val dir = root.createDirectory("test-" + Random.nextLong().toULong().toString(16))!!
        dir.createFile("a.txt")!!.writeContent("hello")
        dir.createDirectory("sub")!!.createFile("b.txt")!!.writeContent("world")
        return dir
    }

    // --- entry / file / directory ---

    @Test
    fun entry_kinds() = runTest {
        val d = testDir() ?: return@runTest
        assertIs<FileHandle>(d.entry("a.txt"))
        assertIs<DirectoryHandle>(d.entry("sub"))
        assertNull(d.entry("missing"))
    }

    @Test
    fun file_and_directory_wrongKind_isNull() = runTest {
        val d = testDir() ?: return@runTest
        assertNull(d.file("sub"))
        assertNull(d.directory("a.txt"))
    }

    @Test
    fun listContent() = runTest {
        val d = testDir() ?: return@runTest
        assertEquals(setOf("a.txt", "sub"), d.listContent().map { it.name }.toSet())
    }

    @Test
    fun exists() = runTest {
        val d = testDir() ?: return@runTest
        assertTrue(d.exists())
        assertTrue(d.file("a.txt")!!.exists())
    }

    @Test
    fun path_endsWithParentAndName() = runTest {
        val d = testDir() ?: return@runTest
        val b = d.directory("sub")!!.file("b.txt")!!
        assertTrue(b.path.endsWith("/sub/b.txt"), "path was '${b.path}'")
    }

    // --- read / write ---

    @Test
    fun readContent() = runTest {
        val d = testDir() ?: return@runTest
        assertEquals("hello", d.file("a.txt")!!.readContent())
        assertEquals("world", d.directory("sub")!!.file("b.txt")!!.readContent())
    }

    @Test
    fun writeContent_replacesContent() = runTest {
        val d = testDir() ?: return@runTest
        val a = d.file("a.txt")!!
        a.writeContent("changed")
        assertEquals("changed", a.readContent())
    }

    @Test
    fun writeBytes_readBytes_notUtf8_isUnchanged() = runTest {
        val d = testDir() ?: return@runTest
        val notUtf8 = byteArrayOf(0x00, 0xFF.toByte(), 0xFE.toByte(), 0x80.toByte())
        val f = d.createFile("binary.bin")!!
        f.writeBytes(notUtf8)
        assertContentEquals(notUtf8, f.readBytes())
    }

    @Test
    fun readBytes_text() = runTest {
        val d = testDir() ?: return@runTest
        assertContentEquals("hello".encodeToByteArray(), d.file("a.txt")!!.readBytes())
    }

    @Test
    fun read_deletedFile_isNull() = runTest {
        val d = testDir() ?: return@runTest
        val a = d.file("a.txt")!!
        d.delete(a)
        assertNull(a.readContent())
        assertNull(a.readBytes())
    }

    // --- create ---

    @Test
    fun createFile_new_isEmpty() = runTest {
        val d = testDir() ?: return@runTest
        val f = d.createFile("new.txt")
        assertNotNull(f)
        assertEquals("", f.readContent())
        assertIs<FileHandle>(d.entry("new.txt"))
    }

    @Test
    fun createFile_existingFile_keepsContent() = runTest {
        val d = testDir() ?: return@runTest
        val f = d.createFile("a.txt")
        assertNotNull(f)
        assertEquals("hello", f.readContent())
    }

    @Test
    fun createFile_whereDirectoryExists_isNull() = runTest {
        val d = testDir() ?: return@runTest
        assertNull(d.createFile("sub"))
        assertIs<DirectoryHandle>(d.entry("sub"))
    }

    @Test
    fun createDirectory_new() = runTest {
        val d = testDir() ?: return@runTest
        assertNotNull(d.createDirectory("newDir"))
        assertIs<DirectoryHandle>(d.entry("newDir"))
    }

    @Test
    fun createDirectory_existingDirectory_returnsIt() = runTest {
        val d = testDir() ?: return@runTest
        val sub = d.createDirectory("sub")
        assertNotNull(sub)
        assertNotNull(sub.file("b.txt"))
    }

    @Test
    fun createDirectory_whereFileExists_isNull() = runTest {
        val d = testDir() ?: return@runTest
        assertNull(d.createDirectory("a.txt"))
        assertEquals("hello", d.file("a.txt")!!.readContent())
    }

    // --- getOrCreate ---

    @Test
    fun getOrCreateFile() = runTest {
        val d = testDir() ?: return@runTest
        assertEquals("hello", d.getOrCreateFile("a.txt")!!.readContent())
        assertNotNull(d.getOrCreateFile("new.txt"))
        assertIs<FileHandle>(d.entry("new.txt"))
        assertNull(d.getOrCreateFile("sub"))
    }

    @Test
    fun getOrCreateDirectory() = runTest {
        val d = testDir() ?: return@runTest
        assertNotNull(d.getOrCreateDirectory("sub")!!.file("b.txt"))
        assertNotNull(d.getOrCreateDirectory("newDir"))
        assertIs<DirectoryHandle>(d.entry("newDir"))
        assertNull(d.getOrCreateDirectory("a.txt"))
    }

    // --- rename ---

    @Test
    fun rename_file() = runTest {
        val d = testDir() ?: return@runTest
        val renamed = d.rename(d.file("a.txt")!!, "c.txt")
        assertIs<FileHandle>(renamed)
        assertEquals("c.txt", renamed.name)
        assertEquals("hello", d.file("c.txt")!!.readContent())
        assertNull(d.entry("a.txt"))
    }

    @Test
    fun rename_missingEntry_isNull() = runTest {
        val d = testDir() ?: return@runTest
        val a = d.file("a.txt")!!
        assertTrue(d.delete(a))
        assertNull(d.rename(a, "c.txt"))
        assertNull(d.entry("c.txt"))
    }

    @Test
    fun rename_existingFile_withoutReplace_fails() = runTest {
        val d = testDir() ?: return@runTest
        d.createFile("c.txt")!!.writeContent("other")
        assertFailsWith<IllegalStateException> { d.rename(d.file("a.txt")!!, "c.txt") }
        assertEquals("hello", d.file("a.txt")!!.readContent())
        assertEquals("other", d.file("c.txt")!!.readContent())
    }

    @Test
    fun rename_existingFile_withReplace_replacesIt() = runTest {
        val d = testDir() ?: return@runTest
        d.createFile("c.txt")!!.writeContent("other")
        assertNotNull(d.rename(d.file("a.txt")!!, "c.txt", replace = true))
        assertEquals("hello", d.file("c.txt")!!.readContent())
        assertNull(d.entry("a.txt"))
    }

    @Test
    fun rename_directory_copiesTree() = runTest {
        val d = testDir() ?: return@runTest
        d.directory("sub")!!.createDirectory("deeper")!!.createFile("c.txt")!!.writeContent("c")
        val renamed = d.rename(d.directory("sub")!!, "sub2")
        assertIs<DirectoryHandle>(renamed)
        assertEquals("world", renamed.file("b.txt")!!.readContent())
        assertEquals("c", renamed.directory("deeper")!!.file("c.txt")!!.readContent())
        assertNull(d.entry("sub"))
    }

    // --- delete ---

    @Test
    fun delete_file_and_missing() = runTest {
        val d = testDir() ?: return@runTest
        val a = d.file("a.txt")!!
        assertTrue(d.delete(a))
        assertNull(d.entry("a.txt"))
        assertFalse(d.delete(a))
    }

    @Test
    fun delete_nonEmptyDirectory() = runTest {
        val d = testDir() ?: return@runTest
        val sub = d.directory("sub")!!
        assertFails { d.delete(sub) }
        assertNotNull(d.directory("sub")!!.file("b.txt"))
        assertTrue(d.delete(sub, recursive = true))
        assertNull(d.entry("sub"))
    }

    // --- isSameEntry / canonicalKey ---

    @Test
    fun isSameEntry() = runTest {
        val d = testDir() ?: return@runTest
        assertTrue(d.file("a.txt")!!.isSameEntry(d.file("a.txt")!!))
        assertFalse(d.file("a.txt")!!.isSameEntry(d.directory("sub")!!.file("b.txt")!!))
        assertTrue(d.directory("sub")!!.isSameEntry(d.directory("sub")!!))
        assertNull(d.file("a.txt")!!.canonicalKey())
    }

    @Test
    fun renameAndDelete_entryOfOtherDirectory_fail() = runTest {
        val d = testDir() ?: return@runTest
        val b = d.directory("sub")!!.file("b.txt")!!
        d.createFile("b.txt")!!.writeContent("top b")
        assertFailsWith<IllegalArgumentException> { d.rename(b, "c.txt") }
        assertFailsWith<IllegalArgumentException> { d.delete(b) }
        assertEquals("top b", d.file("b.txt")!!.readContent())
        assertEquals("world", b.readContent())
    }
}
