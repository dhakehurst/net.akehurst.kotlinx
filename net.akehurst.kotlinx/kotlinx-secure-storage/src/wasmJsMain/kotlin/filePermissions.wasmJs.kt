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

internal actual fun restrictToOwner(file: FileHandle) {
    // browsers and Node.js handles from kotlinx-filesystem have no file permissions to set
}

internal actual fun deleteFromDisk(file: FileHandle): Boolean = false

// the browser file system API already writes to a swap file and replaces the file on close
internal actual fun replaceContentAtomically(file: FileHandle, content: String): Boolean = false
