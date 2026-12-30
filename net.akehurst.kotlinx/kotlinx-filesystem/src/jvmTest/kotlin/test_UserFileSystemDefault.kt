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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileHandle
import net.akehurst.kotlinx.filesystem.api.FileReadException
import net.akehurst.kotlinx.filesystem.api.FileSystemObjectHandle
import net.akehurst.kotlinx.filesystem.api.walkFiles
import org.junit.jupiter.api.Assumptions.assumeFalse
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.*

class test_UserFileSystemDefault {

    private lateinit var tmp: File

    @BeforeTest
    fun setUp() {
        tmp = Files.createTempDirectory("kotlinx-filesystem-test").toFile()
        File(tmp, "a.txt").writeText("hello")
        File(tmp, "sub").mkdir()
        File(tmp, "sub/b.txt").writeText("world")
    }

    @AfterTest
    fun tearDown() {
        tmp.deleteRecursively()
    }

    private suspend fun root(): DirectoryHandle = UserFileSystemDefault.getDirectory(tmp.absolutePath)!!

    private fun writeZip(): File {
        val zip = File(tmp, "test.zip")
        ZipOutputStream(zip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("a.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("sub/"))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("sub/b.txt"))
            zos.write("world".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("binary.bin"))
            zos.write(notUtf8)
            zos.closeEntry()
        }
        return zip
    }

    // bytes that are not valid UTF-8, so decoding them as text would change them
    private val notUtf8 = byteArrayOf(0x00, 0xFF.toByte(), 0xFE.toByte(), 0x80.toByte(), 0x41, 0xC3.toByte())

    // --- getDirectory ---

    @Test
    fun getDirectory_existing() = runTest {
        val dir = UserFileSystemDefault.getDirectory(tmp.absolutePath)
        assertNotNull(dir)
        assertEquals(tmp.absolutePath, dir.absolutePath)
    }

    @Test
    fun getDirectory_missing_isNull() = runTest {
        assertNull(UserFileSystemDefault.getDirectory(File(tmp, "missing").absolutePath))
    }

    @Test
    fun getDirectory_onFile_isNull() = runTest {
        assertNull(UserFileSystemDefault.getDirectory(File(tmp, "a.txt").absolutePath))
    }

    // --- getEntry ---

    @Test
    fun getEntry_file() = runTest {
        assertIs<FileHandle>(UserFileSystemDefault.getEntry(root(), "a.txt"))
    }

    @Test
    fun getEntry_directory() = runTest {
        assertIs<DirectoryHandle>(UserFileSystemDefault.getEntry(root(), "sub"))
    }

    @Test
    fun getEntry_missing_isNull() = runTest {
        assertNull(UserFileSystemDefault.getEntry(root(), "missing"))
    }

    @Test
    fun getEntry_emptyName_isParent() = runTest {
        val r = root()
        assertSame(r, UserFileSystemDefault.getEntry(r, ""))
    }

    // --- listDirectoryContent ---

    @Test
    fun listDirectoryContent_listsFilesAndDirectories() = runTest {
        val names = UserFileSystemDefault.listDirectoryContent(root()).map { it.name }.toSet()
        assertEquals(setOf("a.txt", "sub"), names)
    }

    @Test
    fun listDirectoryContent_withBrokenSymlink_stillListsOtherEntries() = runTest {
        // symbolic link creation may need extra privileges on Windows
        Files.createSymbolicLink(File(tmp, "broken").toPath(), File(tmp, "does-not-exist").toPath())
        val names = UserFileSystemDefault.listDirectoryContent(root()).map { it.name }.toSet()
        assertTrue(names.containsAll(setOf("a.txt", "sub")), "listed: $names")
    }

    // --- read / write ---

    @Test
    fun readFileContent() = runTest {
        assertEquals("hello", root().file("a.txt")!!.readContent())
    }

    @Test
    fun readFileContent_nested() = runTest {
        assertEquals("world", root().directory("sub")!!.file("b.txt")!!.readContent())
    }

    @Test
    fun writeFileContent_thenRead() = runTest {
        val f = root().file("a.txt")!!
        f.writeContent("changed")
        assertEquals("changed", File(tmp, "a.txt").readText())
        assertEquals("changed", f.readContent())
    }

    // --- create ---

    @Test
    fun createNewFile() = runTest {
        val f = root().createFile("new.txt")
        assertNotNull(f)
        assertTrue(File(tmp, "new.txt").isFile)
        assertTrue(f.exists())
    }

    @Test
    fun createNewDirectory() = runTest {
        val d = root().createDirectory("newDir")
        assertNotNull(d)
        assertTrue(File(tmp, "newDir").isDirectory)
        assertTrue(d.exists())
    }

    // --- exists ---

    @Test
    fun exists_true() = runTest {
        val r = root()
        assertTrue(r.exists())
        assertTrue(r.file("a.txt")!!.exists())
    }

    @Test
    fun exists_falseAfterDelete() = runTest {
        val f = root().file("a.txt")!!
        File(tmp, "a.txt").delete()
        assertFalse(f.exists())
    }

    // --- absolutePath ---

    @Test
    fun directoryHandle_absolutePath_isAbsolute() {
        val d = DirectoryHandleJVM(UserFileSystemDefault, null, File("relativeDir"))
        assertEquals(File("relativeDir").absolutePath, d.absolutePath)
    }

    @Test
    fun fileHandle_absolutePath_isAbsolute() {
        val f = FileHandleJVM(UserFileSystemDefault, null, File("relative.txt"))
        assertEquals(File("relative.txt").absolutePath, f.absolutePath)
    }

    // --- zip ---

    @Test
    fun openFileAsZipDirectory_listContent() = runTest {
        writeZip()
        val zipRoot = root().file("test.zip")!!.openAsZipDirectory()
        assertNotNull(zipRoot)
        val names = zipRoot.listContent().map { it.name }.toSet()
        assertEquals(setOf("a.txt", "sub", "binary.bin"), names)
    }

    @Test
    fun openFileAsZipDirectory_readContent() = runTest {
        writeZip()
        val zipRoot = root().file("test.zip")!!.openAsZipDirectory()
        assertEquals("hello", zipRoot.file("a.txt")!!.readContent())
        assertEquals("world", zipRoot.directory("sub")!!.file("b.txt")!!.readContent())
    }

    @Test
    fun openFileAsZipDirectory_readBytes_notUtf8() = runTest {
        writeZip()
        val zipRoot = root().file("test.zip")!!.openAsZipDirectory()
        assertContentEquals(notUtf8, zipRoot.file("binary.bin")!!.readBytes())
    }

    @Test
    fun openFileAsZipDirectory_path() = runTest {
        writeZip()
        val zipRoot = root().file("test.zip")!!.openAsZipDirectory()
        val b = zipRoot.directory("sub")!!.file("b.txt")!!
        assertTrue(b.path.endsWith("/sub/b.txt"), "path was '${b.path}'")
    }

    // --- read / write bytes ---

    @Test
    fun readBytes_notUtf8_isUnchanged() = runTest {
        File(tmp, "binary.bin").writeBytes(notUtf8)
        assertContentEquals(notUtf8, root().file("binary.bin")!!.readBytes())
    }

    @Test
    fun readBytes_text() = runTest {
        assertContentEquals("hello".encodeToByteArray(), root().file("a.txt")!!.readBytes())
    }

    @Test
    fun readBytes_deletedFile_isNull() = runTest {
        val f = root().file("a.txt")!!
        File(tmp, "a.txt").delete()
        assertNull(f.readBytes())
        assertNull(f.readContent())
    }

    // --- read failures are reported with their reason ---

    private suspend fun assertReadFails(file: FileHandle, reason: String) {
        for (read in listOf<suspend () -> Any?>({ file.readBytes() }, { file.readContent() })) {
            val e = assertFailsWith<FileReadException> { read() }
            assertEquals(file.absolutePath, e.path)
            assertEquals("cannot read '${file.absolutePath}': $reason", e.message)
            assertIs<IOException>(e.cause)
        }
    }

    @Test
    fun read_withoutPermission_throwsTheReason() = runTest {
        val f = root().file("a.txt")!!
        val file = File(tmp, "a.txt")
        file.setReadable(false, false)
        assumeFalse(file.canRead(), "root and Windows can still read the file")
        assertReadFails(f, "permission denied")
    }

    @Test
    fun read_directoryWithoutSearchPermission_throwsTheReason() = runTest {
        val f = root().directory("sub")!!.file("b.txt")!!
        val sub = File(tmp, "sub")
        sub.setExecutable(false, false)
        try {
            assumeFalse(File(sub, "b.txt").exists(), "root and Windows can still search the directory")
            assertReadFails(f, "permission denied")
        } finally {
            sub.setExecutable(true) // so that tearDown can delete it
        }
    }

    @Test
    fun read_directoryNowHasTheName_throwsTheReason() = runTest {
        val f = root().file("a.txt")!!
        File(tmp, "a.txt").delete()
        File(tmp, "a.txt").mkdir()
        assertReadFails(f, "it is not a regular file")
    }

    @Test
    fun read_tooLargeForAByteArray_throwsTheReason() = runTest {
        // a sparse file where the file system has them, so it takes no space
        val size = Int.MAX_VALUE.toLong()
        RandomAccessFile(File(tmp, "large.bin"), "rw").use { it.setLength(size) }
        assertReadFails(root().file("large.bin")!!, "the file is too large ($size bytes)")
    }

    @Test
    fun read_inCancelledCoroutine_throwsCancellationException() = runTest {
        val f = root().file("a.txt")!!
        var caught: Throwable? = null
        launch {
            coroutineContext.cancel()
            caught = runCatching { f.readBytes() }.exceptionOrNull()
        }.join()
        assertIs<CancellationException>(caught)
    }

    @Test
    fun writeBytes_thenRead() = runTest {
        val f = root().createFile("new.bin")!!
        f.writeBytes(notUtf8)
        assertContentEquals(notUtf8, File(tmp, "new.bin").readBytes())
        assertContentEquals(notUtf8, f.readBytes())
    }

    // --- write failures are reported, not swallowed ---

    @Test
    fun writeContent_failure_throws() = runTest {
        val f = (root().entry("sub") as DirectoryHandle).file("b.txt")!!
        File(tmp, "sub").deleteRecursively()
        assertFailsWith<java.io.IOException> { f.writeContent("x") }
    }

    @Test
    fun writeBytes_failure_throws() = runTest {
        val f = (root().entry("sub") as DirectoryHandle).file("b.txt")!!
        File(tmp, "sub").deleteRecursively()
        assertFailsWith<java.io.IOException> { f.writeBytes(notUtf8) }
    }

    // --- create when the name already exists ---

    @Test
    fun createFile_existingFile_keepsContent() = runTest {
        val r = root()
        val f = r.createFile("a.txt")
        assertNotNull(f)
        assertEquals("hello", f.readContent())
    }

    @Test
    fun createFile_whereDirectoryExists_isNull() = runTest {
        val r = root()
        assertNull(r.createFile("sub"))
        assertIs<DirectoryHandle>(r.entry("sub"))
    }

    @Test
    fun createDirectory_existingDirectory_returnsIt() = runTest {
        val r = root()
        val d = r.createDirectory("sub")
        assertNotNull(d)
        assertNotNull(d.file("b.txt"))
    }

    @Test
    fun createDirectory_whereFileExists_isNull() = runTest {
        val r = root()
        assertNull(r.createDirectory("a.txt"))
        assertEquals("hello", r.file("a.txt")!!.readContent())
    }

    // --- rename ---

    @Test
    fun rename_file() = runTest {
        val r = root()
        val renamed = r.rename(r.file("a.txt")!!, "c.txt")
        assertIs<FileHandle>(renamed)
        assertEquals("c.txt", renamed.name)
        assertEquals("hello", renamed.readContent())
        assertFalse(File(tmp, "a.txt").exists())
        assertEquals("hello", File(tmp, "c.txt").readText())
    }

    @Test
    fun rename_directory() = runTest {
        val r = root()
        val renamed = r.rename(r.directory("sub")!!, "sub2")
        assertIs<DirectoryHandle>(renamed)
        assertEquals("world", renamed.file("b.txt")!!.readContent())
        assertFalse(File(tmp, "sub").exists())
    }

    @Test
    fun rename_sameName_returnsEntry() = runTest {
        val r = root()
        val renamed = r.rename(r.file("a.txt")!!, "a.txt")
        assertNotNull(renamed)
        assertEquals("hello", File(tmp, "a.txt").readText())
    }

    @Test
    fun rename_missingEntry_isNull() = runTest {
        val r = root()
        val a = r.file("a.txt")!!
        File(tmp, "a.txt").delete()
        assertNull(r.rename(a, "c.txt"))
        assertFalse(File(tmp, "c.txt").exists())
    }

    @Test
    fun rename_existingFile_withoutReplace_fails() = runTest {
        val r = root()
        File(tmp, "c.txt").writeText("other")
        assertFailsWith<IllegalStateException> { r.rename(r.file("a.txt")!!, "c.txt") }
        assertEquals("hello", File(tmp, "a.txt").readText())
        assertEquals("other", File(tmp, "c.txt").readText())
    }

    @Test
    fun rename_existingFile_withReplace_replacesIt() = runTest {
        val r = root()
        File(tmp, "c.txt").writeText("other")
        val renamed = r.rename(r.file("a.txt")!!, "c.txt", replace = true)
        assertIs<FileHandle>(renamed)
        assertEquals("hello", File(tmp, "c.txt").readText())
        assertFalse(File(tmp, "a.txt").exists())
    }

    @Test
    fun rename_existingDirectory_withReplace_fails() = runTest {
        val r = root()
        assertFailsWith<IllegalStateException> { r.rename(r.file("a.txt")!!, "sub", replace = true) }
        assertTrue(File(tmp, "a.txt").isFile)
        assertTrue(File(tmp, "sub/b.txt").isFile)
    }

    @Test
    fun rename_directoryOverFile_withReplace_fails() = runTest {
        val r = root()
        assertFailsWith<IllegalStateException> { r.rename(r.directory("sub")!!, "a.txt", replace = true) }
        assertTrue(File(tmp, "a.txt").isFile)
        assertTrue(File(tmp, "sub").isDirectory)
    }

    @Test
    fun rename_invalidName_fails() = runTest {
        val r = root()
        val a = r.file("a.txt")!!
        for (bad in listOf("", ".", "..", "sub/c.txt", "..\\c.txt")) {
            assertFailsWith<IllegalArgumentException>(bad) { r.rename(a, bad) }
        }
        assertTrue(File(tmp, "a.txt").isFile)
    }

    @Test
    fun rename_entryNamedDotDot_fails() = runTest {
        val r = root()
        val dotDot = DirectoryHandleJVM(UserFileSystemDefault, null, File(tmp, ".."))
        assertFailsWith<IllegalArgumentException> { r.rename(dotDot, "x") }
        assertTrue(tmp.isDirectory)
    }

    @Test
    fun renameEntry_throughUserFileSystem() = runTest {
        val r = root()
        val renamed = UserFileSystemDefault.renameEntry(r, r.file("a.txt")!!, "c.txt")
        assertNotNull(renamed)
        assertTrue(File(tmp, "c.txt").isFile)
    }

    // --- delete ---

    @Test
    fun delete_file() = runTest {
        val r = root()
        assertTrue(r.delete(r.file("a.txt")!!))
        assertFalse(File(tmp, "a.txt").exists())
    }

    @Test
    fun delete_missing_isFalse() = runTest {
        val r = root()
        val a = r.file("a.txt")!!
        File(tmp, "a.txt").delete()
        assertFalse(r.delete(a))
    }

    @Test
    fun delete_emptyDirectory() = runTest {
        val r = root()
        val d = r.createDirectory("empty")!!
        assertTrue(r.delete(d))
        assertFalse(File(tmp, "empty").exists())
    }

    @Test
    fun delete_nonEmptyDirectory_notRecursive_fails() = runTest {
        val r = root()
        assertFailsWith<DirectoryNotEmptyException> { r.delete(r.directory("sub")!!) }
        assertTrue(File(tmp, "sub/b.txt").isFile)
    }

    @Test
    fun delete_nonEmptyDirectory_recursive() = runTest {
        val r = root()
        File(tmp, "sub/deeper").mkdir()
        File(tmp, "sub/deeper/c.txt").writeText("c")
        assertTrue(r.delete(r.directory("sub")!!, recursive = true))
        assertFalse(File(tmp, "sub").exists())
    }

    @Test
    fun delete_recursive_doesNotFollowSymbolicLinks() = runTest {
        val outside = Files.createTempDirectory("kotlinx-filesystem-outside").toFile()
        try {
            File(outside, "keep.txt").writeText("keep")
            Files.createSymbolicLink(File(tmp, "sub/link").toPath(), outside.toPath())
            val r = root()
            assertTrue(r.delete(r.directory("sub")!!, recursive = true))
            assertFalse(File(tmp, "sub").exists())
            assertEquals("keep", File(outside, "keep.txt").readText())
        } finally {
            outside.deleteRecursively()
        }
    }

    @Test
    fun deleteEntry_throughUserFileSystem() = runTest {
        val r = root()
        assertTrue(UserFileSystemDefault.deleteEntry(r, r.file("a.txt")!!))
        assertFalse(File(tmp, "a.txt").exists())
    }

    // --- isSameEntry / canonicalKey ---

    @Test
    fun isSameEntry_sameFile() = runTest {
        val r = root()
        assertTrue(r.file("a.txt")!!.isSameEntry(r.file("a.txt")!!))
        assertFalse(r.file("a.txt")!!.isSameEntry(r.directory("sub")!!.file("b.txt")!!))
    }

    @Test
    fun isSameEntry_throughSymbolicLink() = runTest {
        // sub/up -> .. : a link from a directory back to its parent, as a directory walker would meet it
        Files.createSymbolicLink(File(tmp, "sub/up").toPath(), File("..").toPath())
        Files.createSymbolicLink(File(tmp, "link.txt").toPath(), File("a.txt").toPath())
        val r = root()
        val up = r.directory("sub")!!.directory("up")
        assertNotNull(up)
        assertTrue(up.isSameEntry(r))
        assertTrue(r.isSameEntry(up))
        assertEquals(r.canonicalKey(), up.canonicalKey())
        assertTrue(r.file("link.txt")!!.isSameEntry(r.file("a.txt")!!))
        assertEquals(r.file("a.txt")!!.canonicalKey(), r.file("link.txt")!!.canonicalKey())
        assertFalse(r.directory("sub")!!.isSameEntry(r))
        assertNotEquals(r.canonicalKey(), r.directory("sub")!!.canonicalKey())
    }

    @Test
    fun isSameEntry_missing_isFalse_andCanonicalKeyNull() = runTest {
        val r = root()
        val a = r.file("a.txt")!!
        File(tmp, "a.txt").delete()
        assertFalse(a.isSameEntry(a))
        assertNull(a.canonicalKey())
    }

    @Test
    fun isSameEntry_otherFileSystem_isFalse() = runTest {
        val zip = UserFileSystemDefault.getDirectory(tmp.absolutePath)!!.file(writeZip().name)!!.openAsZipDirectory()
        val a: FileSystemObjectHandle = root().file("a.txt")!!
        assertFalse(a.isSameEntry(zip.file("a.txt")!!))
        assertFalse(UserFileSystemDefault.isSameEntry(zip.file("a.txt")!!, a))
    }

    // --- walkFiles with symbolic links ---

    @Test
    fun walkFiles_symbolicLinkToAncestor_doesNotLoop() = runTest {
        Files.createSymbolicLink(File(tmp, "sub/up").toPath(), File("..").toPath())
        val paths = root().walkFiles().map { it.relativePath }.toSet()
        assertEquals(setOf("a.txt", "sub/b.txt"), paths)
    }

    @Test
    fun walkFiles_twoLinksToSameDirectory_walkedOnce() = runTest {
        File(tmp, "other").mkdir()
        File(tmp, "other/c.txt").writeText("c")
        Files.createSymbolicLink(File(tmp, "sub/link").toPath(), File("../other").toPath())
        val paths = root().walkFiles().map { it.relativePath }
        assertEquals(1, paths.count { it.endsWith("c.txt") }, paths.toString())
    }

    // --- entry from another directory ---

    @Test
    fun renameAndDelete_entryOfOtherDirectory_fail() = runTest {
        File(tmp, "sub/a.txt").writeText("sub a")
        val r = root()
        val subA = r.directory("sub")!!.file("a.txt")!!
        assertFailsWith<IllegalArgumentException> { r.rename(subA, "c.txt") }
        assertFailsWith<IllegalArgumentException> { r.delete(subA) }
        assertEquals("hello", File(tmp, "a.txt").readText())
        assertEquals("sub a", File(tmp, "sub/a.txt").readText())
    }

    @Test
    fun rename_entryWithoutParent_isLookedUpByName() = runTest {
        val r = root()
        val noParent = FileHandleJVM(UserFileSystemDefault, null, File(tmp, "a.txt"))
        assertNotNull(r.rename(noParent, "c.txt"))
        assertTrue(File(tmp, "c.txt").isFile)
    }

    @Test
    fun rename_parentIsOtherHandleOfSameDirectory() = runTest {
        val r1 = root()
        val r2 = root()
        assertNotNull(r1.rename(r2.file("a.txt")!!, "c.txt"))
    }
}
