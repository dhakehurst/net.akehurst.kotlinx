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
