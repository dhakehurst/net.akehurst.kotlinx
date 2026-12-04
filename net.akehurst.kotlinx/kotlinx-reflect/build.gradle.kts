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
dependencies {

    commonMainImplementation(project(":kotlinx-collections"))
    jvmMainImplementation(kotlin("reflect"))

    jvmMainImplementation("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
}


//exportPublic {
//    exportPatterns.set(listOf(
//        "net.akehurst.kotlinx.reflect.test.*",
//    ))
//}

// Runs the JVM tests again with the registry backend, so JVM behaves exactly like JS, Wasm and Native
val jvmTestRegistry by tasks.registering(Test::class) {
    description = "Runs JVM tests using only the KotlinxReflect registry (kotlinx.reflect.forceRegistry=true)"
    group = "verification"
    val jvmTest = tasks.named<Test>("jvmTest").get()
    testClassesDirs = jvmTest.testClassesDirs
    classpath = jvmTest.classpath
    useJUnitPlatform()
    systemProperty("kotlinx.reflect.forceRegistry", "true")
}
tasks.named("allTests") { dependsOn(jvmTestRegistry) }
