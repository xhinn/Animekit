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
        // JitPack: sumber AAR TDLib siap pakai (tdlibx/td).
        maven { url = uri("https://jitpack.io") }
    }
}
rootProject.name = "Animekit"
include(":app")
