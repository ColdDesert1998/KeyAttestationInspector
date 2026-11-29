pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    } plugins {
        val kotlinVersion = "2.2.0" // 在这里统一版本
        id("org.jetbrains.kotlin.jvm") version kotlinVersion
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
include(":keyattestation")

project(":keyattestation").projectDir =
    file("third_party/keyattestation")
rootProject.name = "KeyAttestationInspector"
include(":app")
