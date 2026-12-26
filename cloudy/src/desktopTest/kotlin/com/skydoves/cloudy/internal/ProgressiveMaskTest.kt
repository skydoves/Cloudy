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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntSize
import com.skydoves.cloudy.CloudyProgressive
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

/** The opacity of the blur at every pixel of an overlay. */
internal class ProgressiveMaskTest :
  FunSpec({

    test("None has no mask") {
      CloudyProgressive.None.fadeMask(Rect(0f, 0f, 10f, 10f)).shouldBeNull()
    }

    test("TopToBottom is opaque before start, transparent after end and follows the easing") {
      val mask = CloudyProgressive.TopToBottom(start = 0.2f, end = 0.8f).render(4, 200)
      for (y in 0 until 200) {
        val fraction = ((y + 0.5f) / 200 - 0.2f) / 0.6f
        val expected = 1f - FastOutSlowInEasing.transform(fraction.coerceIn(0f, 1f))
        mask[2, y].alpha.shouldBe(expected plusOrMinus TOLERANCE)
      }
    }

    test("BottomToTop mirrors TopToBottom") {
      val down = CloudyProgressive.TopToBottom(start = 0.1f, end = 0.7f).render(4, 200)
      val up = CloudyProgressive.BottomToTop(start = 0.9f, end = 0.3f).render(4, 200)
      for (y in 0 until 200) up[2, 199 - y].alpha.shouldBe(down[2, y].alpha plusOrMinus TOLERANCE)
    }

    for ((width, height) in listOf(200 to 60, 60 to 200)) {
      context("Edges of a $width x $height overlay") {
        test("blurs all four edges and corners and leaves the center clear") {
          val mask = CloudyProgressive.Edges().render(width, height)
          for (x in listOf(0, width / 2, width - 1)) {
            for (y in listOf(0, height / 2, height - 1)) {
              val center = x == width / 2 && y == height / 2
              mask[x, y].alpha.shouldBe((if (center) 0f else 1f) plusOrMinus 0.02f)
            }
          }
        }

        test("multiplies the clearness of both axes, corners included") {
          val mask = CloudyProgressive.Edges(0.3f, LinearEasing).render(width, height)
          fun clearness(position: Int, length: Int): Float {
            val edge = (minOf(position, length - 1 - position) + 0.5f) / length
            return (edge / 0.3f).coerceAtMost(1f)
          }
          for (x in 0 until width) {
            for (y in 0 until height) {
              val expected = 1f - clearness(x, width) * clearness(y, height)
              mask[x, y].alpha.shouldBe(expected plusOrMinus TOLERANCE)
            }
          }
        }

        test("a fade distance of 0 is clear everywhere") {
          val mask = CloudyProgressive.Edges(0f).render(width, height)
          for (x in 0 until width) for (y in 0 until height) mask[x, y].alpha.shouldBe(0f)
        }

        test("a fade distance of 0.5 is clear only in the center") {
          val mask = CloudyProgressive.Edges(0.5f, LinearEasing).render(width, height)
          mask[width / 2, height / 2].alpha.shouldBe(0f plusOrMinus 0.04f)
          mask[width / 4, height / 2].alpha.shouldBe(0.5f plusOrMinus 0.03f)
          mask[width / 2, height / 4].alpha.shouldBe(0.5f plusOrMinus 0.03f)
        }
      }
    }

    test("a region covering part of the overlay gets that part of the mask") {
      val overlay = Size(200f, 120f)
      val region = skyRegion(IntSize(200, 200), IntSize(200, 200), Offset(-100f, 140f), overlay)
      region.srcSize.shouldBe(IntSize(100, 60))
      val edges = CloudyProgressive.Edges()
      val whole = edges.render(200, 120)
      val part = checkNotNull(edges.fadeMask(region, overlay)).render(100, 60)
      for (x in 0 until 100) {
        for (y in 0 until 60) {
          part[x, y].alpha.shouldBe(whole[x + 100, y].alpha plusOrMinus TOLERANCE)
        }
      }
    }
  })

private const val TOLERANCE = 0.012f

private fun CloudyProgressive.render(width: Int, height: Int): PixelMap =
  checkNotNull(fadeMask(Rect(0f, 0f, width.toFloat(), height.toFloat()))).render(width, height)

private fun Brush.render(width: Int, height: Int): PixelMap {
  val bitmap = ImageBitmap(width, height)
  val size = Size(width.toFloat(), height.toFloat())
  Canvas(bitmap).drawRect(size.toRect(), Paint().also { applyTo(size, it, 1f) })
  return bitmap.toPixelMap()
}
