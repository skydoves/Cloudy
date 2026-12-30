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
package com.skydoves.cloudy

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe

internal class LiquidGlassParamsTest :
  FunSpec({
    test("writes every declared uniform exactly once with the declared arity") {
      val written = mutableListOf<Pair<String, String>>()
      params().writeUniforms(
        resolution = Size(1f, 1f),
        density = Density(1f),
        float = { name, _ -> written += "float" to name },
        float2 = { name, _, _ -> written += "float2" to name },
        float4 = { name, _, _, _, _ -> written += "float4" to name },
      )

      val declared = Regex("""uniform (float\d?) (\w+);""")
        .findAll(LiquidGlassSource.SOURCE)
        .map { it.groupValues[1] to it.groupValues[2] }
        .toList()
      written.sortedBy { it.second }.shouldContainExactly(declared.sortedBy { it.second })
    }

    test("maps each argument to its own uniform, lengths in pixels") {
      val written = mutableMapOf<String, List<Float>>()
      params().writeUniforms(
        resolution = Size(640f, 480f),
        density = Density(2f),
        float = { name, value -> written[name] = listOf(value) },
        float2 = { name, x, y -> written[name] = listOf(x, y) },
        float4 = { name, x, y, z, w -> written[name] = listOf(x, y, z, w) },
      )

      written.shouldBe(
        mapOf(
          "resolution" to listOf(640f, 480f),
          "lensCenter" to listOf(10f, 20f),
          "lensSize" to listOf(60f, 80f),
          "cornerRadius" to listOf(2f),
          "zoom" to listOf(9f),
          "refraction" to listOf(2f),
          "curve" to listOf(3f),
          "dispersion" to listOf(4f),
          "saturation" to listOf(5f),
          "contrast" to listOf(6f),
          "tint" to listOf(1f, 0f, 1f, 0f),
          "edge" to listOf(1f),
          "lightDir" to listOf(-0.6f, 0.8f),
          "specStrength" to listOf(21f),
          "specPower" to listOf(22f),
          "specRimMix" to listOf(23f),
          "specWidthPx" to listOf(14f),
          "specLightZ" to listOf(25f),
          "specDomeFrac" to listOf(26f),
          "specBodyPower" to listOf(27f),
          "specBodyGain" to listOf(28f),
          "specFocalK" to listOf(29f),
          "specPoolFrac" to listOf(30f),
          "specPoolGain" to listOf(31f),
        ),
      )
    }

    test("writes the tint in the color space the shader draws in") {
      lateinit var tint: List<Float>
      params(tint = Color(0.5f, 0.5f, 0.5f, 1f, ColorSpaces.LinearSrgb)).writeUniforms(
        resolution = Size(1f, 1f),
        density = Density(1f),
        float = { _, _ -> },
        float2 = { _, _, _ -> },
        float4 = { _, x, y, z, w -> tint = listOf(x, y, z, w) },
      )
      val srgb = 0.735f plusOrMinus 0.005f
      tint.take(3).forEach { it shouldBe srgb }
      tint[3] shouldBe 1f
    }

    test("rejects the first invalid argument and names it") {
      val invalid = mapOf<String, () -> LiquidGlassParams>(
        "lensSize.width must be > 0, but was 0.0.dp" to { params(lensSize = DpSize(0.dp, 0.dp)) },
        "lensSize.height must be > 0, but was -1.0.dp" to
          { params(lensSize = DpSize(1.dp, (-1).dp)) },
        "cornerRadius must be >= 0, but was -1.0.dp" to { params(cornerRadius = (-1).dp) },
        "refractionHeight must be >= 0, but was -1.0" to { params(refractionHeight = -1f) },
        "refractionAmount must be >= 0, but was -1.0" to { params(refractionAmount = -1f) },
        "dispersion must be >= 0, but was -1.0" to { params(dispersion = -1f) },
        "saturation must be >= 0, but was -1.0" to { params(saturation = -1f) },
        "contrast must be >= 0, but was -1.0" to { params(contrast = -1f) },
        "rimWidth must be >= 0, but was -1.0.dp" to { params(rimWidth = (-1).dp) },
      )
      invalid.forEach { (message, create) ->
        shouldThrow<IllegalArgumentException> { create() }.message.shouldBe(message)
      }
    }
  })

private fun params(
  lensSize: DpSize = DpSize(30.dp, 40.dp),
  cornerRadius: Dp = 1.dp,
  refractionHeight: Float = 2f,
  refractionAmount: Float = 3f,
  dispersion: Float = 4f,
  saturation: Float = 5f,
  contrast: Float = 6f,
  rimWidth: Dp = 7.dp,
  tint: Color = Color(red = 1f, green = 0f, blue = 1f, alpha = 0f),
): LiquidGlassParams = LiquidGlassParams(
  lensCenter = Offset(10f, 20f),
  lensSize = lensSize,
  cornerRadius = cornerRadius,
  refractionHeight = refractionHeight,
  refractionAmount = refractionAmount,
  dispersion = dispersion,
  saturation = saturation,
  contrast = contrast,
  tint = tint,
  rimWidth = rimWidth,
  light = LiquidGlassLight(Offset(-3f, 4f)),
  tuning = SpecularTuning(
    intensity = 21f,
    sharpness = 22f,
    rimMix = 23f,
    lightZ = 25f,
    domeFrac = 26f,
    bodyPower = 27f,
    bodyGain = 28f,
    focalK = 29f,
    poolFrac = 30f,
    poolGain = 31f,
  ),
  zoom = 9f,
)
