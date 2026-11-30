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

import com.github.gmazzo.buildconfig.BuildConfigExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

// Lock the plug-in classpath of this build script too (buildscript-gradle.lockfile).
buildscript {
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    alias(libs.plugins.kotlin) apply false
    alias(libs.plugins.jsPlainObjects) apply false
    alias(libs.plugins.dokka) apply false
    alias(libs.plugins.buildconfig) apply false
    alias(libs.plugins.exportPublic) apply false
    alias(libs.plugins.vanniktech.maven.publish) apply false
}
val kotlin_languageVersion = org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_4
val kotlin_apiVersion = org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_4
val jvmTargetVersion = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17

allprojects {
    // The Kotlin Gradle plug-in adds repositories for the Node.js, Yarn, Binaryen and D8 downloads
    // to the project. Repositories are declared only in settings.gradle.kts (FAIL_ON_PROJECT_REPOS),
    // so turn that off here; the settings declare the same repositories.
    plugins.whenPluginAdded {
        listOf(
            org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec::class.java,
            org.jetbrains.kotlin.gradle.targets.wasm.d8.D8EnvSpec::class.java,
        ).forEach { type -> extensions.findByType(type)?.downloadBaseUrl?.set(null as String?) }

        // The npm packages of the JS and Wasm targets are locked in kotlin-js-store/ (committed).
        // A build whose resolved packages differ from the lock file, or that would create a new
        // lock file, fails instead of updating it silently.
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

    // Every resolved configuration is locked; the lock files (gradle.lockfile) are committed, so
    // the exact versions, including transitive ones, are in the repository and can be scanned
    // (DEP-02, DEP-05 / KMP-05). After changing a version in gradle/libs.versions.toml, run
    // `./gradlew resolveAndLockAll --write-locks` and commit the changed lock files.
    dependencyLocking {
        lockAllConfigurations()
        // A configuration with no lock state fails instead of resolving unlocked.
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

    group = rootProject.name
    version = rootProject.libs.versions.project.get()

    project.layout.buildDirectory = File(rootProject.projectDir, ".gradle-build/${project.name}")

}


fun getProjectProperty(s: String) = project.findProperty(s) as String?

// Gradle plugins, configured and published by their own build files
val gradlePluginModules = setOf("kotlinx-reflect-gradle-plugin")
// JVM-only libraries: published like the others, but not multiplatform (they apply kotlin("jvm") themselves)
val jvmLibraryModules = setOf("kotlinx-reflect-ksp")

subprojects {

    //apply(plugin = "maven-publish")
    apply(plugin = "org.jetbrains.dokka")
    apply(plugin = "com.github.gmazzo.buildconfig")

    if (name !in gradlePluginModules) {
        apply(plugin = "com.vanniktech.maven.publish")
        apply(plugin = "signing")
        if (name !in jvmLibraryModules) {
            apply(plugin = "org.jetbrains.kotlin.multiplatform")
            apply(plugin = "org.jetbrains.kotlin.plugin.js-plain-objects")
            apply(plugin = "net.akehurst.kotlin.gradle.plugin.exportPublic")
        }

        configure<BuildConfigExtension> {
            val now = java.time.Instant.now()
            fun fBbuildStamp(): String = java.time.format.DateTimeFormatter.ISO_DATE_TIME.withZone(java.time.ZoneId.of("UTC")).format(now)
            fun fBuildDate(): String = java.time.format.DateTimeFormatter.ofPattern("yyyy-MMM-dd").withZone(java.time.ZoneId.of("UTC")).format(now)
            fun fBuildTime(): String = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss z").withZone(java.time.ZoneId.of("UTC")).format(now)

            buildConfigField("String", "version", "\"${project.version}\"")
            buildConfigField("String", "buildStamp", "\"${fBbuildStamp()}\"")
            buildConfigField("String", "buildDate", "\"${fBuildDate()}\"")
            buildConfigField("String", "buildTime", "\"${fBuildTime()}\"")
        }

        if (name !in jvmLibraryModules) configure<KotlinMultiplatformExtension> {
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

            // macosArm64() // disabled for now: needs Xcode to build

            applyDefaultHierarchyTemplate()

            sourceSets {
                commonTest {
                    dependencies {
                        api(kotlin("test"))
                        api(kotlin("test-annotations-common"))
                    }
                }
                jvmTest {
                    dependencies {
                        api(kotlin("test-junit5"))
                    }
                }
            }
        }
        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
        val javadocJar: TaskProvider<Jar> by tasks.registering(Jar::class) {
            //dependsOn(dokkaHtml)
            archiveClassifier.set("javadoc")
            //from(dokkaHtml.outputDirectory)
        }
        tasks.named("publish").get().dependsOn("javadocJar")


        configure<SigningExtension> {
            useGpgCmd()
            val publishing = project.properties["publishing"] as PublishingExtension
            sign(publishing.publications)
        }
        val signTasks = tasks.matching { it.name.matches(Regex("sign(.)+")) }.toTypedArray()
        tasks.forEach {
            when {
                it.name.matches(Regex("publish(.)+")) -> {
                    //               println("${it.name}.mustRunAfter(${signTasks.toList()})")
                    it.mustRunAfter(*signTasks)
                }
            }
        }

        configure<com.vanniktech.maven.publish.MavenPublishBaseExtension>{
            signAllPublications()
            publishToMavenCentral(automaticRelease = false)

            coordinates(group as String, project.name, version as String)
            pom {
                name.set("akehurst-kotlinx")
                description.set("Useful Kotlin stuff that is missing from the stdlib, e.g. reflection, logging, native-filesystem-dialogs, etc")
                url.set("https://github.com/dhakehurst/net.akehurst.kotlinx")

                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
                    }
                }
                developers {
                    developer {
                        name.set("Dr. David H. Akehurst")
                        email.set("dr.david.h@akehurst.net")
                        url.set("https://github.com/dhakehurst")
                    }
                }
                scm {
                    url.set("https://github.com/dhakehurst/net.akehurst.kotlinx")
                }
            }
        }

        configure<PublishingExtension> {
            repositories {
                maven {
                    name = "Other"
                    url = uri(providers.gradleProperty("publishTo").orElse("other"))
                    credentials {
                        username = providers.environmentVariable("NEXUS_USER")
                            .orElse(providers.gradleProperty("NEXUS_USER"))
                            .orNull
                        password = providers.environmentVariable("NEXUS_PASS")
                            .orElse(providers.gradleProperty("NEXUS_PASS"))
                            .orNull
                    }
                }
            }
        }

    }


}
