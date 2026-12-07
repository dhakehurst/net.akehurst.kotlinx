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

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.io.File
import java.io.RandomAccessFile

/**
 * A Gradle build in [dir] that gets the plug-in under test, and the libraries it adds, from the repository they were published to
 * by the functionalTest task. It runs with the Gradle distribution that the functionalTest task resolved, and it verifies its own
 * downloads with a copy of this repository's gradle/verification-metadata.xml and keyring (DEP-02).
 */
class TestBuild(val dir: File) {

    companion object {
        val repo: String = System.getProperty("functionalTest.repo")
        val pluginVersion: String = System.getProperty("functionalTest.pluginVersion")
        val kotlinVersion: String = System.getProperty("functionalTest.kotlinVersion")
        private val gradleDistribution = File(System.getProperty("functionalTest.gradleDistribution"))
        private val testKitDir = File(System.getProperty("functionalTest.testKitDir"))
        private val verificationDir = File(System.getProperty("functionalTest.verificationDir"))
        private val writeVerificationMetadata: String? = System.getProperty("functionalTest.writeVerificationMetadata")

        // The plug-in is in group net.akehurst.kotlin, its marker in net.akehurst.kotlinx.<plugin id>, and the libraries in
        // net.akehurst.kotlinx. They are SNAPSHOTs that this build has just published, so they have no checksum: the main
        // gradle/verification-metadata.xml trusts net.akehurst SNAPSHOTs, and only the functional-test repository can supply them.
        private const val OWN_GROUP = "net.akehurst"
        private const val VERIFICATION_FILES_LOCK = "verification.functionalTest.lock"

        /** The entries that a test build writes for the SNAPSHOTs under test: they are not kept. */
        private val OWN_SNAPSHOT_COMPONENTS =
            Regex("""\n\s*<component group="\Q$OWN_GROUP\E[^"]*" name="[^"]*" version="[^"]*-SNAPSHOT">.*?</component>""", RegexOption.DOT_MATCHES_ALL)
    }

    init {
        val localRepo = """maven { url = uri("${File(repo).toURI()}") }"""
        file("settings.gradle.kts").writeText(
            """
            pluginManagement {
                repositories {
                    exclusiveContent {
                        forRepository { $localRepo }
                        filter { includeGroupAndSubgroups("$OWN_GROUP") }
                    }
                    // before the Plugin Portal, whose Kotlin plug-in marker POMs differ from those on Maven Central
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositories {
                    exclusiveContent {
                        forRepository { $localRepo }
                        filter { includeGroupAndSubgroups("$OWN_GROUP") }
                    }
                    mavenCentral()
                }
            }
            rootProject.name = "test-build"
            """.trimIndent()
        )
        // keeps the memory of the test build and its Kotlin daemon small
        file("gradle.properties").writeText("org.gradle.jvmargs=-Xmx1g\nkotlin.daemon.jvmargs=-Xmx1g\n")
    }

    fun file(path: String): File = dir.resolve(path).also { it.parentFile.mkdirs() }

    /** Copies the verification files into the test build. */
    private fun copyVerificationFilesIn() {
        verificationDir.resolve("verification-metadata.xml").copyTo(file("gradle/verification-metadata.xml"), overwrite = true)
        verificationDir.resolve("verification-keyring.keys").copyTo(file("gradle/verification-keyring.keys"), overwrite = true)
    }

    /** Copies the verification files that the test build has written back into this repository, without entries for the SNAPSHOTs under test. */
    private fun copyVerificationFilesOut() {
        val metadata = file("gradle/verification-metadata.xml").readText()
        verificationDir.resolve("verification-metadata.xml").writeText(metadata.replace(OWN_SNAPSHOT_COMPONENTS, ""))
        // Only when the test build added a key: Gradle versions differ in how they order and encode the file, and a rewrite
        // without a new key would only add noise to the diff.
        val keyring = verificationDir.resolve("verification-keyring.keys")
        val written = file("gradle/verification-keyring.keys")
        if (!keyIds(keyring).containsAll(keyIds(written))) {
            written.copyTo(keyring, overwrite = true)
        }
    }

    /** The ids of the keys in an exported keyring, from its "pub" lines. */
    private fun keyIds(keyring: File): Set<String> =
        keyring.readLines().filter { it.startsWith("pub ") }.map { it.trim() }.toSet()

    private fun runner(args: Array<out String>): GradleRunner {
        val write = writeVerificationMetadata?.let {
            if (it.contains("pgp")) arrayOf("--write-verification-metadata", it, "--export-keys") else arrayOf("--write-verification-metadata", it)
        } ?: emptyArray()
        return GradleRunner.create()
            .withGradleDistribution(gradleDistribution.toURI())
            .withTestKitDir(testKitDir)
            .withProjectDir(dir)
            .withArguments(*args, *write, "--stacktrace")
            .forwardOutput()
    }

    private fun run(args: Array<out String>, action: (GradleRunner) -> BuildResult): BuildResult {
        if (null == writeVerificationMetadata) {
            copyVerificationFilesIn()
            return action(runner(args))
        }
        // Test builds that write the verification files run one at a time, across all test tasks.
        RandomAccessFile(verificationDir.resolveSibling(".gradle-build").resolve(VERIFICATION_FILES_LOCK).also { it.parentFile.mkdirs() }, "rw").use { lockFile ->
            lockFile.channel.lock().use {
                copyVerificationFilesIn()
                try {
                    return action(runner(args))
                } finally {
                    copyVerificationFilesOut()
                }
            }
        }
    }

    fun build(vararg args: String): BuildResult = run(args) { it.build() }

    fun buildAndFail(vararg args: String): BuildResult = run(args) { it.buildAndFail() }
}
