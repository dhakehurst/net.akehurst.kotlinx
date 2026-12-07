/*
 * Copyright (C) 2019 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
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

println("===============================================")
println("Gradle: ${GradleVersion.current()}")
println("JVM: ${org.gradle.internal.jvm.Jvm.current()} '${org.gradle.internal.jvm.Jvm.current().javaHome}'")
println("===============================================")

// Repositories are declared only here (Secure Development Requirements, DEP-01 / KMP-03).
// Build scripts may not add their own: the build fails if one does.
//
// mavenLocal is for the development "snapshot chain" (plug-ins -> kotlinx -> other libraries -> apps):
// it may supply only net.akehurst.* SNAPSHOT versions, and only while this build's own version is a
// SNAPSHOT. A release build never reads it.
val projectVersion = file("gradle/libs.versions.toml").readLines()
    .firstNotNullOfOrNull { Regex("""^project\s*=\s*"([^"]+)"""").find(it)?.groupValues?.get(1) }
    ?: error("No 'project' version in gradle/libs.versions.toml")
val useMavenLocal = projectVersion.endsWith("-SNAPSHOT")

fun RepositoryHandler.akehurstSnapshotsFromMavenLocal() {
    if (useMavenLocal) {
        mavenLocal {
            content { includeGroupByRegex("net\\.akehurst.+") }
            mavenContent { snapshotsOnly() }
        }
    }
}

pluginManagement {
    repositories {
        // settings-level helpers are not visible inside pluginManagement, so this is repeated
        val projectVersion = file("gradle/libs.versions.toml").readLines()
            .firstNotNullOfOrNull { Regex("""^project\s*=\s*"([^"]+)"""").find(it)?.groupValues?.get(1) }
        if (projectVersion?.endsWith("-SNAPSHOT") == true) {
            mavenLocal {
                content { includeGroupByRegex("net\\.akehurst.+") }
                mavenContent { snapshotsOnly() }
            }
        }
        // net.akehurst SNAPSHOTs come only from Maven local (see gradle/verification-metadata.xml)
        mavenCentral { content { excludeVersionByRegex("net\\.akehurst.*", ".*", ".*-SNAPSHOT") } }
        gradlePluginPortal { content { excludeVersionByRegex("net\\.akehurst.*", ".*", ".*-SNAPSHOT") } }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        akehurstSnapshotsFromMavenLocal()
        // net.akehurst SNAPSHOTs come only from Maven local (see gradle/verification-metadata.xml)
        mavenCentral { content { excludeVersionByRegex("net\\.akehurst.*", ".*", ".*-SNAPSHOT") } }
        gradlePluginPortal { content { excludeVersionByRegex("net\\.akehurst.*", ".*", ".*-SNAPSHOT") } }
        // Gradle distributions for the functional tests of the kotlinx-reflect Gradle plug-in (KMP-13), resolved as
        // gradle:gradle:<version>@zip so that they are locked and verified like other dependencies (DEP-02). Only
        // the group "gradle" comes from here, and nothing else does.
        exclusiveContent {
            forRepository {
                ivy {
                    name = "Gradle distributions"
                    url = uri("https://services.gradle.org/distributions")
                    patternLayout { artifact("[module]-[revision]-bin.[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("gradle") }
        }
        // Tool distributions for the JS and Wasm targets. The Kotlin Gradle plug-in would add these
        // repositories to the project itself; the root build script turns that off
        // (downloadBaseUrl = null), so they are declared here, each for its one module only.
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
}

rootProject.name = file(".").name


fileTree(".") {
    include ("**/build.gradle.kts")
    exclude ("build.gradle.kts") // Exclude the root _build file.
    exclude("**/temp/**")
    exclude(".gradle-build/**")
}.forEach {
    val prj = it.parentFile.name
    println( "including $prj at "+relativePath(it.parent))
    include(prj)
    project(":$prj").projectDir = File(relativePath(it.parent))
}
