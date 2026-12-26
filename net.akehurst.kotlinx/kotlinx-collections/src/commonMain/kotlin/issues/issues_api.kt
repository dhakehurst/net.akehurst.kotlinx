/*
 * Copyright (C) 2018 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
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

package net.akehurst.kotlinx.issues.api

enum class IssueKind { ERROR, WARNING, INFORMATION }

interface Issue<out L> {
    val kind: IssueKind
    val location: L?
    val message: String
    val data: Any?

    /** A stable identifier for this sort of issue, for example "EXP-012", or null if it has none. */
    val code: String? get() = null

    /** A short sentence with the known remedy, or null if there is none. It is separate from [message]. */
    val hint: String? get() = null
}

interface IssueCollection<L:Any> : Collection<Issue<L>> {
    val all: Set<Issue<L>>
    val errors: List<Issue<L>>
    val warnings: List<Issue<L>>
    val informations: List<Issue<L>>
}
