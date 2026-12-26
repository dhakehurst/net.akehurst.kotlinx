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

    /**
     * The JVM limits a class to 65535 constant pool entries and a method to 64 KB. The commonMain registrations here are over
     * the first limit if they are all in one class. Those of `Large` (90 default parameters, so 91 constructor registrations)
     * are over the second one if they are all in one function; it is in commonTest, for the code generated per test target.
     */
    @Test
    fun registrations_too_large_for_one_class_or_one_method_are_split() {
        val build = TestBuild(dir)
        build.file("build.gradle.kts").writeText(
            """
            plugins {
                kotlin("multiplatform") version "${TestBuild.kotlinVersion}"
                id("net.akehurst.kotlinx.kotlinx-reflect-gradle-plugin") version "${TestBuild.pluginVersion}"
            }
            kotlin {
                jvm()
                js { nodejs() } // KSP only processes commonMain in a build with more than one target
                sourceSets {
                    commonTest.dependencies { implementation(kotlin("test")) }
                }
            }
            kotlinxReflect {
                forReflectionMain.set(listOf("m.*"))
                forReflectionTest.set(listOf("t.*"))
            }
            tasks.withType<Test>().configureEach { useJUnitPlatform() }
            """.trimIndent()
        )
        val properties = (1..100).joinToString("\n") { "val p$it = $it" }
        build.file("src/commonMain/kotlin/m/Many.kt")
            .writeText("package m\n" + (1..120).joinToString("\n") { "class C$it {\n$properties\n}" })
        build.file("src/commonTest/kotlin/t/Large.kt")
            .writeText("package t\nclass Large(" + (1..90).joinToString(", ") { "val p$it: Long = $it" } + ")")
        build.file("src/commonTest/kotlin/LargeTest.kt").writeText(
            """
            import net.akehurst.kotlinx.reflect.KotlinxReflect
            import net.akehurst.kotlinx.reflect.reflect
            import test_build_commonTest.KotlinxReflectForModule
            import kotlin.test.Test
            import kotlin.test.assertEquals

            class LargeTest {
                @Test
                fun all_registered() {
                    KotlinxReflect.forceRegistry = true
                    KotlinxReflectForModule.registerUsedClasses()
                    for (i in 1..120) {
                        val rc = KotlinxReflect.registeredClass(KotlinxReflect.classForName("m.C${'$'}i"))!!
                        assertEquals((1..100).map { "p${'$'}it" }.toSet(), rc.properties.keys)
                    }
                    val large = KotlinxReflect.classForName("t.Large")
                    assertEquals((0..90).toList(), KotlinxReflect.registeredClass(large)!!.constructors.map { it.arity })
                    val obj = large.reflect().construct(*Array(89) { -1L })
                    assertEquals(-1L, obj.reflect().getProperty("p89"))
                    assertEquals(90L, obj.reflect().getProperty("p90"))
                }
            }
            """.trimIndent()
        )
        val result = build.build("jvmTest")
        assertEquals(TaskOutcome.SUCCESS, result.task(":jvmTest")?.outcome)
        val report = dir.resolve("build/test-results/jvmTest/TEST-LargeTest.xml").readText()
        assertContains(report, """tests="1" skipped="0" failures="0" errors="0"""")
    }

    /**
     * In an incremental run, KSP only gives a processor the changed files, and those that a changed output depends on. Classes
     * in sub-packages (reached by '**') are only found in those files, so all files have to be processed again after any change.
     */
    @Test
    fun incremental_build_keeps_classes_of_unchanged_files() {
        val build = TestBuild(dir)
        build.file("build.gradle.kts").writeText(
            """
            plugins {
                kotlin("multiplatform") version "${TestBuild.kotlinVersion}"
                id("net.akehurst.kotlinx.kotlinx-reflect-gradle-plugin") version "${TestBuild.pluginVersion}"
            }
            kotlin {
                jvm()
                js { nodejs() } // KSP only processes commonMain in a build with more than one target
            }
            kotlinxReflect {
                forReflectionMain.set(listOf("m.**"))
                forReflectionTest.set(listOf("t.**"))
            }
            """.trimIndent()
        )

        fun source(sourceSet: String, pkg: String, cls: String) = build.file("src/$sourceSet/kotlin/$cls.kt").also { it.writeText("package $pkg\nclass $cls\n") }
        val mainEdited = source("commonMain", "m", "MainEdited")
        source("commonMain", "m.sub", "MainUnchanged")
        val mainDeleted = source("commonMain", "m.sub", "MainDeleted")
        val testEdited = source("commonTest", "t", "TestEdited")
        source("commonTest", "t.sub", "TestUnchanged")

        /** The classes registered by the code generated into [kspDir], after a build. */
        fun registered(kspDir: String): Set<String> = dir.resolve("build/generated/ksp/$kspDir").walk()
            .filter { it.isFile }
            .flatMap { file -> Regex("""registerClass\("([^"]+)"""").findAll(file.readText()).map { it.groupValues[1] } }
            .toSet()

        fun assertRegisteredAfterBuild(main: Set<String>, test: Set<String>) {
            build.build("kspTestKotlinJvm") // runs KSP for commonMain first
            assertEquals(main, registered("metadata/commonMain"))
            assertEquals(test, registered("jvm/jvmTest"))
        }

        val main = setOf("m.MainEdited", "m.sub.MainUnchanged", "m.sub.MainDeleted")
        val test = setOf("t.TestEdited", "t.sub.TestUnchanged")
        assertRegisteredAfterBuild(main, test)

        mainEdited.appendText("// edited\n")
        testEdited.appendText("// edited\n")
        assertRegisteredAfterBuild(main, test)

        source("commonMain", "m.sub", "MainAdded")
        assertRegisteredAfterBuild(main + "m.sub.MainAdded", test)

        mainDeleted.delete()
        assertRegisteredAfterBuild(main + "m.sub.MainAdded" - "m.sub.MainDeleted", test)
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
