/*
 * Designed and developed by 2022 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
import com.skydoves.cloudy.Arch
import com.skydoves.cloudy.Configuration
import com.skydoves.cloudy.activeArch
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest

plugins {
  id(libs.plugins.kotlin.multiplatform.get().pluginId)
  id(libs.plugins.android.kotlin.multiplatform.library.get().pluginId)
  id(libs.plugins.compose.multiplatform.get().pluginId)
  id(libs.plugins.compose.compiler.get().pluginId)
  id(libs.plugins.nexus.plugin.get().pluginId)
}

apply(from = "${rootDir}/scripts/publish-module.gradle.kts")

mavenPublishing {
  val artifactId = "cloudy-shaders"
  project.group = Configuration.artifactGroup
  coordinates(
    artifactId = artifactId,
    version = rootProject.extra.get("libVersion").toString()
  )

  pom {
    name.set(artifactId)
    description.set("Materials for panels over moving backdrops, drawn with Cloudy's shader API.")
  }
}

/** The pictures that every platform has to draw, made by the desktop test. */
val references = layout.projectDirectory.dir("src/materialTest/references")

kotlin {
  explicitApi()

  // Android is not covered yet (KT-78025).
  @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
  abiValidation {
    // Keep opt-in experimental API out of the committed dump so it stays free to change.
    filters {
      exclude {
        annotatedWith.add("com.skydoves.cloudy.ExperimentalMirage")
      }
    }
  }

  // The same targets as :cloudy. An app cannot use the pack from common code if one is missing.
  jvm("desktop") {
    compilerOptions {
      jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
  }

  @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
  wasmJs {
    browser {
      testTask {
        enabled = false // needs a browser with WebGL
      }
    }
  }

  when (activeArch) {
    Arch.ARM, Arch.ALL -> {
      iosArm64()
      iosSimulatorArm64()
    }

    Arch.ARM_SIMULATOR_DEBUG, Arch.X86_64 -> iosSimulatorArm64()
  }

  macosArm64()

  @Suppress("OPT_IN_USAGE")
  applyDefaultHierarchyTemplate()

  android {
    namespace = "com.skydoves.cloudy.shaders"
    compileSdk = Configuration.compileSdk
    minSdk = Configuration.minSdk

    // The same floor for consumers as :cloudy.
    aarMetadata {
      minCompileSdk = 33
    }

    withDeviceTest {
      instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
  }

  sourceSets {
    commonMain.dependencies {
      api(project(":cloudy"))
      implementation(libs.compose.runtime)
      implementation(libs.compose.foundation)
      implementation(libs.compose.ui)
    }

    // The device tests are not part of the commonTest tree, so both source sets compile this folder.
    commonTest {
      kotlin.srcDir("src/materialTest/kotlin")
      dependencies {
        implementation(libs.kotlin.test)
      }
    }

    // The platforms where a test can draw a scene with Skia and read the references.
    val skikoTest = create("skikoTest") { dependsOn(commonTest.get()) }
    getByName("appleTest").dependsOn(skikoTest)
    getByName("desktopTest") {
      dependsOn(skikoTest)
      dependencies {
        implementation(compose.desktop.currentOs)
      }
    }

    getByName("androidDeviceTest") {
      kotlin.srcDir("src/materialTest/kotlin")
      resources.srcDir(references)
      val support = rootProject.file("cloudy/src/deviceTestSupport")
      kotlin.srcDir(support.resolve("kotlin"))
      resources.srcDir(support.resolve("resources"))
      dependencies {
        implementation(libs.androidx.compose.foundation)
        implementation(libs.androidx.compose.ui.test)
        implementation(libs.androidx.compose.ui.test.junit4)
        implementation(libs.androidx.compose.ui.test.manifest)
        implementation(libs.androidx.test.runner)
        implementation(libs.androidx.test.junit)
        implementation(libs.junit4)
      }
    }
  }
}

tasks.withType<Test>().configureEach {
  inputs.dir(references)
  systemProperty("references", references.asFile.path)
  systemProperty("recordReferences", providers.gradleProperty("recordReferences").isPresent)
}

tasks.withType<KotlinNativeTest>().configureEach {
  inputs.dir(references)
  // The simulator passes on the variables with this prefix, without it.
  environment("SIMCTL_CHILD_REFERENCES", references.asFile.path)
  environment("REFERENCES", references.asFile.path)
  failOnNoDiscoveredTests = name.startsWith("ios")
}

// Without this the Compose plugin fails the configuration of the device tests, see :cloudy.
tasks.matching { it.name == "copyAndroidDeviceTestComposeResourcesToAndroidAssets" }.configureEach {
  enabled = false
}
