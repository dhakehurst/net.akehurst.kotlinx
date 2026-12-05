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


package net.akehurst.kotlinx.secure.storage

import net.akehurst.kotlinx.filesystem.api.FileHandle
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions

private fun localPath(file: FileHandle): Path? = try {
    val p = Paths.get(file.absolutePath)
    if (Files.isRegularFile(p)) p else null
} catch (_: InvalidPathException) {
    null
}

internal actual fun restrictToOwner(file: FileHandle) {
    val path = localPath(file) ?: return
    restrictPathToOwner(path)
}

private fun restrictPathToOwner(path: Path) {
    val posix = Files.getFileAttributeView(path, PosixFileAttributeView::class.java)
    if (null != posix) {
        posix.setPermissions(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE))
    } else {
        // e.g. Windows: take read/write away from everyone, then give it back to the owner
        val f = path.toFile()
        f.setReadable(false, false)
        f.setWritable(false, false)
        f.setExecutable(false, false)
        f.setReadable(true, true)
        f.setWritable(true, true)
    }
}

internal actual fun deleteFromDisk(file: FileHandle): Boolean {
    val path = localPath(file) ?: return false
    return Files.deleteIfExists(path)
}

/**
 * Needs write access to the directory as well as the file. If the process dies between creating the
 * temporary file and the rename, a '.<name>.<random>.tmp' file (owner-only) is left in the directory.
 * A symbolic link is followed, so the file it points to is replaced and the link is kept.
 */
// Any failure removes the temporary file and is rethrown.
@Suppress("TooGenericExceptionCaught")
internal actual fun replaceContentAtomically(file: FileHandle, content: String): Boolean {
    val path = localPath(file)?.toRealPath() ?: return false
    val dir = path.parent ?: return false
    // created owner-only from the start where the file system has POSIX permissions
    val tmp = if ("posix" in dir.fileSystem.supportedFileAttributeViews()) {
        Files.createTempFile(dir, ".${path.fileName}.", ".tmp", PosixFilePermissions.asFileAttribute(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)))
    } else {
        Files.createTempFile(dir, ".${path.fileName}.", ".tmp").also { restrictPathToOwner(it) }
    }
    try {
        FileChannel.open(tmp, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING).use { ch ->
            val buf = java.nio.ByteBuffer.wrap(content.toByteArray(Charsets.UTF_8))
            while (buf.hasRemaining()) ch.write(buf)
            ch.force(true) // on disk before the rename, so the rename never exposes a partly written file
        }
        try {
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING)
        }
        return true
    } catch (t: Throwable) {
        // only still there if writing or the rename failed; keep the original error
        try { Files.deleteIfExists(tmp) } catch (d: Exception) { t.addSuppressed(d) }
        throw t
    }
}
