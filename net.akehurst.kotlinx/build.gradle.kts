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

import com.github.gmazzo.buildconfig.BuildConfigExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

// Lock the plug-in classpath of this build script too (buildscript-gradle.lockfile).
buildscript {
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
    dependencies {
        constraints {
            // The CycloneDX plug-in brings in an older Guava; see gradle/libs.versions.toml.
            classpath(libs.guava)
        }
    }
}

plugins {
    alias(libs.plugins.kotlin) apply false
    alias(libs.plugins.jsPlainObjects) apply false
    alias(libs.plugins.dokka) apply false
    alias(libs.plugins.buildconfig) apply false
    alias(libs.plugins.exportPublic) apply false
    alias(libs.plugins.vanniktech.maven.publish) apply false
    alias(libs.plugins.cyclonedx) apply false
    alias(libs.plugins.detekt) apply false
}
val kotlin_languageVersion = org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_4
val kotlin_apiVersion = org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_4
val jvmTargetVersion = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17

// Build information baked into the artefacts is the commit they were built from, never the clock of
// the machine that built them, so that rebuilding a release tag gives byte-identical artefacts
// (KMP-11). Where and when a release was built is recorded by its build provenance attestation.
fun git(vararg args: String): String = try {
    providers.exec {
        commandLine("git", *args)
        environment("TZ", "UTC")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
} catch (e: Exception) {
    "" // no git, for example a build from a source archive
}
// Public declarations that the exportPublic plug-in cannot export to JavaScript. They stay usable
// from Kotlin; listing them here tells exportPublic not to try, so it does not warn (KMP-10).
// A new public declaration that cannot be exported fails the build until it is changed or added here.
val notExportableToJs = listOf(
    // constructors with parameters that cannot be exported
    "net.akehurst.kotlinx.collections.DerivedCollection",
    "net.akehurst.kotlinx.collections.DerivedList",
    "net.akehurst.kotlinx.collections.DerivedOrderedSet",
    "net.akehurst.kotlinx.collections.DerivedSet",
    "net.akehurst.kotlinx.collections.ManagedCollection",
    "net.akehurst.kotlinx.collections.ManagedList",
    "net.akehurst.kotlinx.collections.ManagedOrderedSet",
    "net.akehurst.kotlinx.collections.ManagedSet",
    "net.akehurst.kotlinx.reflect.ParameterType",
    "net.akehurst.kotlinx.utils.ManagedDerived",
    "net.akehurst.kotlinx.utils.ManagedMutableDerived",
    "net.akehurst.kotlinx.utils.ManagedReference",
    "net.akehurst.kotlinx.utils.ManagedResolvableReference",
    "net.akehurst.kotlinx.utils.ManagedValue",
    // methods that cannot be exported
    "net.akehurst.kotlinx.collections.LazyMapNotNull",
    "net.akehurst.kotlinx.collections.LazyMutableMapNotNull",
    "net.akehurst.kotlinx.reflect.KotlinxReflect",
    "net.akehurst.kotlinx.utils.Builder.Companion",
    "net.akehurst.kotlinx.utils.HierarchicalReferenceStoreExt",
    "net.akehurst.kotlinx.utils.ReferenceStoreExt",
    // overloads inherited from AbstractList (listIterator, add, addAll); @JsName is not allowed on overrides
    "net.akehurst.kotlinx.collections.ListSeparatedArrayList",
    "net.akehurst.kotlinx.collections.ManagedReferenceList",
    "net.akehurst.kotlinx.collections.MutableListSeparatedArrayList",
    // overloaded operators: + with one element and + with a collection
    "net.akehurst.kotlinx.collections.BagExt",
    "net.akehurst.kotlinx.collections.OrderedSetExt",
    // inline functions
    "net.akehurst.kotlinx.collections.emptyListSeparated",
    "net.akehurst.kotlinx.collections.listSeparatedOf",
    "net.akehurst.kotlinx.collections.mutableListSeparated",
    "net.akehurst.kotlinx.collections.mutableMapNonNullOf",
    "net.akehurst.kotlinx.collections.toSeparatedList",
    "net.akehurst.kotlinx.collections.transitiveClosure",
    "net.akehurst.kotlinx.utils.cast",
    "net.akehurst.kotlinx.utils.objectJS",
    "net.akehurst.kotlinx.utils.objectJSTyped",
    // a parameter, receiver or return type that cannot be exported
    "net.akehurst.kotlinx.reflect.isSuspend",
    "net.akehurst.kotlinx.reflect.proxyFor",
    "net.akehurst.kotlinx.reflect.reflect",
    "net.akehurst.kotlinx.utils.referenceEquals",
    "net.akehurst.kotlinx.utils.referenceHashCode",
    // secondary constructors without @JsName (JS export allows only one constructor per class)
    "net.akehurst.kotlinx.collections.BagImpl.<init>",
    "net.akehurst.kotlinx.collections.MapIntTo.<init>",
    "net.akehurst.kotlinx.collections.MutableBagImpl.<init>",
    "net.akehurst.kotlinx.collections.MutableOrderedSetImpl.<init>",
    "net.akehurst.kotlinx.collections.OrderedSetImpl.<init>",
    "net.akehurst.kotlinx.collections.Stack.<init>",
    "net.akehurst.kotlinx.filesystem.FileSystemFromVfs.<init>",
    "net.akehurst.kotlinx.utils.ReferenceImmutable.<init>",
    // extension properties (JS export cannot export them)
    "net.akehurst.kotlinx.collections.CollectionExt.mutable",
    "net.akehurst.kotlinx.collections.ListExt.mutable",
    "net.akehurst.kotlinx.collections.SetExt.mutable",
    "net.akehurst.kotlinx.utils.DerivedExt.mutable",
    "net.akehurst.kotlinx.utils.ReferenceExt.mutable",
    "net.akehurst.kotlinx.utils.ReferenceExt.mutableOrNull",
    "net.akehurst.kotlinx.utils.ValueExt.mutable",
)

val gitCommit = git("rev-parse", "HEAD").ifEmpty { "unknown" }
val gitCommitTime = git("log", "-1", "--format=%cd", "--date=format-local:%Y-%m-%dT%H:%M:%SZ").ifEmpty { "unknown" }

allprojects {
    // Compiler warnings fail the build (KMP-10). A warning that is accepted is suppressed where it
    // occurs, with the reason next to it.
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors.set(true)
    }

    // Reproducible archives (KMP-11): no file times, and a fixed file order.
    tasks.withType<AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }

    // Every jar (classes, sources, javadoc) carries the licence and notice files (DEP-08). All of them,
    // including the Kotlin sources jars and the Dokka javadoc jars, are org.gradle.jvm.tasks.Jar tasks. A
    // from(dir) { include(...); into("META-INF") } child spec did not reach the sources and javadoc jars;
    // the jar's own metaInf spec with the two files does.
    tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
        metaInf {
            from(rootProject.layout.projectDirectory.file("../LICENSE.txt"))
            from(rootProject.layout.projectDirectory.file("../NOTICE.txt"))
        }
    }

    // The Kotlin Gradle plug-in adds repositories for the Node.js, Yarn, Binaryen and D8 downloads
    // to the project. Repositories are declared only in settings.gradle.kts (FAIL_ON_PROJECT_REPOS),
    // so turn that off here; the settings declare the same repositories.
    // The Wasm Node.js, Yarn, Binaryen and D8 settings are marked experimental (ExperimentalWasmDsl).
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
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

    // The Kotlin Gradle plug-in resolves BouncyCastle 1.84 in kotlinBouncyCastleConfiguration (build-time only, for its
    // PGP helper tasks). Raise all four modules together to the version in gradle/libs.versions.toml, which fixes
    // the advisories of 1.84. The configuration is created after the Kotlin plug-in is applied, so this is lazy.
    configurations.named { "kotlinBouncyCastleConfiguration" == it }.configureEach {
        listOf(
            rootProject.libs.bouncycastle.bcpg,
            rootProject.libs.bouncycastle.bcpkix,
            rootProject.libs.bouncycastle.bcprov,
            rootProject.libs.bouncycastle.bcutil,
        ).forEach { dependencyConstraints.add(project.dependencies.constraints.create(it.get())) }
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

// This build's own detekt rules (KMP-14): a JVM project used only by detekt here, not published.
val detektRulesModule = "detekt-rules"

subprojects {
    // Static analysis (KMP-14): detekt runs as part of `check`, with the committed configuration
    // config/detekt/detekt.yml on top of detekt's defaults (the same as in the Gradle plug-ins repository).
    // Findings that were there when detekt was added are in each project's detekt-baseline.xml; any new
    // finding fails the build. To accept a finding on purpose, suppress it in the code with a comment
    // saying why, rather than adding it to the baseline. `./gradlew detektBaseline` rewrites the baselines.
    listOf("org.jetbrains.kotlin.multiplatform", "org.jetbrains.kotlin.jvm").forEach { kotlinPluginId ->
        pluginManager.withPlugin(kotlinPluginId) {
            apply(plugin = "dev.detekt")
            configure<dev.detekt.gradle.extensions.DetektExtension> {
                buildUponDefaultConfig.set(true)
                config.setFrom(rootProject.layout.projectDirectory.file("config/detekt/detekt.yml"))
                baseline.set(layout.projectDirectory.file("detekt-baseline.xml"))
                parallel.set(true)
                // The `detekt` task (the one `check` runs) analyses src/main and src/test by default, which a
                // multiplatform project does not have: give it every source set (commonMain, jvmTest, ...).
                if ("org.jetbrains.kotlin.multiplatform" == kotlinPluginId) source.setFrom(layout.projectDirectory.dir("src"))
            }
            dependencies {
                // Formatting rules (ktlint) and this build's own rules (detekt-rules).
                "detektPlugins"(rootProject.libs.detekt.ktlint)
                if (project.name != detektRulesModule) "detektPlugins"(project(":$detektRulesModule"))
            }
            // Generated sources (BuildConfig) are not analysed.
            tasks.withType<dev.detekt.gradle.Detekt>().configureEach { exclude { it.file.startsWith(layout.buildDirectory.get().asFile) } }
        }
    }
}

// Gradle plugins, configured and published by their own build files
val gradlePluginModules = setOf("kotlinx-reflect-gradle-plugin")
// JVM-only libraries: published like the others, but not multiplatform (they apply kotlin("jvm") themselves)
val jvmLibraryModules = setOf("kotlinx-reflect-ksp")

// The libraries and the Gradle plug-in: everything below is for the published projects, not for detekt-rules.
configure(subprojects.filter { it.name != detektRulesModule }) {

    // Software bill of materials (DEP-09, KMP-08): `cyclonedxDirectBom` writes
    // build/reports/cyclonedx-direct/bom.{json,xml} for each published module, listing what the module
    // brings to a user at runtime on every target. It is published with each library, signed, with the
    // classifier "cyclonedx". The libraries declare no npm dependencies, so there are none to list.
    // The Gradle plug-in goes only to the Plugin Portal, which does not take an SBOM: its JSON SBOM is
    // attached to the GitHub release instead, by the Release workflow (as in the Gradle plug-ins repository).
    apply(plugin = "org.cyclonedx.bom")
    tasks.withType<org.cyclonedx.gradle.CyclonedxDirectTask>().configureEach {
        includeConfigs.set(
            listOf("jvmRuntimeClasspath", "jsRuntimeClasspath", "wasmJsRuntimeClasspath", "runtimeClasspath")
        )
        projectType.set(org.cyclonedx.model.Component.Type.LIBRARY)
        failOnUnresolvedDependencies.set(true) // never publish an SBOM with components missing
        // Manufacturer (creator) of the libraries, as metadata.manufacturer (DEP-09). Plug-in 3.6.1 has no
        // setting for suppliers: they are added below.
        organizationalEntity.set(org.cyclonedx.model.OrganizationalEntity().apply {
            name = "Dr. David H. Akehurst"
            urls = listOf("https://github.com/dhakehurst/net.akehurst.kotlinx")
        })
        // Reproducible SBOM (KMP-11): no random serial number, no CI run reference, and the commit time
        // in place of the time the SBOM was written. The release attestation records the CI run.
        includeBomSerialNumber.set(false)
        includeBuildSystem.set(false)
        // Supplier of every component (DEP-09, A1 KMP-08). The plug-in leaves it empty. It is taken from the
        // <organization> of the component's POM (or of its parent POMs, as Maven inherits it). Most POMs name
        // none: then, and for this build's own modules, it comes from gradle/sbom-suppliers.properties, by
        // Maven group. The supplier of the module itself is also set as metadata.supplier. A component with
        // neither fails the build, so that no SBOM is published with a supplier missing.
        val supplierFile = rootProject.layout.projectDirectory.file("gradle/sbom-suppliers.properties")
        inputs.file(supplierFile).withPropertyName("sbomSuppliers")
        doLast {
            val entries = java.util.Properties().apply { supplierFile.asFile.reader(Charsets.UTF_8).use { load(it) } }
            val suppliers = entries.stringPropertyNames().associateWith { key ->
                val parts = entries.getProperty(key).split("|")
                check(2 == parts.size) { "Supplier of '$key' in ${supplierFile.asFile} is not '<name>|<URL>'" }
                org.cyclonedx.model.OrganizationalEntity().apply { name = parts[0].trim(); urls = listOf(parts[1].trim()) }
            }
            fun supplierOf(group: String?): org.cyclonedx.model.OrganizationalEntity {
                val key = suppliers.keys.filter { group == it || group?.startsWith("$it.") == true }.maxByOrNull { it.length }
                return checkNotNull(key?.let { suppliers[it] }) {
                    "No supplier for Maven group '$group', neither in its POM nor in ${supplierFile.asFile}: add one there"
                }
            }
            // The <organization> of a POM, or of its parent POMs. The POMs are resolved from the same repositories,
            // with the same dependency verification, as the dependencies themselves.
            val pomOrganizations = mutableMapOf<String, org.cyclonedx.model.OrganizationalEntity?>()
            fun pomOrganization(group: String, name: String, version: String): org.cyclonedx.model.OrganizationalEntity? =
                pomOrganizations.getOrPut("$group:$name:$version") {
                    val pom = configurations.detachedConfiguration(dependencies.create("$group:$name:$version@pom"))
                        .apply { isTransitive = false }.resolve().single()
                    val project = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
                        .newDocumentBuilder().parse(pom).documentElement
                    fun org.w3c.dom.Element.child(tag: String) =
                        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<org.w3c.dom.Element>()
                            .firstOrNull { tag == it.tagName }
                    val organization = project.child("organization")
                    val orgName = organization?.child("name")?.textContent?.trim().orEmpty()
                    if (orgName.isNotEmpty()) {
                        org.cyclonedx.model.OrganizationalEntity().apply {
                            this.name = orgName
                            urls = listOfNotNull(organization?.child("url")?.textContent?.trim()?.takeIf { it.isNotEmpty() })
                        }
                    } else {
                        project.child("parent")?.let { parent ->
                            val parentGroup = parent.child("groupId")?.textContent?.trim()
                            val parentName = parent.child("artifactId")?.textContent?.trim()
                            val parentVersion = parent.child("version")?.textContent?.trim()
                            if (null == parentGroup || null == parentName || null == parentVersion) null
                            else pomOrganization(parentGroup, parentName, parentVersion)
                        }
                    }
                }
            fun supplierOf(component: org.cyclonedx.model.Component): org.cyclonedx.model.OrganizationalEntity =
                // this build's own modules are project dependencies: they have no POM to read yet
                if (component.purl.contains("project_path=")) supplierOf(component.group)
                else pomOrganization(component.group, component.name, component.version) ?: supplierOf(component.group)
            val json = jsonOutput.get().asFile
            val bom = org.cyclonedx.parsers.JsonParser().parse(json)
            bom.metadata.supplier = supplierOf(bom.metadata.component.group)
            bom.metadata.component.supplier = bom.metadata.supplier
            bom.components.orEmpty().forEach { it.supplier = supplierOf(it) }
            val schema = schemaVersion.get() // the version the plug-in wrote
            json.writeText(org.cyclonedx.generators.BomGeneratorFactory.createJson(schema, bom).toJsonString())
            xmlOutput.get().asFile.writeText(org.cyclonedx.generators.BomGeneratorFactory.createXml(schema, bom).toXmlString())
        }
        val sbomTime = gitCommitTime
        if (sbomTime != "unknown") doLast {
            // Fails if the plug-in's output format changes, rather than silently losing reproducibility.
            fun java.io.File.replaceOnce(regex: Regex, replacement: String) {
                val text = readText()
                check(regex.containsMatchIn(text)) { "No SBOM timestamp found in $this" }
                writeText(text.replaceFirst(regex, replacement))
            }
            jsonOutput.get().asFile.replaceOnce(Regex(""""timestamp"\s*:\s*"[^"]*""""), "\"timestamp\" : \"$sbomTime\"")
            xmlOutput.get().asFile.replaceOnce(Regex("<timestamp>[^<]*</timestamp>"), "<timestamp>$sbomTime</timestamp>")
        }
    }
    plugins.withId("maven-publish") {
        val bomTask = tasks.named<org.cyclonedx.gradle.CyclonedxDirectTask>("cyclonedxDirectBom")
        configure<PublishingExtension> {
            // the library's main publication: multiplatform root or plain JVM (vanniktech)
            publications.withType<MavenPublication>()
                .matching { it.name in setOf("kotlinMultiplatform", "maven") }
                .configureEach {
                    artifact(bomTask.flatMap { it.jsonOutput }) { classifier = "cyclonedx"; extension = "json"; builtBy(bomTask) }
                    artifact(bomTask.flatMap { it.xmlOutput }) { classifier = "cyclonedx"; extension = "xml"; builtBy(bomTask) }
                }
        }
    }

    //apply(plugin = "maven-publish")
    apply(plugin = "org.jetbrains.dokka")
    apply(plugin = "com.github.gmazzo.buildconfig")

    if (name !in gradlePluginModules) {
        apply(plugin = "com.vanniktech.maven.publish")
        if (name !in jvmLibraryModules) {
            apply(plugin = "org.jetbrains.kotlin.multiplatform")
            apply(plugin = "org.jetbrains.kotlin.plugin.js-plain-objects")
            apply(plugin = "net.akehurst.kotlin.gradle.plugin.exportPublic")
            configure<net.akehurst.kotlin.gradle.plugin.exportPublic.ExportPublicGradlePluginExtension> {
                excludePatterns.set(notExportableToJs)
            }
        }

        configure<BuildConfigExtension> {
            buildConfigField("String", "version", "\"${project.version}\"")
            buildConfigField("String", "gitCommit", "\"$gitCommit\"")
            buildConfigField("String", "gitCommitTime", "\"$gitCommitTime\"")
        }

        if (name !in jvmLibraryModules) configure<KotlinMultiplatformExtension> {
            // for all targets
            compilerOptions {
                languageVersion.set(kotlin_languageVersion)
                apiVersion.set(kotlin_apiVersion)
                freeCompilerArgs.add("-Xexpect-actual-classes") // expect/actual classes are Beta, KT-61573
            }
            jvm {
                compilerOptions {
                    jvmTarget.set(jvmTargetVersion)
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

            @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
            wasmJs() {
                binaries.library()
                browser()
            }

            // macosArm64() // disabled for now: needs Xcode to build

            applyDefaultHierarchyTemplate()

            sourceSets {
                commonTest {
                    dependencies {
                        implementation(kotlin("test"))
                        implementation(kotlin("test-annotations-common"))
                    }
                }
                jvmTest {
                    dependencies {
                        implementation(kotlin("test-junit5"))
                    }
                }
                // JS and wasm source sets (js*, wasmJs*, web*) use JS interop throughout
                matching { it.name.startsWith("js") || it.name.startsWith("wasmJs") || it.name.startsWith("web") }.configureEach {
                    languageSettings.optIn("kotlin.js.ExperimentalWasmJsInterop")
                    // tests declare @JsExport classes to check the JS export
                    if (name.endsWith("Test")) languageSettings.optIn("kotlin.js.ExperimentalJsExport")
                }
            }
        }
        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
        // vanniktech publishes a javadoc jar filled by Dokka (the Dokka plugin is applied above),
        // and signs every publication. CI gives the key as the Gradle properties
        // signingInMemoryKey / signingInMemoryKeyPassword (env ORG_GRADLE_PROJECT_signingInMemoryKey...).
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
                // The release workflow publishes here in the same run as to Maven Central, to record
                // the checksums of exactly what was published and attest them.
                maven {
                    name = "releaseDir"
                    url = uri(rootProject.layout.projectDirectory.dir(".gradle-build/release-repo"))
                }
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

// The functional tests of the kotlinx-reflect Gradle plug-in (KMP-13, see its build file) apply it in real builds.
// The plug-in and the libraries that it adds to a user's build are first published to this repository in the build
// output, which is emptied before each publish, so that it holds only the current SNAPSHOT.
val functionalTestRepo = layout.projectDirectory.dir(".gradle-build/functional-test-repo")
val cleanFunctionalTestRepo = tasks.register<Delete>("cleanFunctionalTestRepo") { delete(functionalTestRepo) }
subprojects {
    plugins.withId("maven-publish") {
        configure<PublishingExtension> {
            repositories {
                maven {
                    name = "functionalTest"
                    url = uri(functionalTestRepo)
                }
            }
        }
        tasks.withType<PublishToMavenRepository>().matching { it.name.endsWith("ToFunctionalTestRepository") }.configureEach {
            dependsOn(cleanFunctionalTestRepo)
        }
    }
}
