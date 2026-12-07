/**
 * Copyright (C) 2019 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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

@file:OptIn(ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import java.io.File

// Lock the plug-in classpath of this build script too (buildscript-gradle.lockfile).
buildscript {
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    alias(libs.plugins.kotlin) apply false
}
val kotlin_languageVersion = org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_4
val kotlin_apiVersion = org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_4
val jvmTargetVersion = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8

allprojects {

    group = rootProject.name
    version = rootProject.libs.versions.project.get()

    project.layout.buildDirectory = File(rootProject.projectDir, ".gradle-build/${project.name}")

    // Every resolved configuration is locked (gradle.lockfile), as in the main build. After a version change in
    // the main build's catalogue, run `./gradlew resolveAndLockAll --write-locks` here too (see README.md).
    dependencyLocking {
        lockAllConfigurations()
        lockMode.set(LockMode.STRICT)
    }
    tasks.register("resolveAndLockAll") {
        description = "Resolves every resolvable configuration, so that --write-locks updates all lock files."
        notCompatibleWithConfigurationCache("Resolves configurations at execution time")
        doFirst {
            require(gradle.startParameter.isWriteDependencyLocks) { "Run with --write-locks" }
        }
        doLast {
            configurations.filter { it.isCanBeResolved }.forEach { it.resolve() }
        }
    }

    // As in the main build: the tool distributions come from the repositories in settings.gradle.kts, and the
    // npm packages are locked in kotlin-js-store/; a build that would change the lock file fails.
    @OptIn(ExperimentalWasmDsl::class)
    plugins.whenPluginAdded {
        listOf(
            org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.d8.D8EnvSpec::class.java,
        ).forEach { type -> extensions.findByType(type)?.downloadBaseUrl?.set(null as String?) }
        listOf(
            org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootEnvSpec::class.java,
        ).forEach { type ->
            extensions.findByType(type)?.apply {
                yarnLockMismatchReport.set(org.jetbrains.kotlin.gradle.targets.js.yarn.YarnLockMismatchReport.FAIL)
                reportNewYarnLock.set(true)
                yarnLockAutoReplace.set(false)
            }
        }
    }

}

subprojects {

    apply(plugin = "org.jetbrains.kotlin.multiplatform")

    configure<KotlinMultiplatformExtension> {
        // No applyDefaultHierarchyTemplate() here: the Kotlin Gradle plug-in applies it itself, later, as in a
        // user's build that follows the plug-in's README, and the plug-in must work with that.
        jvm {
            val main by compilations.getting {
                compileTaskProvider.configure {
                    compilerOptions {
                        languageVersion.set(kotlin_languageVersion)
                        apiVersion.set(kotlin_apiVersion)
                        jvmTarget.set(jvmTargetVersion)
                    }
                }
            }
            val test by compilations.getting {
                compileTaskProvider.configure {
                    compilerOptions {
                        languageVersion.set(kotlin_languageVersion)
                        apiVersion.set(kotlin_apiVersion)
                        jvmTarget.set(jvmTargetVersion)
                    }
                }
            }
        }
        js {
            binaries.library()
            nodejs()
            browser()
            compilerOptions {
                target.set("es2015")
            }
        }
        wasmJs() {
            binaries.library()
            browser()
        }
       // macosArm64()
    }

    dependencies {
        "commonTestImplementation"(kotlin("test"))
        "commonTestImplementation"(kotlin("test-annotations-common"))
        // Kotlin 2.4.10 no longer resolves kotlin.test.Test etc. for JVM with the default JUnit 4; the main build uses JUnit 5 too
        "jvmTestImplementation"(kotlin("test-junit5"))
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

}
