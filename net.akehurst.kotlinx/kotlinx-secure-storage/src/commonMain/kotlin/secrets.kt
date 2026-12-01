/**
 * Copyright (C) 2026 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update

/**
 * A store that secrets are read from, e.g. an OS keychain, environment variables, a password manager, a vault,
 * or a SecureStorage file. Register implementations in a SecretSourceRegistry.
 */
interface SecretSource {
    val identity: String

    /** the secret stored under 'key', or null if there is none */
    suspend fun read(key: String): String?
}

interface SecretSourceRegistry {
    fun register(source: SecretSource)
    fun getOrNull(identity: String): SecretSource?
}

/** safe to use from several threads at once */
@OptIn(ExperimentalAtomicApi::class)
class SecretSourceRegistryDefault : SecretSourceRegistry {
    companion object {
        val GLOBAL = SecretSourceRegistryDefault()
    }

    // never changed in place: each register swaps in a new map
    private val _source = AtomicReference(emptyMap<String, SecretSource>())

    override fun register(source: SecretSource) {
        _source.update { it + (source.identity to source) }
    }

    override fun getOrNull(identity: String): SecretSource? = _source.load()[identity]
}

/** a SecretSource that holds its secrets in memory, e.g. for tests, or for secrets the user has typed in. Safe to use from several threads at once. */
@OptIn(ExperimentalAtomicApi::class)
class SecretSourceInMemory(
    override val identity: String,
    secrets: Map<String, String> = emptyMap()
) : SecretSource {
    // never changed in place: each set or remove swaps in a new map
    private val _secrets = AtomicReference(secrets.toMap())

    fun set(key: String, value: String) {
        _secrets.update { it + (key to value) }
    }

    fun remove(key: String) {
        _secrets.update { it - key }
    }

    override suspend fun read(key: String): String? = _secrets.load()[key]

    override fun toString(): String = "SecretSourceInMemory($identity)"
}
