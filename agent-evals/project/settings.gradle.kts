pluginManagement {
  repositories {
    gradlePluginPortal()
    google()
    mavenCentral()
  }
}
dependencyResolutionManagement {
  repositories {
    maven(url = uri(providers.gradleProperty("cloudyRepo").get()))
    google()
    mavenCentral()
  }
}
rootProject.name = "shared-ui"
