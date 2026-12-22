pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    } 
    plugins {
        val kotlinVersion = "2.2.0"
        val testVersion = "4.0.0" 
        id("org.jetbrains.kotlin.jvm") version kotlinVersion
        id("com.adarshr.test-logger") version testVersion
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
