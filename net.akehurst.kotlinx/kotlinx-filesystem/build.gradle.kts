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
plugins {
    alias(libs.plugins.jsPlainObjects)
}
kotlin {
    // browser tests (src/webTest) use the browser's private file system, so run them in headless Chrome
    js {
        browser {
            testTask { useKarma { useChromeHeadless() } }
        }
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            testTask { useKarma { useChromeHeadless() } }
        }
    }

    sourceSets {
        commonMain {
            dependencies {
                api(project(":kotlinx-filesystem-api"))
               implementation(libs.kotlinx.coroutines.core)
                // for VFS/resources filesystem
                implementation(libs.korlibs.korio)
            }
        }
        webMain {
            dependencies {
                implementation(libs.kotlinx.wrappers.js)
                implementation(libs.kotlinx.wrappers.browser)
            }
        }
        jsMain {
            dependencies {
                implementation(libs.kotlinx.wrappers.js)
                implementation(libs.kotlinx.wrappers.browser)
            }
        }
        wasmJsMain {
            dependencies {
                implementation(libs.kotlinx.wrappers.js)
                implementation(libs.kotlinx.wrappers.browser)
            }
        }

        commonTest {
            dependencies {
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }

}
