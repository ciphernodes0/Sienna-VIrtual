// Virtual Core Module - Virtual Engine & Framework Core
// Contains the virtualization engine, hooks, stubs, and VFS

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.sienna.virtual.core"
    compileSdk = rootProject.ext.get("android.compileSdk") as Int
    defaultConfig {
        minSdk = rootProject.ext.get("android.minSdk") as Int
        targetSdk = rootProject.ext.get("android.targetSdk") as Int
        versionCode = rootProject.ext.get("sienna.versionCode") as Int
        versionName = rootProject.ext.get("sienna.version") as String

        // Multi-process stub declarations require specific manifest merging
        manifestPlaceholders = mapOf(
            "hostPackageName" to rootProject.ext.get("android.namespace") as String,
            "maxClones" to "20"
        )
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = rootProject.ext.get("kotlin.jvmTarget") as String
        freeCompilerArgs += listOf(
            "-Xopt-in=kotlin.RequiresOptIn",
            "-Xallow-jvm-ir-dependencies"
        )
    }
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.7.0")
    implementation("androidx.core:core:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:${rootProject.ext.get("kotlinx.coroutines.version")}")
    implementation("androidx.datastore:datastore-preferences:${rootProject.ext.get("androidx.datastore.version")}")
    implementation("com.google.guava:guava:32.1.3-android")
    implementation(project(":common"))
    implementation(project(":virtual-native"))
}