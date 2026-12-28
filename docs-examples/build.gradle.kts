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

/**
 * Turns the Kotlin code of the pages into source files, so that a page with code that does not compile
 * fails the build. A word after `kotlin` in a code block changes that:
 *
 * - `signature`: declarations of the library without their bodies. They must be in its source.
 * - `gradle`: a build script. Not checked.
 * - `old`: code for an earlier version. Not checked.
 */
@CacheableTask
abstract class PageSnippets : DefaultTask() {
  @get:InputDirectory
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val pages: DirectoryProperty

  @get:InputDirectory
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val library: DirectoryProperty

  @get:OutputDirectory
  abstract val output: DirectoryProperty

  @TaskAction
  fun write() {
    val root = pages.get().asFile
    val target = output.get().asFile.apply {
      deleteRecursively()
      mkdirs()
    }
    val source = library.get().asFile.walk().filter { it.extension == "kt" }
      .joinToString("\n") { plain(it.readText()) }
      .replace("=IgnoreState", "={}") // An empty lambda with a stable identity
    val missing = mutableListOf<String>()
    for (page in root.walk().filter { it.extension == "md" }) {
      val path = page.relativeTo(root).invariantSeparatorsPath.removeSuffix(".md")
      val text = page.readText().replace("\r\n", "\n")
      val blocks = Regex("(?ms)^```kotlin(.*?)\n(.*?)^```$").findAll(text).toList()
      check(blocks.size == FENCE.findAll(text).count()) {
        "${page.name}: start each block of Kotlin code with ```kotlin and end it with ```, without spaces around them"
      }
      for (match in blocks) {
        val (kind, code) = match.destructured
        val line = text.take(match.range.first).count { it == '\n' } + 1
        val place = "${page.name}:$line"
        when (kind.trim()) {
          "" -> {
            val name = path.replace(Regex("\\W"), "_") + "_line_" + line
            target.resolve("$name.kt").writeText(file(path, name, place, code))
          }

          "signature" -> for (declaration in declarations(code, place)) {
            // What follows must not go on with the declaration: `Sk` is not `Sky`, and `Sky` is not `Sky?`.
            val whole = Regex(Regex.escape(declaration) + "(?<!\\w(?=\\w))(?![?<.:])")
            if (!whole.containsMatchIn(source)) missing += "$place: the library has no `$declaration`"
          }

          "gradle", "old" -> Unit
          else -> error("$place: unknown kind of code `$kind`")
        }
      }
    }
    check(missing.isEmpty()) { missing.joinToString("\n") }
  }

  private fun file(path: String, name: String, place: String, code: String): String {
    val section = path.substringBefore('/')
    val imports = IMPORTS + listOf("snippets.$section").filter { section in listOf("effects", "shaders") }
    val declares = Regex("^(@|(private |const )*(fun|class|object|interface) |val \\w+ by shaderFunction)")
    return buildString {
      appendLine("// $place")
      appendLine("package pages.${path.replace(Regex("[^\\w/]"), "_").replace('/', '.')}\n")
      for (import in imports) appendLine("import $import.*")
      appendLine()
      if (declares.containsMatchIn(code)) {
        append(code)
      } else {
        appendLine("@Composable\nfun $name() {\n$code}")
      }
    }
  }

  /** Each declaration of [code] on one line, without the braces of a body. */
  private fun declarations(code: String, place: String): List<String> {
    val found = mutableListOf<String>()
    var open = ""
    for (line in code.replace(COMMENT, "").lines()) {
      open += "$line\n"
      if (open.count { it == '(' } > open.count { it == ')' }) continue
      found += plain(open).trimEnd('{', '}')
      open = ""
    }
    check(open.isBlank()) { "$place: a declaration has no closing parenthesis" }
    return found.filter { it.isNotEmpty() }
  }

  /** [code] without comments, annotations and the spaces that do not separate two words. */
  private fun plain(code: String): String = code
    .replace(COMMENT, "")
    .replace(Regex("(?m)^\\s*@\\w+"), "")
    .replace("public ", "")
    .replace(Regex("(?<=\\w)\\s+(?=\\w)"), " ")
    .replace(Regex("(?<!\\w)\\s+|\\s+(?!\\w)"), "")
    .replace(",)", ")")

  private companion object {
    val FENCE = Regex("(?im)^[ \\t>*+\\d.-]*(`{3,}|~{3,})[ \\t]*(kotlin|kts?)\\b")
    val COMMENT = Regex("(?s)/\\*.*?\\*/|//[^\n]*")
    val IMPORTS = listOf(
      "androidx.compose.animation.core",
      "androidx.compose.foundation",
      "androidx.compose.foundation.gestures",
      "androidx.compose.foundation.layout",
      "androidx.compose.foundation.lazy.grid",
      "androidx.compose.foundation.shape",
      "androidx.compose.material3",
      "androidx.compose.runtime",
      "androidx.compose.ui",
      "androidx.compose.ui.draw",
      "androidx.compose.ui.geometry",
      "androidx.compose.ui.graphics",
      "androidx.compose.ui.input.pointer",
      "androidx.compose.ui.platform",
      "androidx.compose.ui.text.style",
      "androidx.compose.ui.unit",
      "com.skydoves.cloudy",
      "com.skydoves.cloudy.edsl",
      "com.skydoves.cloudy.shaders",
      "snippets",
    )
  }
}

val pageSnippets = tasks.register<PageSnippets>("pageSnippets") {
  pages = rootProject.layout.projectDirectory.dir("website/content")
  library = project(":cloudy").layout.projectDirectory.dir("src/commonMain/kotlin")
  output = layout.buildDirectory.dir("generated/snippets")
}

/** The pictures of the pages, which a test draws with the code of the page. */
val pictures = rootProject.layout.projectDirectory.dir("website/public/pictures")

kotlin {
  jvm("desktop")

  @OptIn(ExperimentalWasmDsl::class)
  wasmJs {
    browser {
      commonWebpackConfig { outputFileName = "examples.js" }
      // The tests are the code of the pages, which only has to compile.
      testTask { enabled = false }
    }
    binaries.executable()
    compilations.configureEach {
      // The pages and the examples must not teach what the library has deprecated.
      compileTaskProvider.configure {
        compilerOptions.freeCompilerArgs.add("-Xwarning-level=DEPRECATION:error")
      }
    }
  }

  sourceSets {
    commonMain.dependencies {
      implementation(libs.compose.runtime)
      implementation(libs.compose.resources)
    }
    wasmJsMain {
      kotlin.srcDir(listExamples)
      dependencies {
        implementation(project(":cloudy"))
        implementation(project(":cloudy-shaders"))
        implementation(libs.compose.foundation)
        implementation(libs.compose.ui)
      }
    }
    wasmJsTest {
      kotlin.srcDir(pageSnippets)
      languageSettings.optIn("com.skydoves.cloudy.ExperimentalMirage")
      languageSettings.optIn("com.skydoves.cloudy.ExperimentalLiquidGlassMotion")
      dependencies {
        implementation(libs.compose.material3)
      }
    }
    getByName("desktopTest") {
      kotlin.srcDir(pageSnippets)
      kotlin.srcDir("src/wasmJsTest/kotlin")
      languageSettings.optIn("com.skydoves.cloudy.ExperimentalMirage")
      languageSettings.optIn("com.skydoves.cloudy.ExperimentalLiquidGlassMotion")
      dependencies {
        implementation(project(":cloudy"))
        implementation(project(":cloudy-shaders"))
        implementation(libs.compose.material3)
        implementation(compose.desktop.currentOs)
        implementation(libs.kotlin.test)
      }
    }
  }
}

tasks.named("check") { dependsOn("compileTestKotlinWasmJs") }

tasks.withType<Test>().configureEach {
  inputs.dir(pictures)
  systemProperty("pictures", pictures.asFile.path)
  val record = providers.gradleProperty("recordPictures").isPresent
  systemProperty("recordPictures", record)
  // A cached run would not write the pictures
  if (record) {
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
  }
}

compose.resources { packageOfResClass = "stage.resources" }
