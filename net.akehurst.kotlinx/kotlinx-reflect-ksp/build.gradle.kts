// KSP processor that generates kotlinx-reflect registrations as Kotlin source.
// Applied for users by the kotlinx-reflect Gradle plugin.
// Publishing is configured by the root build.

plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.ksp.api)

    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}

// CI runs `allTests`, which only Kotlin multiplatform modules have.
tasks.register("allTests") {
    group = "verification"
    dependsOn(tasks.test)
}
