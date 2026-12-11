// Common Module - Shared Models & Utilities
// Shared data classes used across all modules

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.24"
}

android {
    namespace = "com.sienna.virtual.common"
    compileSdk = rootProject.ext.get("android.compileSdk") as Int
    defaultConfig {
        minSdk = rootProject.ext.get("android.minSdk") as Int
        targetSdk = rootProject.ext.get("android.targetSdk") as Int
        versionCode = rootProject.ext.get("sienna.versionCode") as Int
        versionName = rootProject.ext.get("sienna.version") as String
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = rootProject.ext.get("kotlin.jvmTarget") as String
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:${rootProject.ext.get("kotlinx.coroutines.version")}")
    implementation("androidx.datastore:datastore-preferences:${rootProject.ext.get("androidx.datastore.version")}")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
}