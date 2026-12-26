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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan

/** Pixel checks that `progressive` varies the backdrop blur across the card. */
internal class CloudyProgressiveRasterTest :
  FunSpec({

    // The default fade ends at half height, so the first rows are near full blur and the last quarter
    // is well past the fade.
    val top = 0 until CARD_H / 10
    val center = CARD_H * 2 / 5 until CARD_H * 3 / 5
    val bottom = CARD_H * 9 / 10 until CARD_H
    val raw = renderScene { StripedBackdrop() }
    val uniform = render(CloudyProgressive.None)

    fun ByteArray.shouldBeBlurred(rows: IntRange) = cardMeanAbsDiff(this, raw, rows = rows)
      .shouldBeGreaterThan(cardMeanAbsDiff(uniform, raw, rows = rows) / 2)

    fun ByteArray.shouldBeSharp(rows: IntRange) =
      cardMeanAbsDiff(this, raw, rows = rows).shouldBeLessThan(1.0)

    test("TopToBottom blurs the top of the card and leaves the bottom sharp") {
      val progressive = render(CloudyProgressive.TopToBottom())
      progressive.shouldBeBlurred(top)
      progressive.shouldBeSharp(CARD_H * 3 / 4 until CARD_H)
    }

    test("BottomToTop blurs the bottom of the card and leaves the top sharp") {
      val progressive = render(CloudyProgressive.BottomToTop())
      progressive.shouldBeBlurred(bottom)
      progressive.shouldBeSharp(0 until CARD_H / 4)
    }

    test("Edges differs from a uniform blur") {
      cardMeanAbsDiff(render(CloudyProgressive.Edges()), uniform).shouldBeGreaterThan(1.0)
    }

    test("Edges blurs all four sides of the card and leaves the center sharp") {
      // This easing keeps the blur opaque until the end of the fade.
      val edges = render(CloudyProgressive.Edges(easing = { if (it < 1f) 0f else 1f }))
      edges.shouldBeBlurred(top)
      val columns = CARD_W * 2 / 5 until CARD_W * 3 / 5
      cardMeanAbsDiff(edges, raw, columns, center).shouldBeLessThan(1.0)
      edges.shouldBeBlurred(bottom)
      for (side in listOf(0 until CARD_W / 10, CARD_W * 9 / 10 until CARD_W)) {
        cardMeanAbsDiff(edges, raw, side, center)
          .shouldBeGreaterThan(cardMeanAbsDiff(uniform, raw, side, center) / 2)
      }
    }
  })

private fun render(progressive: CloudyProgressive): ByteArray = renderScene {
  BackdropScene { sky ->
    Box(
      Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky, radius = 20.dp, progressive = progressive),
    )
  }
}
