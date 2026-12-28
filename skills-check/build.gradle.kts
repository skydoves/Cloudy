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
plugins {
  id(libs.plugins.kotlin.multiplatform.get().pluginId)
  id(libs.plugins.compose.multiplatform.get().pluginId)
  id(libs.plugins.compose.compiler.get().pluginId)
}

// Compiles every Kotlin block in skills/ against the library, so that an API change that makes a skill wrong
// fails the build. Deprecated calls fail too.
val skillSnippets = tasks.register("extractSkillSnippets") {
  val skills = rootProject.layout.projectDirectory.dir("skills").asFileTree.matching { include("**/*.md") }
  val output = layout.buildDirectory.dir("generated/skillSnippets")
  inputs.files(skills).withPathSensitivity(PathSensitivity.RELATIVE)
  outputs.dir(output)
  doLast {
    val folder = output.get().asFile
    folder.deleteRecursively()
    folder.mkdirs()
    val fence = Regex("(?ms)^```kotlin\\n(.*?)^```$")
    val fileAnnotation = Regex("^@file:.*\\n+")
    skills.files.sorted().forEach { page ->
      fence.findAll(page.readText().replace("\r\n", "\n")).forEachIndexed { index, match ->
        val code = match.groupValues[1]
        val annotation = fileAnnotation.find(code)?.value.orEmpty()
        folder.resolve("${page.nameWithoutExtension.replace('-', '_')}_${index + 1}.kt")
          .writeText("${annotation}package snippets\n\n${code.removePrefix(annotation)}")
      }
    }
  }
}

kotlin {
  jvm("desktop")

  compilerOptions {
    allWarningsAsErrors.set(true)
  }

  sourceSets {
    commonMain {
      kotlin.srcDir(skillSnippets)
      dependencies {
        implementation(project(":cloudy"))
        implementation(project(":cloudy-shaders"))
        implementation(libs.compose.runtime)
        implementation(libs.compose.foundation)
        implementation(libs.compose.ui)
      }
    }
    getByName("desktopTest").dependencies {
      implementation(libs.kotlin.test)
      implementation(kotlin("test-junit"))
      implementation(compose.desktop.currentOs)
    }
  }
}

tasks.withType<Test>().configureEach {
  inputs.files(fileTree(rootProject.file("skills"))).withPathSensitivity(PathSensitivity.RELATIVE)
  inputs.files(fileTree(rootProject.file("cloudy/src/commonMain/kotlin/com/skydoves/cloudy/edsl")))
    .withPathSensitivity(PathSensitivity.RELATIVE)
  systemProperty("cloudy.root", rootProject.projectDir.path)
  val update = providers.gradleProperty("updateSkills").isPresent
  if (update) systemProperty("cloudy.updateSkills", "true")
  // An update writes the page, which a result from the cache would not.
  outputs.cacheIf { !update }
  outputs.upToDateWhen { !update }
}
