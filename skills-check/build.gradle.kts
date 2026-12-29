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
  val skillsDir = rootProject.layout.projectDirectory.dir("skills")
  val skills = skillsDir.asFileTree.matching { include("**/*.md") }
  val output = layout.buildDirectory.dir("generated/skillSnippets")
  inputs.files(skills).withPathSensitivity(PathSensitivity.RELATIVE)
  outputs.dir(output)
  doLast {
    val folder = output.get().asFile
    folder.deleteRecursively()
    folder.mkdirs()
    val opening = Regex("""^( {0,3})(`{3,}|~{3,})(.*)$""")
    val nestedKotlin = Regex("""(?i)^\s*(?:(?:>|[-+*]|\d+[.)])\s*)*(?:`{3,}|~{3,})[ \t]*kotlin(?:\s|$)""")
    val fileAnnotation = Regex("^@file:.*\\n+")
    // Distinct filenames also keep Kotlin from emitting duplicate JVM file classes.
    val pages = skills.files.sortedBy { it.relativeTo(skillsDir.asFile).invariantSeparatorsPath }
    pages.forEachIndexed { pageIndex, page ->
      val lines = page.readLines()
      var index = 0
      var next = 0
      while (next < lines.size) {
        val line = lines[next++]
        val match = opening.matchEntire(line)
        if (match == null) {
          check(!nestedKotlin.containsMatchIn(line)) { "Unsupported Kotlin fence in $page at line $next" }
          continue
        }
        val (indent, marker, info) = match.destructured
        if (marker.first() == '`' && '`' in info) continue
        val closing = Regex(""" {0,3}${marker.first()}{${marker.length},}[ \t]*""")
        val start = next
        while (next < lines.size && !closing.matches(lines[next])) next++
        check(next < lines.size) { "Unclosed fence in $page at line $start" }
        val end = next++
        if (!info.trim().takeWhile { !it.isWhitespace() }.equals("kotlin", ignoreCase = true)) continue
        val code = lines.subList(start, end).joinToString("\n", postfix = "\n") {
          it.drop(it.take(indent.length).takeWhile { c -> c == ' ' }.length)
        }
        val annotation = fileAnnotation.find(code)?.value.orEmpty()
        index++
        val snippet = folder.resolve("${page.nameWithoutExtension.replace('-', '_')}_${pageIndex}_$index.kt")
        check(snippet.createNewFile()) { "Duplicate snippet output for $page at line $start" }
        snippet.writeText("${annotation}package snippets\n\n${code.removePrefix(annotation)}")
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
