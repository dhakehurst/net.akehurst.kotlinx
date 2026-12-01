/**
 * Copyright (C) 2025 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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

import js.array.toList
import js.iterable.asFlow
import js.objects.unsafeJso
import js.typedarrays.Uint8Array
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.toList
import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileHandle
import net.akehurst.kotlinx.filesystem.api.FileAccessMode
import net.akehurst.kotlinx.filesystem.api.FileMetadata
import net.akehurst.kotlinx.filesystem.api.UserFileSystem
import net.akehurst.kotlinx.filesystem.api.FileSystemObjectHandle
import web.blob.arrayBuffer
import web.blob.text
import js.buffer.toByteArray
import js.typedarrays.toUint8Array
import web.experimental.ExperimentalWebApi
import web.fs.*
import web.streams.abort
import web.streams.close

data class DirectoryHandleJS(
    val fileSystem: UserFileSystemDefault,
    override val parent: DirectoryHandleJS?,
    val handle: FileSystemDirectoryHandle
) : DirectoryHandleAbstract() {

    override val name: String get() = handle.name

    override suspend fun exists(): Boolean = fileSystem.exists(this)

    override suspend fun entry(name: String): FileSystemObjectHandle? =
        fileSystem.getEntry(this, name)

    override suspend fun createFile(name: String): FileHandle? =
        fileSystem.createNewFile(this, name)

    override suspend fun createDirectory(name: String): DirectoryHandle? =
        fileSystem.createNewDirectory(this, name)

    override suspend fun listContent(): List<FileSystemObjectHandle> =
        fileSystem.listDirectoryContent(this)

}

data class FileHandleJS(
    val fileSystem: UserFileSystemDefault,
    override val parent: DirectoryHandleJS?,
    val handle: FileSystemFileHandle
) : FileHandleAbstract() {
    override val name: String get() = handle.name

    override suspend fun exists(): Boolean = fileSystem.exists(this)
    override suspend fun readContent(): String? = fileSystem.readFileContent(this)
    override suspend fun readBytes(): ByteArray? = fileSystem.readFileBytes(this)
    override suspend fun writeContent(content: String) = fileSystem.writeFileContent(this, content)
    override suspend fun writeBytes(content: ByteArray) = fileSystem.writeFileBytes(this, content)
    override suspend fun metadata(): FileMetadata = try {
        val f = handle.getFile()
        FileMetadata(
            size = f.size.toString().toDouble().toLong(),
            lastModified = kotlin.time.Instant.fromEpochMilliseconds(f.lastModified.toString().toDouble().toLong())
        )
    } catch (_: Throwable) {
        FileMetadata.UNKNOWN
    }
    override suspend fun openAsZipDirectory(): DirectoryHandle = fileSystem.openFileAsZipDirectory(this)
}

actual object UserFileSystemDefault : UserFileSystem {

    /**
     * Looks [name] up directly in [parent], without listing the directory.
     * Returns null if there is no entry with that name, or if the name is not valid for an entry (for example it contains '/').
     */
    actual override suspend fun getEntry(parent: DirectoryHandle, name: String): FileSystemObjectHandle? {
        return when {
            name.isEmpty() -> parent
            parent is DirectoryHandleJS -> try {
                FileHandleJS(this, parent, parent.handle.getFileHandle(name))
            } catch (t: Throwable) {
                when (t.jsErrorName()) {
                    // the entry is a directory
                    "TypeMismatchError" -> try {
                        DirectoryHandleJS(this, parent, parent.handle.getDirectoryHandle(name))
                    } catch (t2: Throwable) {
                        if (t2.isNoSuchEntry()) null else throw t2
                    }

                    else -> if (t.isNoSuchEntry()) null else throw t
                }
            }

            else -> null
        }
    }

    actual override suspend fun getDirectory(fullPath: String, mode: FileAccessMode): DirectoryHandle? {
        return selectDirectoryFromDialog("Choose Directory",null, mode)
    }

    @OptIn(ExperimentalWebApi::class)
    actual override suspend fun selectDirectoryFromDialog(dialogTitle:String,current: DirectoryHandle?, accessMode: FileAccessMode): DirectoryHandle? {
        return try {
            val dpo: DirectoryPickerOptions = when (accessMode) {
                FileAccessMode.READ_ONLY -> unsafeJso { mode = FileSystemPermissionMode.read }
                FileAccessMode.READ_WRITE -> unsafeJso { mode = FileSystemPermissionMode.readwrite }
            }
            val handle: FileSystemDirectoryHandle = showDirectoryPicker(dpo)
            DirectoryHandleJS(fileSystem = this, parent =  null, handle = handle)
        } catch (t: Throwable) {
            if (!t.isUserCancel()) t.printStackTrace() // the user closing the picker is not an error
            null
        }
    }

    // the open file picker has no access mode; write permission is requested by createWritable when writing
    @OptIn(ExperimentalWebApi::class)
    actual override suspend fun selectExistingFileFromDialog(dialogTitle:String,current: DirectoryHandle?, accessMode: FileAccessMode, useNativeDialog: Boolean): FileHandle? {
        return try {
            val cur = current as? DirectoryHandleJS
            val picked = when (cur) {
                null -> showOpenFilePicker()
                else -> showOpenFilePicker(unsafeJso<OpenFilePickerOptions> { startIn = cur.handle })
            }
            picked.toList().firstOrNull()?.let { handle ->
                FileHandleJS(this, parentWithin(cur, handle), handle)
            }
        } catch (t: Throwable) {
            if (!t.isUserCancel()) t.printStackTrace() // the user closing the picker is not an error
            null
        }
    }

    @OptIn(ExperimentalWebApi::class)
    actual override suspend fun selectNewFileFromDialog(dialogTitle:String,parent: DirectoryHandle): FileHandle? {
        return try {
            val cur = parent as? DirectoryHandleJS
            val handle: FileSystemFileHandle = when (cur) {
                null -> showSaveFilePicker()
                else -> showSaveFilePicker(unsafeJso<SaveFilePickerOptions> { startIn = cur.handle })
            }
            FileHandleJS(this, parentWithin(cur, handle), handle)
        } catch (t: Throwable) {
            if (!t.isUserCancel()) t.printStackTrace() // the user closing the picker is not an error
            null
        }
    }

    /**
     * The user can pick a file in any directory, so [dir] is only used as the parent when the file is inside it.
     * Returns the directory directly containing [file] (building handles for any directories between),
     * or null if [dir] is null or the file is not inside it.
     */
    private suspend fun parentWithin(dir: DirectoryHandleJS?, file: FileSystemFileHandle): DirectoryHandleJS? {
        if (dir == null) return null
        // names from dir down to the file; the last name is the file itself
        val names = dir.handle.resolve(file)?.toList()?.map { it.toString() } ?: return null
        var parent: DirectoryHandleJS = dir
        for (name in names.dropLast(1)) {
            parent = DirectoryHandleJS(this, parent, parent.handle.getDirectoryHandle(name))
        }
        return parent
    }

    actual override suspend fun listDirectoryContent(dir: DirectoryHandle): List<FileSystemObjectHandle> =
        try {
            when (dir) {
                is DirectoryHandleJS -> {
                    val list = mutableListOf<FileSystemObjectHandle>()
                    dir.handle.values().asFlow().collect { v ->
                        val o = when (v.kind) {
                            FileSystemHandleKind.file -> FileHandleJS(this, dir, dir.handle.getFileHandle(v.name))
                            FileSystemHandleKind.directory -> DirectoryHandleJS(this, dir, dir.handle.getDirectoryHandle(v.name))
                            //   else -> error("Should not happen")
                        }
                        list.add(o)
                    }
//                    for (v in values) {
//                        val o = when (v.kind) {
//                            FileSystemHandleKind.file -> FileHandleJS(this, dir, dir.handle.getFileHandle(v.name))
//                            FileSystemHandleKind.directory -> DirectoryHandleJS(this, dir, dir.handle.getDirectoryHandle(v.name))
//                         //   else -> error("Should not happen")
//                        }
//                        list.add(o)
//                    }
                    list
                }

                else -> error("DirectoryHandle is not a DirectoryHandleJS: ${dir::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            emptyList()
        }

    actual override suspend fun createNewFile(parent: DirectoryHandle, name: String): FileHandle? {
        return try {
            when (parent) {
                is DirectoryHandleJS -> {
                    // create = true makes an empty file if missing and returns an existing file unchanged;
                    // throws TypeMismatchError (caught below) if a directory has that name
                    val newFile = parent.handle.getFileHandle(name, unsafeJso<FileSystemGetFileOptions> { create = true })
                    FileHandleJS(this, parent, newFile)
                }

                else -> error("DirectoryHandle is not a DirectoryHandleJS: ${parent::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    actual override suspend fun createNewDirectory(parent: DirectoryHandle, name: String): DirectoryHandle? {
        return try {
            when (parent) {
                is DirectoryHandleJS -> {
                    // create = true makes the directory if missing and returns an existing directory unchanged;
                    // throws TypeMismatchError (caught below) if a file has that name
                    val newDir = parent.handle.getDirectoryHandle(name, unsafeJso<FileSystemGetDirectoryOptions> { create = true })
                    DirectoryHandleJS(this, parent, newDir)
                }

                else -> error("DirectoryHandle is not a DirectoryHandleJS: ${parent::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    actual override suspend fun exists(entry: FileSystemObjectHandle): Boolean  {
        return when (entry) {
            // a missing entry rejects with a DOMException, which is not a kotlin.Exception, so catch Throwable
            is FileHandleJS -> try { entry.handle.getFile(); true } catch (e: CancellationException) { throw e } catch (_: Throwable) { false }
            // values() alone is lazy and never fails; reading the first entry checks the directory is still there
            is DirectoryHandleJS -> try { entry.handle.values().asFlow().firstOrNull(); true } catch (e: CancellationException) { throw e } catch (_: Throwable) { false }
            else -> error("entry is not a FileHandleJS or a DirectoryHandleJS: ${entry::class.simpleName}")
        }
    }

    actual override suspend fun readFileContent(file: FileHandle): String? =
        try {
            when (file) {
                is FileHandleJS -> {
                    file.handle.getFile().text()
                }

                else -> error("FileHandle is not a FileHandleJS: ${file::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }

    actual override suspend fun readFileBytes(file: FileHandle): ByteArray? =
        try {
            when (file) {
                is FileHandleJS -> file.handle.getFile().arrayBuffer().toByteArray()
                else -> error("FileHandle is not a FileHandleJS: ${file::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }

    actual override suspend fun writeFileBytes(file: FileHandle, content: ByteArray) {
        when (file) {
            is FileHandleJS -> {
                val w = file.handle.createWritable()
                try {
                    w.write(content.toUint8Array())
                    w.close()
                } catch (t: Throwable) {
                    // discard the partly written content, so the file keeps its old content
                    runCatching { w.abort() }
                    throw t
                }
            }

            else -> error("FileHandle is not a FileHandleJS: ${file::class.simpleName}")
        }
    }

    actual override suspend fun writeFileContent(file: FileHandle, content: String) {
        when (file) {
            is FileHandleJS -> {
                val w = file.handle.createWritable()
                try {
                    w.write(content)
                    w.close()
                } catch (t: Throwable) {
                    // discard the partly written content, so the file keeps its old content
                    runCatching { w.abort() }
                    throw t
                }
            }

            else -> error("FileHandle is not a FileHandleJS: ${file::class.simpleName}")
        }
    }

    actual override suspend fun openFileAsZipDirectory(file: FileHandle): DirectoryHandle {
        val handle = (file as? FileHandleJS)?.handle ?: error("FileHandle is not a FileHandleJS: ${file::class.simpleName}")
        return ZipFileSystem.open(handle.getFile().arrayBuffer().toByteArray(), file.name)
    }
}

/** true if [this] is the AbortError DOMException that a file or directory picker rejects with when the user cancels it */
internal fun Throwable.isUserCancel(): Boolean = "AbortError" == jsErrorName()

/** the `name` of the JS error (for example a DOMException) that [this] is, or null */
internal fun Throwable.jsErrorName(): String? = this.asDynamic().name as? String

/** true if [this] is the error that getFileHandle or getDirectoryHandle rejects with when there is no entry with the given name, or the name is not valid */
internal fun Throwable.isNoSuchEntry(): Boolean = jsErrorName() in setOf("NotFoundError", "TypeError")
