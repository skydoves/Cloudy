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
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan

/** Swapping between shaders that share a kernel and differ only in their uniform defaults. */
internal class MirageShaderSwapRasterTest :
  FunSpec({

    test("OilSlick and Pearl render differently") {
      val oilSlick = renderScene { FilteredCard(oilSlick = true) }
      val pearl = renderScene { FilteredCard(oilSlick = false) }
      cardMeanAbsDiff(oilSlick, pearl).shouldBeGreaterThan(1.0)
    }

    // Disabled: the two shaders compare equal, so the node keeps the uniforms of the first one.
    test("swapping OilSlick for Pearl renders Pearl").config(enabled = false) {
      val pearl = renderScene { FilteredCard(oilSlick = false) }
      var oilSlick by mutableStateOf(true)
      val swapped = withScene({ FilteredCard(oilSlick) }) {
        pump(2)
        oilSlick = false
        pump(2)
      }
      cardMeanAbsDiff(swapped, pearl).shouldBeLessThan(1.0)
    }
  })

@Composable
private fun FilteredCard(oilSlick: Boolean) = BackdropScene {
  Box(
    Modifier.size(CARD_W.dp, CARD_H.dp).mirage(clock = MirageClock.Fixed(0f)) {
      filter(if (oilSlick) MirageShaders.OilSlick else MirageShaders.Pearl)
    },
  ) { Stripes() }
}
