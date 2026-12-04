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
package net.akehurst.kotlinx.reflect

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.reflect.KCallable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class test_RegistryJvm {

    @Test
    fun registerModule_secondThreadWaitsUntilRegistrationIsComplete() {
        val started = CountDownLatch(1)
        var completed = false
        var runs = 0
        val first = Thread {
            KotlinxReflect.registerModule("test.slow") {
                runs++
                started.countDown()
                Thread.sleep(200)
                completed = true
            }
        }
        first.start()
        assertTrue(started.await(5, TimeUnit.SECONDS))
        // must block until the first registration is complete, and not run it again
        KotlinxReflect.registerModule("test.slow") { runs++ }
        assertTrue(completed)
        assertEquals(1, runs)
        first.join()
    }

    @Test
    fun jvmFunctionsKeepTheirClassName_forAlreadyCompiledCallers() {
        // up to 2.3.x these were in net.akehurst.kotlinx.reflect.ReflectionKt
        val facade = Class.forName("net.akehurst.kotlinx.reflect.ReflectionKt")
        assertNotNull(facade.getMethod("methodLiteral", KCallable::class.java))
        assertNotNull(facade.getMethod("defaultValue"))
        assertNotNull(facade.getMethod("reflect", Any::class.java))
    }
}
