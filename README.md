[![Maven Central](https://img.shields.io/maven-central/v/net.akehurst.kotlinx/kotlinx-collections.svg)](https://search.maven.org/artifact/net.akehurst.kotlinx/kotlinx-collections)
![Kotlin Version](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2Fdhakehurst%2Fnet.akehurst.kotlin.compose%2Frefs%2Fheads%2Fmain%2Fnet.akehurst.kotlin.compose%2Fgradle%2Flibs.versions.toml&search=kotlin%20%3D%20%22(%5B%5E%22%5D%2B)%22&replace=%241&label=Kotlin&color=green&link=https%3A%2F%2Fkotlinlang.org%2F)


# net.akehurst.kotlinx

A collection of useful multiplatform extensions to the kotlin stdlib

| Module | What it contains |
|---|---|
| [kotlinx-collections](net.akehurst.kotlinx/kotlinx-collections/README.md) | Ordered sets, managed and derived collections, stacks, queues, binary heaps, lazy and cached maps, graph and tree helpers |
| [kotlinx-filesystem](net.akehurst.kotlinx/kotlinx-filesystem-api/README.md) | File and directory handles on every platform (disk, browser, resources, Korio), file dialogs, zip archives |
| [kotlinx-logging](net.akehurst.kotlinx/kotlinx-logging-api/README.md) | A logging API with console and log4j back ends, and bridges for other logging libraries |
| [kotlinx-reflect](net.akehurst.kotlinx/kotlinx-reflect/README.md) | Multiplatform reflection, with a [Gradle plugin](net.akehurst.kotlinx/kotlinx-reflect-gradle-plugin/README.md) that generates the registrations using KSP |
| [kotlinx-secure-storage](net.akehurst.kotlinx/kotlinx-secure-storage/README.md) | An encrypted key/value file unlocked with a master password, and sources for reading secrets |
| [kotlinx-utils](net.akehurst.kotlinx/kotlinx-utils/README.md) | Globs, managed and derived values, references and reference stores, unique ids, async lazy, a JSON serializer for `Any` |

The libraries are published to Maven Central under the group `net.akehurst.kotlinx`. The multiplatform
ones are built for JVM, JS and Wasm (JS); the macOS target is switched off for now, because it needs
Xcode to build. 

## What the libraries do on your system

None of the libraries makes a network connection, collects usage data or sends anything anywhere.
They act only when your code calls them:

- **kotlinx-filesystem** reads and writes the files and directories your code opens, or that the user
  picks in a file dialog (JVM) or in the browser's file picker (JS and Wasm in the browser).
- **kotlinx-secure-storage** reads and writes the storage file your code names. On the JVM it writes
  that file through a temporary file `.<name>.<random>.tmp` in the same directory, which is then moved
  into place; if the process is killed in between, the temporary file can be left behind. A secret source
  reads secrets only from where your code points it: environment variables (`SecretSourceEnvironment`),
  or, on the JVM, the KeePassXC application running on the same machine, through its local
  browser-integration socket (a Unix domain socket, or a named pipe on Windows), and only after the user
  approves the association in KeePassXC. To find that socket it reads the system property `os.name` and
  the environment variables `TMPDIR`, `XDG_RUNTIME_DIR` or `USERNAME`.
- **kotlinx-logging** writes to the console, or to the logging back end that your application
  configures (for example log4j).
- **kotlinx-reflect** on the JVM reads the system property `kotlinx.reflect.forceRegistry`.

The **kotlinx-reflect Gradle plug-in** changes the build it is applied to. It needs the Kotlin
multiplatform plug-in, and then it:

- creates the `kotlinxReflect` extension and applies the KSP plug-in;
- adds `kotlinx-reflect` to `commonMain` and the `kotlinx-reflect-ksp` processor to the KSP
  configurations of `commonMain` and of the test compilations;
- adds the generated sources to `commonMain`, and registers the task `generateKotlinxReflectTestRegistry`,
  whose generated test registry it adds to `commonTest`;
- sets the `kotlinxReflect.*` options of the KSP tasks;
- makes the compilation, sources jar and other `ksp*` tasks run after `kspCommonMainKotlinMetadata`.

It makes no network connection itself; Gradle downloads the KSP plug-in and the two artefacts like any
other dependency.

## Building

The Gradle build is in `net.akehurst.kotlinx/` and needs JDK 17.

While the version in `gradle/libs.versions.toml` is a SNAPSHOT, the build may use SNAPSHOTs of the
`net.akehurst` plug-ins and libraries from Maven local (for example `exportPublic`, built from the
[plug-ins repository](https://github.com/dhakehurst/net.akehurst.kotlin.gradle.plugin)). CI builds
that SNAPSHOT itself, from the plug-ins branch `inwork-<version>` (2.4.10-SNAPSHOT from `inwork-2.4.10`).

Dependencies are pinned and verified:

- Repositories are declared only in `settings.gradle.kts`; a build script that adds one to a project fails the build.
  (Gradle cannot block `buildscript {}` repositories, so do not add any; whatever they supply is still verified.)
- Versions are in `gradle/libs.versions.toml`.
- The exact resolved versions, including transitive ones, are in the committed `*gradle.lockfile` files.
- The SHA-256 checksum of every downloaded artefact, and the PGP key of each publisher that signs, are in
  `gradle/verification-metadata.xml` and `gradle/verification-keyring.keys`. The build fails if an
  artefact does not match. `net.akehurst` SNAPSHOTs from Maven local are the one exception.
- The npm packages of the JS targets are locked in `kotlin-js-store/yarn.lock`; the build fails if they differ.
  The Wasm test tools come from a lock file inside the (verified) Kotlin Gradle plug-in, which the OSV scan does not read.
  CI uploads the lock files it used, so a deliberate change can be committed from there.

After changing a version in the catalogue or the Gradle version, update the lock files and the verification data in the same change:

```
TASKS="assemble compileTestKotlinJvm compileTestDevelopmentExecutableKotlinJs compileTestDevelopmentExecutableKotlinWasmJs kotlinNodeJsSetup kotlinYarnSetup kotlinWasmNodeJsSetup kotlinWasmYarnSetup kotlinWasmBinaryenSetup dokkaGenerate cyclonedxDirectBom detekt :detekt-rules:test"
./gradlew -I gradle/scripts/ide-sources.init.gradle.kts --refresh-dependencies --write-verification-metadata sha256 resolveAndLockAll --write-locks $TASKS idea
./gradlew :kotlinx-reflect-gradle-plugin:functionalTest -PfunctionalTest.writeVerificationMetadata=sha256
./gradlew -I gradle/scripts/ide-sources.init.gradle.kts --write-verification-metadata sha256,pgp --export-keys $TASKS idea
./gradlew :kotlinx-reflect-gradle-plugin:functionalTest -PfunctionalTest.writeVerificationMetadata=sha256,pgp
python3 gradle/scripts/pin-trusted-keys.py
```

`gradle/scripts/ide-sources.init.gradle.kts` and the `idea` task download what an IDE downloads when it
imports the build with sources. Because the kotlinx-reflect Gradle plug-in uses `java-gradle-plugin`, that
includes the sources of the Groovy jars bundled in Gradle, which Gradle fetches with their module metadata
from its "Gradle Libs" repository (`https://repo.gradle.org`). The build itself never downloads them, so
without the `idea` task their metadata is missing from the file and an IDE import fails verification.
Sources and javadoc jars (`*-sources.jar`, `*-javadoc.jar`) are trusted by a rule in the file without a
checksum: only an IDE uses them, never a build classpath or a published jar. Their module metadata is
verified like every other file.

IntelliJ IDEA also downloads the source zip of the Gradle version itself (`gradle-<version>-src.zip`) from
`https://services.gradle.org/distributions`. The `idea` task resolves it too, so its SHA-256 is recorded.
Gradle does not sign this zip: after a Gradle upgrade, compare the new checksum with the `.sha256` file
that Gradle publishes next to the zip (`gradle-<version>-src.zip.sha256`).

The last step narrows each trusted PGP key to the exact component versions in the file. Without it,
Gradle trusts a key for a whole group, and a new version from that group would be accepted without a
recorded checksum.

Gradle records the Node.js and Binaryen downloads only for the machine that runs it. Add the other
platforms' checksums from the official checksum files (`SHASUMS256.txt` on nodejs.org, and the
`.sha256` files of the Binaryen GitHub release), so that the build also works on macOS, Linux ARM and
Windows.

Check the diff of both files before committing. Never update them only to make an unexplained
verification failure go away. Gradle also creates `gradle/verification-keyring.gpg`; it is ignored, and
only the `.keys` file is committed. The build never contacts a key server (`key-servers enabled="false"`).

The functional tests of the kotlinx-reflect Gradle plug-in (`./gradlew :kotlinx-reflect-gradle-plugin:functionalTest`,
in its `src/functionalTest`, part of `check`) run real Gradle builds with TestKit that apply the plug-in by id
and version, as its README shows, once with the lowest and once with the highest supported Gradle version
(`gradle-lowest` and `gradle-highest` in the catalogue). The plug-in and the libraries it adds are first
published to `.gradle-build/functional-test-repo`, and only that repository may supply the `net.akehurst`
groups. The Gradle distributions are resolved by this build from `services.gradle.org`, so they are locked
and verified like any other dependency. Each test build verifies its own downloads (the Kotlin Gradle plug-in
and the rest, from Maven Central and the Plugin Portal) with a copy of `gradle/verification-metadata.xml` and
the keyring. That is why the regeneration commands above run the functional tests twice:
`-PfunctionalTest.writeVerificationMetadata` makes each test build add the entries it needs to this
repository's files. Gradle cannot fetch the signatures (`.asc`) of the Gradle distributions where
`downloads.gradle.org` is not reachable; there, check that the Gradle entries keep their `trusted-key` lines.

`kotlinx-reflect-integration-test/` (next to this build) is a separate Gradle build that uses the plug-in,
the KSP processor and kotlinx-reflect on every target, from the SNAPSHOTs published to Maven local. CI runs
it in its own job. It is locked and verified like this build, with its own files; after a version change,
regenerate them there with the same steps (without `idea`, `dokkaGenerate`, `cyclonedxDirectBom`, detekt and the functional tests),
and copy the other platforms' Node.js and Binaryen checksums from this build's file.

`./gradlew check` (and `build`) also runs detekt (static analysis and formatting; CI runs it by name) with the configuration in
`config/detekt/detekt.yml`: detekt's defaults, ktlint's formatting rules in the IntelliJ IDEA (Kotlin coding
conventions) style, a few changes to follow the owner's style, and this build's own rules from the `detekt-rules`
project (such as `ConstantFirstComparison`: `null == x`, not `x == null`). The configuration and the rules are the
same as in the Gradle plug-ins repository. Findings that were there when detekt was added are listed in each project's
`detekt-baseline.xml`; a new finding fails the build. `./gradlew detekt --auto-correct` fixes most formatting findings.
CodeQL analyses the JVM code in CI.

## Releasing

Releases are built and published only by the `Release` workflow (`.github/workflows/release.yml`),
which the owner starts by hand from `master`, once the version and every `net.akehurst` dependency in
`gradle/libs.versions.toml` are release versions. The libraries and the kotlinx-reflect Gradle plug-in
are released together, with the same version. The workflow runs the tests, signs every publication with
the key held in the `release` environment, and uploads one deployment of the libraries to the Central
Portal, which is not released until the owner publishes it there. Once the libraries can be downloaded
from Maven Central, the owner approves the next job, which publishes the plug-in to the Gradle Plugin
Portal. The workflow then creates a draft GitHub release; publishing that draft creates the tag
`v<version>`. The SHA-256 checksums of exactly what was published are attested (GitHub build
provenance); check a file with `gh attestation verify <file> --repo dhakehurst/net.akehurst.kotlinx`.
The builds are reproducible: the artefacts record the commit they were built from, not the time, so
rebuilding a release tag with the same JDK (17) gives the same bytes, apart from the signatures. The protection comes from the settings of the `release` environment,
which only the owner changes: the owner as required reviewer, deployment from `master` only, and the
signing key, the Central Portal token and the Plugin Portal key as secrets of that environment.

Between releases, the CI job "Release dry run" runs the same build with a throwaway key (and the
SNAPSHOT version): it publishes everything to `.gradle-build/release-repo` only, checks that every file
is signed and every library has its SBOM, and checks that a second clean build gives the same bytes.

## Security and contributing

See [SECURITY.md](SECURITY.md) for how to report a vulnerability, and [CONTRIBUTING.md](CONTRIBUTING.md)
for contributions (not accepted at the moment) and bug reports. How this repository meets the secure
development requirements it follows is in the [compliance checklist](docs/security/compliance-checklist.md).
