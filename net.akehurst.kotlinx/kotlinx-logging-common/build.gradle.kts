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
kotlin {
    sourceSets {
        commonMain {
            dependencies {
                api(project(":kotlinx-logging-api"))
//                implementation(libs.kotlinx.html)
            }
        }
        jvmMain {
            dependencies {
                api(libs.log4j.api) // api so that downstream libs get access
                implementation(libs.log4j.core) // used here, and on the runtime classpath of downstream libs
//                runtimeOnly(libs.log4j.slf4j2.impl)
//                runtimeOnly(libs.log4j.jcl)
//                runtimeOnly(libs.log4j.jul)
//                runtimeOnly(libs.log4j.v12.api)
//                runtimeOnly(libs.jackson.dataformat.yaml)
            }
        }
        webMain {
            dependencies {
                implementation(libs.kotlinx.wrappers.browser)
            }
        }
    }
}
