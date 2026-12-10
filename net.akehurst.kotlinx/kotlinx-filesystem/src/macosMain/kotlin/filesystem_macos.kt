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

import net.akehurst.kotlinx.filesystem.api.DirectoryHandle
import net.akehurst.kotlinx.filesystem.api.FileHandle
import net.akehurst.kotlinx.filesystem.api.FileAccessMode
import net.akehurst.kotlinx.filesystem.api.UserFileSystem
import net.akehurst.kotlinx.filesystem.api.FileSystemObjectHandle

actual object UserFileSystemDefault : UserFileSystem {
    //actual var useDispatcher: Boolean = false
    actual override suspend fun getEntry(parent: DirectoryHandle, name: String): FileSystemObjectHandle? = TODO()
    actual override suspend fun exists(entry: FileSystemObjectHandle): Boolean = TODO()
    actual override suspend fun getDirectory(fullPath: String, mode: FileAccessMode): DirectoryHandle? = TODO()
    actual override suspend fun selectDirectoryFromDialog(dialogTitle: String, current: DirectoryHandle?, accessMode: FileAccessMode): DirectoryHandle? = TODO()
    actual override suspend fun selectExistingFileFromDialog(dialogTitle: String, current: DirectoryHandle?, accessMode: FileAccessMode, useNativeDialog: Boolean): FileHandle? = TODO()
    actual override suspend fun selectNewFileFromDialog(dialogTitle: String, parent: DirectoryHandle): FileHandle? = TODO()
    actual override suspend fun listDirectoryContent(dir: DirectoryHandle): List<FileSystemObjectHandle> = TODO()
    actual override suspend fun createNewFile(parent: DirectoryHandle, name: String): FileHandle? = TODO()
    actual override suspend fun createNewDirectory(parent: DirectoryHandle, name: String): DirectoryHandle? = TODO()
    actual override suspend fun readFileContent(file: FileHandle): String? = TODO()
    actual override suspend fun readFileBytes(file: FileHandle): ByteArray? = TODO()
    actual override suspend fun writeFileContent(file: FileHandle, content: String): Unit = TODO()
    actual override suspend fun writeFileBytes(file: FileHandle, content: ByteArray): Unit = TODO()
    actual override suspend fun openFileAsZipDirectory(file: FileHandle): DirectoryHandle = TODO()
    actual override suspend fun renameEntry(
        parent: DirectoryHandle,
        entry: FileSystemObjectHandle,
        newName: String,
        replace: Boolean,
    ): FileSystemObjectHandle? = TODO()
    actual override suspend fun deleteEntry(parent: DirectoryHandle, entry: FileSystemObjectHandle, recursive: Boolean): Boolean = TODO()
    actual override suspend fun isSameEntry(a: FileSystemObjectHandle, b: FileSystemObjectHandle): Boolean = TODO()
    actual override suspend fun canonicalKey(entry: FileSystemObjectHandle): String? = TODO()
}
