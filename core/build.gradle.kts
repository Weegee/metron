// SPDX-License-Identifier: GPL-3.0-or-later
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    jvmToolchain(17)
}
dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
tasks.test {
    useJUnit()
    // tools/probe.sh passes a dump from the phone to LiveDumpTest; empty means skip.
    systemProperty("metron.liveDump", System.getProperty("metron.liveDump") ?: "")
}
