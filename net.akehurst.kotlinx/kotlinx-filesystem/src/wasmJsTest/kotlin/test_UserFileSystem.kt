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

import korlibs.io.async.runBlockingNoJs
import net.akehurst.kotlinx.filesystem.api.FileAccessMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class test_UserFileSystem {

    @Test
    fun test_ReadStream() = runTest {
        val file = UserFileSystemDefault.selectExistingFileFromDialog("Select file", null, FileAccessMode.READ_ONLY)

        val content = file?.readContent()

        println(content)
    }

}
