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
import com.github.gmazzo.buildconfig.BuildConfigExtension
import org.jetbrains.kotlin.gradle.tasks.UsesKotlinJavaToolchain

group = "net.akehurst.kotlin"

// Lock the plug-in classpath of this build script too (buildscript-gradle.lockfile).
buildscript {
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    `java-gradle-plugin`
    `maven-publish`
    signing
    alias(libs.plugins.plugin.publish)
    kotlin("jvm")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

val service = project.extensions.getByType<JavaToolchainService>()
val customLauncher = service.launcherFor {
    languageVersion.set(JavaLanguageVersion.of(17))
}
project.tasks.withType<UsesKotlinJavaToolchain>().configureEach {
    kotlinJavaToolchain.toolchain.use(customLauncher)
}

gradlePlugin {
    website.set("https://github.com/dhakehurst/net.akehurst.kotlinx/tree/master/net.akehurst.kotlinx/kotlinx-reflect-gradle-plugin")
    vcsUrl.set("https://github.com/dhakehurst/net.akehurst.kotlinx")
    plugins {
        create("kotlinx-reflect") {
            id = "net.akehurst.kotlinx.kotlinx-reflect-gradle-plugin"
            implementationClass = "net.akehurst.kotlinx.reflect.gradle.plugin.KotlinxReflectGradlePlugin"
            displayName = project.name
            description = "Generates registrations (using KSP) so that net.akehurst.kotlinx:kotlinx-reflect works on all Kotlin multiplatform targets, including for classes in third-party libraries"
            tags.set(listOf("reflection", "kotlin", "javascript", "wasm", "kotlin-js", "kotlin-multiplatform", "ksp"))
        }
    }
}

configure<BuildConfigExtension> {
    packageName("${project.group}.reflect.gradle.plugin")
    className("KotlinPluginInfo")
    buildConfigField("String", "KOTLIN_PLUGIN_ID", "\"net.akehurst.kotlinx.kotlinx-reflect-gradle-plugin\"")
    buildConfigField("String", "PROJECT_GROUP", "\"${project.group}\"")
    buildConfigField("String", "PROJECT_NAME", "\"${project.name}\"")
    buildConfigField("String", "PROJECT_VERSION", "\"${project.version}\"")
    // group of the kotlinx-reflect runtime and KSP processor libraries
    buildConfigField("String", "LIBRARY_GROUP", "\"${rootProject.group}\"")
}

dependencies {
    // provided by the user's build
    compileOnly(kotlin("gradle-plugin"))
    // applied by this plugin
    implementation(libs.ksp.gradlePlugin)
}

// Functional tests (KMP-13): src/functionalTest runs real builds with Gradle TestKit, once with the lowest and once
// with the highest supported Gradle version (gradle-lowest, gradle-highest in the version catalogue). Each test build
// applies the plug-in as a user would, by id and version, from a repository in this build's output that the plug-in
// and the libraries it adds (kotlinx-reflect and what it depends on, kotlinx-reflect-ksp) are published to first; the
// Kotlin Gradle plug-in and other dependencies of the test builds come from the Plugin Portal and Maven Central. The
// Gradle distributions are resolved here, so they are locked and verified, and each test build verifies its own
// downloads with a copy of gradle/verification-metadata.xml (DEP-02). Part of `check`.
val functionalTest = sourceSets.create("functionalTest")
dependencies {
    "functionalTestImplementation"(kotlin("test-junit5"))
    "functionalTestImplementation"(gradleTestKit())
}
val functionalTestRepo = rootProject.layout.projectDirectory.dir(".gradle-build/functional-test-repo")
val publishedForFunctionalTest = listOf(project.path, ":kotlinx-reflect", ":kotlinx-reflect-ksp", ":kotlinx-collections", ":kotlinx-utils")
    .map { "$it:publishAllPublicationsToFunctionalTestRepository" }
val verificationDir = rootProject.layout.projectDirectory.dir("gradle")
// Set -PfunctionalTest.writeVerificationMetadata=sha256 (or sha256,pgp) to let the test builds add the entries they
// need to gradle/verification-metadata.xml (README, Building).
val writeVerificationMetadata = providers.gradleProperty("functionalTest.writeVerificationMetadata")
val gradleVersions = mapOf(
    "LowestGradle" to libs.versions.gradle.lowest.get(),
    "HighestGradle" to libs.versions.gradle.highest.get(),
)
val functionalTestTasks = gradleVersions.map { (label, gradleVersion) ->
    val distribution = configurations.create("functionalTest${label}Distribution") {
        isCanBeConsumed = false
        isTransitive = false
    }
    dependencies { distribution("gradle:gradle:$gradleVersion@zip") }
    tasks.register<Test>("functionalTest$label") {
        description = "Runs builds that apply the plug-in, with Gradle TestKit and Gradle $gradleVersion."
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        testClassesDirs = functionalTest.output.classesDirs
        classpath = functionalTest.runtimeClasspath
        useJUnitPlatform()
        // A failed test build's output is in the exception message; show it in full in the console (and the CI log).
        testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
        dependsOn(publishedForFunctionalTest)
        // The jars, not the repository: each SNAPSHOT publish gets a new timestamp, but the jars are reproducible,
        // so the tests run again only when the plug-in or a library it adds changes.
        inputs.files(publishedForFunctionalTest.map { it.substringBeforeLast(":") }.map { path ->
            project(path).tasks.withType<AbstractArchiveTask>().matching { !it.name.contains("javadoc", ignoreCase = true) && !it.name.contains("sources", ignoreCase = true) }
        }).withPropertyName("publishedJars")
        inputs.files(distribution).withPropertyName("gradleDistribution")
        inputs.files(verificationDir.file("verification-metadata.xml"), verificationDir.file("verification-keyring.keys"))
            .withPropertyName("verification")
        // A separate TestKit directory per Gradle version, so that the two tasks can run at the same time.
        val testKitDir = layout.buildDirectory.dir("tmp/functionalTest$label/testkit").get().asFile.absolutePath
        val distributionFiles: FileCollection = distribution
        doFirst { systemProperty("functionalTest.gradleDistribution", distributionFiles.singleFile.absolutePath) }
        systemProperty("functionalTest.testKitDir", testKitDir)
        systemProperty("functionalTest.repo", functionalTestRepo.asFile.absolutePath)
        systemProperty("functionalTest.pluginVersion", project.version.toString())
        systemProperty("functionalTest.kotlinVersion", libs.versions.kotlin.get())
        systemProperty("functionalTest.verificationDir", verificationDir.asFile.absolutePath)
        if (writeVerificationMetadata.isPresent) {
            systemProperty("functionalTest.writeVerificationMetadata", writeVerificationMetadata.get())
            outputs.upToDateWhen { false }
            // Gradle writes entries only for what it downloads or checks in this run, so start from an empty TestKit
            // cache; otherwise artefacts that are already cached (for example a BOM) can be left out.
            doFirst { File(testKitDir, "caches").deleteRecursively() }
        }
        shouldRunAfter(tasks.named("test"))
    }
}
val functionalTestTask = tasks.register("functionalTest") {
    description = "Runs the functional tests with the lowest and the highest supported Gradle version."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    dependsOn(functionalTestTasks)
}
tasks.named("check") { dependsOn(functionalTestTask) }

// Published to the Gradle Plugin Portal by the release workflow, signed with the same in-memory key as
// the libraries (KMP-21; plugin-publish signs every publication when the signing plug-in is applied).
// Without the key (a local or CI development build), nothing is signed. If the key is given but empty
// (for example a missing CI secret), signing fails, so nothing is ever published unsigned by mistake.
val signingKey = providers.gradleProperty("signingInMemoryKey")
signing {
    if (signingKey.isPresent) {
        useInMemoryPgpKeys(signingKey.get(), providers.gradleProperty("signingInMemoryKeyPassword").orNull)
    }
    setRequired({ signingKey.isPresent })
}

// Complete POM metadata for the plug-in and its marker (KMP-21, DEP-08), as for the libraries.
publishing {
    // The release workflow publishes here in the same run as to the Plugin Portal, to record the
    // checksums of exactly what was published and attest them.
    repositories {
        maven {
            name = "releaseDir"
            url = uri(rootProject.layout.projectDirectory.dir(".gradle-build/release-repo"))
        }
    }
    publications.withType<MavenPublication>().configureEach {
        pom {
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
}
