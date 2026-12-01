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

import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class test_SecretSourceThreads_jvm {

    private fun inThreads(n: Int, block: (Int) -> Unit) {
        val start = CountDownLatch(1)
        val threads = (0 until n).map { i -> thread { start.await(); block(i) } }
        start.countDown()
        threads.forEach { it.join() }
    }

    @Test
    fun registry_keeps_every_source_registered_from_many_threads() {
        val reg = SecretSourceRegistryDefault()
        inThreads(16) { t -> repeat(200) { i -> reg.register(SecretSourceInMemory("s-$t-$i")) } }
        for (t in 0 until 16) for (i in 0 until 200) assertNotNull(reg.getOrNull("s-$t-$i"), "s-$t-$i")
    }

    @Test
    fun in_memory_source_keeps_every_secret_set_from_many_threads() = runBlocking {
        val src = SecretSourceInMemory("mem")
        inThreads(16) { t -> repeat(200) { i -> src.set("k-$t-$i", "$t/$i") } }
        for (t in 0 until 16) for (i in 0 until 200) assertEquals("$t/$i", src.read("k-$t-$i"))
    }
}
