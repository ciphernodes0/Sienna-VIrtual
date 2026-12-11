// Virtual Native Module - C/C++ PLT Hooking & File Redirection
// Builds native libraries for file system virtualization and framework hooking

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sienna.virtual.native"
    compileSdk = rootProject.ext.get("android.compileSdk") as Int
    defaultConfig {
        minSdk = rootProject.ext.get("android.minSdk") as Int
        targetSdk = rootProject.ext.get("android.targetSdk") as Int
        versionCode = rootProject.ext.get("sienna.versionCode") as Int
        versionName = rootProject.ext.get("sienna.version") as String

        externalNativeBuild {
            cmake {
                cppFlags.addAll(
                    "-std=c++17",
                    "-frtti",
                    "-fexceptions",
                    "-DANDROID_STL=c++_shared",
                    "-Wall",
                    "-Wextra",
                    "-Wno-unused-parameter",
                )
                arguments.add("-DANDROID_ARM_NEON=TRUE")
                abiFilters.addAll("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = rootProject.ext.get("kotlin.jvmTarget") as String
    }
    externalNativeBuild {
        cmake {
            path("src/main/cpp/CMakeLists.txt")
            version = rootProject.ext.get("android.cmakeVersion") as String
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.7.0")
    implementation(project(":common"))
}