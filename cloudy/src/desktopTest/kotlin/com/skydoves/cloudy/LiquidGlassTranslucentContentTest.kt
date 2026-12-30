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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe

/** What the content leaves transparent, such as the space around a text, shows the page behind the glass. */
internal class LiquidGlassTranslucentContentTest :
  FunSpec({

    test("a tint covers the page behind transparent content") {
      center(page = Color.White, content = Color.Transparent, tint = Color.Black.copy(alpha = 0.4f))
        .shouldBeGray(0x99)
    }

    test("a tint mixes with translucent content") {
      // Half black over white is 0x80, and 40% black over that is 0x4D.
      center(
        page = Color.White,
        content = Color.Black.copy(alpha = 0.5f),
        tint = Color.Black.copy(alpha = 0.4f),
      ).shouldBeGray(0x4D)
    }

    test("the contrast leaves the page behind transparent content as it is") {
      center(page = Color.Black, content = Color.Transparent, contrast = 0.5f).shouldBeGray(0x00)
      center(page = Color.White, content = Color.Transparent, contrast = 0.5f).shouldBeGray(0xFF)
    }

    test("dispersion moves red and blue, but leaves green where it was") {
      // The refraction reaches past the node here, where the glass falls back to the content.
      fun green(dispersion: Float): List<Byte> {
        val pixels = renderScene {
          Box(
            Modifier
              .size(160.dp)
              .liquidGlass(
                lensCenter = Offset(-20f, 80f),
                lensSize = DpSize(160.dp, 160.dp),
                cornerRadius = 40.dp,
                refractionHeight = 0.8f,
                refractionAmount = 0.8f,
                dispersion = dispersion,
                saturation = 1f,
                contrast = 1f,
                specular = LiquidGlassDefaults.NoSpecular,
              )
              .background(Color(0xFFC8C8C8)),
          )
        }
        return pixels.filterIndexed { index, _ -> index % 4 == 1 }
      }
      (green(dispersion = 1f) == green(dispersion = 0f)) shouldBe true
    }

    test("the highlight looks the same on the page and on the content") {
      val light = LiquidGlassDefaults.Specular
      val onContent = center(page = Color.Black, content = Color.Gray, specular = light)
      (onContent and 0xFF).shouldBeGreaterThan(0x88)
      center(page = Color.Gray, content = Color.Transparent, specular = light)
        .shouldBeGray(onContent and 0xFF)
    }

    test("a light without a direction still lights the lens") {
      val specular = LiquidGlassDefaults.Specular
      val resting = center(content = Color.Gray, specular = specular)
      (resting and 0xFF).shouldBeGreaterThan(0x88)
      center(content = Color.Gray, specular = specular, light = LiquidGlassLight(Offset.Zero))
        .shouldBeGray(resting and 0xFF)
    }
  })

/** The pixel in the middle of a lens over [content], in front of [page]. */
private fun center(
  page: Color = Color.Black,
  content: Color,
  tint: Color = Color.Transparent,
  contrast: Float = 1f,
  light: LiquidGlassLight = LiquidGlassDefaults.Light,
  specular: LiquidGlassSpecular = LiquidGlassDefaults.NoSpecular,
): Int {
  val pixels = renderScene {
    Box(Modifier.fillMaxSize().background(page)) {
      Box(
        Modifier
          .fillMaxSize()
          .liquidGlass(
            lensCenter = Offset(SURFACE / 2f, SURFACE / 2f),
            lensSize = DpSize(160.dp, 160.dp),
            saturation = 1f,
            contrast = contrast,
            tint = tint,
            light = light,
            specular = specular,
          )
          .background(content),
      )
    }
  }
  val index = (SURFACE / 2 * SURFACE + SURFACE / 2) * 4
  val (r, g, b) = List(3) { pixels[index + it].toInt() and 0xFF }
  return Color(r, g, b).toArgb()
}

private fun Int.shouldBeGray(expected: Int) {
  for (shift in listOf(16, 8, 0)) {
    (this shr shift and 0xFF).shouldBeInRange(expected - 2..expected + 2)
  }
}
