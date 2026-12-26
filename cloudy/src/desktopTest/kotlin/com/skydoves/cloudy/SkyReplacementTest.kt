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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

/** Swapping the [Sky] of a live `Modifier.sky` must hand the recorder over completely. */
internal class SkyReplacementTest :
  FunSpec({

    test("invalidate re-captures the backdrop for several frames") {
      val sky = Sky()
      withSwappableSky(sky) {
        pump(SETTLE_FRAMES)
        capturesAfterInvalidate(sky).shouldBeGreaterThan(1L)
      }
    }

    test("invalidate on a replacement sky re-captures the backdrop for several frames") {
      val replacement = Sky()
      withSwappableSky(Sky()) { swap ->
        pump(SETTLE_FRAMES)
        swap(replacement)
        pump(SETTLE_FRAMES)
        capturesAfterInvalidate(replacement).shouldBeGreaterThan(1L)
      }
    }

    test("a replaced sky drops its background layer") {
      val replaced = Sky()
      val replacement = Sky()
      withSwappableSky(replaced) { swap ->
        pump(SETTLE_FRAMES)
        replaced.backgroundLayer.shouldNotBeNull()
        swap(replacement)
        pump(SETTLE_FRAMES)
        replacement.backgroundLayer.shouldNotBeNull()
        replaced.backgroundLayer.shouldBeNull()
      }
    }

    test("a replacement sky learns the bounds of the recorder") {
      val replacement = Sky()
      withSwappableSky(Sky()) { swap ->
        pump(SETTLE_FRAMES)
        swap(replacement)
        pump(SETTLE_FRAMES)
        replacement.sourceBounds.shouldBe(Rect(0f, 0f, SURFACE.toFloat(), SURFACE.toFloat()))
      }
    }
  })

// 160 ms at 16 ms a frame: outlasts the frame driver's 80 ms settle tail.
private const val SETTLE_FRAMES = 10

private fun withSwappableSky(initial: Sky, block: ScenePump.(swap: (Sky) -> Unit) -> Unit) {
  var current by mutableStateOf(initial)
  withScene(
    content = {
      BackdropScene(sky = current) { sky ->
        Box(Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky, radius = 20))
      }
    },
  ) { block { current = it } }
}

/** How far one [Sky.invalidate] moves [Sky.contentVersion], which each driven re-capture also bumps. */
private fun ScenePump.capturesAfterInvalidate(sky: Sky): Long {
  val before = sky.contentVersion
  sky.invalidate()
  pump(SETTLE_FRAMES)
  return sky.contentVersion - before
}
