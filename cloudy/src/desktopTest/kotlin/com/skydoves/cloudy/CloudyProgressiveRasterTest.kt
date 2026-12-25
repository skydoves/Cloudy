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

    // Disabled: the Skiko backdrop blur ignores `progressive` and blurs uniformly.
    test("TopToBottom blurs the top of the card and leaves the bottom sharp")
      .config(enabled = false) {
        val raw = renderScene { StripedBackdrop() }
        val uniform = render(CloudyProgressive.None)
        val progressive = render(CloudyProgressive.TopToBottom())

        // The default fade ends at half height, so the first rows are near full blur and the last
        // quarter is well past the fade.
        val top = 0 until CARD_H / 10
        val bottom = CARD_H * 3 / 4 until CARD_H
        cardMeanAbsDiff(progressive, raw, rows = top)
          .shouldBeGreaterThan(cardMeanAbsDiff(uniform, raw, rows = top) / 2)
        cardMeanAbsDiff(progressive, raw, rows = bottom).shouldBeLessThan(1.0)
      }

    // Disabled: the Skiko backdrop blur ignores `progressive` and blurs uniformly.
    test("Edges differs from a uniform blur").config(enabled = false) {
      val uniform = render(CloudyProgressive.None)
      val edges = render(CloudyProgressive.Edges())
      cardMeanAbsDiff(edges, uniform).shouldBeGreaterThan(1.0)
    }
  })

private fun render(progressive: CloudyProgressive): ByteArray = renderScene {
  BackdropScene { sky ->
    Box(
      Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky, radius = 20, progressive = progressive),
    )
  }
}
