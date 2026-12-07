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
package net.akehurst.kotlinx.reflect.gradle.plugin

import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/**
 * Applies the plug-in in multiplatform builds as its README shows, and runs what it generates.
 */
class KotlinxReflectGradlePluginFunctionalTest {

    @TempDir
    lateinit var dir: File

    /** A JVM and JS build with a class in commonMain and one in commonTest, and a test that uses reflection on both. */
    private fun readmeBuild(): TestBuild {
        val build = TestBuild(dir)
        build.file("build.gradle.kts").writeText(
            """
            plugins {
                kotlin("multiplatform") version "${TestBuild.kotlinVersion}"
                id("net.akehurst.kotlinx.kotlinx-reflect-gradle-plugin") version "${TestBuild.pluginVersion}"
            }
            kotlin {
                jvm()
                js { nodejs() }
                sourceSets {
                    commonTest.dependencies { implementation(kotlin("test")) }
                }
            }
            kotlinxReflect {
                forReflectionMain.set(listOf("com.example.model.*"))
                forReflectionTest.set(listOf("com.example.testmodel.*"))
            }
            tasks.withType<Test>().configureEach { useJUnitPlatform() }
            """.trimIndent()
        )
        build.file("src/commonMain/kotlin/com/example/model/Person.kt").writeText(
            """
            package com.example.model

            class Person(val name: String, var age: Int = 0) {
                fun greet(other: String) = "Hello ${'$'}other, I am ${'$'}name"
            }
            """.trimIndent()
        )
        build.file("src/commonTest/kotlin/com/example/testmodel/Pet.kt").writeText(
            """
            package com.example.testmodel

            class Pet(val kind: String)
            """.trimIndent()
        )
        build.file("src/commonTest/kotlin/com/example/ReflectionTest.kt").writeText(
            """
            package com.example

            import com.example.model.Person
            import net.akehurst.kotlinx.reflect.KotlinxReflect
            import net.akehurst.kotlinx.reflect.reflect
            import test_build_commonTest.KotlinxReflectForModule
            import kotlin.test.BeforeTest
            import kotlin.test.Test
            import kotlin.test.assertEquals

            class ReflectionTest {
                @BeforeTest
                fun setup() {
                    // only the generated registrations, as on JS, Wasm and Native
                    KotlinxReflect.forceRegistry = true
                    KotlinxReflectForModule.registerUsedClasses()
                }

                @Test
                fun mainClass() {
                    val p = KotlinxReflect.classForName("com.example.model.Person").reflect().construct("bob", 3) as Person
                    assertEquals(3, p.reflect().getProperty("age"))
                    assertEquals("Hello ann, I am bob", p.reflect().call("greet", "ann"))
                }

                @Test
                fun testOnlyClass() {
                    val pet = KotlinxReflect.classForName("com.example.testmodel.Pet").reflect().construct("cat")
                    assertEquals("cat", pet.reflect().getProperty("kind"))
                }
            }
            """.trimIndent()
        )
        return build
    }

    @Test
    fun readme_usage_registers_main_and_test_classes() {
        val result = readmeBuild().build("jvmTest", "compileTestKotlinJs")
        assertEquals(TaskOutcome.SUCCESS, result.task(":jvmTest")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":compileTestKotlinJs")?.outcome)
        val report = dir.resolve("build/test-results/jvmTest/TEST-com.example.ReflectionTest.xml").readText()
        assertContains(report, """tests="2" skipped="0" failures="0" errors="0"""")
    }

    @Test
    fun needs_the_multiplatform_plugin_not_the_jvm_one() {
        val build = TestBuild(dir)
        build.file("build.gradle.kts").writeText(
            """
            plugins {
                kotlin("jvm") version "${TestBuild.kotlinVersion}"
                id("net.akehurst.kotlinx.kotlinx-reflect-gradle-plugin") version "${TestBuild.pluginVersion}"
            }
            """.trimIndent()
        )
        val result = build.buildAndFail("help")
        assertContains(result.output, "The kotlinx-reflect plugin needs the Kotlin multiplatform plugin ('org.jetbrains.kotlin.multiplatform') to be applied to project ':'")
    }
}
