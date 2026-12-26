/*
 * Copyright (C) 2026 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *          http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
@file:Suppress("DEPRECATION")

package net.akehurst.kotlinx.issues.ram

import kotlin.test.*

// no IssueCollectionExt import here, so '+' uses the deprecated top-level forwarder
class test_deprecatedIssueForwarder {

    @Test
    fun issueCollection_plus() {
        val a = IssueHolder<String>()
        a.error("a", null, "e")
        val b = IssueHolder<String>()
        b.warn("b", null, "w")
        val c: IssueHolder<String> = a + b
        assertEquals(2, c.size)
    }
}
