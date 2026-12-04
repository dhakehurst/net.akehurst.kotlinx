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
kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(project(":kotlinx-filesystem-api"))

                implementation(libs.cryptography.core)
                implementation(libs.cryptography.provider.optimal)
            }
        }

        jvmMain {
            dependencies {
                // Windows Credential Manager (SecretSourceWindowsCredentialManager)
                implementation(libs.jna.platform)
                // KeePassXC browser-integration protocol (SecretSourceKeePassXC): NaCl crypto_box
                implementation(libs.lazysodium.java)
            }
        }

        commonTest {
            dependencies {
                implementation(libs.kotlinx.coroutines.test)
                implementation(project(":kotlinx-filesystem"))
                implementation(project(":kotlinx-utils"))
            }
        }
    }
}
