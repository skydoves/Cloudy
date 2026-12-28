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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.internal.Joining
import io.kotest.core.spec.style.FunSpec
import kotlin.math.abs

private class ModeUniforms : ShaderUniforms() {
  val by by uniform(0f)
}

private fun shader(name: String, body: String) =
  MirageShader.imageFilter(name, ::ModeUniforms, agsl = "half4 main(float2 p) { $body }")

private val Plain = shader("plain", "return content.eval(clamp(p, float2(0.5), mirageResolution - 0.5));")

/** From opaque at the left to transparent at the right. */
private val Fade = shader(
  "fade",
  "half a = half(1.0 - p.x / mirageResolution.x); return half4(0.2 * a, 0.4 * a, 0.9 * a, a);",
)

private val Wave = shader(
  "wave",
  "return content.eval(clamp(p + float2(sin(p.y * 0.05 + by) * 8.0, 0.0), float2(0.5), mirageResolution - 0.5));",
)

private val Matrix = MirageShader.colorFilter(
  "same",
  ::ModeUniforms,
  agsl = "half4 kernel(float2 p, half4 src) { return src; }",
  colorMatrix = { androidx.compose.ui.graphics.ColorMatrix() },
)

internal class ModesTest :
  FunSpec({
    val round = RoundedCornerShape(24.dp)
    fun draw(mode: Int, outer: Modifier, effect: (Sky) -> Modifier): ByteArray {
      Joining.mode = mode
      return renderScene(5) {
        val sky = rememberSky()
        Box(Modifier.size(SURFACE.dp).sky(sky).background(Color.White), Alignment.Center) {
          Box(Modifier.size(CARD_W.dp, CARD_H.dp).then(outer).then(effect(sky)))
        }
      }.also { Joining.mode = Joining.ONE_DRAW }
    }
    test("modes") {
      val places = mapOf<String, Modifier>(
        "plain" to Modifier,
        "clip" to Modifier.clip(round),
        "layerRotated" to Modifier.graphicsLayer { rotationZ = 7f },
        "drawRotated" to Modifier.drawWithContent { rotate(7f) { this@drawWithContent.drawContent() } },
        "halfPixel" to Modifier.drawWithContent { translate(0.5f, 0.5f) { this@drawWithContent.drawContent() } },
      )
      for ((place, outer) in places) for (shaped in listOf(false, true)) {
        val mins = (0..2).map { mode ->
          val f = draw(mode, outer) { if (shaped) Modifier.cloudy(it, Plain, shape = round) else Modifier.cloudy(it, Plain) }
          (0 until SURFACE * SURFACE).minOf { f[it * 4].toInt() and 0xFF }
        }
        println("MODES edge $place shaped=$shaped darkest main/layer/one=$mins")
      }
      val half = Color.Green.copy(alpha = 0.5f)
      for ((name, fallback, tint) in listOf(
        Triple("opaque", Color.Green, Color.Transparent),
        Triple("half", half, Color.Transparent),
        Triple("halfTint", half, Color.Red.copy(alpha = 0.3f)),
        Triple("transparent", Color.Transparent, Color.Red.copy(alpha = 0.3f)),
      )) for (shaped in listOf(false, true)) {
        val (main, layer, one) = (0..2).map { mode ->
          draw(mode, Modifier) {
            if (shaped) Modifier.cloudy(it, Fade, tint, fallback = fallback, shape = round) else Modifier.cloudy(it, Fade, tint, fallback = fallback)
          }
        }
        fun diff(a: ByteArray, b: ByteArray) = a.indices.maxOf { abs((a[it].toInt() and 0xFF) - (b[it].toInt() and 0xFF)) }
        println("MODES color $name shaped=$shaped max difference from main: layer=${diff(main, layer)} one=${diff(main, one)}")
      }
    }
  })
