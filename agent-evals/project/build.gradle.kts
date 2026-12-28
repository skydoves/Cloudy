plugins {
  kotlin("multiplatform") version "2.4.0"
  kotlin("plugin.compose") version "2.4.0"
  id("org.jetbrains.compose") version "1.11.1"
}

kotlin {
  jvm("desktop")

  sourceSets {
    commonMain.dependencies {
      implementation("org.jetbrains.compose.runtime:runtime:1.11.1")
      implementation("org.jetbrains.compose.foundation:foundation:1.11.1")
      implementation("org.jetbrains.compose.ui:ui:1.11.1")
      implementation("com.github.skydoves:cloudy:1.0.0-alpha02")
      implementation("com.github.skydoves:cloudy-shaders:1.0.0-alpha02")
    }
  }
}
