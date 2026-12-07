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

// Tests the kotlinx-reflect Gradle plug-in, KSP processor and library as a user's build would use them, on
// every target. It uses the SNAPSHOTs that the main build (net.akehurst.kotlinx/) published to Maven local:
//   ../net.akehurst.kotlinx/gradlew -p ../net.akehurst.kotlinx publishToMavenLocal
// CI does the same in its "Reflect integration test" job.
//
// As in the main build (DEP-01, KMP-03): repositories are declared only here, every resolved configuration is
// locked (*gradle.lockfile), every download is verified (gradle/verification-metadata.xml), and the npm
// packages are locked (kotlin-js-store/). Maven local may supply only net.akehurst.* SNAPSHOTs.
// The versions (Kotlin, the SNAPSHOT under test) come from the main build's catalogue.

println("===============================================")
println("Gradle: ${GradleVersion.current()}")
println("JVM: ${org.gradle.internal.jvm.Jvm.current()} '${org.gradle.internal.jvm.Jvm.current().javaHome}'")
println("===============================================")

pluginManagement {
    repositories {
        mavenLocal {
            content { includeGroupByRegex("net\\.akehurst.+") }
            mavenContent { snapshotsOnly() }
        }
        // net.akehurst SNAPSHOTs come only from Maven local
        mavenCentral { content { excludeVersionByRegex("net\\.akehurst.*", ".*", ".*-SNAPSHOT") } }
        gradlePluginPortal { content { excludeVersionByRegex("net\\.akehurst.*", ".*", ".*-SNAPSHOT") } }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal {
            content { includeGroupByRegex("net\\.akehurst.+") }
            mavenContent { snapshotsOnly() }
        }
        // net.akehurst SNAPSHOTs come only from Maven local
        mavenCentral { content { excludeVersionByRegex("net\\.akehurst.*", ".*", ".*-SNAPSHOT") } }
        // Tool distributions for the JS and Wasm targets, as in the main build. The root build script stops
        // the Kotlin Gradle plug-in from adding them to the project (downloadBaseUrl = null).
        exclusiveContent {
            forRepository {
                ivy("https://nodejs.org/dist") {
                    name = "Node.js distributions"
                    patternLayout { artifact("v[revision]/[artifact](-v[revision]-[classifier]).[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("org.nodejs", "node") }
        }
        exclusiveContent {
            forRepository {
                ivy("https://github.com/yarnpkg/yarn/releases/download") {
                    name = "Yarn distributions"
                    patternLayout { artifact("v[revision]/[artifact](-v[revision]).[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("com.yarnpkg", "yarn") }
        }
        exclusiveContent {
            forRepository {
                ivy("https://github.com/WebAssembly/binaryen/releases/download") {
                    name = "Binaryen distributions"
                    patternLayout { artifact("version_[revision]/binaryen-version_[revision]-[classifier].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("com.github.webassembly", "binaryen") }
        }
    }
    versionCatalogs {
        create("libs") {
            from(files("../net.akehurst.kotlinx/gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = file(".").name

include("kotlinx-reflect-gradle-plugin-test")
include("kotlinx-reflect-gradle-plugin-test-moduleForReflection")
