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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package net.akehurst.kotlinx.filesystem


import js.array.toList
import js.iterable.asFlow
import js.objects.unsafeJso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.toList
import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileHandle
import net.akehurst.kotlinx.filesystem.api.FileAccessMode
import net.akehurst.kotlinx.filesystem.api.FileMetadata
import net.akehurst.kotlinx.filesystem.api.UserFileSystem
import net.akehurst.kotlinx.filesystem.api.FileSystemObjectHandle
import web.blob.text
import web.blob.arrayBuffer
import js.buffer.toByteArray
import js.typedarrays.toUint8Array
import web.experimental.ExperimentalWebApi
import web.fs.*
import web.streams.abort
import web.streams.close


/** A directory of the browser file system (File System Access API), on Kotlin/JS and Kotlin/Wasm. */
data class DirectoryHandleWeb(
    val fileSystem: UserFileSystemDefault,
    override val parent: DirectoryHandleWeb?,
    val handle: FileSystemDirectoryHandle
) : DirectoryHandleAbstract() {

    override val name: String get() = handle.name
    override suspend fun exists(): Boolean = fileSystem.exists(this)
    override suspend fun entry(name: String): FileSystemObjectHandle? = fileSystem.getEntry(this, name)
    override suspend fun listContent(): List<FileSystemObjectHandle> = fileSystem.listDirectoryContent(this)
    override suspend fun createDirectory(name: String): DirectoryHandle? = fileSystem.createNewDirectory(this, name)
    override suspend fun createFile(name: String): FileHandle? = fileSystem.createNewFile(this, name)
    override suspend fun rename(entry: FileSystemObjectHandle, newName: String, replace: Boolean): FileSystemObjectHandle? =
        fileSystem.renameEntry(this, entry, newName, replace)
    override suspend fun delete(entry: FileSystemObjectHandle, recursive: Boolean): Boolean = fileSystem.deleteEntry(this, entry, recursive)
    override suspend fun isSameEntry(other: FileSystemObjectHandle): Boolean = fileSystem.isSameEntry(this, other)
    override suspend fun canonicalKey(): String? = fileSystem.canonicalKey(this)
}

/** A file of the browser file system (File System Access API), on Kotlin/JS and Kotlin/Wasm. */
data class FileHandleWeb(
    val fileSystem: UserFileSystemDefault,
    override val parent: DirectoryHandleWeb?,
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
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        FileMetadata.UNKNOWN
    }
    override suspend fun openAsZipDirectory(): DirectoryHandle = fileSystem.openFileAsZipDirectory(this)
    override suspend fun isSameEntry(other: FileSystemObjectHandle): Boolean = fileSystem.isSameEntry(this, other)
    override suspend fun canonicalKey(): String? = fileSystem.canonicalKey(this)
}

// Throwable: the browser's file system API fails with JS errors (DOMException), which are not kotlin.Exception.
@Suppress("TooGenericExceptionCaught")
actual object UserFileSystemDefault : UserFileSystem {

    /**
     * Looks [name] up directly in [parent], without listing the directory.
     * Returns null if there is no entry with that name, or if the name is not valid for an entry (for example it contains '/').
     */
    actual override suspend fun getEntry(parent: DirectoryHandle, name: String): FileSystemObjectHandle? {
        return when {
            name.isEmpty() -> parent
            parent is DirectoryHandleWeb -> try {
                FileHandleWeb(this, parent, parent.handle.getFileHandle(name))
            } catch (t: Throwable) {
                when (t.jsErrorName()) {
                    // the entry is a directory
                    "TypeMismatchError" -> try {
                        DirectoryHandleWeb(this, parent, parent.handle.getDirectoryHandle(name))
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
        return selectDirectoryFromDialog("Choose Directory", null, mode)
    }

    @OptIn(ExperimentalWebApi::class)
    actual override suspend fun selectDirectoryFromDialog(dialogTitle: String, current: DirectoryHandle?, accessMode: FileAccessMode): DirectoryHandle? {
        return try {
            val dpo: DirectoryPickerOptions = when (accessMode) {
                FileAccessMode.READ_ONLY -> unsafeJso { mode = FileSystemPermissionMode.read }
                FileAccessMode.READ_WRITE -> unsafeJso { mode = FileSystemPermissionMode.readwrite }
            }
            val handle: FileSystemDirectoryHandle = showDirectoryPicker(dpo)
            DirectoryHandleWeb(this, null, handle)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (!t.isUserCancel()) t.printError() // the user closing the picker is not an error
            null
        }
    }

    // the open file picker has no access mode; write permission is requested by createWritable when writing
    @OptIn(ExperimentalWebApi::class)
    actual override suspend fun selectExistingFileFromDialog(dialogTitle: String, current: DirectoryHandle?, accessMode: FileAccessMode, useNativeDialog: Boolean): FileHandle? {
        return try {
            val cur = current as? DirectoryHandleWeb
            val picked = when (cur) {
                null -> showOpenFilePicker()
                else -> showOpenFilePicker(unsafeJso<OpenFilePickerOptions> { startIn = cur.handle })
            }
            picked.toList().firstOrNull()?.let { handle ->
                FileHandleWeb(this, parentWithin(cur, handle), handle)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (!t.isUserCancel()) t.printError() // the user closing the picker is not an error
            null
        }
    }

    @OptIn(ExperimentalWebApi::class)
    actual override suspend fun selectNewFileFromDialog(dialogTitle: String, parent: DirectoryHandle): FileHandle? {
        return try {
            val cur = parent as? DirectoryHandleWeb
            val handle: FileSystemFileHandle = when (cur) {
                null -> showSaveFilePicker()
                else -> showSaveFilePicker(unsafeJso<SaveFilePickerOptions> { startIn = cur.handle })
            }
            FileHandleWeb(this, parentWithin(cur, handle), handle)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (!t.isUserCancel()) t.printError() // the user closing the picker is not an error
            null
        }
    }

    /**
     * The user can pick a file in any directory, so [dir] is only used as the parent when the file is inside it.
     * Returns the directory directly containing [file] (building handles for any directories between),
     * or null if [dir] is null or the file is not inside it.
     */
    private suspend fun parentWithin(dir: DirectoryHandleWeb?, file: FileSystemFileHandle): DirectoryHandleWeb? {
        if (dir == null) return null
        // names from dir down to the file; the last name is the file itself
        // toString() is redundant on JS, where the names are already String, but needed on Wasm (JsString)
        @Suppress("REDUNDANT_CALL_OF_CONVERSION_METHOD")
        val names = dir.handle.resolve(file)?.toList()?.map { it.toString() } ?: return null
        var parent: DirectoryHandleWeb = dir
        for (name in names.dropLast(1)) {
            parent = DirectoryHandleWeb(this, parent, parent.handle.getDirectoryHandle(name))
        }
        return parent
    }

    actual override suspend fun listDirectoryContent(dir: DirectoryHandle): List<FileSystemObjectHandle> =
        try {
            when (dir) {
                is DirectoryHandleWeb -> {
                    val list = mutableListOf<FileSystemObjectHandle>()
                    val values = dir.handle.values().asFlow().toList()  //FIXME: iterate without making a list
                    for (v in values) {
                        val o = when (v.kind) {
                            FileSystemHandleKind.file -> FileHandleWeb(this, dir, dir.handle.getFileHandle(v.name))
                            FileSystemHandleKind.directory -> DirectoryHandleWeb(this, dir, dir.handle.getDirectoryHandle(v.name))
                            //  else -> error("Should not happen")
                        }
                        list.add(o)
                    }
                    list
                }

                else -> error("DirectoryHandle is not a DirectoryHandleWeb: ${dir::class.simpleName}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printError()
            emptyList()
        }

    actual override suspend fun createNewFile(parent: DirectoryHandle, name: String): FileHandle? {
        try {
            return when (parent) {
                is DirectoryHandleWeb -> {
                    // create = true makes an empty file if missing and returns an existing file unchanged;
                    // throws TypeMismatchError (caught below) if a directory has that name
                    val newFile = parent.handle.getFileHandle(name, unsafeJso<FileSystemGetFileOptions> { create = true })
                    FileHandleWeb(this, parent, newFile)
                }

                else -> error("DirectoryHandle is not a DirectoryHandleWeb: ${parent::class.simpleName}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printError()
            return null
        }
    }

    actual override suspend fun createNewDirectory(parent: DirectoryHandle, name: String): DirectoryHandle? {
        try {
            return when (parent) {
                is DirectoryHandleWeb -> {
                    // create = true makes the directory if missing and returns an existing directory unchanged;
                    // throws TypeMismatchError (caught below) if a file has that name
                    val newDir = parent.handle.getDirectoryHandle(name, unsafeJso<FileSystemGetDirectoryOptions> { create = true })
                    DirectoryHandleWeb(this, parent, newDir)
                }

                else -> error("DirectoryHandle is not a DirectoryHandleWeb: ${parent::class.simpleName}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printError()
            return null
        }
    }

    actual override suspend fun exists(entry: FileSystemObjectHandle): Boolean {
        return when (entry) {
            // a missing entry rejects with a DOMException, which is not a kotlin.Exception, so catch Throwable
            is FileHandleWeb -> try {
                entry.handle.getFile(); true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }

            // values() alone is lazy and never fails; reading the first entry checks the directory is still there
            is DirectoryHandleWeb -> try {
                entry.handle.values().asFlow().firstOrNull(); true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }

            else -> error("entry is not a FileHandleWeb or a DirectoryHandleWeb: ${entry::class.simpleName}")
        }
    }

    actual override suspend fun readFileContent(file: FileHandle): String? =
        try {
            when (file) {
                is FileHandleWeb -> {
                    file.handle.getFile().text()
                }

                else -> error("FileHandle is not a FileHandleWeb: ${file::class.simpleName}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printError()
            null
        }

    actual override suspend fun readFileBytes(file: FileHandle): ByteArray? =
        try {
            when (file) {
                is FileHandleWeb -> file.handle.getFile().arrayBuffer().toByteArray()
                else -> error("FileHandle is not a FileHandleWeb: ${file::class.simpleName}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printError()
            null
        }

    actual override suspend fun writeFileBytes(file: FileHandle, content: ByteArray) {
        when (file) {
            is FileHandleWeb -> {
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

            else -> error("FileHandle is not a FileHandleWeb: ${file::class.simpleName}")
        }
    }

    actual override suspend fun writeFileContent(file: FileHandle, content: String) {
        when (file) {
            is FileHandleWeb -> {
                val w = file.handle.createWritable()
                try {
                    w.writeText(content)
                    w.close()
                } catch (t: Throwable) {
                    // discard the partly written content, so the file keeps its old content
                    runCatching { w.abort() }
                    throw t
                }
            }

            else -> error("FileHandle is not a FileHandleWeb: ${file::class.simpleName}")
        }
    }

    actual override suspend fun openFileAsZipDirectory(file: FileHandle): DirectoryHandle {
        val handle = (file as? FileHandleWeb)?.handle ?: error("FileHandle is not a FileHandleWeb: ${file::class.simpleName}")
        return ZipFileSystem.open(handle.getFile().arrayBuffer().toByteArray(), file.name)
    }

    /**
     * see [DirectoryHandle.rename]. A file is renamed with `FileSystemHandle.move()` where the browser has it
     * (Chromium); otherwise, and always for a directory, the content is copied to the new name and the old entry
     * is then removed, which is not atomic. Replacing a file writes the content of [entry] into it (the browser
     * swaps in the new content when the write is closed), then removes [entry].
     */
    actual override suspend fun renameEntry(
        parent: DirectoryHandle,
        entry: FileSystemObjectHandle,
        newName: String,
        replace: Boolean,
    ): FileSystemObjectHandle? {
        checkEntryName(entry.name)
        checkEntryName(newName)
        val dir = parent as? DirectoryHandleWeb ?: error("DirectoryHandle is not a DirectoryHandleWeb: ${parent::class.simpleName}")
        dir.checkIsParentOf(entry)
        val source = getEntry(dir, entry.name)
        val existing = if (null == source || newName == entry.name) null else getEntry(dir, newName)
        return when {
            null == source -> null
            newName == entry.name -> source
            null != existing -> {
                check(replace) { "cannot rename '${entry.name}' to '$newName' in '${dir.absolutePath}': an entry with that name exists" }
                check(source is FileHandleWeb && existing is FileHandleWeb) {
                    "cannot rename '${entry.name}' to '$newName' in '${dir.absolutePath}': only a file can replace a file"
                }
                copyFile(source.handle, existing.handle)
                dir.handle.removeEntry(entry.name)
                FileHandleWeb(this, dir, existing.handle)
            }

            source is FileHandleWeb -> {
                if (moveFile(source.handle, newName).not()) {
                    copyFile(source.handle, dir.handle.getFileHandle(newName, unsafeJso<FileSystemGetFileOptions> { create = true }))
                    dir.handle.removeEntry(entry.name)
                }
                FileHandleWeb(this, dir, dir.handle.getFileHandle(newName))
            }

            source is DirectoryHandleWeb -> {
                val target = dir.handle.getDirectoryHandle(newName, unsafeJso<FileSystemGetDirectoryOptions> { create = true })
                copyTree(source.handle, target)
                dir.handle.removeEntry(entry.name, unsafeJso<FileSystemRemoveOptions> { recursive = true })
                DirectoryHandleWeb(this, dir, target)
            }

            else -> null
        }
    }

    /** false if the browser has no `move()`, or does not support it for this file */
    private suspend fun moveFile(file: FileSystemFileHandle, newName: String): Boolean = try {
        file.moveIfSupported(newName)
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        if ("NotSupportedError" == t.jsErrorName()) false else throw t
    }

    private suspend fun copyFile(from: FileSystemFileHandle, to: FileSystemFileHandle) {
        writeFileBytes(FileHandleWeb(this, null, to), from.getFile().arrayBuffer().toByteArray())
    }

    private suspend fun copyTree(from: FileSystemDirectoryHandle, to: FileSystemDirectoryHandle) {
        for (v in from.values().asFlow().toList()) {
            when (v.kind) {
                FileSystemHandleKind.file ->
                    copyFile(from.getFileHandle(v.name), to.getFileHandle(v.name, unsafeJso<FileSystemGetFileOptions> { create = true }))

                FileSystemHandleKind.directory ->
                    copyTree(from.getDirectoryHandle(v.name), to.getDirectoryHandle(v.name, unsafeJso<FileSystemGetDirectoryOptions> { create = true }))
            }
        }
    }

    /** see [DirectoryHandle.delete]; uses `FileSystemDirectoryHandle.removeEntry` */
    actual override suspend fun deleteEntry(parent: DirectoryHandle, entry: FileSystemObjectHandle, recursive: Boolean): Boolean {
        checkEntryName(entry.name)
        val dir = parent as? DirectoryHandleWeb ?: error("DirectoryHandle is not a DirectoryHandleWeb: ${parent::class.simpleName}")
        dir.checkIsParentOf(entry)
        val removeRecursive = recursive
        return try {
            dir.handle.removeEntry(entry.name, unsafeJso<FileSystemRemoveOptions> { this.recursive = removeRecursive })
            true
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if ("NotFoundError" == t.jsErrorName()) false else throw t
        }
    }

    /** `FileSystemHandle.isSameEntry`; false if either is not a browser handle */
    actual override suspend fun isSameEntry(a: FileSystemObjectHandle, b: FileSystemObjectHandle): Boolean {
        val ha = webHandleOf(a)
        val hb = webHandleOf(b)
        return null != ha && null != hb && ha.isSameEntry(hb)
    }

    /** always null: the browser gives no path or other key for an entry; use [isSameEntry] */
    actual override suspend fun canonicalKey(entry: FileSystemObjectHandle): String? = null

    private fun webHandleOf(entry: FileSystemObjectHandle): FileSystemHandle? = when (entry) {
        is DirectoryHandleWeb -> entry.handle
        is FileHandleWeb -> entry.handle
        else -> null
    }

}

/** true if [this] is the AbortError DOMException that a file or directory picker rejects with when the user cancels it */
internal fun Throwable.isUserCancel(): Boolean = "AbortError" == jsErrorName()

/** true if [this] is the error that getFileHandle or getDirectoryHandle rejects with when there is no entry with the given name, or the name is not valid */
internal fun Throwable.isNoSuchEntry(): Boolean = jsErrorName() in setOf("NotFoundError", "TypeError")

/** the `name` of the JS error (for example a DOMException) that [this] is or wraps, or null */
internal expect fun Throwable.jsErrorName(): String?

/** prints [this] with its stack trace where the platform can; on wasm a DOMException has no stack, so only its text is printed */
internal expect fun Throwable.printError()

/** writes [content] as text to the stream */
internal expect suspend fun FileSystemWritableFileStream.writeText(content: String)

/**
 * renames this entry with `FileSystemHandle.move(newName)` (not in the File System standard; Chromium has it for files).
 * Returns false, without doing anything, if the browser has no `move`.
 */
internal expect suspend fun FileSystemHandle.moveIfSupported(newName: String): Boolean
