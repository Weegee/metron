// SPDX-License-Identifier: GPL-3.0-or-later
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

val metronVersion = providers.gradleProperty("metron.versionName").get()
val metronVersionCode = providers.gradleProperty("metron.versionCode").get().toInt()
// Semantic Versioning: 0.1.0 -> 100, 1.2.3 -> 10203.
metronVersion.split(".").map(String::toInt).let { (ma, mi, pa) -> ma * 10000 + mi * 100 + pa }.let { expected ->
    require(metronVersionCode == expected) {
        "metron.versionCode is $metronVersionCode, but metron.versionName $metronVersion needs $expected. Change it in gradle.properties."
    }
}

android {
    namespace = "de.wg.metron"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "de.wg.metron"
        minSdk = 34
        targetSdk = 37
        versionName = metronVersion
        versionCode = metronVersionCode
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Google Play's encrypted list of libraries: only Google can read it, and F-Droid refuses an APK with it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    // The release key is never in the repository: CI passes it through the environment.
    // Without it the release APK stays unsigned; -Pmetron.debugSignRelease=true signs it with the debug key
    // for a local smoke test of the shrunk build.
    val releaseKeystore = providers.environmentVariable("METRON_KEYSTORE").orNull
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("METRON_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("METRON_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("METRON_KEY_PASSWORD").orNull
            }
        }
    }
    buildTypes {
        release {
            // The commit would be in the APK; a build outside a normal clone has none and would differ.
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = when {
                releaseKeystore != null -> signingConfigs.getByName("release")
                providers.gradleProperty("metron.debugSignRelease").orNull == "true" -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // The exported schemas, for the migration test; Robolectric sees the assets of the debug build only.
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
    lint {
        abortOnError = true
        warningsAsErrors = false
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.room.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

// Robolectric needs Java 21 or newer for API 37; the build itself stays on JDK 17.
providers.environmentVariable("METRON_TEST_JDK").orNull?.let { jdk ->
    tasks.withType<Test>().configureEach { executable = "$jdk/bin/java" }
}
