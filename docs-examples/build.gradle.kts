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
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
  id(libs.plugins.kotlin.multiplatform.get().pluginId)
  id(libs.plugins.compose.multiplatform.get().pluginId)
  id(libs.plugins.compose.compiler.get().pluginId)
}

/**
 * Lists every file of `examples/`, so that a new example is one new file. `examples/Name.kt` declares
 * `@Composable fun Name(props: Props)`.
 */
@CacheableTask
abstract class ListExamples : DefaultTask() {
  @get:InputDirectory
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val sources: DirectoryProperty

  @get:OutputDirectory
  abstract val output: DirectoryProperty

  @TaskAction
  fun list() {
    val files = sources.get().asFile.listFiles { file -> file.extension == "kt" }.orEmpty()
    val names = files.sorted().map { file ->
      file.nameWithoutExtension.also { name ->
        require("fun $name(props: Props)" in file.readText()) {
          "examples/$name.kt must declare `@Composable fun $name(props: Props)`"
        }
      }
    }
    output.get().asFile.resolve("ExampleList.kt").writeText(
      buildString {
        appendLine("package examples\n")
        appendLine("import androidx.compose.runtime.Composable")
        appendLine("import stage.Props\n")
        appendLine("internal val exampleList: Map<String, @Composable (Props) -> Unit> = mapOf(")
        for (name in names) appendLine("  \"$name\" to { $name(it) },")
        appendLine(")")
      },
    )
  }
}

val listExamples = tasks.register<ListExamples>("listExamples") {
  sources = layout.projectDirectory.dir("src/wasmJsMain/kotlin/examples")
  output = layout.buildDirectory.dir("generated/examples")
}

kotlin {
  @OptIn(ExperimentalWasmDsl::class)
  wasmJs {
    browser { commonWebpackConfig { outputFileName = "examples.js" } }
    binaries.executable()
  }

  sourceSets {
    commonMain.dependencies { implementation(libs.compose.resources) }
    wasmJsMain {
      kotlin.srcDir(listExamples)
      dependencies {
        implementation(project(":cloudy"))
        implementation(libs.compose.runtime)
        implementation(libs.compose.foundation)
        implementation(libs.compose.ui)
      }
    }
  }
}

compose.resources { packageOfResClass = "stage.resources" }
