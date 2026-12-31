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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.shouldBe

internal class SkyFollowsContentRasterTest :
  FunSpec({

    for (layered in listOf(false, true)) {
      test("followsContent makes no difference, layered = $layered") {
        val (onBefore, onChanged, onAfter) = framesOfAChange(
          followsContent = true,
          layered = layered,
        )
        val (offBefore, offChanged, offAfter) = framesOfAChange(
          followsContent = false,
          layered = layered,
        )
        cardMeanAbsDiff(onBefore, offBefore).shouldBe(0.0)
        cardMeanAbsDiff(onChanged, offChanged).shouldBe(0.0)
        if (!layered) cardMeanAbsDiff(offBefore, offChanged).shouldBeGreaterThan(50.0)
        cardMeanAbsDiff(onAfter, offAfter).shouldBe(0.0)
        cardMeanAbsDiff(offBefore, offAfter).shouldBeGreaterThan(50.0)
      }
    }
  })

private fun framesOfAChange(
  followsContent: Boolean,
  layered: Boolean,
): Triple<ByteArray, ByteArray, ByteArray> {
  var white by mutableStateOf(false)
  lateinit var sky: Sky
  return withScene(
    content = {
      sky = rememberSky(followsContent)
      Box(Modifier.size(SURFACE.dp).sky(sky), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
          drawRect(if (white) Color.White else Color.Black)
        }
        Box(if (layered) Modifier.graphicsLayer() else Modifier) {
          Box(Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky = sky, radius = 20.dp))
        }
      }
    },
  ) {
    val before = pump(10)
    white = true
    val changed = pump(20)
    if (layered) sky.invalidate()
    Triple(before, changed, pump(20))
  }
}
