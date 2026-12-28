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
package com.skydoves.cloudy.corpus

import java.io.File
import java.nio.file.Files

/** The reference compiler for GLSL ES, `glslangValidator`. */
internal object Glslang {

  private val executable: File? =
    System.getenv("PATH").orEmpty().split(File.pathSeparator)
      .map { File(it, "glslangValidator") }
      .firstOrNull { it.canExecute() }

  /** Whether to run the tests that need it. On CI they always run, and fail when it is missing. */
  val isUsable: Boolean = executable != null || System.getenv("CI") != null

  /** The first error of compiling [sources] as fragment shaders, or `null` when all of them compile. */
  fun errorOf(vararg sources: String): String? {
    val glslang = checkNotNull(executable) { "install glslang-tools" }
    val directory = Files.createTempDirectory("shaders").toFile()
    try {
      val files = sources.mapIndexed { i, source ->
        File(directory, "$i.frag").apply { writeText(source) }
      }
      val command = listOf(glslang.path) + files.map { it.path }
      val process = ProcessBuilder(command).redirectErrorStream(true).start()
      val output = process.inputStream.bufferedReader().readText()
      return if (process.waitFor() == 0) {
        null
      } else {
        output.lineSequence().firstOrNull { it.startsWith("ERROR") } ?: output
      }
    } finally {
      directory.deleteRecursively()
    }
  }
}
