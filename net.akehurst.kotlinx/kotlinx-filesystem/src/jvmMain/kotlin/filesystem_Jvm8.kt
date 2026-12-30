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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileAccessMode
import net.akehurst.kotlinx.filesystem.api.FileHandle
import net.akehurst.kotlinx.filesystem.api.FileMetadata
import net.akehurst.kotlinx.filesystem.api.FileReadException
import net.akehurst.kotlinx.filesystem.api.FileSystemObjectHandle
import net.akehurst.kotlinx.filesystem.api.UserFileSystem
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileSystemException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import javax.swing.JFileChooser
import javax.swing.UIManager
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.printStackTrace
import kotlin.time.Instant

data class DirectoryHandleJVM(
    val fileSystem: UserFileSystemDefault,
    override val parent: DirectoryHandleJVM?,
    val handle: File
) : DirectoryHandleAbstract() {

    override val name: String get() = handle.name
    override val absolutePath: String get() = handle.absolutePath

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

data class FileHandleJVM(
    val fileSystem: UserFileSystemDefault,
    override val parent: DirectoryHandleJVM?,
    val handle: File
) : FileHandleAbstract() {

    override val name: String get() = handle.name
    override val absolutePath: String get() = handle.absolutePath

    override suspend fun exists(): Boolean = fileSystem.exists(this)
    override suspend fun readContent(): String? = fileSystem.readFileContent(this)
    override suspend fun readBytes(): ByteArray? = fileSystem.readFileBytes(this)
    override suspend fun writeContent(content: String) = fileSystem.writeFileContent(this, content)
    override suspend fun writeBytes(content: ByteArray) = fileSystem.writeFileBytes(this, content)
    override suspend fun metadata(): FileMetadata = withContext(Dispatchers.IO) {
        when {
            handle.isFile -> FileMetadata(
                size = handle.length(),
                // File.lastModified() is 0 when unknown
                lastModified = handle.lastModified().takeIf { it > 0L }?.let { Instant.fromEpochMilliseconds(it) }
            )
            else -> FileMetadata.UNKNOWN
        }
    }
    override suspend fun openAsZipDirectory(): DirectoryHandle = fileSystem.openFileAsZipDirectory(this)
    override suspend fun isSameEntry(other: FileSystemObjectHandle): Boolean = fileSystem.isSameEntry(this, other)
    override suspend fun canonicalKey(): String? = fileSystem.canonicalKey(this)
}

/** the largest array the common JVMs can allocate */
private const val MAX_BYTE_ARRAY_SIZE = Int.MAX_VALUE - 8L

/**
 * File system access on the JVM. All blocking file I/O runs on [Dispatchers.IO], so these functions can be
 * called from any coroutine, including one on a UI thread. Dialogs run on the AWT event dispatch thread.
 * The switch to [Dispatchers.IO] checks for cancellation, so in a cancelled coroutine (for example in a
 * `finally` block) a write does not run: do clean-up writes inside `withContext(NonCancellable)`.
 */
// The UserFileSystem API reports a failure (a dialog that cannot be shown, a directory that cannot be listed) as null or an
// empty list, not as an exception, except when reading or writing a file. The error is printed so that it is not lost: kotlinx-filesystem does not
// depend on a logging API.
@Suppress("TooGenericExceptionCaught", "PrintStackTrace")
actual object UserFileSystemDefault : UserFileSystem {

    actual override suspend fun getEntry(parent: DirectoryHandle, name: String): FileSystemObjectHandle? {
        return when {
            name.isEmpty() -> parent
            parent is DirectoryHandleJVM -> withContext(Dispatchers.IO) {
                val f = parent.handle.resolve(name)
                when {
                    f.exists().not() -> null
                    f.isDirectory -> DirectoryHandleJVM(parent.fileSystem, parent, f)
                    f.isFile -> FileHandleJVM(parent.fileSystem, parent, f)
                    else -> null // neither a file nor a directory (e.g. FIFO, socket); listDirectoryContent skips these too
                }
            }

            else -> null
        }
    }

    actual override suspend fun getDirectory(fullPath: String, mode: FileAccessMode): DirectoryHandle? {
        val file = File(fullPath)
        return if (withContext(Dispatchers.IO) { file.isDirectory }) {
            DirectoryHandleJVM(this, null, file)
        } else {
            null
        }
    }

    private val isMacOS: Boolean by lazy {
        System.getProperty("os.name")?.lowercase()?.startsWith("mac") ?: false
    }

    /**
     * Shows a modal dialog on the AWT event dispatch thread and suspends (without blocking) until it closes.
     *
     * The dialog is always started from a fresh event (EventQueue.invokeLater), never directly from the caller,
     * even when the caller is already on the event dispatch thread. A modal dialog runs a nested event loop;
     * if that loop ran inside a coroutine dispatcher that itself runs on the event thread (e.g. Compose Desktop's
     * FlushCoroutineDispatcher), the dispatcher would be re-entered and resume the caller's continuation twice,
     * which ends the app with a fatal coroutines error. The result is passed back by resuming the continuation,
     * so the caller continues on its own dispatcher after the dialog has closed.
     *
     * If the calling coroutine is cancelled before the dialog is shown, the dialog is not shown;
     * cancelling while it is open does not close it, and its result is dropped.
     */
    private suspend fun <T> showModalOnEdt(dialog: () -> T): T = suspendCancellableCoroutine { cont ->
        EventQueue.invokeLater {
            if (cont.isActive) {
                cont.resumeWith(runCatching(dialog))
            }
        }
    }

    /**
     * Runs [block] with the platform's system look-and-feel, then restores the look-and-feel the app had before,
     * so the app's own look-and-feel is changed only while the dialog created and shown in [block] is open.
     * Existing components are not updated (no SwingUtilities.updateComponentTreeUI), so they keep their UI delegates.
     */
    private fun <T> withSystemLookAndFeel(block: () -> T): T {
        val previous = UIManager.getLookAndFeel()
        val systemName = UIManager.getSystemLookAndFeelClassName()
        if (previous == null || previous.javaClass.name == systemName) {
            return block()
        }
        try {
            UIManager.setLookAndFeel(systemName)
        } catch (e: Exception) {
            e.printStackTrace()
            return block()
        }
        try {
            return block()
        } finally {
            try {
                UIManager.setLookAndFeel(previous)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * On macOS this uses the native java.awt.FileDialog (with apple.awt.fileDialogForDirectories=true),
     * on all other OSs it uses javax.swing.JFileChooser in DIRECTORIES_ONLY mode,
     * because the AWT FileDialog on Linux (GTK) and Windows cannot select a directory.
     * The dialog is shown on the AWT event dispatch thread, see [showModalOnEdt]; it is safe to call from any
     * coroutine, including one running on the event dispatch thread (e.g. Compose Desktop's rememberCoroutineScope).
     */
    actual override suspend fun selectDirectoryFromDialog(dialogTitle:String, current: DirectoryHandle?, accessMode: FileAccessMode): DirectoryHandle? {
        return try {
            showModalOnEdt {
                if (isMacOS) {
                    chooseDirectoryNative(dialogTitle, current as DirectoryHandleJVM?)
                } else {
                    chooseDirectorySwing(dialogTitle, current as DirectoryHandleJVM?)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    // must be called on the event dispatch thread
    private fun chooseDirectorySwing(dialogTitle:String, current: DirectoryHandleJVM?): DirectoryHandle? = withSystemLookAndFeel {
        val fileChooser = JFileChooser()
        fileChooser.currentDirectory = current?.handle
        fileChooser.isMultiSelectionEnabled = false
        fileChooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        fileChooser.dialogTitle = dialogTitle
        val result = fileChooser.showOpenDialog(null) // 'null' for parent component
        if (result == JFileChooser.APPROVE_OPTION) {
            // the GTK chooser approves with no selected file when the name field is empty; use the folder being shown
            (fileChooser.selectedFile ?: fileChooser.currentDirectory)?.let { selectedDir ->
                val pf: File? = selectedDir.parentFile
                val parent = pf?.let { DirectoryHandleJVM(this, null, pf) }
                DirectoryHandleJVM(this, parent, selectedDir)
            }
        } else {
            null
        }
    }

    // macOS only: apple.awt.fileDialogForDirectories has no effect on other OSs
    // must be called on the event dispatch thread
    private fun chooseDirectoryNative(dialogTitle:String, current: DirectoryHandleJVM?): DirectoryHandle? {
        val parentFrame = Frame(dialogTitle)
        try {
            System.setProperty("apple.awt.fileDialogForDirectories", "true")
            val fd = FileDialog(parentFrame, dialogTitle)
            fd.mode = FileDialog.LOAD
            fd.isMultipleMode = false
            fd.directory = current?.handle?.absolutePath
            fd.isVisible = true
            val selectedFile = fd.file?.let { File(fd.directory + "/" + it) }
            return selectedFile?.let {
                val pf: File? = selectedFile.parentFile
                val parent = pf?.let { DirectoryHandleJVM(this, null, pf) }
                DirectoryHandleJVM(this, parent, it)
            }
        } finally {
            System.clearProperty("apple.awt.fileDialogForDirectories")
            parentFrame.dispose()
        }
    }

    actual override suspend fun selectExistingFileFromDialog(dialogTitle:String, current: DirectoryHandle?, accessMode: FileAccessMode, useNativeDialog: Boolean): FileHandle? {
        return try {
            showModalOnEdt {
                if (useNativeDialog) {
                    chooseFileNative(dialogTitle, current as DirectoryHandleJVM?, FileDialog.LOAD)
                } else {
                    chooseFile(dialogTitle, current as DirectoryHandleJVM?)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    // must be called on the event dispatch thread. save = true shows a Save dialog, where the user can type a new file name
    private fun chooseFile(dialogTitle:String,current: DirectoryHandleJVM?, save: Boolean = false): FileHandle? = withSystemLookAndFeel {
        val fileChooser = JFileChooser()
        fileChooser.currentDirectory = current?.handle
        fileChooser.isMultiSelectionEnabled = false
        fileChooser.fileSelectionMode = JFileChooser.FILES_ONLY
        fileChooser.dialogTitle = dialogTitle
        // 'null' for parent component
        val result = if (save) fileChooser.showSaveDialog(null) else fileChooser.showOpenDialog(null)
        if (result == JFileChooser.APPROVE_OPTION) {
            val selectedFile = fileChooser.selectedFile
            selectedFile?.let {
                val pf: File? = selectedFile.parentFile
                val parent = pf?.let { DirectoryHandleJVM(this, null, pf) }
                FileHandleJVM(this, parent, selectedFile)
            }
        } else {
            null
        }
    }

    // must be called on the event dispatch thread
    private fun chooseFileNative(dialogTitle:String,current: DirectoryHandleJVM?, mode: Int): FileHandle? {
        val parentFrame = Frame(dialogTitle)
        try {
            System.clearProperty("apple.awt.fileDialogForDirectories")
            val fd = FileDialog(parentFrame, dialogTitle)
            fd.mode = mode
            fd.isMultipleMode = false
            fd.directory = current?.handle?.absolutePath
            fd.isVisible = true
            val selectedFile = fd.file?.let { File(fd.directory + "/" + it) }
            return selectedFile?.let {
                val pf: File? = selectedFile.parentFile
                val parent = pf?.let { DirectoryHandleJVM(this, null, pf) }
                FileHandleJVM(this, parent, it)
            }
        } finally {
            parentFrame.dispose()
        }
    }

    actual override suspend fun selectNewFileFromDialog(dialogTitle:String, parent: DirectoryHandle): FileHandle? {
        val file = try {
            showModalOnEdt { chooseFile(dialogTitle, parent as DirectoryHandleJVM, save = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
        return if (null != file) {
            val jFile = (file as FileHandleJVM).handle
            try {
                withContext(Dispatchers.IO) {
                    when {
                        jFile.exists() -> Unit
                        else -> jFile.createNewFile()
                    }
                }
                file
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // for example the directory does not exist or is not writable: an error, as in createNewFile
                t.printStackTrace()
                null
            }
        } else {
            null
        }
    }

    actual override suspend fun listDirectoryContent(dir: DirectoryHandle): List<FileSystemObjectHandle> = withContext(Dispatchers.IO) {
        try {
            when (dir) {
                is DirectoryHandleJVM -> {
                    val dirEntries = dir.handle.toPath().listDirectoryEntries()
                    // skip entries that are neither a directory nor a regular file (e.g. broken symlinks)
                    dirEntries.mapNotNull {
                        when {
                            it.isDirectory() -> DirectoryHandleJVM(this@UserFileSystemDefault, dir, it.toFile())
                            it.isRegularFile() -> FileHandleJVM(this@UserFileSystemDefault, dir, it.toFile())
                            else -> null
                        }
                    }
                }

                else -> error("DirectoryHandle is not a DirectoryHandleJVM: ${dir::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            emptyList()
        }
    }

    actual override suspend fun createNewFile(parent: DirectoryHandle, name: String): FileHandle? = withContext(Dispatchers.IO) {
        try {
            when (parent) {
                is DirectoryHandleJVM -> {
                    val newFile = parent.handle.resolve(name)
                    newFile.createNewFile() // does nothing if something already has that name
                    if (newFile.isFile) FileHandleJVM(this@UserFileSystemDefault, parent, newFile) else null
                }

                else -> error("DirectoryHandle is not a DirectoryHandleJVM: ${parent::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    actual override suspend fun createNewDirectory(parent: DirectoryHandle, name: String): DirectoryHandle? = withContext(Dispatchers.IO) {
        try {
            when (parent) {
                is DirectoryHandleJVM -> {
                    val newDir = parent.handle.resolve(name)
                    newDir.mkdirs() // does nothing if something already has that name
                    if (newDir.isDirectory) DirectoryHandleJVM(this@UserFileSystemDefault, parent, newDir) else null
                }

                else -> error("DirectoryHandle is not a DirectoryHandleJVM: ${parent::class.simpleName}")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    actual override suspend fun exists(entry: FileSystemObjectHandle): Boolean {
        return when (entry) {
            is DirectoryHandleJVM -> withContext(Dispatchers.IO) { entry.handle.exists() }
            is FileHandleJVM -> withContext(Dispatchers.IO) { entry.handle.exists() }
            else -> error("entry is not a FileHandleJVM or a DirectoryHandleJVM: ${entry::class.simpleName}")
        }
    }

    actual override suspend fun readFileContent(file: FileHandle): String? = readFileBytes(file)?.decodeToString()

    actual override suspend fun readFileBytes(file: FileHandle): ByteArray? {
        val handle = (file as? FileHandleJVM)?.handle ?: error("FileHandle is not a FileHandleJVM: ${file::class.simpleName}")
        return withContext(Dispatchers.IO) {
            try {
                readRegularFile(handle.toPath())
            } catch (_: NoSuchFileException) {
                null
            } catch (e: IOException) {
                throw FileReadException(file.absolutePath, e.readFailureReason(), e)
            }
        }
    }

    // Does not ask File.exists() first: that is also false when a directory on the path may not be searched.
    private fun readRegularFile(path: Path): ByteArray {
        val attributes = Files.readAttributes(path, BasicFileAttributes::class.java)
        return when {
            attributes.isRegularFile.not() -> throw IOException("it is not a regular file")
            MAX_BYTE_ARRAY_SIZE < attributes.size() -> throw IOException("the file is too large (${attributes.size()} bytes)")
            else -> Files.readAllBytes(path)
        }
    }

    // the message of an AccessDeniedException is only the path
    private fun IOException.readFailureReason(): String = when (this) {
        is AccessDeniedException -> reason ?: "permission denied"
        is FileSystemException -> reason ?: toString()
        else -> message ?: toString()
    }

    actual override suspend fun writeFileBytes(file: FileHandle, content: ByteArray) {
        when (file) {
            is FileHandleJVM -> withContext(Dispatchers.IO) { file.handle.writeBytes(content) }
            else -> error("FileHandle is not a FileHandleJVM: ${file::class.simpleName}")
        }
    }

    actual override suspend fun writeFileContent(file: FileHandle, content: String) {
        when (file) {
            is FileHandleJVM -> withContext(Dispatchers.IO) { file.handle.writeText(content) }
            else -> error("FileHandle is not a FileHandleJVM: ${file::class.simpleName}")
        }
    }

    actual override suspend fun openFileAsZipDirectory(file: FileHandle): DirectoryHandle {
        val handle = (file as? FileHandleJVM)?.handle ?: error("FileHandle is not a FileHandleJVM: ${file::class.simpleName}")
        return ZipFileSystem.open(withContext(Dispatchers.IO) { handle.readBytes() }, handle.name)
    }

    private fun jvmPathOf(entry: FileSystemObjectHandle): Path = when (entry) {
        is DirectoryHandleJVM -> entry.handle.toPath()
        is FileHandleJVM -> entry.handle.toPath()
        else -> error("entry is not a FileHandleJVM or a DirectoryHandleJVM: ${entry::class.simpleName}")
    }

    private fun handleFor(parent: DirectoryHandleJVM, path: Path): FileSystemObjectHandle? = when {
        Files.isDirectory(path) -> DirectoryHandleJVM(this, parent, path.toFile())
        Files.isRegularFile(path) -> FileHandleJVM(this, parent, path.toFile())
        else -> null
    }

    /**
     * see [DirectoryHandle.rename]. With [replace] an existing file is replaced by an atomic move
     * (`StandardCopyOption.ATOMIC_MOVE`) where the file system supports it, otherwise by
     * `StandardCopyOption.REPLACE_EXISTING`. Without [replace] a plain move is used, which fails if the target exists
     * (an atomic move might replace it).
     */
    actual override suspend fun renameEntry(
        parent: DirectoryHandle,
        entry: FileSystemObjectHandle,
        newName: String,
        replace: Boolean,
    ): FileSystemObjectHandle? {
        checkEntryName(entry.name)
        checkEntryName(newName)
        val dir = parent as? DirectoryHandleJVM ?: error("DirectoryHandle is not a DirectoryHandleJVM: ${parent::class.simpleName}")
        dir.checkIsParentOf(entry)
        return withContext(Dispatchers.IO) {
            val source = dir.handle.toPath().resolve(entry.name)
            val target = dir.handle.toPath().resolve(newName)
            when {
                Files.exists(source, LinkOption.NOFOLLOW_LINKS).not() -> null
                newName == entry.name -> handleFor(dir, source)
                Files.exists(target, LinkOption.NOFOLLOW_LINKS) -> {
                    check(replace) { "cannot rename '${entry.name}' to '$newName' in '${dir.absolutePath}': an entry with that name exists" }
                    check(Files.isDirectory(source).not() && Files.isDirectory(target).not()) {
                        "cannot rename '${entry.name}' to '$newName' in '${dir.absolutePath}': only a file can replace a file"
                    }
                    try {
                        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE)
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
                    }
                    handleFor(dir, target)
                }

                else -> {
                    Files.move(source, target)
                    handleFor(dir, target)
                }
            }
        }
    }

    /**
     * see [DirectoryHandle.delete]. Symbolic links are deleted, never followed, also inside a directory deleted
     * with [recursive].
     */
    actual override suspend fun deleteEntry(parent: DirectoryHandle, entry: FileSystemObjectHandle, recursive: Boolean): Boolean {
        checkEntryName(entry.name)
        val dir = parent as? DirectoryHandleJVM ?: error("DirectoryHandle is not a DirectoryHandleJVM: ${parent::class.simpleName}")
        dir.checkIsParentOf(entry)
        return withContext(Dispatchers.IO) {
            val target = dir.handle.toPath().resolve(entry.name)
            when {
                Files.exists(target, LinkOption.NOFOLLOW_LINKS).not() -> false
                recursive && Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS) -> {
                    deleteTree(target)
                    true
                }

                else -> Files.deleteIfExists(target)
            }
        }
    }

    // walkFileTree does not follow symbolic links by default, so a link is deleted and not what it points to
    private fun deleteTree(root: Path) {
        Files.walkFileTree(root, DeleteVisitor)
    }

    private object DeleteVisitor : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.delete(file)
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            if (null != exc) throw exc
            Files.delete(dir)
            return FileVisitResult.CONTINUE
        }
    }

    /** `Files.isSameFile`, which follows symbolic links; false if either entry does not exist or is not a JVM handle */
    actual override suspend fun isSameEntry(a: FileSystemObjectHandle, b: FileSystemObjectHandle): Boolean {
        val isJvm = { e: FileSystemObjectHandle -> e is DirectoryHandleJVM || e is FileHandleJVM }
        if (isJvm(a).not() || isJvm(b).not()) return false
        val pa = jvmPathOf(a)
        val pb = jvmPathOf(b)
        return withContext(Dispatchers.IO) {
            try {
                Files.exists(pa) && Files.exists(pb) && Files.isSameFile(pa, pb)
            } catch (_: NoSuchFileException) {
                false // deleted while checking
            }
        }
    }

    /** the real path (`Path.toRealPath()`, symbolic links resolved), or null if the entry does not exist */
    actual override suspend fun canonicalKey(entry: FileSystemObjectHandle): String? {
        val path = jvmPathOf(entry)
        return withContext(Dispatchers.IO) {
            try {
                path.toRealPath().toString()
            } catch (_: NoSuchFileException) {
                null
            }
        }
    }

}
