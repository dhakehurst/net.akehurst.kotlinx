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

import net.akehurst.kotlinx.utils.PublicValueType
import kotlin.jvm.JvmInline

enum class IssueKind { ERROR, WARNING, INFORMATION }

/** A stable identifier for one sort of issue, for example "EXP-012". It stays the same when the message changes. */
@JvmInline
value class IssueCode(override val value: String) : PublicValueType {
    override fun toString(): String = value
}

interface Issue<out L> {
    val kind: IssueKind
    val location: L?

    /** Identifies the sort of issue, or null if it has no code. */
    val code: IssueCode?
    val message: String

    /** A short sentence with the known remedy, or null if there is none. It is separate from [message]. */
    val hint: String?

    /** Any further information about the issue, for programs that process it, or null if there is none. */
    val data: Any?
}

interface IssueCollection<L:Any> : Collection<Issue<L>> {
    val all: Set<Issue<L>>
    val errors: List<Issue<L>>
    val warnings: List<Issue<L>>
    val informations: List<Issue<L>>
}
