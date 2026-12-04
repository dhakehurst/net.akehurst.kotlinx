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
// KSP processor that generates kotlinx-reflect registrations as Kotlin source.
// Applied for users by the kotlinx-reflect Gradle plugin.
// Publishing is configured by the root build.

plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.ksp.api)

    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}

// CI runs `allTests`, which only Kotlin multiplatform modules have.
tasks.register("allTests") {
    group = "verification"
    dependsOn(tasks.test)
}
