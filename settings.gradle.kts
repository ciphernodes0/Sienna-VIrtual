// Sienna Virtual - Settings Configuration
// Includes all modules in the multi-project build

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")  // For VirtualApp/VirtualXposed dependencies if needed
    }
}

rootProject.name = "SiennaVirtual"

include(":app")
include(":virtual-core")
include(":virtual-native")
include(":common")