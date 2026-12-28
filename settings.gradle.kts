@file:Suppress("UnstableApiUsage")

include(":benchmark")


pluginManagement {
  repositories {
    gradlePluginPortal()
    google()
    mavenCentral()
    maven(url = "https://plugins.gradle.org/m2/")
  }
}
dependencyResolutionManagement {
  repositories {
    google()
    mavenCentral()
    maven(url = "https://plugins.gradle.org/m2/")
  }
}

rootProject.name = "CloudyDemo"
include(":app")
include(":app-android")
include(":cloudy")
include(":cloudy-native")
include(":docs")
include(":docs-examples")

include(":cloudy-shaders")
include(":skills-check")
