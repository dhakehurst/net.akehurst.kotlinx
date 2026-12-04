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

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * A SecretSource that asks the user, through the application's own UI, and remembers each answer in memory for the life of this source.
 * Works on every platform, including browser apps. In a browser, make the prompt a login form (a username and a password
 * field, on the app's URL) so that a password manager such as KeePassXC-Browser can fill it in.
 * Safe to use from several threads at once; only one prompt is shown at a time.
 */
@OptIn(ExperimentalAtomicApi::class)
class SecretSourcePrompt(
    override val identity: String = "prompt",
    /** asks the user for the secret for "key"; null if they cancel */
    private val prompt: suspend (key: String) -> String?
) : SecretSource {
    /** one prompt at a time, so the user is not asked for the same key twice */
    private val _mutex = Mutex()

    /**
     * the remembered answers, never changed in place. [forget] replaces it with a new empty instance,
     * so an answer to a prompt that was open when [forget] was called is not remembered.
     */
    private val _answers = AtomicReference(Answers())

    private class Answers(val map: Map<String, String> = emptyMap())

    override suspend fun read(key: String): String? = _mutex.withLock {
        val asked = _answers.load()
        asked.map[key] ?: prompt(key)?.also { answer ->
            // only reads change the answers, one at a time (the mutex), so this fails only if forget() was called meanwhile
            _answers.compareAndSet(asked, Answers(asked.map + (key to answer)))
        }
    }

    /** forgets the remembered answers, so the user is asked again */
    fun forget() {
        _answers.store(Answers())
    }

    override fun toString(): String = "SecretSourcePrompt($identity)"
}
