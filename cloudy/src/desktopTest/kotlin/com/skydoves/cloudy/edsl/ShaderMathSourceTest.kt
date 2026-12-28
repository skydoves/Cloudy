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
package com.skydoves.cloudy.edsl

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

internal class ShaderMathSourceTest :
  FunSpec({

    val folder = File("src/commonMain/kotlin/com/skydoves/cloudy/edsl")
    val license = File(folder, "ShaderValues.kt").readText().substringBefore("@file:")
    val sources = mapOf(
      "ShaderMath.kt" to shaderMathSource(license),
      "ShaderFunctions.kt" to shaderFunctionsSource(license),
    )

    for ((name, generated) in sources) {
      test("$name matches its table") {
        val file = File(folder, name)
        if (System.getenv("UPDATE_SHADER_MATH") != null) file.writeText(generated)
        withClue("the table changed; see the header of ShaderMath.kt for how to update it") {
          file.readText() shouldBe generated
        }
      }
    }
  })
