/*
 * Copyright (C) 2023 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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
 *
 */

package net.akehurst.kotlinx.collections

import net.akehurst.kotlinx.collections.CollectionExt.deepClone as extDeepCloneCollection
import net.akehurst.kotlinx.collections.MapExt.deepClone as extDeepCloneMap


/**
 * Clone of original, all key and values of original are in the clone.
 * Modifying the original will not modify the clone.
 * Collections used as Keys or Values are not cloned, modifying them in the clone may modify the originals.
 */
expect fun <K, V> Map<K, V>.clone(): Map<K, V>

@Deprecated(
    "Moved to MapExt (JS export names of top-level functions clash). Import net.akehurst.kotlinx.collections.MapExt.deepClone",
    ReplaceWith("this.deepClone()", "net.akehurst.kotlinx.collections.MapExt.deepClone")
)
fun <K, V> Map<K, V>.deepClone(): Map<K, V> = this.extDeepCloneMap()

@Deprecated(
    "Moved to CollectionExt (JS export names of top-level functions clash). Import net.akehurst.kotlinx.collections.CollectionExt.deepClone",
    ReplaceWith("this.deepClone()", "net.akehurst.kotlinx.collections.CollectionExt.deepClone")
)
fun <E> Collection<E>.deepClone(): Collection<E> = this.extDeepCloneCollection()
