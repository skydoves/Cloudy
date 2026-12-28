plugins {
  kotlin("multiplatform") version "2.4.0" apply false
  kotlin("plugin.compose") version "2.4.0" apply false
  id("org.jetbrains.compose") version "1.11.1" apply false
}

val arch = if (System.getProperty("os.arch") == "aarch64") "arm64" else "x64"

subprojects {
  apply(plugin = "org.jetbrains.kotlin.multiplatform")
  apply(plugin = "org.jetbrains.kotlin.plugin.compose")
  apply(plugin = "org.jetbrains.compose")

  extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    jvm("desktop")
    sourceSets.getByName("commonMain").dependencies {
      implementation("org.jetbrains.compose.runtime:runtime:1.11.1")
      implementation("org.jetbrains.compose.foundation:foundation:1.11.1")
      implementation("org.jetbrains.compose.ui:ui:1.11.1")
      implementation("com.github.skydoves:cloudy:${property("cloudyVersion")}")
      if (property("cloudyVersion") != "1.0.0-alpha01") {
        implementation("com.github.skydoves:cloudy-shaders:${property("cloudyVersion")}")
      }
    }
    sourceSets.getByName("desktopTest").dependencies {
      implementation(kotlin("test-junit"))
      implementation("org.jetbrains.compose.desktop:desktop-jvm-macos-$arch:1.11.1")
    }
  }
  tasks.withType<Test>().configureEach {
    ignoreFailures = true
    // A submission that never finishes a frame must not block the others.
    timeout.set(java.time.Duration.ofMinutes(5))
    maxParallelForks = 1
  }
}
