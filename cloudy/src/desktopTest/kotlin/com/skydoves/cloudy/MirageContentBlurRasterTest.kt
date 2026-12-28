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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan

/** The blur that a shader gets its content through. */
internal class MirageContentBlurRasterTest :
  FunSpec({

    fun drawn(radius: Dp?) = renderScene { SoftCard(soft(radius)) }

    test("a radius blurs the content, and sizes that are not above 0 do not") {
      val sharp = drawn(null)
      cardMeanAbsDiff(sharp, drawn(12.dp)).shouldBeGreaterThan(10.0)
      for (none in listOf(0.dp, (-4).dp, Dp.Unspecified)) {
        cardMeanAbsDiff(sharp, drawn(none)).shouldBeLessThan(0.01)
      }
    }

    test("a shader from source text gets the same blur") {
      val source = "half4 main(float2 xy) { return content.eval(xy); }"
      val shader = MirageShader.imageFilter("text", ::NoUniforms, source, contentBlur = { 12.dp })
      cardMeanAbsDiff(renderScene { SoftCard(shader) }, drawn(12.dp)).shouldBeLessThan(0.01)
    }

    test("a new radius is drawn, although the program stays the same") {
      var shader by mutableStateOf(soft(1.dp))
      val swapped = withScene({ SoftCard(shader) }) {
        pump(2)
        shader = soft(12.dp)
        pump(2)
      }
      cardMeanAbsDiff(swapped, drawn(12.dp)).shouldBeLessThan(0.01)
    }
  })

private fun soft(radius: Dp?) = MirageShader.imageFilter(
  name = "soft",
  uniformsFactory = ::NoUniforms,
  contentBlur = radius?.let { { it } },
) { content, xy -> content.eval(xy) }

private class NoUniforms : ShaderUniforms()

@Composable
private fun SoftCard(shader: ImageFilterShader<*>) = BackdropScene { sky ->
  Box(Modifier.size(CARD_W.dp, CARD_H.dp).mirage(sky = sky) { filter(shader) })
}
