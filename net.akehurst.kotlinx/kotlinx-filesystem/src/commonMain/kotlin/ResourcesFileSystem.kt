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

import korlibs.io.file.VfsFile
import korlibs.io.file.baseName
import korlibs.io.file.std.jailedLocalVfs
import korlibs.io.file.std.resourcesVfs
import korlibs.io.file.std.userHomeVfs
import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileHandle
import net.akehurst.kotlinx.filesystem.api.FileMetadata
import net.akehurst.kotlinx.filesystem.api.FileReadException
import net.akehurst.kotlinx.filesystem.api.FileSystem
import net.akehurst.kotlinx.filesystem.api.FileSystemObjectHandle
import kotlin.coroutines.cancellation.CancellationException

class UserHomeFileSystem(path: String) : FileSystemFromVfs(userHomeVfs[path].jail())
object ResourcesFileSystem : FileSystemFromVfs(resourcesVfs)

class DirectoryHandleVfs(
    val fileSystem: FileSystemFromVfs,
    override val parent: DirectoryHandleVfs?,
    private val _handle: VfsFile
) : DirectoryHandleAbstract() {

    override val name: String get() = _handle.pathInfo.baseName
    override val absolutePath: String get() = _handle.absolutePath

    override suspend fun exists(): Boolean = fileSystem.exists(_handle)
    override suspend fun listContent(): List<FileSystemObjectHandle> {
        return when {
            _handle.isFile() -> emptyList()
            // skip entries that are neither a directory nor a file
            _handle.isDirectory() -> _handle.listNames().mapNotNull { entry(it) }

            else -> emptyList()
        }
    }

    override suspend fun entry(name: String): FileSystemObjectHandle? {
        return _handle[name].takeIfExists()?.let {
            when {
                it.isDirectory() -> DirectoryHandleVfs(fileSystem, this,it)
                it.isFile() -> FileHandleVfs(fileSystem, this,it)
                else -> null
            }
        }
    }

    override suspend fun createDirectory(name: String): DirectoryHandle? {
        val newDir = _handle[name]
        if (newDir.exists().not()) newDir.mkdir()
        return if (newDir.isDirectory()) DirectoryHandleVfs(fileSystem, this, newDir) else null
    }

    override suspend fun createFile(name: String): FileHandle? {
        val newFile = _handle[name]
        // only create when missing, so an existing file keeps its content
        if (newFile.exists().not()) {
            newFile.ensureParents()
            newFile.writeString("")
        }
        return if (newFile.isFile()) FileHandleVfs(fileSystem, this, newFile) else null
    }

    /**
     * see [DirectoryHandle.rename]. Not atomic: with [replace] the existing file is deleted first, then [entry] is
     * renamed (korlibs `VfsFile.renameTo`).
     */
    override suspend fun rename(entry: FileSystemObjectHandle, newName: String, replace: Boolean): FileSystemObjectHandle? {
        checkEntryName(entry.name)
        checkEntryName(newName)
        checkIsParentOf(entry)
        val source = _handle[entry.name].takeIfExists() ?: return null
        val target = _handle[newName]
        if (newName != entry.name && target.exists()) {
            check(replace) { "cannot rename '${entry.name}' to '$newName' in '$absolutePath': an entry with that name exists" }
            check(source.isFile() && target.isFile()) {
                "cannot rename '${entry.name}' to '$newName' in '$absolutePath': only a file can replace a file"
            }
            check(target.delete()) { "cannot replace '$newName' in '$absolutePath': it could not be deleted" }
        }
        check(source.renameTo(target.path)) { "cannot rename '${entry.name}' to '$newName' in '$absolutePath'" }
        return entry(newName)
    }

    /**
     * see [DirectoryHandle.delete]. [recursive] is not supported: korlibs does not tell symbolic links apart, so a
     * recursive delete could follow a link and delete outside this directory.
     * @throws UnsupportedOperationException if [recursive] is true
     */
    override suspend fun delete(entry: FileSystemObjectHandle, recursive: Boolean): Boolean {
        checkEntryName(entry.name)
        checkIsParentOf(entry)
        if (recursive) {
            throw UnsupportedOperationException(
                "cannot delete '${entry.name}' in '$absolutePath' recursively: korlibs VFS file systems cannot tell symbolic links apart"
            )
        }
        val target = _handle[entry.name].takeIfExists() ?: return false
        check(target.delete()) { "cannot delete '${entry.name}' in '$absolutePath' (a directory must be empty)" }
        return true
    }

    /** true if [other] is a directory of the same file system with the same [absolutePath]; symbolic links are not followed */
    override suspend fun isSameEntry(other: FileSystemObjectHandle): Boolean =
        other is DirectoryHandleVfs && other.fileSystem === fileSystem && other.absolutePath == absolutePath

    /** the [absolutePath], or null if the directory does not exist */
    override suspend fun canonicalKey(): String? = if (exists()) absolutePath else null
}

class FileHandleVfs(
    val fileSystem: FileSystemFromVfs,
    override val parent: DirectoryHandleVfs?,
    private val _handle: VfsFile
) : FileHandleAbstract() {

    override val name: String get() = _handle.pathInfo.baseName
    override val absolutePath: String get() = _handle.absolutePath

    override suspend fun exists(): Boolean = fileSystem.exists(_handle)
    override suspend fun readContent(): String? = read { it.readString() }
    override suspend fun readBytes(): ByteArray? = read { it.readBytes() }

    // Throwable: on JS and Wasm an error from the platform is not a kotlin.Exception.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T : Any> read(read: suspend (VfsFile) -> T): T? = try {
        if (_handle.exists()) read(_handle) else null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Error) {
        throw e // for example an OutOfMemoryError
    } catch (t: Throwable) {
        throw FileReadException(absolutePath, t.message ?: t.toString(), t)
    }

    override suspend fun writeContent(content: String)=_handle.writeString(content)
    override suspend fun writeBytes(content: ByteArray) {
        _handle.writeBytes(content)
    }
    override suspend fun metadata(): FileMetadata {
        val stat = _handle.stat()
        if (!stat.exists || stat.isDirectory) return FileMetadata.UNKNOWN
        return FileMetadata(
            size = stat.size.takeIf { it >= 0L },
            lastModified = stat.modifiedTime.unixMillisLong.takeIf { it > 0L }?.let { kotlin.time.Instant.fromEpochMilliseconds(it) }
        )
    }
    override suspend fun openAsZipDirectory(): DirectoryHandle =
        ZipFileSystem.open(_handle.readBytes(), name)

    /** true if [other] is a file of the same file system with the same [absolutePath]; symbolic links are not followed */
    override suspend fun isSameEntry(other: FileSystemObjectHandle): Boolean =
        other is FileHandleVfs && other.fileSystem === fileSystem && other.absolutePath == absolutePath

    /** the [absolutePath], or null if the file does not exist */
    override suspend fun canonicalKey(): String? = if (exists()) absolutePath else null
}

open class FileSystemFromVfs(
    private val _vfsRoot: VfsFile
) :FileSystem {

    constructor(path:String) : this(jailedLocalVfs(path))

    val root get() = DirectoryHandleVfs(this, null,_vfsRoot)

    suspend fun getDirectory(resourcePath: String): DirectoryHandle? {
        val vfs = _vfsRoot[resourcePath]
        return if (vfs.exists() && vfs.isDirectory()) DirectoryHandleVfs(this, null, vfs) else null
    }

    suspend fun getFile(resourcePath: String): FileHandle? {
        val vfs = _vfsRoot[resourcePath]
        return if (vfs.exists() && vfs.isFile()) FileHandleVfs(this, null, vfs) else null
    }

    suspend fun exists(resourcePath: VfsFile): Boolean {
        return resourcePath.exists()
    }

    suspend fun read(resourcePath: String): String {
        return _vfsRoot[resourcePath].readString()
    }

    suspend fun readBytes(resourcePath: String): ByteArray {
        return _vfsRoot[resourcePath].readBytes()
    }
}
