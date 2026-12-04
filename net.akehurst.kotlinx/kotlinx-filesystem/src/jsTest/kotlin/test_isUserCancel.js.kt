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
import web.experimental.ExperimentalWebApi
import web.fs.showDirectoryPicker
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** a picker function that rejects its Promise with a DOMException named [errorName], as the browser's does when the user closes the picker */
private fun rejectingPicker(errorName: String): dynamic = js("(function () { return Promise.reject(new DOMException('test', errorName)); })")

class test_isUserCancel {

    private fun thrown(block: () -> Unit): Throwable = try { block(); error("nothing thrown") } catch (t: Throwable) { t }

    @Test
    fun abortError_is_a_user_cancel() {
        assertTrue(thrown { js("throw new DOMException('The user aborted a request.', 'AbortError')") }.isUserCancel())
    }

    @Test
    fun other_errors_are_not() {
        assertFalse(thrown { js("throw new DOMException('x', 'NotAllowedError')") }.isUserCancel())
        assertFalse(thrown { error("x") }.isUserCancel())
    }

    // A picker rejects its Promise when the user closes it. The error reaches Kotlin through the await of the
    // Promise, not as a plain throw, so check isUserCancel on what that await throws.
    // The browser's picker is replaced by one that rejects at once.
    @OptIn(ExperimentalWebApi::class)
    private suspend fun rejectedPickerError(errorName: String): Throwable {
        val global: dynamic = js("globalThis")
        val original = global.showDirectoryPicker
        global.showDirectoryPicker = rejectingPicker(errorName)
        val thrown = try {
            showDirectoryPicker()
            null
        } catch (t: Throwable) {
            t
        } finally {
            global.showDirectoryPicker = original
        }
        return assertNotNull(thrown, "the rejected Promise was not thrown")
    }

    @Test
    fun rejected_picker_abortError_is_a_user_cancel() = runTest {
        assertTrue(rejectedPickerError("AbortError").isUserCancel())
    }

    @Test
    fun rejected_picker_other_error_is_not() = runTest {
        assertFalse(rejectedPickerError("NotAllowedError").isUserCancel())
    }
}
