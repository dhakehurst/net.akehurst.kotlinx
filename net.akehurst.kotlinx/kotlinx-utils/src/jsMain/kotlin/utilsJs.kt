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
package net.akehurst.kotlinx.utils

import org.w3c.dom.Document

inline fun objectJS(init: dynamic.() -> Unit): JsAny {
    val o:dynamic = js("{}")
    init(o)
    return o
}

inline fun <T:JsAny> objectJSTyped(init: T.() -> Unit): T {
    val o:dynamic =  js("{}")
    init(o)
    return o as T
}

fun <T : JsAny> T.setJsAny(key: String, value: JsAny): T {
    val self = this
    js("self[key] = value")
    return self
}

/**
 * Returns the value stored under [key], typed as [V]; there is no runtime check that the value is a [V].
 */
fun <V : JsAny?> JsAny.getJsAny(key: String): V {
    val self = this
    val value = js("self[key]")
    return value
}

fun Document.adoptCss(css: String) {
    // replaceSync applies the CSS straight away and throws if it can't be parsed (it ignores @import rules).
    // Create the sheet at call time. A Kotlin subclass of CSSStyleSheet would be defined when the module loads,
    // which crashes outside a browser (e.g. node), where CSSStyleSheet does not exist.
    val sheet: dynamic = js("new CSSStyleSheet()")
    sheet.replaceSync(css)
    this.asDynamic().adoptedStyleSheets.push(sheet)
}
