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
package com.skydoves.cloudy.internal

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

/** Every snapshot state in the library, and whether a change of it is one of the picture. */
private val states = mapOf(
  // Cloudy writes it to refresh the captures of a sky, which is no change of its backdrop. StateChanges
  // leaves it out, and so does the comparison of the sky in [EffectNode].
  "Sky.kt" to 1,
  // The direction of a light, which changes the picture, whoever writes it.
  "LiquidGlass.kt" to 1,
  "GyroLight.kt" to 1,
  "GyroLight.android.kt" to 1,
  "GyroLight.ios.kt" to 2,
  "TransformLight.kt" to 1,
  // The parameters that the app passed.
  "LiquidGlassLayer.kt" to 1,
  // The app writes it in its own callback.
  "RememberCloudyState.kt" to 1,
)

internal class OwnStatesTest :
  FunSpec({

    test("every state says whether it changes the picture") {
      val found = File("src").walk()
        .filter { it.extension == "kt" && it.path.split(File.separator)[1].endsWith("Main") }
        .associate { file ->
          val code = file.readLines().filterNot(COMMENT::containsMatchIn)
          file.name to code.sumOf { STATE.findAll(it).count() }
        }
        .filterValues { it > 0 }
      withClue(
        "A sky follows its backdrop by the states that change. If Cloudy writes the new state " +
          "itself, leave it out in StateChanges and EffectNode.compareDrawing, or a still screen " +
          "may never stop drawing. Then add it to this list",
      ) {
        found shouldBe states
      }
    }
  })

private val STATE = Regex("""\bmutable\w*Stat(e|eList|eMap|eSet)Of\s*(<[^>]*>)?\(""")
private val COMMENT = Regex("""^\s*(\*|//|/\*)""")
